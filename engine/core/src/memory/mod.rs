//! virtual memory, the guest page table, and the [Bus] the CPU talks to.

pub mod config;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod fastmem;
pub mod physical;

use std::collections::{BTreeMap, BTreeSet};

use zakuro_common::memory_map::*;
use zakuro_common::VAddr;
use zakuro_cpu::Bus;

pub use physical::{MemoryRegion, PhysicalBlock, PhysicalMemory};

bitflags::bitflags! {
    /// page permissions as svcQueryMemory reports them.
    #[derive(Debug, Clone, Copy, PartialEq, Eq)]
    pub struct Permission: u32 {
        const READ = 1;
        const WRITE = 2;
        const EXECUTE = 4;
    }

}

impl Permission {
    pub const RW: Permission = Permission::READ.union(Permission::WRITE);
    pub const RX: Permission = Permission::READ.union(Permission::EXECUTE);
}

/// MemoryState as the kernel reports it through svcQueryMemory.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[repr(u32)]
pub enum MemoryState {
    Free = 0,
    Reserved = 1,
    Io = 2,
    Static = 3,
    Code = 4,
    Private = 5,
    Shared = 6,
    Continuous = 7,
    Aliased = 8,
    Alias = 9,
    AliasCode = 10,
    Locked = 11,
}

/// one contiguous virtual mapping.
#[derive(Debug, Clone, Copy)]
pub struct Mapping {
    pub base: VAddr,
    pub size: u32,
    pub paddr: u32,
    pub permission: Permission,
    pub state: MemoryState,
}

/// what svcQueryMemory hands back.
#[derive(Debug, Clone, Copy)]
pub struct MemoryInfo {
    pub base: VAddr,
    pub size: u32,
    pub permission: u32,
    pub state: u32,
}

pub struct Memory {
    pub phys: PhysicalMemory,

    /// host pointer for each 4 KiB page, or null when unmapped.
    read_table: Vec<*mut u8>,
    write_table: Vec<*mut u8>,

    /// mappings keyed by base address, for svcQueryMemory and unmapping.
    mappings: BTreeMap<VAddr, Mapping>,

    /// physical pages the Vulkan renderer may still own, including pages
    /// reachable through guest aliases.
    guarded_physical_pages: BTreeSet<u32>,
    guard_failed: bool,

    /// accesses to unmapped addresses, deduplicated so one bad loop does not
    /// produce a gigabyte of log.
    faults: BTreeMap<VAddr, u32>,
    /// the first access to an unmapped page since the CPU last looked, which
    /// it logs with the code that made it.
    pub new_fault: Option<VAddr>,

    /// the whole address space at once, for recompiled code, when the host
    /// can have it.
    #[cfg(any(target_os = "linux", target_os = "android"))]
    view: Option<fastmem::View>,

    /// where the linear heap starts, the addresses the GPU's journal keeps
    /// physical memory written by.
    pub linear_base: VAddr,
}

// SAFETY: the pointers in the page tables all point into allocations owned by
// phys, which lives in the same struct and whose buffers are never
// reallocated. Nothing hands them out.
unsafe impl Send for Memory {}

impl Memory {
    pub fn new(new3ds: bool, app_bytes: u32) -> Memory {
        Memory {
            phys: PhysicalMemory::new(new3ds, app_bytes),
            read_table: vec![std::ptr::null_mut(); PAGE_TABLE_ENTRIES],
            write_table: vec![std::ptr::null_mut(); PAGE_TABLE_ENTRIES],
            mappings: BTreeMap::new(),
            guarded_physical_pages: BTreeSet::new(),
            guard_failed: false,
            faults: BTreeMap::new(),
            new_fault: None,
            #[cfg(any(target_os = "linux", target_os = "android"))]
            view: fastmem::View::new(),
            linear_base: 0,
        }
    }

    pub fn with_linear_base(mut self, linear_base: VAddr) -> Memory {
        self.linear_base = linear_base;
        self
    }

