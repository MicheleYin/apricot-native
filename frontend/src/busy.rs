//! how busy each thread and the GPU were between two log lines.

use std::collections::HashMap;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Arc;
use std::time::Instant;

pub struct Busy {
    ticks: HashMap<String, (String, u64)>,
    since: Instant,
    /// the GPU's load summed, how many reads, and its clock summed in MHz,
    /// and whether there is a load, the H700's giving only the clock.
    gpu: Option<(Arc<(AtomicU64, AtomicU64, AtomicU64)>, bool)>,
}

impl Busy {
    pub fn start() -> Busy {
        // the GPU's devfreq load, "NN@FREQHz", averaged from a read every 100 ms
        let load = std::fs::read_dir("/sys/class/devfreq").ok().and_then(|dirs| {
            dirs.flatten().map(|dir| dir.path()).find(|path| path.to_string_lossy().contains("gpu") && (path.join("load").exists() || path.join("cur_freq").exists()))
        });
        let gpu = load.map(|dir| {
            let loads = dir.join("load").exists();
            let samples = Arc::new((AtomicU64::new(0), AtomicU64::new(0), AtomicU64::new(0)));
            let taken = samples.clone();
            let _ = std::thread::Builder::new().name("gpu-load".into()).spawn(move || loop {
                // the load is of the clock the GPU runs at then, which the
                // part after the @ says: a GPU held at a low clock reads busy
                let sample = if loads {
                    std::fs::read_to_string(dir.join("load")).ok().and_then(|text| {
                        let (load, hz) = text.trim().split_once('@').unwrap_or((text.trim(), ""));
                        Some((load.trim().parse::<u64>().ok()?, hz.trim_end_matches("Hz").trim().parse::<u64>().unwrap_or(0)))
                    })
                } else {
                    std::fs::read_to_string(dir.join("cur_freq")).ok().and_then(|text| Some((0, text.trim().parse::<u64>().ok()?)))
                };
                if let Some((load, hz)) = sample {
                    taken.0.fetch_add(load, Ordering::Relaxed);
                    taken.1.fetch_add(1, Ordering::Relaxed);
                    taken.2.fetch_add(hz / 1_000_000, Ordering::Relaxed);
                }
                std::thread::sleep(std::time::Duration::from_millis(100));
            });
            (samples, loads)
        });
        let mut busy = Busy { ticks: HashMap::new(), since: Instant::now(), gpu };
        let _ = busy.report();
        busy
    }

