//! what the menu sets: the screens, performance and controls for every game,
//! in the configuration directory, and each game's own options, in its data
//! directory.

use std::collections::BTreeMap;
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

/// Frame caps the menus offer (Peanuts pace list plus 15).
pub const FRAME_CAPS: &[u32] = &[15, 20, 30, 40, 45, 60];

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "lowercase")]
pub enum VertexShading {
    Auto,
    Cpu,
    Gpu,
}

impl VertexShading {
    pub fn parse(value: &str) -> Option<Self> {
        match value.to_ascii_lowercase().as_str() {
            "auto" => Some(Self::Auto),
            "cpu" => Some(Self::Cpu),
            "gpu" => Some(Self::Gpu),
            "true" => Some(Self::Auto),
            "false" => Some(Self::Cpu),
            _ => None,
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::Auto => "auto",
            Self::Cpu => "cpu",
            Self::Gpu => "gpu",
        }
    }
}

impl Default for VertexShading {
    fn default() -> Self {
        Self::Auto
    }
}

impl<'de> Deserialize<'de> for VertexShading {
    fn deserialize<D>(deserializer: D) -> Result<Self, D::Error>
    where
        D: serde::Deserializer<'de>,
    {
        #[derive(Deserialize)]
        #[serde(untagged)]
        enum Stored {
            Legacy(bool),
            Mode(String),
        }

        match Stored::deserialize(deserializer)? {
            Stored::Legacy(true) => Ok(Self::Auto),
            Stored::Legacy(false) => Ok(Self::Cpu),
            Stored::Mode(value) => Self::parse(&value).ok_or_else(|| {
                serde::de::Error::custom("expected auto, cpu, or gpu vertex shading")
            }),
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Layout {
    BigTop,
    TopOnly,
    SideBySide,
    Original,
    BigBeside,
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

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum VsyncMode {
    #[default]
    Auto,
    On,
    Off,
}

impl VsyncMode {
    pub fn as_str(self) -> &'static str {
        match self {
            VsyncMode::Auto => "auto",
            VsyncMode::On => "on",
            VsyncMode::Off => "off",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PictureEffect {
    #[default]
    None,
    Sharpen,
    Vivid,
    Scanlines,
    Smooth,
    Custom,
}

impl PictureEffect {
    pub fn as_str(self) -> &'static str {
        match self {
            PictureEffect::None => "none",
            PictureEffect::Sharpen => "sharpen",
            PictureEffect::Vivid => "vivid",
            PictureEffect::Scanlines => "scanlines",
            PictureEffect::Smooth => "smooth",
            PictureEffect::Custom => "custom",
        }
    }
}

/// Host GPU API the player asked for. Android can present through either
/// renderer, with custom Vulkan drivers available when Vulkan is selected.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum GpuBackend {
    #[default]
    Auto,
    Gles,
    Angle,
    Vulkan,
}

impl GpuBackend {
    /// Effective backend for this build: Auto resolves to GLES on Android.
    pub fn effective(self) -> Self {
        match self {
            GpuBackend::Auto => {
                if cfg!(target_os = "android") {
                    GpuBackend::Gles
                } else {
                    GpuBackend::Vulkan
                }
            }
            GpuBackend::Angle => GpuBackend::Angle,
            other => other,
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            GpuBackend::Auto => "auto",
            GpuBackend::Gles => "gles",
            GpuBackend::Angle => "angle",
            GpuBackend::Vulkan => "vulkan",
        }
    }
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
    /// how many times the console's resolution the GPU draws at, in
    /// quarters from 1 to 4, from the next start.
    pub resolution: f32,
    /// OpenGL ES vs Vulkan (and Auto). See [`GpuBackend`].
    pub gpu_backend: GpuBackend,
    /// Presentation pacing. Auto retains each backend's existing default.
    pub vsync: VsyncMode,
    /// Prefer the minimum Vulkan swapchain image count while vsync is enabled.
    pub short_vsync_queue: bool,
    /// Built-in Vulkan screen effect, or a user-imported SPIR-V shader.
    pub picture_effect: PictureEffect,
    /// Strength of the selected picture effect, from 0 to 100 percent.
    pub effect_strength: u8,
    /// pictures a second the panel is filled up to with ones halfway
    /// between each two of the top screen's, 30 or 60, 0 for none.
    pub interpolate_to: u32,
    pub show_fps: bool,
    /// the live performance HUD on a second display, when one is available.
    pub show_performance: bool,
    /// detailed CPU, Vulkan queue, synchronization and memory diagnostics.
    pub show_gpu_diagnostics: bool,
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
    /// tilting with L2 and the right stick the other way, left and right
    /// or up and down.
    pub reverse_tilt_x: bool,
    pub reverse_tilt_y: bool,
    /// buttons and sticks drawn over the screens: Auto (hide while a gamepad
    /// is used or connected), On, or Off. Older toml used a bool.
    #[serde(default, deserialize_with = "de_touch_controls")]
    pub touch_controls: TouchControls,
    /// the owner's name games are told.
    pub name: String,
    /// Global advanced speed hacks: used by every game that has no per-game
    /// advanced override (then the title profile, then built-in defaults).
    pub advanced: Option<Advanced>,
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
            resolution: if strong() { 2.0 } else { 1.0 },
            gpu_backend: GpuBackend::Auto,
            vsync: VsyncMode::Auto,
            short_vsync_queue: false,
            picture_effect: PictureEffect::None,
            effect_strength: 50,
            interpolate_to: 0,
            show_fps: false,
            show_performance: false,
            show_gpu_diagnostics: false,
            show_clock: true,
            show_building: true,
            show_saving: true,
            smooth_experience: false,
            smooth_start_log: true,
            smooth_warm: true,
            smooth_skip: true,
            menu_bottom_screen: false,
            rotation: Rotation::Auto,
            frame_cap: if strong() { 60 } else { 30 },
            power: Power::Performance,
            touch_speed: Speed::Normal,
            cursor: Cursor::Auto,
            buttons: Buttons::Nintendo,
            left_stick: Stick::CirclePad,
            dpad: Dpad::Dpad,
            right_stick: RightStick::CStick,
            reverse_tilt_x: false,
            reverse_tilt_y: false,
            touch_controls: TouchControls::default_for_platform(),
            name: "Player".into(),
            advanced: None,
        }
    }
}

impl Settings {
    pub fn hides_preparing_notice(&self) -> bool {
        self.smooth_experience && self.smooth_warm
    }

    pub fn export_presenter_options(&self) {
        if self.show_gpu_diagnostics {
            std::env::set_var("ZAKURO_GPU_TIMES", "1");
        }
        match self.vsync {
            VsyncMode::Auto => std::env::remove_var("ZAKURO_VSYNC"),
            VsyncMode::On => std::env::set_var("ZAKURO_VSYNC", "on"),
            VsyncMode::Off => std::env::set_var("ZAKURO_VSYNC", "off"),
        }
        std::env::set_var(
            "ZAKURO_VK_SHORT_QUEUE",
            if self.short_vsync_queue { "1" } else { "0" },
        );
        std::env::set_var("ZAKURO_PICTURE_EFFECT", self.picture_effect.as_str());
        std::env::set_var(
            "ZAKURO_PICTURE_EFFECT_STRENGTH",
            self.effect_strength.min(100).to_string(),
        );

        let config = config_dir();
        #[cfg(target_os = "android")]
        let shader = config
            .parent()
            .unwrap_or(&config)
            .join("shaders")
            .join("custom.spv");
        #[cfg(not(target_os = "android"))]
        let shader = config.join("shaders").join("custom.spv");
        if self.picture_effect == PictureEffect::Custom && shader.is_file() {
            std::env::set_var("ZAKURO_CUSTOM_PICTURE_SHADER", shader);
        } else {
            std::env::remove_var("ZAKURO_CUSTOM_PICTURE_SHADER");
            if self.picture_effect == PictureEffect::Custom {
                log::warn!("custom picture effect selected without an imported SPIR-V shader");
            }
        }
    }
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
    /// the screens' layout and swap the game was last left in.
    pub layout: Option<Layout>,
    pub swapped: Option<bool>,
    pub frame_cap: Option<u32>,
    /// GPU backend for this title only. Unset follows Settings › Performance.
    pub gpu_backend: Option<GpuBackend>,
    /// Vulkan driver folder id under `gpu_drivers/`, or `"system"` to force the
    /// phone driver. Unset follows Settings › Performance. Install stays global.
    pub gpu_driver: Option<String>,
    /// the game's own buttons: a 3DS button, by name, to the handheld's that
    /// presses it, the others as the controls set them.
    pub buttons: BTreeMap<String, Key>,
}

/// a handheld button in a game's mapping, or none.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Key {
    A,
    B,
    X,
    Y,
    L,
    R,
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
            layout: None,
            swapped: None,
            frame_cap: None,
            gpu_backend: None,
            gpu_driver: None,
            buttons: BTreeMap::new(),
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
    pub gpu_vertices: VertexShading,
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
    /// reuse staging allocations for Vulkan texture and picture uploads.
    pub pooled_uploads: bool,
    /// defer Vulkan picture uploads that exceed the per-frame byte budget.
    pub upload_size_budget: bool,
    /// copy large Vulkan pictures to staging memory on pack workers.
    pub threaded_picture_copy: bool,
    /// shade command-list draws ahead on helper threads.
    pub shade_ahead: bool,
    /// retain unchanged Vulkan vertex arrays across batches.
    pub kept_arrays: bool,
    /// the ROM blocks earlier runs read read ahead of the game.
    pub read_ahead: bool,
    /// new shaders compiled on a thread of their own, draws going on with
    /// stand-ins meanwhile.
    pub background_shaders: bool,
    /// a draw into a picture a screen shows drawn with the generic stand-in
    /// while its own program builds, rather than left out: no pop-in, the
    /// frame slower for it, which a faster GPU than the R36S's can take.
    pub stand_ins: bool,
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
            gpu_vertices: VertexShading::Auto,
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
            pooled_uploads: false,
            upload_size_budget: false,
            threaded_picture_copy: false,
            shade_ahead: true,
            kept_arrays: true,
            read_ahead: true,
            background_shaders: true,
            stand_ins: !small,
            separable_shaders: false,
            new3ds: true,
            third_core: true,
            second_core: false,
        }
    }
}