    /// whether the GPU can read an address, the linear heap and VRAM are
    /// all it is given.
    fn gpu_reads(&self, vaddr: VAddr) -> bool {
        vaddr.wrapping_sub(self.linear_base) < FCRAM_SIZE_NEW3DS || (VRAM_VADDR..VRAM_VADDR + VRAM_SIZE).contains(&vaddr)
    }

    /// tells the GPU's journal physical memory was written, a service or
    /// the kernel writing what the GPU may read.
    fn note_physical(&self, paddr: u32, len: u32) {
        if paddr >= FCRAM_PADDR {
            zakuro_gpu::journal::note(self.linear_base.wrapping_add(paddr - FCRAM_PADDR), len);
        } else if (VRAM_PADDR..VRAM_PADDR + VRAM_SIZE).contains(&paddr) {
            zakuro_gpu::journal::note(VRAM_VADDR + (paddr - VRAM_PADDR), len);
        }
    }

    /// where the guest's address 0 is in the host's view of all of it, null
    /// without one.
    pub fn fastmem(&self) -> *mut u8 {
        #[cfg(any(target_os = "linux", target_os = "android"))]
        if let (Some(view), true) = (&self.view, self.phys.backing(FCRAM_PADDR, PAGE_SIZE).is_some()) {
            return view.base();
        }
        std::ptr::null_mut()
    }

    #[cfg(any(target_os = "linux", target_os = "android"))]
    pub fn set_fault_sync(&mut self, sync: Option<std::sync::Arc<fastmem::FaultSync>>) {
        if let Some(view) = &mut self.view {
            view.set_fault_sync(sync);
        }
    }

    fn physical_address(&self, vaddr: VAddr) -> Option<u32> {
        if vaddr >= self.linear_base && vaddr - self.linear_base < FCRAM_SIZE_NEW3DS {
            return Some(FCRAM_PADDR + (vaddr - self.linear_base));
        }
        if (VRAM_VADDR..VRAM_VADDR + VRAM_SIZE).contains(&vaddr) {
            return Some(VRAM_PADDR + (vaddr - VRAM_VADDR));
        }
        self.mapping_at(vaddr)
            .map(|mapping| mapping.paddr + vaddr - mapping.base)
    }

    fn gpu_address(&self, paddr: u32) -> Option<VAddr> {
        if (FCRAM_PADDR..FCRAM_PADDR + FCRAM_SIZE_NEW3DS).contains(&paddr) {
            return Some(self.linear_base + paddr - FCRAM_PADDR);
        }
        if (VRAM_PADDR..VRAM_PADDR + VRAM_SIZE).contains(&paddr) {
            return Some(VRAM_VADDR + paddr - VRAM_PADDR);
        }
        None
    }

    pub(crate) fn sync_physical_access(&mut self, paddr: u32, len: u32) -> bool {
        let Some(addr) = self.gpu_address(paddr) else {
            return true;
        };
        let end = paddr as u64 + len as u64;
        let mut page = paddr & !PAGE_MASK;
        while (page as u64) < end {
            if self.guarded_physical_pages.contains(&page) {
                #[cfg(any(target_os = "linux", target_os = "android"))]
                {
                    let Some(view) = &self.view else {
                        return false;
                    };
                    let canonical = self.gpu_address(page).unwrap_or(addr);
                    if !view.request_sync(canonical, PAGE_SIZE)
                        || !self.unprotect_guarded(canonical, PAGE_SIZE)
                    {
                        return false;
                    }
                }
                #[cfg(not(any(target_os = "linux", target_os = "android")))]
                return false;
            }
            page = page.saturating_add(PAGE_SIZE);
            if page == u32::MAX & !PAGE_MASK {
                break;
            }
        }
        true
    }

