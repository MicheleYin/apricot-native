//! the guest's whole address space as one stretch of the host's, each
//! guest address at its own offset from the start, so recompiled code reaches
//! memory with one load or store instead of a page table walk. pages the
//! guest has not mapped fault, and the handler puts a page of zeros there,
//! which is what reading unmapped memory gives anyway.

use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::Arc;

/// 4 GiB and a page, an access at the very top may run past the end.
const SPAN: usize = (1 << 32) + 0x1000;
const PAGE_SIZE: usize = 0x1000;
const PAGE_COUNT: usize = SPAN / PAGE_SIZE;
/// views at once, tests make many.
const SLOTS: usize = 64;

static VIEWS: [AtomicUsize; SLOTS] = [const { AtomicUsize::new(0) }; SLOTS];
static GUARDS: [AtomicUsize; SLOTS] = [const { AtomicUsize::new(0) }; SLOTS];
static TRANSLATIONS: [AtomicUsize; SLOTS] = [const { AtomicUsize::new(0) }; SLOTS];
static SYNCS: [AtomicUsize; SLOTS] = [const { AtomicUsize::new(0) }; SLOTS];
/// how many unmapped pages the code touched.
pub static FAULTS: AtomicUsize = AtomicUsize::new(0);

/// the fault handler there was before ours, for faults that are not ours.
static mut PREVIOUS: Option<libc::sigaction> = None;

/// One synchronous request may be outstanding because Vulkan mode runs one
/// emulated CPU thread; the signal handler only publishes atomics and waits
/// on the futex while the GPU worker performs the Vulkan work.
pub struct FaultSync {
    state: std::sync::atomic::AtomicU32,
    addr: std::sync::atomic::AtomicU32,
    len: std::sync::atomic::AtomicU32,
    succeeded: std::sync::atomic::AtomicBool,
    stopping: std::sync::atomic::AtomicBool,
}

const SYNC_IDLE: u32 = 0;
const SYNC_REQUESTED: u32 = 1;
const SYNC_RUNNING: u32 = 2;
const SYNC_DONE: u32 = 3;

impl FaultSync {
    pub fn new() -> Self {
        Self {
            state: std::sync::atomic::AtomicU32::new(SYNC_IDLE),
            addr: std::sync::atomic::AtomicU32::new(0),
            len: std::sync::atomic::AtomicU32::new(0),
            succeeded: std::sync::atomic::AtomicBool::new(false),
            stopping: std::sync::atomic::AtomicBool::new(false),
        }
    }

    pub fn request(&self, addr: u32, len: u32) -> bool {
        loop {
            let state = self.state.load(Ordering::Acquire);
            if state == SYNC_IDLE
                && self
                    .state
                    .compare_exchange(
                        SYNC_IDLE,
                        SYNC_RUNNING,
                        Ordering::AcqRel,
                        Ordering::Acquire,
                    )
                    .is_ok()
            {
                break;
            }
            futex_wait(&self.state, state);
        }

        self.addr.store(addr, Ordering::Relaxed);
        self.len.store(len, Ordering::Relaxed);
        self.succeeded.store(false, Ordering::Relaxed);
        self.state.store(SYNC_REQUESTED, Ordering::Release);
        futex_wake(&self.state);

        loop {
            let state = self.state.load(Ordering::Acquire);
            if state == SYNC_DONE {
                let succeeded = self.succeeded.load(Ordering::Acquire);
                self.state.store(SYNC_IDLE, Ordering::Release);
                futex_wake(&self.state);
                return succeeded;
            }
            futex_wait(&self.state, state);
        }
    }

    pub fn wait_request(&self) -> Option<(u32, u32)> {
        loop {
            if self.stopping.load(Ordering::Acquire) {
                return None;
            }
            let state = self.state.load(Ordering::Acquire);
            if state == SYNC_REQUESTED {
                if self
                    .state
                    .compare_exchange(
                        SYNC_REQUESTED,
                        SYNC_RUNNING,
                        Ordering::AcqRel,
                        Ordering::Acquire,
                    )
                    .is_ok()
                {
                    return Some((
                        self.addr.load(Ordering::Relaxed),
                        self.len.load(Ordering::Relaxed),
                    ));
                }
                continue;
            }
            futex_wait(&self.state, state);
        }
    }

    pub fn complete(&self, succeeded: bool) {
        self.succeeded.store(succeeded, Ordering::Relaxed);
        self.state.store(SYNC_DONE, Ordering::Release);
        futex_wake(&self.state);
    }

