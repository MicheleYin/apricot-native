use std::collections::VecDeque;

use crate::font::{rgba, Canvas};

const HISTORY_LIMIT: usize = 512;
const CHART_SAMPLES: usize = 60;
const SMALL: usize = 1;

#[derive(Default)]
pub struct FrameHistory {
    samples: VecDeque<f32>,
}

impl FrameHistory {
    pub fn record_ms(&mut self, ms: f32) {
        if !ms.is_finite() || ms <= 0.0 {
            return;
        }

        if self.samples.len() == HISTORY_LIMIT {
            self.samples.pop_front();
        }
        self.samples.push_back(ms);
    }

    pub fn len(&self) -> usize {
        self.samples.len()
    }

    pub fn median_ms(&self) -> Option<f32> {
        self.percentile_ms(0.5)
    }

    pub fn one_percent_low_fps(&self) -> Option<f32> {
        if self.samples.len() < 10 {
            return None;
        }

        let frame_ms = self.percentile_ms(0.99)?;
        Some((1000.0f64 / frame_ms as f64).min(f32::MAX as f64) as f32)
    }

    pub fn draw(&self, canvas: &mut Canvas, size: (u32, u32), fps: u32, target_fps: u32) {
        let (screen_w, screen_h) = size;
        let width = (screen_w as f32 - 12.0).min(178.0);
        let height = (screen_h as f32 - 12.0).min(78.0);
        if width < 100.0 || height < 55.0 {
            return;
        }

        let left = screen_w as f32 - width - 6.0;
        let top = 6.0;
        let right = left + width;
        let bottom = top + height;
        let cream = rgba([255, 246, 224], 226);
        let gold = rgba([190, 133, 48], 245);
        let ink = rgba([59, 43, 28], 255);
        let muted = rgba([117, 86, 48], 255);
        let bar_color = rgba([205, 137, 48], 235);
        let target_color = rgba([112, 78, 40], 235);

        canvas.fill([left, top, right, bottom], cream);
        canvas.outline([left, top, right, bottom], 1.0, gold);
        canvas.fill([left + 1.0, top + 1.0, right - 1.0, top + 3.0], gold);

        let text_left = left + 7.0;
        let text_right = right - 7.0;
        draw_row(
            canvas,
            "FPS",
            &format!("{fps}/{target_fps}"),
            text_left,
            text_right,
            top + 5.0,
            ink,
        );
        draw_row(
            canvas,
            "FT",
            &self
                .median_ms()
                .map_or_else(|| "N/A".to_owned(), |ms| format!("{ms:.1} ms")),
            text_left,
            text_right,
            top + 17.0,
            muted,
        );
        draw_row(
            canvas,
            "1%L",
            &self
                .one_percent_low_fps()
                .map_or_else(|| "N/A".to_owned(), |value| format!("{value:.1}")),
            text_left,
            text_right,
            top + 29.0,
            muted,
        );

        let chart_top = top + 48.0;
        let chart_bottom = bottom - 7.0;
        let chart_height = chart_bottom - chart_top;
        let chart_left = left + 7.0;
        let chart_right = right - 7.0;
        if chart_height < 8.0 || chart_right <= chart_left {
            return;
        }

        let first = self.samples.len().saturating_sub(CHART_SAMPLES);
        let recent: Vec<f32> = self.samples.iter().skip(first).copied().collect();
        let target_ms = (target_fps > 0).then(|| 1000.0 / target_fps as f32);
        let scale_ms = recent
            .iter()
            .copied()
            .fold(target_ms.unwrap_or(0.0) * 1.5, f32::max)
            .max(1.0);

        if !recent.is_empty() {
            let gap = if recent.len() > 1 { 1.0 } else { 0.0 };
            let bar_width =
                (chart_right - chart_left - gap * (recent.len() - 1) as f32) / recent.len() as f32;
            for (index, ms) in recent.iter().enumerate() {
                let bar_height = (ms / scale_ms).min(1.0) * chart_height;
                let x = chart_left + index as f32 * (bar_width + gap);
                canvas.fill(
                    [
                        x,
                        chart_bottom - bar_height,
                        (x + bar_width).min(chart_right),
                        chart_bottom,
                    ],
                    bar_color,
                );
            }
        }

        if let Some(target_ms) = target_ms {
            let y = chart_bottom - (target_ms / scale_ms).min(1.0) * chart_height;
            canvas.fill(
                [chart_left, y, chart_right, (y + 1.0).min(chart_bottom)],
                target_color,
            );
        }
    }

