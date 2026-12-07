//! Apricot Native: a recompiled Nintendo 3DS game on a handheld without a
//! window system, an R36S under ArkOS: the screens on the panel through KMS,
//! the buttons from evdev, the sound through ALSA.
//!
//! ZAKURO_KMS=1 ZAKURO_RECOMPILED=title.so ZAKURO_DATA=dir pocket-native <rom>
//!
//! A tap of FN, or L3 and R2 together, opens the menu, FN+Start quits (Select+Start on the RG351P/M), a tap
//! of L2 or FN+L1 swaps the screens, FN+R1 shows both or one big, FN+Select
//! turns the d-pad into the circle pad or the touch cursor, L3 doing for FN
//! in these, the right stick moves the touch cursor and R2 touches, or tilts
//! the console with L2 held, and R3 makes it the C-stick with L2 and R2 as
//! ZL and ZR, and back. Reset in the menu exits with 3, for the
//! launcher to start the game again.
//!
//! pocket-native --probe <rom> [frames] tries a game as fast as it runs and
//! writes a report of how it went, see probe.rs.

mod busy;
mod crash;
mod font;
mod hint;
pub mod input;
mod keyboard;
mod layout;
pub mod frame_bridge;
mod menu;
mod performance;
mod probe;
mod profile;
mod profiler;
mod readahead;
pub mod settings;
pub mod copy;
pub mod settings_help;
pub mod game_settings;
mod sound;
mod touch;

use std::collections::HashSet;
use std::path::PathBuf;
use std::sync::{mpsc, Arc, Mutex, OnceLock};
use std::time::{Duration, Instant};

use zakuro_core::services::hid::{parse_input_script, scripted_input, InputState, PadState};
use zakuro_core::{loader, Config, FrameOutcome, System};
use zakuro_gpu::Overlay;

use crate::font::{Canvas, Font};
use crate::input::{Pad, B, FN, L1, L2, L3, R1, R2, R3, SELECT, START};
use crate::menu::{Action, Menu, Status};
use crate::performance::FrameHistory;
use crate::profile::Profile;
use crate::settings::{Advanced, Aspect, Cursor, Dpad, GameSettings, Layout, Power, RightStick, Rotation, Settings, Stick};

/// the exit code that asks the launcher to start the game again.
const RESET: i32 = 3;
const PANEL: (u32, u32) = (640, 480);

pub type TextInputHandler = fn(
    &str,
    &str,
    usize,
    &[String],
    bool,
    bool,
    Option<&str>,
) -> Result<Option<(String, usize)>, String>;

/// Opens the pause-hosted Peanuts-style stats card (Android PocketUi dialog).
/// Returns true when settings may have changed and should be reloaded.
pub type StatsUiHandler = fn() -> Result<bool, String>;

/// Opens the pause-hosted Orchard Mist Settings sheet (Android PocketUi).
/// Returns a host action: resume, changed, quit, reset, edit_controls.
pub type PauseUiHandler = fn() -> Result<String, String>;

static TEXT_INPUT_HANDLER: OnceLock<TextInputHandler> = OnceLock::new();
static STATS_UI_HANDLER: OnceLock<StatsUiHandler> = OnceLock::new();
static PAUSE_UI_HANDLER: OnceLock<PauseUiHandler> = OnceLock::new();

pub fn set_text_input_handler(handler: TextInputHandler) {
    if TEXT_INPUT_HANDLER.set(handler).is_err() {
        log::warn!("keyboard: an Android text input handler is already installed");
    }
}

pub fn set_stats_ui_handler(handler: StatsUiHandler) {
    if STATS_UI_HANDLER.set(handler).is_err() {
        log::warn!("stats: an Android stats UI handler is already installed");
    }
}

pub fn set_pause_ui_handler(handler: PauseUiHandler) {
    if PAUSE_UI_HANDLER.set(handler).is_err() {
        log::warn!("pause: an Android pause UI handler is already installed");
    }
}

#[cfg(target_os = "android")]
pub fn set_vulkan_window(second: bool, window: *mut std::ffi::c_void, size: (i32, i32)) -> Result<(), String> {
    let size = (
        u32::try_from(size.0).map_err(|_| format!("invalid Android surface width: {}", size.0))?,
        u32::try_from(size.1).map_err(|_| format!("invalid Android surface height: {}", size.1))?,
    );
    zakuro_core::graphics::set_android_window(second, window, size)
}

fn external_text_input(request: &zakuro_core::services::keyboard::Request) -> Option<(String, usize)> {
    let handler = *TEXT_INPUT_HANDLER.get()?;
    if request.buttons.is_empty() {
        log::error!("keyboard: the title requested text without any response buttons");
        return None;
    }
    let mut text = request.text.clone();
    let mut warning = None;
    loop {
        let response = match handler(
            &request.hint,
            &text,
            request.max_length,
            &request.buttons,
            request.password,
            request.numpad.is_some(),
            warning.as_deref(),
        ) {
            Ok(Some(response)) => response,
            Ok(None) => return Some((text, 0)),
            Err(error) => {
                log::error!("keyboard: Android text input failed ({error}); using the drawn keyboard");
                return None;
            }
        };
        text = response.0;
        let button = response.1.min(request.buttons.len().saturating_sub(1));
        if button == request.buttons.len().saturating_sub(1) {
            if let Some(reason) = request.refusal(&text) {
                warning = Some(reason);
                continue;
            }
        }
        return Some((text, button));
    }
}

/// takes up the game's options: the draws they leave out, on top of
/// ZAKURO_DROP_DRAWS, the bottom screen's rate and skipping, and the right
/// eye's.
fn apply_options(
    system: &mut System,
    game: &GameSettings,
    profile: &Profile,
    base: &str,
    global_advanced: &Option<Advanced>,
) {
    let mut rules = vec![base.to_owned()];
    let mut full_rate = false;
    for option in &profile.options {
        let on = game.options.get(&option.name).copied().unwrap_or(option.default);
        if !on {
            rules.extend(option.drops_when_off.iter().cloned());
        }
        full_rate |= on && option.bottom_full_rate_when_on;
    }
    zakuro_gpu::set_drops(&rules.join(","));
    system.set_bottom_full_rate(full_rate);
    let advanced = Advanced::of(game, profile, global_advanced);
    system.set_skip_bottom(advanced.skip_bottom);
    system.set_skip_right_eye(advanced.skip_right_eye);
}

/// a .3ds/.cci image's title id from its header, 0 for anything else.
fn title_id_of(path: &str) -> u64 {
    let mut header = [0u8; 0x110];
    let read = std::fs::File::open(path).and_then(|mut file| std::io::Read::read_exact(&mut file, &mut header));
    if read.is_err() || &header[0x100..0x104] != b"NCSD" {
        return 0;
    }
    u64::from_le_bytes(header[0x108..0x110].try_into().unwrap())
}

