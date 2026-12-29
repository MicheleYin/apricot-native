//! what the menu sets: the screens, performance and controls for every game,
//! in the configuration directory, and each game's own options, in its data
//! directory.

use std::collections::{BTreeMap, BTreeSet};
use std::path::{Path, PathBuf};

use serde::{Deserialize, Serialize};

#[path = "../../recompiler/src/phone.rs"]
#[allow(dead_code)]
mod phone;

/// a device with power to spare, a PC's processor or an A78's or newer
/// with 6.5 GB or more: fewer speed hacks, twice the resolution and up to
/// 60 pictures a second by default. ZAKURO_STRONG=0 or 1 says instead.
pub fn strong() -> bool {
    static STRONG: std::sync::OnceLock<bool> = std::sync::OnceLock::new();
    *STRONG.get_or_init(|| match std::env::var("ZAKURO_STRONG").as_deref() {
        Ok("1") => true,
        Ok("0") => false,
        _ => {
            let read = |path| std::fs::read_to_string(path).unwrap_or_default();
            let (cpuinfo, meminfo) = (read("/proc/cpuinfo"), read("/proc/meminfo"));
            let kib = meminfo.lines().find_map(|line| line.strip_prefix("MemTotal:")?.split_whitespace().next()?.parse::<u64>().ok()).unwrap_or(0);
            let strong = if cpuinfo.contains("vendor_id") { kib >= 6_815_744 } else { phone::judge(&cpuinfo, &meminfo).tier == phone::Tier::Fine };
            log::info!("{} device, its defaults", if strong { "a strong" } else { "a small" });
            strong
        }
    })
}

/// whether every core is an A35 or A53, too slow for 60 pictures a second.
fn small_cores(cpuinfo: &str) -> bool {
    let mut parts = cpuinfo.lines().filter_map(|line| line.strip_prefix("CPU part")?.split_once("0x")).map(|(_, part)| part.trim()).peekable();
    parts.peek().is_some() && parts.all(|part| matches!(part, "d03" | "d04"))
}

fn default_cap() -> u32 {
    static CAP: std::sync::OnceLock<u32> = std::sync::OnceLock::new();
    *CAP.get_or_init(|| if !strong() && small_cores(&std::fs::read_to_string("/proc/cpuinfo").unwrap_or_default()) { 30 } else { 60 })
}

/// Frame caps the menus offer (Peanuts pace list plus 15). Caps above 60
/// apply only when the display refreshes that fast.
pub const FRAME_CAPS: &[u32] = &[15, 20, 30, 40, 45, 60, 90, 120, UNLIMITED];
/// a frame cap or fast forward with no limit, kept as a number above any
/// display's rate.
pub const UNLIMITED: u32 = 1000;
pub const FAST_FORWARD: &[u32] = &[2, 3, 4, UNLIMITED];
pub const GYRO_SENSITIVITY_PERCENT: &[u16] = &[50, 75, 100, 125, 150, 200];
pub const SMALL_SIZES: &[u32] = &[25, 35, 50, 75];
pub const SMALL_SOLIDS: &[u32] = &[25, 50, 75, 100];

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Layout {
    BigTop,
    TopOnly,
    SideBySide,
    Original,
    BigBeside,
    /// the small screen over a corner of the big one.
    Overlay,
    /// the big screen with both small beside it.
    Hybrid,
    /// as the player placed them.
    Custom,
}

/// the corner of the big screen the small one is over.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum Corner {
    TopRight,
    TopLeft,
    #[default]
    BottomRight,
    BottomLeft,
}

impl Corner {
    pub const ALL: [Corner; 4] = [Corner::TopRight, Corner::TopLeft, Corner::BottomRight, Corner::BottomLeft];

    pub fn as_str(self) -> &'static str {
        match self {
            Corner::TopRight => "TopRight",
            Corner::TopLeft => "TopLeft",
            Corner::BottomRight => "BottomRight",
            Corner::BottomLeft => "BottomLeft",
        }
    }

    pub fn parse(value: &str) -> Option<Self> {
        match value {
            "TopRight" => Some(Corner::TopRight),
            "TopLeft" => Some(Corner::TopLeft),
            "BottomRight" => Some(Corner::BottomRight),
            "BottomLeft" => Some(Corner::BottomLeft),
            _ => None,
        }
    }
}

/// where the player put a screen: its middle in parts of the display, its
/// size in parts of the biggest that fits, and how solid it is in percent.
#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
#[serde(from = "[f32; 4]", into = "[f32; 4]")]
pub struct Spot {
    pub x: f32,
    pub y: f32,
    pub size: f32,
    pub solid: u32,
}

impl From<[f32; 4]> for Spot {
    fn from([x, y, size, solid]: [f32; 4]) -> Spot {
        Spot { x, y, size, solid: solid as u32 }
    }
}

impl From<Spot> for [f32; 4] {
    fn from(spot: Spot) -> [f32; 4] {
        [spot.x, spot.y, spot.size, spot.solid as f32]
    }
}

/// what draws the games, from the next start: OpenGL ES, or Vulkan where
/// the build has it.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Renderer {
    #[default]
    Gles,
    Vulkan,
}

/// widescreen on, off, or on where the display is wider than 5:3.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum Widescreen {
    #[default]
    Auto,
    On,
    Off,
}

pub const HUD_ITEM_FPS: u16 = 1 << 0;
pub const HUD_ITEM_PACE: u16 = 1 << 1;
pub const HUD_ITEM_GRAPH: u16 = 1 << 2;
pub const HUD_ITEM_FRAME_TIME: u16 = 1 << 3;
pub const HUD_ITEM_ONE_PERCENT_LOW: u16 = 1 << 4;
pub const HUD_ITEM_SOC_TEMP: u16 = 1 << 5;
pub const HUD_ITEM_BATTERY: u16 = 1 << 6;
pub const HUD_ITEM_POWER: u16 = 1 << 7;
pub const HUD_ITEM_TIME_LEFT: u16 = 1 << 8;
pub const HUD_ITEM_CLOCK: u16 = 1 << 9;
pub const HUD_ITEMS_MINIMAL: u16 = HUD_ITEM_FPS | HUD_ITEM_GRAPH;
pub const HUD_ITEMS_NORMAL: u16 = HUD_ITEMS_MINIMAL
    | HUD_ITEM_PACE
    | HUD_ITEM_ONE_PERCENT_LOW
    | HUD_ITEM_SOC_TEMP
    | HUD_ITEM_BATTERY
    | HUD_ITEM_POWER
    | HUD_ITEM_TIME_LEFT;
pub const HUD_ITEMS_FULL: u16 = (1 << 10) - 1;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PerformanceHudMode {
    Off,
    Minimal,
    Normal,
    Full,
    Custom,
}

impl PerformanceHudMode {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Off => "off",
            Self::Minimal => "minimal",
            Self::Normal => "normal",
            Self::Full => "full",
            Self::Custom => "custom",
        }
    }

    pub fn parse(value: &str) -> Option<Self> {
        match value {
            "off" => Some(Self::Off),
            "minimal" => Some(Self::Minimal),
            "normal" => Some(Self::Normal),
            "full" => Some(Self::Full),
            "custom" => Some(Self::Custom),
            _ => None,
        }
    }

    pub fn items(self, custom_items: u16) -> u16 {
        match self {
            Self::Off => 0,
            Self::Minimal => HUD_ITEMS_MINIMAL,
            Self::Normal => HUD_ITEMS_NORMAL,
            Self::Full => HUD_ITEMS_FULL,
            Self::Custom => custom_items & HUD_ITEMS_FULL,
        }
    }
}