impl Advanced {
    /// What a game runs with: per-game override, else global Settings advanced,
    /// else the title profile's, else built-in defaults.
    pub fn of(
        game: &GameSettings,
        profile: &crate::profile::Profile,
        global: &Option<Advanced>,
    ) -> Advanced {
        game.advanced
            .clone()
            .or_else(|| global.clone())
            .or_else(|| profile.advanced.clone())
            .unwrap_or_default()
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
            ("ZAKURO_THIRD_CORE", self.third_core),
            ("ZAKURO_SECOND_CORE", self.second_core),
        ] {
            if on {
                std::env::set_var(variable, "1");
            } else {
                std::env::remove_var(variable);
            }
        }
        for (variable, on) in [
            ("ZAKURO_VK_POOLED_UPLOADS", self.pooled_uploads),
            ("ZAKURO_VK_UPLOAD_SIZE_BUDGET", self.upload_size_budget),
            (
                "ZAKURO_VK_THREADED_PICTURE_COPY",
                self.threaded_picture_copy,
            ),
            ("ZAKURO_SHADE_AHEAD", self.shade_ahead),
            ("ZAKURO_KEPT_ARRAYS", self.kept_arrays),
        ] {
            std::env::set_var(variable, if on { "1" } else { "0" });
        }
        if !self.prewarm {
            log::info!("switch: shader prewarm off");
            std::env::remove_var("ZAKURO_SHADER_MANIFEST");
        }
        std::env::remove_var("ZAKURO_CPU_SHADERS");
        std::env::remove_var("ZAKURO_GPU_SHADERS");
        match self.gpu_vertices {
            VertexShading::Auto => {}
            VertexShading::Cpu => std::env::set_var("ZAKURO_CPU_SHADERS", "1"),
            VertexShading::Gpu => std::env::set_var("ZAKURO_GPU_SHADERS", "1"),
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
    use super::{Advanced, GpuBackend, PictureEffect, Settings, VertexShading, VsyncMode};

    #[test]
    fn presenter_defaults_preserve_existing_render_paths() {
        let settings: Settings = toml::from_str("gpu_backend = \"vulkan\"").unwrap();
        assert_eq!(settings.vsync, VsyncMode::Auto);
        assert!(!settings.short_vsync_queue);
        assert_eq!(settings.picture_effect, PictureEffect::None);
        assert_eq!(settings.effect_strength, 50);

        let advanced = Advanced::default();
        assert!(!advanced.pooled_uploads);
        assert!(!advanced.upload_size_budget);
        assert!(!advanced.threaded_picture_copy);
        assert!(advanced.shade_ahead);
        assert!(advanced.kept_arrays);
    }

    #[test]
    fn angle_backend_round_trips_as_a_distinct_gles_provider() {
        let settings: Settings = toml::from_str("gpu_backend = \"angle\"").unwrap();
        assert_eq!(settings.gpu_backend, GpuBackend::Angle);
        assert_eq!(settings.gpu_backend.as_str(), "angle");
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
    fn smooth_experience_hides_only_the_selected_preparing_notice() {
        let mut settings = Settings::default();
        assert!(!settings.hides_preparing_notice());
        settings.smooth_experience = true;
        assert!(settings.hides_preparing_notice());
        settings.smooth_warm = false;
        assert!(!settings.hides_preparing_notice());
    }

    #[test]
    fn vertex_shading_defaults_to_auto_and_loads_legacy_values() {
        let defaults: Advanced = toml::from_str("").unwrap();
        assert_eq!(defaults.gpu_vertices, VertexShading::Auto);

        let legacy_gpu: Advanced = toml::from_str("gpu_vertices = true").unwrap();
        let legacy_cpu: Advanced = toml::from_str("gpu_vertices = false").unwrap();
        let forced_gpu: Advanced = toml::from_str("gpu_vertices = \"gpu\"").unwrap();
        assert_eq!(legacy_gpu.gpu_vertices, VertexShading::Auto);
        assert_eq!(legacy_cpu.gpu_vertices, VertexShading::Cpu);
        assert_eq!(forced_gpu.gpu_vertices, VertexShading::Gpu);
    }
}
