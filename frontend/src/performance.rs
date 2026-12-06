//! Live performance HUD: Peanuts overlay look (dark peanut pill, level-coloured
//! frame bars, FPS / 1%L / optional SoC temp) drawn into the GLES overlay.

use std::collections::VecDeque;
use std::fs;

use crate::font::{rgba, Canvas};

const HISTORY_LIMIT: usize = 512;
/// Newest frames drawn in the pill histogram (Peanuts Hud.PILL_FRAMES).
const PILL_FRAMES: usize = 20;
/// Visual bar columns spanning those frames (Peanuts Hud.PILL_BARS).
const PILL_BARS: usize = 6;
const BUCKETS: i32 = 8;
const SMALL: usize = 1;
const BIG: usize = 0;

/// Peanuts Hud.LEVEL / HistogramSpan.COLORS.
const LEVEL_GREEN: [u8; 3] = [76, 175, 80];
const LEVEL_YELLOW: [u8; 3] = [255, 193, 7];
const LEVEL_RED: [u8; 3] = [244, 67, 54];
const PLAIN_BAR: [u8; 3] = [189, 189, 189];
/// Peanuts Hud pill text.
const WHITE: [u8; 3] = [255, 255, 255];
const GREY: [u8; 3] = [168, 154, 140];
const SECONDARY: [u8; 3] = [214, 205, 194];
const SEP: [u8; 3] = [217, 160, 102];
/// Peanuts PillBg fill (dark peanut brown ~72% opacity).
const FILL_TOP: [u8; 3] = [64, 44, 24];
const FILL_BODY: [u8; 3] = [20, 13, 7];
const PILL_ALPHA: u8 = 184;
const RIM: [u8; 3] = [217, 160, 102];
const DIAGNOSTIC_LINE_LIMIT: usize = 24;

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

    /// Peanuts-style performance pill in the top-right corner.
    pub fn draw(
        &self,
        canvas: &mut Canvas,
        size: (u32, u32),
        fps: u32,
        target_fps: u32,
        temp_c: Option<i32>,
    ) {
        let (screen_w, screen_h) = size;
        let height = (screen_h as f32 * 0.075).clamp(28.0, 40.0);
        // Wider than the Peanuts base pill: FPS + bars + 1%L + temp + battery + clock.
        let width = (screen_w as f32 * 0.62).clamp(220.0, 400.0);
        if (screen_w as f32) < width + 12.0 || (screen_h as f32) < height + 12.0 {
            return;
        }

        let right = screen_w as f32 - 8.0;
        let left = right - width;
        let top = 8.0;
        let bottom = top + height;
        draw_pill(canvas, left, top, right, bottom);

        let mut x = left + height * 0.42;
        let cy = top + (height - 14.0) * 0.5;
        let text_y = cy;

        // Target for bar colouring: window median (Peanuts), else frame-cap aim.
        let target_ms = self
            .median_ms()
            .or_else(|| (target_fps > 0).then(|| 1000.0 / target_fps as f32));

        let latest = self.samples.back().copied();
        let pace_level = match (latest, target_ms) {
            (Some(ms), Some(target)) => level(ms, target),
            _ => 0,
        };
        canvas.disc([x + 4.0, top + height * 0.5], 4.0, rgba(level_rgb(pace_level), 255));
        x += 14.0;

        let fps_color = rgba(
            if target_ms.is_some() {
                warn_rgb(pace_level)
            } else {
                WHITE
            },
            255,
        );
        let fps_text = format!("{fps}");
        canvas.text(BIG, &fps_text, x, text_y - 1.0, fps_color, false);
        x += canvas.measure(BIG, &fps_text) + 4.0;
        canvas.text(SMALL, "fps", x, text_y + 1.0, rgba(GREY, 255), false);
        x += canvas.measure(SMALL, "fps") + 8.0;

        if let Some(target) = target_ms {
            if self.samples.len() >= 10 {
                let bars_w = (height * 1.35).max(36.0);
                let bars_h = height * 0.55;
                let bars_top = top + (height - bars_h) * 0.5;
                draw_histogram(
                    canvas,
                    x,
                    bars_top,
                    x + bars_w,
                    bars_top + bars_h,
                    self,
                    target,
                );
                x += bars_w + 8.0;

                if let Some(low) = self.one_percent_low_fps() {
                    canvas.text(SMALL, "1%L", x, text_y + 1.0, rgba(GREY, 255), false);
                    x += canvas.measure(SMALL, "1%L") + 4.0;
                    let low_level = level(1000.0 / low.max(0.01), target);
                    let low_text = format!("{low:.0}");
                    canvas.text(
                        SMALL,
                        &low_text,
                        x,
                        text_y + 1.0,
                        rgba(secondary_rgb(low_level), 255),
                        false,
                    );
                    x += canvas.measure(SMALL, &low_text) + 8.0;
                }
            }
        }

        // Phone group: SoC temp, battery, clock (replaces the old corner overlays).
        let edge = right - height * 0.35;
        let mut phone_started = false;
        let battery = battery_percent();
        let clock = clock_text();
        let has_phone = temp_c.is_some() || battery.is_some() || !clock.is_empty();
        if has_phone && !phone_started && x + 20.0 < edge {
            canvas.fill(
                [x, top + height * 0.28, x + 1.0, bottom - height * 0.28],
                rgba(SEP, 115),
            );
            x += 8.0;
            phone_started = true;
        }
        let _ = phone_started;

        if let Some(temp) = temp_c {
            let temp_level = if temp >= 80 {
                2
            } else if temp >= 70 {
                1
            } else {
                0
            };
            let temp_text = format!("{temp}°");
            if x + canvas.measure(SMALL, &temp_text) + 6.0 < edge {
                canvas.text(
                    SMALL,
                    &temp_text,
                    x,
                    text_y + 1.0,
                    rgba(secondary_rgb(temp_level), 255),
                    false,
                );
                x += canvas.measure(SMALL, &temp_text) + 6.0;
            }
        }

        if let Some(battery) = battery {
            let bat_level = if battery <= 15 { 2 } else { 0 };
            let bat_text = format!("{battery}%");
            if x + canvas.measure(SMALL, &bat_text) + 6.0 < edge {
                canvas.text(
                    SMALL,
                    &bat_text,
                    x,
                    text_y + 1.0,
                    rgba(secondary_rgb(bat_level), 255),
                    false,
                );
                x += canvas.measure(SMALL, &bat_text) + 6.0;
            }
        }

        if x + canvas.measure(SMALL, &clock) + 4.0 < edge {
            canvas.text(
                SMALL,
                &clock,
                x,
                text_y + 1.0,
                rgba(SECONDARY, 255),
                false,
            );
        }

        let _ = target_fps; // reserved: pill shows live fps; aim colours use median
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

/// Compact live snapshot of CPU, GPU queue, synchronization and memory data.
pub fn draw_diagnostics(canvas: &mut Canvas, size: (u32, u32), rows: &[String]) {
    let (screen_w, screen_h) = size;
    if screen_w < 120 || screen_h < 100 {
        return;
    }

    let left = 8.0;
    let top = 52.0;
    let width = (screen_w as f32 * 0.92).min(680.0);
    let text_width = width - 20.0;
    let line_height = (canvas.ascent(SMALL) + 3.0).max(13.0);
    let title_height = line_height + 5.0;
    let max_lines = ((screen_h as f32 * 0.72 - title_height - 12.0) / line_height)
        .floor()
        .max(1.0) as usize;
    let mut lines = Vec::new();
    for row in rows {
        lines.extend(wrap_diagnostic(canvas, row, text_width));
    }
    let truncated = lines.len() > max_lines;
    if truncated {
        lines.truncate(max_lines.saturating_sub(1));
        lines.push("More details in Android log".to_owned());
    }
    if lines.len() > DIAGNOSTIC_LINE_LIMIT {
        lines.truncate(DIAGNOSTIC_LINE_LIMIT);
    }

    let height = title_height + lines.len() as f32 * line_height + 12.0;
    let right = left + width;
    let bottom = (top + height).min(screen_h as f32 - 4.0);
    canvas.fill([left, top, right, bottom], rgba(FILL_BODY, 232));
    canvas.outline([left, top, right, bottom], 1.0, rgba(RIM, 210));
    canvas.text(
        SMALL,
        "LIVE DIAGNOSTICS (300-frame window)",
        left + 8.0,
        top + 5.0,
        rgba(SEP, 255),
        false,
    );
    for (index, line) in lines.iter().enumerate() {
        let y = top + title_height + index as f32 * line_height;
        if y + line_height > bottom {
            break;
        }
        canvas.text(SMALL, line, left + 8.0, y, rgba(WHITE, 255), false);
    }
}

fn wrap_diagnostic(canvas: &Canvas, text: &str, max_width: f32) -> Vec<String> {
    let mut lines = Vec::new();
    let mut line = String::new();
    for word in text.split_whitespace() {
        let candidate = if line.is_empty() {
            word.to_owned()
        } else {
            format!("{line} {word}")
        };
        if !line.is_empty() && canvas.measure(SMALL, &candidate) > max_width {
            lines.push(std::mem::take(&mut line));
            line.push_str(word);
        } else {
            line = candidate;
        }
    }
    if !line.is_empty() {
        lines.push(line);
    }
    lines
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

/// Peanuts FrameStats.level: 0 ≤115% of target, 2 from 2×, else 1.
pub fn level(ms: f32, target: f32) -> i32 {
    if !(target > 0.0) || !(ms > 0.0) {
        return 0;
    }
    if ms <= target * 1.15 {
        0
    } else if ms >= target * 2.0 {
        2
    } else {
        1
    }
}

/// Peanuts FrameStats.bucket: 0..7 height class against 2× target.
pub fn bucket(ms: f32, target: f32) -> i32 {
    if !(target > 0.0) || !(ms > 0.0) {
        return 0;
    }
    ((ms / (target * 2.0) * BUCKETS as f32) as i32).clamp(0, BUCKETS - 1)
}

/// SoC zone 0 temperature in °C when the kernel exposes it.
pub fn soc_temp_c() -> Option<i32> {
    let raw = fs::read_to_string("/sys/class/thermal/thermal_zone0/temp").ok()?;
    let milli = raw.trim().parse::<i64>().ok()?;
    Some((milli / 1000) as i32)
}

/// Battery charge percent from sysfs, when a Battery supply exists.
pub fn battery_percent() -> Option<i64> {
    static CAPACITY: std::sync::OnceLock<Option<std::path::PathBuf>> = std::sync::OnceLock::new();
    let capacity = CAPACITY.get_or_init(|| {
        let supplies = fs::read_dir("/sys/class/power_supply").ok()?;
        let battery = supplies.flatten().map(|supply| supply.path()).find(|supply| {
            fs::read_to_string(supply.join("type")).is_ok_and(|kind| kind.trim() == "Battery")
        })?;
        Some(battery.join("capacity"))
    });
    fs::read_to_string(capacity.as_ref()?).ok()?.trim().parse().ok()
}

/// Local 12-hour clock for the performance pill.
pub fn clock_text() -> String {
    // SAFETY: time and localtime_r fill a tm of this function's
    let tm = unsafe {
        let now = libc::time(std::ptr::null_mut());
        let mut tm: libc::tm = std::mem::zeroed();
        libc::localtime_r(&now, &mut tm);
        tm
    };
    format!(
        "{}:{:02} {}",
        (tm.tm_hour + 11) % 12 + 1,
        tm.tm_min,
        if tm.tm_hour < 12 { "AM" } else { "PM" }
    )
}

fn level_rgb(level: i32) -> [u8; 3] {
    match level {
        1 => LEVEL_YELLOW,
        2 => LEVEL_RED,
        _ => LEVEL_GREEN,
    }
}

fn warn_rgb(level: i32) -> [u8; 3] {
    match level {
        1 => LEVEL_YELLOW,
        2 => LEVEL_RED,
        _ => WHITE,
    }
}

fn secondary_rgb(level: i32) -> [u8; 3] {
    match level {
        1 => LEVEL_YELLOW,
        2 => LEVEL_RED,
        _ => SECONDARY,
    }
}

fn draw_pill(canvas: &mut Canvas, left: f32, top: f32, right: f32, bottom: f32) {
    let height = bottom - top;
    let radius = height * 0.5;
    let fill = rgba(FILL_BODY, PILL_ALPHA);
    let sheen = rgba(FILL_TOP, PILL_ALPHA);
    canvas.fill([left + radius, top, right - radius, bottom], fill);
    canvas.fill(
        [left + radius, top, right - radius, top + height * 0.45],
        sheen,
    );
    canvas.disc([left + radius, top + radius], radius, sheen);
    canvas.disc([right - radius, top + radius], radius, fill);
    // Soft peanut rim (Peanuts PillBg #D9A066).
    canvas.outline(
        [left + 1.0, top + 1.0, right - 1.0, bottom - 1.0],
        1.0,
        rgba(RIM, 77),
    );
}

fn draw_histogram(
    canvas: &mut Canvas,
    left: f32,
    top: f32,
    right: f32,
    bottom: f32,
    history: &FrameHistory,
    target: f32,
) {
    let width = right - left;
    let height = bottom - top;
    if width < 8.0 || height < 4.0 {
        return;
    }
    let n = history.samples.len().min(PILL_FRAMES);
    if n == 0 {
        return;
    }
    let start = history.samples.len() - n;
    let recent: Vec<f32> = history.samples.iter().skip(start).copied().collect();
    // Compress PILL_FRAMES samples into PILL_BARS columns (newest on the right).
    let cols = PILL_BARS.min(recent.len()).max(1);
    let step = width / cols as f32;
    let gap = if step > 3.0 { 1.0 } else { 0.0 };
    for col in 0..cols {
        let from = col * recent.len() / cols;
        let to = ((col + 1) * recent.len() / cols).max(from + 1);
        let slice = &recent[from..to.min(recent.len())];
        let ms = slice.iter().copied().fold(0.0_f32, f32::max);
        let lv = level(ms, target);
        let bk = bucket(ms, target);
        let bar_h = height * (bk + 1) as f32 / BUCKETS as f32;
        let color = if lv == 0 {
            PLAIN_BAR
        } else {
            level_rgb(lv)
        };
        let x0 = left + col as f32 * step;
        canvas.fill(
            [x0, bottom - bar_h, x0 + step - gap, bottom],
            rgba(color, 255),
        );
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

    #[test]
    fn level_matches_peanuts_thresholds() {
        assert_eq!(level(16.0, 16.67), 0);
        assert_eq!(level(16.67 * 1.15, 16.67), 0);
        assert_eq!(level(16.67 * 1.2, 16.67), 1);
        assert_eq!(level(16.67 * 2.0, 16.67), 2);
        assert_eq!(level(50.0, 16.67), 2);
    }

    #[test]
    fn bucket_grows_with_frame_time() {
        assert_eq!(bucket(0.0, 16.67), 0);
        assert_eq!(bucket(16.67, 16.67), 4);
        assert_eq!(bucket(33.34, 16.67), 7);
        assert_eq!(bucket(100.0, 16.67), 7);
    }
}