    fn protect_physical_page(&mut self, paddr: u32) {
        let page = paddr & !PAGE_MASK;
        self.guarded_physical_pages.insert(page);
        let aliases: Vec<VAddr> = self
            .mappings
            .values()
            .filter_map(|mapping| {
                let offset = page.checked_sub(mapping.paddr)?;
                (offset < mapping.size).then_some(mapping.base + offset)
            })
            .collect();
        // Pages without guest virtual aliases are synchronized by the
        // physical-access hooks instead of being protected in the fastmem view.
        #[cfg(not(any(target_os = "linux", target_os = "android")))]
        if aliases.is_empty() {
            self.guard_failed = true;
        }
        #[cfg(any(target_os = "linux", target_os = "android"))]
        if self.view.is_none() {
            self.guard_failed = true;
            static VIEW_WARNING: std::sync::atomic::AtomicBool =
                std::sync::atomic::AtomicBool::new(false);
            if !VIEW_WARNING.swap(true, std::sync::atomic::Ordering::Relaxed) {
                log::error!("Vulkan protected memory sync unavailable: fastmem view was not created");
            }
        }
        #[cfg(any(target_os = "linux", target_os = "android"))]
        for alias in aliases {
            if self.view.as_ref().is_some_and(|view| !view.protect(alias, PAGE_SIZE)) {
                log::error!("fastmem could not protect guarded page at 0x{alias:08X}");
                self.guard_failed = true;
            }
        }
    }

    pub(crate) fn guard_gpu_range(&mut self, addr: VAddr, len: u32) {
        if len == 0 {
            return;
        }
        let Some(paddr) = self.physical_address(addr) else {
            log::error!("Vulkan tried to guard unmapped guest address 0x{addr:08X}");
            self.guard_failed = true;
            return;
        };
        let end = paddr as u64 + len as u64;
        let mut page = paddr & !PAGE_MASK;
        while (page as u64) < end {
            self.protect_physical_page(page);
            page = page.saturating_add(PAGE_SIZE);
            if page == u32::MAX & !PAGE_MASK {
                break;
            }
        }
    }

    pub fn sync_guarded(&self, vaddr: VAddr, len: u32) -> bool {
        #[cfg(any(target_os = "linux", target_os = "android"))]
        if let Some(view) = &self.view {
            let mut page = vaddr & !PAGE_MASK;
            let end = vaddr as u64 + len as u64;
            while (page as u64) < end {
                if view.is_guarded(page) {
                    if !view.sync_guarded(page, PAGE_SIZE)
                        || !view.unprotect(page, PAGE_SIZE)
                    {
                        return false;
                    }
                }
                page = page.saturating_add(PAGE_SIZE);
                if page == u32::MAX & !PAGE_MASK {
                    break;
                }
            }
        }
        true
    }

    pub fn unprotect_guarded(&mut self, vaddr: VAddr, len: u32) -> bool {
        let Some(paddr) = self.physical_address(vaddr) else {
            return false;
        };
        let first = paddr & !PAGE_MASK;
        let end = paddr as u64 + len.max(1) as u64;
        let mut page = first;
        while (page as u64) < end {
            self.guarded_physical_pages.remove(&page);
            let aliases: Vec<VAddr> = self
                .mappings
                .values()
                .filter_map(|mapping| {
                    let offset = page.checked_sub(mapping.paddr)?;
                    (offset < mapping.size).then_some(mapping.base + offset)
                })
                .collect();
            #[cfg(any(target_os = "linux", target_os = "android"))]
            for alias in aliases {
                if self.view.as_ref().is_some_and(|view| !view.unprotect(alias, PAGE_SIZE)) {
                    log::error!("fastmem could not unprotect synchronized page at 0x{alias:08X}");
                    return false;
                }
            }
            page = page.saturating_add(PAGE_SIZE);
            if page == u32::MAX & !PAGE_MASK {
                break;
            }
        }
        true
    }

    pub fn guard_failed(&self) -> bool {
        self.guard_failed
    }

    pub fn clear_guards(&mut self) {
        let pages: Vec<u32> = self.guarded_physical_pages.iter().copied().collect();
        for page in pages {
            let aliases: Vec<VAddr> = self
                .mappings
                .values()
                .filter_map(|mapping| {
                    let offset = page.checked_sub(mapping.paddr)?;
                    (offset < mapping.size).then_some(mapping.base + offset)
                })
                .collect();
            #[cfg(any(target_os = "linux", target_os = "android"))]
            for alias in aliases {
                if self.view.as_ref().is_some_and(|view| !view.unprotect(alias, PAGE_SIZE)) {
                    log::error!("fastmem could not clear guarded page at 0x{alias:08X}");
                }
            }
        }
        self.guarded_physical_pages.clear();
        self.guard_failed = false;
    }

