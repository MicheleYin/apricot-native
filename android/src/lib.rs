//! Apricot Native's game on Android: the NativeActivity the launcher starts
//! in a process of its own for one game, whose window the screens go to and
//! whose key and motion events become the pad's buttons, sticks and touch.
//! Quitting ends the process, which leaves the launcher showing again.
//!
//! The launcher names the game's folder in the intent's "game" extra: its
//! game.3ds, sysdata/, data/ (saves, the log) and title.so, in the
//! user-chosen packs folder on shared storage. For play, the loadable copy
//! is code/<title id>.so in the app's own storage (Android loads code from
//! there); the pack keeps title.so so a reinstall can restore it without a
//! rebuild. Profiles, settings and the default shader cache sit beside the
//! app copy.
//!
//! On a handheld with a second display, the RG DS's bottom panel, one of
//! the screens goes there by itself: SecondScreen.java shows a Presentation
//! on it, whose surface and touches come back here through JNI. Under
//! GammaOS's DualStack the window is both panels stacked, and the screens go
//! on its halves, with no Presentation.

#![cfg(target_os = "android")]

mod builder;

use std::collections::{HashMap, HashSet, VecDeque};
use std::ffi::c_void;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicI32, AtomicPtr, AtomicU8, Ordering};
use std::sync::{Arc, Mutex, OnceLock};
use std::time::{Duration, Instant};

use android_activity::input::{Axis, InputEvent, KeyAction, Keycode, MotionAction};
use android_activity::{AndroidApp, InputStatus, MainEvent, PollEvent};
use jni::objects::{JByteArray, JClass, JFloatArray, JObject, JString, JValue};
use jni::sys::{jboolean, jbyteArray, jfloat, jint, jstring, JNI_TRUE};
use jni::{JNIEnv, JavaVM, NativeMethod};

use pocket_native::input::{self, Pad, A, B, DOWN, FN, L1, L2, L3, LEFT, R1, R2, R3, RIGHT, SELECT, START, UP, X, Y};

/// Peanuts PadPanel.OPEN_*: Home/Back and/or Select+Start hold.
const OPEN_BOTH: i32 = 0;
const OPEN_HOME: i32 = 1;
const OPEN_MINUS_PLUS: i32 = 2;
const OPEN_OFF: i32 = 3;
static PANEL_PAD: AtomicI32 = AtomicI32::new(OPEN_BOTH);
static QUICK_KEY: AtomicI32 = AtomicI32::new(0);

#[derive(Clone)]
struct ControllerSetup {
    left_deadzone: f32,
    right_deadzone: f32,
    left_range: f32,
    right_range: f32,
    button_map: HashMap<i32, u16>,
    mapped_targets: HashSet<u16>,
}

impl Default for ControllerSetup {
    fn default() -> Self {
        Self {
            left_deadzone: 0.1,
            right_deadzone: 0.1,
            left_range: 1.0,
            right_range: 1.0,
            button_map: HashMap::new(),
            mapped_targets: HashSet::new(),
        }
    }
}

static CONTROLLER_SETUPS: OnceLock<Mutex<HashMap<i32, ControllerSetup>>> = OnceLock::new();

fn controller_setups() -> &'static Mutex<HashMap<i32, ControllerSetup>> {
    CONTROLLER_SETUPS.get_or_init(|| Mutex::new(HashMap::new()))
}

