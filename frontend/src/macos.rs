use std::collections::VecDeque;
use std::error::Error;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
use gilrs::{Axis, Button, Gilrs};
use winit::application::ApplicationHandler;
use winit::dpi::PhysicalSize;
use winit::event::{ElementState, WindowEvent};
use winit::event_loop::{ActiveEventLoop, EventLoop};
use winit::keyboard::{KeyCode, PhysicalKey};
use winit::platform::pump_events::EventLoopExtPumpEvents;
use winit::window::{Window, WindowId};
use zakuro_core::services::hid::PadState;
use zakuro_gpu_standard::backend::vulkan::VulkanPresenter;
use zakuro_gpu_standard::{
    Overlay, PresentError, Presenter, ScreenFilter, ScreenImage, ScreenLayout,
};

use crate::profile;
use crate::settings::{self, Advanced, GameSettings, Rotation, Settings};

const AUDIO_RATE: f64 = 32_768.0;
const FRAME_TIME: Duration = Duration::from_nanos(16_666_667);
const CONSOLE_FPS: f64 = 60.0;
const PERF_INTERVAL: Duration = Duration::from_secs(5);

#[derive(Clone, Copy)]
struct FrameSample {
    events: Duration,
    emulation: Duration,
    readback: Duration,
    readback_bytes: u64,
    present: Duration,
    work: Duration,
    direct_gpu: bool,
    skipped_present: bool,
}

struct PerfWindow {
    started: Instant,
    samples: Vec<FrameSample>,
    missed_budget: usize,
    direct_gpu_frames: usize,
    skipped_present_frames: usize,
    readback_bytes: u64,
}

impl PerfWindow {
    fn new(now: Instant) -> Self {
        Self {
            started: now,
            samples: Vec::with_capacity(360),
            missed_budget: 0,
            direct_gpu_frames: 0,
            skipped_present_frames: 0,
            readback_bytes: 0,
        }
    }

    fn record(&mut self, sample: FrameSample) {
        if sample.work > FRAME_TIME {
            self.missed_budget += 1;
        }
        if sample.direct_gpu {
            self.direct_gpu_frames += 1;
        }
        if sample.skipped_present {
            self.skipped_present_frames += 1;
        }
        self.readback_bytes = self.readback_bytes.saturating_add(sample.readback_bytes);
        self.samples.push(sample);
    }

    fn report_if_due(&mut self, now: Instant) {
        let elapsed = now.duration_since(self.started);
        if elapsed < PERF_INTERVAL || self.samples.is_empty() {
            return;
        }

        let count = self.samples.len();
        let fps = count as f64 / elapsed.as_secs_f64();
        let console_speed = fps / CONSOLE_FPS;
        let (events_avg, events_p95) = summarize(&self.samples, |sample| sample.events);
        let (emulation_avg, emulation_p95) = summarize(&self.samples, |sample| sample.emulation);
        let (readback_avg, readback_p95) = summarize(&self.samples, |sample| sample.readback);
        let (present_avg, present_p95) = summarize(&self.samples, |sample| sample.present);
        let (work_avg, work_p95) = summarize(&self.samples, |sample| sample.work);
        let readback_mib_per_second =
            self.readback_bytes as f64 / elapsed.as_secs_f64() / (1024.0 * 1024.0);
        log::info!(
            "macOS Vulkan perf: {fps:.1} fps ({console_speed:.2}x console speed); \
             work {work_avg:.2}/{work_p95:.2} ms avg/p95; \
             events {events_avg:.2}/{events_p95:.2}; emulation {emulation_avg:.2}/{emulation_p95:.2}; \
             readback {readback_avg:.2}/{readback_p95:.2} ms, {readback_mib_per_second:.1} MiB/s; \
             present CPU {present_avg:.2}/{present_p95:.2} ms; \
             over 16.67 ms {}/{}; direct GPU {}/{}; unchanged presents skipped {}/{}",
            self.missed_budget,
            count,
            self.direct_gpu_frames,
            count,
            self.skipped_present_frames,
            count,
        );
        self.started = now;
        self.samples.clear();
        self.missed_budget = 0;
        self.direct_gpu_frames = 0;
        self.skipped_present_frames = 0;
        self.readback_bytes = 0;
    }
}