    fn sync_cpu_access(&self, vaddr: VAddr, len: u32) {
        if !self.sync_guarded(vaddr, len) {
            panic!("Vulkan guest-memory synchronization failed at 0x{vaddr:08X}");
        }
    }

    /// maps size bytes of physical memory at vaddr.
    pub fn map(
        &mut self,
        vaddr: VAddr,
        paddr: u32,
        size: u32,
        permission: Permission,
        state: MemoryState,
    ) {
        // services hand out blocks sized to their contents rather than to a
        // page, so round up rather than refusing.
        let vaddr = vaddr & !PAGE_MASK;
        let size = (size + PAGE_MASK) & !PAGE_MASK;

        for page in 0..size / PAGE_SIZE {
            let page_vaddr = vaddr + page * PAGE_SIZE;
            let page_paddr = paddr + page * PAGE_SIZE;
            let Some(host) = self.phys.host_slice_mut(page_paddr, PAGE_SIZE) else {
                log::error!("map: no physical memory at 0x{page_paddr:08X}");
                continue;
            };
            let ptr = host.as_mut_ptr();
            let index = (page_vaddr >> PAGE_BITS) as usize;
            if permission.contains(Permission::READ) {
                self.read_table[index] = ptr;
            }
            if permission.contains(Permission::WRITE) {
                self.write_table[index] = ptr;
            }
        }

        #[cfg(any(target_os = "linux", target_os = "android"))]
        if let Some(view) = &self.view {
            match self.phys.backing(paddr, size) {
                Some((fd, offset)) => {
                    if !view.map(vaddr, size, fd, offset) {
                        log::error!("map: the fastmem view could not map 0x{vaddr:08X}");
                    }
                }
                None => view.unmap(vaddr, size),
            }
            for page in 0..size / PAGE_SIZE {
                let page_vaddr = vaddr + page * PAGE_SIZE;
                let page_paddr = paddr + page * PAGE_SIZE;
                let canonical = self.gpu_address(page_paddr).unwrap_or(page_vaddr);
                view.set_translation(page_vaddr, canonical);
                if self.guarded_physical_pages.contains(&(page_paddr & !PAGE_MASK))
                    && !view.protect(page_vaddr, PAGE_SIZE)
                {
                    log::error!("fastmem could not protect mapped alias at 0x{page_vaddr:08X}");
                    self.guard_failed = true;
                }
            }
        }

        self.mappings.insert(
            vaddr,
            Mapping {
                base: vaddr,
                size,
                paddr,
                permission,
                state,
            },
        );
    }

    /// maps the physical pages behind source at destination as well, so
    /// both addresses name the same memory.
    pub fn mirror(&mut self, destination: VAddr, source: VAddr, size: u32) -> bool {
        let size = (size + PAGE_MASK) & !PAGE_MASK;
        let mut done = 0;
        while done < size {
            let from = source + done;
            let Some(mapping) = self.mapping_at(from).copied() else {
                log::warn!("mirror: source 0x{from:08X} is not mapped");
                return false;
            };
            let offset = from - mapping.base;
            let chunk = (mapping.size - offset).min(size - done);
            self.map(
                destination + done,
                mapping.paddr + offset,
                chunk,
                mapping.permission | Permission::RW,
                MemoryState::Alias,
            );
            done += chunk;
        }
        true
    }

    pub fn unmap(&mut self, vaddr: VAddr, size: u32) {
        if !self.sync_guarded(vaddr, size) {
            panic!("Vulkan guest-memory synchronization failed before unmapping 0x{vaddr:08X}");
        }
        #[cfg(any(target_os = "linux", target_os = "android"))]
        if let Some(view) = &self.view {
            view.unmap(vaddr, size);
        }
        for page in 0..size / PAGE_SIZE {
            let index = ((vaddr + page * PAGE_SIZE) >> PAGE_BITS) as usize;
            self.read_table[index] = std::ptr::null_mut();
            self.write_table[index] = std::ptr::null_mut();
        }
        self.mappings.retain(|_, m| {
            !(m.base >= vaddr && m.base + m.size <= vaddr.wrapping_add(size))
        });
    }