fn controller_setup(device_id: i32) -> ControllerSetup {
    match controller_setups().lock() {
        Ok(setups) => setups.get(&device_id).cloned().unwrap_or_default(),
        Err(error) => {
            log::error!("Android controller profiles are unavailable: {error}");
            ControllerSetup::default()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativePadConnected(
    _env: JNIEnv,
    _class: JClass,
    connected: jboolean,
) {
    input::PAD_CONNECTED.store(connected != 0, Ordering::Relaxed);
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeControllerConfig(
    _env: JNIEnv,
    _class: JClass,
    panel_pad: jint,
    quick_key: jint,
) {
    let how = if (0..=3).contains(&panel_pad) { panel_pad } else { OPEN_BOTH };
    PANEL_PAD.store(how, Ordering::Relaxed);
    QUICK_KEY.store(quick_key.max(0), Ordering::Relaxed);
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeMotionSource(
    _env: JNIEnv,
    _class: JClass,
    source: jint,
) {
    MOTION_SOURCE.store(if source == 1 { 1 } else { 0 }, Ordering::Relaxed);
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeControllerMotion(
    _env: JNIEnv,
    _class: JClass,
    device_id: jint,
    ax: jfloat,
    ay: jfloat,
    az: jfloat,
    gx: jfloat,
    gy: jfloat,
    gz: jfloat,
) {
    let values = [ax, ay, az, gx, gy, gz];
    if !values.into_iter().all(f32::is_finite) || !MOTION_ENABLED.load(Ordering::Relaxed) {
        return;
    }
    match motion_samples().lock() {
        Ok(mut samples) => {
            samples.controller = Some((device_id, MotionSample {
                acceleration: [ax, ay, az],
                rotation: [gx, gy, gz],
                updated: Instant::now(),
            }));
        }
        Err(error) => {
            log::error!("Could not store controller motion: {error}");
            return;
        }
    }
    if let Some(pad) = MOTION_PAD.get() {
        publish_motion(pad);
    }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeClearControllerMotion(
    _env: JNIEnv,
    _class: JClass,
    device_id: jint,
) {
    match motion_samples().lock() {
        Ok(mut samples) => {
            if device_id < 0
                || samples.controller.as_ref().is_some_and(|(active_id, _)| *active_id == device_id)
            {
                samples.controller = None;
            }
        }
        Err(error) => {
            log::error!("Could not clear controller motion: {error}");
            return;
        }
    }
    if let Some(pad) = MOTION_PAD.get() {
        publish_motion(pad);
    }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeClearControllerSetups(
    _env: JNIEnv,
    _class: JClass,
) {
    match controller_setups().lock() {
        Ok(mut setups) => setups.clear(),
        Err(error) => log::error!("Could not clear Android controller profiles: {error}"),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeControllerSetup(
    mut env: JNIEnv,
    _class: JClass,
    device_id: jint,
    left_deadzone: jfloat,
    right_deadzone: jfloat,
    left_range: jfloat,
    right_range: jfloat,
    mapping: JString,
) {
    let mut setup = ControllerSetup {
        left_deadzone: if left_deadzone.is_finite() {
            left_deadzone.clamp(0.0, 0.9)
        } else {
            0.1
        },
        right_deadzone: if right_deadzone.is_finite() {
            right_deadzone.clamp(0.0, 0.9)
        } else {
            0.1
        },
        left_range: if left_range.is_finite() {
            left_range.clamp(0.5, 1.5)
        } else {
            1.0
        },
        right_range: if right_range.is_finite() {
            right_range.clamp(0.5, 1.5)
        } else {
            1.0
        },
        ..ControllerSetup::default()
    };
    if let Ok(mapping) = env.get_string(&mapping) {
        let mapping: String = mapping.into();
        for pair in mapping.split(',') {
            let Some((source, target)) = pair.split_once(':') else {
                continue;
            };
            let (Ok(source), Ok(target)) =
                (source.parse::<i32>(), target.parse::<i32>())
            else {
                continue;
            };
            let Some(target) = controller_pad_code(target) else { continue };
            setup.button_map.insert(source, target);
            setup.mapped_targets.insert(target);
        }
    }
    match controller_setups().lock() {
        Ok(mut setups) => {
            setups.insert(device_id, setup);
        }
        Err(error) => log::error!("Could not store Android controller profile: {error}"),
    }
}

fn controller_pad_code(code: i32) -> Option<u16> {
    let target = u16::try_from(code).ok()?;
    match target {
        A | B | X | Y | L1 | R1 | L2 | R2 | L3 | R3 | SELECT | START | UP | DOWN | LEFT | RIGHT => {
            Some(target)
        }
        _ => None,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativePanelComboReset(
    _env: JNIEnv,
    _class: JClass,
) {
    if let Ok(mut guard) = PANEL_COMBO.lock() {
        if let Some(combo) = guard.as_mut() {
            *combo = PanelCombo::new(combo.how);
        }
    }
}

struct PanelCombo {
    how: i32,
    select: bool,
    start: bool,
    eat_select: bool,
    eat_start: bool,
    since_ms: i64,
}

impl PanelCombo {
    fn new(how: i32) -> Self {
        Self {
            how,
            select: false,
            start: false,
            eat_select: false,
            eat_start: false,
            since_ms: -1,
        }
    }

    fn home(&self) -> bool {
        self.how == OPEN_BOTH || self.how == OPEN_HOME
    }

    fn pair(&self) -> bool {
        self.how == OPEN_BOTH || self.how == OPEN_MINUS_PLUS
    }

    /// 0 pass, 1 eat, 2 toggle FN on release / hold fire.
    fn key(&mut self, code: i32, down: bool, repeat: i32, t_ms: i64) -> i32 {
        // KEYCODE_BUTTON_MODE = 110
        if code == 110 {
            return if !self.home() {
                0
            } else if down {
                1
            } else {
                2
            };
        }
        if (code != 109 && code != 108) || !self.pair() {
            return 0;
        }
        let sel = code == 109;
        if !down {
            let eat = if sel { self.eat_select } else { self.eat_start };
            if sel {
                self.select = false;
                self.eat_select = false;
            } else {
                self.start = false;
                self.eat_start = false;
            }
            self.since_ms = -1;
            return if eat { 1 } else { 0 };
        }
        if if sel { self.eat_select } else { self.eat_start } {
            return 1;
        }
        if repeat > 0 {
            return 0;
        }
        if sel {
            self.select = true;
        } else {
            self.start = true;
        }
        if self.select && self.start && self.since_ms < 0 {
            self.since_ms = t_ms;
        }
        0
    }

    fn fire(&mut self, t_ms: i64) -> bool {
        if self.since_ms < 0 || !self.select || !self.start || t_ms < self.since_ms + 500 {
            return false;
        }
        self.since_ms = -1;
        self.eat_select = true;
        self.eat_start = true;
        true
    }
}

static PANEL_COMBO: Mutex<Option<PanelCombo>> = Mutex::new(None);

fn panel_combo() -> std::sync::MutexGuard<'static, Option<PanelCombo>> {
    let mut g = PANEL_COMBO.lock().unwrap();
    let how = PANEL_PAD.load(Ordering::Relaxed);
    match g.as_ref() {
        Some(c) if c.how == how => {}
        _ => *g = Some(PanelCombo::new(how)),
    }
    g
}

fn tap_fn(pad: &mut Pad) {
    // One-frame FN via let_go (unioned into keys for a frame, then cleared).
    pad.let_go.insert(FN);
}

fn now_ms() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

/// Peanuts {@code QuickButton.moves}: D-pad / face / shoulders / ± keep menu jobs.
fn quick_moves(code: i32) -> bool {
    matches!(
        code,
        19 | 20 | 21 | 22 // DPAD_*
            | 96 | 97 | 99 | 100 // A B X Y
            | 102 | 103 // L1 R1
            | 108 | 109 // Start Select
    )
}

fn poll_panel_hold(pad: &std::sync::Mutex<Pad>) {
    let mut guard = panel_combo();
    let Some(combo) = guard.as_mut() else { return };
    if !combo.fire(now_ms()) {
        return;
    }
    let mut pad = pad.lock().unwrap();
    pad.keys.remove(&SELECT);
    pad.keys.remove(&START);
    tap_fn(&mut pad);
    pad.pad_used = true;
}

/// the pause sheet changed cheats.txt; the running game reads it again.
#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeReloadCheats(_env: JNIEnv, _class: JClass) {
    pocket_native::cheats::reload();
}

/// nearby players and save slots the pause sheet reads while the game is stopped.
#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativePlaySnapshot(mut env: JNIEnv, _class: JClass) -> jstring {
    env.new_string(pocket_native::play::snapshot())
        .map_or(std::ptr::null_mut(), |text| text.into_raw())
}

/// The launcher edits the exact typed settings files the game frontend reads.
#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_GameSettingsBridge_snapshotNative(
    mut env: JNIEnv,
    _class: JClass,
    folder: JString,
    internal: JString,
) -> jstring {
    let result = (|| {
        let folder: String = env.get_string(&folder).ok()?.into();
        let internal: String = env.get_string(&internal).ok()?.into();
        pocket_native::game_settings::snapshot(
            Path::new(&folder),
            Path::new(&internal),
        )
        .ok()
    })();
    result
        .and_then(|text| env.new_string(text).ok())
        .map_or(std::ptr::null_mut(), |text| text.into_raw())
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_GameSettingsBridge_setNative(mut env: JNIEnv, _class: JClass, folder: JString, internal: JString, id: JString, value: JString) -> jboolean {
    let result = (|| {
        let folder: String = env.get_string(&folder).ok()?.into();
        let internal: String = env.get_string(&internal).ok()?.into();
        let id: String = env.get_string(&id).ok()?.into();
        let value: String = env.get_string(&value).ok()?.into();
        Some(pocket_native::game_settings::set(Path::new(&folder), Path::new(&internal), &id, &value).is_ok())
    })();
    if result.unwrap_or(false) { JNI_TRUE } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_GameSettingsBridge_resetNative(mut env: JNIEnv, _class: JClass, folder: JString) -> jboolean {
    let result = env.get_string(&folder).ok().map(|value| String::from(value))
        .is_some_and(|folder| pocket_native::game_settings::reset(Path::new(&folder)).is_ok());
    if result { JNI_TRUE } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_GameSettingsBridge_resetCategoryNative(
    mut env: JNIEnv,
    _class: JClass,
    folder: JString,
    category: JString,
) -> jboolean {
    let result = (|| {
        let folder: String = env.get_string(&folder).ok()?.into();
        let category: String = env.get_string(&category).ok()?.into();
        Some(pocket_native::game_settings::reset_category(Path::new(&folder), &category).is_ok())
    })();
    if result.unwrap_or(false) {
        JNI_TRUE
    } else {
        0
    }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_GameSettingsBridge_globalSettingsSnapshotNative(
    mut env: JNIEnv,
    _class: JClass,
    internal: JString,
) -> jstring {
    let result = (|| {
        let internal: String = env.get_string(&internal).ok()?.into();
        pocket_native::game_settings::global_settings_snapshot(Path::new(&internal)).ok()
    })();
    result
        .and_then(|text| env.new_string(text).ok())
        .map_or(std::ptr::null_mut(), |text| text.into_raw())
}

/// Peanuts-style Bridge.frameTimes: oldest→newest present intervals in ms.
#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_FrameBridge_frameTimes(
    env: JNIEnv,
    _class: JClass,
    out: JFloatArray,
) -> jint {
    let Ok(capacity) = env.get_array_length(&out) else {
        return 0;
    };
    if capacity <= 0 {
        return 0;
    }
    let mut buffer = vec![0f32; capacity as usize];
    let count = pocket_native::frame_bridge::copy_times(&mut buffer);
    if count == 0 {
        return 0;
    }
    if env
        .set_float_array_region(&out, 0, &buffer[..count])
        .is_err()
    {
        return 0;
    }
    count as jint
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_FrameBridge_snapshotNative(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    env.new_string(pocket_native::frame_bridge::snapshot_json())
        .ok()
        .map_or(std::ptr::null_mut(), |text| text.into_raw())
}

/// how far the frontend's sticks go, as input::stick takes them.
const STICK: f32 = 1800.0;
/// AINPUT_SOURCE_CLASS_JOYSTICK and AINPUT_SOURCE_TOUCHSCREEN's bits.
const JOYSTICK: u32 = 0x0000_0010;
const TOUCHSCREEN: u32 = 0x0000_1002;

#[no_mangle]
fn android_main(app: AndroidApp) {
    let own = app.internal_data_path().unwrap_or_else(|| PathBuf::from("/data/local/tmp/apricot-native"));
    let editing = activity_extra(&app, "edit_touch").ok().flatten().as_deref() == Some("true");
    let folder = if editing {
        own.join("touch-editor")
    } else {
        match game_extra(&app) {
            Ok(Some(folder)) => PathBuf::from(folder),
            // started without a game, from a shortcut to this activity
            _ => std::process::exit(2),
        }
    };
    let data = folder.join("data");
    let save = activity_extra(&app, "save").ok().flatten().map(PathBuf::from);
    let shader_data = activity_extra(&app, "shader_data").ok().flatten().map(PathBuf::from);
    let _ = std::fs::create_dir_all(&data);
    let _ = std::fs::create_dir_all(own.join("config"));
    if editing {
        let _ = std::env::set_current_dir(&folder);
        std::env::set_var("POCKET_NATIVE_LOG", data.join("log.txt"));
        std::env::set_var("POCKET_NATIVE_CONFIG", own.join("config"));
        std::env::remove_var("POCKET_NATIVE_TOUCH_LAYOUT");
        std::env::set_var("POCKET_NATIVE_DRIVERS", own.join("drivers"));
        std::env::set_var("TMPDIR", &data);
    } else {
        set_up(
            &own,
            &folder,
            &data,
            save.as_deref(),
            shader_data.as_deref(),
        );
    }
    unpack_drivers(&app, &own);
    std::panic::set_hook(Box::new(|info| {
        log::error!("{info}");
        let _ = std::fs::write("data/panic.txt", info.to_string());
    }));

    // the screens can only go up once the activity has its window
    let mut window = None;
    while window.is_none() {
        app.poll_events(Some(Duration::from_millis(100)), |event| {
            if let PollEvent::Main(MainEvent::InitWindow { .. }) = event {
                window = app.native_window();
            }
        });
    }
    let window = window.unwrap();
    let (window_width, window_height) = (window.width(), window.height());
    // a window half again taller than wide is both panels stacked, as
    // GammaOS's DualStack gives it to an app on its list: 640x960 on the RG
    // DS, where the app's own is 640x480. A phone held upright is taller still
    let stacked = window_height * 2 == window_width * 3;
    zakuro_gpu::set_stacked(stacked);
    zakuro_gpu::set_window(window.ptr().as_ptr().cast());
    let refresh = display_refresh(&app);
    if refresh > 0.0 {
        log::info!("the display refreshes up to {refresh:.0} Hz");
        zakuro_gpu::set_refresh_rate(refresh as f64);
    }
    for axis in [Axis::Z, Axis::Rz, Axis::Rx, Axis::Ry, Axis::HatX, Axis::HatY, Axis::Ltrigger, Axis::Rtrigger, Axis::Gas, Axis::Brake] {
        app.enable_motion_axis(axis);
    }

    let pad = input::share();
    if MOTION_PAD.set(pad.clone()).is_err() {
        log::error!("The Android motion input was already initialized");
    }
    if stacked {
        log::info!("a {window_width}x{window_height} window, both panels stacked by GammaOS's DualStack");
    } else if !own.join("config").join("one-screen").exists() {
        match show_second_screen(&app) {
            Ok(true) => log::info!("asked for the second screen"),
            Ok(false) => log::info!("no second display, both screens on this one"),
            Err(error) => log::warn!("could not show the second screen, {error}"),
        }
    }
    ACTIVITY.store(app.activity_as_ptr(), Ordering::Relaxed);
    VM.store(app.vm_as_ptr(), Ordering::Relaxed);
    pocket_native::set_text_input_handler(android_text_input);
    pocket_native::set_stats_ui_handler(android_stats_ui);
    pocket_native::set_pause_ui_handler(android_pause_ui);
    let _ = pocket_native::BEFORE_EXIT.set(finish);
    let _ = pocket_native::TRANSLATE.set(builder::translate);
    let _ = pocket_native::WIRELESS.set(wireless);
    MOTION_ENABLED.store(true, Ordering::Relaxed);
    MOTION_STOP.store(false, Ordering::Relaxed);
    let motion = {
        let pad = pad.clone();
        std::thread::Builder::new().name("motion".into()).spawn(move || read_motion(&pad))
    };
    if let Err(error) = &motion {
        log::error!("could not start the Android motion sensor thread: {error}");
    }
    let rom = if folder.file_name().is_some_and(|name| name == "download-play") {
        folder.to_string_lossy().into_owned()
    } else {
        folder.join("game.3ds").to_string_lossy().into_owned()
    };
    let game = std::thread::Builder::new()
        .name(if editing { "touch-editor".into() } else { "game".into() })
        .spawn(move || {
            if editing {
                pocket_native::edit_touch_controls();
            } else {
                pocket_native::run_with_media(
                    vec![rom],
                    Some(Box::new(AndroidCamera)),
                    Some(Box::new(AndroidMicrophone { phase: 0.0 })),
                    Some(Box::new(AndroidNfc)),
                )
            }
        })
        .expect("a thread for the game");

    let mut window = Some(window);
    let mut last_size = None;
    // the frame rate the window was asked for, the game's wish
    let mut asked = (0.0, std::ptr::null_mut());
    loop {
        app.poll_events(Some(Duration::from_millis(8)), |event| match event {
            // the app away holds the game still, back it goes on
            PollEvent::Main(MainEvent::Pause) => {
                input::PAUSED.store(true, Ordering::Relaxed);
                MOTION_ENABLED.store(false, Ordering::Relaxed);
            }
            PollEvent::Main(MainEvent::Resume { .. }) => {
                input::PAUSED.store(false, Ordering::Relaxed);
                MOTION_ENABLED.store(true, Ordering::Relaxed);
            }
            // its window goes while it is away, the renderer letting go of it
            // first, and a new one comes back
            PollEvent::Main(MainEvent::TerminateWindow { .. }) => {
                zakuro_gpu::set_window(std::ptr::null_mut());
                window = None;
            }
            PollEvent::Main(MainEvent::InitWindow { .. }) => {
                window = app.native_window();
                if let Some(window) = &window {
                    zakuro_gpu::set_window(window.ptr().as_ptr().cast());
                }
            }
            // closed for good, which ends the game as quitting from the menu does
            PollEvent::Main(MainEvent::Destroy) => {
                input::QUIT.store(true, Ordering::Relaxed);
                MOTION_STOP.store(true, Ordering::Relaxed);
            }
            _ => {}
        });
        // the refresh rate the game wants, interpolating above 60, asked
        // of the window, again of a new one
        let wanted = (
            zakuro_gpu::asked_frame_rate(),
            window.as_ref().map_or(std::ptr::null_mut(), |window| window.ptr().as_ptr()),
        );
        if wanted != asked && !wanted.1.is_null() {
            if wanted.0 > 0.0 || asked.0 > 0.0 {
                // SAFETY: the activity's window, which it keeps while it is
                // ours; 0 is the default compatibility
                let result = unsafe { ANativeWindow_setFrameRate(wanted.1, wanted.0 as f32, 0) };
                log::info!("asked the display for {} fps, {result}", wanted.0);
                refresh_at(wanted.0 as f32);
            }
            asked = wanted;
        }
        // the window's size now, which turns with the phone
        let size = window.as_ref().map(|window| (window.width(), window.height()));
        // which way the device is turned, for the motion sensors' axes
        if let Some((width, height)) = size.filter(|&size| last_size != Some(size)) {
            last_size = size;
            PORTRAIT.store(height > width, Ordering::Relaxed);
            ROTATION.store(display_rotation(&app), Ordering::Relaxed);
        }
        if let (Ok(mut events), Some(size)) = (app.input_events_iter(), size) {
            while events.next(|event| handle(event, &pad, size)) {}
        }
        // Peanuts posts Select+Start hold to a Handler; poll every frame so it
        // fires at HOLD_MS without waiting for another key event.
        poll_panel_hold(&pad);
        // run only returns when it panicked, it ends the process otherwise
        if game.is_finished() {
            MOTION_STOP.store(true, Ordering::Relaxed);
            if let Ok(motion) = motion {
                if motion.join().is_err() {
                    log::error!("the Android motion sensor thread panicked");
                }
            }
            finish(1);
            std::process::exit(1);
        }
    }
}

/// the frontend's places and switches, as run.sh gives them on ArkOS.
fn set_up(
    own: &Path,
    folder: &Path,
    data: &Path,
    save: Option<&Path>,
    shader_data: Option<&Path>,
) {
    let _ = std::env::set_current_dir(folder);
    std::env::set_var("POCKET_NATIVE_LOG", data.join("log.txt"));
    std::env::set_var("ZAKURO_FAST", "1");
    std::env::set_var("ZAKURO_DATA", data);
    if let Some(save) = save {
        // Do not create the save archive root. HostArchive::exists is the
        // directory (and its .format sidecar); an empty pre-created folder is
        // treated as already formatted, so new games never call
        // FormatThisUserSaveData and then fail to open save files. Upstream
        // Pocket Native never pre-creates savedata. Parents may be created so
        // a user-chosen folder under a new root can still format on first use.
        if let Some(parent) = save.parent() {
            if let Err(error) = std::fs::create_dir_all(parent) {
                log::error!("could not prepare save parent {}: {error}", parent.display());
            }
        }
        std::env::set_var("ZAKURO_SAVEDATA", save);
    }
    if let Some(id) = folder.file_name() {
        std::env::set_var("ZAKURO_RECOMPILED", own.join("code").join(id).with_extension("so"));
    }
    // where the game ran code its build missed, in its folder on the card as
    // on ArkOS, which the kit's rebuild takes from games/<title id>: beside
    // the code, in the app's own storage, nobody could copy it out
    let hints = folder.join("title.hints");
    if let Some(id) = folder.file_name() {
        // what a game wrote beside its code before, copied over once
        let before = own.join("code").join(id).with_extension("hints");
        if !hints.exists() && std::fs::copy(&before, &hints).is_ok() {
            let _ = std::fs::remove_file(&before);
        }
    }
    std::env::set_var("ZAKURO_HINTS", hints);
    std::env::set_var("ZAKURO_SHADER_MANIFEST", shader_data.unwrap_or(data).join("shaders.txt"));
    std::env::set_var("ZAKURO_VERTEX_LIST", folder.join("vertex").join("vertex.txt"));
    std::env::set_var("POCKET_NATIVE_TITLES", own.join("titles"));
    std::env::set_var("POCKET_NATIVE_CONFIG", own.join("config"));
    std::env::set_var("POCKET_NATIVE_TOUCH_LAYOUT", data.join("touch.toml"));
    std::env::set_var("POCKET_NATIVE_DRIVERS", own.join("drivers"));
    let drops = data.join("drops.txt");
    if let Ok(rules) = std::fs::read_to_string(drops) {
        std::env::set_var("ZAKURO_DROP_DRAWS", rules.trim());
    }
    // the temporary directory, where profiles and screenshots go, is the
    // data directory: an app may not write the system's
    std::env::set_var("TMPDIR", data);
    // the cache, where the renderer keeps the shaders the GPU's driver
    // compiled for the next run. an app has no HOME, without this every run
    // compiled every shader again, the driver's compiler busy for minutes
    // and new effects late to show up
    if let Some(path) = shader_data {
        if let Err(error) = std::fs::create_dir_all(path) {
            log::error!("could not prepare selected build-data folder {}: {error}", path.display());
        }
    }
    let cache = shader_data.map_or_else(|| own.join("cache"), |path| path.join("cache"));
    if let Err(error) = std::fs::create_dir_all(&cache) {
        log::error!("could not prepare the shader cache {}: {error}", cache.display());
    }
    std::env::set_var("XDG_CACHE_HOME", &cache);
    // Mesa keeps no cache on Android unless told, so Turnip compiled every
    // pipeline again each run
    std::env::set_var("MESA_SHADER_CACHE_DISABLE", "false");
    // data/env.txt, NAME=value a line, sets the switches a shell would, for
    // trying one without a new build: ZAKURO_HOST_PROFILE=1800,600 and the like
    let env = data.join("env.txt");
    let read = std::fs::read_to_string(&env);
    if let Err(error) = &read {
        // one adb wrote as root with no read for others, which the app may
        // not open: the log says so rather than nothing
        if env.exists() {
            std::env::set_var("POCKET_NATIVE_NOTE", format!("switches from data/env.txt: none, it could not be read ({error}); adb shell chmod 666 it"));
        }
    }
    if let Ok(text) = read {
        let mut taken = Vec::new();
        for line in text.lines().map(str::trim).filter(|line| !line.is_empty() && !line.starts_with('#')) {
            if let Some((name, value)) = line.split_once('=') {
                std::env::set_var(name.trim(), value.trim());
                taken.push(format!("{}={}", name.trim(), value.trim()));
            }
        }
        std::env::set_var("POCKET_NATIVE_NOTE", format!("switches from data/env.txt: {}", taken.join(", ")));
    }
}

/// a driver the next game chose, and the Turnip or hooks the app carries.
/// libadrenotools loads its hooks from the native library directory.
/// Turnip unpacks when the APK carries it and the player has not forced
/// OpenGL ES, so an Adreno phone can start Vulkan on the first run.
fn unpack_drivers(app: &AndroidApp, own: &Path) {
    let (folder, drivers) = pocket_native::vulkan_driver();
    let mut notes = Vec::new();
    let carry_turnip = std::ffi::CString::new("drivers/turnip/meta.json").ok().and_then(|path| app.asset_manager().open(&path)).is_some();
    if folder.is_none() && !carry_turnip {
        return;
    }
    match adrenotools_hooks(app, own) {
        Ok(hooks) => std::env::set_var("ZAKURO_ADRENOTOOLS_HOOKS", hooks),
        Err(error) => notes.push(format!("libadrenotools' hooks did not unpack, {error}")),
    }
    let turnip = drivers.join("turnip");
    if carry_turnip || folder.as_ref() == Some(&turnip) {
        if let Err(error) = unpack(
            app,
            "drivers/turnip",
            &["meta.json", "libvulkan_freedreno.so"],
            &turnip,
        ) {
            notes.push(format!("the Turnip in the app did not unpack, {error}"));
        }
    }
    if !notes.is_empty() {
        let before = std::env::var("POCKET_NATIVE_NOTE")
            .map(|note| note + "; ")
            .unwrap_or_default();
        std::env::set_var("POCKET_NATIVE_NOTE", before + &notes.join("; "));
    }
}

/// the directory libadrenotools loads libhook_impl.so and libmain_hook.so
/// from. Those files have to sit in nativeLibraryDir. A build that only
/// packed them as assets still unpacks them into the app's storage.
fn adrenotools_hooks(app: &AndroidApp, own: &Path) -> Result<PathBuf, String> {
    if let Ok(dir) = native_library_dir(app) {
        if dir.join("libhook_impl.so").is_file() && dir.join("libmain_hook.so").is_file() {
            return Ok(dir);
        }
    }
    let hooks = own.join("adrenotools");
    unpack(app, "adrenotools", &["libhook_impl.so", "libmain_hook.so"], &hooks)?;
    Ok(hooks)
}

/// ApplicationInfo.nativeLibraryDir, where Android extracts the app's
/// libraries when the manifest asks it to.
fn native_library_dir(app: &AndroidApp) -> Result<PathBuf, String> {
    // SAFETY: the activity's VM and activity, which live as long as the app
    let (vm, activity) = unsafe { (JavaVM::from_raw(app.vm_as_ptr().cast()).map_err(|e| e.to_string())?, JObject::from_raw(app.activity_as_ptr().cast())) };
    let mut env = vm.attach_current_thread_permanently().map_err(|e| e.to_string())?;
    let dir = (|| -> jni::errors::Result<String> {
        let info = env.call_method(&activity, "getApplicationInfo", "()Landroid/content/pm/ApplicationInfo;", &[])?.l()?;
        let dir = env.get_field(&info, "nativeLibraryDir", "Ljava/lang/String;")?.l()?;
        Ok(env.get_string(&JString::from(dir))?.into())
    })();
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
    dir.map(PathBuf::from).map_err(|e| e.to_string())
}

/// the assets in the APK's folder into the folder, unless it has them
/// already: a new folder beside it, put in its place once whole.
fn unpack(app: &AndroidApp, dir: &str, names: &[&str], to: &Path) -> Result<(), String> {
    use std::io::Read;
    let assets = app.asset_manager();
    let open = |name: &str| {
        std::ffi::CString::new(format!("{dir}/{name}"))
            .ok()
            .and_then(|path| assets.open(&path))
            .ok_or_else(|| format!("no {dir}/{name} in the app"))
    };
    let same = names.iter().all(|name| {
        let Ok(mut asset) = open(name) else {
            return false;
        };
        let (length, mut bytes) = (asset.length(), Vec::new());
        std::fs::metadata(to.join(name)).is_ok_and(|file| file.len() == length as u64)
            && (length > 1 << 20
                || (asset.read_to_end(&mut bytes).is_ok()
                    && std::fs::read(to.join(name)).is_ok_and(|file| file == bytes)))
    });
    if same {
        return Ok(());
    }
    let part = to.with_file_name(format!(
        ".{}.part",
        to.file_name()
            .and_then(|name| name.to_str())
            .unwrap_or("unpacking")
    ));
    let _ = std::fs::remove_dir_all(&part);
    std::fs::create_dir_all(&part).map_err(|error| error.to_string())?;
    for name in names {
        let mut asset = open(name)?;
        let mut file = std::fs::File::create(part.join(name)).map_err(|error| error.to_string())?;
        std::io::copy(&mut asset, &mut file)
            .and_then(|_| file.sync_all())
            .map_err(|error| format!("{name}, {error}"))?;
    }
    let _ = std::fs::remove_dir_all(to);
    std::fs::rename(&part, to).map_err(|error| error.to_string())
}

/// one event into the pad, handled when it was the gamepad's or the touch
/// screen's, so that the system does not take B for back.
fn handle(event: &InputEvent, pad: &std::sync::Mutex<Pad>, size: (i32, i32)) -> InputStatus {
    match event {
        InputEvent::KeyEvent(key) => {
            let keycode = key.key_code();
            let raw = keycode_raw(keycode);
            let down = matches!(key.action(), KeyAction::Down);
            let up = matches!(key.action(), KeyAction::Up);
            let repeat = key.repeat_count();
            let t_ms = now_ms();

            // Quick-menu key (Peanuts QuickButton): fire on DOWN; while the
            // pause menu is open, a moves() key still navigates the menu.
            let quick = QUICK_KEY.load(Ordering::Relaxed);
            if quick != 0 && raw == quick {
                let menu_open = input::MENU_OPEN.load(Ordering::Relaxed);
                if menu_open && quick_moves(quick) {
                    // fall through to pad mapping for menu navigation
                } else {
                    if down && repeat == 0 {
                        let mut pad = pad.lock().unwrap();
                        tap_fn(&mut pad);
                        pad.pad_used = true;
                    }
                    return InputStatus::Handled;
                }
            }

            // Panel open combo: Home/Mode and/or Select+Start hold.
            {
                let mut guard = panel_combo();
                let combo = guard.as_mut().unwrap();
                let outcome = combo.key(raw, down, repeat, t_ms);
                if combo.fire(t_ms) {
                    let mut pad = pad.lock().unwrap();
                    pad.keys.remove(&SELECT);
                    pad.keys.remove(&START);
                    tap_fn(&mut pad);
                    pad.pad_used = true;
                    return InputStatus::Handled;
                }
                if outcome == 1 {
                    // Eaten Select/Start release after a hold: clear stuck pad keys.
                    if up && (raw == 108 || raw == 109) {
                        let mut pad = pad.lock().unwrap();
                        pad.keys.remove(if raw == 109 { &SELECT } else { &START });
                    }
                    return InputStatus::Handled;
                }
                if outcome == 2 {
                    let mut pad = pad.lock().unwrap();
                    tap_fn(&mut pad);
                    pad.pad_used = true;
                    return InputStatus::Handled;
                }
            }

            // Back / Mode / Menu → FN only when panel prefs allow Home opens.
            let how = PANEL_PAD.load(Ordering::Relaxed);
            let home_opens = how == OPEN_BOTH || how == OPEN_HOME;
            if matches!(keycode, Keycode::ButtonMode | Keycode::Menu | Keycode::Back) && !home_opens {
                return InputStatus::Unhandled;
            }

            let setup = controller_setup(key.device_id());
            let default_code = button(keycode);
            let code = setup
                .button_map
                .get(&raw)
                .copied()
                .or_else(|| default_code.filter(|code| !setup.mapped_targets.contains(code)));
            let Some(code) = code else {
                return if default_code.is_some_and(|code| setup.mapped_targets.contains(&code)) {
                    InputStatus::Handled
                } else {
                    InputStatus::Unhandled
                };
            };
            let mut pad = pad.lock().unwrap();
            // a phone's own back and menu keys leave the touch controls up
            pad.pad_used |= !matches!(keycode, Keycode::Back | Keycode::Menu);
            match key.action() {
                KeyAction::Down => {
                    pad.keys.insert(code);
                }
                KeyAction::Up => {
                    pad.keys.remove(&code);
                    pad.let_go.insert(code);
                }
                _ => {}
            }
            InputStatus::Handled
        }
        InputEvent::MotionEvent(motion) => {
            let source: u32 = motion.source().into();
            let mut pad = pad.lock().unwrap();
            if source & TOUCHSCREEN == TOUCHSCREEN {
                let at = |index: usize| {
                    let pointer = motion.pointer_at_index(index);
                    let (x, y) = to_layout(pointer.x(), pointer.y(), size);
                    (pointer.pointer_id(), x, y)
                };
                // every finger down but the one going up
                let leaving = match motion.action() {
                    MotionAction::Up | MotionAction::PointerUp => Some(motion.pointer_index()),
                    _ => None,
                };
                pad.fingers = match motion.action() {
                    MotionAction::Cancel => Vec::new(),
                    _ => (0..motion.pointer_count()).filter(|&index| Some(index) != leaving).map(at).collect(),
                };
                if let Some(index) = leaving {
                    pad.lifted.push(at(index));
                }
                pad.pad_used = false;
                InputStatus::Handled
            } else if source & JOYSTICK == JOYSTICK {
                let pointer = motion.pointer_at_index(0);
                let axis = |axis: Axis| pointer.axis_value(axis);
                let setup = controller_setup(motion.device_id());
                // the right stick is Z and RZ on most Android pads, RX and RY on some
                let (right_x, right_y) = if axis(Axis::Z) == 0.0 && axis(Axis::Rz) == 0.0 {
                    (axis(Axis::Rx), axis(Axis::Ry))
                } else {
                    (axis(Axis::Z), axis(Axis::Rz))
                };
                pad.pad_used |= [Axis::X, Axis::Y, Axis::HatX, Axis::HatY].iter().any(|&moved| axis(moved).abs() > 0.5);
                pad.axes[0] = (input::calibrate_stick(
                    axis(Axis::X),
                    setup.left_deadzone,
                    setup.left_range,
                ) * STICK) as i32;
                pad.axes[1] = (input::calibrate_stick(
                    axis(Axis::Y),
                    setup.left_deadzone,
                    setup.left_range,
                ) * STICK) as i32;
                pad.axes[3] = (input::calibrate_stick(
                    right_x,
                    setup.right_deadzone,
                    setup.right_range,
                ) * STICK) as i32;
                pad.axes[4] = (input::calibrate_stick(
                    right_y,
                    setup.right_deadzone,
                    setup.right_range,
                ) * STICK) as i32;
                pad.axes_calibrated = true;
                // triggers and a d-pad that come as axes, as buttons
                let held = [
                    (L2, axis(Axis::Ltrigger).max(axis(Axis::Brake)) > 0.5),
                    (R2, axis(Axis::Rtrigger).max(axis(Axis::Gas)) > 0.5),
                    (LEFT, axis(Axis::HatX) < -0.5),
                    (RIGHT, axis(Axis::HatX) > 0.5),
                    (UP, axis(Axis::HatY) < -0.5),
                    (DOWN, axis(Axis::HatY) > 0.5),
                ];
                for (code, down) in held {
                    if down {
                        pad.keys.insert(code);
                    } else if !HATS_AS_KEYS.load(Ordering::Relaxed) {
                        pad.keys.remove(&code);
                    }
                }
                InputStatus::Handled
            } else {
                InputStatus::Unhandled
            }
        }
        _ => InputStatus::Unhandled,
    }
}

/// set once the d-pad has come as keys, after which the hat's axes no
/// longer let go of keys the d-pad holds.
static HATS_AS_KEYS: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);

/// Android {@code KeyEvent} keyCode integers used by QuickButton / PadPanel.
fn keycode_raw(key: Keycode) -> i32 {
    // IntoPrimitive: Keycode has a catch-all variant, so `as u32` is rejected.
    let code: u32 = key.into();
    code as i32
}

/// an Android key as the R36S numbers it, which the frontend goes by.
fn button(key: Keycode) -> Option<u16> {
    let code = match key {
        Keycode::ButtonA => A,
        Keycode::ButtonB => B,
        Keycode::ButtonX => X,
        Keycode::ButtonY => Y,
        Keycode::ButtonL1 => L1,
        Keycode::ButtonR1 => R1,
        Keycode::ButtonL2 => L2,
        Keycode::ButtonR2 => R2,
        Keycode::ButtonThumbl => L3,
        Keycode::ButtonThumbr => R3,
        Keycode::ButtonSelect => SELECT,
        Keycode::ButtonStart => START,
        // Back too, which a phone has in place of FN
        Keycode::ButtonMode | Keycode::Menu | Keycode::Back => FN,
        Keycode::DpadUp | Keycode::DpadDown | Keycode::DpadLeft | Keycode::DpadRight => {
            HATS_AS_KEYS.store(true, Ordering::Relaxed);
            match key {
                Keycode::DpadUp => UP,
                Keycode::DpadDown => DOWN,
                Keycode::DpadLeft => LEFT,
                _ => RIGHT,
            }
        }
        _ => return None,
    };
    Some(code)
}

/// a place in the window in the layout's size, which the renderer scales to
/// fit the window and centres.
fn to_layout(x: f32, y: f32, (width, height): (i32, i32)) -> (f32, f32) {
    let (layout_width, layout_height) = zakuro_gpu::layout_size();
    let scale = (width as f32 / layout_width as f32).min(height as f32 / layout_height as f32);
    let left = (width as f32 - layout_width as f32 * scale) / 2.0;
    let top = (height as f32 - layout_height as f32 * scale) / 2.0;
    ((x - left) / scale, (y - top) / scale)
}

/// the second display's window, acquired from its surface, null for none.
static SECOND: AtomicPtr<c_void> = AtomicPtr::new(std::ptr::null_mut());

/// the activity and its VM, for finishing it from the game's thread.
static ACTIVITY: AtomicPtr<c_void> = AtomicPtr::new(std::ptr::null_mut());
static VM: AtomicPtr<c_void> = AtomicPtr::new(std::ptr::null_mut());

/// Game's lock that lets Wi-Fi broadcasts in, held while local wireless is on.
fn wireless(on: bool) {
    let (vm, activity) = (VM.load(Ordering::Relaxed), ACTIVITY.load(Ordering::Relaxed));
    if vm.is_null() || activity.is_null() {
        return;
    }
    // SAFETY: the VM and activity android_main was given, which live as long
    // as the app
    let Ok(vm) = (unsafe { JavaVM::from_raw(vm.cast()) }) else { return };
    let Ok(mut env) = vm.attach_current_thread_permanently() else { return };
    let activity = unsafe { JObject::from_raw(activity.cast()) };
    if env.call_method(&activity, "wireless", "(Z)V", &[JValue::Bool(on.into())]).is_err()
        || env.exception_check().unwrap_or(false)
    {
        let _ = env.exception_clear();
        log::warn!("wireless: no lock for broadcasts");
    }
}

/// finishes the activity with the game's exit code: 3 has the launcher start
/// the game again.
fn finish(code: i32) {
    let (vm, activity) = (VM.load(Ordering::Relaxed), ACTIVITY.load(Ordering::Relaxed));
    if vm.is_null() || activity.is_null() {
        return;
    }
    // SAFETY: the VM and activity android_main was given, which live as long
    // as the app
    let Ok(vm) = (unsafe { JavaVM::from_raw(vm.cast()) }) else { return };
    let Ok(mut env) = vm.attach_current_thread_permanently() else { return };
    let activity = unsafe { JObject::from_raw(activity.cast()) };
    let _ = env.call_method(&activity, "finishWith", "(I)V", &[JValue::Int(code)]);
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
}

/// the intent's "game" extra, the folder of the game to play.
fn game_extra(app: &AndroidApp) -> Result<Option<String>, String> {
    activity_extra(app, "game")
}

fn activity_extra(app: &AndroidApp, key: &str) -> Result<Option<String>, String> {
    // SAFETY: the activity's VM and activity, which live as long as the app
    let (vm, activity) = unsafe { (JavaVM::from_raw(app.vm_as_ptr().cast()).map_err(|e| e.to_string())?, JObject::from_raw(app.activity_as_ptr().cast())) };
    let mut env = vm.attach_current_thread_permanently().map_err(|e| e.to_string())?;
    let extra = (|| -> jni::errors::Result<Option<String>> {
        let intent = env.call_method(&activity, "getIntent", "()Landroid/content/Intent;", &[])?.l()?;
        let key = env.new_string(key)?;
        let value = env.call_method(&intent, "getStringExtra", "(Ljava/lang/String;)Ljava/lang/String;", &[JValue::Object(&key)])?.l()?;
        if value.is_null() {
            return Ok(None);
        }
        Ok(Some(env.get_string(&value.into())?.into()))
    })();
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_describe();
        let _ = env.exception_clear();
    }
    extra.map_err(|e| e.to_string())
}

fn android_stats_ui() -> Result<bool, String> {
    let vm_ptr = VM.load(Ordering::Relaxed);
    let activity_ptr = ACTIVITY.load(Ordering::Relaxed);
    if vm_ptr.is_null() || activity_ptr.is_null() {
        return Err("the game screen is not available".into());
    }
    // SAFETY: android_main stored the VM and activity for the activity lifetime.
    let vm = unsafe { JavaVM::from_raw(vm_ptr.cast()).map_err(|error| error.to_string())? };
    let activity = unsafe { JObject::from_raw(activity_ptr.cast()) };
    let mut env = vm.attach_current_thread_permanently().map_err(|error| error.to_string())?;
    let result = (|| -> jni::errors::Result<bool> {
        env.call_method(&activity, "presentPerformanceMonitor", "()Z", &[])?
            .z()
    })();
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_describe();
        let _ = env.exception_clear();
        return Err("the Android performance monitor failed".into());
    }
    result.map_err(|error| error.to_string())
}

fn android_pause_ui() -> Result<String, String> {
    let vm_ptr = VM.load(Ordering::Relaxed);
    let activity_ptr = ACTIVITY.load(Ordering::Relaxed);
    if vm_ptr.is_null() || activity_ptr.is_null() {
        return Err("the game screen is not available".into());
    }
    // SAFETY: android_main stored the VM and activity for the activity lifetime.
    let vm = unsafe { JavaVM::from_raw(vm_ptr.cast()).map_err(|error| error.to_string())? };
    let activity = unsafe { JObject::from_raw(activity_ptr.cast()) };
    let mut env = vm.attach_current_thread_permanently().map_err(|error| error.to_string())?;
    let result = (|| -> jni::errors::Result<String> {
        let value = env.call_method(&activity, "presentPauseMenu", "()Ljava/lang/String;", &[])?
            .l()?;
        if value.is_null() {
            return Ok("resume".into());
        }
        Ok(env.get_string(&value.into())?.into())
    })();
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_describe();
        let _ = env.exception_clear();
        return Err("the Android pause menu failed".into());
    }
    result.map_err(|error| error.to_string())
}

fn android_text_input(
    hint: &str,
    initial: &str,
    max_length: usize,
    buttons: &[String],
    password: bool,
    numeric: bool,
    warning: Option<&str>,
) -> Result<Option<(String, usize)>, String> {
    let vm_ptr = VM.load(Ordering::Relaxed);
    let activity_ptr = ACTIVITY.load(Ordering::Relaxed);
    if vm_ptr.is_null() || activity_ptr.is_null() {
        return Err("the game screen is not available".into());
    }
    // SAFETY: android_main stored the VM and activity, which live for the activity's lifetime.
    let vm = unsafe { JavaVM::from_raw(vm_ptr.cast()).map_err(|error| error.to_string())? };
    let activity = unsafe { JObject::from_raw(activity_ptr.cast()) };
    let mut env = vm.attach_current_thread_permanently().map_err(|error| error.to_string())?;
    let result = (|| -> jni::errors::Result<Option<(String, usize)>> {
        let hint = env.new_string(hint)?;
        let initial = env.new_string(initial)?;
        let warning = env.new_string(warning.unwrap_or(""))?;
        let button_array = env.new_object_array(buttons.len() as i32, "java/lang/String", JObject::null())?;
        for (index, button) in buttons.iter().enumerate() {
            let value = env.new_string(button)?;
            env.set_object_array_element(&button_array, index as i32, &value)?;
        }
        let button_array = JObject::from(button_array);
        let bundle = env.call_method(
            &activity,
            "requestTextInput",
            "(Ljava/lang/String;Ljava/lang/String;I[Ljava/lang/String;ZZLjava/lang/String;)Landroid/os/Bundle;",
            &[
                JValue::Object(&hint),
                JValue::Object(&initial),
                JValue::Int(max_length.min(i32::MAX as usize) as i32),
                JValue::Object(&button_array),
                JValue::Bool(password as u8),
                JValue::Bool(numeric as u8),
                JValue::Object(&warning),
            ],
        )?
        .l()?;
        if bundle.is_null() {
            return Ok(None);
        }
        let cancelled_key = env.new_string("cancelled")?;
        let cancelled = env.call_method(
            &bundle,
            "getBoolean",
            "(Ljava/lang/String;)Z",
            &[JValue::Object(&cancelled_key)],
        )?.z()?;
        if cancelled {
            return Ok(None);
        }
        let text_key = env.new_string("text")?;
        let text_object = env.call_method(
            &bundle,
            "getString",
            "(Ljava/lang/String;)Ljava/lang/String;",
            &[JValue::Object(&text_key)],
        )?.l()?;
        let button_key = env.new_string("button")?;
        let button = env.call_method(
            &bundle,
            "getInt",
            "(Ljava/lang/String;)I",
            &[JValue::Object(&button_key)],
        )?.i()?;
        if text_object.is_null() || button < 0 {
            return Ok(None);
        }
        let text: String = env.get_string(&JString::from(text_object))?.into();
        Ok(Some((text, button as usize)))
    })();
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_describe();
        let _ = env.exception_clear();
        return Err("the Android text-entry dialog failed".into());
    }
    result.map_err(|error| error.to_string())
}

/// registers SecondScreen's native methods and has it show the second
/// screen, false when there is no second display.
fn show_second_screen(app: &AndroidApp) -> Result<bool, String> {
    // SAFETY: the activity's VM and activity, which live as long as the app
    let (vm, activity) = unsafe { (JavaVM::from_raw(app.vm_as_ptr().cast()).map_err(|e| e.to_string())?, JObject::from_raw(app.activity_as_ptr().cast())) };
    let mut env = vm.attach_current_thread_permanently().map_err(|e| e.to_string())?;
    let found = (|| -> jni::errors::Result<bool> {
        // the app's own classes come from the activity's class loader, not the
        // one a thread attached from native code has
        let loader = env.call_method(&activity, "getClassLoader", "()Ljava/lang/ClassLoader;", &[])?.l()?;
        let name = env.new_string("com.micheleyin.apricotnative.SecondScreen")?;
        let class: JClass = env.call_method(&loader, "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;", &[JValue::Object(&name)])?.l()?.into();
        let methods = [
            NativeMethod { name: "surfaceReady".into(), sig: "(Landroid/view/Surface;)V".into(), fn_ptr: surface_ready as *mut c_void },
            NativeMethod { name: "surfaceGone".into(), sig: "()V".into(), fn_ptr: surface_gone as *mut c_void },
            NativeMethod { name: "touched".into(), sig: "(ZFFII)V".into(), fn_ptr: touched as *mut c_void },
        ];
        env.register_native_methods(&class, &methods)?;
        env.call_static_method(&class, "show", "(Landroid/app/Activity;)Z", &[JValue::Object(&activity)])?.z()
    })();
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_describe();
        let _ = env.exception_clear();
    }
    found.map_err(|e| e.to_string())
}

/// SecondScreen's surface, new or changed: its window goes to the renderer.
extern "system" fn surface_ready(env: JNIEnv, _class: JClass, surface: JObject) {
    // SAFETY: the surface the SurfaceView's holder gives, valid in this call;
    // the window comes acquired, and is released once the renderer let it go
    let window = unsafe { android_activity::ndk_sys::ANativeWindow_fromSurface(env.get_raw().cast(), surface.as_raw().cast()) };
    if window.is_null() {
        return;
    }
    let old = SECOND.swap(window.cast(), Ordering::AcqRel);
    if old == window.cast() {
        // the same window again, a size or format change the renderer finds itself
        // SAFETY: the reference fromSurface added
        unsafe { android_activity::ndk_sys::ANativeWindow_release(window) };
        return;
    }
    if !old.is_null() {
        zakuro_gpu::set_second_window(std::ptr::null_mut());
        // SAFETY: the window acquired for it before, which the renderer let go
        unsafe { android_activity::ndk_sys::ANativeWindow_release(old.cast()) };
    }
    zakuro_gpu::set_second_window(window.cast());
}

/// SecondScreen's surface going away: the renderer lets go of it first.
extern "system" fn surface_gone(_env: JNIEnv, _class: JClass) {
    let old = SECOND.swap(std::ptr::null_mut(), Ordering::AcqRel);
    zakuro_gpu::set_second_window(std::ptr::null_mut());
    if !old.is_null() {
        // SAFETY: as in surface_ready
        unsafe { android_activity::ndk_sys::ANativeWindow_release(old.cast()) };
    }
    input::share().lock().unwrap().second_touch = None;
}

/// a finger on SecondScreen's view, at x and y of its width and height,
/// across and down the screen it shows, fitted into the view as the renderer
/// fits it.
extern "system" fn touched(_env: JNIEnv, _class: JClass, pressed: jboolean, x: jfloat, y: jfloat, width: jint, height: jint) {
    let (width, height) = (width.max(1) as f32, height.max(1) as f32);
    let scale = (width / 320.0).min(height / 240.0);
    let (left, top) = ((width - 320.0 * scale) / 2.0, (height - 240.0 * scale) / 2.0);
    let at = ((x - left) / (320.0 * scale), (y - top) / (240.0 * scale));
    input::share().lock().unwrap().second_touch = (pressed == JNI_TRUE).then_some(at);
}

/// the display's quarter turns from the device's natural orientation, which
/// its sensors' axes keep to, and whether the window is upright.
static ROTATION: AtomicU8 = AtomicU8::new(0);
static PORTRAIT: AtomicBool = AtomicBool::new(false);
static MOTION_ENABLED: AtomicBool = AtomicBool::new(true);
static MOTION_STOP: AtomicBool = AtomicBool::new(false);
static MOTION_SOURCE: AtomicU8 = AtomicU8::new(0);

#[derive(Clone, Copy)]
struct MotionSample {
    acceleration: [f32; 3],
    rotation: [f32; 3],
    updated: Instant,
}

#[derive(Default)]
struct MotionSamples {
    phone: Option<MotionSample>,
    controller: Option<(i32, MotionSample)>,
}

static MOTION_SAMPLES: OnceLock<Mutex<MotionSamples>> = OnceLock::new();
static MOTION_PAD: OnceLock<Arc<Mutex<Pad>>> = OnceLock::new();

fn motion_samples() -> &'static Mutex<MotionSamples> {
    MOTION_SAMPLES.get_or_init(|| Mutex::new(MotionSamples::default()))
}

fn publish_motion(pad: &Mutex<Pad>) {
    if !MOTION_ENABLED.load(Ordering::Relaxed) {
        pad.lock().unwrap().motion = None;
        return;
    }
    let now = Instant::now();
    let samples = match motion_samples().lock() {
        Ok(samples) => samples,
        Err(error) => {
            log::error!("Could not read Android motion samples: {error}");
            return;
        }
    };
    let fresh = |sample: MotionSample| {
        (now.duration_since(sample.updated) <= Duration::from_millis(500)).then_some(sample)
    };
    let controller = samples.controller.and_then(|(_, sample)| fresh(sample));
    let phone = samples.phone.and_then(fresh);
    let (preferred, fallback) = if MOTION_SOURCE.load(Ordering::Relaxed) == 1 {
        (phone, controller)
    } else {
        (controller, phone)
    };
    let sample = preferred.or(fallback);
    drop(samples);
    pad.lock().unwrap().motion = sample.map(|sample| {
        (sample.acceleration, sample.rotation)
    });
}

#[derive(Default)]
struct HostMedia {
    frames: [Option<pocket_native::HostCameraFrame>; 2],
    samples: VecDeque<f32>,
}

static HOST_MEDIA: OnceLock<Mutex<HostMedia>> = OnceLock::new();

fn host_media() -> &'static Mutex<HostMedia> {
    HOST_MEDIA.get_or_init(|| Mutex::new(HostMedia::default()))
}

enum HostNfcUpdate {
    Set(Vec<u8>),
    Remove,
}

static HOST_NFC_UPDATE: OnceLock<Mutex<Option<HostNfcUpdate>>> = OnceLock::new();

fn host_nfc_update() -> &'static Mutex<Option<HostNfcUpdate>> {
    HOST_NFC_UPDATE.get_or_init(|| Mutex::new(None))
}

struct AndroidNfc;

impl pocket_native::HostNfc for AndroidNfc {
    fn take_tag_update(&mut self) -> Option<Option<Vec<u8>>> {
        match host_nfc_update().lock() {
            Ok(mut update) => match update.take() {
                Some(HostNfcUpdate::Set(bytes)) => Some(Some(bytes)),
                Some(HostNfcUpdate::Remove) => Some(None),
                None => None,
            },
            Err(error) => {
                log::error!("Android NFC update queue is unavailable: {error}");
                None
            }
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeLoadAmiibo(
    env: JNIEnv,
    _class: JClass,
    bytes: jbyteArray,
) -> jboolean {
    let Ok(bytes) = env.convert_byte_array(unsafe { &JByteArray::from_raw(bytes) }) else {
        log::warn!("could not read Amiibo bytes from Android");
        return 0;
    };
    if !pocket_native::validate_amiibo_file(&bytes) {
        log::warn!("Android supplied invalid or unsupported Amiibo identity data");
        return 0;
    }
    match host_nfc_update().lock() {
        Ok(mut update) => {
            *update = Some(HostNfcUpdate::Set(bytes));
            1
        }
        Err(error) => {
            log::error!("Android NFC update queue is unavailable: {error}");
            0
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeRemoveAmiibo(
    _env: JNIEnv,
    _class: JClass,
) {
    match host_nfc_update().lock() {
        Ok(mut update) => *update = Some(HostNfcUpdate::Remove),
        Err(error) => log::error!("Android NFC update queue is unavailable: {error}"),
    }
}

struct AndroidCamera;

impl pocket_native::HostCamera for AndroidCamera {
    fn capturing(&mut self, port: usize, on: bool) {
        if (0..2).contains(&port) {
            match host_media().lock() {
                Ok(mut media) => media.frames[port] = None,
                Err(error) => log::error!("Android camera frame store is unavailable: {error}"),
            }
            call_media_method("setCameraCapture", "(IZ)V", &[JValue::Int(port as i32), JValue::Bool(on as u8)]);
        }
    }

    fn frame(&mut self, port: usize) -> Option<pocket_native::HostCameraFrame> {
        match host_media().lock() {
            Ok(media) => media.frames.get(port)?.clone(),
            Err(error) => {
                log::error!("Android camera frame store is unavailable: {error}");
                None
            }
        }
    }
}

struct AndroidMicrophone {
    phase: f64,
}

impl pocket_native::HostMicrophone for AndroidMicrophone {
    fn sampling(&mut self, on: bool) {
        if !on {
            if let Ok(mut media) = host_media().lock() {
                media.samples.clear();
            }
            self.phase = 0.0;
        }
        call_media_method("setMicrophoneCapture", "(Z)V", &[JValue::Bool(on as u8)]);
    }

    fn read(&mut self, rate: f64, out: &mut [f32]) {
        let mut media = match host_media().lock() {
            Ok(media) => media,
            Err(error) => {
                log::error!("Android microphone sample queue is unavailable: {error}");
                out.fill(0.0);
                return;
            }
        };
        out.fill(0.0);
        let step = (48_000.0 / rate.max(1.0)).max(1.0);
        for sample in out.iter_mut() {
            let first = self.phase.floor() as usize;
            if first + 1 >= media.samples.len() {
                *sample = 0.0;
                media.samples.clear();
                self.phase = 0.0;
                break;
            }
            let fraction = (self.phase - first as f64) as f32;
            let a = media.samples[first];
            let b = media.samples[first + 1];
            *sample = a + (b - a) * fraction;
            self.phase += step;
        }
        let consumed = (self.phase.floor() as usize).min(media.samples.len());
        media.samples.drain(..consumed);
        self.phase -= consumed as f64;
    }
}

fn call_media_method(name: &str, signature: &str, args: &[JValue<'_, '_>]) {
    let vm_ptr = VM.load(Ordering::Relaxed);
    let activity_ptr = ACTIVITY.load(Ordering::Relaxed);
    if vm_ptr.is_null() || activity_ptr.is_null() {
        log::warn!("cannot call Android media method {name}: game activity is unavailable");
        return;
    }
    // SAFETY: android_main stores the VM and activity for the activity lifetime.
    let Ok(vm) = (unsafe { JavaVM::from_raw(vm_ptr.cast()) }) else {
        log::error!("could not attach to Android VM for {name}");
        return;
    };
    let Ok(mut env) = vm.attach_current_thread_permanently() else {
        log::error!("could not attach thread to Android VM for {name}");
        return;
    };
    let activity = unsafe { JObject::from_raw(activity_ptr.cast()) };
    if let Err(error) = env.call_method(&activity, name, signature, args) {
        log::error!("Android media method {name} failed: {error}");
    }
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_describe();
        let _ = env.exception_clear();
    }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeCameraFrame(
    mut env: JNIEnv,
    _class: JClass,
    port: jint,
    width: jint,
    height: jint,
    bytes: jbyteArray,
) {
    let (Ok(port), Ok(width), Ok(height)) = (usize::try_from(port), u32::try_from(width), u32::try_from(height)) else {
        log::warn!("Android camera frame has negative dimensions or port");
        return;
    };
    if port >= 2 || width == 0 || height == 0 || width > 1920 || height > 1080 {
        log::warn!("Android camera frame has invalid dimensions or port");
        return;
    }
    let Ok(bytes) = env.convert_byte_array(unsafe { &JByteArray::from_raw(bytes) }) else {
        log::warn!("could not read Android camera frame");
        return;
    };
    let expected = (width as usize).checked_mul(height as usize).and_then(|pixels| pixels.checked_mul(3));
    if !expected.is_some_and(|expected| bytes.len() >= expected) {
        log::warn!("Android camera frame has an invalid RGB buffer");
        return;
    }
    match host_media().lock() {
        Ok(mut media) => {
            media.frames[port] = Some(pocket_native::HostCameraFrame { width, height, rgb: bytes });
        }
        Err(error) => log::error!("Android camera frame store is unavailable: {error}"),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeCameraUnavailable(
    _env: JNIEnv,
    _class: JClass,
    port: jint,
) {
    if let Ok(port) = usize::try_from(port) {
        if port < 2 {
            match host_media().lock() {
                Ok(mut media) => media.frames[port] = None,
                Err(error) => log::error!("Android camera frame store is unavailable: {error}"),
            }
        } else {
            log::warn!("Android camera unavailable callback has invalid port {port}");
        }
    } else {
        log::warn!("Android camera unavailable callback has negative port");
    }
}

#[no_mangle]
pub extern "system" fn Java_com_micheleyin_apricotnative_Game_nativeMicrophoneSamples(
    mut env: JNIEnv,
    _class: JClass,
    samples: JFloatArray,
) {
    let Ok(length) = env.get_array_length(&samples) else {
        log::warn!("could not read Android microphone sample count");
        return;
    };
    let mut values = vec![0.0; length as usize];
    if let Err(error) = env.get_float_array_region(&samples, 0, &mut values) {
        log::warn!("could not read Android microphone samples: {error}");
        return;
    }
    match host_media().lock() {
        Ok(mut media) => {
            media.samples.extend(values.into_iter().map(|sample| sample.clamp(-1.0, 1.0)));
            while media.samples.len() > 96_000 {
                media.samples.pop_front();
            }
        }
        Err(error) => log::error!("Android microphone sample queue is unavailable: {error}"),
    }
}

/// the display's mode set to refresh so many times a second, 0 for the one
/// the system picks, where a window's frame rate alone leaves it at 60.
fn refresh_at(rate: f32) {
    let (vm, activity) = (VM.load(Ordering::Relaxed), ACTIVITY.load(Ordering::Relaxed));
    if vm.is_null() || activity.is_null() {
        return;
    }
    // SAFETY: the VM and activity android_main was given, which live as long
    // as the app
    let Ok(vm) = (unsafe { JavaVM::from_raw(vm.cast()) }) else { return };
    let Ok(mut env) = vm.attach_current_thread_permanently() else { return };
    let activity = unsafe { JObject::from_raw(activity.cast()) };
    let _ = env.call_method(&activity, "refreshAt", "(F)V", &[JValue::Float(rate)]);
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
}

/// the highest refresh rate the display has at its resolution, 0 when not
/// known: a 120 Hz phone's, which goes there when asked.
fn display_refresh(app: &AndroidApp) -> f32 {
    // SAFETY: the activity's VM and activity, which live as long as the app
    let Ok(vm) = (unsafe { JavaVM::from_raw(app.vm_as_ptr().cast()) }) else { return 0.0 };
    let activity = unsafe { JObject::from_raw(app.activity_as_ptr().cast()) };
    let Ok(mut env) = vm.attach_current_thread_permanently() else { return 0.0 };
    let rate = (|| -> jni::errors::Result<f32> {
        let manager = env.call_method(&activity, "getWindowManager", "()Landroid/view/WindowManager;", &[])?.l()?;
        let display = env.call_method(&manager, "getDefaultDisplay", "()Landroid/view/Display;", &[])?.l()?;
        let mode = env.call_method(&display, "getMode", "()Landroid/view/Display$Mode;", &[])?.l()?;
        let size = |env: &mut JNIEnv, mode: &JObject| -> jni::errors::Result<(i32, i32)> {
            Ok((env.call_method(mode, "getPhysicalWidth", "()I", &[])?.i()?, env.call_method(mode, "getPhysicalHeight", "()I", &[])?.i()?))
        };
        let current = size(&mut env, &mode)?;
        let mut most = env.call_method(&mode, "getRefreshRate", "()F", &[])?.f()?;
        let modes = jni::objects::JObjectArray::from(env.call_method(&display, "getSupportedModes", "()[Landroid/view/Display$Mode;", &[])?.l()?);
        for index in 0..env.get_array_length(&modes)? {
            let other = env.get_object_array_element(&modes, index)?;
            if size(&mut env, &other)? == current {
                most = most.max(env.call_method(&other, "getRefreshRate", "()F", &[])?.f()?);
            }
        }
        Ok(most)
    })();
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
    rate.unwrap_or(0.0)
}

// in libnativewindow, which an app has to name: libandroid doesn't carry it
// in the app's namespace, and nothing loaded without it
#[link(name = "nativewindow")]
unsafe extern "C" {
    fn ANativeWindow_setFrameRate(window: *mut android_activity::ndk_sys::ANativeWindow, frame_rate: f32, compatibility: i8) -> i32;
}

/// the display's rotation, Display.getRotation, 0 when it cannot be asked.
fn display_rotation(app: &AndroidApp) -> u8 {
    // SAFETY: the activity's VM and activity, which live as long as the app
    let Ok(vm) = (unsafe { JavaVM::from_raw(app.vm_as_ptr().cast()) }) else { return 0 };
    let activity = unsafe { JObject::from_raw(app.activity_as_ptr().cast()) };
    let Ok(mut env) = vm.attach_current_thread_permanently() else { return 0 };
    let rotation = (|| -> jni::errors::Result<i32> {
        let manager = env.call_method(&activity, "getWindowManager", "()Landroid/view/WindowManager;", &[])?.l()?;
        let display = env.call_method(&manager, "getDefaultDisplay", "()Landroid/view/Display;", &[])?.l()?;
        env.call_method(&display, "getRotation", "()I", &[])?.i()
    })();
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
    rotation.unwrap_or(0) as u8
}

/// the device's accelerometer and gyroscope into the pad, on the 3DS's axes.
fn read_motion(pad: &std::sync::Mutex<Pad>) {
    use android_activity::ndk_sys as sys;
    // SAFETY: the NDK's sensor calls on a looper of this thread's own, the
    // queue read into an event that outlives each call
    unsafe {
        #[allow(deprecated)]
        let manager = sys::ASensorManager_getInstance();
        let looper = sys::ALooper_prepare(sys::ALOOPER_PREPARE_ALLOW_NON_CALLBACKS as i32);
        if manager.is_null() || looper.is_null() {
            return;
        }
        let queue = sys::ASensorManager_createEventQueue(manager, looper, 0, None, std::ptr::null_mut());
        if queue.is_null() {
            return;
        }
        let mut sensors = Vec::new();
        for kind in [sys::ASENSOR_TYPE_ACCELEROMETER, sys::ASENSOR_TYPE_GYROSCOPE] {
            let sensor = sys::ASensorManager_getDefaultSensor(manager, kind as i32);
            if !sensor.is_null() {
                sensors.push(sensor);
            }
        }
        log::info!("motion sensors: {} of the accelerometer and gyroscope", sensors.len());
        if sensors.is_empty() {
            sys::ASensorManager_destroyEventQueue(manager, queue);
            return;
        }
        let (mut acceleration, mut rotation) = ([0.0, -1.0, 0.0], [0.0; 3]);
        let (mut enabled, mut have_acceleration, mut have_rotation) = (false, false, false);
        let mut event: sys::ASensorEvent = std::mem::zeroed();
        while !MOTION_STOP.load(Ordering::Relaxed) {
            let should_enable = MOTION_ENABLED.load(Ordering::Relaxed);
            if should_enable != enabled {
                for sensor in &sensors {
                    if should_enable {
                        let period = sys::ASensor_getMinDelay(*sensor).max(10_000);
                        if sys::ASensorEventQueue_registerSensor(queue, *sensor, period, 0) < 0 {
                            log::warn!("could not enable an Android motion sensor");
                            continue;
                        }
                    } else {
                        let _ = sys::ASensorEventQueue_disableSensor(queue, *sensor);
                    }
                }
                enabled = should_enable;
                if !enabled {
                    have_acceleration = false;
                    have_rotation = false;
                    if let Ok(mut samples) = motion_samples().lock() {
                        samples.phone = None;
                        samples.controller = None;
                    }
                    pad.lock().unwrap().motion = None;
                }
            }
            sys::ALooper_pollOnce(100, std::ptr::null_mut(), std::ptr::null_mut(), std::ptr::null_mut());
            if !enabled {
                continue;
            }
            let (turned, portrait) = (ROTATION.load(Ordering::Relaxed), PORTRAIT.load(Ordering::Relaxed));
            let mut phone_updated = false;
            while sys::ASensorEventQueue_getEvents(queue, &mut event, 1) > 0 {
                let [x, y, z, ..] = event.__bindgen_anon_1.__bindgen_anon_1.data;
                let axes = input::to_3ds([x, y, z], turned, portrait);
                if event.type_ == sys::ASENSOR_TYPE_ACCELEROMETER as i32 {
                    // m/s² to g, the reaction to gravity the other way round
                    acceleration = axes.map(|c| c / -sys::ASENSOR_STANDARD_GRAVITY as f32);
                    have_acceleration = true;
                } else if event.type_ == sys::ASENSOR_TYPE_GYROSCOPE as i32 {
                    rotation = axes.map(f32::to_degrees);
                    have_rotation = true;
                }
                phone_updated = true;
            }
            if phone_updated && (have_acceleration || have_rotation) {
                let acceleration = if have_acceleration { acceleration } else { [0.0, -1.0, 0.0] };
                let rotation = if have_rotation { rotation } else { [0.0; 3] };
                match motion_samples().lock() {
                    Ok(mut samples) => {
                        samples.phone = Some(MotionSample {
                            acceleration,
                            rotation,
                            updated: Instant::now(),
                        });
                    }
                    Err(error) => log::error!("Could not store phone motion: {error}"),
                }
            }
            publish_motion(pad);
        }
        for sensor in sensors {
            let _ = sys::ASensorEventQueue_disableSensor(queue, sensor);
        }
        sys::ASensorManager_destroyEventQueue(manager, queue);
    }
}