/// POCKET_NATIVE_POWER names a program the launcher gives for the system's
/// CPU and GPU speeds, run with saver, balanced or performance.
fn apply_power(power: Power) {
    let Some(program) = std::env::var_os("POCKET_NATIVE_POWER") else { return };
    let mode = match power {
        Power::Saver => "saver",
        Power::Balanced => "balanced",
        Power::Performance => "performance",
    };
    if let Err(error) = std::process::Command::new(&program).arg(mode).spawn() {
        log::warn!("could not run {}, {error}", program.to_string_lossy());
    }
}

/// global display defaults stay global; these three fields are per-game
/// overrides only when explicitly changed in the game menu.
fn reload_pause_settings(
    settings_path: &std::path::Path,
    game_path: &std::path::Path,
    settings: &mut Settings,
    game: &mut GameSettings,
) {
    let reloaded: Settings = settings::load(settings_path);
    let reloaded_game: GameSettings = settings::load(game_path);
    *settings = reloaded;
    (settings.layout, settings.swapped) = (
        reloaded_game.layout.unwrap_or(settings.layout),
        reloaded_game.swapped.unwrap_or(settings.swapped),
    );
    settings.frame_cap = reloaded_game.frame_cap.unwrap_or(settings.frame_cap);
    *game = reloaded_game;
}

fn save_settings(settings_path: &std::path::Path, settings: &Settings, global_controls: (Layout, bool, u32)) {
    let mut global = settings.clone();
    (global.layout, global.swapped, global.frame_cap) = global_controls;
    settings::save(settings_path, &global);
}

fn save_game_controls(game: &mut GameSettings, settings: &Settings, initial: (Layout, bool, u32)) {
    if game.layout.is_some() || settings.layout != initial.0 {
        game.layout = Some(settings.layout);
    }
    if game.swapped.is_some() || settings.swapped != initial.1 {
        game.swapped = Some(settings.swapped);
    }
    if game.frame_cap.is_some() || settings.frame_cap != initial.2 {
        game.frame_cap = Some(settings.frame_cap);
    }
}