    pub fn mapping_at(&self, vaddr: VAddr) -> Option<&Mapping> {
        self.mappings
            .range(..=vaddr)
            .next_back()
            .map(|(_, m)| m)
            .filter(|m| vaddr < m.base.wrapping_add(m.size))
    }

    /// svcQueryMemory, describes the mapping containing vaddr, or the free
    /// gap it sits in.
    pub fn query(&self, vaddr: VAddr) -> MemoryInfo {
        if let Some(m) = self.mapping_at(vaddr) {
            return MemoryInfo {
                base: m.base,
                size: m.size,
                permission: m.permission.bits(),
                state: m.state as u32,
            };
        }

        // report the free gap between the surrounding mappings, which is what
        // allocators walking the address space expect.
        let start = self
            .mappings
            .range(..=vaddr)
            .next_back()
            .map(|(_, m)| m.base.wrapping_add(m.size))
            .unwrap_or(0);
        let end = self
            .mappings
            .range(vaddr..)
            .next()
            .map(|(&base, _)| base)
            .unwrap_or(0xFFFF_F000);

        MemoryInfo {
            base: start,
            size: end.wrapping_sub(start),
            permission: 0,
            state: MemoryState::Free as u32,
        }
    }

    pub fn mappings(&self) -> impl Iterator<Item = &Mapping> {
        self.mappings.values()
    }

    /// writes a word to any mapped page, whatever its permissions say.
    pub fn write32_privileged(&mut self, vaddr: VAddr, value: u32) -> bool {
        let offset = (vaddr & PAGE_MASK) as usize;
        if offset > PAGE_SIZE as usize - 4 {
            // straddles a page, fall back to the byte path, which resolves
            // each page separately.
            let bytes = value.to_le_bytes();
            for (i, byte) in bytes.iter().enumerate() {
                let address = vaddr.wrapping_add(i as u32);
                let ptr = self.read_table[(address >> PAGE_BITS) as usize];
                if ptr.is_null() {
                    return false;
                }
                // SAFETY: a non-null entry points at a live PAGE_SIZE slice.
                unsafe { *ptr.add((address & PAGE_MASK) as usize) = *byte };
            }
            return true;
        }

        let ptr = self.read_table[(vaddr >> PAGE_BITS) as usize];
        if ptr.is_null() {
            return false;
        }
        // SAFETY: as above, and the offset is within the page.
        unsafe {
            std::ptr::copy_nonoverlapping(value.to_le_bytes().as_ptr(), ptr.add(offset), 4);
        }
        true
    }

    /// true when instructions may be fetched from vaddr.
    pub fn is_executable(&self, vaddr: VAddr) -> bool {
        !self.read_table[(vaddr >> PAGE_BITS) as usize].is_null()
    }

    /// true when every page in the range is mapped and readable.
    pub fn is_readable(&self, vaddr: VAddr, size: u32) -> bool {
        (0..size.div_ceil(PAGE_SIZE)).all(|page| {
            let index = ((vaddr.wrapping_add(page * PAGE_SIZE)) >> PAGE_BITS) as usize;
            !self.read_table[index].is_null()
        })
    }

    // -- bulk access --------------------------------------------------------

    /// copies a block of guest memory out, page by page so it can straddle
    /// mappings. Bytes from unmapped pages read as zero.
    pub fn read_bytes(&mut self, vaddr: VAddr, out: &mut [u8]) {
        if !self.sync_guarded(vaddr, out.len() as u32) {
            panic!("Vulkan guest-memory synchronization failed before CPU read at 0x{vaddr:08X}");
        }
        if !self.read_bytes_quiet(vaddr, out) {
            self.note_fault(vaddr);
        }
    }