    fn percentile_ms(&self, percentile: f64) -> Option<f32> {
        if self.samples.is_empty() {
            return None;
        }

        let mut sorted: Vec<f32> = self.samples.iter().copied().collect();
        sorted.sort_by(f32::total_cmp);
        let index = percentile * (sorted.len() - 1) as f64;
        let lower = index.floor() as usize;
        let upper = index.ceil() as usize;
        let fraction = index - lower as f64;
        let value = sorted[lower] as f64 + (sorted[upper] as f64 - sorted[lower] as f64) * fraction;
        Some(value as f32)
    }
}

/// Present FPS is on pace when it meets the target (half-FPS rounding slack).
pub fn on_pace(fps: f32, target_fps: u32) -> bool {
    target_fps > 0 && fps.is_finite() && fps + 0.5 >= target_fps as f32
}

/// Aim frame time in ms for a target present rate.
#[cfg_attr(not(test), allow(dead_code))]
pub fn aim_ms(target_fps: u32) -> Option<f32> {
    (target_fps > 0).then(|| 1000.0 / target_fps as f32)
}

fn draw_row(
    canvas: &mut Canvas,
    label: &str,
    value: &str,
    left: f32,
    right: f32,
    y: f32,
    color: [u8; 4],
) {
    let label_width = canvas.measure(SMALL, label);
    canvas.text(SMALL, label, left, y, color, false);

    let available = (right - left - label_width - 10.0).max(0.0);
    let mut fitted = String::new();
    for character in value.chars() {
        fitted.push(character);
        if canvas.measure(SMALL, &fitted) > available {
            fitted.pop();
            break;
        }
    }
    if !fitted.is_empty() {
        canvas.text(SMALL, &fitted, right, y, color, true);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn history_keeps_only_the_latest_samples() {
        let mut history = FrameHistory::default();
        for sample in 1..=513 {
            history.record_ms(sample as f32);
        }

        assert_eq!(history.samples.len(), HISTORY_LIMIT);
        assert_eq!(history.samples.front(), Some(&2.0));
        assert_eq!(history.samples.back(), Some(&513.0));
        assert_eq!(history.median_ms(), Some(257.5));
    }

    #[test]
    fn median_handles_odd_and_even_histories() {
        let mut history = FrameHistory::default();
        for sample in [9.0, 1.0, 5.0] {
            history.record_ms(sample);
        }
        assert_eq!(history.median_ms(), Some(5.0));

        history.record_ms(7.0);
        assert_eq!(history.median_ms(), Some(6.0));
    }

    #[test]
    fn one_percent_low_uses_the_99th_percentile_frame_time() {
        let mut history = FrameHistory::default();
        for sample in 1..=9 {
            history.record_ms(sample as f32);
        }
        assert_eq!(history.one_percent_low_fps(), None);

        history.record_ms(10.0);
        let expected = 1000.0 / 9.91;
        assert!((history.one_percent_low_fps().unwrap() - expected).abs() < 0.01);
    }

    #[test]
    fn invalid_samples_are_rejected() {
        let mut history = FrameHistory::default();
        for sample in [f32::NAN, f32::INFINITY, f32::NEG_INFINITY, 0.0, -1.0] {
            history.record_ms(sample);
        }

        assert!(history.samples.is_empty());
        assert_eq!(history.median_ms(), None);
        assert_eq!(history.one_percent_low_fps(), None);

        history.record_ms(16.0);
        assert_eq!(history.median_ms(), Some(16.0));
    }

    #[test]
    fn on_pace_uses_half_fps_slack_against_target() {
        assert!(on_pace(60.0, 60));
        assert!(on_pace(59.6, 60));
        assert!(!on_pace(59.4, 60));
        assert!(!on_pace(60.0, 0));
        assert!(!on_pace(f32::NAN, 60));
    }

    #[test]
    fn aim_ms_matches_target_frame_time() {
        assert_eq!(aim_ms(0), None);
        assert!((aim_ms(60).unwrap() - 1000.0 / 60.0).abs() < 0.0001);
        assert_eq!(aim_ms(30), Some(1000.0 / 30.0));
    }
}