impl Widescreen {
    pub fn as_str(self) -> &'static str {
        match self {
            Widescreen::Auto => "Auto",
            Widescreen::On => "On",
            Widescreen::Off => "Off",
        }
    }

    pub fn parse(value: &str) -> Option<Self> {
        match value {
            "Auto" | "auto" => Some(Widescreen::Auto),
            "On" | "on" | "true" => Some(Widescreen::On),
            "Off" | "off" | "false" => Some(Widescreen::Off),
            _ => None,
        }
    }
}

/// Azahar-style secondary display: both 3DS screens on the main panel, or one
/// screen on a companion display (Thor Screen-2 / RG DS bottom).
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum SecondaryDisplay {
    /// Both screens on the activity display (docked / single-panel layouts).
    Off,
    /// Companion shows the bottom screen; main shows the top (default dual).
    #[default]
    Bottom,
    /// Companion shows the top screen; main shows the bottom.
    Top,
}

impl SecondaryDisplay {
    pub fn as_str(self) -> &'static str {
        match self {
            SecondaryDisplay::Off => "off",
            SecondaryDisplay::Bottom => "bottom",
            SecondaryDisplay::Top => "top",
        }
    }

    pub fn parse(value: &str) -> Option<Self> {
        match value {
            "off" | "both" => Some(SecondaryDisplay::Off),
            "bottom" | "bottom-on-second" => Some(SecondaryDisplay::Bottom),
            "top" => Some(SecondaryDisplay::Top),
            _ => None,
        }
    }
}

/// the screens stretched over the display they are on rather than kept in
/// shape, with a screen on each display.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum Stretch {
    #[default]
    Off,
    Top,
    Bottom,
    Both,
}

impl Stretch {
    pub const ALL: [Stretch; 4] = [Stretch::Off, Stretch::Top, Stretch::Bottom, Stretch::Both];

    /// whether the top screen, or else the bottom one, is stretched.
    pub fn stretches(self, top: bool) -> bool {
        matches!((self, top), (Stretch::Both, _) | (Stretch::Top, true) | (Stretch::Bottom, false))
    }
}

/// the screens' shape: the top one's as on the console, scaled by whole
/// pixels, made narrower or wider, both stretched over the room they have, or
/// the top one cut to its 4:3 middle, its sides left out.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum Aspect {
    #[default]
    Original,
    Integer,
    FourThree,
    SixteenTen,
    SixteenNine,
    Stretch,
    Crop,
}

impl Aspect {
    pub const ALL: [Aspect; 7] = [Aspect::Original, Aspect::Integer, Aspect::FourThree, Aspect::SixteenTen, Aspect::SixteenNine, Aspect::Stretch, Aspect::Crop];

    /// the top screen's width over its height.
    pub fn ratio(self) -> f32 {
        match self {
            Aspect::FourThree | Aspect::Crop => 4.0 / 3.0,
            Aspect::SixteenTen => 16.0 / 10.0,
            Aspect::SixteenNine => 16.0 / 9.0,
            Aspect::Original | Aspect::Integer | Aspect::Stretch => 5.0 / 3.0,
        }
    }