    /// read_bytes without noting faults, for the GPU thread, which reads
    /// while the CPU's thread notes its own. false when a page was unmapped.
    pub fn read_bytes_quiet(&self, vaddr: VAddr, out: &mut [u8]) -> bool {
        let mut mapped = true;
        let mut done = 0usize;
        while done < out.len() {
            let addr = vaddr.wrapping_add(done as u32);
            let offset = (addr & PAGE_MASK) as usize;
            let chunk = (PAGE_SIZE as usize - offset).min(out.len() - done);
            match self.page_read(addr) {
                Some(page) => out[done..done + chunk]
                    .copy_from_slice(&page[offset..offset + chunk]),
                None => {
                    mapped = false;
                    out[done..done + chunk].fill(0);
                }
            }
            done += chunk;
        }
        mapped
    }

    pub fn write_bytes(&mut self, vaddr: VAddr, data: &[u8]) {
        if !self.sync_guarded(vaddr, data.len() as u32) {
            panic!("Vulkan guest-memory synchronization failed before CPU write at 0x{vaddr:08X}");
        }
        if !self.write_bytes_quiet(vaddr, data) {
            self.note_fault(vaddr);
        }
    }

    /// write_bytes without noting faults, false when a page was unmapped.
    pub fn write_bytes_quiet(&mut self, vaddr: VAddr, data: &[u8]) -> bool {
        if self.gpu_reads(vaddr) {
            zakuro_gpu::journal::note(vaddr, data.len() as u32);
        }
        let mut mapped = true;
        let mut done = 0usize;
        while done < data.len() {
            let addr = vaddr.wrapping_add(done as u32);
            let offset = (addr & PAGE_MASK) as usize;
            let chunk = (PAGE_SIZE as usize - offset).min(data.len() - done);
            match self.page_write(addr) {
                Some(page) => page[offset..offset + chunk]
                    .copy_from_slice(&data[done..done + chunk]),
                None => mapped = false,
            }
            done += chunk;
        }
        mapped
    }

    /// writes straight to physical memory, bypassing the page table and its
    /// permissions.
    pub fn write_physical(&mut self, paddr: u32, data: &[u8]) -> bool {
        self.note_physical(paddr, data.len() as u32);
        if !self.sync_physical_access(paddr, data.len() as u32) {
            panic!("Vulkan guest-memory synchronization failed before physical write at 0x{paddr:08X}");
        }
        match self.phys.host_slice_mut(paddr, data.len() as u32) {
            Some(slice) => {
                slice.copy_from_slice(data);
                true
            }
            None => {
                log::error!(
                    "write of {} bytes to unbacked physical address 0x{paddr:08X}",
                    data.len()
                );
                false
            }
        }
    }

    /// reads straight from physical memory, zeroes where nothing backs it.
    pub fn read_physical(&mut self, paddr: u32, out: &mut [u8]) -> bool {
        if !self.sync_physical_access(paddr, out.len() as u32) {
            panic!("Vulkan guest-memory synchronization failed before physical read at 0x{paddr:08X}");
        }
        match self.phys.host_slice_mut(paddr, out.len() as u32) {
            Some(slice) => {
                out.copy_from_slice(slice);
                true
            }
            None => {
                out.fill(0);
                false
            }
        }
    }

    /// zeroes a physical range, for BSS and freshly allocated pages.
    pub fn zero_physical(&mut self, paddr: u32, size: u32) -> bool {
        self.note_physical(paddr, size);
        if !self.sync_physical_access(paddr, size) {
            panic!("Vulkan guest-memory synchronization failed before physical clear at 0x{paddr:08X}");
        }
        let zeroed = self.phys.zero(paddr, size);
        if !zeroed {
            log::error!("zeroing unbacked physical address 0x{paddr:08X}");
        }
        zeroed
    }

    /// reads a NUL-terminated ASCII string, capped so a corrupt pointer cannot
    /// make us read forever.
    pub fn read_cstring(&mut self, vaddr: VAddr, max: usize) -> String {
        let mut bytes = Vec::new();
        for i in 0..max {
            let b = self.read8(vaddr.wrapping_add(i as u32));
            if b == 0 {
                break;
            }
            bytes.push(b);
        }
        String::from_utf8_lossy(&bytes).into_owned()
    }