fn summarize(samples: &[FrameSample], duration: impl Fn(&FrameSample) -> Duration) -> (f64, f64) {
    let mut values: Vec<Duration> = samples.iter().map(duration).collect();
    let average =
        values.iter().map(Duration::as_secs_f64).sum::<f64>() * 1000.0 / values.len() as f64;
    values.sort_unstable();
    let p95 = values[(values.len() * 95).div_ceil(100).saturating_sub(1)].as_secs_f64() * 1000.0;
    (average, p95)
}

fn frame_period(cap: Option<&str>) -> Result<Option<Duration>, String> {
    let Some(cap) = cap else {
        return Ok(Some(FRAME_TIME));
    };
    let fps = cap
        .parse::<f64>()
        .map_err(|_| "ZAKURO_FPS_CAP must be a positive number or 0 for uncapped".to_owned())?;
    if !fps.is_finite() || fps < 0.0 {
        return Err("ZAKURO_FPS_CAP must be a positive number or 0 for uncapped".to_owned());
    }
    if fps == 0.0 {
        return Ok(None);
    }
    let period = Duration::try_from_secs_f64(1.0 / fps)
        .map_err(|_| "ZAKURO_FPS_CAP is outside the supported range".to_owned())?;
    if period.is_zero() {
        return Err("ZAKURO_FPS_CAP is too high to represent a frame period".to_owned());
    }
    Ok(Some(period))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn performance_summary_reports_average_and_nearest_rank_p95() {
        let samples: Vec<_> = (1..=20)
            .map(|milliseconds| FrameSample {
                events: Duration::from_millis(milliseconds),
                emulation: Duration::ZERO,
                readback: Duration::ZERO,
                readback_bytes: 0,
                present: Duration::ZERO,
                work: Duration::ZERO,
                direct_gpu: false,
                skipped_present: false,
            })
            .collect();

        let (average, p95) = summarize(&samples, |sample| sample.events);
        assert_eq!(average, 10.5);
        assert_eq!(p95, 19.0);
    }

    #[test]
    fn fps_cap_zero_disables_pacing_without_changing_the_default() {
        assert_eq!(frame_period(None).unwrap(), Some(FRAME_TIME));
        assert_eq!(frame_period(Some("0")).unwrap(), None);
        assert_eq!(
            frame_period(Some("120")).unwrap(),
            Some(Duration::from_nanos(8_333_333))
        );
        assert!(frame_period(Some("-1")).is_err());
        assert!(frame_period(Some("NaN")).is_err());
    }

    #[test]
    fn resolve_play_args_requires_a_rom_or_pack() {
        assert!(resolve_play_args(&[]).is_err());
        assert!(resolve_play_args(&["--save".into()]).is_err());
        assert!(resolve_play_args(&["--unknown".into(), "x.3ds".into()]).is_err());
    }
}

struct AudioOutput {
    frames: VecDeque<[i16; 2]>,
    last: [i16; 2],
    fraction: f64,
}

impl AudioOutput {
    fn next(&mut self, output_rate: u32) -> [f32; 2] {
        self.fraction += AUDIO_RATE / f64::from(output_rate);
        while self.fraction >= 1.0 {
            self.last = self.frames.pop_front().unwrap_or([0, 0]);
            self.fraction -= 1.0;
        }
        [
            f32::from(self.last[0]) / 32768.0,
            f32::from(self.last[1]) / 32768.0,
        ]
    }

    fn queue(&mut self, frames: &[[i16; 2]]) {
        self.frames.extend(frames.iter().copied());
        while self.frames.len() > 65_536 {
            self.frames.pop_front();
        }
    }
}

