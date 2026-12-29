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
pub mod cheats;
mod crash;
mod font;
mod hint;
pub mod input;
mod keyboard;
mod download_play;
mod filters;
mod layout;
pub mod mods;
pub mod play;
pub mod frame_bridge;
mod menu;
mod pacing;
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
mod touch_map;

use std::collections::HashSet;
use std::path::PathBuf;
use std::sync::{mpsc, Arc, Mutex, OnceLock};
use std::time::{Duration, Instant};

use zakuro_core::services::hid::{parse_input_script, scripted_input, InputState, PadState};
use zakuro_core::{loader, Config, FrameOutcome, System};
use zakuro_gpu::Overlay;

pub use zakuro_core::camera::Camera as HostCamera;
pub use zakuro_core::camera::Frame as HostCameraFrame;
pub use zakuro_core::microphone::Microphone as HostMicrophone;

/// host-provided Amiibo tag updates; the inner option distinguishes removal
/// from the absence of an update.
pub trait HostNfc: Send {
    fn take_tag_update(&mut self) -> Option<Option<Vec<u8>>>;
}

pub fn validate_amiibo_file(bytes: &[u8]) -> bool {
    zakuro_core::services::nfc::validate_amiibo(bytes)
}

use crate::font::{Canvas, Font};
use crate::input::{Pad, B, FN, L1, L2, L3, R1, R2, SELECT, START};
use crate::menu::{Action, Menu, Status};
use crate::performance::FrameHistory;
use crate::profile::Profile;
use crate::settings::{
    Advanced, Cursor, Dpad, GameSettings, Layout, PerformanceHudMode, Power, RightStick, Rotation,
    Settings, Stick,
};

/// the exit code that asks the launcher to start the game again.
const RESET: i32 = 3;
/// the exit code that starts the Download Play child named in `next`.
const NEXT: i32 = 4;
pub static DOWNLOAD_PLAY: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);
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
/// Android holds a Wi-Fi multicast lock while local wireless is on.
pub static WIRELESS: OnceLock<fn(bool)> = OnceLock::new();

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

/// Settings › Touch controls › Edit touch controls: the same layout editor as
/// pause, without loading a game. Done, FN or Back saves and leaves.
pub fn edit_touch_controls() {
    let file = std::env::var_os("POCKET_NATIVE_LOG").and_then(|path| {
        let path = std::path::PathBuf::from(path);
        let _ = std::fs::rename(&path, path.with_extension("prev.txt"));
        std::fs::File::create(path).ok()
    });
    let mut logger = env_logger::Builder::from_env(env_logger::Env::default().default_filter_or("info"));
    if let Some(file) = file {
        logger.target(env_logger::Target::Pipe(Box::new(file)));
    }
    let _ = logger.try_init();

    let settings: Settings = settings::load(&settings::config_dir().join("settings.toml"));
    let config = zakuro_core::Config {
        hardware_renderer: true,
        data_dir: Some(settings::config_dir()),
        resolution: settings.resolution,
        ..zakuro_core::Config::default()
    };
    let mut system = zakuro_core::System::new(config);
    // a loaded game turns the panel on in the loader. This editor never
    // loads a ROM, and present_panel draws nothing until OpenGL ES is up.
    match system.gpu.enable_hardware_renderer(system.config.resolution) {
        Ok(name) => log::info!("touch editor: drawing on {name} through OpenGL ES"),
        Err(error) => {
            log::warn!("touch editor: {error}, showing the screens through OpenGL ES");
            if let Err(error) = system.gpu.enable_panel() {
                log::error!("touch editor: {error}");
                std::process::exit(1);
            }
        }
    }
    system.enable_async_gpu();
    let font = Font::load();
    let mut controls = touch::Controls::load();
    controls.start_editing();
    let Some(pad) = input::shared() else {
        log::error!("touch editor: no shared pad");
        std::process::exit(1);
    };
    let frame = Duration::from_secs_f64(1.0 / 60.0);
    let mut held = HashSet::new();
    loop {
        if input::QUIT.load(std::sync::atomic::Ordering::Relaxed) {
            break;
        }
        let (keys, fingers) = {
            let mut pad = pad.lock().unwrap();
            let keys: HashSet<u16> = pad.keys.union(&pad.let_go).copied().collect();
            let fingers: Vec<(i32, f32, f32)> = pad.fingers.iter().chain(&pad.lifted).copied().collect();
            pad.let_go.clear();
            pad.lifted.clear();
            (keys, fingers)
        };
        if input::PAUSED.load(std::sync::atomic::Ordering::Relaxed) {
            system.present_panel(layout::shown(&settings), None, Vec::new(), settings.smooth, None, false);
            std::thread::sleep(frame);
            continue;
        }
        let fn_pressed = keys.contains(&FN) && !held.contains(&FN);
        if controls.edit(&font, zakuro_gpu::layout_size(), layout::shown(&settings), &fingers, fn_pressed) {
            break;
        }
        let edited = controls.edit_overlay(&font);
        system.present_panel(layout::shown(&settings), None, vec![edited], settings.smooth, None, false);
        held = keys;
        std::thread::sleep(frame);
    }
    system.stop_gpu();
    if let Some(before) = BEFORE_EXIT.get() {
        before(0);
    }
    std::process::exit(0);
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
    settings: &Settings,
) {
    let mut rules = vec![base.to_owned()];
    let mut full_rate = false;
    for option in &profile.options {
        let global_option = profile
            .title_id
            .map(|title_id| profile::option_key(title_id, &option.name))
            .and_then(|key| settings.profile_options.get(&key).copied());
        let on = game
            .options
            .get(&option.name)
            .copied()
            .or(global_option)
            .unwrap_or(option.default);
        if !on {
            rules.extend(option.drops_when_off.iter().cloned());
        }
        full_rate |= on && option.bottom_full_rate_when_on;
    }
    zakuro_gpu::set_drops(&rules.join(","));
    system.set_bottom_full_rate(full_rate);
    let advanced = Advanced::of(game, profile, &settings.advanced);
    system.set_skip_bottom(advanced.skip_bottom);
    system.set_skip_right_eye(advanced.skip_right_eye);
}

/// puts the code mods and cheats in now into the game's code.
fn change_code(system: &mut System, now: &mut zakuro_core::mods::CodeMods, text: &std::ops::Range<u32>, starting: bool) -> bool {
    let mut lines = Vec::new();
    match system.change_code(starting, |code| lines = now.apply(code, text)) {
        Ok(_) => {
            for line in &lines {
                log::warn!("{line}. The game runs without it; if that's wrong, report it with this line.");
            }
            true
        }
        Err(error) => {
            log::warn!("could not change the game's code, {error}");
            false
        }
    }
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
    global_settings: &mut Settings,
) {
    let reloaded: Settings = settings::load(settings_path);
    *global_settings = reloaded.clone();
    let reloaded_game: GameSettings = settings::load(game_path);
    *settings = reloaded;
    *game = reloaded_game;
    apply_game_settings(settings, game);
}