    #[inline(always)]
    fn page_read(&self, addr: VAddr) -> Option<&[u8]> {
        let ptr = self.read_table[(addr >> PAGE_BITS) as usize];
        if ptr.is_null() {
            return None;
        }
        // SAFETY: a non-null entry was installed by map from a live slice of
        // phys that is exactly PAGE_SIZE long.
        Some(unsafe { std::slice::from_raw_parts(ptr, PAGE_SIZE as usize) })
    }

    #[inline(always)]
    fn page_write(&mut self, addr: VAddr) -> Option<&mut [u8]> {
        let ptr = self.write_table[(addr >> PAGE_BITS) as usize];
        if ptr.is_null() {
            return None;
        }
        // SAFETY: as above, and &mut self means no other borrow is live.
        Some(unsafe { std::slice::from_raw_parts_mut(ptr, PAGE_SIZE as usize) })
    }

    /// the read and write page tables, a host pointer per 4 KiB page or
    /// null, for code that reads memory without going through the bus.
    pub fn page_tables(&self) -> (*const *mut u8, *const *mut u8) {
        (self.read_table.as_ptr(), self.write_table.as_ptr())
    }

    fn note_fault(&mut self, addr: VAddr) {
        let page = addr & !PAGE_MASK;
        let count = self.faults.entry(page).or_insert(0);
        *count += 1;
        if *count == 1 {
            self.new_fault = Some(addr);
        }
    }

    /// unmapped pages touched so far, for the diagnostics overlay.
    pub fn fault_summary(&self) -> Vec<(VAddr, u32)> {
        self.faults.iter().map(|(&a, &c)| (a, c)).collect()
    }
}

// ---------------------------------------------------------------------------
// The CPU-facing bus
// ---------------------------------------------------------------------------

impl Bus for Memory {
    /// other cores' code running beside, unlocked: the host's own atomics on
    /// the view, as the recompiled code's strex.
    fn store_exclusive(&mut self, addr: u32, size: u32, expected: u64, value: u64) -> bool {
        use std::sync::atomic::{AtomicU16, AtomicU32, AtomicU64, AtomicU8, Ordering::SeqCst};
        let base = self.fastmem();
        if !crate::dual::any_active() || base.is_null() || addr % [4, 8, 1, 2][size as usize & 3] != 0 {
            return zakuro_cpu::store_exclusive_plain(self, addr, size, expected, value);
        }

        // SAFETY: an aligned guest address in the host's view of it
        unsafe {
            let at = base.add(addr as usize);
            match size {
                0 => AtomicU32::from_ptr(at as *mut u32).compare_exchange(expected as u32, value as u32, SeqCst, SeqCst).is_ok(),
                1 => AtomicU64::from_ptr(at as *mut u64).compare_exchange(expected, value, SeqCst, SeqCst).is_ok(),
                2 => AtomicU8::from_ptr(at).compare_exchange(expected as u8, value as u8, SeqCst, SeqCst).is_ok(),
                _ => AtomicU16::from_ptr(at as *mut u16).compare_exchange(expected as u16, value as u16, SeqCst, SeqCst).is_ok(),
            }
        }
    }

    #[inline(always)]
    fn read8(&mut self, addr: u32) -> u8 {
        self.sync_cpu_access(addr, 1);
        match self.page_read(addr) {
            Some(page) => page[(addr & PAGE_MASK) as usize],
            None => {
                self.note_fault(addr);
                0
            }
        }
    }

    #[inline(always)]
    fn read16(&mut self, addr: u32) -> u16 {
        self.sync_cpu_access(addr, 2);
        let offset = (addr & PAGE_MASK) as usize;
        if offset <= PAGE_SIZE as usize - 2 {
            match self.page_read(addr) {
                Some(page) => u16::from_le_bytes([page[offset], page[offset + 1]]),
                None => {
                    self.note_fault(addr);
                    0
                }
            }
        } else {
            // straddles a page boundary.
            let mut buf = [0u8; 2];
            self.read_bytes(addr, &mut buf);
            u16::from_le_bytes(buf)
        }
    }