fn audio_stream() -> Result<(cpal::Stream, Arc<Mutex<AudioOutput>>), Box<dyn Error>> {
    let device = cpal::default_host()
        .default_output_device()
        .ok_or("no macOS audio output device is available")?;
    let supported = device.default_output_config()?;
    let config = supported.config();
    let output = Arc::new(Mutex::new(AudioOutput {
        frames: VecDeque::new(),
        last: [0; 2],
        fraction: 0.0,
    }));
    let channels = usize::from(config.channels);
    let rate = config.sample_rate.0;
    let on_error = |error| log::error!("CoreAudio stream failed: {error}");

    let stream = match supported.sample_format() {
        cpal::SampleFormat::F32 => {
            let output = output.clone();
            device.build_output_stream(
                &config,
                move |data: &mut [f32], _| {
                    if let Ok(mut state) = output.lock() {
                        for sample in data.chunks_mut(channels) {
                            let frame = state.next(rate);
                            if !sample.is_empty() {
                                sample[0] = frame[0];
                            }
                            if sample.len() > 1 {
                                sample[1] = frame[1];
                            }
                            sample.iter_mut().skip(2).for_each(|channel| *channel = 0.0);
                        }
                    } else {
                        data.fill(0.0);
                    }
                },
                on_error,
                None,
            )?
        }
        cpal::SampleFormat::I16 => {
            let output = output.clone();
            device.build_output_stream(
                &config,
                move |data: &mut [i16], _| {
                    if let Ok(mut state) = output.lock() {
                        for sample in data.chunks_mut(channels) {
                            let frame = state.next(rate);
                            if !sample.is_empty() {
                                sample[0] = (frame[0] * 32767.0) as i16;
                            }
                            if sample.len() > 1 {
                                sample[1] = (frame[1] * 32767.0) as i16;
                            }
                            sample.iter_mut().skip(2).for_each(|channel| *channel = 0);
                        }
                    } else {
                        data.fill(0);
                    }
                },
                on_error,
                None,
            )?
        }
        cpal::SampleFormat::U16 => {
            let output = output.clone();
            device.build_output_stream(
                &config,
                move |data: &mut [u16], _| {
                    if let Ok(mut state) = output.lock() {
                        for sample in data.chunks_mut(channels) {
                            let frame = state.next(rate);
                            if !sample.is_empty() {
                                sample[0] = ((frame[0] + 1.0) * 32767.5) as u16;
                            }
                            if sample.len() > 1 {
                                sample[1] = ((frame[1] + 1.0) * 32767.5) as u16;
                            }
                            sample
                                .iter_mut()
                                .skip(2)
                                .for_each(|channel| *channel = u16::MAX / 2);
                        }
                    } else {
                        data.fill(u16::MAX / 2);
                    }
                },
                on_error,
                None,
            )?
        }
        format => return Err(format!("unsupported CoreAudio sample format: {format:?}").into()),
    };
    stream.play()?;
    Ok((stream, output))
}

fn key_button(key: KeyCode) -> Option<PadState> {
    Some(match key {
        KeyCode::KeyX => PadState::A,
        KeyCode::KeyZ => PadState::B,
        KeyCode::KeyA => PadState::X,
        KeyCode::KeyS => PadState::Y,
        KeyCode::Enter => PadState::START,
        KeyCode::Backspace => PadState::SELECT,
        KeyCode::KeyQ => PadState::L,
        KeyCode::KeyW => PadState::R,
        KeyCode::Digit1 => PadState::ZL,
        KeyCode::Digit2 => PadState::ZR,
        KeyCode::ArrowRight => PadState::RIGHT,
        KeyCode::ArrowLeft => PadState::LEFT,
        KeyCode::ArrowUp => PadState::UP,
        KeyCode::ArrowDown => PadState::DOWN,
        _ => return None,
    })
}

fn key_circle(key: KeyCode) -> Option<(f32, f32)> {
    // IJKL as circle pad (arrows stay as D-pad).
    Some(match key {
        KeyCode::KeyI => (0.0, 1.0),
        KeyCode::KeyK => (0.0, -1.0),
        KeyCode::KeyJ => (-1.0, 0.0),
        KeyCode::KeyL => (1.0, 0.0),
        _ => return None,
    })
}