    /// how much of the top screen's width is left out each side: a tenth of
    /// its 400 pixels, for the 320 in the middle, cropped.
    pub fn crop(self) -> f32 {
        if self == Aspect::Crop { 0.1 } else { 0.0 }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Power {
    Saver,
    Balanced,
    Performance,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Speed {
    Slow,
    Normal,
    Fast,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Buttons {
    Nintendo,
    Xbox,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Stick {
    CirclePad,
    Dpad,
    Touch,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Dpad {
    Dpad,
    CirclePad,
    Touch,
}

/// the right stick as the touch cursor, or as the New 3DS's C-stick with L2
/// and R2 as ZL and ZR.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum RightStick {
    Cursor,
    CStick,
}

/// whether the touch cursor is drawn over the bottom screen: always, never,
/// or on a handheld with two screens, whose bottom one takes a finger, only
/// for a moment after the stick or the d-pad moved it.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum Cursor {
    #[default]
    Auto,
    Shown,
    Hidden,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Rotation {
    Auto,
    Clockwise,
    CounterClockwise,
    Off,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct Settings {
    pub layout: Layout,
    /// the bottom screen in the top one's place.
    pub swapped: bool,
    pub smooth: bool,
    /// with a screen on each display, which of them fill their displays
    /// rather than keep their shape with bars.
    pub stretched: Stretch,
    /// companion display assignment; synced with `config/one-screen` (Off).
    #[serde(default)]
    pub secondary_display: SecondaryDisplay,
    pub aspect: Aspect,
    /// the top screen's 3D drawn wider for a screen wider than 5:3, which
    /// is 16:9 where the aspect would keep the 3DS's.
    pub widescreen: Widescreen,
    /// the filter over the screens, a built-in name or a path in the filters
    /// folder, empty for none.
    pub filter: String,
    /// Overlay's small screen: its corner, its height and how solid it is.
    pub small_corner: Corner,
    pub small_size: u32,
    pub small_solid: u32,
    /// Custom's two screens on a display on its side and upright.
    pub custom_sideways: Option<[Spot; 2]>,
    pub custom_upright: Option<[Spot; 2]>,
    /// how many times the console's resolution the GPU draws at, 0.5 to 10,
    /// from the next start.
    #[serde(deserialize_with = "resolution")]
    pub resolution: f32,
    /// pictures a second the panel is filled up to with ones halfway
    /// between each two of the top screen's, 30 or 60, 0 for none.
    pub interpolate_to: u32,
    pub show_fps: bool,
    /// the live performance HUD on a second display, when one is available.
    pub show_performance: bool,
    /// New mode selector; None keeps compatibility with the legacy boolean.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub performance_hud_mode: Option<PerformanceHudMode>,
    /// Custom HUD item selection, stored as a bit mask.
    #[serde(default = "default_hud_items")]
    pub performance_hud_items: u16,
    /// the battery and the time under the screens.
    pub show_clock: bool,
    /// the box while new shaders build.
    pub show_building: bool,
    /// the word in the top right corner while the game saves.
    pub show_saving: bool,
    /// Hide supported startup and shader-preparation notices.
    pub smooth_experience: bool,
    /// Hide a startup log cover when one is available.
    pub smooth_start_log: bool,
    /// Hide the shader-preparation notice without changing shader work.
    pub smooth_warm: bool,
    /// Hide a graphics-driver notice when one is available.
    pub smooth_skip: bool,
    /// on a device with a second display, the paused menu over the bottom
    /// screen rather than the main one.
    pub menu_bottom_screen: bool,
    /// the picture turned onto a sideways panel, as ZAKURO_PANEL_ROTATE
    /// does, which Auto leaves to.
    pub rotation: Rotation,
    pub frame_cap: u32,
    /// how many times as fast the game runs while fast forward is on,
    /// UNLIMITED for as fast as it goes.
    pub fast_forward: u32,
    pub power: Power,
    pub touch_speed: Speed,
    pub cursor: Cursor,
    pub buttons: Buttons,
    pub left_stick: Stick,
    /// the d-pad as the circle pad or the touch cursor, for handhelds short
    /// of sticks.
    pub dpad: Dpad,
    /// the right stick as the C-stick (default) or touch cursor; R3 switches.
    pub right_stick: RightStick,
    /// the default game language and region; none uses the 3DS built-in default.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub language: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub region: Option<u8>,
    /// per-title profile-option defaults, keyed by title ID and option name.
    #[serde(default, skip_serializing_if = "BTreeMap::is_empty")]
    pub profile_options: BTreeMap<String, bool>,
    /// leftover global 3DS maps from earlier builds; ignored at runtime.
    /// Per-game `buttons` and per-controller profiles are the live layers.
    #[serde(default, skip_serializing_if = "BTreeMap::is_empty")]
    pub button_mapping: BTreeMap<String, Key>,
    /// tilting with L2 and the right stick the other way, left and right
    /// or up and down.
    pub reverse_tilt_x: bool,
    pub reverse_tilt_y: bool,
    /// allow games to use the device's accelerometer and gyroscope.
    pub motion_enabled: bool,
    /// allow games to capture camera frames when the Android permission is granted.
    pub camera_enabled: bool,
    /// allow games to capture microphone samples when the Android permission is granted.
    pub microphone_enabled: bool,
    /// allow games to use simulated or physical NFC Amiibo.
    pub amiibo_enabled: bool,
    /// multiplier for gyroscope rotation samples, in percent.
    pub gyro_sensitivity: u16,
    /// buttons and sticks drawn over the screens: Auto (hide while a gamepad
    /// is used or connected), On, or Off. Older toml used a bool.
    #[serde(default, deserialize_with = "de_touch_controls")]
    pub touch_controls: TouchControls,
    /// the owner's name games are told.
    pub name: String,
    /// Global advanced speed hacks: used by every game that has no per-game
    /// advanced override (then the title profile, then built-in defaults).
    pub advanced: Option<Advanced>,
    /// local play with other devices on the network. Default off.
    pub local_wireless: bool,
    /// devices to play with that broadcasts don't reach.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub wireless_peers: Vec<String>,
    /// players kept, and players nothing is taken from or sent to.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub favorites: Vec<Player>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub blocked: Vec<Player>,
    /// the first port local play listens on.
    #[serde(default = "default_wireless_port")]
    pub wireless_port: u16,
    /// this device's address in local play, made the first time it's on.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub wireless_mac: Option<String>,
    /// an Azahar room in place of the LAN.
    #[serde(default)]
    pub room: RoomMode,
    #[serde(default, skip_serializing_if = "String::is_empty")]
    pub room_address: String,
    #[serde(default, skip_serializing_if = "String::is_empty")]
    pub room_password: String,
    /// the play coins every game is told once set, each game's own until then.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub play_coins: Option<u16>,
    /// experimental save states. Off until a Thor session survives save, load, and quit.
    #[serde(default)]
    pub save_states: bool,
    /// the combo that toggles fast forward. Empty leaves it off.
    #[serde(default)]
    pub fast_forward_shortcut: String,
    /// combos for the other shortcuts. Empty keeps the built-in combo.
    #[serde(default)]
    pub shortcut_menu: String,
    #[serde(default)]
    pub shortcut_quit: String,
    #[serde(default)]
    pub shortcut_swap: String,
    #[serde(default)]
    pub shortcut_one_screen: String,
    #[serde(default)]
    pub shortcut_dpad: String,
    #[serde(default)]
    pub shortcut_right_stick: String,
    /// what draws once chosen. Unset uses the device default: Vulkan with
    /// Turnip on an Adreno 6xx–8xx phone, OpenGL ES elsewhere.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub renderer: Option<Renderer>,
    /// the driver Vulkan draws with once chosen: "system", or a folder in
    /// the drivers folder.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub gpu_driver: Option<String>,
}

/// a player kept in a list, by their device's address in local play.
#[derive(Debug, Clone, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Player {
    pub id: String,
    pub name: String,
    #[serde(default, skip_serializing_if = "String::is_empty")]
    pub address: String,
}

/// an Azahar room local play goes through.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum RoomMode {
    #[default]
    Off,
    Join,
    Host,
}

fn default_wireless_port() -> u16 {
    zakuro_core::wireless::DEFAULT_PORT
}

impl Default for Settings {
    fn default() -> Self {
        Settings {
            layout: Layout::BigTop,
            swapped: false,
            smooth: true,
            stretched: Stretch::Off,
            secondary_display: SecondaryDisplay::Bottom,
            aspect: Aspect::Original,
            widescreen: Widescreen::Auto,
            filter: String::new(),
            small_corner: Corner::BottomRight,
            small_size: 35,
            small_solid: 75,
            custom_sideways: None,
            custom_upright: None,
            resolution: if strong() { 2.0 } else { 1.0 },
            interpolate_to: 0,
            show_fps: false,
            show_performance: false,
            performance_hud_mode: None,
            performance_hud_items: HUD_ITEMS_FULL,
            show_clock: true,
            show_building: true,
            show_saving: true,
            smooth_experience: false,
            smooth_start_log: true,
            smooth_warm: true,
            smooth_skip: true,
            menu_bottom_screen: false,
            rotation: Rotation::Auto,
            frame_cap: default_cap(),
            fast_forward: 2,
            power: Power::Performance,
            touch_speed: Speed::Normal,
            cursor: Cursor::Auto,
            buttons: Buttons::Nintendo,
            left_stick: Stick::CirclePad,
            dpad: Dpad::Dpad,
            right_stick: RightStick::CStick,
            language: None,
            region: None,
            profile_options: BTreeMap::new(),
            button_mapping: BTreeMap::new(),
            reverse_tilt_x: false,
            reverse_tilt_y: false,
            motion_enabled: true,
            camera_enabled: true,
            microphone_enabled: true,
            amiibo_enabled: true,
            gyro_sensitivity: 100,
            touch_controls: TouchControls::default_for_platform(),
            name: "Player".into(),
            advanced: None,
            local_wireless: false,
            wireless_peers: Vec::new(),
            favorites: Vec::new(),
            blocked: Vec::new(),
            wireless_port: zakuro_core::wireless::DEFAULT_PORT,
            wireless_mac: None,
            room: RoomMode::Off,
            room_address: String::new(),
            room_password: String::new(),
            play_coins: None,
            save_states: false,
            fast_forward_shortcut: String::new(),
            shortcut_menu: String::new(),
            shortcut_quit: String::new(),
            shortcut_swap: String::new(),
            shortcut_one_screen: String::new(),
            shortcut_dpad: String::new(),
            shortcut_right_stick: String::new(),
            renderer: None,
            gpu_driver: None,
        }
    }
}

/// the PanVK Linux engines may carry beside the program.
pub const PANVK: &str = "panvk";

/// the Turnip an Android build may carry, and its version.
pub const BUILT_IN: &str = "turnip";
pub const TURNIP: &str = "26.3.2";

/// what the player is told once, the start after the crash.
pub const CRASHED_NOTE: &str = "Vulkan crashed last time, using OpenGL ES";

/// how Vulkan started went before: not crashed, crashed the last time, or
/// crashed some time before that.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Crashed {
    No,
    LastTime,
    Before,
}

impl Settings {
    /// OpenGL ES unless the player chose Vulkan, an Adreno phone starts
    /// Vulkan with the built-in Turnip, or a Linux Mali-G52 with a carried
    /// PanVK draws better on Vulkan and Vulkan has not crashed.
    pub fn renderer(&self, gpu: &str, crashed: bool) -> Renderer {
        if let Some(renderer) = self.renderer {
            return renderer;
        }
        if android_vulkan_default(gpu, crashed) || linux_vulkan_default(gpu, crashed) {
            Renderer::Vulkan
        } else {
            Renderer::Gles
        }
    }

    /// the driver chosen, else the one the device default names.
    pub fn gpu_driver(&self, gpu: &str, crashed: bool) -> &str {
        if let Some(driver) = self.gpu_driver.as_deref() {
            return driver;
        }
        if self.renderer.is_none() && android_vulkan_default(gpu, crashed) {
            BUILT_IN
        } else if self.renderer.is_none() && linux_vulkan_default(gpu, crashed) {
            PANVK
        } else {
            "system"
        }
    }

    /// what a game draws with: none for OpenGL ES, else Vulkan with a
    /// driver's folder, none for the system's. ZAKURO_VULKAN and
    /// ZAKURO_VULKAN_DRIVER, a folder or a name in the drivers folder, set by
    /// hand over the settings.
    pub fn vulkan(&self, gpu: &str, crashed: bool) -> Option<Option<PathBuf>> {
        let vulkan = std::env::var_os("ZAKURO_VULKAN").is_some()
            || self.renderer(gpu, crashed) == Renderer::Vulkan;
        let driver = std::env::var("ZAKURO_VULKAN_DRIVER")
            .unwrap_or_else(|_| self.gpu_driver(gpu, crashed).to_owned());
        vulkan.then(|| match driver.as_str() {
            "" | "system" => None,
            folder if folder.contains(['/', '\\']) => Some(folder.into()),
            name => Some(driver_folder(name)),
        })
    }
}

/// whether GL's name for the GPU is an Adreno of a generation Turnip draws
/// on: the 6xx, 7xx and 8xx, three digits.
pub fn turnip_draws_on(gpu: &str) -> bool {
    let Some(at) = gpu.find("Adreno") else { return false };
    let rest = gpu[at + "Adreno".len()..].trim_start();
    let rest = rest.strip_prefix("(TM)").unwrap_or(rest).trim_start();
    let digits = rest.bytes().take_while(u8::is_ascii_digit).count();
    digits == 3 && matches!(rest.as_bytes()[0], b'6'..=b'8')
}

/// Vulkan with the built-in Turnip on an Android Adreno phone, when the
/// player has not chosen and Vulkan has not crashed. An empty GPU name,
/// before GL has named it, still unpacks Turnip when the app carries it.
pub fn android_vulkan_default(gpu: &str, crashed: bool) -> bool {
    cfg!(target_os = "android")
        && !crashed
        && (gpu.is_empty() || turnip_draws_on(gpu))
        && drivers_dir().join(BUILT_IN).join("meta.json").is_file()
}

/// the GPU name GL last reported, kept so the launcher can show the device default.
pub fn remember_gpu(gpu: &str) {
    if !gpu.is_empty() {
        let _ = std::fs::write(config_dir().join("gpu.txt"), gpu);
    }
}

pub fn remembered_gpu() -> String {
    std::fs::read_to_string(config_dir().join("gpu.txt")).unwrap_or_default()
}

/// Vulkan by default only on a Linux Mali-G52 under Panfrost, and only when
/// the program carries PanVK.
pub fn linux_vulkan_default(gpu: &str, crashed: bool) -> bool {
    !cfg!(target_os = "android")
        && !crashed
        && panvk_draws_on(gpu)
        && carried_dir().is_some_and(|dir| dir.join(PANVK).join("meta.json").is_file())
}

/// whether GL's name for the GPU is one the carried PanVK drew faster on
/// than OpenGL ES: the Mali-G52 under Panfrost.
pub fn panvk_draws_on(gpu: &str) -> bool {
    gpu.contains("Mali-G52") && gpu.contains("(Panfrost)")
}

/// vulkan.crashed for every start after a start that left vulkan.starting.
pub fn crashed_in(dir: &Path) -> Crashed {
    let crashed = dir.join("vulkan.crashed");
    if std::fs::rename(dir.join("vulkan.starting"), &crashed).is_ok() {
        Crashed::LastTime
    } else if crashed.exists() {
        Crashed::Before
    } else {
        Crashed::No
    }
}

/// vulkan.starting, as Vulkan starts.
pub fn starting_in(dir: &Path) {
    if let Err(error) = std::fs::create_dir_all(dir).and_then(|()| std::fs::File::create(dir.join("vulkan.starting"))?.sync_all()) {
        log::warn!("could not mark Vulkan starting, {error}");
    }
}

/// whether vulkan.starting is there, Vulkan started this time.
pub fn starting(dir: &Path) -> bool {
    dir.join("vulkan.starting").exists()
}

/// vulkan.starting gone, a picture up or the game ended.
pub fn started_in(dir: &Path) {
    let _ = std::fs::remove_file(dir.join("vulkan.starting"));
}

/// crashed_in for the configuration directory, looked at once.
pub fn crashed() -> Crashed {
    static CRASHED: std::sync::OnceLock<Crashed> = std::sync::OnceLock::new();
    *CRASHED.get_or_init(|| crashed_in(&config_dir()))
}

/// POCKET_NATIVE_DRIVERS, or drivers in the configuration directory.
pub fn drivers_dir() -> PathBuf {
    std::env::var_os("POCKET_NATIVE_DRIVERS")
        .map_or_else(|| config_dir().join("drivers"), PathBuf::from)
}

/// the OpenGL ES driver the engine carries, where it can draw: straight to
/// the panel of a Bifrost Mali on the kernel's own driver.
pub fn carried_gl() -> Option<&'static Path> {
    static FOUND: std::sync::OnceLock<Option<PathBuf>> = std::sync::OnceLock::new();
    FOUND.get_or_init(find_carried_gl).as_deref()
}

fn find_carried_gl() -> Option<PathBuf> {
    std::env::var_os("ZAKURO_KMS")?;
    let bifrost = |device: PathBuf| {
        std::fs::read_link(device.join("driver")).is_ok_and(|driver| driver.ends_with("panfrost"))
            && std::fs::read_to_string(device.join("of_node/compatible")).is_ok_and(|names| names.contains("arm,mali-bifrost"))
    };
    let dir = carried_dir()?.join("panfrost");
    (dir.join("libEGL.so.1").is_file() && std::fs::read_dir("/sys/class/drm").ok()?.flatten().any(|node| bifrost(node.path().join("device")))).then_some(dir)
}

const VERSION: &str = env!("CARGO_PKG_VERSION");

/// whether the carried OpenGL ES may start: how it went is kept in "panfrost"
/// in the folder, and one no picture came up with stays off until the next
/// version.
pub fn carried_gl_starts(dir: &Path) -> bool {
    let mark = dir.join("panfrost");
    let last = std::fs::read_to_string(&mark).unwrap_or_default();
    let now = match last.strip_prefix(VERSION).map(str::trim) {
        Some("works") => return true,
        Some("failed") => return false,
        Some("starting") => "failed",
        _ => "starting",
    };
    let kept = std::fs::create_dir_all(dir).and_then(|()| {
        use std::io::Write;
        let mut file = std::fs::File::create(&mark)?;
        write!(file, "{VERSION} {now}")?;
        file.sync_all()
    });
    kept.is_ok() && now == "starting"
}

/// a picture is up with the carried OpenGL ES.
pub fn carried_gl_works(dir: &Path) {
    let _ = std::fs::write(dir.join("panfrost"), format!("{VERSION} works"));
}

/// the drivers the program carries in its own folder, on Linux.
pub fn carried_dir() -> Option<PathBuf> {
    if cfg!(target_os = "android") {
        return None;
    }
    std::env::var_os("POCKET_NATIVE_CARRIED_DRIVERS")
        .map(PathBuf::from)
        .or_else(|| std::env::current_exe().ok()?.parent().map(|dir| dir.join("drivers")))
}

/// the Vulkan drivers to pick from: the system's, a Turnip the app carries,
/// then folders with a meta.json.
pub fn drivers(dir: &Path, built_in: bool) -> Vec<(String, String)> {
    let listed = |dir: &Path| {
        let mut names: Vec<String> = std::fs::read_dir(dir)
            .into_iter()
            .flatten()
            .flatten()
            .filter_map(|entry| entry.file_name().into_string().ok())
            .filter(|name| {
                driver_name(name)
                    && !(built_in && name == BUILT_IN)
                    && dir.join(name).join("meta.json").is_file()
            })
            .collect();
        names.sort();
        names
    };
    let carried = carried_dir();
    let carried_names = carried.as_deref().map(listed).unwrap_or_default();
    let mut drivers = vec![("system".to_owned(), "System".to_owned())];
    if built_in {
        drivers.push((BUILT_IN.to_owned(), format!("Turnip {TURNIP} (built in)")));
    }
    if let Some(carried) = &carried {
        drivers.extend(
            carried_names
                .iter()
                .filter(|name| !dir.join(name).join("meta.json").is_file())
                .map(|name| (name.clone(), driver_label(&carried.join(name), name, "built in"))),
        );
    }
    drivers.extend(listed(dir).into_iter().map(|name| {
        (
            name.clone(),
            driver_label(&dir.join(&name), &name, "added"),
        )
    }));
    drivers
}

/// a driver's folder by name: one added, else one the program carries.
pub fn driver_folder(name: &str) -> PathBuf {
    let added = drivers_dir().join(name);
    match carried_dir().map(|dir| dir.join(name)) {
        Some(carried) if !added.join("meta.json").is_file() && carried.join("meta.json").is_file() => {
            carried
        }
        _ => added,
    }
}

fn driver_name(name: &str) -> bool {
    !name.is_empty()
        && name.bytes().enumerate().all(|(at, byte)| {
            byte.is_ascii_alphanumeric() || byte == b'_' || (at > 0 && matches!(byte, b'.' | b'-'))
        })
}

fn driver_label(folder: &Path, name: &str, marked: &str) -> String {
    let meta = std::fs::read(folder.join("meta.json"))
        .ok()
        .filter(|bytes| bytes.len() <= 1 << 16)
        .and_then(|bytes| serde_json::from_slice::<serde_json::Value>(&bytes).ok());
    let label = match meta.filter(serde_json::Value::is_object) {
        Some(meta) => format!(
            "{} {}",
            meta["name"].as_str().unwrap_or(name),
            meta["driverVersion"].as_str().unwrap_or("")
        ),
        None => name.to_owned(),
    };
    let label: String = label
        .chars()
        .map(|c| if c.is_control() { ' ' } else { c })
        .collect();
    format!(
        "{} ({marked})",
        label.trim().chars().take(60).collect::<String>()
    )
}

/// a resolution from the file, kept to the menu's half to 10 times.
fn resolution<'de, D: serde::Deserializer<'de>>(deserializer: D) -> Result<f32, D::Error> {
    Ok(f32::deserialize(deserializer)?.clamp(0.5, 10.0))
}

/// the highest resolution this device should offer, by memory. 10× needs
/// about a gigabyte for the GPU's surfaces.
pub fn resolution_max() -> f32 {
    let kib = std::fs::read_to_string("/proc/meminfo")
        .ok()
        .and_then(|text| {
            text.lines()
                .find_map(|line| line.strip_prefix("MemTotal:")?.split_whitespace().next()?.parse::<u64>().ok())
        })
        .unwrap_or(0);
    if kib >= 6_815_744 {
        10.0
    } else if kib >= 3_145_728 {
        6.0
    } else {
        4.0
    }
}

/// quarter steps from 0.5× up to the device cap.
pub fn resolutions() -> Vec<f32> {
    let last = (resolution_max() * 4.0).round() as i32;
    (2..=last).map(|step| step as f32 / 4.0).collect()
}

pub fn frame_cap_label(cap: u32) -> String {
    if cap == UNLIMITED {
        "Unlimited".into()
    } else {
        format!("{cap} fps")
    }
}

pub fn fast_forward_label(speed: u32) -> String {
    if speed == UNLIMITED {
        "Unlimited".into()
    } else {
        format!("{speed}×")
    }
}

impl Settings {
    pub fn resolved_performance_hud_mode(&self) -> PerformanceHudMode {
        self.performance_hud_mode.unwrap_or(if self.show_performance {
            PerformanceHudMode::Full
        } else {
            PerformanceHudMode::Off
        })
    }

    pub fn resolved_performance_hud_items(&self) -> u16 {
        self.resolved_performance_hud_mode()
            .items(self.performance_hud_items)
    }

    pub fn hides_preparing_notice(&self) -> bool {
        self.smooth_experience && self.smooth_warm
    }
}

fn default_hud_items() -> u16 {
    HUD_ITEMS_FULL
}

/// On-screen touch controls mode (Peanuts Auto / On / Off).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TouchControls {
    Auto,
    On,
    Off,
}

impl TouchControls {
    fn default_for_platform() -> Self {
        if cfg!(target_os = "android") {
            TouchControls::Auto
        } else {
            TouchControls::Off
        }
    }