    /// the busiest threads' share of a core and the GPU's load since the
    /// last report.
    pub fn report(&mut self) -> Vec<String> {
        let seconds = std::mem::replace(&mut self.since, Instant::now()).elapsed().as_secs_f64().max(0.001);
        let mut used = Vec::new();
        for task in std::fs::read_dir("/proc/self/task").into_iter().flatten().flatten() {
            let Ok(stat) = std::fs::read_to_string(task.path().join("stat")) else { continue };
            let Some((head, rest)) = stat.rsplit_once(')') else { continue };
            let name = head.split_once('(').map_or("", |(_, name)| name).to_owned();
            let fields: Vec<&str> = rest.split_whitespace().collect();
            let ticks = fields.get(11).and_then(|t| t.parse::<u64>().ok()).unwrap_or(0) + fields.get(12).and_then(|t| t.parse::<u64>().ok()).unwrap_or(0);
            let tid = task.file_name().to_string_lossy().into_owned();
            let before = self.ticks.insert(tid, (name.clone(), ticks)).map_or(ticks, |(_, before)| before);
            used.push((ticks - before, name));
        }
        used.sort_by_key(|&(ticks, _)| std::cmp::Reverse(ticks));
        let mut out: Vec<String> = used.iter().take(4).map(|(ticks, name)| format!("{name} {:.0}%", *ticks as f64 / seconds)).collect();
        let waited = zakuro_core::GPU_WAITED.swap(0, Ordering::Relaxed) as f64 / 1e6;
        let idle = zakuro_core::GPU_IDLE_WAITED.swap(0, Ordering::Relaxed) as f64 / 1e6;
        let present = zakuro_core::PRESENT_WAITED.swap(0, Ordering::Relaxed) as f64 / 1e6;
        let panel = zakuro_gpu::PANEL_HELD.swap(0, Ordering::Relaxed) as f64 / 1e6;
        out.push(format!("waiting on gpu {:.0}% (idle {:.0}%, present {:.0}%, gpu on panel {:.0}%)", waited / seconds * 100.0, idle / seconds * 100.0, present / seconds * 100.0, panel / seconds * 100.0));
        let panel_jobs = zakuro_core::PRESENT_PANEL_JOBS.swap(0, Ordering::Relaxed);
        let gpu_queue_ms = zakuro_core::PRESENT_GPU_QUEUE_DELAY_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let image_prep_ms = zakuro_core::PRESENT_IMAGE_PREP_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let gles_calls = zakuro_core::PRESENT_GLES_CALLS.swap(0, Ordering::Relaxed);
        let gles_dispatch_ms = zakuro_core::PRESENT_GLES_DISPATCH_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let gles_worker_ms = zakuro_gpu::PANEL_WORK_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let gles_worker_jobs = zakuro_gpu::PANEL_WORKS.swap(0, Ordering::Relaxed);
        let vk_calls = zakuro_core::PRESENT_VULKAN_CALLS.swap(0, Ordering::Relaxed);
        let vk_call_ms = zakuro_core::PRESENT_VULKAN_CALL_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let vk_lock_ms = zakuro_core::PRESENT_VULKAN_LOCK_WAIT_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let vk_primary_ms = zakuro_core::PRESENT_VULKAN_PRIMARY_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let vk_companion_ms = zakuro_core::PRESENT_VULKAN_COMPANION_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let vk_fence_ms = zakuro_core::PRESENT_VULKAN_FENCE_WAIT_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let vk_acquire_ms = zakuro_core::PRESENT_VULKAN_ACQUIRE_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let vk_record_ms = zakuro_core::PRESENT_VULKAN_RECORD_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let vk_submit_ms = zakuro_core::PRESENT_VULKAN_SUBMIT_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let vk_queue_ms = zakuro_core::PRESENT_VULKAN_QUEUE_PRESENT_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        if panel_jobs > 0 || gles_calls > 0 || vk_calls > 0 {
            out.push(format!(
                "present {panel_jobs} jobs: GPU queue {gpu_queue_ms:.1} ms, image prep {image_prep_ms:.1} ms; GLES {gles_calls} calls dispatch {gles_dispatch_ms:.1} ms, worker {gles_worker_ms:.1} ms/{gles_worker_jobs} jobs; Vulkan {vk_calls} calls {vk_call_ms:.1} ms (lock {vk_lock_ms:.1}, primary {vk_primary_ms:.1}, companion {vk_companion_ms:.1}; fence {vk_fence_ms:.1}, acquire {vk_acquire_ms:.1}, record {vk_record_ms:.1}, submit {vk_submit_ms:.1}, queue-present {vk_queue_ms:.1} ms)"
            ));
        }
        let sync_jobs = zakuro_core::VULKAN_SYNC_JOBS.swap(0, Ordering::Relaxed);
        let sync_work = zakuro_core::VULKAN_SYNC_WORK_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let sync_flushes = zakuro_core::VULKAN_SYNC_FLUSHES.swap(0, Ordering::Relaxed);
        let sync_flush = zakuro_core::VULKAN_SYNC_FLUSH_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let sync_surfaces = zakuro_core::VULKAN_SYNC_SURFACES.swap(0, Ordering::Relaxed);
        let sync_bytes = zakuro_core::VULKAN_SYNC_BYTES.swap(0, Ordering::Relaxed) as f64 / (1024.0 * 1024.0);
        if sync_jobs > 0 {
            out.push(format!(
                "Vulkan sync {sync_jobs} jobs: record {:.1} ms, flush {:.1} ms / {sync_flushes} flushes, {sync_surfaces} surfaces / {:.1} MiB",
                sync_work, sync_flush, sync_bytes
            ));
        }
        let async_jobs = zakuro_core::VULKAN_ASYNC_JOBS.swap(0, Ordering::Relaxed);
        let async_queue_depth = zakuro_core::VULKAN_ASYNC_QUEUE_DEPTH.load(Ordering::Relaxed);
        let async_queue_peak = zakuro_core::VULKAN_ASYNC_QUEUE_MAX_DEPTH
            .swap(0, Ordering::Relaxed)
            .max(async_queue_depth);
        let async_queue_wait =
            zakuro_core::VULKAN_ASYNC_QUEUE_WAIT_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let async_queue_max_wait =
            zakuro_core::VULKAN_ASYNC_QUEUE_MAX_WAIT_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let async_work = zakuro_core::VULKAN_ASYNC_WORK_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let async_work_cpu =
            zakuro_core::VULKAN_ASYNC_WORK_CPU_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let async_submit = zakuro_core::VULKAN_ASYNC_SUBMIT_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let async_submit_cpu =
            zakuro_core::VULKAN_ASYNC_SUBMIT_CPU_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let async_submits = zakuro_core::VULKAN_ASYNC_SUBMITS.swap(0, Ordering::Relaxed);
        let async_wait = zakuro_core::VULKAN_ASYNC_WAIT_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let async_drain = zakuro_core::VULKAN_ASYNC_DRAIN_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let async_completions = zakuro_core::VULKAN_ASYNC_COMPLETIONS.swap(0, Ordering::Relaxed);
        let async_drains = zakuro_core::VULKAN_ASYNC_GPU_WAITS.swap(0, Ordering::Relaxed);
        let demand_syncs = zakuro_core::VULKAN_DEMAND_SYNC_REQUESTS.swap(0, Ordering::Relaxed);
        let demand_time = zakuro_core::VULKAN_DEMAND_SYNC_US.swap(0, Ordering::Relaxed) as f64 / 1e3;
        let demand_fallbacks = zakuro_core::VULKAN_DEMAND_SYNC_FALLBACKS.swap(0, Ordering::Relaxed);
        let guard_fallbacks = zakuro_core::VULKAN_GUARD_FLUSH_FALLBACKS.swap(0, Ordering::Relaxed);
        if async_jobs > 0 || demand_syncs > 0 || async_queue_depth > 0 {
            out.push(format!(
                "Vulkan async {async_jobs} jobs: queued {async_queue_peak} peak/{async_queue_depth} now, queue wait {async_queue_wait:.1} ms (max {async_queue_max_wait:.1}), record {async_work:.1} ms wall/{async_work_cpu:.1} ms CPU, submit {async_submit:.1} ms wall/{async_submit_cpu:.1} ms CPU / {async_submits} vkQueueSubmit, fence wait {async_wait:.1} ms / {async_completions} completions, synchronous drains {async_drain:.1} ms / {async_drains}; demand sync {demand_syncs}: {demand_time:.1} ms, {demand_fallbacks} targeted + {guard_fallbacks} guard-failure full-flush fallbacks",
            ));
        }
        if let Some((gpu, loads)) = &self.gpu {
            let (sum, count, mhz) = (gpu.0.swap(0, Ordering::Relaxed), gpu.1.swap(0, Ordering::Relaxed), gpu.2.swap(0, Ordering::Relaxed));
            if let (Some(load), Some(mhz)) = (sum.checked_div(count), mhz.checked_div(count)) {
                out.push(if !loads {
                    format!("GPU at {mhz} MHz")
                } else if mhz > 0 { format!("GPU {load}% at {mhz} MHz") } else { format!("GPU {load}%") });
            }
        }
        // what the game holds of the memory and what the system has left,
        // the driver's memory counted in the first on a handheld
        let resident = std::fs::read_to_string("/proc/self/statm").ok().and_then(|statm| statm.split_whitespace().nth(1)?.parse::<u64>().ok());
        let available = std::fs::read_to_string("/proc/meminfo").ok().and_then(|info| info.lines().find_map(|line| line.strip_prefix("MemAvailable:")?.trim().strip_suffix("kB")?.trim().parse::<u64>().ok()));
        if let (Some(pages), Some(kib)) = (resident, available) {
            // SAFETY: a plain query
            let page = unsafe { libc::sysconf(libc::_SC_PAGESIZE) }.max(4096) as u64;
            let swap_kib = std::fs::read_to_string("/proc/self/status")
                .ok()
                .and_then(|status| {
                    status.lines().find_map(|line| {
                        line.strip_prefix("VmSwap:")?
                            .split_whitespace()
                            .next()?
                            .parse::<u64>()
                            .ok()
                    })
                })
                .unwrap_or(0);
            out.push(format!(
                "memory process {} MiB, swap {} MiB, system {} MiB available",
                (pages * page) >> 20,
                swap_kib >> 10,
                kib >> 10
            ));
        }
        if let Some((some, full)) = memory_pressure_psi() {
            out.push(format!("memory pressure PSI some {some:.2}% full {full:.2}%"));
        }
        out
    }
}

fn memory_pressure_psi() -> Option<(f64, f64)> {
    let pressure = std::fs::read_to_string("/proc/pressure/memory").ok()?;
    parse_memory_pressure_psi(&pressure)
}

fn parse_memory_pressure_psi(pressure: &str) -> Option<(f64, f64)> {
    let avg10 = |kind: &str| {
        pressure
            .lines()
            .find(|line| line.starts_with(kind))
            .and_then(|line| {
                line.split_whitespace()
                    .find_map(|field| field.strip_prefix("avg10=")?.parse::<f64>().ok())
            })
    };
    Some((avg10("some")?, avg10("full")?))
}

#[cfg(test)]
mod tests {
    use super::parse_memory_pressure_psi;

    #[test]
    fn memory_pressure_parser_handles_proc_psi_rows() {
        let pressure = "some avg10=1.23 avg60=0.50 avg300=0.10 total=42\n\
                        full avg10=0.25 avg60=0.10 avg300=0.00 total=8";
        assert_eq!(parse_memory_pressure_psi(pressure), Some((1.23, 0.25)));
        assert_eq!(parse_memory_pressure_psi(""), None);
    }
}