fn apply_gamepad(
    gilrs: &Gilrs,
    buttons: &mut PadState,
    circle: &mut (f32, f32),
    c_stick: &mut (f32, f32),
) {
    for (_id, gamepad) in gilrs.gamepads() {
        let mut map = |button: Button, bit: PadState| {
            if gamepad.is_pressed(button) {
                buttons.insert(bit);
            }
        };
        map(Button::South, PadState::B);
        map(Button::East, PadState::A);
        map(Button::West, PadState::Y);
        map(Button::North, PadState::X);
        map(Button::LeftTrigger, PadState::L);
        map(Button::RightTrigger, PadState::R);
        map(Button::LeftTrigger2, PadState::ZL);
        map(Button::RightTrigger2, PadState::ZR);
        map(Button::Select, PadState::SELECT);
        map(Button::Start, PadState::START);
        map(Button::DPadUp, PadState::UP);
        map(Button::DPadDown, PadState::DOWN);
        map(Button::DPadLeft, PadState::LEFT);
        map(Button::DPadRight, PadState::RIGHT);

        let dead = 0.2_f32;
        let axis = |a: Axis| gamepad.axis_data(a).map(|v| v.value()).unwrap_or(0.0);
        let lx = axis(Axis::LeftStickX);
        let ly = axis(Axis::LeftStickY);
        if lx.abs() > dead || ly.abs() > dead {
            *circle = (lx, ly);
        }
        let rx = axis(Axis::RightStickX);
        let ry = axis(Axis::RightStickY);
        if rx.abs() > dead || ry.abs() > dead {
            *c_stick = (rx, ry);
        }
        break;
    }
}

#[derive(Default)]
struct MacWindow {
    window: Option<Window>,
    presenter: Option<VulkanPresenter>,
    buttons: PadState,
    circle_keys: (f32, f32),
    running: bool,
    paused: bool,
    pause_chord_held: bool,
    force_present: bool,
    error: Option<String>,
    show_hud: bool,
}

impl ApplicationHandler for MacWindow {
    fn resumed(&mut self, event_loop: &ActiveEventLoop) {
        if self.window.is_some() || self.error.is_some() {
            return;
        }
        let window = match event_loop.create_window(
            Window::default_attributes()
                .with_title("Apricot Native")
                .with_inner_size(PhysicalSize::new(800, 720))
                .with_min_inner_size(PhysicalSize::new(400, 360)),
        ) {
            Ok(window) => window,
            Err(error) => {
                self.error = Some(format!("could not create the macOS window: {error}"));
                event_loop.exit();
                return;
            }
        };
        let size = window.inner_size();
        let mut presenter =
            match VulkanPresenter::new(&window, (size.width.max(1), size.height.max(1))) {
                Ok(presenter) => presenter,
                Err(error) => {
                    self.error = Some(format!(
                        "could not create the macOS Vulkan presenter: {error}"
                    ));
                    event_loop.exit();
                    return;
                }
            };
        presenter.set_layout(ScreenLayout::Stacked);
        presenter.set_scaling(ScreenFilter::Pixels, false);
        self.presenter = Some(presenter);
        self.window = Some(window);
        self.running = true;
    }

    fn window_event(&mut self, event_loop: &ActiveEventLoop, _: WindowId, event: WindowEvent) {
        match event {
            WindowEvent::CloseRequested => {
                self.running = false;
                event_loop.exit();
            }
            WindowEvent::Resized(size) => {
                if let Some(presenter) = &mut self.presenter {
                    presenter.resize(size.width, size.height);
                }
                self.force_present = true;
            }
            WindowEvent::RedrawRequested => {
                self.force_present = true;
            }
            WindowEvent::KeyboardInput { event, .. } => {
                if let PhysicalKey::Code(key) = event.physical_key {
                    if key == KeyCode::Escape && event.state == ElementState::Pressed {
                        // Esc toggles pause; close the window to quit.
                        self.paused = !self.paused;
                        self.force_present = true;
                        if let Some(window) = &self.window {
                            window.set_title(if self.paused {
                                "Apricot Native — Paused (Esc to resume)"
                            } else {
                                "Apricot Native"
                            });
                        }
                    } else if key == KeyCode::KeyP && event.state == ElementState::Pressed {
                        // P also toggles pause (handy when Esc is remapped).
                        self.paused = !self.paused;
                        self.force_present = true;
                        if let Some(window) = &self.window {
                            window.set_title(if self.paused {
                                "Apricot Native — Paused (Esc/P to resume)"
                            } else {
                                "Apricot Native"
                            });
                        }
                    } else if let Some(button) = key_button(key) {
                        match event.state {
                            ElementState::Pressed => self.buttons.insert(button),
                            ElementState::Released => self.buttons.remove(button),
                        };
                    } else if let Some((x, y)) = key_circle(key) {
                        match event.state {
                            ElementState::Pressed => {
                                if x != 0.0 {
                                    self.circle_keys.0 = x;
                                }
                                if y != 0.0 {
                                    self.circle_keys.1 = y;
                                }
                            }
                            ElementState::Released => {
                                if x != 0.0 && self.circle_keys.0 == x {
                                    self.circle_keys.0 = 0.0;
                                }
                                if y != 0.0 && self.circle_keys.1 == y {
                                    self.circle_keys.1 = 0.0;
                                }
                            }
                        }
                    }
                }
            }
            _ => {}
        }
    }
}