fn apply_game_settings(settings: &mut Settings, game: &GameSettings) {
    settings.layout = game.layout.unwrap_or(settings.layout);
    settings.swapped = game.swapped.unwrap_or(settings.swapped);
    settings.aspect = game.aspect.unwrap_or(settings.aspect);
    settings.widescreen = game.widescreen.unwrap_or(settings.widescreen);
    settings.filter = game.filter.clone().unwrap_or(settings.filter.clone());
    settings.small_corner = game.small_corner.unwrap_or(settings.small_corner);
    settings.small_size = game.small_size.unwrap_or(settings.small_size);
    settings.small_solid = game.small_solid.unwrap_or(settings.small_solid);
    settings.custom_sideways = game.custom_sideways.or(settings.custom_sideways);
    settings.custom_upright = game.custom_upright.or(settings.custom_upright);
    settings.resolution = game.resolution.unwrap_or(settings.resolution);
    settings.smooth = game.smooth.unwrap_or(settings.smooth);
    settings.interpolate_to = game.interpolate_to.unwrap_or(settings.interpolate_to);
    settings.show_performance = game.show_performance.unwrap_or(settings.show_performance);
    if let Some(mode) = game.performance_hud_mode {
        settings.performance_hud_mode = Some(mode);
        settings.show_performance = mode != PerformanceHudMode::Off;
    } else if let Some(enabled) = game.show_performance {
        settings.performance_hud_mode = Some(if enabled {
            PerformanceHudMode::Full
        } else {
            PerformanceHudMode::Off
        });
    }
    if let Some(items) = game.performance_hud_items {
        settings.performance_hud_items = items;
    }
    settings.show_building = game.show_building.unwrap_or(settings.show_building);
    settings.show_saving = game.show_saving.unwrap_or(settings.show_saving);
    settings.frame_cap = game.frame_cap.unwrap_or(settings.frame_cap);
    settings.fast_forward = game.fast_forward.unwrap_or(settings.fast_forward);
    settings.power = game.power.unwrap_or(settings.power);
    settings.touch_speed = game.touch_speed.unwrap_or(settings.touch_speed);
    settings.cursor = game.cursor.unwrap_or(settings.cursor);
    settings.buttons = game.buttons_layout.unwrap_or(settings.buttons);
    settings.left_stick = game.left_stick.unwrap_or(settings.left_stick);
    settings.dpad = game.dpad.unwrap_or(settings.dpad);
    if let Some(renderer) = game.renderer {
        settings.renderer = Some(renderer);
    }
    if let Some(driver) = game.gpu_driver.clone() {
        settings.gpu_driver = Some(driver);
    }
    if settings::crashed() == settings::Crashed::LastTime {
        settings.renderer = Some(settings::Renderer::Gles);
    }
}

fn save_settings(
    settings_path: &std::path::Path,
    settings: &Settings,
    global_settings: &Settings,
) {
    let mut global = settings.clone();
    global.layout = global_settings.layout;
    global.swapped = global_settings.swapped;
    global.aspect = global_settings.aspect;
    global.widescreen = global_settings.widescreen;
    global.filter = global_settings.filter.clone();
    global.small_corner = global_settings.small_corner;
    global.small_size = global_settings.small_size;
    global.small_solid = global_settings.small_solid;
    global.custom_sideways = global_settings.custom_sideways;
    global.custom_upright = global_settings.custom_upright;
    global.resolution = global_settings.resolution;
    global.smooth = global_settings.smooth;
    global.interpolate_to = global_settings.interpolate_to;
    global.show_performance = global_settings.show_performance;
    global.performance_hud_mode = global_settings.performance_hud_mode;
    global.performance_hud_items = global_settings.performance_hud_items;
    global.show_building = global_settings.show_building;
    global.show_saving = global_settings.show_saving;
    global.frame_cap = global_settings.frame_cap;
    global.fast_forward = global_settings.fast_forward;
    global.power = global_settings.power;
    global.touch_speed = global_settings.touch_speed;
    global.cursor = global_settings.cursor;
    global.buttons = global_settings.buttons;
    global.left_stick = global_settings.left_stick;
    global.dpad = global_settings.dpad;
    global.renderer = global_settings.renderer;
    global.gpu_driver = global_settings.gpu_driver.clone();
    settings::save(settings_path, &global);
}

fn save_game_controls(game: &mut GameSettings, settings: &Settings, global: &Settings) {
    if game.layout.is_some() || settings.layout != global.layout {
        game.layout = Some(settings.layout);
    }
    if game.swapped.is_some() || settings.swapped != global.swapped {
        game.swapped = Some(settings.swapped);
    }
    if game.aspect.is_some() || settings.aspect != global.aspect {
        game.aspect = Some(settings.aspect);
    }
    if game.widescreen.is_some() || settings.widescreen != global.widescreen {
        game.widescreen = Some(settings.widescreen);
    }
    if game.filter.is_some() || settings.filter != global.filter {
        game.filter = Some(settings.filter.clone());
    }
    if game.small_corner.is_some() || settings.small_corner != global.small_corner {
        game.small_corner = Some(settings.small_corner);
    }
    if game.small_size.is_some() || settings.small_size != global.small_size {
        game.small_size = Some(settings.small_size);
    }
    if game.small_solid.is_some() || settings.small_solid != global.small_solid {
        game.small_solid = Some(settings.small_solid);
    }
    if game.resolution.is_some() || settings.resolution != global.resolution {
        game.resolution = Some(settings.resolution);
    }
    if game.smooth.is_some() || settings.smooth != global.smooth {
        game.smooth = Some(settings.smooth);
    }
    if game.interpolate_to.is_some() || settings.interpolate_to != global.interpolate_to {
        game.interpolate_to = Some(settings.interpolate_to);
    }
    if game.show_performance.is_some() || settings.show_performance != global.show_performance {
        game.show_performance = Some(settings.show_performance);
    }
    let hud_mode = settings.resolved_performance_hud_mode();
    if game.performance_hud_mode.is_some() || hud_mode != global.resolved_performance_hud_mode() {
        game.performance_hud_mode = Some(hud_mode);
        game.show_performance = Some(hud_mode != PerformanceHudMode::Off);
    }
    if game.performance_hud_items.is_some()
        || settings.performance_hud_items != global.performance_hud_items
    {
        game.performance_hud_items = Some(settings.performance_hud_items);
    }
    if game.show_building.is_some() || settings.show_building != global.show_building {
        game.show_building = Some(settings.show_building);
    }
    if game.show_saving.is_some() || settings.show_saving != global.show_saving {
        game.show_saving = Some(settings.show_saving);
    }
    if game.frame_cap.is_some() || settings.frame_cap != global.frame_cap {
        game.frame_cap = Some(settings.frame_cap);
    }
    if game.fast_forward.is_some() || settings.fast_forward != global.fast_forward {
        game.fast_forward = Some(settings.fast_forward);
    }
    if game.power.is_some() || settings.power != global.power {
        game.power = Some(settings.power);
    }
    if game.touch_speed.is_some() || settings.touch_speed != global.touch_speed {
        game.touch_speed = Some(settings.touch_speed);
    }
    if game.cursor.is_some() || settings.cursor != global.cursor {
        game.cursor = Some(settings.cursor);
    }
    if game.buttons_layout.is_some() || settings.buttons != global.buttons {
        game.buttons_layout = Some(settings.buttons);
    }
    if game.left_stick.is_some() || settings.left_stick != global.left_stick {
        game.left_stick = Some(settings.left_stick);
    }
    if game.dpad.is_some() || settings.dpad != global.dpad {
        game.dpad = Some(settings.dpad);
    }
}

/// runs the frontend with the program's arguments, the ROM first, or
/// --probe, the ROM and frames. Ends the process when the game is done.
pub fn run(args: Vec<String>) {
    run_with_media(args, None, None, None);
}