    /// Whether the overlay may draw for this mode given pad use / connection.
    pub fn show(self, pad_used: bool, pad_connected: bool) -> bool {
        match self {
            TouchControls::Off => false,
            TouchControls::On => true,
            TouchControls::Auto => !pad_used && !pad_connected,
        }
    }
}

impl Default for TouchControls {
    fn default() -> Self {
        TouchControls::default_for_platform()
    }
}

impl Serialize for TouchControls {
    fn serialize<S: serde::Serializer>(&self, serializer: S) -> Result<S::Ok, S::Error> {
        match self {
            TouchControls::Auto => serializer.serialize_str("auto"),
            TouchControls::On => serializer.serialize_bool(true),
            TouchControls::Off => serializer.serialize_bool(false),
        }
    }
}

fn de_touch_controls<'de, D: serde::Deserializer<'de>>(deserializer: D) -> Result<TouchControls, D::Error> {
    #[derive(Deserialize)]
    #[serde(untagged)]
    enum Raw {
        Bool(bool),
        Text(String),
    }
    Ok(match Raw::deserialize(deserializer)? {
        Raw::Bool(true) => TouchControls::On,
        Raw::Bool(false) => TouchControls::Off,
        Raw::Text(s) => match s.to_ascii_lowercase().as_str() {
            "auto" => TouchControls::Auto,
            "on" | "true" => TouchControls::On,
            "off" | "false" => TouchControls::Off,
            _ => TouchControls::default_for_platform(),
        },
    })
}

/// a game's options by name, on or off, and its advanced settings when the
/// player changed them.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct GameSettings {
    /// the console's language and region the game is told, as cfg numbers
    /// them.
    pub language: Option<u8>,
    pub region: Option<u8>,
    pub options: BTreeMap<String, bool>,
    pub advanced: Option<Advanced>,
    /// advanced settings that inherit their global/profile value individually.
    #[serde(default, skip_serializing_if = "BTreeSet::is_empty")]
    pub advanced_defaults: BTreeSet<String>,
    /// the screens' layout and swap the game was last left in.
    pub layout: Option<Layout>,
    pub swapped: Option<bool>,
    /// optional per-game picture and performance overrides; none follows the global setting.
    pub aspect: Option<Aspect>,
    pub widescreen: Option<Widescreen>,
    pub filter: Option<String>,
    pub small_corner: Option<Corner>,
    pub small_size: Option<u32>,
    pub small_solid: Option<u32>,
    pub custom_sideways: Option<[Spot; 2]>,
    pub custom_upright: Option<[Spot; 2]>,
    pub resolution: Option<f32>,
    pub smooth: Option<bool>,
    pub interpolate_to: Option<u32>,
    pub show_performance: Option<bool>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub performance_hud_mode: Option<PerformanceHudMode>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub performance_hud_items: Option<u16>,
    pub show_building: Option<bool>,
    pub show_saving: Option<bool>,
    pub frame_cap: Option<u32>,
    pub fast_forward: Option<u32>,
    pub power: Option<Power>,
    /// optional per-game controller preference overrides; none follows the global setting.
    pub touch_speed: Option<Speed>,
    pub cursor: Option<Cursor>,
    pub buttons_layout: Option<Buttons>,
    pub left_stick: Option<Stick>,
    pub dpad: Option<Dpad>,
    /// optional per-game input overrides; none follows the global setting.
    pub motion_enabled: Option<bool>,
    pub camera_enabled: Option<bool>,
    pub microphone_enabled: Option<bool>,
    /// optional per-game Amiibo override; none follows the global setting.
    pub amiibo_enabled: Option<bool>,
    /// OpenGL ES or Vulkan for this game; none follows the global setting.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub renderer: Option<Renderer>,
    /// the Vulkan driver for this game; none follows the global setting.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub gpu_driver: Option<String>,
    pub gyro_sensitivity: Option<u16>,
    /// the right stick as this game's C-stick or touch cursor; none follows
    /// the global setting.
    pub right_stick: Option<RightStick>,
    /// the game's own buttons: a 3DS button, by name, to the handheld's that
    /// presses it, the others as the controls set them.
    pub buttons: BTreeMap<String, Key>,
    /// nothing drawn in perspective the last time it ran a while, a 2D
    /// game, which widescreen's Auto keeps at 5:3.
    pub flat: Option<bool>,
}

