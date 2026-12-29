//! Live performance HUD: level-coloured frame bars and FPS / 1%L / optional
//! SoC temperature in a compact native overlay.

use std::collections::VecDeque;
use std::fs;

use crate::font::{rgba, Canvas};
use crate::settings::{
    HUD_ITEM_BATTERY, HUD_ITEM_CLOCK, HUD_ITEM_FRAME_TIME, HUD_ITEM_FPS, HUD_ITEM_GRAPH,
    HUD_ITEM_ONE_PERCENT_LOW, HUD_ITEM_PACE, HUD_ITEM_POWER, HUD_ITEM_SOC_TEMP,
    HUD_ITEM_TIME_LEFT,
};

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
/// Dark neutral surface used by the in-game HUD mock.
const FILL_BODY: [u8; 3] = [16, 24, 18];
const PILL_ALPHA: u8 = 196;
const RIM: [u8; 3] = [255, 255, 255];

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

    pub fn replace_samples(&mut self, samples: &[f32]) {
        self.samples.clear();
        for &sample in samples.iter().rev().take(HISTORY_LIMIT).rev() {
            self.record_ms(sample);
        }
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
        game_fps: u32,
        presented_fps: u32,
        target_fps: u32,
        temp_c: Option<i32>,
        item_mask: u16,
    ) {
        if item_mask == 0 {
            return;
        }
        let (screen_w, screen_h) = size;
        let height = (screen_h as f32 * 0.075).clamp(28.0, 40.0);
        let width = (screen_w as f32 * (0.28 + item_mask.count_ones() as f32 * 0.045))
            .clamp(180.0, 460.0);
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
        if item_mask & HUD_ITEM_PACE != 0 {
            canvas.disc([x + 4.0, top + height * 0.5], 4.0, rgba(level_rgb(pace_level), 255));
            x += 14.0;
        }

        if item_mask & HUD_ITEM_FPS != 0 {
            let fps_color = rgba(
                if target_ms.is_some() {
                    warn_rgb(pace_level)
                } else {
                    WHITE
                },
                255,
            );
            let fps_text = if game_fps != presented_fps {
                format!("{game_fps}→{presented_fps}")
            } else {
                format!("{game_fps}")
            };
            canvas.text(BIG, &fps_text, x, text_y - 1.0, fps_color, false);
            x += canvas.measure(BIG, &fps_text) + 4.0;
            canvas.text(SMALL, "fps", x, text_y + 1.0, rgba(GREY, 255), false);
            x += canvas.measure(SMALL, "fps") + 8.0;
        }

        if item_mask & HUD_ITEM_FRAME_TIME != 0 {
            if let Some(frame_ms) = latest {
                let frame_text = format!("{frame_ms:.1}ms");
                canvas.text(SMALL, &frame_text, x, text_y + 1.0, rgba(SECONDARY, 255), false);
                x += canvas.measure(SMALL, &frame_text) + 8.0;
            }
        }

        if item_mask & HUD_ITEM_GRAPH != 0 && self.samples.len() >= 10 {
            if let Some(target) = target_ms {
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
            }
        }

        if item_mask & HUD_ITEM_ONE_PERCENT_LOW != 0 {
            if let (Some(low), Some(target)) = (self.one_percent_low_fps(), target_ms) {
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

        let edge = right - height * 0.35;
        let battery = (item_mask & HUD_ITEM_BATTERY != 0)
            .then(battery_percent)
            .flatten();
        let watts = (item_mask & HUD_ITEM_POWER != 0)
            .then(power_watts)
            .flatten();
        let minutes_left = (item_mask & HUD_ITEM_TIME_LEFT != 0)
            .then(battery_minutes_left)
            .flatten();
        let clock = (item_mask & HUD_ITEM_CLOCK != 0)
            .then(clock_text)
            .unwrap_or_default();
        let temp = (item_mask & HUD_ITEM_SOC_TEMP != 0).then_some(temp_c).flatten();
        let has_phone = temp.is_some()
            || battery.is_some()
            || watts.is_some()
            || minutes_left.is_some()
            || !clock.is_empty();
        if has_phone && x + 20.0 < edge {
            canvas.fill(
                [x, top + height * 0.28, x + 1.0, bottom - height * 0.28],
                rgba(SEP, 115),
            );
            x += 8.0;
        }

        if let Some(temp) = temp {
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

        if let Some(watts) = watts {
            let watts_text = format!("{watts:.1}W");
            if x + canvas.measure(SMALL, &watts_text) + 6.0 < edge {
                canvas.text(
                    SMALL,
                    &watts_text,
                    x,
                    text_y + 1.0,
                    rgba(SECONDARY, 255),
                    false,
                );
                x += canvas.measure(SMALL, &watts_text) + 6.0;
            }
        }

        if let Some(minutes) = minutes_left {
            let left_text = time_left_text(minutes);
            if x + canvas.measure(SMALL, &left_text) + 6.0 < edge {
                canvas.text(
                    SMALL,
                    &left_text,
                    x,
                    text_y + 1.0,
                    rgba(SECONDARY, 255),
                    false,
                );
                x += canvas.measure(SMALL, &left_text) + 6.0;
            }
        }

        if !clock.is_empty() && x + canvas.measure(SMALL, &clock) + 4.0 < edge {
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

fn battery_supply() -> Option<std::path::PathBuf> {
    let supplies = fs::read_dir("/sys/class/power_supply").ok()?;
    supplies.flatten().map(|supply| supply.path()).find(|supply| {
        fs::read_to_string(supply.join("type")).is_ok_and(|kind| kind.trim() == "Battery")
    })
}

fn read_i64(path: &std::path::Path) -> Option<i64> {
    fs::read_to_string(path).ok()?.trim().parse().ok()
}

/// Draw in watts from the battery supply, when the kernel exposes it.
pub fn power_watts() -> Option<f32> {
    let battery = battery_supply()?;
    if let Some(microwatts) = read_i64(&battery.join("power_now")).filter(|value| *value != 0) {
        return Some(microwatts.unsigned_abs() as f32 / 1_000_000.0);
    }
    let current = read_i64(&battery.join("current_now"))?;
    let voltage = read_i64(&battery.join("voltage_now"))?;
    watts_from_readings(current, voltage)
}

pub fn watts_from_readings(current: i64, voltage: i64) -> Option<f32> {
    if current == 0 || voltage == 0 {
        return None;
    }
    let amps = if current.unsigned_abs() > 10_000 {
        current.unsigned_abs() as f32 / 1_000_000.0
    } else {
        current.unsigned_abs() as f32 / 1_000.0
    };
    let volts = if voltage.unsigned_abs() > 100_000 {
        voltage.unsigned_abs() as f32 / 1_000_000.0
    } else {
        voltage.unsigned_abs() as f32 / 1_000.0
    };
    Some(amps * volts)
}

/// Minutes of play left at the current draw. Charging hides the estimate.
pub fn battery_minutes_left() -> Option<i32> {
    let battery = battery_supply()?;
    if let Ok(status) = fs::read_to_string(battery.join("status")) {
        let status = status.trim();
        if status.eq_ignore_ascii_case("Charging") || status.eq_ignore_ascii_case("Full") {
            return None;
        }
    }
    if let (Some(energy), Some(power)) = (
        read_i64(&battery.join("energy_now")),
        read_i64(&battery.join("power_now")),
    ) {
        return minutes_from_energy(energy, power);
    }
    let charge = read_i64(&battery.join("charge_now"))?;
    let current = read_i64(&battery.join("current_now"))?;
    minutes_from_charge(charge, current)
}

pub fn minutes_from_energy(energy_uwh: i64, power_uw: i64) -> Option<i32> {
    let energy = energy_uwh.unsigned_abs();
    let power = power_uw.unsigned_abs();
    if energy == 0 || power == 0 {
        return None;
    }
    let minutes = ((energy as f64) * 60.0 / power as f64).round() as i32;
    (minutes > 0).then_some(minutes)
}

pub fn minutes_from_charge(charge_uah: i64, current: i64) -> Option<i32> {
    if charge_uah == 0 || current == 0 {
        return None;
    }
    let microamps = if current.unsigned_abs() > 10_000 {
        current.unsigned_abs() as f64
    } else {
        current.unsigned_abs() as f64 * 1000.0
    };
    let minutes = ((charge_uah.unsigned_abs() as f64) * 60.0 / microamps).round() as i32;
    (minutes > 0).then_some(minutes)
}

pub fn time_left_text(minutes: i32) -> String {
    if minutes < 60 {
        format!("{minutes}m")
    } else if minutes % 60 == 0 {
        format!("{}h", minutes / 60)
    } else {
        format!("{}h{:02}", minutes / 60, minutes % 60)
    }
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
    let radius = 8.0f32.min((bottom - top) * 0.5);
    rounded_rect(
        canvas,
        [left, top, right, bottom],
        radius,
        rgba(RIM, 64),
    );
    rounded_rect(
        canvas,
        [left + 1.0, top + 1.0, right - 1.0, bottom - 1.0],
        (radius - 1.0).max(0.0),
        rgba(FILL_BODY, PILL_ALPHA),
    );
}

fn rounded_rect(canvas: &mut Canvas, [left, top, right, bottom]: [f32; 4], radius: f32, color: [u8; 4]) {
    canvas.fill([left + radius, top, right - radius, bottom], color);
    canvas.fill([left, top + radius, right, bottom - radius], color);
    for (x, y) in [
        (left + radius, top + radius),
        (right - radius, top + radius),
        (left + radius, bottom - radius),
        (right - radius, bottom - radius),
    ] {
        canvas.disc([x, y], radius, color);
    }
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
    fn watts_and_time_left_follow_battery_readings() {
        let watts = watts_from_readings(2_000_000, 4_000_000).unwrap();
        assert!((watts - 8.0).abs() < 0.05);
        assert_eq!(minutes_from_energy(8_000_000, 4_000_000), Some(120));
        assert_eq!(minutes_from_charge(4_000_000, 2_000_000), Some(120));
        assert_eq!(time_left_text(45), "45m");
        assert_eq!(time_left_text(120), "2h");
        assert_eq!(time_left_text(130), "2h10");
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