    pub fn stop(&self) {
        self.stopping.store(true, Ordering::Release);
        futex_wake(&self.state);
    }
}

impl Default for FaultSync {
    fn default() -> Self {
        Self::new()
    }
}

#[inline]
fn futex_wait(word: &std::sync::atomic::AtomicU32, expected: u32) {
    unsafe {
        libc::syscall(
            libc::SYS_futex,
            word as *const _ as *const u32,
            128,
            expected,
            std::ptr::null::<libc::timespec>(),
        );
    }
}

#[inline]
fn futex_wake(word: &std::sync::atomic::AtomicU32) {
    unsafe {
        libc::syscall(
            libc::SYS_futex,
            word as *const _ as *const u32,
            129,
            i32::MAX,
        );
    }
}

pub struct View {
    base: *mut u8,
    slot: usize,
    guards: Box<[std::sync::atomic::AtomicU8]>,
    translations: Box<[std::sync::atomic::AtomicU32]>,
    sync: Option<Arc<FaultSync>>,
}

impl View {
    /// a view with nothing mapped, none when the host cannot have one.
    pub fn new() -> Option<View> {
        install();
        // SAFETY: a reservation of address space only, checked
        let base = unsafe {
            libc::mmap(
                std::ptr::null_mut(),
                SPAN,
                libc::PROT_NONE,
                libc::MAP_PRIVATE | libc::MAP_ANONYMOUS | libc::MAP_NORESERVE,
                -1,
                0,
            )
        };
        if base == libc::MAP_FAILED {
            return None;
        }
        let base = base as *mut u8;
        let Some(slot) = VIEWS.iter().position(|view| view.compare_exchange(0, base as usize, Ordering::AcqRel, Ordering::Acquire).is_ok()) else {
            // SAFETY: the reservation just made
            unsafe { libc::munmap(base as *mut libc::c_void, SPAN) };
            return None;
        };
        let guards = (0..PAGE_COUNT)
            .map(|_| std::sync::atomic::AtomicU8::new(0))
            .collect::<Vec<_>>()
            .into_boxed_slice();
        let translations = (0..PAGE_COUNT)
            .map(|_| std::sync::atomic::AtomicU32::new(0))
            .collect::<Vec<_>>()
            .into_boxed_slice();
        GUARDS[slot].store(guards.as_ptr() as usize, Ordering::Release);
        TRANSLATIONS[slot].store(translations.as_ptr() as usize, Ordering::Release);
        Some(View { base, slot, guards, translations, sync: None })
    }

    pub fn base(&self) -> *mut u8 {
        self.base
    }

    pub fn set_fault_sync(&mut self, sync: Option<Arc<FaultSync>>) {
        self.sync = sync;
        SYNCS[self.slot].store(
            self.sync.as_ref().map_or(0, |sync| Arc::as_ptr(sync) as usize),
            Ordering::Release,
        );
    }

    pub fn protect(&self, vaddr: u32, size: u32) -> bool {
        self.protect_with(vaddr, size, true)
    }

    pub fn unprotect(&self, vaddr: u32, size: u32) -> bool {
        self.protect_with(vaddr, size, false)
    }

    pub fn is_guarded(&self, vaddr: u32) -> bool {
        self.guards[(vaddr as usize) / PAGE_SIZE].load(Ordering::Acquire) == 1
    }

    pub fn set_translation(&self, vaddr: u32, canonical: u32) {
        self.translations[(vaddr as usize) / PAGE_SIZE].store(canonical, Ordering::Release);
    }

    pub fn sync_guarded(&self, vaddr: u32, len: u32) -> bool {
        if !self.is_guarded(vaddr) {
            return true;
        }
        let index = (vaddr as usize) / PAGE_SIZE;
        let canonical = self.translations[index].load(Ordering::Acquire);
        self.sync
            .as_ref()
            .is_some_and(|sync| {
                sync.request(
                    if canonical == 0 { vaddr & !0xFFF } else { canonical },
                    len.max(PAGE_SIZE as u32),
                )
            })
    }

    pub fn request_sync(&self, vaddr: u32, len: u32) -> bool {
        self.sync
            .as_ref()
            .is_some_and(|sync| sync.request(vaddr, len.max(PAGE_SIZE as u32)))
    }