/// a handheld button or trigger in a game's mapping, or none.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Key {
    A,
    B,
    X,
    Y,
    L,
    R,
    L2,
    R2,
    Select,
    Start,
    Off,
}

impl Default for GameSettings {
    fn default() -> Self {
        GameSettings {
            language: None,
            region: None,
            options: BTreeMap::new(),
            advanced: None,
            advanced_defaults: BTreeSet::new(),
            layout: None,
            swapped: None,
            aspect: None,
            widescreen: None,
            filter: None,
            small_corner: None,
            small_size: None,
            small_solid: None,
            custom_sideways: None,
            custom_upright: None,
            resolution: None,
            smooth: None,
            interpolate_to: None,
            show_performance: None,
            performance_hud_mode: None,
            performance_hud_items: None,
            show_building: None,
            show_saving: None,
            frame_cap: None,
            fast_forward: None,
            power: None,
            touch_speed: None,
            cursor: None,
            buttons_layout: None,
            left_stick: None,
            dpad: None,
            motion_enabled: None,
            camera_enabled: None,
            microphone_enabled: None,
            amiibo_enabled: None,
            renderer: None,
            gpu_driver: None,
            gyro_sensitivity: None,
            right_stick: None,
            buttons: BTreeMap::new(),
            flat: None,
        }
    }
}

