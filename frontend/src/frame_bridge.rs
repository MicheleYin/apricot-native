//! Shared present-interval ring for Android StatsView / JNI consumers.
//!
//! The game loop writes raw frame times (ms, oldest→newest) and rate fields;
//! Java polls them without reimplementing the ring. Median / 1% low / on-pace
//! stay in [`crate::performance`] (and mirrored Java unit tests).

use std::sync::atomic::{AtomicU32, AtomicU64, Ordering};
use std::sync::Mutex;

use crate::performance::{self, FrameHistory};

const HISTORY_LIMIT: usize = 512;

struct Ring {
    samples: Vec<f32>,
}

impl Default for Ring {
    fn default() -> Self {
        Self {
            samples: Vec::with_capacity(HISTORY_LIMIT),
        }
    }
}

static RING: Mutex<Ring> = Mutex::new(Ring {
    samples: Vec::new(),
});
static FPS: AtomicU32 = AtomicU32::new(0);
static PRESENTED_FPS: AtomicU32 = AtomicU32::new(0);
static TARGET_FPS: AtomicU32 = AtomicU32::new(60);
static STARTED_MS: AtomicU64 = AtomicU64::new(0);

/// Marks session start once so the stats card can show a run clock.
pub fn mark_started() {
    let now = unix_ms();
    let _ = STARTED_MS.compare_exchange(0, now, Ordering::Relaxed, Ordering::Relaxed);
}

pub fn record_ms(ms: f32) {
    if !ms.is_finite() || ms <= 0.0 {
        return;
    }
    let Ok(mut ring) = RING.lock() else {
        return;
    };
    if ring.samples.len() == HISTORY_LIMIT {
        ring.samples.remove(0);
    }
    ring.samples.push(ms);
}

pub fn replace_times(samples: &[f32]) {
    let Ok(mut ring) = RING.lock() else {
        return;
    };
    ring.samples.clear();
    for &ms in samples.iter().skip(samples.len().saturating_sub(HISTORY_LIMIT)) {
        if ms.is_finite() && ms > 0.0 {
            ring.samples.push(ms);
        }
    }
}

pub fn set_rates(fps: u32, presented_fps: u32, target_fps: u32) {
    FPS.store(fps, Ordering::Relaxed);
    PRESENTED_FPS.store(presented_fps, Ordering::Relaxed);
    TARGET_FPS.store(target_fps, Ordering::Relaxed);
}

/// Copies oldest→newest samples into `out`, returning how many were written.
pub fn copy_times(out: &mut [f32]) -> usize {
    let Ok(ring) = RING.lock() else {
        return 0;
    };
    let count = out.len().min(ring.samples.len());
    if count == 0 {
        return 0;
    }
    let start = ring.samples.len() - count;
    out[..count].copy_from_slice(&ring.samples[start..]);
    count
}

pub fn fps() -> u32 {
    FPS.load(Ordering::Relaxed)
}

pub fn presented_fps() -> u32 {
    PRESENTED_FPS.load(Ordering::Relaxed)
}

pub fn target_fps() -> u32 {
    TARGET_FPS.load(Ordering::Relaxed)
}

pub fn run_elapsed_ms() -> u64 {
    let started = STARTED_MS.load(Ordering::Relaxed);
    if started == 0 {
        return 0;
    }
    unix_ms().saturating_sub(started)
}

/// JSON snapshot for JNI: raw rates plus median / 1% low from the shared ring.
pub fn snapshot_json() -> String {
    let mut history = FrameHistory::default();
    if let Ok(ring) = RING.lock() {
        for sample in &ring.samples {
            history.record_ms(*sample);
        }
    }
    let fps = fps();
    let presented_fps = presented_fps();
    let target = target_fps();
    let median = history.median_ms();
    let one_low = history.one_percent_low_fps();
    let on_pace = performance::on_pace(presented_fps as f32, target);
    let sample_count = history.len();
    format!(
        "{{\"fps\":{fps},\"presentedFps\":{presented_fps},\"targetFps\":{target},\"medianMs\":{},\"onePercentLowFps\":{},\"onPace\":{},\"sampleCount\":{sample_count},\"runElapsedMs\":{}}}",
        median.map(|ms| format!("{ms:.4}")).unwrap_or_else(|| "null".into()),
        one_low
            .map(|fps| format!("{fps:.4}"))
            .unwrap_or_else(|| "null".into()),
        if on_pace { "true" } else { "false" },
        run_elapsed_ms(),
    )
}

fn unix_ms() -> u64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|duration| duration.as_millis() as u64)
        .unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;

    // Both tests write the process-wide ring, so they cannot run together.
    static RING_TEST: Mutex<()> = Mutex::new(());

    fn clear_ring() {
        if let Ok(mut ring) = RING.lock() {
            ring.samples.clear();
        }
    }

    #[test]
    fn ring_keeps_latest_and_copies_oldest_to_newest() {
        let _guard = RING_TEST.lock().unwrap_or_else(|poison| poison.into_inner());
        clear_ring();
        for sample in 1..=5 {
            record_ms(sample as f32);
        }
        let mut out = [0.0; 3];
        assert_eq!(copy_times(&mut out), 3);
        assert_eq!(out, [3.0, 4.0, 5.0]);
    }

    #[test]
    fn replacing_samples_uses_the_latest_valid_output_intervals() {
        let _guard = RING_TEST.lock().unwrap_or_else(|poison| poison.into_inner());
        clear_ring();
        replace_times(&[16.0, f32::NAN, 17.0, 18.0]);
        let mut out = [0.0; 3];
        assert_eq!(copy_times(&mut out), 3);
        assert_eq!(out, [16.0, 17.0, 18.0]);
    }
}