    fn protect_with(&self, vaddr: u32, size: u32, protect: bool) -> bool {
        if size == 0 {
            return true;
        }
        let start = (vaddr as usize) & !(PAGE_SIZE - 1);
        let end = (vaddr as usize).saturating_add(size as usize).div_ceil(PAGE_SIZE) * PAGE_SIZE;
        if end > SPAN {
            return false;
        }
        let first = start / PAGE_SIZE;
        let last = end / PAGE_SIZE;
        if protect {
            for page in first..last {
                self.guards[page].store(2, Ordering::Release);
            }
        }
        // SAFETY: the range is inside the reservation owned by this view.
        let result = unsafe {
            libc::mprotect(
                self.base.add(start) as *mut libc::c_void,
                end - start,
                if protect {
                    libc::PROT_NONE
                } else {
                    libc::PROT_READ | libc::PROT_WRITE
                },
            )
        };
        if result != 0 {
            if protect {
                for page in first..last {
                    self.guards[page].store(1, Ordering::Release);
                }
            }
            return false;
        }
        for page in first..last {
            self.guards[page].store(if protect { 1 } else { 0 }, Ordering::Release);
        }
        true
    }

    /// size bytes of the shared file from offset at vaddr.
    pub fn map(&self, vaddr: u32, size: u32, fd: i32, offset: u64) -> bool {
        // SAFETY: inside the reservation, which only this view uses
        let mapped = unsafe {
            libc::mmap(
                self.base.add(vaddr as usize) as *mut libc::c_void,
                size as usize,
                libc::PROT_READ | libc::PROT_WRITE,
                libc::MAP_SHARED | libc::MAP_FIXED,
                fd,
                offset as libc::off_t,
            )
        };
        mapped != libc::MAP_FAILED
    }

    /// leaves size bytes at vaddr unmapped again.
    pub fn unmap(&self, vaddr: u32, size: u32) {
        let start = (vaddr as usize) & !(PAGE_SIZE - 1);
        let end = (vaddr as usize).saturating_add(size as usize).div_ceil(PAGE_SIZE) * PAGE_SIZE;
        if end <= SPAN {
            for page in start / PAGE_SIZE..end / PAGE_SIZE {
                self.guards[page].store(0, Ordering::Release);
                self.translations[page].store(0, Ordering::Release);
            }
        }
        // SAFETY: as in map
        unsafe {
            libc::mmap(
                self.base.add(vaddr as usize) as *mut libc::c_void,
                size as usize,
                libc::PROT_NONE,
                libc::MAP_PRIVATE | libc::MAP_ANONYMOUS | libc::MAP_FIXED | libc::MAP_NORESERVE,
                -1,
                0,
            );
        }
    }
}

impl Drop for View {
    fn drop(&mut self) {
        SYNCS[self.slot].store(0, Ordering::Release);
        GUARDS[self.slot].store(0, Ordering::Release);
        TRANSLATIONS[self.slot].store(0, Ordering::Release);
        VIEWS[self.slot].store(0, Ordering::Release);
        // SAFETY: the reservation View::new made
        unsafe { libc::munmap(self.base as *mut libc::c_void, SPAN) };
    }
}

fn install() {
    static ONCE: std::sync::Once = std::sync::Once::new();
    ONCE.call_once(|| {
        // SAFETY: installing a handler, the old one kept for the rest
        unsafe {
            let mut action: libc::sigaction = std::mem::zeroed();
            action.sa_sigaction = on_fault as *const () as usize;
            action.sa_flags = libc::SA_SIGINFO | libc::SA_ONSTACK | libc::SA_NODEFER;
            libc::sigemptyset(&mut action.sa_mask);
            let mut old: libc::sigaction = std::mem::zeroed();
            if libc::sigaction(libc::SIGSEGV, &action, &mut old) == 0 {
                PREVIOUS = Some(old);
            }
        }
    });
}