    #[inline(always)]
    fn read32(&mut self, addr: u32) -> u32 {
        self.sync_cpu_access(addr, 4);
        let offset = (addr & PAGE_MASK) as usize;
        if offset <= PAGE_SIZE as usize - 4 {
            match self.page_read(addr) {
                Some(page) => u32::from_le_bytes([
                    page[offset],
                    page[offset + 1],
                    page[offset + 2],
                    page[offset + 3],
                ]),
                None => {
                    self.note_fault(addr);
                    0
                }
            }
        } else {
            let mut buf = [0u8; 4];
            self.read_bytes(addr, &mut buf);
            u32::from_le_bytes(buf)
        }
    }

    #[inline(always)]
    fn write8(&mut self, addr: u32, value: u8) {
        self.sync_cpu_access(addr, 1);
        match self.page_write(addr) {
            Some(page) => page[(addr & PAGE_MASK) as usize] = value,
            None => self.note_fault(addr),
        }
    }

    #[inline(always)]
    fn write16(&mut self, addr: u32, value: u16) {
        self.sync_cpu_access(addr, 2);
        let offset = (addr & PAGE_MASK) as usize;
        if offset <= PAGE_SIZE as usize - 2 {
            match self.page_write(addr) {
                Some(page) => page[offset..offset + 2].copy_from_slice(&value.to_le_bytes()),
                None => self.note_fault(addr),
            }
        } else {
            self.write_bytes(addr, &value.to_le_bytes());
        }
    }

    #[inline(always)]
    fn write32(&mut self, addr: u32, value: u32) {
        self.sync_cpu_access(addr, 4);
        let offset = (addr & PAGE_MASK) as usize;
        if offset <= PAGE_SIZE as usize - 4 {
            match self.page_write(addr) {
                Some(page) => page[offset..offset + 4].copy_from_slice(&value.to_le_bytes()),
                None => self.note_fault(addr),
            }
        } else {
            self.write_bytes(addr, &value.to_le_bytes());
        }
    }

}

#[cfg(all(test, any(target_os = "linux", target_os = "android")))]
mod fastmem_tests {
    use super::*;

    #[test]
    fn gpu_guard_protects_every_mapped_physical_alias() {
        let linear_base = zakuro_common::memory_map::linear_heap_base(false);
        let mut memory = Memory::new(false, 0).with_linear_base(linear_base);
        let block = memory.phys.allocate(MemoryRegion::Base, PAGE_SIZE).unwrap();
        let canonical = linear_base + block.addr - FCRAM_PADDR;
        let alias = 0x1000_0000;
        memory.map(canonical, block.addr, PAGE_SIZE, Permission::RW, MemoryState::Alias);
        memory.map(alias, block.addr, PAGE_SIZE, Permission::RW, MemoryState::Alias);

        memory.guard_gpu_range(canonical, PAGE_SIZE);

        let view = memory.view.as_ref().expect("fastmem view");
        assert!(view.is_guarded(canonical));
        assert!(view.is_guarded(alias));
        assert!(!memory.guard_failed());

        memory.clear_guards();
        let view = memory.view.as_ref().expect("fastmem view");
        assert!(!view.is_guarded(canonical));
        assert!(!view.is_guarded(alias));
    }

    #[test]
    fn unmapped_gpu_page_uses_targeted_sync_on_physical_access() {
        let linear_base = zakuro_common::memory_map::linear_heap_base(false);
        let mut memory = Memory::new(false, 0).with_linear_base(linear_base);
        let block = memory.phys.allocate(MemoryRegion::Base, PAGE_SIZE).unwrap();
        let canonical = linear_base + block.addr - FCRAM_PADDR;
        let sync = std::sync::Arc::new(fastmem::FaultSync::new());
        memory.set_fault_sync(Some(sync.clone()));

        memory.guard_gpu_range(canonical, PAGE_SIZE);

        assert!(!memory.guard_failed());
        let worker_sync = sync.clone();
        let worker = std::thread::spawn(move || {
            let request = worker_sync.wait_request().expect("sync worker is running");
            worker_sync.complete(true);
            request
        });
        assert!(memory.sync_physical_access(block.addr, PAGE_SIZE));
        assert_eq!(worker.join().unwrap(), (canonical, PAGE_SIZE));
        assert!(!memory
            .guarded_physical_pages
            .contains(&(block.addr & !PAGE_MASK)));
    }
}