fn default_data_dir() -> PathBuf {
    std::env::var_os("ZAKURO_DATA")
        .map(PathBuf::from)
        .or_else(|| {
            std::env::var_os("HOME")
                .map(|home| PathBuf::from(home).join("Library/Application Support/Apricot Native"))
        })
        .unwrap_or_else(|| PathBuf::from("."))
}

/// Resolve a ROM path the way the Android launcher hands packs to Game:
/// either a `game.3ds` file, or a settled pack folder that contains one.
/// Optional `--save <dir>` overrides the Zakuro data directory.
fn resolve_play_args(args: &[String]) -> Result<(PathBuf, PathBuf), Box<dyn Error>> {
    let mut rom_arg: Option<&str> = None;
    let mut save_arg: Option<&str> = None;
    let mut index = 0;
    while index < args.len() {
        match args[index].as_str() {
            "--save" => {
                index += 1;
                save_arg = args.get(index).map(String::as_str);
                if save_arg.is_none() {
                    return Err("usage: apricot-native [--save <dir>] <game.3ds|pack-folder>".into());
                }
            }
            flag if flag.starts_with('-') => {
                return Err(format!("unknown option: {flag}").into());
            }
            value => {
                if rom_arg.is_some() {
                    return Err("usage: apricot-native [--save <dir>] <game.3ds|pack-folder>".into());
                }
                rom_arg = Some(value);
            }
        }
        index += 1;
    }
    let Some(rom_arg) = rom_arg else {
        return Err("usage: apricot-native [--save <dir>] <game.3ds|pack-folder>".into());
    };
    let path = PathBuf::from(rom_arg);
    let (rom, pack_data) = if path.is_dir() {
        let rom = path.join("game.3ds");
        if !rom.is_file() {
            return Err(format!("pack folder has no game.3ds: {}", path.display()).into());
        }
        (rom, Some(path.join("data")))
    } else if path.is_file() {
        (path, None)
    } else {
        return Err(format!("game not found: {rom_arg}").into());
    };
    let data = save_arg
        .map(PathBuf::from)
        .or(pack_data)
        .unwrap_or_else(default_data_dir);
    Ok((rom, data))
}


/// Global `settings.toml` plus pack `data/settings.toml`, merged the way
/// handheld does (`apply_game_settings` + `Advanced::of`).
fn load_merged_settings(data: &std::path::Path, rom: &std::path::Path) -> (Settings, GameSettings, Advanced) {
    let global_path = settings::config_dir().join("settings.toml");
    let mut settings: Settings = settings::load(&global_path);
    let game_path = data.join("settings.toml");
    let game: GameSettings = settings::load(&game_path);
    log::info!(
        "loaded settings from {} and {}",
        global_path.display(),
        game_path.display()
    );

    let title_id = title_id_from_rom(rom);
    let profile = title_id
        .and_then(|id| profile::find(&profile::titles_dir(), id))
        .unwrap_or_default();
    let advanced = Advanced::of(&game, &profile, &settings.advanced);
    advanced.export();

    settings::apply_game_settings(&mut settings, &game);
    if game.swapped.is_none() {
        match settings.secondary_display {
            settings::SecondaryDisplay::Top => settings.swapped = true,
            settings::SecondaryDisplay::Bottom => settings.swapped = false,
            settings::SecondaryDisplay::Off => {}
        }
    }
    match settings.rotation {
        Rotation::Auto => {}
        Rotation::Clockwise => std::env::set_var("ZAKURO_PANEL_ROTATE", "90"),
        Rotation::CounterClockwise => std::env::set_var("ZAKURO_PANEL_ROTATE", "270"),
        Rotation::Off => std::env::set_var("ZAKURO_PANEL_ROTATE", "0"),
    }
    (settings, game, advanced)
}