extern "C" fn on_fault(signal: libc::c_int, info: *mut libc::siginfo_t, context: *mut libc::c_void) {
    // SAFETY: the kernel hands a valid siginfo, and only async-signal-safe
    // calls follow
    unsafe {
        let address = (*info).si_addr() as usize;
        for (slot, view) in VIEWS.iter().enumerate() {
            let base = view.load(Ordering::Acquire);
            if base != 0 && (base..base + SPAN).contains(&address) {
                let page = address & !0xFFF;
                let guards = GUARDS[slot].load(Ordering::Acquire) as *const std::sync::atomic::AtomicU8;
                if !guards.is_null() {
                    let guest_page = (page - base) / PAGE_SIZE;
                    let state = (*guards.add(guest_page)).load(Ordering::Acquire);
                    if state != 0 {
                        while (*guards.add(guest_page)).load(Ordering::Acquire) == 2 {
                            std::hint::spin_loop();
                        }
                        if (*guards.add(guest_page)).load(Ordering::Acquire) == 1 {
                            let sync = SYNCS[slot].load(Ordering::Acquire) as *const FaultSync;
                            let translations = TRANSLATIONS[slot].load(Ordering::Acquire)
                                as *const std::sync::atomic::AtomicU32;
                            let canonical = if translations.is_null() {
                                guest_page as u32 * PAGE_SIZE as u32
                            } else {
                                (*translations.add(guest_page)).load(Ordering::Acquire)
                            };
                            if !sync.is_null()
                                && (*sync).request(
                                    if canonical == 0 { guest_page as u32 * PAGE_SIZE as u32 } else { canonical },
                                    PAGE_SIZE as u32,
                                )
                            {
                                let result = libc::mprotect(
                                    page as *mut libc::c_void,
                                    PAGE_SIZE,
                                    libc::PROT_READ | libc::PROT_WRITE,
                                );
                                if result != 0 {
                                    invoke_previous(signal, info, context);
                                    return;
                                }
                                (*guards.add(guest_page)).store(0, Ordering::Release);
                                return;
                            }
                            invoke_previous(signal, info, context);
                            return;
                        }
                    }
                }
                libc::mmap(
                    page as *mut libc::c_void,
                    PAGE_SIZE,
                    libc::PROT_READ | libc::PROT_WRITE,
                    libc::MAP_PRIVATE | libc::MAP_ANONYMOUS | libc::MAP_FIXED,
                    -1,
                    0,
                );
                FAULTS.fetch_add(1, Ordering::Relaxed);
                return;
            }
        }
        invoke_previous(signal, info, context);
    }
}

unsafe fn invoke_previous(signal: libc::c_int, info: *mut libc::siginfo_t, context: *mut libc::c_void) {
    let previous = std::ptr::addr_of!(PREVIOUS).read();
    match previous {
        Some(old) if old.sa_flags & libc::SA_SIGINFO != 0 && old.sa_sigaction > 1 => {
            let handler: extern "C" fn(libc::c_int, *mut libc::siginfo_t, *mut libc::c_void) = std::mem::transmute(old.sa_sigaction);
            handler(signal, info, context);
        }
        Some(old) if old.sa_sigaction > 1 => {
            let handler: extern "C" fn(libc::c_int) = std::mem::transmute(old.sa_sigaction);
            handler(signal);
        }
        _ => {
            // the default, the fault comes again and ends the process
            let mut action: libc::sigaction = std::mem::zeroed();
            action.sa_sigaction = libc::SIG_DFL;
            libc::sigaction(signal, &action, std::ptr::null_mut());
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn fault_sync_completes_a_page_request() {
        let sync = Arc::new(FaultSync::new());
        let worker_sync = sync.clone();
        let worker = std::thread::spawn(move || {
            let request = worker_sync.wait_request().expect("sync worker is running");
            worker_sync.complete(true);
            request
        });

        assert!(sync.request(0x1234_5000, PAGE_SIZE as u32));
        assert_eq!(worker.join().unwrap(), (0x1234_5000, PAGE_SIZE as u32));
    }

    #[test]
    fn guarded_page_can_be_unprotected() {
        let view = View::new().expect("reserve fastmem");
        let addr = 0x1234_5000;
        assert!(view.protect(addr, PAGE_SIZE as u32));
        assert!(view.is_guarded(addr));
        assert!(view.unprotect(addr, PAGE_SIZE as u32));
        assert!(!view.is_guarded(addr));
    }

    #[test]
    fn fastmem_fault_waits_for_sync_then_retries() {
        let mut view = View::new().expect("reserve fastmem");
        let sync = Arc::new(FaultSync::new());
        view.set_fault_sync(Some(sync.clone()));
        let addr = 0x1234_5000;
        let canonical = 0x3000_5000;
        view.set_translation(addr, canonical);
        assert!(view.protect(addr, PAGE_SIZE as u32));

        let worker_sync = sync.clone();
        let worker = std::thread::spawn(move || {
            let request = worker_sync.wait_request().expect("sync worker is running");
            worker_sync.complete(true);
            request
        });

        // SAFETY: the reserved fastmem range is mapped by the fault handler
        // after the worker completes the guarded-page request.
        unsafe {
            view.base.add(addr as usize).cast::<u32>().write_volatile(0xCAFE_BABE);
            assert_eq!(view.base.add(addr as usize).cast::<u32>().read_volatile(), 0xCAFE_BABE);
        }
        assert_eq!(worker.join().unwrap(), (canonical, PAGE_SIZE as u32));
    }
}