/// the engine's speed hacks, each of which a game may not get along with. all
/// but skip_bottom, skip_right_eye, frame_skip and shown_only take effect
/// when the game starts.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct Advanced {
    /// the bottom screen drawn less often while it changes little.
    pub skip_bottom: bool,
    /// the right eye's picture left out, the 3D effect being off.
    pub skip_right_eye: bool,
    /// most pictures skipped in a row to keep up.
    pub frame_skip: u32,
    /// the frames the frame cap leaves unshown not drawn, in a game that
    /// makes a picture every frame.
    pub shown_only: bool,
    /// the speed hacks, which the ones after it need.
    pub fast: bool,
    pub quick_checks: bool,
    pub half_precision: bool,
    pub plain_math: bool,
    pub tile_copies: bool,
    pub gpu_clears: bool,
    pub gpu_arrays: bool,
    pub trust_meshes: bool,
    pub trust_textures: bool,
    pub small_cache: bool,
    /// heavy meshes left out while they are out of view.
    pub cull: bool,
    pub gpu_drawing: bool,
    /// vertices shaded on the GPU through translated programs, rather than
    /// on the CPU.
    pub gpu_vertices: bool,
    /// display transfers done on the GPU, rather than on the CPU.
    pub gpu_transfers: bool,
    /// textures the game drew copied on the GPU, rather than read back from
    /// memory.
    pub gpu_texture_copies: bool,
    /// a drawn texture that is a whole surface sampled where it is.
    pub in_place: bool,
    /// a texture running past the drawing under it taken from the drawing,
    /// its last row repeated, rather than from memory.
    pub past_drawing: bool,
    /// ETC1 textures kept compressed for the GPU.
    pub etc1: bool,
    /// ETC1A4 kept so too, its alpha a texture apart.
    pub etc1a4: bool,
    pub generic_shaders: bool,
    pub generic_lighting: bool,
    /// indexed draws given the range of vertices they use.
    pub draw_ranges: bool,
    pub gpu_thread: bool,
    /// time going on while the GPU thread works.
    pub realtime_gpu: bool,
    pub recompiled: bool,
    /// the interpreter stepping up to an event a recompiled block would run
    /// past.
    pub exact_events: bool,
    /// the shaders the game used before compiled when it starts.
    pub prewarm: bool,
    /// the ROM blocks earlier runs read read ahead of the game.
    pub read_ahead: bool,
    /// new shaders compiled on a thread of their own, draws going on with
    /// stand-ins meanwhile.
    pub background_shaders: bool,
    /// a draw into a picture a screen shows drawn with the generic stand-in
    /// while its own program builds, rather than left out: no pop-in, the
    /// frame slower for it, which a faster GPU than the R36S's can take.
    pub stand_ins: bool,
    /// each shader's two halves built once and paired when drawn, where the
    /// driver gains from it: Mali's. off on Android, a phone slowed down with
    /// it.
    pub shared_shaders: bool,
    /// each shader's two halves built on their own and put together when
    /// drawn, a vertex half once whatever it meets: an experiment, OpenGL ES
    /// drivers may not take it.
    pub separable_shaders: bool,
    /// a game with a New 3DS mode run as on a New 3DS.
    pub new3ds: bool,
    /// a New 3DS game's third core on a thread of its own, beside the
    /// first's: an experiment.
    pub third_core: bool,
    /// the console's second core so too, slower for most games: what runs
    /// there is mostly what the first waits for.
    pub second_core: bool,
    /// the vblanks coming as fast as the frame cap shows the game's pictures.
    pub unlock_frame_rate: bool,
    /// a game's own anti-aliasing not scaled up again past the resolution.
    pub aa_cap: bool,
    /// drawn smaller than the resolution while the GPU can't keep up.
    pub dynamic_resolution: bool,
    /// how far adaptive resolution may lower the drawn size, in percent of the set resolution.
    pub dynamic_downscale: u32,
}

