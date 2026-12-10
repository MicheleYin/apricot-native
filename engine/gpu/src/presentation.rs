use std::collections::VecDeque;
use std::sync::{Mutex, OnceLock};
use std::time::{Duration, Instant};

const HISTORY_LIMIT: usize = 512;
const STALE_AFTER: Duration = Duration::from_secs(2);

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct PanelRates {
    pub game_fps: u32,
    pub presented_fps: u32,
}

#[derive(Default)]
struct RateWindow {
    started: Option<Duration>,
    frames: u32,
    rate: u32,
    last: Option<Duration>,
}

impl RateWindow {
    fn record(&mut self, now: Duration) {
        if self
            .last
            .is_some_and(|last| now.saturating_sub(last) > STALE_AFTER)
        {
            self.started = Some(now);
            self.frames = 1;
            self.rate = 0;
            self.last = Some(now);
            return;
        }
        self.last = Some(now);
        match self.started {
            Some(started) => {
                self.frames += 1;
                let elapsed = now.saturating_sub(started).as_secs_f32();
                if elapsed >= 1.0 {
                    self.rate = ((self.frames - 1) as f32 / elapsed).round() as u32;
                    self.started = Some(now);
                    self.frames = 1;
                }
            }
            None => {
                self.started = Some(now);
                self.frames = 1;
            }
        }
    }

    fn rate(&self, now: Duration) -> u32 {
        if self
            .last
            .is_some_and(|last| now.saturating_sub(last) <= STALE_AFTER)
        {
            self.rate
        } else {
            0
        }
    }
}

#[derive(Default)]
struct Stats {
    game: RateWindow,
    presented: RateWindow,
    frame_times: VecDeque<f32>,
    previous: Option<Duration>,
}

impl Stats {
    fn record(&mut self, now: Duration, generated: bool) {
        self.presented.record(now);
        if !generated {
            self.game.record(now);
        }
        if let Some(previous) = self.previous {
            let ms = now.saturating_sub(previous).as_secs_f32() * 1000.0;
            if ms.is_finite() && ms > 0.0 {
                if self.frame_times.len() == HISTORY_LIMIT {
                    self.frame_times.pop_front();
                }
                self.frame_times.push_back(ms);
            }
        }
        self.previous = Some(now);
    }

    fn rates(&self, now: Duration) -> PanelRates {
        PanelRates {
            game_fps: self.game.rate(now),
            presented_fps: self.presented.rate(now),
        }
    }

    fn copy_times(&self, out: &mut [f32]) -> usize {
        let count = out.len().min(self.frame_times.len());
        if count > 0 {
            let start = self.frame_times.len() - count;
            for (dest, sample) in out[..count]
                .iter_mut()
                .zip(self.frame_times.iter().skip(start))
            {
                *dest = *sample;
            }
        }
        count
    }
}

static STARTED: OnceLock<Instant> = OnceLock::new();
static STATS: Mutex<Stats> = Mutex::new(Stats {
    game: RateWindow {
        started: None,
        frames: 0,
        rate: 0,
        last: None,
    },
    presented: RateWindow {
        started: None,
        frames: 0,
        rate: 0,
        last: None,
    },
    frame_times: VecDeque::new(),
    previous: None,
});

fn now() -> Duration {
    STARTED.get_or_init(Instant::now).elapsed()
}

#[cfg(feature = "gles")]
pub(crate) fn record_present(generated: bool) {
    if let Ok(mut stats) = STATS.lock() {
        stats.record(now(), generated);
    }
}

pub fn panel_rates() -> PanelRates {
    STATS
        .lock()
        .map(|stats| stats.rates(now()))
        .unwrap_or_default()
}

/// Copies the latest successful primary-panel presentation intervals in ms.
pub fn copy_panel_times(out: &mut [f32]) -> usize {
    STATS.lock().map(|stats| stats.copy_times(out)).unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn separates_game_frames_from_generated_presentations() {
        let mut stats = Stats::default();
        for ms in (0..=1000).step_by(10) {
            stats.record(Duration::from_millis(ms), ms % 20 != 0);
        }

        assert_eq!(
            stats.rates(Duration::from_secs(1)),
            PanelRates {
                game_fps: 50,
                presented_fps: 100,
            }
        );
    }

    #[test]
    fn presentation_intervals_are_copied_oldest_to_newest() {
        let mut stats = Stats::default();
        for ms in [0, 10, 30, 60] {
            stats.record(Duration::from_millis(ms), false);
        }

        let mut out = [0.0; 2];
        assert_eq!(stats.copy_times(&mut out), 2);
        assert_eq!(out, [20.0, 30.0]);
    }

    #[test]
    fn rates_expire_after_presentations_stop() {
        let mut stats = Stats::default();
        for ms in 0..=1000 {
            stats.record(Duration::from_millis(ms), false);
        }

        assert_eq!(stats.rates(Duration::from_secs(1)).presented_fps, 1000);
        assert_eq!(stats.rates(Duration::from_secs(4)).presented_fps, 0);
        stats.record(Duration::from_secs(5), false);
        assert_eq!(stats.rates(Duration::from_secs(5)).presented_fps, 0);
    }
}