fn title_id_from_rom(rom: &std::path::Path) -> Option<u64> {
    // Prefer pack folder name when it is already a hex title id.
    if let Some(name) = rom.parent().and_then(|p| p.file_name()).and_then(|n| n.to_str()) {
        if name.len() == 16 && name.chars().all(|c| c.is_ascii_hexdigit()) {
            return u64::from_str_radix(name, 16).ok();
        }
    }
    if let Some(name) = rom.file_stem().and_then(|n| n.to_str()) {
        if name.len() == 16 && name.chars().all(|c| c.is_ascii_hexdigit()) {
            return u64::from_str_radix(name, 16).ok();
        }
    }
    None
}

pub fn run(args: Vec<String>) {
    if let Err(error) = run_inner(args) {
        eprintln!("Apricot Native could not start: {error}");
        std::process::exit(1);
    }
}

fn run_inner(args: Vec<String>) -> Result<(), Box<dyn Error>> {
    env_logger::Builder::from_env(env_logger::Env::default().default_filter_or("info")).init();
    let (rom, data) = resolve_play_args(&args)?;
    std::fs::create_dir_all(&data)?;
    log::info!("playing {} (data {})", rom.display(), data.display());

    let (settings, game, advanced) = load_merged_settings(&data, &rom);
    log::info!(
        "device settings (resolution {}, frame_cap {}, smooth {}, hud {}, advanced.fast {})",
        settings.resolution,
        settings.frame_cap,
        settings.smooth,
        settings.show_performance || settings.show_fps,
        advanced.fast
    );

    let mut event_loop = EventLoop::new()?;
    let mut app = MacWindow {
        show_hud: settings.show_fps || settings.show_performance,
        ..MacWindow::default()
    };
    event_loop.pump_app_events(Some(Duration::ZERO), &mut app);
    if let Some(error) = app.error.take() {
        return Err(error.into());
    }
    if app.presenter.is_none() {
        return Err("the macOS window was not initialized".into());
    }
    if let Some(presenter) = &mut app.presenter {
        presenter.set_scaling(
            if settings.smooth {
                ScreenFilter::Smooth
            } else {
                ScreenFilter::Pixels
            },
            false,
        );
    }

    let gpu_device = app.presenter.as_ref().and_then(VulkanPresenter::shared_device);
    let language = game
        .language
        .or(settings.language)
        .unwrap_or(zakuro_core::services::cfg::LANGUAGE_ENGLISH);
    let region = game
        .region
        .or(settings.region)
        .unwrap_or(zakuro_core::services::cfg::REGION_USA);
    let mut config = zakuro_core::Config {
        hardware_renderer: true,
        software_draws: !advanced.gpu_drawing,
        gpu_device,
        data_dir: Some(data),
        find_recompiled: true,
        language,
        region,
        user_name: settings.name.clone(),
        new3ds: advanced.new3ds,
        ..zakuro_core::Config::default()
    };
    config.resolution = std::env::var("ZAKURO_RESOLUTION")
        .ok()
        .and_then(|v| v.parse().ok())
        .unwrap_or(settings.resolution)
        .clamp(1.0, 4.0);
    let mut system = zakuro_core::loader::load(&rom, config)?;
    if std::env::var_os("ZAKURO_SYNC_GPU").is_none() {
        system.enable_async_gpu();
        system.realtime_gpu = std::env::var_os("ZAKURO_GPU_REALTIME").is_some();
    } else {
        log::info!("GPU thread off, ZAKURO_SYNC_GPU");
    }
    let (audio, audio_output) = audio_stream()?;
    let _audio = audio;
    let mut gilrs = match Gilrs::new() {
        Ok(gilrs) => Some(gilrs),
        Err(error) => {
            log::warn!("gamepad support unavailable: {error}");
            None
        }
    };
    let perf_duration = match std::env::var("ZAKURO_PERF_SECONDS") {
        Ok(seconds) => Some(Duration::from_secs(seconds.parse()?)),
        Err(std::env::VarError::NotPresent) => None,
        Err(error) => return Err(error.into()),
    };
    let fps_cap = match std::env::var("ZAKURO_FPS_CAP") {
        Ok(cap) => frame_period(Some(&cap)).map_err(|error| {
            std::io::Error::new(std::io::ErrorKind::InvalidInput, error)
        })?,
        Err(std::env::VarError::NotPresent) => {
            let cap = settings.frame_cap;
            if cap == 0 {
                frame_period(Some("0")).expect("uncapped")
            } else {
                frame_period(Some(&cap.to_string())).unwrap_or_else(|_| {
                    frame_period(None).expect("default frame period")
                })
            }
        }
        Err(error) => return Err(error.into()),
    };
    if fps_cap.is_none() {
        log::info!("frame pacing disabled; ZAKURO_FPS_CAP=0 runs as fast as the renderer allows");
    }
    let show_hud = app.show_hud || std::env::var_os("ZAKURO_PERF").is_some();
    let run_started = Instant::now();
    let mut next_frame = Instant::now();
    let mut next_event_poll = Instant::now();
    let mut perf = (show_hud || std::env::var_os("ZAKURO_PERF").is_some())
        .then(|| PerfWindow::new(Instant::now()));
    let mut hud_frames = 0usize;
    let mut hud_started = Instant::now();

    while app.running {
        let frame_started = Instant::now();
        let events_time = if fps_cap.is_some() || Instant::now() >= next_event_poll {
            let events_started = Instant::now();
            event_loop.pump_app_events(Some(Duration::ZERO), &mut app);
            next_event_poll = Instant::now() + FRAME_TIME;
            events_started.elapsed()
        } else {
            Duration::ZERO
        };
        if let Some(error) = app.error.take() {
            return Err(error.into());
        }
        if !app.running {
            break;
        }

        let mut buttons = app.buttons;
        let mut circle = app.circle_keys;
        let mut c_stick = (0.0_f32, 0.0_f32);
        if let Some(gilrs) = &mut gilrs {
            while let Some(_event) = gilrs.next_event() {}
            apply_gamepad(gilrs, &mut buttons, &mut circle, &mut c_stick);
        }
        // Select+Start toggles pause (edge-triggered).
        let chord = buttons.contains(PadState::SELECT) && buttons.contains(PadState::START);
        if chord && !app.pause_chord_held {
            app.paused = !app.paused;
            app.force_present = true;
            if let Some(window) = &app.window {
                window.set_title(if app.paused {
                    "Apricot Native — Paused (Esc/P to resume)"
                } else {
                    "Apricot Native"
                });
            }
        }
        app.pause_chord_held = chord;

        let emulation_time;
        if app.paused {
            emulation_time = Duration::ZERO;
            if let Ok(mut output) = audio_output.lock() {
                output.queue(&[]);
            }
        } else {
            system.services.hid.input.buttons = buttons;
            system.services.hid.input.circle_x = circle.0;
            system.services.hid.input.circle_y = circle.1;
            system.services.hid.input.c_stick_x = c_stick.0;
            system.services.hid.input.c_stick_y = c_stick.1;
            let emulation_started = Instant::now();
            match system.run_frame() {
                zakuro_core::FrameOutcome::Completed => {}
                zakuro_core::FrameOutcome::Exited => break,
                zakuro_core::FrameOutcome::Faulted => {
                    return Err("the game stopped after a CPU fault; see the log for details".into());
                }
            }
            emulation_time = emulation_started.elapsed();
            if let Ok(mut output) = audio_output.lock() {
                output.queue(&system.take_audio());
            }
        }

        let should_present = app.paused || system.direct_panel_changed() || app.force_present;
        let (mut direct_gpu, mut readback_time, mut readback_bytes, mut present_time) =
            (false, Duration::ZERO, 0, Duration::ZERO);
        if should_present {
            let presenter_device = app.presenter.as_ref().and_then(VulkanPresenter::shared_device);
            let renderer_matches = presenter_device
                .as_ref()
                .zip(system.config.gpu_device.as_ref())
                .is_some_and(|(presenter, renderer)| std::sync::Arc::ptr_eq(presenter, renderer));
            let top_gpu = renderer_matches.then(|| system.direct_screen_image(zakuro_common::Screen::Top)).flatten();
            let bottom_gpu = renderer_matches.then(|| system.direct_screen_image(zakuro_common::Screen::Bottom)).flatten();
            direct_gpu = top_gpu.is_some() || bottom_gpu.is_some();
            let readback_started = Instant::now();
            let top = top_gpu.is_none().then(|| system.read_screen_scaled(zakuro_common::Screen::Top));
            let bottom = bottom_gpu.is_none().then(|| system.read_screen_scaled(zakuro_common::Screen::Bottom));
            readback_time = readback_started.elapsed();
            readback_bytes = top
                .as_ref()
                .map_or(0, |image| image.0.len() as u64)
                .saturating_add(bottom.as_ref().map_or(0, |image| image.0.len() as u64));
            let present_started = Instant::now();
            let presentation = app
                .presenter
                .as_mut()
                .expect("presenter remains alive with its window")
                .present(
                    ScreenImage {
                        width: top_gpu.map_or_else(|| top.as_ref().map_or(0, |image| image.1), |image| image.1),
                        height: top_gpu.map_or_else(|| top.as_ref().map_or(0, |image| image.2), |image| image.2),
                        pixels: top.as_ref().map_or(&[], |image| image.0.as_slice()),
                        gpu: top_gpu.map(|image| image.0),
                    },
                    ScreenImage {
                        width: bottom_gpu.map_or_else(|| bottom.as_ref().map_or(0, |image| image.1), |image| image.1),
                        height: bottom_gpu.map_or_else(|| bottom.as_ref().map_or(0, |image| image.2), |image| image.2),
                        pixels: bottom.as_ref().map_or(&[], |image| image.0.as_slice()),
                        gpu: bottom_gpu.map(|image| image.0),
                    },
                    ScreenImage {
                        width: 0,
                        height: 0,
                        pixels: &[],
                        gpu: None,
                    },
                    &Overlay::default(),
                );
            present_time = present_started.elapsed();
            match presentation {
                Ok(()) => app.force_present = false,
                Err(PresentError::OutOfDate) => {}
                Err(error) => return Err(format!("Vulkan presentation failed: {error}").into()),
            }
        }

        if !app.paused {
            hud_frames += 1;
        }
        if show_hud && !app.paused && hud_started.elapsed() >= Duration::from_secs(1) {
            let fps = hud_frames as f64 / hud_started.elapsed().as_secs_f64();
            if let Some(window) = &app.window {
                window.set_title(&format!("Apricot Native — {fps:.0} fps"));
            }
            hud_frames = 0;
            hud_started = Instant::now();
        }

        if let Some(perf) = &mut perf {
            perf.record(FrameSample {
                events: events_time,
                emulation: emulation_time,
                readback: readback_time,
                readback_bytes,
                present: present_time,
                work: frame_started.elapsed(),
                direct_gpu,
                skipped_present: !should_present,
            });
            perf.report_if_due(Instant::now());
        }

        if let Some(period) = fps_cap {
            next_frame += period;
            if let Some(wait) = next_frame.checked_duration_since(Instant::now()) {
                std::thread::sleep(wait);
            } else {
                next_frame = Instant::now();
            }
        } else {
            next_frame = Instant::now();
        }
        if perf_duration.is_some_and(|duration| run_started.elapsed() >= duration) {
            break;
        }
    }

    system.stop_gpu();
    Ok(())
}