/// runs the frontend with the program's arguments, the ROM first, or
/// --probe, the ROM and frames. Ends the process when the game is done.
pub fn run(mut args: Vec<String>) {
    let probing = args.first().is_some_and(|arg| arg == "--probe");
    if probing {
        args.remove(0);
        probe::start_logging();
        crash::watch(None);
    } else {
        let mut logger = env_logger::Builder::from_env(env_logger::Env::default().default_filter_or("info"));
        // POCKET_NATIVE_LOG=file logs there in place of standard error, which
        // goes nowhere in an Android app
        // the last run's kept beside it, a crash's lines not lost to a restart
        let file = std::env::var_os("POCKET_NATIVE_LOG").and_then(|path| {
            let path = std::path::PathBuf::from(path);
            let _ = std::fs::rename(&path, path.with_extension("prev.txt"));
            std::fs::File::create(path).ok()
        });
        let crash_log = file.as_ref().and_then(|file| file.try_clone().ok()).map(std::os::fd::IntoRawFd::into_raw_fd);
        if let Some(file) = file {
            logger.target(env_logger::Target::Pipe(Box::new(file)));
        }
        logger.init();
        crash::watch(crash_log);
        // a note from a program around the frontend, which has no log of its own
        if let Ok(note) = std::env::var("POCKET_NATIVE_NOTE") {
            log::info!("{note}");
        }
    }
    let Some(path) = args.first().cloned() else {
        eprintln!("usage: pocket-native <rom>, or pocket-native --probe <rom> [frames]");
        std::process::exit(2);
    };
    let data = PathBuf::from(std::env::var_os("ZAKURO_DATA").unwrap_or_else(|| ".".into()));
    let game_path = data.join("settings.toml");
    let mut game: GameSettings = settings::load(&game_path);
    // a game made only for Europe or Australia starts on a console of its own region
    let default_region = if game.region.is_none() && loader::region_lockout(&path).is_some_and(|regions| regions & 2 == 0 && regions & 0xC != 0) {
        log::info!("a game for Europe, it starts on a European console");
        zakuro_core::services::cfg::REGION_EUROPE
    } else {
        zakuro_core::services::cfg::REGION_USA
    };
    let profile = profile::find(&profile::titles_dir(), title_id_of(&path)).unwrap_or_default();
    let settings_path = settings::config_dir().join("settings.toml");
    let mut settings: Settings = settings::load(&settings_path);
    let advanced = Advanced::of(&game, &profile, &settings.advanced);
    advanced.export();
    settings.export_presenter_options();
    let global_controls = (settings.layout, settings.swapped, settings.frame_cap);
    // the old default, which games put in every name field
    if settings.name == "Zakuro" {
        settings.name = "Player".into();
    }
    // ZAKURO_GPU_BACKEND from the launcher wins over settings.toml
    if let Ok(raw) = std::env::var("ZAKURO_GPU_BACKEND") {
        settings.gpu_backend = match raw.to_ascii_lowercase().as_str() {
            "gles" | "opengl" | "opengles" => settings::GpuBackend::Gles,
            "angle" | "angle-vulkan" => settings::GpuBackend::Angle,
            "vulkan" | "vk" => settings::GpuBackend::Vulkan,
            "auto" => settings::GpuBackend::Auto,
            _ => settings.gpu_backend,
        };
    }
    let mut effective_backend = settings.gpu_backend.effective();
    if effective_backend == settings::GpuBackend::Angle {
        #[cfg(target_os = "android")]
        std::env::set_var("ZAKURO_GLES_IMPLEMENTATION", "angle");
        #[cfg(not(target_os = "android"))]
        {
            log::error!("ANGLE/Vulkan is only available in the Android build");
            return;
        }
    } else {
        #[cfg(target_os = "android")]
        std::env::remove_var("ZAKURO_GLES_IMPLEMENTATION");
    }
    let driver = std::env::var("ZAKURO_VK_DRIVER").unwrap_or_else(|_| "system".into());
    log::info!(
        "GPU backend: {} (effective {}), driver: {}",
        settings.gpu_backend.as_str(),
        effective_backend.as_str(),
        driver
    );
    // the layout this game was left in, over the one used last
    (settings.layout, settings.swapped) = (game.layout.unwrap_or(settings.layout), game.swapped.unwrap_or(settings.swapped));
    // Azahar-style secondary display: when dual is on and this game has no
    // explicit swap, Top/Bottom pick which 3DS screen sits on the companion.
    if game.swapped.is_none() {
        match settings.secondary_display {
            settings::SecondaryDisplay::Top => settings.swapped = true,
            settings::SecondaryDisplay::Bottom => settings.swapped = false,
            settings::SecondaryDisplay::Off => {}
        }
    }
    #[cfg(target_os = "android")]
    {
        let stretched = settings.aspect == Aspect::Stretch || settings.stretched.stretches(settings.swapped);
        zakuro_core::graphics::set_android_second_screen_options(settings.swapped, stretched);
        if effective_backend == settings::GpuBackend::Vulkan {
            if let Err(error) = zakuro_core::graphics::activate_android_vulkan() {
                log::warn!("Vulkan presenter initialization failed ({error}); falling back to GLES");
                zakuro_core::graphics::deactivate_android_vulkan();
                effective_backend = settings::GpuBackend::Gles;
            } else {
                log::info!("Vulkan presenter initialized on the Android surface (requested driver: {driver})");
            }
        } else {
            zakuro_core::graphics::deactivate_android_vulkan();
        }
    }
    if driver != "system"
        && !matches!(effective_backend, settings::GpuBackend::Vulkan | settings::GpuBackend::Angle)
    {
        log::warn!("custom Vulkan driver {driver} is selected but the active backend does not use Vulkan");
    }
    settings.frame_cap = game.frame_cap.unwrap_or(settings.frame_cap);
    let initial_game_controls = (settings.layout, settings.swapped, settings.frame_cap);
    // the menu's rotation over ZAKURO_PANEL_ROTATE, before the panel starts
    let rotate = match settings.rotation {
        Rotation::Auto => None,
        Rotation::Clockwise => Some("90"),
        Rotation::CounterClockwise => Some("270"),
        Rotation::Off => Some("0"),
    };
    if let Some(rotate) = rotate {
        std::env::set_var("ZAKURO_PANEL_ROTATE", rotate);
    }
    #[cfg(target_os = "android")]
    let vulkan_device = if effective_backend == settings::GpuBackend::Vulkan {
        match zakuro_core::graphics::android_vulkan_shared_device() {
            Ok(device @ Some(_)) => device,
            Ok(None) => {
                log::info!("Vulkan presenter device sharing is unavailable; using CPU-pixel screen presentation");
                None
            }
            Err(error) => {
                log::warn!("could not share the Vulkan presenter device with the renderer: {error}");
                None
            }
        }
    } else {
        None
    };
    #[cfg(not(target_os = "android"))]
    let vulkan_device = None;
    let config = Config {
        recompiled: std::env::var("ZAKURO_RECOMPILED").ok().filter(|_| advanced.recompiled).map(Into::into),
        hardware_renderer: true,
        gpu_backend: match effective_backend {
            settings::GpuBackend::Vulkan => zakuro_core::graphics::Backend::Vulkan,
            settings::GpuBackend::Auto | settings::GpuBackend::Gles | settings::GpuBackend::Angle => {
                zakuro_core::graphics::Backend::Gles
            }
        },
        vulkan_device,
        software_draws: !advanced.gpu_drawing,
        data_dir: Some(data.clone()),
        language: game.language.unwrap_or(zakuro_core::services::cfg::LANGUAGE_ENGLISH),
        region: game.region.unwrap_or(default_region),
        user_name: settings.name.clone(),
        new3ds: advanced.new3ds,
        // ZAKURO_RESOLUTION=2.5 over the menu's, for trying one
        resolution: std::env::var("ZAKURO_RESOLUTION").ok().and_then(|v| v.parse().ok()).unwrap_or(settings.resolution),
        // ZAKURO_CLOCK=milliseconds since 1900 starts the clock there, as boot
        // takes it, so that a scripted run meets the same encounters
        clock: std::env::var("ZAKURO_CLOCK").ok().and_then(|v| v.parse().ok()),
        ..Config::default()
    };
    let mut system = match loader::load(&path, config) {
        Ok(system) => system,
        Err(error) => {
            eprintln!("failed to load {path}: {error}");
            std::process::exit(1);
        }
    };

    // a Citra or Azahar texture pack in the game's data folder, what the pack
    // puts in load/textures/<title id>/
    let pack_dir = data.join("textures");
    match system.gpu.set_texture_pack_path(&pack_dir) {
        Some(true) => log::info!("texture pack from {}", pack_dir.display()),
        Some(false) => log::warn!("a texture pack in {} needs the GPU drawing", pack_dir.display()),
        None => {}
    }

    let title_id = system.title.as_ref().map_or(0, |title| title.program_id());
    let title = if profile.name.is_empty() { format!("{title_id:016X}") } else { profile.name.clone() };
    log::info!("Apricot Native {}, {title}, {} options", env!("CARGO_PKG_VERSION"), profile.options.len());
    let base_drops = std::env::var("ZAKURO_DROP_DRAWS").unwrap_or_default();
    apply_options(&mut system, &game, &profile, &base_drops, &settings.advanced);
    let mut probe = probing.then(|| probe::Probe::new(title_id, args.get(1).and_then(|frames| frames.parse().ok()).unwrap_or(3600)));
    if probe.is_none() {
        apply_power(settings.power);
    }

    let read_ahead = readahead::ReadAhead::start(&path, &data, advanced.read_ahead);
    // the buttons from a program around the frontend, an Android activity's
    // events, or else from evdev
    let pad = match input::shared() {
        Some(pad) => pad,
        None => {
            let pad = Arc::new(Mutex::new(Pad::default()));
            match input::gamepad().filter(|_| std::env::var_os("ZAKURO_INPUT").is_none() && probe.is_none()) {
                Some((device, name)) => input::read_pad(device, name, pad.clone()),
                None => log::warn!("no gamepad found among {}", input::devices()),
            }
            if std::env::var_os("ZAKURO_INPUT").is_none() && probe.is_none() {
                for (device, bottom) in input::touchscreens() {
                    input::read_touch(device, bottom, pad.clone());
                }
            }
            pad
        }
    };
    let (sound, samples) = mpsc::channel();
    sound::play(samples);

    let font = Font::load();
    let mut menu = Menu::default();
    let mut overlay: Option<Arc<Overlay>> = None;
    let mut performance_overlay: Option<Arc<Overlay>> = None;
    let mut diagnostics_overlay: Option<Arc<Overlay>> = None;
    let mut frame_history = FrameHistory::default();
    let mut last_present_at = None;
    let mut last_performance_draw = Instant::now();
    frame_bridge::mark_started();
    frame_bridge::set_rates(0, settings.frame_cap);
    let mut controls = touch::Controls::load();
    // whether the menu went up, and with which of the touch controls' overlays
    let (mut menu_drawn, mut menu_controls) = (false, None);
    // the software keyboard a title or the menu's name has open, whether it
    // went up, and whether it is the name's
    let (mut typing, mut typing_drawn, mut naming): (Option<keyboard::Keyboard>, bool, bool) = (None, false, false);
    let (mut fps, mut last_fps, mut status, mut fps_since) = (0u32, 0u32, None, Instant::now());
    // since when shaders have been building, said on screen after a second
    let mut building_since: Option<Instant> = None;
    // what the screen says for a moment after a hotkey, and since when
    let mut note: Option<(&str, Instant)> = None;
    let mut fn_alone = false;
    let mut exit_code = 0;

    let mut frame = Duration::from_secs_f64(1.0 / 60.0);
    let mut next = Instant::now();
    // ZAKURO_FPS_CAP=n shows the screens at most n times a second whatever
    // the menu says, counted in the title's 60 frames
    let fixed_cap: Option<f64> = std::env::var("ZAKURO_FPS_CAP").ok().and_then(|v| v.parse().ok()).filter(|&n: &f64| n > 0.0);
    let mut presented = 0u64;
    let mut cursor = (160.0f32, 120.0f32);
    // when the stick or the d-pad last moved the cursor
    let mut cursor_moved: Option<Instant> = None;
    let mut held = HashSet::new();
    let mut menu_touch_held = false;
    // when L2 went down, and whether the stick tilted the console since
    let mut tilt_from = (Instant::now(), false);
    let fixed_skip: Option<u32> = std::env::var("ZAKURO_FRAMESKIP").ok().and_then(|value| value.parse().ok());
    let mut most_skipped = fixed_skip.unwrap_or(advanced.frame_skip);
    let mut shown_only = advanced.shown_only;
    // a probe timing as a player plays leaves out the unshown frames too
    let as_played = !probing || std::env::var_os("ZAKURO_PROBE_NO_WATCH").is_some();
    let mut skipped = 0;
    // interpolation waits for a second without skipping, it has no time then
    let mut last_skip = 0u64;
    // sound mixes beside the title, as on the console's DSP
    if std::env::var_os("ZAKURO_SYNC_SOUND").is_none() {
        system.enable_async_sound();
    }
    if std::env::var_os("ZAKURO_SYNC_GPU").is_none() {
        system.enable_async_gpu();
        system.realtime_gpu = std::env::var_os("ZAKURO_GPU_REALTIME").is_some();
        if system.gpu.draws_on_gpu() && system.async_gpu_enabled() {
            log::info!("switch: Vulkan PICA rendering uses protected, demand-driven guest-memory synchronization");
        } else if system.gpu.draws_on_gpu() {
            log::warn!("switch: Vulkan async memory synchronization unavailable; using synchronous guest-memory flushes");
        } else if system.realtime_gpu {
            log::info!("switch: real-time GPU, ZAKURO_GPU_REALTIME");
        }
    } else {
        log::info!("switch: GPU thread off, ZAKURO_SYNC_GPU");
    }
    // a script of buttons by frame in place of the pad, for timing a run,
    // as boot takes it
    let script = std::env::var("ZAKURO_INPUT").map(|spec| parse_input_script(&spec)).unwrap_or_default();
    // ZAKURO_SHOT_AT=frame,frame saves both screens at those frames into the
    // temporary directory, as boot does, or a probe's directory in place of
    // its own eight
    // ZAKURO_HOST_PROFILE=from,frames samples where this process's threads
    // spend their time over those frames, into the temporary directory
    let host_profile = std::env::var("ZAKURO_HOST_PROFILE").ok().and_then(|spec| {
        let (from, frames) = spec.split_once(',')?;
        Some((from.parse::<u64>().ok()?, frames.parse::<u64>().ok()?))
    });
    let shots: HashSet<u64> = match (&probe, std::env::var("ZAKURO_SHOT_AT")) {
        (_, Ok(frames)) => frames.split(',').filter_map(|frame| frame.parse().ok()).collect(),
        (Some(probe), Err(_)) => probe.shot_frames(),
        (None, Err(_)) => HashSet::new(),
    };
    let mut stopped = None;
    let keys_script = std::env::var("ZAKURO_KEYS").map(|spec| input::parse_keys(&spec)).unwrap_or_default();
    let mut tick = 0u64;
    let mut frame_number = 0u64;
    let (mut counted_transfers, mut counted_top, mut counted_bottom, mut counted_shown) = (0u64, 0u64, 0u64, 0u64);
    let (mut counted, mut rendered, mut since) = (0u32, 0u32, Instant::now());
    let mut busy = busy::Busy::start();
    let mut logs = 0u32;
    // ZAKURO_SLOW_FRAMES=ms logs every frame that took longer to run
    let slow: Option<f64> = std::env::var("ZAKURO_SLOW_FRAMES").ok().and_then(|ms| ms.parse().ok());
    prepare_shaders(&mut system, &font, &settings, &pad);
    let hint = if probe.is_none() { hint::Hint::new(frame, "game thread") } else { None };
    loop {
        let began = Instant::now();
        let (mut keys, mut axes, fingers, second_touch, pad_used, osh_pb, motion) = {
            let mut pad = pad.lock().unwrap();
            let keys: HashSet<u16> = pad.keys.union(&pad.let_go).copied().collect();
            let fingers: Vec<(i32, f32, f32)> = pad.fingers.iter().chain(&pad.lifted).copied().collect();
            pad.let_go.clear();
            pad.lifted.clear();
            (keys, pad.axes, fingers, pad.second_touch, pad.pad_used, pad.osh_pb, pad.motion)
        };
        let menu_touch_edge = second_touch.is_some() && !menu_touch_held;
        menu_touch_held = second_touch.is_some();
        layout::PAD_USED.store(pad_used, std::sync::atomic::Ordering::Relaxed);
        if input::QUIT.load(std::sync::atomic::Ordering::Relaxed) {
            log::info!("asked to quit");
            break;
        }
        // away: nothing runs, the screens only go up now and then, which is
        // when the renderer lets go of a window that went
        if input::PAUSED.load(std::sync::atomic::Ordering::Relaxed) {
            system.present_panel(layout::shown(&settings), None, Vec::new(), settings.smooth, false);
            std::thread::sleep(frame);
            next = Instant::now();
            continue;
        }
        if let Some((_, scripted)) = keys_script.iter().rev().find(|(from, _)| *from <= tick) {
            keys = scripted.clone();
        }
        // the touch controls moved and sized with the game paused under them,
        // until Done or FN
        if controls.editing() {
            let fn_pressed = keys.contains(&FN) && !held.contains(&FN);
            if controls.edit(&font, zakuro_gpu::layout_size(), layout::shown(&settings), &fingers, fn_pressed) {
                next = Instant::now();
            } else {
                let edited = controls.edit_overlay(&font);
                system.present_panel(layout::shown(&settings), None, vec![edited], settings.smooth, false);
            }
            held = keys;
            std::thread::sleep(frame);
            continue;
        }
        // the touch controls hold keys and the circle pad as the gamepad
        // would, and the fingers on none of them touch the screens
        let pad_connected = input::PAD_CONNECTED.load(std::sync::atomic::Ordering::Relaxed);
        let on_screen = settings
            .touch_controls
            .show(pad_used, pad_connected)
            .then(|| controls.hold(&font, zakuro_gpu::layout_size(), layout::shown(&settings), &fingers));
        let screen_touch = match &on_screen {
            Some(held) => {
                keys.extend(&held.keys);
                if let Some((across, down)) = held.stick {
                    axes[0] = (across * input::STICK) as i32;
                    axes[1] = (down * input::STICK) as i32;
                }
                if let Some((across, down)) = held.c_stick {
                    axes[3] = (across * input::STICK) as i32;
                    axes[4] = (down * input::STICK) as i32;
                }
                held.free.first().copied()
            }
            None => fingers.first().map(|&(_, x, y)| (x, y)),
        };
        let controls_overlay = on_screen.as_ref().map(|held| controls.overlay(&font, held));
        tick += 1;
        let pressed = |key: u16| keys.contains(&key) && !held.contains(&key);
        let [fn_pressed, start, select, l1, l2, r1] = [FN, START, SELECT, L1, L2, R1].map(pressed);
        // FN pressed and let go on its own opens and closes the menu
        if fn_pressed {
            fn_alone = true;
        }
        if keys.contains(&FN) && keys.iter().any(|key| *key != FN && !held.contains(key)) {
            fn_alone = false;
        }
        let tapped = fn_alone && held.contains(&FN) && !keys.contains(&FN);
        fn_alone &= !tapped;
        // L3 and R2 together do the same, for handhelds with no FN
        let tapped = tapped || [L3, R2].iter().all(|key| keys.contains(key)) && ![L3, R2].iter().all(|key| held.contains(key));

        if let Some(open) = typing.as_mut() {
            // a finger in the keyboard's pixels, over the bottom screen
            let areas = layout::typing(&settings);
            let finger = match (second_touch, areas[1]) {
                (Some((across, down)), _) if zakuro_gpu::second_window() && !settings.swapped => Some((across * 640.0, down * 480.0)),
                (_, Some(area)) => {
                    let (left, top, scale) = zakuro_gpu::fitted(area);
                    fingers.first().map(|&(_, x, y)| ((x - left) / scale, (y - top) / scale))
                }
                _ => None,
            };
            match open.input(&keys, finger) {
                keyboard::Outcome::None => {}
                keyboard::Outcome::Redraw => typing_drawn = false,
                keyboard::Outcome::Answer(text, button) => {
                    if naming {
                        if button == 1 {
                            system.config.user_name = text.clone();
                            settings.name = text;
                            save_settings(&settings_path, &settings, global_controls);
                        }
                        (naming, menu_drawn) = (false, false);
                    } else {
                        log::info!("keyboard: answered with button {button}, {} characters", text.chars().count());
                        system.answer_keyboard(&text, button);
                    }
                    (typing, overlay, status, next) = (None, None, None, Instant::now());
                }
            }
            held = keys.clone();
            if let Some(open) = &typing {
                if !typing_drawn {
                    let mut canvas = Canvas::new(&font, PANEL);
                    open.draw(&mut canvas);
                    let mut drawn = canvas.finish();
                    drawn.bottom = true;
                    overlay = Some(Arc::new(drawn));
                    system.present_panel(areas, None, overlays(&overlay, &controls_overlay), settings.smooth, false);
                    typing_drawn = true;
                }
                std::thread::sleep(frame);
                continue;
            }
        }

        if menu.open || tapped {
            // Android: PocketUi pause sheet (same chrome as launcher Settings).
            // Linux handhelds keep the Rust GPU overlay. FN/Back while the sheet
            // is open is handled in Game.java (PauseMenu.cancelOpen).
            let mut opened_overlay = false;
            if !menu.open && tapped {
                if let Some(handler) = PAUSE_UI_HANDLER.get().copied() {
                    input::MENU_OPEN.store(true, std::sync::atomic::Ordering::Relaxed);
                    held = keys.clone();
                    let result = match handler() {
                        Ok(action) => action,
                        Err(error) => {
                            log::warn!("pause: Android sheet failed ({error}); using overlay");
                            String::new()
                        }
                    };
                    input::MENU_OPEN.store(false, std::sync::atomic::Ordering::Relaxed);
                    if result.is_empty() {
                        menu.show();
                        menu_drawn = false;
                        opened_overlay = true;
                    } else {
                        match result.as_str() {
                            // PauseMenu / GameSettingsBridge writes settings.toml on the
                            // UI thread while this process may still hold a stale copy.
                            // Reload before quit/reset so the exit save does not clobber
                            // those writes (Restart after Advanced was the usual case).
                            "quit" => {
                                reload_pause_settings(
                                    &settings_path,
                                    &game_path,
                                    &mut settings,
                                    &mut game,
                                );
                                break;
                            }
                            "reset" => {
                                reload_pause_settings(
                                    &settings_path,
                                    &game_path,
                                    &mut settings,
                                    &mut game,
                                );
                                exit_code = RESET;
                                break;
                            }
                            "edit_controls" => {
                                save_settings(&settings_path, &settings, global_controls);
                                (overlay, status) = (None, None);
                                controls.start_editing();
                                continue;
                            }
                            "changed" => {
                                reload_pause_settings(
                                    &settings_path,
                                    &game_path,
                                    &mut settings,
                                    &mut game,
                                );
                                apply_options(&mut system, &game, &profile, &base_drops, &settings.advanced);
                                let advanced = Advanced::of(&game, &profile, &settings.advanced);
                                (most_skipped, shown_only) = (
                                    fixed_skip.unwrap_or(advanced.frame_skip),
                                    advanced.shown_only,
                                );
                                apply_power(settings.power);
                                save_settings(&settings_path, &settings, global_controls);
                                save_game_controls(&mut game, &settings, initial_game_controls);
                                settings::save(&game_path, &game);
                                (overlay, status, next) = (None, None, Instant::now());
                                continue;
                            }
                            _ => {
                                save_settings(&settings_path, &settings, global_controls);
                                save_game_controls(&mut game, &settings, initial_game_controls);
                                settings::save(&game_path, &game);
                                (overlay, status, next) = (None, None, Instant::now());
                                continue;
                            }
                        }
                    }
                }
            }
            // FN / Android Back (mapped to FN) and L3+R2: one step back while the
            // menu is open — subpage → Main → resume — matching B (peanuts).
            // Opening the overlay on this same tap uses Redraw (not step_back).
            let action = if !menu.open {
                menu.show();
                Action::Redraw
            } else if tapped && !opened_overlay {
                menu.step_back(&profile)
            } else if opened_overlay {
                Action::Redraw
            } else if menu_touch_edge && settings.menu_bottom_screen && zakuro_gpu::second_window() {
                let (x, y) = second_touch.unwrap();
                menu.touch(x * PANEL.0 as f32, y * PANEL.1 as f32, &mut settings, &mut game, &profile)
            } else {
                menu.input(&keys, &axes, &mut settings, &mut game, &profile)
            };
            input::MENU_OPEN.store(menu.open, std::sync::atomic::Ordering::Relaxed);
            held = keys.clone();
            match action {
                Action::None => {}
                Action::Redraw => menu_drawn = false,
                Action::Changed => {
                    apply_options(&mut system, &game, &profile, &base_drops, &settings.advanced);
                    let advanced = Advanced::of(&game, &profile, &settings.advanced);
                    (most_skipped, shown_only) = (fixed_skip.unwrap_or(advanced.frame_skip), advanced.shown_only);
                    apply_power(settings.power);
                    menu_drawn = false;
                }
                Action::Resume => {
                    save_settings(&settings_path, &settings, global_controls);
                    save_game_controls(&mut game, &settings, initial_game_controls);
                    settings::save(&game_path, &game);
                    (overlay, status, next) = (None, None, Instant::now());
                }
                Action::Reset => {
                    exit_code = RESET;
                    break;
                }
                Action::EditControls => {
                    save_settings(&settings_path, &settings, global_controls);
                    (overlay, status) = (None, None);
                    controls.start_editing();
                    continue;
                }
                Action::EditName => {
                    let request = zakuro_core::services::keyboard::Request {
                        hint: "Your name".into(),
                        text: settings.name.clone(),
                        max_length: 10,
                        buttons: vec!["Cancel".into(), "OK".into()],
                        valid: zakuro_core::services::keyboard::Valid::NotEmptyNotBlank,
                        ..Default::default()
                    };
                    if let Some((text, button)) = external_text_input(&request) {
                        if button == request.buttons.len().saturating_sub(1) {
                            system.config.user_name = text.clone();
                            settings.name = text;
                            save_settings(&settings_path, &settings, global_controls);
                        }
                        menu_drawn = false;
                        continue;
                    }
                    (typing, typing_drawn, naming) = (Some(keyboard::Keyboard::new(request, &keys, !fingers.is_empty())), false, true);
                    continue;
                }
                Action::Quit => break,
            }
            if menu.open {
                let drawn_controls = controls_overlay.as_ref().map(|overlay| Arc::as_ptr(overlay) as usize);
                if !menu_drawn || drawn_controls != menu_controls {
                    if !menu_drawn {
                        let mut canvas = Canvas::new(&font, PANEL);
                        menu.draw(&mut canvas, &settings, &game, &profile, &title);
                        let mut drawn = canvas.finish();
                        drawn.bottom = menu_overlay_on_bottom(&settings, zakuro_gpu::second_window() || zakuro_gpu::stacked());
                        overlay = Some(Arc::new(drawn));
                    }
                    system.present_panel(layout::shown(&settings), None, overlays(&overlay, &controls_overlay), settings.smooth, false);
                    (menu_drawn, menu_controls) = (true, drawn_controls);
                }
                std::thread::sleep(frame);
                continue;
            }
        }

        // L3 stands in for FN on handhelds with no FN
        let hotkey = keys.contains(&FN) || keys.contains(&L3);
        if input::exit_combo(&keys, start, osh_pb) {
            break;
        }
        if l2 {
            tilt_from = (Instant::now(), false);
        }
        // the right stick as the C-stick, L2 and R2 as ZL and ZR, which
        // leaves tilting and touching to the cursor's way; the touch
        // controls' C-stick, ZL and ZR always are
        let c_stick = settings.right_stick == RightStick::CStick || on_screen.is_some();
        let reversed = |reverse: bool| if reverse { -1.0 } else { 1.0 };
        let tilt = if keys.contains(&L2) && !c_stick {
            (input::stick(axes[3]) * reversed(settings.reverse_tilt_x), input::stick(axes[4]) * reversed(settings.reverse_tilt_y))
        } else {
            (0.0, 0.0)
        };
        tilt_from.1 |= tilt != (0.0, 0.0);
        // L2 let go soon and without tilting swaps the screens
        let l2_tapped = !c_stick && held.contains(&L2) && !keys.contains(&L2) && !tilt_from.1 && tilt_from.0.elapsed() < Duration::from_millis(300);
        if hotkey && l1 || l2_tapped {
            settings.swapped = !settings.swapped;
        }
        if hotkey && r1 {
            settings.layout = if settings.layout == Layout::TopOnly { Layout::BigTop } else { Layout::TopOnly };
        }
        if hotkey && select {
            let (dpad, said) = match settings.dpad {
                Dpad::Dpad => (Dpad::CirclePad, crate::copy::get("overlay.note.dpad_circle").unwrap()),
                Dpad::CirclePad => (Dpad::Touch, crate::copy::get("overlay.note.dpad_touch").unwrap()),
                Dpad::Touch => (Dpad::Dpad, crate::copy::get("overlay.note.dpad").unwrap()),
            };
            (settings.dpad, note) = (dpad, Some((said, Instant::now())));
        }
        // R3 switches the right stick between the touch cursor and the C-stick
        if !hotkey && keys.contains(&R3) && !held.contains(&R3) {
            let (right_stick, said) = match settings.right_stick {
                RightStick::Cursor => (RightStick::CStick, crate::copy::get("overlay.note.cstick").unwrap()),
                RightStick::CStick => (RightStick::Cursor, crate::copy::get("overlay.note.cursor").unwrap()),
            };
            (settings.right_stick, note) = (right_stick, Some((said, Instant::now())));
        }
        held = keys.clone();

        let behind = match probe.as_mut() {
            Some(probe) => probe.behind(),
            None => Instant::now() > next + frame / 2,
        };
        let skip = behind && skipped < most_skipped;
        skipped = if skip { skipped + 1 } else { 0 };
        if skip {
            last_skip = frame_number;
        }
        let interpolating = settings.interpolate_to > 0 && frame_number > last_skip + 60;
        // a frame the panel will not show, which a title making a picture
        // every frame need not draw
        let cap = fixed_cap.unwrap_or(settings.frame_cap as f64);
        let unshown = shown_only && as_played && settings.interpolate_to == 0 && frame_number + 1 < presented + (60.0 / cap).ceil() as u64;
        system.skip_frames(skip, unshown, most_skipped);
        let (mut buttons, circle_x, circle_y) = if hotkey { (Default::default(), 0.0, 0.0) } else { input::controls(&keys, &axes, &settings, &game.buttons) };
        let (c_stick_x, c_stick_y) = if c_stick && !hotkey { (input::stick(axes[3]), -input::stick(axes[4])) } else { (0.0, 0.0) };
        if c_stick && !hotkey {
            buttons.set(PadState::ZL, keys.contains(&L2));
            buttons.set(PadState::ZR, keys.contains(&R2));
        }
        let step = input::cursor_step(settings.touch_speed);
        if c_stick || !keys.contains(&L2) {
            let (mut across, mut down) = if settings.dpad == Dpad::Touch { input::dpad(&keys) } else { (0.0, 0.0) };
            if settings.left_stick == Stick::Touch {
                (across, down) = (across + input::stick(axes[0]), down + input::stick(axes[1]));
            }
            let (x, y) = if c_stick { (0.0, 0.0) } else { (input::stick(axes[3]), input::stick(axes[4])) };
            let was = cursor;
            cursor.0 = (cursor.0 + (x + across).clamp(-1.0, 1.0) * step).clamp(0.0, 319.0);
            cursor.1 = (cursor.1 + (y + down).clamp(-1.0, 1.0) * step).clamp(0.0, 239.0);
            if cursor != was {
                cursor_moved = Some(Instant::now());
            }
        }
        let mut touching = !c_stick && keys.contains(&R2);
        // a finger on the bottom screen where it is shown touches there, and
        // moves the cursor along: on the panel, unless the bottom screen is on
        // a second window by itself, or there
        let bottom_alone = zakuro_gpu::second_window() && !settings.swapped;
        if let Some((across, down)) = second_touch.filter(|_| bottom_alone) {
            cursor = ((across * 320.0).clamp(0.0, 319.0), (down * 240.0).clamp(0.0, 239.0));
            touching = true;
        }
        if let Some((x, y)) = screen_touch.filter(|_| !bottom_alone) {
            if let Some([left, top, width, height]) = layout::shown(&settings)[1] {
                let (across, down) = ((x - left as f32) / width as f32, (y - top as f32) / height as f32);
                if (0.0..1.0).contains(&across) && (0.0..1.0).contains(&down) {
                    cursor = (across * 320.0, down * 240.0);
                    touching = true;
                }
            }
        }
        if probe.is_some() && script.is_empty() {
            system.set_input(InputState { buttons: probe::Probe::buttons(frame_number), ..Default::default() });
        } else if script.is_empty() {
            system.set_input(InputState { buttons, circle_x, circle_y, c_stick_x, c_stick_y, touch: touching.then_some((cursor.0 as u16, cursor.1 as u16)), tilt, motion: motion.filter(|_| tilt == (0.0, 0.0)) });
        } else {
            system.set_input(scripted_input(&script, frame_number));
        }
        if let Some((from, frames)) = host_profile {
            if frame_number == from {
                profiler::start();
            } else if frame_number == from + frames {
                profiler::dump(&std::env::temp_dir().join("zakuro-host-profile.txt"));
            }
        }
        if let Some(probe) = probe.as_mut() {
            probe.ran(skip);
            if frame_number.is_multiple_of(10) {
                probe.watch(&mut system);
            }
            if shots.contains(&frame_number) {
                probe.shoot(&mut system, frame_number);
            }
        } else if shots.contains(&frame_number) {
            for (screen, name) in [(zakuro_common::Screen::Top, "top"), (zakuro_common::Screen::Bottom, "bottom")] {
                let (pixels, width, height) = system.read_screen_scaled(screen);
                let mut ppm = format!("P6\n{width} {height}\n255\n").into_bytes();
                ppm.extend(pixels.as_chunks::<4>().0.iter().flat_map(|pixel| &pixel[..3]));
                let _ = std::fs::write(std::env::temp_dir().join(format!("zakuro-{name}-{frame_number}.ppm")), ppm);
            }
        }
        frame_number += 1;

        match system.run_frame() {
            FrameOutcome::Completed => {}
            outcome => {
                log::info!("the title stopped, {outcome:?}");
                stopped = Some(outcome);
                break;
            }
        }
        if let Some(request) = system.keyboard_request().filter(|_| typing.is_none()) {
            // a probe has nobody to type
            if probe.is_some() {
                let confirm = request.buttons.len().saturating_sub(1);
                system.answer_keyboard("Zakuro", confirm);
            } else if let Some((text, button)) = external_text_input(&request) {
                system.answer_keyboard(&text, button);
                (overlay, typing_drawn, status, next) = (None, false, None, Instant::now());
            } else {
                (typing, typing_drawn) = (Some(keyboard::Keyboard::new(request.clone(), &keys, !fingers.is_empty())), false);
            }
        }
        let audio = system.take_audio();
        if !audio.is_empty() && probe.is_none() {
            let _ = sound.send(audio);
        }

        counted += 1;
        if counted == 300 {
            let speed = 300.0 / 60.0 / since.elapsed().as_secs_f64() * 100.0;
            let (transfers, top, bottom, shown) = (system.transfers(), system.top_pictures(), system.bottom_pictures(), system.shown());
            let (read_us, read_bytes) = zakuro_core::services::fs::rom_reads();
            let diagnostics = busy.report();
            log::info!(
                "speed {speed:.0}%, rendered {rendered} of 300 frames, {} transfers, {} top pictures, {} bottom, rom {}ms/{}KiB, {} shown, {}",
                transfers - counted_transfers,
                top - counted_top,
                bottom - counted_bottom,
                read_us / 1000,
                read_bytes / 1024,
                shown - counted_shown,
                diagnostics.join(", ")
            );
            diagnostics_overlay = if settings.show_gpu_diagnostics {
                let mut canvas = Canvas::new(&font, PANEL);
                performance::draw_diagnostics(&mut canvas, PANEL, &diagnostics);
                let mut drawn = canvas.finish();
                drawn.bottom = zakuro_gpu::second_window() || zakuro_gpu::stacked();
                Some(Arc::new(drawn))
            } else {
                None
            };
            (counted_transfers, counted_top, counted_bottom, counted_shown) = (transfers, top, bottom, shown);
            (counted, rendered, since) = (0, 0, Instant::now());
            logs += 1;
            if logs.is_multiple_of(3) {
                read_ahead.save();
            }
        }
        if !skip {
            rendered += 1;
        }
        let every = if interpolating { 60 / settings.interpolate_to as u64 } else { (60.0 / cap).ceil().max(1.0) as u64 };
        if !skip && frame_number >= presented + every {
            presented = frame_number;
            fps += 1;
            let second = fps_since.elapsed() >= Duration::from_secs(1);
            if second {
                (last_fps, fps, fps_since) = (fps, 0, Instant::now());
            }
            let said = note.filter(|(_, at)| at.elapsed() < Duration::from_secs(2)).map(|(said, _)| said);
            let saving = zakuro_core::services::host_archive::saving();
            if second || said != status.as_ref().and_then(|status: &Status| status.note) || saving != status.as_ref().is_some_and(|status| status.saving) {
                let building = zakuro_gpu::compiling();
                building_since = if building > 0 { building_since.or(Some(Instant::now())) } else { None };
                let building = building_since.filter(|since| since.elapsed() >= Duration::from_secs(1)).map(|_| (building, zakuro_gpu::compiling_stand_ins()));
                let now = Status::now(&settings, last_fps, said, building, saving);
                if now != status {
                    overlay = now.as_ref().map(|now| {
                        let mut canvas = Canvas::new(&font, PANEL);
                        now.draw(&mut canvas, PANEL);
                        Arc::new(canvas.finish())
                    });
                    status = now;
                }
            }
            let areas = layout::shown(&settings);
            // on two screens a finger touches the bottom one, and the
            // cursor shows only for a moment after the stick moved it
            let two_screens = zakuro_gpu::stacked() || zakuro_gpu::second_window();
            let cursor_shown = match settings.cursor {
                Cursor::Shown => true,
                Cursor::Hidden => false,
                Cursor::Auto => !two_screens || cursor_moved.is_some_and(|moved| moved.elapsed() < Duration::from_secs(2)),
            };
            let pointer = areas[1].filter(|_| cursor_shown).map(|[x, y, width, height]| (x + (cursor.0 * width as f32 / 320.0) as i32, y + (cursor.1 * height as f32 / 240.0) as i32));
            let present_at = Instant::now();
            if let Some(previous) = last_present_at.replace(present_at) {
                let ms = present_at.duration_since(previous).as_secs_f32() * 1000.0;
                frame_history.record_ms(ms);
                frame_bridge::record_ms(ms);
            }
            let target = if settings.interpolate_to > 0 {
                settings.interpolate_to
            } else {
                settings.frame_cap
            };
            if second {
                frame_bridge::set_rates(last_fps, target);
            }
            if settings.show_performance {
                if last_performance_draw.elapsed() >= Duration::from_millis(250) {
                    let mut canvas = Canvas::new(&font, PANEL);
                    frame_history.draw(
                        &mut canvas,
                        PANEL,
                        last_fps,
                        target,
                        performance::soc_temp_c(),
                    );
                    let mut drawn = canvas.finish();
                    drawn.bottom = zakuro_gpu::second_window() || zakuro_gpu::stacked();
                    performance_overlay = Some(Arc::new(drawn));
                    last_performance_draw = present_at;
                }
            } else {
                performance_overlay = None;
            }
            let mut shown_overlays = overlays(&overlay, &None);
            if let Some(performance) = &performance_overlay {
                shown_overlays.push(performance.clone());
            }
            if let Some(diagnostics) = &diagnostics_overlay {
                shown_overlays.push(diagnostics.clone());
            }
            if let Some(controls) = &controls_overlay {
                shown_overlays.push(controls.clone());
            }
            system.present_panel(areas, pointer, shown_overlays, settings.smooth, interpolating);
        }

        if let Some(limit) = slow {
            let took = began.elapsed().as_secs_f64() * 1000.0;
            if took > limit {
                log::info!("slow frame {}: {took:.0} ms{}", frame_number - 1, if skip { ", skipped" } else { "" });
            }
        }
        if probe.as_ref().is_some_and(|probe| frame_number >= probe.frames) {
            break;
        }
        next += frame;
        if probe.is_some() {
            continue;
        }
        // a frame lasts as long as the panel's refresh, and the frames move
        // to hand the panel its pictures halfway between two refreshes, where
        // a little late or early does not hold one up a refresh longer
        if let Some((period, slack)) = zakuro_gpu::panel_timing() {
            frame = period;
            if let Some(slack) = slack.filter(|_| !behind) {
                let error = slack.as_secs_f64() - period.as_secs_f64() / 2.0;
                let nudge = Duration::from_secs_f64((error.abs() / 4.0).min(0.001));
                next = if error > 0.0 { next + nudge } else { next - nudge };
            }
        }
        let now = Instant::now();
        if let Some(hint) = &hint {
            hint.report(now - began);
        }
        if next > now {
            std::thread::sleep(next - now);
        } else if now - next > frame * 4 {
            // a game this far behind stays four frames behind, so the next
            // frame still skips, rather than catching up after a long stall
            next = now - frame * 4;
        }
    }
    read_ahead.save();
    // a run that ends inside the profiled frames still stops the timer,
    // which left going holds up the exit, and writes what it sampled
    if profiler::running() {
        profiler::dump(&std::env::temp_dir().join("zakuro-host-profile.txt"));
    }
    if let Some(probe) = probe {
        let code = probe.report(&mut system, &path, title_id, !profile.name.is_empty(), frame_number, stopped);
        system.stop_gpu();
        std::process::exit(code);
    }
    // When the Android pause sheet is installed it is the writer of
    // data/settings.toml (and may update config/settings.toml). Prefer disk
    // over this process's copy so a Restart/Quit after in-game edits keeps them.
    if PAUSE_UI_HANDLER.get().is_some() {
        reload_pause_settings(&settings_path, &game_path, &mut settings, &mut game);
    }
    save_settings(&settings_path, &settings, global_controls);
    save_game_controls(&mut game, &settings, initial_game_controls);
    settings::save(&game_path, &game);
    system.stop_gpu();
    if let Some(before) = BEFORE_EXIT.get() {
        before(exit_code);
    }
    std::process::exit(exit_code);
}