impl Default for Advanced {
    fn default() -> Self {
        // a strong device's the more exact way, which cost Kid Icarus 40% of
        // its speed in a PC probe
        let small = !strong();
        Advanced {
            skip_bottom: small,
            skip_right_eye: true,
            frame_skip: 3,
            shown_only: false,
            fast: true,
            quick_checks: small,
            half_precision: small,
            plain_math: small,
            tile_copies: true,
            gpu_clears: true,
            gpu_arrays: true,
            trust_meshes: small,
            trust_textures: small,
            small_cache: small,
            cull: true,
            gpu_drawing: true,
            gpu_vertices: true,
            gpu_transfers: true,
            gpu_texture_copies: true,
            in_place: true,
            past_drawing: true,
            etc1: true,
            etc1a4: true,
            generic_shaders: false,
            generic_lighting: false,
            draw_ranges: true,
            gpu_thread: true,
            realtime_gpu: false,
            recompiled: true,
            exact_events: false,
            prewarm: true,
            read_ahead: true,
            background_shaders: true,
            stand_ins: !small,
            shared_shaders: cfg!(not(target_os = "android")),
            separable_shaders: false,
            new3ds: true,
            third_core: true,
            second_core: true,
            unlock_frame_rate: false,
            aa_cap: false,
            dynamic_resolution: true,
            dynamic_downscale: crate::pacing::DOWNSCALE_DEFAULT,
        }
    }
}

impl Advanced {
    /// What a game runs with: per-game overrides, then global Settings,
    /// then the title profile, then built-in defaults.
    pub fn of(
        game: &GameSettings,
        profile: &crate::profile::Profile,
        global: &Option<Advanced>,
    ) -> Advanced {
        let inherited = global
            .clone()
            .or_else(|| profile.advanced.clone())
            .unwrap_or_default();
        let mut advanced = game.advanced.clone().unwrap_or_else(|| inherited.clone());
        if game.advanced.is_some() {
            for key in &game.advanced_defaults {
                advanced.copy_setting_from(&inherited, key);
            }
        }
        advanced
    }

    fn copy_setting_from(&mut self, source: &Advanced, key: &str) -> bool {
        macro_rules! copy_fields {
            ($($field:ident),+ $(,)?) => {
                $(if key == stringify!($field) {
                    self.$field = source.$field;
                    return true;
                })+
            };
        }
        copy_fields!(
            skip_bottom, skip_right_eye, frame_skip, shown_only, fast, quick_checks,
            half_precision, plain_math, tile_copies, gpu_clears, gpu_arrays,
            trust_meshes, trust_textures, small_cache, cull, gpu_drawing, gpu_vertices,
            gpu_transfers, gpu_texture_copies, in_place, past_drawing, etc1, etc1a4,
            generic_shaders, generic_lighting, draw_ranges, gpu_thread, realtime_gpu,
            recompiled, exact_events, prewarm, read_ahead, background_shaders, stand_ins,
            shared_shaders, separable_shaders, new3ds, third_core, second_core, unlock_frame_rate,
            aa_cap, dynamic_resolution, dynamic_downscale
        );
        false
    }

    /// these with every speed hack a game could trip over off, and those that
    /// would make it too slow to play kept: the first thing to try when a
    /// game does not run right.
    pub fn compatible(self) -> Advanced {
        Advanced {
            skip_bottom: false,
            skip_right_eye: false,
            shown_only: false,
            fast: false,
            gpu_texture_copies: false,
            in_place: false,
            past_drawing: false,
            draw_ranges: false,
            exact_events: true,
            background_shaders: false,
            separable_shaders: false,
            third_core: false,
            second_core: false,
            ..self
        }
    }

    /// the switches the engine reads from the environment when it starts.
    pub fn export(&self) {
        let off: Vec<&str> = [
            ("spots", self.quick_checks),
            ("half", self.half_precision),
            ("plain-math", self.plain_math),
            ("tiles", self.tile_copies),
            ("clears", self.gpu_clears),
            ("arrays", self.gpu_arrays),
            ("meshes", self.trust_meshes),
            ("textures", self.trust_textures),
            ("small-cache", self.small_cache),
        ]
        .into_iter()
        .filter(|(_, on)| !on)
        .map(|(name, _)| name)
        .collect();
        std::env::set_var("ZAKURO_FAST_OFF", off.join(","));
        for (variable, on) in [
            ("ZAKURO_FAST", self.fast),
            ("ZAKURO_NO_CULL", !self.cull),
            ("ZAKURO_CPU_SHADERS", !self.gpu_vertices),
            ("ZAKURO_CPU_TRANSFERS", !self.gpu_transfers),
            ("ZAKURO_NO_GPU_TEXTURES", !self.gpu_texture_copies),
            ("ZAKURO_NO_IN_PLACE", !self.in_place),
            ("ZAKURO_NO_PAST_DRAWING", !self.past_drawing),
            ("ZAKURO_NO_ETC1", !self.etc1),
            ("ZAKURO_NO_ETC1A4", !self.etc1a4),
            ("ZAKURO_GENERIC_SHADERS", self.generic_shaders),
            ("ZAKURO_GENERIC_LIGHTING", self.generic_lighting),
            ("ZAKURO_NO_RANGE", !self.draw_ranges),
            ("ZAKURO_SYNC_GPU", !self.gpu_thread),
            ("ZAKURO_GPU_REALTIME", self.realtime_gpu),
            ("ZAKURO_EXACT_EVENTS", self.exact_events),
            ("ZAKURO_SYNC_SHADERS", !self.background_shaders),
            ("ZAKURO_STAND_INS", self.stand_ins),
            ("ZAKURO_SEPARABLE_SHADERS", self.separable_shaders),
        ] {
            if on {
                std::env::set_var(variable, "1");
            } else {
                std::env::remove_var(variable);
            }
        }
        if !self.shared_shaders && !self.separable_shaders {
            if Advanced::default().shared_shaders {
                log::info!("switch: shared shaders off");
            }
            std::env::set_var("ZAKURO_SEPARABLE_SHADERS", "0");
        }
        for (variable, on) in [
            ("ZAKURO_THIRD_CORE", self.third_core),
            ("ZAKURO_SECOND_CORE", self.second_core),
            ("ZAKURO_AA_CAP", self.aa_cap),
        ] {
            if on {
                std::env::set_var(variable, "1");
            } else {
                std::env::remove_var(variable);
            }
        }
        if !self.prewarm {
            log::info!("switch: shader prewarm off");
            std::env::remove_var("ZAKURO_SHADER_MANIFEST");
        }
    }
}

/// POCKET_NATIVE_CONFIG, or apricot-native in the XDG configuration directory.
pub fn config_dir() -> PathBuf {
    if let Some(dir) = std::env::var_os("POCKET_NATIVE_CONFIG") {
        return dir.into();
    }
    let base = std::env::var_os("XDG_CONFIG_HOME").map(PathBuf::from).or_else(|| std::env::var_os("HOME").map(|home| Path::new(&home).join(".config")));
    base.unwrap_or_else(|| ".".into()).join("apricot-native")
}

pub fn load<T: for<'de> Deserialize<'de> + Default>(path: &Path) -> T {
    match std::fs::read_to_string(path) {
        Ok(text) => toml::from_str(&text).unwrap_or_else(|error| {
            log::warn!("{} is not readable, {error}, using the defaults", path.display());
            T::default()
        }),
        Err(_) => T::default(),
    }
}