/// runs with optional host camera, microphone, and NFC sources installed in the core.
pub fn run_with_media(
    mut args: Vec<String>,
    camera: Option<Box<dyn HostCamera>>,
    microphone: Option<Box<dyn HostMicrophone>>,
    mut nfc: Option<Box<dyn HostNfc>>,
) {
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
    let download_play = std::path::Path::new(&path).is_dir();
    let rebooted: Option<[u8; 16]> = std::fs::read(data.join("wireless-reboot")).ok().and_then(|info| info.try_into().ok());
    let _ = std::fs::remove_file(data.join("wireless-reboot"));
    DOWNLOAD_PLAY.store(download_play || rebooted.is_some(), std::sync::atomic::Ordering::Relaxed);
    let game_path = data.join("settings.toml");
    let mut game: GameSettings = settings::load(&game_path);
    layout::set_flat(game.flat == Some(true));
    let settings_path = settings::config_dir().join("settings.toml");
    let mut settings: Settings = settings::load(&settings_path);
    // a crash while Vulkan was starting draws with OpenGL ES from now on,
    // including a Vulkan the player chose, so the next start can still open
    if settings::crashed() == settings::Crashed::LastTime {
        log::warn!("Vulkan crashed last time, OpenGL ES from now on");
        if settings.renderer == Some(settings::Renderer::Vulkan) {
            settings.renderer = Some(settings::Renderer::Gles);
            settings::save(&settings_path, &settings);
        }
    }
    let mut chosen = settings.clone();
    if let Some(renderer) = game.renderer {
        chosen.renderer = Some(renderer);
    }
    if let Some(driver) = game.gpu_driver.clone() {
        chosen.gpu_driver = Some(driver);
    }
    if settings::crashed() == settings::Crashed::LastTime {
        chosen.renderer = Some(settings::Renderer::Gles);
    }
    let config_dir = settings::config_dir();
    let (chosen, marks, crashed) = (
        chosen,
        config_dir.clone(),
        settings::crashed() != settings::Crashed::No,
    );
    zakuro_gpu::choose_vulkan(move |gpu| {
        settings::remember_gpu(gpu);
        let vulkan = chosen.vulkan(gpu, crashed);
        if vulkan.is_some() && std::env::var_os("ZAKURO_VULKAN").is_none() {
            settings::starting_in(&marks);
        }
        vulkan
    });
    let mut global_settings = settings.clone();
    // a game made only for Europe or Australia starts on a console of its own region
    let default_region = if !download_play && game.region.is_none()
        && settings.region.is_none()
        && loader::region_lockout(&path).is_some_and(|regions| regions & 2 == 0 && regions & 0xC != 0)
    {
        log::info!("a game for Europe, it starts on a European console");
        zakuro_core::services::cfg::REGION_EUROPE
    } else {
        zakuro_core::services::cfg::REGION_USA
    };
    let profile = profile::find(&profile::titles_dir(), title_id_of(&path)).unwrap_or_default();
    zakuro_gpu::title_lists(profile::titles_dir(), format!("{:016X}", title_id_of(&path)));
    if !game.amiibo_enabled.unwrap_or(settings.amiibo_enabled) {
        nfc = None;
    }
    let advanced = Advanced::of(&game, &profile, &settings.advanced);
    advanced.export();
    // the old default, which games put in every name field
    if settings.name == "Zakuro" {
        settings.name = "Player".into();
    }
    // Apply this game's overrides over the global settings snapshot.
    apply_game_settings(&mut settings, &game);
    // Azahar-style secondary display: when dual is on and this game has no
    // explicit swap, Top/Bottom pick which 3DS screen sits on the companion.
    if game.swapped.is_none() {
        match settings.secondary_display {
            settings::SecondaryDisplay::Top => settings.swapped = true,
            settings::SecondaryDisplay::Bottom => settings.swapped = false,
            settings::SecondaryDisplay::Off => {}
        }
    }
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
    if let Some(dir) = settings::carried_gl() {
        carried_gl(dir, &settings::config_dir());
    }
    // the mods that are on, laid over the game's RomFS
    let folders = zakuro_core::folders::Folders::for_game(&data);
    let title_guess = title_id_of(&path);
    let mods = mods::Mods::load(&folders, title_guess);
    let (romfs_mods, exheader) = (mods.romfs(), zakuro_core::mods::exheader(&folders, title_guess));
    mods::set(mods);
    let translator = translator(&folders, std::path::Path::new(&path));
    let config = Config {
        romfs_mods,
        exheader,
        translator,
        recompiled: std::env::var("ZAKURO_RECOMPILED").ok().filter(|_| advanced.recompiled).map(Into::into),
        hardware_renderer: true,
        software_draws: !advanced.gpu_drawing,
        data_dir: Some(data.clone()),
        language: game
            .language
            .or(settings.language)
            .unwrap_or(zakuro_core::services::cfg::LANGUAGE_ENGLISH),
        region: game.region.or(settings.region).unwrap_or(default_region),
        user_name: settings.name.clone(),
        new3ds: advanced.new3ds,
        // ZAKURO_RESOLUTION=2.5 over the menu's, for trying one
        resolution: std::env::var("ZAKURO_RESOLUTION").ok().and_then(|v| v.parse().ok()).unwrap_or(settings.resolution),
        // ZAKURO_CLOCK=milliseconds since 1900 starts the clock there, as boot
        // takes it, so that a scripted run meets the same encounters
        clock: std::env::var("ZAKURO_CLOCK").ok().and_then(|v| v.parse().ok()),
        wireless: play::wireless(
            &mut settings,
            &settings_path,
            &if profile.name.is_empty() {
                format!("{title_guess:016X}")
            } else {
                profile.name.clone()
            },
            title_guess,
        ),
        play_coins: settings.play_coins.unwrap_or(zakuro_core::services::fs::FIRST_PLAY_COINS),
        ..Config::default()
    };
    // a count set in the library is written into this game before it opens
    // the shared extra data, so every game sees the same Play Coins.
    if let Some(coins) = settings.play_coins {
        zakuro_core::services::fs::set_play_coins(&data, coins.min(300));
    }
    let mut system = if download_play {
        loader::empty(config)
    } else {
        match loader::load(&path, config) {
            Ok(system) => system,
            Err(error) => {
                eprintln!("failed to load {path}: {error}");
                std::process::exit(1);
            }
        }
    };
    if let Some(info) = rebooted {
        system.services.apt.wireless_reboot = info;
    }
    system.camera = if game.camera_enabled.unwrap_or(settings.camera_enabled) {
        camera
    } else {
        None
    };
    system.microphone = if game
        .microphone_enabled
        .unwrap_or(settings.microphone_enabled)
    {
        microphone
    } else {
        None
    };

    // a Citra or Azahar texture pack in the pack, what the pack puts in
    // load/textures/<title id>/
    let title_id = system.title.as_ref().map_or(title_guess, |title| title.program_id());
    let pack_dir = folders.textures(&zakuro_core::folders::id(title_id));
    if let Some(pack) = zakuro_gpu::pack::Pack::open(&pack_dir) {
        if system.gpu.set_texture_pack(Some(std::sync::Arc::new(pack))) {
            log::info!("texture pack from {}", pack_dir.display());
        } else {
            log::warn!("a texture pack in {} needs the GPU drawing", pack_dir.display());
        }
    }
    if zakuro_gpu::pack::unread() > 0 {
        log::warn!("texture pack: only PNG loads, not DDS or KTX");
    }

    let title_id = if title_id == 0 { title_guess } else { title_id };
    let title = if download_play { "Download Play".into() } else if profile.name.is_empty() { format!("{title_id:016X}") } else { profile.name.clone() };
    log::info!("Apricot Native {}, {title}, {} options", env!("CARGO_PKG_VERSION"), profile.options.len());
    let base_drops = std::env::var("ZAKURO_DROP_DRAWS").unwrap_or_default();
    apply_options(&mut system, &game, &profile, &base_drops, &settings);
    let mut probe = probing.then(|| probe::Probe::new(title_id, args.get(1).and_then(|frames| frames.parse().ok()).unwrap_or(3600)));
    if probe.is_none() {
        apply_power(settings.power);
    }

    let mut read_ahead = readahead::ReadAhead::start(&path, &data, advanced.read_ahead);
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
                input::read_motion(pad.clone());
            }
            pad
        }
    };
    let (sound, samples) = mpsc::channel();
    sound::play(samples);
    // cheats.txt in the pack, as Citra and Azahar keep a title's cheats
    let code = system.title.as_ref().map_or(0..0, |title| title.exheader.text.address..title.exheader.text.address + title.exheader.text.num_pages * 0x1000);
    let mut switched = std::collections::BTreeMap::new();
    let (mut cheats, _) = cheats::Cheats::load(&folders, &data, title_id, code, &mut switched);
    let titles = profile::titles_dir();
    let shipped: Vec<(String, String)> = [titles.join("patches.txt"), titles.join(format!("{title_id:016X}")).join("patches.txt")]
        .iter()
        .filter_map(|file| std::fs::read_to_string(file).ok())
        .flat_map(|text| zakuro_core::found::parse(&text))
        .collect();
    if !shipped.is_empty() || cheats.list.iter().any(|cheat| zakuro_core::found::patch_of(cheat).is_some()) {
        if let Some(Ok(code)) = system.title.as_ref().map(|title| title.code()) {
            cheats.found(&shipped, &code, 60);
        }
    }
    cheats.live = system.code_changes();
    if !cheats.list.is_empty() {
        let on = cheats.list.iter().filter(|cheat| cheat.enabled).count();
        log::info!("{} cheats in {}, {on} on", cheats.list.len(), cheats.file_name());
    }
    match cheats.code_mods(&folders, title_id) {
        Ok(mut now) => {
            let built = system.recompiled.as_ref().and_then(|library| library.code_mods()).map_or(0, |(stamp, _)| stamp);
            let code = !now.patches.is_empty() || !now.cheats.is_empty();
            if cheats.live && (code || built != 0) {
                let _ = change_code(&mut system, &mut now, &cheats.code, true);
            } else if code {
                if let Some(Ok(mut code)) = system.title.as_ref().map(|title| title.code()) {
                    for line in now.apply(&mut code, &cheats.code) {
                        log::warn!("{line}. The game runs without it; if that's wrong, report it with this line.");
                    }
                }
            }
            if !cheats.live && system.recompiled.is_some() && now.stamp() != built {
                log::warn!("the code mods and code cheats on, {:016X}, aren't those the code was built with, {built:016X}: build the game again for them", now.stamp());
            }
        }
        Err(error) => log::warn!("could not read the code mods, {error}"),
    }
    cheats::set(cheats);

    let font = Font::load();
    let mut menu = Menu::default();
    let mut joined: Option<zakuro_core::services::dlp::Session> = None;
    let mut fetching: Option<(zakuro_core::services::dlp::Session, std::net::SocketAddr, std::sync::mpsc::Receiver<download_play::Fetched>)> = None;
    let mut fetch = menu::Fetch::None;
    let mut hosting = download_play::Host::default();
    let recompiled = PathBuf::from(std::env::var_os("ZAKURO_RECOMPILED").unwrap_or_default());
    let child_of = |id: u64| download_play::Child::of(&(), &recompiled, id);
    if download_play {
        download_play::sweep(&(), &recompiled);
        zakuro_core::services::dlp::search(&mut system);
        menu.download_play();
    }
    let mut overlay: Option<Arc<Overlay>> = None;
    let mut performance_overlay: Option<Arc<Overlay>> = None;
    let mut frame_history = FrameHistory::default();
    let mut last_performance_draw = Instant::now();
    let hung = filters::load(&data);
    if let Some(hung) = &hung {
        log::warn!("the filter {hung} ended the last start, it is off now");
        if settings.filter == *hung {
            settings.filter.clear();
        }
        if global_settings.filter == *hung {
            global_settings.filter.clear();
        }
        if game.filter.as_deref() == Some(hung.as_str()) {
            game.filter = Some(String::new());
        }
        settings::save(&settings_path, &global_settings);
        settings::save(&game_path, &game);
    }
    filters::apply(&settings.filter);
    frame_bridge::mark_started();
    frame_bridge::set_rates(0, 0, settings.frame_cap);
    let mut controls = touch::Controls::load();
    // whether the menu went up, and with which of the touch controls' overlays
    let (mut menu_drawn, mut menu_controls) = (false, None);
    // the software keyboard a title or the menu's name has open, whether it
    // went up, and whether it is the name's
    let (mut typing, mut typing_drawn, mut naming): (Option<keyboard::Keyboard>, bool, bool) = (None, false, false);
    let (mut status, mut status_since) = (None, Instant::now());
    // since when shaders have been building, said on screen after a second
    let mut building_since: Option<Instant> = None;
    // what the screen says for a moment after a hotkey, and since when
    let mut note: Option<(&str, Instant)> = None;
    let mut vulkan_said = false;
    let mut starting = settings::starting(&config_dir).then(zakuro_gpu::shown);
    let mut fn_alone = false;
    let mut exit_code = 0;

    let mut frame = Duration::from_secs_f64(1.0 / 60.0);
    let mut next = Instant::now();
    let mut clock = zakuro_gpu::PanelClock::default();
    // fast forward, and the sound it keeps so that sound lasts as long as the time.
    let mut fast: Option<(Instant, pacing::Skipping)> = None;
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
    let mut unlock = advanced.unlock_frame_rate;
    let mut dynamic = advanced.dynamic_resolution;
    let mut downscale = crate::pacing::clamp_downscale(advanced.dynamic_downscale);
    let running_scale = std::env::var("ZAKURO_RESOLUTION")
        .ok()
        .and_then(|value| value.parse().ok())
        .unwrap_or(settings.resolution);
    let mut to_cap_speed = pacing::ToCap::default();
    let mut pinned_speed: Option<f64> = None;
    // a probe timing as a player plays leaves out the unshown frames too
    let as_played = !probing || std::env::var_os("ZAKURO_PROBE_NO_WATCH").is_some();
    let mut skipped = 0;
    // interpolation waits for a second without skipping, it has no time then
    let mut last_skip = 0u64;
    let waits = || zakuro_core::GPU_WAITED.load(std::sync::atomic::Ordering::Relaxed) + zakuro_core::PRESENT_WAITED.load(std::sync::atomic::Ordering::Relaxed);
    let mut gpu_share = 1.0;
    let (mut waited_before, mut waited_at) = (waits(), Instant::now());
    let (mut smaller_at, mut bigger_at, mut smaller_for, mut counts_from) = (None::<u64>, 0u64, pacing::SMALLER_FRAMES, 300u64);
    let (mut sized, played) = (pacing::Smaller::default(), Instant::now());
    zakuro_gpu::set_smaller_floor(pacing::floor_quarters(running_scale, downscale));
    zakuro_gpu::smaller(0);
    // sound mixes beside the title, as on the console's DSP
    if std::env::var_os("ZAKURO_SYNC_SOUND").is_none() {
        system.enable_async_sound();
    }
    if std::env::var_os("ZAKURO_SYNC_GPU").is_none() {
        system.enable_async_gpu();
        system.realtime_gpu = std::env::var_os("ZAKURO_GPU_REALTIME").is_some();
        if system.realtime_gpu {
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
    zakuro_gpu::start_playing();
    let hint = if probe.is_none() { hint::Hint::new(frame) } else { None };
    loop {
        let began = Instant::now();
        let (mut keys, mut axes, axes_calibrated, fingers, held_fingers, lifted, second_touch, pad_used, osh_pb, motion) = {
            let mut pad = pad.lock().unwrap();
            let keys: HashSet<u16> = pad.keys.union(&pad.let_go).copied().collect();
            let fingers: Vec<(i32, f32, f32)> = pad.fingers.iter().chain(&pad.lifted).copied().collect();
            let held_fingers = pad.fingers.clone();
            let lifted = pad.lifted.clone();
            pad.let_go.clear();
            pad.lifted.clear();
            (
                keys,
                pad.axes,
                pad.axes_calibrated,
                fingers,
                held_fingers,
                lifted,
                pad.second_touch,
                pad.pad_used,
                pad.osh_pb,
                pad.motion,
            )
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
            controls.rest();
            system.present_panel(layout::shown(&settings), None, Vec::new(), settings.smooth, None, false);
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
            controls.rest();
            let fn_pressed = keys.contains(&FN) && !held.contains(&FN);
            if controls.edit(&font, zakuro_gpu::layout_size(), layout::shown(&settings), &fingers, fn_pressed) {
                next = Instant::now();
            } else {
                let edited = controls.edit_overlay(&font);
                system.present_panel(layout::shown(&settings), None, vec![edited], settings.smooth, None, false);
            }
            held = keys;
            std::thread::sleep(frame);
            continue;
        }
        // the touch controls hold keys and the circle pad as the gamepad
        // would, and the fingers on none of them touch the screens
        let pad_connected = input::PAD_CONNECTED.load(std::sync::atomic::Ordering::Relaxed);
        let shown = layout::shown(&settings);
        let bottom_alone = zakuro_gpu::second_window() && !settings.swapped;
        let picture = if bottom_alone { None } else { shown[1] };
        let on_screen = settings
            .touch_controls
            .show(pad_used, pad_connected)
            .then(|| controls.hold(&font, zakuro_gpu::layout_size(), shown, picture, &held_fingers, &lifted));
        if on_screen.is_none() {
            controls.rest();
        }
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
        let [fn_pressed, start, _select, _l1, l2, _r1] = [FN, START, SELECT, L1, L2, R1].map(pressed);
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
        let menu_combo = play::shortcut_or(&settings.shortcut_menu, "L3+R2");
        let tapped = tapped || play::shortcut_fired(&keys, &held, menu_combo);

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
                            save_settings(&settings_path, &settings, &global_settings);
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
                    system.present_panel(areas, None, overlays(&overlay, &controls_overlay), settings.smooth, None, false);
                    typing_drawn = true;
                }
                std::thread::sleep(frame);
                continue;
            }
        }

        if menu.open || tapped || download_play {
            // Android: PocketUi pause sheet (same chrome as launcher Settings).
            // Linux handhelds keep the Rust GPU overlay. FN/Back while the sheet
            // is open is handled in Game.java (PauseMenu.cancelOpen).
            // Download Play has no game, so its page stays the Rust overlay.
            let mut opened_overlay = false;
            if download_play && !menu.open {
                menu.download_play();
            }
            if !download_play && !menu.open && tapped {
                if let Some(handler) = PAUSE_UI_HANDLER.get().copied() {
                    let mut reopen = true;
                    let mut leave_game = false;
                    let mut edit_controls = false;
                    while reopen {
                    reopen = false;
                    zakuro_core::services::uds::listen(&mut system);
                    play::publish(&system, &settings, &data);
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
                    if let Some(action) = play::pause_action(&result) {
                        match action {
                            play::PauseAction::Save(slot) => {
                                match play::save_state(&mut system, &play::state_path(&data, slot)) {
                                    Ok(()) => play::set_note(format!("Saved slot {slot}")),
                                    Err(error) => play::set_note(error),
                                }
                                reopen = true;
                            }
                            play::PauseAction::Load(slot) => {
                                match play::load_state(&mut system, &play::state_path(&data, slot)) {
                                    Ok(()) => {
                                        play::set_note("");
                                        (overlay, status, next) = (None, None, Instant::now());
                                    }
                                    Err(error) => {
                                        play::set_note(error);
                                        reopen = true;
                                    }
                                }
                            }
                            play::PauseAction::Invite(mac) => {
                                if let Some(mac) = zakuro_core::wireless::parse_mac(mac) {
                                    zakuro_core::services::uds::invite(&mut system, mac);
                                }
                                reopen = true;
                            }
                            play::PauseAction::Kick(mac) => {
                                if let Some(mac) = zakuro_core::wireless::parse_mac(mac) {
                                    zakuro_core::services::uds::kick(&mut system, mac);
                                }
                                reopen = true;
                            }
                        }
                        continue;
                    }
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
                                    &mut global_settings,
                                );
                                leave_game = true;
                            }
                            "reset" => {
                                reload_pause_settings(
                                    &settings_path,
                                    &game_path,
                                    &mut settings,
                                    &mut game,
                                    &mut global_settings,
                                );
                                exit_code = RESET;
                                leave_game = true;
                            }
                            "edit_controls" => {
                                save_settings(&settings_path, &settings, &global_settings);
                                (overlay, status) = (None, None);
                                controls.start_editing();
                                edit_controls = true;
                            }
                            "reset_touch_layout" => {
                                if let Err(error) = controls.use_global_layout() {
                                    log::error!("touch: could not restore the global layout: {error}");
                                }
                                (overlay, status, next) = (None, None, Instant::now());
                                reopen = true;
                            }
                            "changed" | "apply" => {
                                reload_pause_settings(
                                    &settings_path,
                                    &game_path,
                                    &mut settings,
                                    &mut game,
                                    &mut global_settings,
                                );
                                apply_options(&mut system, &game, &profile, &base_drops, &settings);
                                let advanced = Advanced::of(&game, &profile, &settings.advanced);
                                (most_skipped, shown_only, unlock) = (
                                    fixed_skip.unwrap_or(advanced.frame_skip),
                                    advanced.shown_only,
                                    advanced.unlock_frame_rate,
                                );
                                let downscale_now = pacing::clamp_downscale(advanced.dynamic_downscale);
                                if std::mem::replace(&mut dynamic, advanced.dynamic_resolution) && !dynamic
                                    || std::mem::replace(&mut downscale, downscale_now) != downscale_now
                                {
                                    (sized, smaller_at) = (pacing::Smaller::default(), None);
                                    zakuro_gpu::smaller(0);
                                }
                                zakuro_gpu::set_smaller_floor(pacing::floor_quarters(running_scale, downscale));
                                filters::apply(&settings.filter);
                                layout::set_flat(game.flat == Some(true));
                                apply_power(settings.power);
                                let wireless = play::wireless(&mut settings, &settings_path, &title, title_id);
                                zakuro_core::services::uds::configure(&mut system, wireless);
                                save_settings(&settings_path, &settings, &global_settings);
                                save_game_controls(&mut game, &settings, &global_settings);
                                settings::save(&game_path, &game);
                                (overlay, status, next) = (None, None, Instant::now());
                                if result == "apply" {
                                    reopen = true;
                                }
                            }
                            _ => {
                                save_settings(&settings_path, &settings, &global_settings);
                                save_game_controls(&mut game, &settings, &global_settings);
                                settings::save(&game_path, &game);
                                (overlay, status, next) = (None, None, Instant::now());
                            }
                        }
                    }
                    }
                    if leave_game {
                        break;
                    }
                    if edit_controls {
                        continue;
                    }
                }
            }
            // Android pause already applied its action. The Linux overlay
            // still draws below when the Android sheet was not used.
            if PAUSE_UI_HANDLER.get().is_some() && !menu.open && !opened_overlay {
                continue;
            }
            // FN / Android Back (mapped to FN) and L3+R2: one step back while the
            // menu is open — subpage → Main → resume — matching B (peanuts).
            // Opening the overlay on this same tap uses Redraw (not step_back).
            let action = if download_play && tapped {
                menu.download_play();
                Action::Redraw
            } else if !menu.open {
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
                menu.input_with_calibration(
                    &keys,
                    &axes,
                    &mut settings,
                    &mut game,
                    &profile,
                    axes_calibrated,
                )
            };
            input::MENU_OPEN.store(menu.open, std::sync::atomic::Ordering::Relaxed);
            held = keys.clone();
            match action {
                Action::None => {}
                Action::Redraw => menu_drawn = false,
                Action::Changed => {
                    apply_options(&mut system, &game, &profile, &base_drops, &settings);
                    let advanced = Advanced::of(&game, &profile, &settings.advanced);
                    (most_skipped, shown_only) = (fixed_skip.unwrap_or(advanced.frame_skip), advanced.shown_only);
                    let downscale_now = pacing::clamp_downscale(advanced.dynamic_downscale);
                    if std::mem::replace(&mut dynamic, advanced.dynamic_resolution) && !dynamic
                        || std::mem::replace(&mut downscale, downscale_now) != downscale_now
                    {
                        (sized, smaller_at) = (pacing::Smaller::default(), None);
                        zakuro_gpu::smaller(0);
                    }
                    zakuro_gpu::set_smaller_floor(pacing::floor_quarters(running_scale, downscale));
                    apply_power(settings.power);
                    menu_drawn = false;
                }
                Action::Resume => {
                    save_settings(&settings_path, &settings, &global_settings);
                    save_game_controls(&mut game, &settings, &global_settings);
                    settings::save(&game_path, &game);
                    (overlay, status, next) = (None, None, Instant::now());
                }
                Action::Reset => {
                    exit_code = RESET;
                    break;
                }
                Action::EditControls => {
                    save_settings(&settings_path, &settings, &global_settings);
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
                            save_settings(&settings_path, &settings, &global_settings);
                        }
                        menu_drawn = false;
                        continue;
                    }
                    (typing, typing_drawn, naming) = (Some(keyboard::Keyboard::new(request, &keys, !fingers.is_empty())), false, true);
                    continue;
                }
                Action::Quit => break,
                Action::Join(host) => {
                    joined = zakuro_core::services::dlp::sessions(&system).into_iter().find(|session| session.host == host);
                    zakuro_core::services::dlp::join(&mut system, host);
                    menu_drawn = false;
                }
                Action::Download(host) => {
                    let session = zakuro_core::services::dlp::sessions(&system).into_iter().find(|session| session.host == host);
                    let address = zakuro_core::services::uds::found(&system).into_iter().find(|found| found.mac == host).map(|found| found.address);
                    if let (Some(session), Some(address)) = (session, address) {
                        let receiver = download_play::fetch(address, session.child, child_of(session.child), false);
                        (fetching, fetch) = (Some((session, address, receiver)), menu::Fetch::Asking);
                    } else {
                        menu.say("Can't reach the host");
                    }
                    menu_drawn = false;
                }
                Action::Accept => {
                    if let (Some((session, address, receiver)), menu::Fetch::Offer(size)) = (&mut fetching, fetch) {
                        (*receiver, fetch) = (download_play::fetch(*address, session.child, child_of(session.child), true), menu::Fetch::Getting(0, size));
                    }
                    menu_drawn = false;
                }
                Action::Leave => {
                    joined = None;
                    (fetching, fetch) = (None, menu::Fetch::None);
                    download_play::sweep(&(), &recompiled);
                    zakuro_core::services::dlp::search(&mut system);
                    menu_drawn = false;
                }
            }
            if download_play {
                use zakuro_core::services::dlp::{self, Download};
                system.run_frame();
                let state = dlp::download(&system);
                if let (Download::Begun(info), Some(session)) = (state, &joined) {
                    let next = zakuro_core::folders::id(session.child);
                    let child_data = download_play::folder().join(&next).join("data");
                    match std::fs::create_dir_all(&child_data).and_then(|()| std::fs::write(child_data.join("wireless-reboot"), info)).and_then(|()| std::fs::write(std::path::Path::new(&path).join("next"), &next)) {
                        Ok(()) => {
                            log::info!("Download Play starts the child of {}", session.title);
                            exit_code = NEXT;
                            break;
                        }
                        Err(error) => log::warn!("Download Play can't start the child: {error}"),
                    }
                }
                if state == Download::Lost {
                    if let Some(session) = joined.take() {
                        download_play::forget(&child_of(session.child));
                    }
                    dlp::search(&mut system);
                }
                let mut came = false;
                for said in fetching.iter().flat_map(|(_, _, receiver)| receiver.try_iter()) {
                    match said {
                        download_play::Fetched::Size(size) => fetch = menu::Fetch::Offer(size),
                        download_play::Fetched::Progress(done, size) => fetch = menu::Fetch::Getting(done, size),
                        download_play::Fetched::Done => came = true,
                        download_play::Fetched::Failed(why) => {
                            menu.say(why);
                            fetch = menu::Fetch::None;
                        }
                    }
                }
                if came || fetch == menu::Fetch::None {
                    if let Some((session, _, _)) = fetching.take().filter(|_| came) {
                        dlp::join(&mut system, session.host);
                        joined = Some(session);
                    }
                    if came {
                        fetch = menu::Fetch::None;
                    }
                }
                let sessions = dlp::sessions(&system).into_iter().map(|session| {
                    let built = child_of(session.child).built();
                    (session, built)
                });
                let shown = joined.as_ref().or(fetching.as_ref().map(|(session, _, _)| session)).map_or("", |session| session.title.as_str());
                menu_drawn &= !menu::set_download(state, sessions.collect(), shown, fetch);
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
                    system.present_panel(layout::shown(&settings), None, overlays(&overlay, &controls_overlay), settings.smooth, None, false);
                    (menu_drawn, menu_controls) = (true, drawn_controls);
                }
                std::thread::sleep(frame);
                continue;
            }
        }

        // L3 stands in for FN on handhelds with no FN
        let hotkey = keys.contains(&FN) || keys.contains(&L3);
        let quit = play::shortcut_or(&settings.shortcut_quit, "FN+Start");
        if play::shortcut_fired(&keys, &held, quit) || (osh_pb && start && keys.contains(&SELECT)) {
            break;
        }
        if l2 {
            tilt_from = (Instant::now(), false);
        }
        // the right stick as the C-stick, L2 and R2 as ZL and ZR, which
        // leaves tilting and touching to the cursor's way; the touch
        // controls' C-stick, ZL and ZR always are
        let right_stick = game.right_stick.unwrap_or(settings.right_stick);
        let c_stick = right_stick == RightStick::CStick || on_screen.is_some();
        let reversed = |reverse: bool| if reverse { -1.0 } else { 1.0 };
        let tilt = if let Some((across, down)) = on_screen.as_ref().and_then(|held| held.tilt) {
            (across * reversed(settings.reverse_tilt_x), down * reversed(settings.reverse_tilt_y))
        } else if keys.contains(&L2) && !c_stick {
            (
                input::stick_with_calibration(axes[3], axes_calibrated)
                    * reversed(settings.reverse_tilt_x),
                input::stick_with_calibration(axes[4], axes_calibrated)
                    * reversed(settings.reverse_tilt_y),
            )
        } else {
            (0.0, 0.0)
        };
        tilt_from.1 |= tilt != (0.0, 0.0);
        // L2 let go soon and without tilting swaps the screens
        let l2_tapped = !c_stick && held.contains(&L2) && !keys.contains(&L2) && !tilt_from.1 && tilt_from.0.elapsed() < Duration::from_millis(300);
        let swap = play::shortcut_or(&settings.shortcut_swap, "FN+L1");
        if play::shortcut_fired(&keys, &held, swap) || l2_tapped {
            settings.swapped = !settings.swapped;
        }
        let one = play::shortcut_or(&settings.shortcut_one_screen, "FN+R1");
        if play::shortcut_fired(&keys, &held, one) {
            settings.layout = if settings.layout == Layout::TopOnly { Layout::BigTop } else { Layout::TopOnly };
        }
        let dpad = play::shortcut_or(&settings.shortcut_dpad, "FN+Select");
        if play::shortcut_fired(&keys, &held, dpad) {
            let (dpad, said) = match settings.dpad {
                Dpad::Dpad => (Dpad::CirclePad, crate::copy::get("overlay.note.dpad_circle").unwrap()),
                Dpad::CirclePad => (Dpad::Touch, crate::copy::get("overlay.note.dpad_touch").unwrap()),
                Dpad::Touch => (Dpad::Dpad, crate::copy::get("overlay.note.dpad").unwrap()),
            };
            (settings.dpad, note) = (dpad, Some((said, Instant::now())));
        }
        let fast_now = play::shortcut_down(&keys, &settings.fast_forward_shortcut);
        let fast_was = play::shortcut_down(&held, &settings.fast_forward_shortcut);
        if fast_now && !fast_was {
            fast = match fast {
                Some(_) => None,
                None => Some((Instant::now(), pacing::Skipping::default())),
            };
            let said = match (fast.is_some(), pacing::fast_speed(settings.fast_forward)) {
                (false, _) => "Fast forward: off",
                (true, None) => "Fast forward: unlimited",
                (true, Some(speed)) if speed >= 4.0 => "Fast forward: 4x",
                (true, Some(speed)) if speed >= 3.0 => "Fast forward: 3x",
                (true, Some(_)) => "Fast forward: 2x",
            };
            (note, next) = (Some((said, Instant::now())), Instant::now());
        }
        // R3 switches the right stick between the touch cursor and the C-stick
        let stick = play::shortcut_or(&settings.shortcut_right_stick, "R3");
        if play::shortcut_fired(&keys, &held, stick) {
            let (right_stick, said) = match right_stick {
                RightStick::Cursor => (RightStick::CStick, crate::copy::get("overlay.note.cstick").unwrap()),
                RightStick::CStick => (RightStick::Cursor, crate::copy::get("overlay.note.cursor").unwrap()),
            };
            if game.right_stick.is_some() {
                game.right_stick = Some(right_stick);
                settings::save(&game_path, &game);
            } else {
                settings.right_stick = right_stick;
                save_settings(&settings_path, &settings, &global_settings);
            }
            note = Some((said, Instant::now()));
        }
        held = keys.clone();

        let wanted = unlock && pacing::to_cap(settings.frame_cap, settings.interpolate_to > 0);
        if wanted && frame_number.is_multiple_of(60) {
            to_cap_speed.window(frame_number, system.top_pictures(), settings.frame_cap);
        }
        let to_cap = Some(to_cap_speed.speed).filter(|&aim| wanted && aim > 1.0);
        if to_cap != pinned_speed {
            pinned_speed = to_cap;
            system.set_vblanks(60.0 * to_cap.unwrap_or(1.0));
        }
        let pace = match fast.as_ref().map(|_| pacing::fast_speed(settings.fast_forward)) {
            Some(Some(speed)) => frame.div_f64(speed),
            Some(None) => Duration::ZERO,
            None => frame,
        };
        let behind = match probe.as_mut() {
            Some(probe) => probe.behind(),
            None => !pace.is_zero() && Instant::now() > next + pace / 2,
        };
        let skip = behind && skipped < most_skipped;
        skipped = if skip { skipped + 1 } else { 0 };
        let waited = waits();
        let took = waited_at.elapsed().as_micros() as u64;
        gpu_share += (waited.saturating_sub(waited_before) as f64 / took.max(1) as f64 - gpu_share) / 30.0;
        (waited_before, waited_at) = (waited, Instant::now());
        if zakuro_gpu::compiling() > 0 || zakuro_gpu::preparing().1 > 0 {
            counts_from = counts_from.max(frame_number + 120);
        }
        if skip {
            // two skips in two seconds waiting on the GPU: a quarter step smaller,
            // for longer each time going back up brings it straight back
            if smaller_at.is_none() && zakuro_gpu::gpu_busy() == 0 && dynamic && probe.is_none() && frame_number >= counts_from && last_skip >= counts_from && frame_number < last_skip + 120 && gpu_share >= 0.2 && zakuro_gpu::quarters() > zakuro_gpu::smaller_floor() {
                smaller_for = if frame_number < bigger_at + 600 { (smaller_for * 2).min(pacing::SMALLER_FRAMES * 8) } else { pacing::SMALLER_FRAMES };
                zakuro_gpu::smaller(1);
                (smaller_at, counts_from) = (Some(frame_number), frame_number + 180);
            }
            last_skip = frame_number;
        }
        if smaller_at.is_some_and(|at| frame_number >= at + smaller_for) {
            zakuro_gpu::smaller(0);
            (smaller_at, bigger_at, counts_from) = (None, frame_number, frame_number + 180);
        }
        let worked = zakuro_gpu::gpu_busy();
        if worked > 0 && dynamic && probe.is_none() && zakuro_gpu::quarters() > 0 {
            if frame_number < counts_from || fast.is_some() {
                sized.forget();
            } else {
                let steps = sized.steps;
                sized.realtime = system.realtime_gpu;
                sized.frame(played.elapsed().as_secs_f64(), behind, worked, gpu_share, zakuro_gpu::quarters(), zakuro_gpu::smaller_floor());
                if sized.steps != steps {
                    zakuro_gpu::smaller(sized.steps);
                    counts_from = frame_number + 30;
                }
            }
        }
        let shown_rate = fixed_cap.unwrap_or_else(|| {
            pacing::shown(settings.frame_cap, zakuro_gpu::refresh_rate())
        });
        zakuro_gpu::ask_frame_rate(if shown_rate > 60.0 { shown_rate } else { 0.0 });
        let interpolating = fast.is_none()
            && (settings.interpolate_to > 0 || shown_rate > 60.0)
            && frame_number > last_skip + 60;
        let every = if let Some(speed) = fast.as_ref().map(|_| pacing::fast_speed(settings.fast_forward)) {
            pacing::fast_every(speed.map_or(60.0 * 8.0, |speed| 60.0 * speed), shown_rate.min(60.0).max(1.0))
        } else if interpolating && shown_rate <= 60.0 {
            60 / settings.interpolate_to.max(1) as u64
        } else {
            pacing::every(shown_rate.min(60.0).max(1.0))
        };
        // a frame the panel will not show, which a title making a picture
        // every frame need not draw
        let unshown = shown_only && as_played && settings.interpolate_to == 0 && frame_number + 1 < presented + every;
        system.skip_frames(skip, unshown, most_skipped);
        let (mut buttons, circle_x, circle_y) = if hotkey {
            (Default::default(), 0.0, 0.0)
        } else {
            input::controls_with_calibration(
                &keys,
                &axes,
                &settings,
                &game.buttons,
                axes_calibrated,
            )
        };
        if !c_stick {
            buttons.remove(PadState::ZL | PadState::ZR);
        }
        let (c_stick_x, c_stick_y) = if c_stick && !hotkey {
            (
                input::stick_with_calibration(axes[3], axes_calibrated),
                -input::stick_with_calibration(axes[4], axes_calibrated),
            )
        } else {
            (0.0, 0.0)
        };
        let step = input::cursor_step(settings.touch_speed);
        if c_stick || !keys.contains(&L2) {
            let (mut across, mut down) = if settings.dpad == Dpad::Touch { input::dpad(&keys) } else { (0.0, 0.0) };
            if settings.left_stick == Stick::Touch {
                (across, down) = (
                    across + input::stick_with_calibration(axes[0], axes_calibrated),
                    down + input::stick_with_calibration(axes[1], axes_calibrated),
                );
            }
            let (x, y) = if c_stick {
                (0.0, 0.0)
            } else {
                (
                    input::stick_with_calibration(axes[3], axes_calibrated),
                    input::stick_with_calibration(axes[4], axes_calibrated),
                )
            };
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
            let motion = if game.motion_enabled.unwrap_or(settings.motion_enabled) {
                motion.filter(|_| tilt == (0.0, 0.0)).map(|(acceleration, rotation)| {
                    let sensitivity = f32::from(
                        game.gyro_sensitivity.unwrap_or(settings.gyro_sensitivity),
                    ) / 100.0;
                    (acceleration, rotation.map(|axis| axis * sensitivity))
                })
            } else {
                None
            };
            system.set_input(InputState { buttons, circle_x, circle_y, c_stick_x, c_stick_y, touch: touching.then_some((cursor.0 as u16, cursor.1 as u16)), tilt, motion, blow: input::blowing(&keys, &game.buttons) });
        } else {
            system.set_input(scripted_input(&script, frame_number));
        }
        input::MOTION.store(system.services.hid.accelerometer_users + system.services.hid.gyroscope_users > 0, std::sync::atomic::Ordering::Relaxed);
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

        // a cheat that writes into the code switched from the pause sheet
        let switched = cheats::lock().changed_code();
        if let Some(mut now) = switched {
            let code = cheats::lock().code.clone();
            let _ = change_code(&mut system, &mut now, &code, false);
        }
        cheats::run(&mut system.cheat_space(), buttons.bits());

        if let Some(host) = nfc.as_mut() {
            while let Some(update) = host.take_tag_update() {
                if let Err(error) = zakuro_core::services::nfc::set_tag(&mut system, update) {
                    log::warn!("host NFC tag update was rejected: {error}");
                }
            }
        }

        hosting.update(&system, &());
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
        let kept = fast.as_mut().is_none_or(|(since, skipping)| skipping.keep(since.elapsed().as_secs_f64()));
        if kept && !audio.is_empty() && probe.is_none() {
            let _ = sound.send(audio);
        }

        counted += 1;
        if counted == 300 {
            let speed = 300.0 / 60.0 / since.elapsed().as_secs_f64() * 100.0;
            let (transfers, top, bottom, shown) = (system.transfers(), system.top_pictures(), system.bottom_pictures(), system.shown());
            let (read_us, read_bytes) = zakuro_core::services::fs::rom_reads();
            log::info!(
                "speed {speed:.0}%, rendered {rendered} of 300 frames, {} transfers, {} top pictures, {} bottom, rom {}ms/{}KiB, {} shown, {}",
                transfers - counted_transfers,
                top - counted_top,
                bottom - counted_bottom,
                read_us / 1000,
                read_bytes / 1024,
                shown - counted_shown,
                busy.report()
            );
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
        if !skip && frame_number >= presented + every {
            presented = frame_number;
            let per_frame = shown_rate / 60.0;
            let presents = if interpolating && per_frame > 1.0 {
                pacing::presents(frame_number, per_frame)
            } else {
                vec![0.0]
            };
            for at in presents {
                if at > 0.0 {
                    let due = next + frame.mul_f64(at);
                    let now = Instant::now();
                    if due > now {
                        std::thread::sleep(due - now);
                    } else if now - due > frame.div_f64(per_frame.max(1.0)) {
                        continue;
                    }
                }
                let second = status_since.elapsed() >= Duration::from_secs(1);
            if second {
                status_since = Instant::now();
                let crashed = (settings::crashed() == settings::Crashed::LastTime
                    && settings.renderer != Some(settings::Renderer::Vulkan))
                    .then_some(settings::CRASHED_NOTE);
                if let Some(said) = zakuro_gpu::vulkan_note().or(crashed).filter(|_| !vulkan_said) {
                    note = Some((said, Instant::now() + Duration::from_secs(4)));
                    vulkan_said = true;
                }
            }
            let target = if settings.interpolate_to > 0 {
                settings.interpolate_to
            } else {
                settings.frame_cap
            };
            let rates = zakuro_gpu::panel_rates();
            frame_bridge::set_rates(rates.game_fps, rates.presented_fps, target);
            let said = note.filter(|(_, at)| at.elapsed() < Duration::from_secs(2)).map(|(said, _)| said);
            let saving = zakuro_core::services::host_archive::saving(&data);
            if second || said != status.as_ref().and_then(|status: &Status| status.note) || saving != status.as_ref().is_some_and(|status| status.saving) {
                let building = zakuro_gpu::compiling();
                building_since = if building > 0 { building_since.or(Some(Instant::now())) } else { None };
                let building = building_since.filter(|since| since.elapsed() >= Duration::from_secs(1)).map(|_| (building, zakuro_gpu::compiling_stand_ins()));
                let now = Status::now(&settings, rates.presented_fps, said, building, saving);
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
            let mut frame_times = [0.0; 512];
            let count = zakuro_gpu::copy_panel_times(&mut frame_times);
            frame_history.replace_samples(&frame_times[..count]);
            frame_bridge::replace_times(&frame_times[..count]);
            let hud_items = settings.resolved_performance_hud_items();
            if hud_items != 0 {
                if last_performance_draw.elapsed() >= Duration::from_millis(250) {
                    let mut canvas = Canvas::new(&font, PANEL);
                    frame_history.draw(
                        &mut canvas,
                        PANEL,
                        rates.game_fps,
                        rates.presented_fps,
                        target,
                        performance::soc_temp_c(),
                        hud_items,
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
            if let Some(controls) = &controls_overlay {
                shown_overlays.push(controls.clone());
            }
            let timing = interpolating.then_some(zakuro_gpu::Timing {
                at: frame_number as f64 + at,
                step: if per_frame > 1.0 { 1.0 / per_frame } else { 1.0 },
            });
            system.present_panel(areas, pointer, shown_overlays, settings.smooth, timing, skip);
            filters::lasted();
            if starting.is_some_and(|before| zakuro_gpu::shown() > before) {
                settings::started_in(&config_dir);
                starting = None;
            }
            }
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
        next += pace;
        if probe.is_some() {
            continue;
        }
        // a frame lasts as long as the panel's refresh, and the frames move
        // to when the panel is best handed its pictures
        if let Some((period, nudge)) = clock.next(!behind && fast.is_none()) {
            frame = period;
            let by = Duration::from_secs_f64(nudge.abs());
            next = if nudge < 0.0 { next - by } else { next + by };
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
    if exit_code != NEXT {
        zakuro_core::services::uds::configure(&mut system, None);
    }
    if download_play && exit_code != NEXT {
        download_play::sweep(&(), &recompiled);
    } else if !download_play && exit_code != RESET {
        download_play::ended(&(), title_id, &data, &recompiled);
    }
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
        reload_pause_settings(
            &settings_path,
            &game_path,
            &mut settings,
            &mut game,
            &mut global_settings,
        );
    }
    filters::ended();
    // what the game left in Play Coins, for the library and the next game.
    if let Some(coins) = zakuro_core::services::fs::play_coins(&data) {
        settings.play_coins = Some(coins);
        global_settings.play_coins = Some(coins);
    }
    game.flat = match zakuro_gpu::drew_in_perspective() {
        true => None,
        false if frame_number >= 18000 => Some(true),
        false => game.flat,
    };
    save_settings(&settings_path, &settings, &global_settings);
    save_game_controls(&mut game, &settings, &global_settings);
    if starting.is_some() {
        settings::started_in(&config_dir);
    }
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
    let (total, _) = zakuro_gpu::preparing();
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
    while let (total, left @ 1..) = zakuro_gpu::preparing() {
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
            zakuro_gpu::skip_preparing();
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
        system.present_panel(layout::shown(settings), None, overlays(&screen, &None), settings.smooth, None, false);
        std::thread::sleep(Duration::from_millis(20));
    }
    log::info!("prepared {} shaders in {:.1} s", zakuro_gpu::preparing().0, started.elapsed().as_secs_f64());
}

/// the folder of the Vulkan driver the next game may draw with, none for
/// the system's or OpenGL ES, and the drivers folder.
pub fn vulkan_driver() -> (Option<PathBuf>, PathBuf) {
    let mut settings: Settings = settings::load(&settings::config_dir().join("settings.toml"));
    if let Some(data) = std::env::var_os("ZAKURO_DATA") {
        let game: GameSettings = settings::load(&PathBuf::from(data).join("settings.toml"));
        if let Some(renderer) = game.renderer {
            settings.renderer = Some(renderer);
        }
        if let Some(driver) = game.gpu_driver {
            settings.gpu_driver = Some(driver);
        }
    }
    if settings::crashed() == settings::Crashed::LastTime {
        settings.renderer = Some(settings::Renderer::Gles);
    }
    let crashed = settings::crashed() != settings::Crashed::No;
    (
        settings.vulkan("", crashed).flatten(),
        settings::drivers_dir(),
    )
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

/// the translator a program around the frontend carries: a ROM, its library,
/// how many threads, and whether the guest's addresses are the host's too.
pub static TRANSLATE: std::sync::OnceLock<fn(&std::path::Path, &std::path::Path, usize, bool) -> Result<(), String>> = std::sync::OnceLock::new();

/// what translates the game beside it, for a library in pieces.
fn translator(folders: &zakuro_core::folders::Folders, rom: &std::path::Path) -> Option<zakuro_core::Translate> {
    let tool = folders.engine().join(zakuro_core::folders::TOOLS).join("3dsrecomp");
    let library = PathBuf::from(std::env::var_os("ZAKURO_RECOMPILED")?);
    let carried = TRANSLATE.get();
    if carried.is_none() && !tool.is_file() || !rom.is_file() || library.is_file() && !zakuro_core::pieces::is(&library) {
        return None;
    }
    std::env::set_var("ZAKURO_TAKE_UP", "1");
    let rom = rom.to_owned();
    Some(zakuro_core::Translate(Arc::new(move |library, jobs, low| {
        if let Some(translate) = carried {
            return translate(&rom, library, jobs, low);
        }
        let mut command = std::process::Command::new(&tool);
        command.arg("bare").arg(&rom).arg(library).env("RECOMP_JOBS", jobs.to_string()).env("RECOMP_FAR", if low { "0" } else { "1" });
        match command.stdout(std::process::Stdio::null()).status() {
            Ok(status) if status.success() => Ok(()),
            Ok(status) => Err(status.to_string()),
            Err(error) => Err(format!("{}, {error}", tool.display())),
        }
    })))
}

/// loads the OpenGL ES driver in a folder, which is then the one there when
/// it is asked for by name.
fn carried_gl(dir: &std::path::Path, config_dir: &std::path::Path) {
    if !settings::carried_gl_starts(config_dir) {
        log::warn!("the OpenGL ES driver in {} brought no picture up before, the device's draws", dir.display());
        return;
    }
    // each needs the ones before it
    let mut names = std::fs::read_dir(dir).into_iter().flatten().flatten().filter_map(|file| file.file_name().into_string().ok());
    let Some(gallium) = names.find(|name| name.starts_with("libgallium-")) else { return };
    for name in [&gallium, "libgbm.so.1", "libEGL.so.1", "libGLESv2.so.2"] {
        // SAFETY: as the device's own, kept for as long as the game runs
        match unsafe { libloading::Library::new(dir.join(name)) } {
            Ok(library) => std::mem::forget(library),
            Err(error) => return log::warn!("the device's OpenGL ES draws, {error}"),
        }
    }
    std::env::set_var("GBM_BACKENDS_PATH", dir.join("gbm"));
    log::info!("OpenGL ES draws with {gallium} from {}", dir.display());
    let config_dir = config_dir.to_owned();
    std::thread::spawn(move || {
        while zakuro_gpu::shown() == 0 {
            std::thread::sleep(Duration::from_millis(100));
        }
        settings::carried_gl_works(&config_dir);
    });
}