/// the overlays drawn over the screens, the menu or the status line, then
/// the touch controls.
/// waits for the shaders the game's list and the kit's precache list have
/// the start build, showing how far along they are when that takes a
/// moment, so none is built in game. B, Start or a tap skips the rest, which
/// are built as the game needs them.
fn prepare_shaders(system: &mut System, font: &Font, settings: &Settings, pad: &Mutex<Pad>) {
    let (total, _) = system.gpu.preparing();
    if total == 0 {
        return;
    }
    let hide_notice = settings.hides_preparing_notice();
    let started = Instant::now();
    // how far along it was a few seconds in, for the time left to go by
    let mut from: Option<(Duration, usize)> = None;
    // a press from before the screen came up is no skip
    let (mut held, mut touched) = {
        let pad = pad.lock().unwrap();
        (pad.keys.clone(), !pad.fingers.is_empty())
    };
    while let (total, left @ 1..) = system.gpu.preparing() {
        let (keys, touching) = {
            let mut pad = pad.lock().unwrap();
            let keys: HashSet<u16> = pad.keys.union(&pad.let_go).copied().collect();
            let touching = !pad.fingers.is_empty() || !pad.lifted.is_empty();
            pad.let_go.clear();
            pad.lifted.clear();
            (keys, touching)
        };
        let pressed = [B, START].into_iter().find(|key| keys.contains(key) && !held.contains(key));
        let tapped = touching && !touched;
        (held, touched) = (keys, touching);
        if pressed.is_some() || tapped {
            system.gpu.skip_preparing();
            let by = pressed.map_or("a tap".to_owned(), |key| format!("key {key}"));
            log::info!("shaders skipped with {left} of {total} left, after {:.1} s, by {by}", started.elapsed().as_secs_f64());
            return;
        }
        // the screens go up all along, the kit's list handed out as they do
        let elapsed = started.elapsed();
        let done = total - left;
        if from.is_none() && elapsed >= Duration::from_secs(3) {
            from = Some((elapsed, done));
        }
        let screen = (!hide_notice && elapsed >= Duration::from_millis(250)).then(|| {
            let remaining = from.filter(|&(_, then)| done > then).map(|(at, then)| (elapsed - at).mul_f64(left as f64 / (done - then) as f64));
            let mut canvas = Canvas::new(font, PANEL);
            let loading = done > 0 && zakuro_gpu::loaded_programs() * 10 >= done * 9;
            menu::preparing(&mut canvas, PANEL, done, total, remaining, loading);
            Arc::new(canvas.finish())
        });
        system.present_panel(layout::shown(settings), None, overlays(&screen, &None), settings.smooth, false);
        std::thread::sleep(Duration::from_millis(20));
    }
    log::info!("prepared {} shaders in {:.1} s", system.gpu.preparing().0, started.elapsed().as_secs_f64());
}

fn overlays(overlay: &Option<Arc<Overlay>>, controls: &Option<Arc<Overlay>>) -> Vec<Arc<Overlay>> {
    overlay.iter().chain(controls).cloned().collect()
}

/// Use the bottom-screen overlay route only when the setting is enabled and
/// a second display is actually active; otherwise keep the usual main overlay.
fn menu_overlay_on_bottom(settings: &Settings, second_screen: bool) -> bool {
    settings.menu_bottom_screen && second_screen
}

#[cfg(test)]
mod tests {
    use super::menu_overlay_on_bottom;
    use crate::settings::Settings;

    #[test]
    fn menu_overlay_uses_bottom_route_only_when_requested_and_available() {
        let mut settings = Settings::default();
        assert!(!menu_overlay_on_bottom(&settings, true));

        settings.menu_bottom_screen = true;
        assert!(!menu_overlay_on_bottom(&settings, false));
        assert!(menu_overlay_on_bottom(&settings, true));
    }
}

/// what a program around the frontend does with the exit code as a game
/// ends, before the process does: an Android activity finishes with it.
pub static BEFORE_EXIT: std::sync::OnceLock<fn(i32)> = std::sync::OnceLock::new();