pub fn save<T: Serialize>(path: &Path, value: &T) {
    let written = toml::to_string(value)
        .map_err(|error| error.to_string())
        .and_then(|text| path.parent().map_or(Ok(()), std::fs::create_dir_all).and_then(|()| write_safely(path, text.as_bytes())).map_err(|error| error.to_string()));
    if let Err(error) = written {
        log::warn!("could not save {}, {error}", path.display());
    }
}

/// writes a file whole or not at all: the new one goes to the card beside
/// the old, which it then replaces, so power going mid-write leaves the old.
pub fn write_safely(path: &Path, bytes: &[u8]) -> std::io::Result<()> {
    use std::io::Write;
    let temporary = path.with_extension("new");
    let mut file = std::fs::File::create(&temporary)?;
    file.write_all(bytes)?;
    file.sync_all()?;
    std::fs::rename(&temporary, path)
}

#[cfg(test)]
mod tests {
    use super::{
        crashed_in, drivers, linux_vulkan_default, starting_in, turnip_draws_on, Advanced, Crashed, Renderer,
        PerformanceHudMode, Settings, Widescreen, HUD_ITEMS_FULL, HUD_ITEMS_MINIMAL,
        HUD_ITEMS_NORMAL,
    };

    #[test]
    fn performance_hud_modes_select_their_metric_sets() {
        assert_eq!(PerformanceHudMode::Off.items(HUD_ITEMS_FULL), 0);
        assert_eq!(
            PerformanceHudMode::Minimal.items(HUD_ITEMS_FULL),
            HUD_ITEMS_MINIMAL
        );
        assert_eq!(
            PerformanceHudMode::Normal.items(HUD_ITEMS_FULL),
            HUD_ITEMS_NORMAL
        );
        assert_eq!(
            PerformanceHudMode::Full.items(0),
            HUD_ITEMS_FULL
        );
        assert_eq!(
            PerformanceHudMode::Custom.items(HUD_ITEMS_FULL | (1 << 15)),
            HUD_ITEMS_FULL
        );
    }

    #[test]
    fn paused_menu_screen_defaults_to_main_and_loads_saved_choice() {
        let defaults: Settings = toml::from_str("").unwrap();
        assert!(!defaults.menu_bottom_screen);
        assert!(!defaults.show_performance);
        assert!(!defaults.smooth_experience);
        assert!(defaults.smooth_start_log);
        assert!(defaults.smooth_warm);
        assert!(defaults.smooth_skip);

        let bottom: Settings = toml::from_str(
            "menu_bottom_screen = true\nshow_performance = true\nsmooth_experience = true\nsmooth_warm = false",
        )
        .unwrap();
        assert!(bottom.menu_bottom_screen);
        assert!(bottom.show_performance);
        assert!(bottom.smooth_experience);
        assert!(!bottom.smooth_warm);
    }

    #[test]
    fn motion_and_capture_settings_default_on_and_load_saved_values() {
        let defaults: Settings = toml::from_str("").unwrap();
        assert!(defaults.motion_enabled);
        assert!(defaults.camera_enabled);
        assert!(defaults.microphone_enabled);
        assert!(defaults.amiibo_enabled);
        assert_eq!(defaults.gyro_sensitivity, 100);

        let configured: Settings = toml::from_str(
            "motion_enabled = false\ncamera_enabled = false\nmicrophone_enabled = false\namiibo_enabled = true\ngyro_sensitivity = 150",
        )
        .unwrap();
        assert!(!configured.motion_enabled);
        assert!(!configured.camera_enabled);
        assert!(!configured.microphone_enabled);
        assert!(configured.amiibo_enabled);
        assert_eq!(configured.gyro_sensitivity, 150);
    }

    #[test]
    fn second_core_is_enabled_by_default() {
        assert!(Advanced::default().second_core);
    }

    #[test]
    fn stage_two_defaults_keep_wireless_off_and_widescreen_auto() {
        let defaults = Settings::default();
        assert_eq!(defaults.widescreen, Widescreen::Auto);
        assert!(!defaults.local_wireless);
        assert!(!defaults.save_states);
        assert!(defaults.fast_forward_shortcut.is_empty());
        assert!(defaults.renderer.is_none());
        assert!(defaults.gpu_driver.is_none());
        assert_eq!(defaults.renderer("Adreno (TM) 740", false), Renderer::Gles);
        assert_eq!(defaults.fast_forward, 2);
        assert!(defaults.filter.is_empty());
        assert!(!Advanced::default().unlock_frame_rate);
        let loaded: Settings = toml::from_str("resolution = 12.0\nframe_cap = 90\n").unwrap();
        assert_eq!(loaded.resolution, 10.0);
        assert_eq!(loaded.frame_cap, 90);
        let scales = super::resolutions();
        assert_eq!(scales.first().copied(), Some(0.5));
        assert!(scales.contains(&0.75));
        assert!(scales.windows(2).all(|pair| (pair[1] - pair[0] - 0.25).abs() < 0.01));
        assert_eq!(scales.last().copied(), Some(super::resolution_max()));
    }

    #[test]
    fn smooth_experience_hides_only_the_selected_preparing_notice() {
        let mut settings = Settings::default();
        assert!(!settings.hides_preparing_notice());
        settings.smooth_experience = true;
        assert!(settings.hides_preparing_notice());
        settings.smooth_warm = false;
        assert!(!settings.hides_preparing_notice());
    }

    #[test]
    fn turnip_draws_on_adreno_6_to_8() {
        assert!(turnip_draws_on("Adreno (TM) 740"));
        assert!(turnip_draws_on("Adreno 618"));
        assert!(!turnip_draws_on("Adreno (TM) 540"));
        assert!(!turnip_draws_on("Mali-G710"));
    }

    #[test]
    fn vulkan_stays_off_until_chosen_and_a_crash_is_remembered() {
        let defaults = Settings::default();
        assert!(!linux_vulkan_default("Adreno (TM) 740", false));
        if !cfg!(target_os = "android") {
            assert_eq!(defaults.vulkan("Adreno (TM) 740", false), None);
        }
        let mut chosen = Settings::default();
        chosen.renderer = Some(Renderer::Vulkan);
        chosen.gpu_driver = Some("system".into());
        assert_eq!(chosen.vulkan("Adreno (TM) 740", false), Some(None));
        let dir = std::env::temp_dir().join(format!("apricot-vulkan-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir).unwrap();
        assert_eq!(crashed_in(&dir), Crashed::No);
        starting_in(&dir);
        assert_eq!(crashed_in(&dir), Crashed::LastTime);
        assert_eq!(crashed_in(&dir), Crashed::Before);
        std::fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn drivers_list_system_then_added_folders() {
        let dir = std::env::temp_dir().join(format!("apricot-drivers-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(dir.join("mesa-25")).unwrap();
        std::fs::write(
            dir.join("mesa-25").join("meta.json"),
            r#"{"name": "Mesa Turnip", "driverVersion": "25.1.0"}"#,
        )
        .unwrap();
        std::fs::create_dir_all(dir.join("empty")).unwrap();
        let listed = drivers(&dir, false)
            .into_iter()
            .map(|(name, label)| format!("{name}: {label}"))
            .collect::<Vec<_>>();
        assert_eq!(listed, ["system: System", "mesa-25: Mesa Turnip 25.1.0 (added)"]);
        std::fs::remove_dir_all(&dir).unwrap();
    }
}
