//! the menu a tap of FN / Back opens: the game pauses under it; D-pad or left
//! stick moves and changes values, A picks, B or FN goes one step back (a
//! subpage to Main, Main to the game). On Android the host prefers the
//! PocketUi `PauseMenu` sheet; this GPU overlay remains for Linux handhelds
//! and as a fallback. Sheet colours match PocketUi Orchard Mist.

use std::collections::HashSet;
use std::sync::{Mutex, MutexGuard, PoisonError};

use crate::font::{rgba, Canvas};
use crate::input::{self, A, B, DOWN, LEFT, MAPPED, RIGHT, UP};
use crate::profile::Profile;
use crate::settings::{
    Advanced, Aspect, Buttons, Cursor, Dpad, GameSettings, Key, Layout, PerformanceHudMode, Power,
    RightStick, Rotation, Settings, Speed, Stick, Stretch, Widescreen, FAST_FORWARD, UNLIMITED,
};

// Orchard Mist (PocketUi.java) — pause menu sheet over the game.
const SHEET: [u8; 3] = [247, 249, 248];    // #F7F9F8 CARD
const ROW_BG: [u8; 3] = [238, 242, 240];   // #EEF2F0 BG / help well
const CHIP: [u8; 3] = [213, 221, 216];     // #D5DDD8 stroke / chip
const TEXT: [u8; 3] = [20, 17, 15];        // #14110F
const QUIET: [u8; 3] = [92, 107, 99];      // #5C6B63 muted
const ACCENT: [u8; 3] = [255, 107, 53];    // #FF6B35 apricot
const ON_ACCENT: [u8; 3] = [26, 16, 12];   // #1A100C
const RAIL: [u8; 3] = [238, 242, 240];     // mist header band
const SECTION: [u8; 3] = [92, 107, 99];    // PocketUi.section
const BAD: [u8; 3] = [184, 58, 18];        // #B83A12 DANGER
/// Stronger than peanuts Look.SCRIM so the light sheet stays readable.
const SCRIM_ALPHA: u8 = 0x99;
/// PocketUi focus tint under the apricot ring.
const FOCUS_FILL_ALPHA: u8 = 0x26;
/// Left stick → menu direction (Peanuts PadPanel.stick ON / OFF).
const STICK_ON: f32 = 0.6;
const STICK_OFF: f32 = 0.35;
const STICK_NONE: u8 = 0;
const STICK_UP: u8 = 1;
const STICK_DOWN: u8 = 2;
const STICK_LEFT: u8 = 3;
const STICK_RIGHT: u8 = 4;
/// the face sizes in the font, the list's and the small one.
const BIG: usize = 0;
const SMALL: usize = 1;
const ROW: f32 = 19.0;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Field {
    Layout,
    Aspect,
    Widescreen,
    Filter,
    Resolution,
    Smooth,
    Renderer,
    GpuDriver,
    Stretch,
    Interpolate,
    MenuBottomScreen,
    ShowPerformance,
    ShowBuilding,
    ShowSaving,
    Rotation,
    FrameCap,
    FastForward,
    Power,
    Option(usize),
    TouchSpeed,
    Cursor,
    Buttons,
    LeftStick,
    Dpad,
    RightStick,
    GameRightStick,
    ReverseTiltX,
    ReverseTiltY,
    TouchControls,
    EditControls,
    Resume,
    Advanced,
    Reset,
    Quit,
    Toggle(usize),
    FrameSkip,
    Downscale,
    Language,
    Region,
    Name,
    Restart,
    Compatible,
    Defaults,
    Back,
    /// the game's button mapping page, a 3DS button on it, and clearing it.
    Mapping,
    Map(usize),
    Unmap,
    Session(usize),
    NoSessions,
    Joining,
    Leave,
    Accept,
}

const ON_OFF: [&str; 2] = ["Off", "On"];

/// Advanced toggles: catalog key (see `settings_help`), label, setter, Off/On labels.
#[allow(clippy::type_complexity)]
const TOGGLES: [(&str, &str, fn(&mut Advanced) -> &mut bool, [&str; 2]); 40] = [
    ("skip_bottom", "Bottom screen skipping", |a| &mut a.skip_bottom, ON_OFF),
    ("fast", "Speed hacks", |a| &mut a.fast, ON_OFF),
    ("quick_checks", "Quick surface checks", |a| &mut a.quick_checks, ON_OFF),
    ("half_precision", "Half-precision color", |a| &mut a.half_precision, ON_OFF),
    ("plain_math", "Fast vertex math", |a| &mut a.plain_math, ON_OFF),
    ("tile_copies", "Depth tiles on the GPU", |a| &mut a.tile_copies, ON_OFF),
    ("gpu_clears", "Clears on the GPU", |a| &mut a.gpu_clears, ON_OFF),
    ("gpu_arrays", "Vertex arrays on the GPU", |a| &mut a.gpu_arrays, ON_OFF),
    ("trust_meshes", "Trust cached meshes", |a| &mut a.trust_meshes, ON_OFF),
    ("trust_textures", "Trust cached textures", |a| &mut a.trust_textures, ON_OFF),
    ("small_cache", "Small texture cache", |a| &mut a.small_cache, ON_OFF),
    ("cull", "Hide scenery out of view", |a| &mut a.cull, ON_OFF),
    ("gpu_drawing", "Renderer", |a| &mut a.gpu_drawing, ["Software", "GPU"]),
    ("gpu_vertices", "Vertex shading", |a| &mut a.gpu_vertices, ["CPU", "GPU"]),
    ("gpu_transfers", "Display transfers", |a| &mut a.gpu_transfers, ["CPU", "GPU"]),
    ("gpu_texture_copies", "Drawn texture copies", |a| &mut a.gpu_texture_copies, ["Memory", "GPU"]),
    ("in_place", "Drawn textures in place", |a| &mut a.in_place, ON_OFF),
    ("past_drawing", "Textures past a drawing", |a| &mut a.past_drawing, ON_OFF),
    ("etc1", "Compressed textures", |a| &mut a.etc1, ON_OFF),
    ("generic_shaders", "Generic shaders", |a| &mut a.generic_shaders, ON_OFF),
    ("generic_lighting", "Generic lighting", |a| &mut a.generic_lighting, ON_OFF),
    ("draw_ranges", "Vertex ranges", |a| &mut a.draw_ranges, ON_OFF),
    ("gpu_thread", "GPU thread", |a| &mut a.gpu_thread, ON_OFF),
    ("realtime_gpu", "Real-time GPU", |a| &mut a.realtime_gpu, ON_OFF),
    ("recompiled", "CPU", |a| &mut a.recompiled, ["Interpreter", "Recompiled"]),
    ("exact_events", "Exact event timing", |a| &mut a.exact_events, ON_OFF),
    ("prewarm", "Shader prewarm", |a| &mut a.prewarm, ON_OFF),
    ("read_ahead", "ROM read-ahead", |a| &mut a.read_ahead, ON_OFF),
    ("background_shaders", "Shader compiling", |a| &mut a.background_shaders, ["When needed", "Background"]),
    ("skip_right_eye", "Skip the right eye", |a| &mut a.skip_right_eye, ON_OFF),
    ("shown_only", "Draw only shown frames", |a| &mut a.shown_only, ON_OFF),
    ("etc1a4", "Compressed alpha textures", |a| &mut a.etc1a4, ON_OFF),
    ("new3ds", "New 3DS mode", |a| &mut a.new3ds, ON_OFF),
    ("stand_ins", "While shaders build", |a| &mut a.stand_ins, ["Leave out", "Stand-in"]),
    ("third_core", "New 3DS third core", |a| &mut a.third_core, ON_OFF),
    ("second_core", "3DS second core", |a| &mut a.second_core, ON_OFF),
    ("unlock_frame_rate", "Unlock frame rate", |a| &mut a.unlock_frame_rate, ON_OFF),
    ("aa_cap", "Cap AA upscaling", |a| &mut a.aa_cap, ON_OFF),
    ("dynamic_resolution", "Adaptive resolution", |a| &mut a.dynamic_resolution, ON_OFF),
    ("shared_shaders", "Shared shaders", |a| &mut a.shared_shaders, ON_OFF),
];

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
enum Page {
    #[default]
    Main,
    Advanced,
    Buttons,
    DownloadPlay,
}

impl Field {
    /// picked with A rather than changed with left and right.
    fn action(self) -> bool {
        matches!(
            self,
            Field::Resume
                | Field::Advanced
                | Field::Reset
                | Field::Quit
                | Field::Restart
                | Field::Compatible
                | Field::Defaults
                | Field::Back
                | Field::EditControls
                | Field::Name
                | Field::Mapping
                | Field::Unmap
                | Field::Session(_)
                | Field::Leave
                | Field::Accept
        )
    }
}

pub enum Action {
    None,
    Redraw,
    Join(zakuro_core::wireless::Mac),
    Download(zakuro_core::wireless::Mac),
    Accept,
    Leave,
    /// a setting changed, which the game takes up at once.
    Changed,
    Resume,
    Reset,
    Quit,
    /// the touch controls to move and size.
    EditControls,
    /// the owner's name to type.
    EditName,
}

/// the layouts the menu goes through, with the screens swapped or not.
const LAYOUTS: [(Layout, bool, &str); 10] = [
    (Layout::BigTop, false, "Big top"),
    (Layout::BigTop, true, "Swapped"),
    (Layout::TopOnly, false, "Top only"),
    (Layout::TopOnly, true, "Bottom only"),
    (Layout::SideBySide, false, "Side by side"),
    (Layout::BigBeside, false, "Big top, small beside"),
    (Layout::Original, false, "Original size"),
    (Layout::Overlay, false, "Overlay"),
    (Layout::Hybrid, false, "Hybrid"),
    (Layout::Custom, false, "Custom (experimental)"),
];
const WIDE: [Widescreen; 3] = [Widescreen::Auto, Widescreen::On, Widescreen::Off];
/// the languages and regions in cfg's order.
const LANGUAGES: [&str; 12] = ["Japanese", "English", "French", "German", "Italian", "Spanish", "Chinese (simplified)", "Korean", "Dutch", "Portuguese", "Russian", "Chinese (traditional)"];
const REGIONS: [&str; 7] = ["Japan", "USA", "Europe", "Australia", "China", "Korea", "Taiwan"];

#[derive(Default)]
pub struct Menu {
    pub open: bool,
    page: Page,
    cursor: usize,
    /// Reset or Quit waiting for A again.
    confirm: Option<usize>,
    last: HashSet<u16>,
    held: u32,
    /// Left-stick direction held for menu nav (hysteresis); 0 = none.
    stick_held: u8,
    said: Option<&'static str>,
}

/// Left stick (x right, y down, −1…1) as a held direction. Peanuts
/// {@code PadPanel.stick}: larger axis wins; ON / OFF hysteresis.
fn stick_direction(x: f32, y: f32, held: u8) -> u8 {
    let (ax, ay) = (x.abs(), y.abs());
    let magnitude = ax.max(ay);
    let pointed = if ax >= ay {
        if x < 0.0 { STICK_LEFT } else { STICK_RIGHT }
    } else if y < 0.0 {
        STICK_UP
    } else {
        STICK_DOWN
    };
    let along = match held {
        STICK_UP => -y,
        STICK_DOWN => y,
        STICK_LEFT => -x,
        STICK_RIGHT => x,
        _ => 0.0,
    };
    if held != STICK_NONE && along > STICK_OFF && (pointed == held || magnitude < STICK_ON) {
        return held;
    }
    if magnitude >= STICK_ON { pointed } else { STICK_NONE }
}

fn stick_key(dir: u8) -> Option<u16> {
    match dir {
        STICK_UP => Some(UP),
        STICK_DOWN => Some(DOWN),
        STICK_LEFT => Some(LEFT),
        STICK_RIGHT => Some(RIGHT),
        _ => None,
    }
}

/// whether a field does anything on this handheld: touch controls where a
/// program around the frontend gives touches, an Android app's; filling the
/// displays with a screen on each; turning a panel the frontend drives
/// itself, which an Android window does on its own; and power where the
/// launcher gives a program for it.
fn useful(field: Field) -> bool {
    match field {
        Field::TouchControls | Field::EditControls => crate::input::shared().is_some(),
        Field::Stretch | Field::MenuBottomScreen => zakuro_gpu::second_window() || zakuro_gpu::stacked(),
        Field::Rotation => crate::input::shared().is_none(),
        Field::Power => std::env::var_os("POCKET_NATIVE_POWER").is_some(),
        Field::Renderer | Field::GpuDriver => zakuro_gpu::VULKAN_BUILT,
        _ => true,
    }
}

fn sections(page: Page, profile: &Profile) -> Vec<(&'static str, Vec<Field>)> {
    let toggles = |range: std::ops::RangeInclusive<usize>| range.map(Field::Toggle).collect();
    let only = |fields: Vec<Field>| fields.into_iter().filter(|&field| useful(field)).collect();
    match page {
        Page::Main => vec![
            (
                "Picture",
                only(vec![
                    Field::Layout,
                    Field::Aspect,
                    Field::Widescreen,
                    Field::Filter,
                    Field::Resolution,
                    Field::Toggle(38),
                    Field::Downscale,
                    Field::Smooth,
                    Field::Renderer,
                    Field::GpuDriver,
                    Field::Stretch,
                    Field::Interpolate,
                    Field::MenuBottomScreen,
                    Field::ShowBuilding,
                    Field::ShowSaving,
                    Field::Rotation,
                ]),
            ),
            (
                "Speed",
                only(vec![
                    Field::FrameCap,
                    Field::FastForward,
                    Field::Power,
                    Field::ShowPerformance,
                ]),
            ),
            ("This game", (0..profile.options.len()).map(Field::Option).collect()),
            ("Controls", only(vec![Field::TouchSpeed, Field::Cursor, Field::Buttons, Field::LeftStick, Field::Dpad, Field::RightStick, Field::GameRightStick, Field::ReverseTiltX, Field::ReverseTiltY, Field::TouchControls, Field::EditControls, Field::Mapping])),
            ("Game", vec![Field::Resume, Field::Advanced, Field::Reset, Field::Quit]),
        ],
        Page::Advanced => vec![
            ("Applies at once", vec![Field::Toggle(0), Field::Toggle(29), Field::Toggle(30), Field::FrameSkip]),
            ("Speed hacks - requires restart", toggles(1..=11)),
            ("Graphics - requires restart", [toggles(12..=18), vec![Field::Toggle(31)], toggles(19..=22), vec![Field::Toggle(28), Field::Toggle(33), Field::Toggle(37), Field::Toggle(38), Field::Downscale, Field::Toggle(39)]].concat()),
            ("CPU - requires restart", [toggles(23..=24), toggles(34..=36)].concat()),
            ("Loading - requires restart", toggles(25..=27)),
            ("System - requires restart", vec![Field::Language, Field::Region, Field::Name, Field::Toggle(32)]),
            ("", vec![Field::Restart, Field::Compatible, Field::Defaults, Field::Back]),
        ],
        Page::Buttons => vec![("The handheld's button for each 3DS one", (0..MAPPED.len()).map(Field::Map).collect()), ("", vec![Field::Unmap, Field::Back])],
        Page::DownloadPlay => {
            let download = download_lock();
            match download.state {
                zakuro_core::services::dlp::Download::Searching | zakuro_core::services::dlp::Download::Lost if download.fetch == Fetch::None => {
                    let sessions: Vec<Field> = (0..download.sessions.len()).map(Field::Session).collect();
                    vec![("Nearby", if sessions.is_empty() { vec![Field::NoSessions] } else { sessions }), ("", vec![Field::Quit])]
                }
                _ if matches!(download.fetch, Fetch::Offer(_)) => vec![("", vec![Field::Accept, Field::Leave]), ("", vec![Field::Quit])],
                _ => vec![("", vec![Field::Joining, Field::Leave]), ("", vec![Field::Quit])],
            }
        }
    }
}

fn step<T: Copy + PartialEq>(values: &[T], current: T, by: isize) -> T {
    let at = values.iter().position(|&value| value == current).unwrap_or(0) as isize;
    values[(at + by).rem_euclid(values.len() as isize) as usize]
}

fn dual_panel() -> bool {
    zakuro_gpu::second_window() || zakuro_gpu::stacked()
}

fn label(field: Field, settings: &Settings, game: &GameSettings, profile: &Profile) -> (String, String) {
    let (name, value) = match field {
        Field::Layout if dual_panel() => (
            "Screen order",
            if settings.swapped {
                "Bottom on this display"
            } else {
                "Top on this display"
            }
            .into(),
        ),
        Field::Layout => {
            let named = LAYOUTS.iter().find(|(layout, swapped, _)| (*layout, *swapped) == (settings.layout, settings.swapped));
            let value = match named {
                Some((.., name)) => name.to_string(),
                None => format!("{}, swapped", LAYOUTS.iter().find(|(layout, ..)| *layout == settings.layout).map_or("", |(.., name)| name)),
            };
            ("Layout", value)
        }
        Field::Widescreen => ("Widescreen", settings.widescreen.as_str().into()),
        Field::Filter => (
            "Filter",
            if settings.filter.is_empty() {
                "Off".into()
            } else {
                crate::filters::title(&settings.filter)
            },
        ),
        Field::Aspect => (
            "Aspect ratio",
            match settings.aspect {
                Aspect::Original => "Original",
                Aspect::Integer => "Integer scale",
                Aspect::FourThree => "4:3",
                Aspect::SixteenTen => "16:10",
                Aspect::SixteenNine => "16:9",
                Aspect::Stretch => "Stretch",
                Aspect::Crop => "Crop",
            }
            .into(),
        ),
        Field::Resolution => ("Resolution", if settings.resolution == 1.0 { "Native".into() } else { format!("{}x", settings.resolution) }),
        Field::Renderer => (
            "Graphics API",
            if settings.renderer(&crate::settings::remembered_gpu(), crate::settings::crashed() != crate::settings::Crashed::No) == crate::settings::Renderer::Vulkan {
                "Vulkan".into()
            } else {
                "OpenGL ES".into()
            },
        ),
        Field::GpuDriver => {
            let chosen = settings.gpu_driver(&crate::settings::remembered_gpu(), crate::settings::crashed() != crate::settings::Crashed::No);
            let label = crate::settings::drivers(&crate::settings::drivers_dir(), false)
                .into_iter()
                .find(|(name, _)| name == chosen)
                .map(|(_, label)| label)
                .unwrap_or_else(|| chosen.to_owned());
            ("GPU driver", label)
        }
        Field::Smooth => (
            "Smooth filtering",
            if settings.smooth { "On (softer)" } else { "Off (sharp)" }.into(),
        ),
        Field::Stretch => (
            "Stretch panels",
            match settings.stretched {
                Stretch::Off => "Letterbox",
                Stretch::Top => "Top panel",
                Stretch::Bottom => "Bottom panel",
                Stretch::Both => "Both panels",
            }
            .into(),
        ),
        Field::Interpolate => ("Frame interpolation", if settings.interpolate_to == 0 { "Off".into() } else { format!("Up to {} fps", settings.interpolate_to) }),
        Field::MenuBottomScreen => ("Menu on bottom screen", if settings.menu_bottom_screen { "On" } else { "Off" }.into()),
        Field::ShowPerformance => (
            "Performance HUD mode",
            match settings.resolved_performance_hud_mode() {
                PerformanceHudMode::Off => "Off",
                PerformanceHudMode::Minimal => "Minimal",
                PerformanceHudMode::Normal => "Normal",
                PerformanceHudMode::Full => "Full",
                PerformanceHudMode::Custom => "Custom",
            }
            .into(),
        ),
        Field::ShowBuilding => ("Shader popup", if settings.show_building { "On" } else { "Off" }.into()),
        Field::ShowSaving => ("Saving popup", if settings.show_saving { "On" } else { "Off" }.into()),
        Field::Rotation => {
            let rotation = match settings.rotation {
                Rotation::Auto => "Auto",
                Rotation::Clockwise => "Clockwise",
                Rotation::CounterClockwise => "Counter clockwise",
                Rotation::Off => "Off",
            };
            ("Rotation", rotation.into())
        }
        Field::FrameCap => (
            "Frame cap",
            if settings.frame_cap == UNLIMITED {
                "Unlimited".into()
            } else {
                format!("{} fps", settings.frame_cap)
            },
        ),
        Field::FastForward => (
            "Fast forward",
            crate::settings::fast_forward_label(settings.fast_forward),
        ),
        Field::Power => ("Power", format!("{:?}", settings.power)),
        Field::Option(index) => {
            let option = &profile.options[index];
            let on = profile_option_value(settings, game, profile, &option.name, option.default);
            return (option.name.clone(), option.values[on as usize].clone());
        }
        Field::TouchSpeed => ("Touch cursor speed", format!("{:?}", settings.touch_speed)),
        Field::Cursor => ("Touch cursor", format!("{:?}", settings.cursor)),
        Field::Buttons => ("A/B layout", format!("{:?}", settings.buttons)),
        Field::LeftStick => (
            "Left stick",
            match settings.left_stick {
                Stick::CirclePad => "Circle pad",
                Stick::Dpad => "D-pad",
                Stick::Touch => "Touch cursor",
            }
            .into(),
        ),
        Field::Dpad => {
            let dpad = match settings.dpad {
                Dpad::Dpad => "D-pad",
                Dpad::CirclePad => "Circle pad",
                Dpad::Touch => "Touch cursor",
            };
            ("D-pad", dpad.into())
        }
        Field::RightStick => ("Right stick", if settings.right_stick == RightStick::CStick { "C-stick" } else { "Touch cursor" }.into()),
        Field::GameRightStick => (
            "Right stick for this game",
            match game.right_stick {
                Some(RightStick::CStick) => "C-stick".into(),
                Some(RightStick::Cursor) => "Touch cursor".into(),
                None if settings.right_stick == RightStick::CStick => "Default (C-stick)".into(),
                None => "Default (touch cursor)".into(),
            },
        ),
        Field::ReverseTiltX => ("Reverse tilt X", if settings.reverse_tilt_x { "On" } else { "Off" }.into()),
        Field::ReverseTiltY => ("Reverse tilt Y", if settings.reverse_tilt_y { "On" } else { "Off" }.into()),
        Field::TouchControls => (
            "Touch controls",
            match settings.touch_controls {
                crate::settings::TouchControls::Auto => "Auto",
                crate::settings::TouchControls::On => "On",
                crate::settings::TouchControls::Off => "Off",
            }
            .into(),
        ),
        Field::EditControls => ("Edit / map touch controls", "→".into()),
        Field::Resume => ("Resume", String::new()),
        Field::Advanced => ("Advanced settings", "→".into()),
        Field::Reset => ("Reset", String::new()),
        Field::Quit => ("Quit", String::new()),
        Field::Toggle(index) => {
            let (_key, name, setting, values) = TOGGLES[index];
            let mut advanced = Advanced::of(game, profile, &settings.advanced);
            return (name.to_owned(), values[*setting(&mut advanced) as usize].to_owned());
        }
        Field::FrameSkip => {
            let skip = Advanced::of(game, profile, &settings.advanced).frame_skip;
            ("Frame skip", if skip == 0 { "Off".into() } else { format!("Up to {skip}") })
        }
        Field::Downscale => {
            let percent = crate::pacing::clamp_downscale(Advanced::of(game, profile, &settings.advanced).dynamic_downscale);
            ("Downscale", format!("{percent}%"))
        }
        Field::Language => (
            "Language",
            game.language.map(|language| LANGUAGES.get(language as usize).copied().unwrap_or("?").to_owned())
                .unwrap_or_else(|| {
                    let language = settings.language.unwrap_or(
                        zakuro_core::services::cfg::LANGUAGE_ENGLISH,
                    );
                    format!(
                        "Default ({})",
                        LANGUAGES.get(language as usize).copied().unwrap_or("?")
                    )
                }),
        ),
        Field::Region => (
            "Region",
            game.region
                .map(|region| REGIONS.get(region as usize).copied().unwrap_or("?").to_owned())
                .unwrap_or_else(|| {
                    settings.region.map_or_else(
                        || "Default".into(),
                        |region| format!(
                            "Default ({})",
                            REGIONS.get(region as usize).copied().unwrap_or("?")
                        ),
                    )
                }),
        ),
        Field::Name => ("Your name", settings.name.clone()),
        Field::Restart => ("Restart game", String::new()),
        Field::Compatible => ("Most compatible", String::new()),
        Field::Defaults => ("Reset to defaults", String::new()),
        Field::Back => ("Back", String::new()),
        Field::Mapping => ("Button mapping", if game.buttons.is_empty() { "→".into() } else { "Changed →".into() }),
        Field::Map(index) => {
            let name = MAPPED[index].0;
            return (format!("3DS {name}"), game.buttons.get(name).map_or("Default".into(), |&key| key_name(key).into()));
        }
        Field::Unmap => ("Every button as it was", String::new()),
        Field::Session(index) => {
            return match download_lock().sessions.get(index) {
                Some((session, _)) => (session.title.clone(), session.player.clone()),
                None => Default::default(),
            };
        }
        Field::NoSessions => ("Nobody is hosting", String::new()),
        Field::Joining => {
            let download = download_lock();
            let state = match (download.fetch, download.state) {
                (Fetch::Asking, _) => "Asking the host".into(),
                (Fetch::Getting(done, size), _) => format!("Downloading {}%", done * 100 / size.max(1)),
                (_, zakuro_core::services::dlp::Download::Joining) => "Joining".into(),
                (_, zakuro_core::services::dlp::Download::Joined) => "Waiting for the host".into(),
                _ => "Starting".into(),
            };
            return (if download.joined.is_empty() { "Download Play".into() } else { download.joined.clone() }, state);
        }
        Field::Leave if download_lock().fetch != Fetch::None => ("Cancel", String::new()),
        Field::Leave => ("Leave", String::new()),
        Field::Accept => {
            let download = download_lock();
            let Fetch::Offer(size) = download.fetch else { return Default::default() };
            return (format!("Download {}", download.joined), format!("{} MB", size.div_ceil(1_000_000)));
        }
    };
    (name.to_owned(), value)
}

fn profile_option_value(
    settings: &Settings,
    game: &GameSettings,
    profile: &Profile,
    name: &str,
    profile_default: bool,
) -> bool {
    let global = profile
        .title_id
        .map(|title_id| crate::profile::option_key(title_id, name))
        .and_then(|key| settings.profile_options.get(&key).copied());
    game.options
        .get(name)
        .copied()
        .or(global)
        .unwrap_or(profile_default)
}

fn save_advanced_override(game: &mut GameSettings, advanced: Advanced, key: &str) {
    if game.advanced.is_none() {
        game.advanced_defaults = crate::game_settings::ADVANCED
            .iter()
            .filter(|(candidate, _, _)| *candidate != key)
            .map(|(candidate, _, _)| (*candidate).to_owned())
            .collect();
    } else {
        game.advanced_defaults.remove(key);
    }
    game.advanced = Some(advanced);
}

fn change(field: Field, by: isize, settings: &mut Settings, game: &mut GameSettings, profile: &Profile) {
    match field {
        // Dual-screen / DualStack: only swap order is live; single-panel layouts
        // need Secondary display Off (Android) so both screens share one window.
        Field::Layout if dual_panel() => {
            if by != 0 {
                settings.swapped = !settings.swapped;
            }
        }
        Field::Layout => {
            let at = LAYOUTS.iter().position(|(layout, swapped, _)| (*layout, *swapped) == (settings.layout, settings.swapped));
            let at = at.or_else(|| LAYOUTS.iter().position(|(layout, ..)| *layout == settings.layout)).unwrap_or(0) as isize;
            let (layout, swapped, _) = LAYOUTS[(at + by).rem_euclid(LAYOUTS.len() as isize) as usize];
            (settings.layout, settings.swapped) = (layout, swapped);
        }
        Field::Aspect => settings.aspect = step(&Aspect::ALL, settings.aspect, by),
        Field::Widescreen => settings.widescreen = step(&WIDE, settings.widescreen, by),
        Field::Filter => {
            let choices = crate::filters::choices();
            let names: Vec<&str> = choices.iter().map(|(_, value)| value.as_str()).collect();
            let current = if settings.filter.is_empty() { "off" } else { settings.filter.as_str() };
            let at = names.iter().position(|&name| name == current).unwrap_or(0) as isize;
            let next = names[(at + by).rem_euclid(names.len() as isize) as usize];
            settings.filter = if next == "off" { String::new() } else { next.to_owned() };
        }
        Field::Resolution => {
            settings.resolution = step(&crate::settings::resolutions(), settings.resolution, by)
        }
        Field::Renderer => {
            let vulkan = settings.renderer(&crate::settings::remembered_gpu(), crate::settings::crashed() != crate::settings::Crashed::No) == crate::settings::Renderer::Vulkan;
            settings.renderer = Some(if vulkan {
                crate::settings::Renderer::Gles
            } else {
                crate::settings::Renderer::Vulkan
            });
        }
        Field::GpuDriver => {
            let names: Vec<String> = crate::settings::drivers(&crate::settings::drivers_dir(), false)
                .into_iter()
                .map(|(name, _)| name)
                .collect();
            let current = settings.gpu_driver(&crate::settings::remembered_gpu(), crate::settings::crashed() != crate::settings::Crashed::No).to_owned();
            let at = names.iter().position(|name| name == &current).unwrap_or(0) as isize;
            let next = (at + by).rem_euclid(names.len() as isize) as usize;
            settings.gpu_driver = Some(names[next].clone());
        }
        Field::Smooth => settings.smooth = !settings.smooth,
        Field::Stretch => {
            let at = Stretch::ALL.iter().position(|&stretch| stretch == settings.stretched).unwrap_or(0) as isize;
            settings.stretched = Stretch::ALL[(at + by).rem_euclid(Stretch::ALL.len() as isize) as usize];
        }
        Field::Interpolate => settings.interpolate_to = step(&[0, 30, 60], settings.interpolate_to, by),
        Field::MenuBottomScreen => settings.menu_bottom_screen = !settings.menu_bottom_screen,
        Field::ShowPerformance => {
            let modes = [
                PerformanceHudMode::Off,
                PerformanceHudMode::Minimal,
                PerformanceHudMode::Normal,
                PerformanceHudMode::Full,
                PerformanceHudMode::Custom,
            ];
            let current = settings.resolved_performance_hud_mode();
            let at = modes.iter().position(|&mode| mode == current).unwrap_or(0) as isize;
            let mode = modes[(at + by).rem_euclid(modes.len() as isize) as usize];
            settings.performance_hud_mode = Some(mode);
            settings.show_performance = mode != PerformanceHudMode::Off;
        }
        Field::ShowBuilding => settings.show_building = !settings.show_building,
        Field::ShowSaving => settings.show_saving = !settings.show_saving,
        Field::Rotation => settings.rotation = step(&[Rotation::Auto, Rotation::Clockwise, Rotation::CounterClockwise, Rotation::Off], settings.rotation, by),
        Field::FrameCap => {
            settings.frame_cap = step(
                &crate::pacing::caps(zakuro_gpu::refresh_rate()),
                settings.frame_cap,
                by,
            )
        }
        Field::FastForward => {
            settings.fast_forward = step(FAST_FORWARD, settings.fast_forward, by)
        }
        Field::Power => settings.power = step(&[Power::Saver, Power::Balanced, Power::Performance], settings.power, by),
        Field::Option(index) => {
            let option = &profile.options[index];
            let on = profile_option_value(settings, game, profile, &option.name, option.default);
            game.options.insert(option.name.clone(), !on);
        }
        Field::TouchSpeed => settings.touch_speed = step(&[Speed::Slow, Speed::Normal, Speed::Fast], settings.touch_speed, by),
        Field::Cursor => settings.cursor = step(&[Cursor::Auto, Cursor::Shown, Cursor::Hidden], settings.cursor, by),
        Field::Buttons => settings.buttons = step(&[Buttons::Nintendo, Buttons::Xbox], settings.buttons, by),
        Field::LeftStick => settings.left_stick = step(&[Stick::CirclePad, Stick::Dpad, Stick::Touch], settings.left_stick, by),
        Field::Dpad => settings.dpad = step(&[Dpad::Dpad, Dpad::CirclePad, Dpad::Touch], settings.dpad, by),
        Field::RightStick => settings.right_stick = step(&[RightStick::Cursor, RightStick::CStick], settings.right_stick, by),
        Field::GameRightStick => {
            game.right_stick = step(
                &[None, Some(RightStick::CStick), Some(RightStick::Cursor)],
                game.right_stick,
                by,
            );
        }
        Field::ReverseTiltX => settings.reverse_tilt_x = !settings.reverse_tilt_x,
        Field::ReverseTiltY => settings.reverse_tilt_y = !settings.reverse_tilt_y,
        Field::TouchControls => {
            settings.touch_controls = step(
                &[
                    crate::settings::TouchControls::Auto,
                    crate::settings::TouchControls::On,
                    crate::settings::TouchControls::Off,
                ],
                settings.touch_controls,
                by,
            )
        }
        Field::Toggle(index) => {
            let mut advanced = Advanced::of(game, profile, &settings.advanced);
            let setting = (TOGGLES[index].2)(&mut advanced);
            *setting = !*setting;
            save_advanced_override(game, advanced, TOGGLES[index].0);
        }
        Field::FrameSkip => {
            let mut advanced = Advanced::of(game, profile, &settings.advanced);
            advanced.frame_skip = step(&[0, 1, 2, 3], advanced.frame_skip, by);
            save_advanced_override(game, advanced, "frame_skip");
        }
        Field::Downscale => {
            let mut advanced = Advanced::of(game, profile, &settings.advanced);
            let steps: Vec<u32> = crate::pacing::downscale_steps().collect();
            advanced.dynamic_downscale = step(&steps, crate::pacing::clamp_downscale(advanced.dynamic_downscale), by);
            save_advanced_override(game, advanced, "dynamic_downscale");
        }
        Field::Language => {
            let language = game.language.unwrap_or(settings.language.unwrap_or(
                zakuro_core::services::cfg::LANGUAGE_ENGLISH,
            ));
            game.language = Some((language as isize + by).rem_euclid(LANGUAGES.len() as isize) as u8);
        }
        Field::Region => {
            let region = game.region.unwrap_or(settings.region.unwrap_or(
                zakuro_core::services::cfg::REGION_USA,
            ));
            game.region = Some((region as isize + by).rem_euclid(REGIONS.len() as isize) as u8);
        }
        Field::Compatible => {
            game.advanced = Some(Advanced::compatible(Advanced::of(game, profile, &settings.advanced)));
            game.advanced_defaults.clear();
        }
        Field::Defaults => {
            game.advanced = None;
            game.advanced_defaults.clear();
        }
        Field::Map(index) => {
            let name = MAPPED[index].0;
            let choices = [
                None,
                Some(Key::A),
                Some(Key::B),
                Some(Key::X),
                Some(Key::Y),
                Some(Key::L),
                Some(Key::R),
                Some(Key::L2),
                Some(Key::R2),
                Some(Key::Select),
                Some(Key::Start),
                Some(Key::Off),
            ];
            match step(&choices, game.buttons.get(name).copied(), by) {
                Some(key) => game.buttons.insert(name.to_owned(), key),
                None => game.buttons.remove(name),
            };
        }
        Field::Unmap => game.buttons.clear(),
        Field::Session(_) | Field::NoSessions | Field::Joining | Field::Leave | Field::Accept => {}
        Field::Resume
        | Field::Advanced
        | Field::Reset
        | Field::Quit
        | Field::Restart
        | Field::Back
        | Field::EditControls
        | Field::Name
        | Field::Mapping => {}
    }
}

/// Help under the list. Shared settings come from `settings_help`; menu-only
/// actions stay here.
fn help(field: Field, profile: &Profile) -> &str {
    use crate::copy as copy;
    match field {
        Field::Layout if dual_panel() => copy::get("layout.dual").unwrap(),
        Field::Layout => copy::get("layout").unwrap(),
        Field::Aspect => copy::get("aspect").unwrap(),
        Field::Widescreen => copy::get("widescreen").unwrap(),
        Field::Filter => copy::get("filter").unwrap(),
        Field::Resolution => copy::get("resolution").unwrap(),
        Field::Smooth => copy::get("smooth").unwrap(),
        Field::Renderer => copy::get("renderer").unwrap(),
        Field::GpuDriver => copy::get("gpu_driver").unwrap(),
        Field::Stretch => copy::get("stretched").unwrap(),
        Field::Interpolate => copy::get("interpolate_to").unwrap(),
        Field::MenuBottomScreen => copy::get("menu_bottom_screen").unwrap(),
        Field::ShowPerformance => copy::get("show_performance").unwrap(),
        Field::ShowBuilding => copy::get("show_building").unwrap(),
        Field::ShowSaving => copy::get("show_saving").unwrap(),
        Field::Rotation => copy::get("rotation").unwrap(),
        Field::FrameCap => copy::get("frame_cap").unwrap(),
        Field::FastForward => copy::get("fast_forward").unwrap(),
        Field::Power => copy::get("power").unwrap(),
        Field::Option(index) => &profile.options[index].help,
        Field::TouchSpeed => copy::get("touch_speed").unwrap(),
        Field::Cursor => copy::get("cursor").unwrap(),
        Field::Buttons => copy::get("buttons").unwrap(),
        Field::LeftStick => copy::get("left_stick").unwrap(),
        Field::Dpad => copy::get("dpad").unwrap(),
        Field::RightStick => copy::get("right_stick").unwrap(),
        Field::GameRightStick => copy::get("right_stick").unwrap(),
        Field::ReverseTiltX => copy::get("reverse_tilt_x").unwrap(),
        Field::ReverseTiltY => copy::get("reverse_tilt_y").unwrap(),
        Field::TouchControls => copy::get("touch_controls").unwrap(),
        Field::EditControls => copy::get("edit_controls").unwrap(),
        Field::Resume => copy::get("menu.resume").unwrap(),
        Field::Advanced => copy::get("menu.advanced").unwrap(),
        Field::Reset => copy::get("menu.reset").unwrap(),
        Field::Quit => {
            if cfg!(target_os = "android") {
                copy::get("menu.quit.android").unwrap()
            } else {
                copy::get("menu.quit.linux").unwrap()
            }
        }
        Field::Toggle(index) => copy::advanced(TOGGLES[index].0),
        Field::FrameSkip => copy::get("frame_skip").unwrap(),
        Field::Downscale => copy::get("dynamic_downscale").unwrap(),
        Field::Language => copy::get("language").unwrap(),
        Field::Region => copy::get("region").unwrap(),
        Field::Name => copy::get("name").unwrap(),
        Field::Restart => copy::get("menu.restart").unwrap(),
        Field::Compatible => copy::get("menu.compatible").unwrap(),
        Field::Defaults => copy::get("menu.defaults").unwrap(),
        Field::Back => copy::get("menu.back").unwrap(),
        Field::Mapping => copy::get("menu.mapping").unwrap(),
        Field::Map(_) => copy::get("button").unwrap(),
        Field::Unmap => copy::get("menu.unmap").unwrap(),
        Field::Session(_) => "A game nearby that Download Play can join.",
        Field::NoSessions => "Nobody nearby is hosting Download Play.",
        Field::Joining => "Download Play is joining or waiting.",
        Field::Leave => "Leave this Download Play session.",
        Field::Accept => "Download the child from the host.",
    }
}

/// a handheld button as the mapping page names it.
fn key_name(key: Key) -> &'static str {
    match key {
        Key::A => "A",
        Key::B => "B",
        Key::X => "X",
        Key::Y => "Y",
        Key::L => "L",
        Key::R => "R",
        Key::L2 => "L2",
        Key::R2 => "R2",
        Key::Select => "Select",
        Key::Start => "Start",
        Key::Off => "Off",
    }
}

/// text cut short with "..." to be no wider than width.
fn shortened(canvas: &Canvas, face: usize, text: &str, width: f32) -> String {
    let mut text = text.to_owned();
    if canvas.measure(face, &text) <= width {
        return text;
    }
    while !text.is_empty() && canvas.measure(face, &format!("{}...", text.trim_end())) > width {
        text.pop();
    }
    format!("{}...", text.trim_end())
}

/// text broken into lines no wider than width.
fn wrap(canvas: &Canvas, face: usize, text: &str, width: f32) -> Vec<String> {
    let mut lines: Vec<String> = Vec::new();
    for word in text.split_whitespace() {
        match lines.last_mut() {
            Some(line) if canvas.measure(face, &format!("{line} {word}")) <= width => {
                line.push(' ');
                line.push_str(word);
            }
            _ => lines.push(word.to_owned()),
        }
    }
    lines
}

struct ListRow {
    y: f32,
    field: Option<(usize, Field)>,
    text: &'static str,
}

/// One list layout drives both drawing and touch hit-testing, including the
/// selected-row scroll offset and the fixed help/footer space.
fn row_layout(page: Page, profile: &Profile, cursor: usize) -> (Vec<ListRow>, f32, f32, f32, f32) {
    let mut rows = Vec::new();
    let (mut y, mut index, mut selected) = (0.0, 0, 0.0);
    for (section, fields) in sections(page, profile) {
        y += 3.0;
        if !section.is_empty() {
            rows.push(ListRow { y, field: None, text: section });
            y += ROW;
        }
        if fields.is_empty() {
            rows.push(ListRow { y, field: None, text: "Nothing to set for this game" });
            y += ROW;
        }
        for field in fields {
            if index == cursor {
                selected = y;
            }
            rows.push(ListRow { y, field: Some((index, field)), text: "" });
            (y, index) = (y + ROW, index + 1);
        }
    }
    let help_top = 464.0 - 66.0;
    let (top, height) = (16.0 + 41.0, help_top - 4.0 - (16.0 + 41.0));
    let scroll = (selected + ROW - height).max(0.0);
    (rows, top, height, scroll, help_top)
}

fn row_screen_y(row: &ListRow, top: f32, height: f32, scroll: f32) -> Option<f32> {
    let y = row.y - scroll;
    (y >= 0.0 && y + ROW <= height).then_some(top + y)
}

impl Menu {
    pub fn show(&mut self) {
        (self.open, self.page, self.confirm, self.stick_held) = (true, Page::Main, None, STICK_NONE);
    }

    pub fn download_play(&mut self) {
        (self.open, self.page, self.cursor, self.confirm, self.said) = (true, Page::DownloadPlay, 0, None, None);
    }

    pub fn say(&mut self, said: &'static str) {
        self.said = Some(said);
    }

    /// back from the advanced settings to the entry that opened them.
    fn back(&mut self, profile: &Profile) -> Action {
        let from = match self.page {
            Page::Buttons => Field::Mapping,
            _ => Field::Advanced,
        };
        let fields: Vec<Field> = sections(Page::Main, profile).into_iter().flat_map(|(_, fields)| fields).collect();
        (self.page, self.confirm) = (Page::Main, None);
        self.cursor = fields.iter().position(|&field| field == from).unwrap_or(0);
        Action::Redraw
    }

    /// B, FN, or Android Back while the menu is open: cancel a confirm, pop a
    /// subpage to Main, or resume the game from Main (peanuts one-step back).
    pub fn step_back(&mut self, profile: &Profile) -> Action {
        if self.confirm.take().is_some() {
            return Action::Redraw;
        }
        if self.page == Page::DownloadPlay {
            return Action::Quit;
        }
        if self.page != Page::Main {
            return self.back(profile);
        }
        self.open = false;
        Action::Resume
    }

    fn activate(&mut self, field: Field, settings: &mut Settings, game: &mut GameSettings, profile: &Profile) -> Action {
        match field {
            Field::Resume => {
                self.open = false;
                Action::Resume
            }
            Field::Advanced => {
                (self.page, self.cursor) = (Page::Advanced, 0);
                Action::Redraw
            }
            Field::Mapping => {
                (self.page, self.cursor) = (Page::Buttons, 0);
                Action::Redraw
            }
            Field::Back => self.back(profile),
            Field::EditControls => {
                self.open = false;
                Action::EditControls
            }
            Field::Quit if self.page == Page::DownloadPlay => Action::Quit,
            Field::Reset | Field::Quit | Field::Restart if self.confirm != Some(self.cursor) => {
                self.confirm = Some(self.cursor);
                Action::Redraw
            }
            Field::Reset | Field::Restart => Action::Reset,
            Field::Name => Action::EditName,
            Field::Quit => Action::Quit,
            Field::Session(index) => match download_lock().sessions.get(index) {
                Some((session, true)) => Action::Join(session.host),
                Some((session, false)) => Action::Download(session.host),
                None => Action::None,
            },
            Field::Leave => Action::Leave,
            Field::Accept => Action::Accept,
            field => {
                change(field, 1, settings, game, profile);
                Action::Changed
            }
        }
    }

    /// A touch in the menu's 640x480 panel coordinates. Labels focus a row;
    /// its value side advances settings, while action rows use the same
    /// activation and confirmation path as the A button.
    pub fn touch(&mut self, x: f32, y: f32, settings: &mut Settings, game: &mut GameSettings, profile: &Profile) -> Action {
        if !self.open {
            return Action::None;
        }
        let fields: Vec<Field> = sections(self.page, profile).into_iter().flat_map(|(_, fields)| fields).collect();
        if fields.is_empty() {
            return Action::None;
        }
        self.cursor = self.cursor.min(fields.len() - 1);
        let (rows, top, height, scroll, _) = row_layout(self.page, profile, self.cursor);
        if !(128.0..=512.0).contains(&x) || y < top || y >= top + height {
            return Action::None;
        }
        let Some((index, field)) = rows.iter().find_map(|row| {
            let row_y = row_screen_y(row, top, height, scroll)?;
            ((y >= row_y) && (y < row_y + ROW)).then_some(row.field).flatten()
        }) else {
            return Action::None;
        };
        if self.cursor != index {
            self.cursor = index;
            self.confirm = None;
        }
        if field.action() {
            return self.activate(field, settings, game, profile);
        }
        if x >= 320.0 {
            change(field, 1, settings, game, profile);
            Action::Changed
        } else {
            Action::Redraw
        }
    }

    /// Keys and left-stick axes this frame. D-pad and stick share the same
    /// move / change / hold-repeat path (stick via Peanuts-style hysteresis).
    pub fn input_with_calibration(
        &mut self,
        keys: &HashSet<u16>,
        axes: &[i32; 8],
        settings: &mut Settings,
        game: &mut GameSettings,
        profile: &Profile,
        calibrated: bool,
    ) -> Action {
        self.stick_held = stick_direction(
            input::stick_with_calibration(axes[0], calibrated),
            input::stick_with_calibration(axes[1], calibrated),
            self.stick_held,
        );
        let mut keys = keys.clone();
        if let Some(key) = stick_key(self.stick_held) {
            keys.insert(key);
        }
        let direction = [UP, DOWN, LEFT, RIGHT].into_iter().find(|key| keys.contains(key));
        self.held = if direction.is_some_and(|key| self.last.contains(&key)) { self.held + 1 } else { 0 };
        let repeat = self.held == 0 || (self.held >= 18 && self.held.is_multiple_of(5));
        let pressed = |key: u16| keys.contains(&key) && !self.last.contains(&key);
        let (a, b) = (pressed(A), pressed(B));
        self.last = keys.clone();
        let fields: Vec<Field> = sections(self.page, profile).into_iter().flat_map(|(_, fields)| fields).collect();
        if fields.is_empty() {
            return Action::None;
        }
        self.cursor = self.cursor.min(fields.len() - 1);
        let field = fields[self.cursor];
        match direction.filter(|_| repeat) {
            Some(UP) | Some(DOWN) => {
                let by = if direction == Some(UP) { fields.len() - 1 } else { 1 };
                (self.cursor, self.confirm) = ((self.cursor + by) % fields.len(), None);
                return Action::Redraw;
            }
            Some(key) if !field.action() => {
                change(field, if key == LEFT { -1 } else { 1 }, settings, game, profile);
                return Action::Changed;
            }
            _ => {}
        }
        if b {
            return self.step_back(profile);
        }
        if !a {
            return Action::None;
        }
        self.activate(field, settings, game, profile)
    }

    pub fn draw(&self, canvas: &mut Canvas, settings: &Settings, game: &GameSettings, profile: &Profile, title: &str) {
        // Scrim over the paused game; mist card matches launcher Settings.
        canvas.fill([0.0, 0.0, 640.0, 480.0], rgba([0, 0, 0], SCRIM_ALPHA));
        let (x0, y0, x1, y1) = (120.0, 16.0, 520.0, 464.0);
        canvas.fill([x0, y0, x1, y1], rgba(SHEET, 255));
        canvas.outline([x0, y0, x1, y1], 2.0, rgba(CHIP, 255));
        // Header band + apricot hairline (PocketUi card header).
        canvas.fill([x0 + 1.0, y0 + 1.0, x1 - 1.0, y0 + 37.0], rgba(RAIL, 255));
        canvas.fill([x0 + 1.0, y0 + 36.0, x1 - 1.0, y0 + 38.0], rgba(ACCENT, 255));
        let (heading, state) = match self.page {
            Page::Main => ("Settings", "Paused"),
            Page::Advanced => ("Advanced", "This game"),
            Page::Buttons => ("Buttons", "This game"),
        Page::DownloadPlay => ("Download Play", ""),
        };
        canvas.fill([x0 + 11.0, y0 + 8.0, x0 + 44.0, y0 + 27.0], rgba(CHIP, 255));
        canvas.fill([x0 + 14.0, y0 + 11.0, x0 + 41.0, y0 + 24.0], rgba(ACCENT, 255));
        canvas.text(SMALL, "3DS", x0 + 27.5 + canvas.measure(SMALL, "3DS") / 2.0, y0 + 11.0, rgba(ON_ACCENT, 255), true);
        canvas.text(BIG, heading, x0 + 51.0, y0 + 5.0, rgba(TEXT, 255), false);
        let left = x0 + 51.0 + canvas.measure(BIG, heading) + 10.0;
        if self.page == Page::Main {
            let version = concat!("v", env!("CARGO_PKG_VERSION"));
            let vw = canvas.measure(SMALL, version) + 12.0;
            canvas.fill([x0 + 51.0, y0 + 22.0, x0 + 51.0 + vw, y0 + 34.0], rgba(CHIP, 255));
            canvas.text(SMALL, version, x0 + 57.0, y0 + 23.0, rgba(TEXT, 255), false);
        }
        let state = format!(" · {state}");
        let title = shortened(canvas, SMALL, title, x1 - 14.0 - left - canvas.measure(SMALL, &state));
        canvas.text(SMALL, &format!("{title}{state}"), x1 - 14.0, y0 + 12.0, rgba(QUIET, 255), true);
        if let Some(said) = self.said {
            canvas.text(SMALL, said, 320.0, 448.0, rgba(BAD, 255), true);
        }

        // Headings and fields; touch uses the same row coordinates.
        let (rows, top, height, scroll, help_top) = row_layout(self.page, profile, self.cursor);
        let content_height = rows.last().map_or(0.0, |row| row.y + ROW);
        let more = match (scroll > 0.0, content_height - scroll > height) {
            (true, true) => "↑ ↓",
            (true, false) => "↑",
            (false, true) => "↓",
            (false, false) => "",
        };
        canvas.text(SMALL, more, (x0 + x1) / 2.0 + 6.0, y1 - 21.0, rgba(SECTION, 255), false);
        for row in rows {
            let Some(y) = row_screen_y(&row, top, height, scroll) else { continue };
            let Some((index, field)) = row.field else {
                let empty = row.text.starts_with("Nothing");
                if !empty {
                    let heading = row.text.to_ascii_uppercase();
                    canvas.fill([x0 + 14.0, y + 6.0, x0 + 17.0, y + 9.0], rgba(ACCENT, 255));
                    canvas.fill([x0 + 29.0 + canvas.measure(SMALL, &heading), y + 14.0, x1 - 16.0, y + 15.0], rgba(CHIP, 255));
                    canvas.text(SMALL, &heading, x0 + 24.0, y, rgba(SECTION, 255), false);
                } else {
                    canvas.text(SMALL, row.text, x0 + 22.0, y, rgba(QUIET, 255), false);
                }
                continue;
            };
            let selected = index == self.cursor;
            if selected {
                canvas.fill([x0 + 9.0, y - 1.0, x1 - 9.0, y + 18.0], rgba(ACCENT, FOCUS_FILL_ALPHA));
                canvas.outline([x0 + 9.0, y - 1.0, x1 - 9.0, y + 18.0], 2.0, rgba(ACCENT, 255));
            }
            let (name, value) = label(field, settings, game, profile);
            if self.confirm == Some(index) {
                let ask = match field {
                    Field::Quit => "Quit? Unsaved progress is lost",
                    Field::Restart => "Restart? Unsaved progress is lost",
                    _ => "Reset? Unsaved progress is lost",
                };
                canvas.text(BIG, ask, x0 + 27.0, y, rgba(BAD, 255), false);
                canvas.text(SMALL, "A again", x1 - 18.0, y + 2.0, rgba(BAD, 255), true);
            } else {
                let name = shortened(canvas, BIG, &name, 190.0);
                canvas.text(BIG, &name, x0 + 27.0, y, rgba(TEXT, 255), false);
                if !value.is_empty() {
                    let value = shortened(canvas, BIG, &value, 124.0);
                    let value = if selected && field == Field::Layout { format!("< {value} >") } else { value };
                    if selected {
                        let pill_width = (canvas.measure(BIG, &value) + 14.0).min(150.0);
                        canvas.fill([x1 - 17.0 - pill_width, y, x1 - 17.0, y + 17.0], rgba(ROW_BG, 255));
                        canvas.outline([x1 - 17.0 - pill_width, y, x1 - 17.0, y + 17.0], 1.0, rgba(CHIP, 255));
                        canvas.text(BIG, &value, x1 - 24.0, y, rgba(ACCENT, 255), true);
                    } else {
                        canvas.text(BIG, &value, x1 - 18.0, y, rgba(QUIET, 255), true);
                    }
                }
            }
        }
        canvas.fill([x0 + 10.0, help_top, x1 - 10.0, y1 - 31.0], rgba(ROW_BG, 255));
        canvas.outline([x0 + 10.0, help_top, x1 - 10.0, y1 - 31.0], 1.0, rgba(CHIP, 255));
        let fields: Vec<Field> = sections(self.page, profile).into_iter().flat_map(|(_, fields)| fields).collect();
        if let Some(&field) = fields.get(self.cursor) {
            let blurb = help(field, profile).to_owned();
            let lines = wrap(canvas, SMALL, &blurb, x1 - x0 - 28.0);
            for (line, text) in lines.iter().take(2).enumerate() {
                canvas.text(SMALL, text, x0 + 14.0, help_top + 4.0 + line as f32 * 16.0, rgba(TEXT, 255), false);
            }
        }
        canvas.fill([x0 + 10.0, y1 - 27.0, x1 - 10.0, y1 - 26.0], rgba(CHIP, 255));
        canvas.fill([x0 + 13.0, y1 - 23.0, x0 + 26.0, y1 - 8.0], rgba(ACCENT, 255));
        canvas.text(SMALL, "A", x0 + 19.5 + canvas.measure(SMALL, "A") / 2.0, y1 - 22.0, rgba(ON_ACCENT, 255), true);
        canvas.text(SMALL, "Select", x0 + 31.0, y1 - 21.0, rgba(QUIET, 255), false);
        canvas.fill([x0 + 77.0, y1 - 23.0, x0 + 90.0, y1 - 8.0], rgba(ACCENT, 255));
        canvas.text(SMALL, "B", x0 + 83.5 + canvas.measure(SMALL, "B") / 2.0, y1 - 22.0, rgba(ON_ACCENT, 255), true);
        canvas.text(SMALL, "Back", x0 + 95.0, y1 - 21.0, rgba(QUIET, 255), false);
        canvas.text(SMALL, "Stick / D-pad  move · Left/right  change", x1 - 14.0, y1 - 21.0, rgba(QUIET, 255), true);
    }
}

/// Rounded Orchard Mist chip (PocketUi card fill + stroke) for toasts over the game.
fn mist_chip(canvas: &mut Canvas, left: f32, top: f32, right: f32, bottom: f32) {
    let height = (bottom - top).max(1.0);
    let radius = (height * 0.5).min(12.0);
    let fill = rgba(SHEET, 235);
    let stroke = rgba(CHIP, 255);
    canvas.fill([left + radius, top, right - radius, bottom], fill);
    canvas.fill([left, top + radius, right, bottom - radius], fill);
    canvas.disc([left + radius, top + radius], radius, fill);
    canvas.disc([right - radius, top + radius], radius, fill);
    canvas.disc([left + radius, bottom - radius], radius, fill);
    canvas.disc([right - radius, bottom - radius], radius, fill);
    // Apricot accent bar, same cue as PocketUi focus / CTA.
    let bar_top = top + radius.min(6.0);
    let bar_bottom = bottom - radius.min(6.0);
    if bar_bottom > bar_top + 2.0 {
        canvas.fill([left + 3.0, bar_top, left + 6.0, bar_bottom], rgba(ACCENT, 255));
    }
    canvas.outline([left, top, right, bottom], 1.0, stroke);
}

fn mist_chip_label(canvas: &mut Canvas, text: &str, left: f32, top: f32, right_align: bool, width: f32) {
    let pad_x = 14.0;
    let pad_y = 8.0;
    let text_w = canvas.measure(BIG, text);
    let chip_w = text_w + pad_x * 2.0 + 4.0;
    let chip_h = 28.0;
    let (x0, x1) = if right_align {
        let right = width - 8.0;
        (right - chip_w, right)
    } else {
        (left, left + chip_w)
    };
    mist_chip(canvas, x0, top, x1, top + chip_h);
    let text_x = if right_align {
        x1 - pad_x
    } else {
        x0 + pad_x + 4.0
    };
    canvas.text(BIG, text, text_x, top + pad_y - 1.0, rgba(TEXT, 255), right_align);
}

/// the screen a start shows while it builds the shaders the game's list
/// and the kit's precache list hold, how many of how many and about how
/// long is left, before the game itself.
pub fn preparing(canvas: &mut Canvas, (width, height): (u32, u32), done: usize, total: usize, remaining: Option<std::time::Duration>, loading: bool) {
    let (width, height) = (width as f32, height as f32);
    let [logo_width, logo_height] = Canvas::logo_size();
    let card_w = (width * 0.72).clamp(280.0, 420.0);
    let card_h = 132.0;
    let stack_h = logo_height + 12.0 + card_h;
    let stack_top = ((height - stack_h) / 2.0).round();
    let x0 = ((width - card_w) / 2.0).round();
    let y0 = stack_top + logo_height + 12.0;
    let x1 = x0 + card_w;
    let y1 = y0 + card_h;
    // Soft scrim so the light card stays readable over any game art.
    canvas.fill([0.0, 0.0, width, height], rgba([20, 17, 15], 110));
    canvas.logo(
        ((width - logo_width) / 2.0).round(),
        stack_top,
        rgba(SHEET, 255),
    );
    mist_chip(canvas, x0, y0, x1, y1);

    let centred = |canvas: &mut Canvas, size: usize, text: &str, y: f32, color: [u8; 3]| {
        canvas.text(
            size,
            text,
            x0 + (card_w - canvas.measure(size, text)) / 2.0,
            y,
            rgba(color, 255),
            false,
        )
    };
    centred(
        canvas,
        BIG,
        if loading {
            crate::copy::get("overlay.preparing.title.loading").unwrap()
        } else {
            crate::copy::get("overlay.preparing.title.building").unwrap()
        },
        y0 + 16.0,
        TEXT,
    );
    let bar_left = x0 + 24.0;
    let bar_right = x1 - 24.0;
    let bar_top = y0 + 42.0;
    canvas.fill([bar_left, bar_top, bar_right, bar_top + 10.0], rgba(ROW_BG, 255));
    canvas.outline([bar_left, bar_top, bar_right, bar_top + 10.0], 1.0, rgba(CHIP, 255));
    canvas.fill(
        [
            bar_left,
            bar_top,
            bar_left + (bar_right - bar_left) * done as f32 / total.max(1) as f32,
            bar_top + 10.0,
        ],
        rgba(ACCENT, 255),
    );
    let count = match remaining.map(|time| time.as_secs()) {
        Some(seconds @ 60..) => format!("{done} of {total}, about {} min left", seconds.div_ceil(60)),
        Some(seconds) => format!("{done} of {total}, about {} s left", seconds.max(1)),
        None => format!("{done} of {total}"),
    };
    centred(canvas, SMALL, &count, bar_top + 16.0, QUIET);
    if loading {
        centred(
            canvas,
            SMALL,
            crate::copy::get("overlay.preparing.hint.loading").unwrap(),
            bar_top + 36.0,
            QUIET,
        );
        centred(
            canvas,
            SMALL,
            crate::copy::get("overlay.preparing.skip.loading").unwrap(),
            bar_top + 54.0,
            TEXT,
        );
    } else {
        centred(
            canvas,
            SMALL,
            crate::copy::get("overlay.preparing.hint.building").unwrap(),
            bar_top + 36.0,
            QUIET,
        );
        centred(
            canvas,
            SMALL,
            crate::copy::get("overlay.preparing.skip.building").unwrap(),
            bar_top + 54.0,
            TEXT,
        );
    }
}

/// Top-corner notices while the game runs (shader build / saving / hotkey).
/// FPS, battery and clock live on the Performance HUD pill instead.
#[derive(PartialEq)]
pub struct Status {
    /// what a hotkey just did, at the top.
    pub note: Option<&'static str>,
    /// how many shaders are still building, at the top left, and how many
    /// of the generic stand-ins of how many, a first run's long build.
    building: Option<(usize, (usize, usize))>,
    /// the game writing its saves, at the top right, for the power to stay
    /// on until they reached the card.
    pub saving: bool,
}

impl Status {
    /// none when the settings show nothing.
    pub fn now(settings: &Settings, _fps: u32, note: Option<&'static str>, building: Option<(usize, (usize, usize))>, saving: bool) -> Option<Status> {
        let status = Status {
            note,
            building: building.filter(|_| settings.show_building),
            saving: saving && settings.show_saving,
        };
        (note.is_some() || status.building.is_some() || status.saving).then_some(status)
    }

    pub fn draw(&self, canvas: &mut Canvas, (width, height): (u32, u32)) {
        let (width, _height) = (width as f32, height as f32);
        if let Some(note) = self.note {
            let text_w = canvas.measure(BIG, note);
            let chip_w = text_w + 32.0;
            let left = ((width - chip_w) / 2.0).round();
            mist_chip(canvas, left, 8.0, left + chip_w, 36.0);
            canvas.text(BIG, note, left + 16.0, 15.0, rgba(TEXT, 255), false);
        }
        if let Some((building, (stand_ins, of))) = self.building {
            // the generic shaders a first run, or the first after an update,
            // builds for every game, which take longest: said apart
            let building_label = crate::copy::get("overlay.building_shaders").unwrap();
            let line = if stand_ins > 0 {
                format!(
                    "First-run graphics {}/{of}, shaders ({building})",
                    of.saturating_sub(stand_ins)
                )
            } else {
                format!("{building_label} ({building})")
            };
            mist_chip_label(canvas, &line, 8.0, 8.0, false, width);
        }
        if self.saving {
            mist_chip_label(
                canvas,
                crate::copy::get("overlay.saving").unwrap(),
                0.0,
                8.0,
                true,
                width,
            );
        }
    }
}

/// the battery's percentage, from whichever power supply is the battery:
/// battery on the R36S, named another way on others, Knulli's among them.
static DOWNLOAD: Mutex<DownloadPlay> = Mutex::new(DownloadPlay { state: zakuro_core::services::dlp::Download::Searching, sessions: Vec::new(), joined: String::new(), fetch: Fetch::None });

struct DownloadPlay {
    state: zakuro_core::services::dlp::Download,
    sessions: Vec<(zakuro_core::services::dlp::Session, bool)>,
    joined: String,
    fetch: Fetch,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Fetch {
    None,
    Asking,
    Offer(u64),
    Getting(u64, u64),
}

fn download_lock() -> MutexGuard<'static, DownloadPlay> {
    DOWNLOAD.lock().unwrap_or_else(PoisonError::into_inner)
}

/// where Download Play is and what it found; true when the page changed.
pub fn set_download(state: zakuro_core::services::dlp::Download, sessions: Vec<(zakuro_core::services::dlp::Session, bool)>, joined: &str, fetch: Fetch) -> bool {
    let mut download = download_lock();
    let changed = download.state != state || download.sessions != sessions || download.joined != joined || download.fetch != fetch;
    download.state = state;
    download.sessions = sessions;
    download.joined = joined.to_owned();
    download.fetch = fetch;
    changed
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::font::Font;

    /// every field's help fits the two lines under the list.
    #[test]
    fn the_help_fits_its_two_lines() {
        let font = Font::load();
        let canvas = Canvas::new(&font, (640, 480));
        let profile = Profile::default();
        let long: Vec<String> = [Page::Main, Page::Advanced, Page::Buttons]
            .into_iter()
            .flat_map(|page| sections(page, &profile).into_iter().flat_map(|(_, fields)| fields))
            .filter_map(|field| {
                let lines = wrap(&canvas, SMALL, help(field, &profile), 400.0 - 28.0);
                (lines.is_empty() || lines.len() > 2).then(|| format!("{field:?}: {lines:?}"))
            })
            .collect();
        assert!(long.is_empty(), "{long:#?}");
    }

    #[test]
    fn toggle_keys_are_in_the_shared_help_catalog() {
        for (key, ..) in TOGGLES {
            assert!(
                crate::copy::get(key).is_some(),
                "TOGGLES key {key} missing from copy catalog"
            );
        }
    }

    /// every toggle is on the advanced page, once: one added to TOGGLES
    /// needs a place in a section.
    #[test]
    fn every_toggle_has_its_place() {
        let fields: Vec<Field> = sections(Page::Advanced, &Profile::default()).into_iter().flat_map(|(_, fields)| fields).collect();
        for index in 0..TOGGLES.len() {
            let count = fields.iter().filter(|&&field| field == Field::Toggle(index)).count();
            assert_eq!(count, 1, "{} is in the advanced settings {count} times", TOGGLES[index].1);
        }
    }

    #[test]
    fn a_long_name_is_cut_short_to_fit() {
        let font = Font::load();
        let canvas = Canvas::new(&font, (640, 480));
        let name = "Mario & Luigi: Bowser's Inside Story + Bowser Jr.'s Journey";
        let short = shortened(&canvas, SMALL, name, 200.0);
        assert!(short.ends_with("...") && canvas.measure(SMALL, &short) <= 200.0, "{short}");
        assert_eq!(shortened(&canvas, SMALL, "Pokémon Omega Ruby", 200.0), "Pokémon Omega Ruby");
    }

    #[test]
    fn row_labels_and_values_fit_their_columns() {
        let font = Font::load();
        let canvas = Canvas::new(&font, (640, 480));
        let (settings, game, profile) = (Settings::default(), GameSettings::default(), Profile::default());
        for page in [Page::Main, Page::Advanced, Page::Buttons] {
            for field in sections(page, &profile).into_iter().flat_map(|(_, fields)| fields) {
                let (name, value) = label(field, &settings, &game, &profile);
                let name = shortened(&canvas, BIG, &name, 190.0);
                assert!(canvas.measure(BIG, &name) <= 190.0, "{field:?}: {name}");
                if !value.is_empty() {
                    let value = shortened(&canvas, BIG, &value, 124.0);
                    assert!(canvas.measure(BIG, &value) <= 124.0, "{field:?}: {value}");
                    if field == Field::Layout {
                        assert!(canvas.measure(BIG, &format!("< {value} >")) <= 150.0);
                    }
                }
            }
        }
    }

    /// and so does the help of every profile's options.
    #[test]
    fn the_profiles_help_fits_too() {
        let font = Font::load();
        let canvas = Canvas::new(&font, (640, 480));
        let titles = std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("../titles");
        for entry in std::fs::read_dir(titles).unwrap() {
            let path = entry.unwrap().path().join("profile.toml");
            let Ok(text) = std::fs::read_to_string(&path) else { continue };
            let profile: Profile = toml::from_str(&text).unwrap();
            for option in &profile.options {
                let lines = wrap(&canvas, SMALL, &option.help, 400.0 - 28.0);
                assert!(lines.len() <= 2, "{}: {lines:?}", path.display());
            }
        }
    }

    /// a 3DS button steps through the handheld's, back to default, and back
    /// on the page lands on the row that opened it.
    #[test]
    fn the_button_page_maps_and_goes_back() {
        let (mut settings, mut game, profile) = (Settings::default(), GameSettings::default(), Profile::default());
        change(Field::Map(0), 1, &mut settings, &mut game, &profile);
        assert_eq!(game.buttons.get("A"), Some(&Key::A));
        change(Field::Map(0), -1, &mut settings, &mut game, &profile);
        change(Field::Map(0), -1, &mut settings, &mut game, &profile);
        assert_eq!(game.buttons.get("A"), Some(&Key::Off));
        change(Field::Unmap, 1, &mut settings, &mut game, &profile);
        assert!(game.buttons.is_empty());
        let mut menu = Menu { page: Page::Buttons, ..Menu::default() };
        menu.back(&profile);
        let fields: Vec<Field> = sections(Page::Main, &profile).into_iter().flat_map(|(_, fields)| fields).collect();
        assert_eq!(fields[menu.cursor], Field::Mapping);
    }

    #[test]
    fn new_3ds_mapping_and_game_stick_override_are_available() {
        let (mut settings, mut game, profile) =
            (Settings::default(), GameSettings::default(), Profile::default());
        change(Field::Map(6), 1, &mut settings, &mut game, &profile);
        assert_eq!(game.buttons.get("ZL"), Some(&Key::A));
        change(Field::GameRightStick, 1, &mut settings, &mut game, &profile);
        assert_eq!(game.right_stick, Some(RightStick::CStick));
        change(Field::GameRightStick, 1, &mut settings, &mut game, &profile);
        assert_eq!(game.right_stick, Some(RightStick::Cursor));
    }

    /// FN / Android Back must pop one page like B, not skip straight to resume.
    #[test]
    fn step_back_pops_subpages_then_resumes() {
        let profile = Profile::default();
        let mut menu = Menu { open: true, page: Page::Advanced, ..Menu::default() };
        assert!(matches!(menu.step_back(&profile), Action::Redraw));
        assert!(menu.open);
        assert_eq!(menu.page, Page::Main);
        assert!(matches!(menu.step_back(&profile), Action::Resume));
        assert!(!menu.open);
    }

    #[test]
    fn the_new_display_switches_change() {
        let (mut settings, mut game, profile) = (Settings::default(), GameSettings::default(), Profile::default());
        change(Field::MenuBottomScreen, 1, &mut settings, &mut game, &profile);
        change(Field::ShowPerformance, 1, &mut settings, &mut game, &profile);
        assert!(settings.menu_bottom_screen);
        assert!(settings.show_performance);
        assert_eq!(
            settings.resolved_performance_hud_mode(),
            PerformanceHudMode::Minimal
        );
        change(Field::MenuBottomScreen, 1, &mut settings, &mut game, &profile);
        change(Field::ShowPerformance, -1, &mut settings, &mut game, &profile);
        assert!(!settings.menu_bottom_screen);
        assert!(!settings.show_performance);
    }

    #[test]
    fn touch_focuses_changes_and_confirms_actions() {
        let (mut settings, mut game, profile) = (Settings::default(), GameSettings::default(), Profile::default());
        let mut menu = Menu { open: true, ..Menu::default() };

        let (rows, top, _, scroll, _) = row_layout(Page::Main, &profile, menu.cursor);
        let aspect = rows.iter().find(|row| row.field == Some((1, Field::Aspect))).unwrap();
        assert!(matches!(menu.touch(200.0, top + aspect.y - scroll + 8.0, &mut settings, &mut game, &profile), Action::Redraw));
        assert_eq!(menu.cursor, 1);
        assert_eq!(settings.aspect, Aspect::Original);

        let (rows, top, _, scroll, _) = row_layout(Page::Main, &profile, menu.cursor);
        let aspect = rows.iter().find(|row| row.field == Some((1, Field::Aspect))).unwrap();
        assert!(matches!(menu.touch(450.0, top + aspect.y - scroll + 8.0, &mut settings, &mut game, &profile), Action::Changed));
        assert_eq!(settings.aspect, Aspect::Integer);

        let fields: Vec<Field> = sections(Page::Main, &profile).into_iter().flat_map(|(_, fields)| fields).collect();
        let reset = fields.iter().position(|&field| field == Field::Reset).unwrap();
        menu.cursor = reset;
        let (rows, top, _, scroll, _) = row_layout(Page::Main, &profile, reset);
        let reset_row = rows.iter().find(|row| row.field == Some((reset, Field::Reset))).unwrap();
        let y = top + reset_row.y - scroll + 8.0;
        assert!(matches!(menu.touch(200.0, y, &mut settings, &mut game, &profile), Action::Redraw));
        assert_eq!(menu.confirm, Some(reset));
        assert!(matches!(menu.touch(200.0, y, &mut settings, &mut game, &profile), Action::Reset));
    }

    #[test]
    fn stick_hysteresis_matches_peanuts_thresholds() {
        assert_eq!(stick_direction(0.0, 0.0, STICK_NONE), STICK_NONE);
        assert_eq!(stick_direction(0.0, -0.7, STICK_NONE), STICK_UP);
        assert_eq!(stick_direction(0.0, -0.4, STICK_UP), STICK_UP); // still held under ON, over OFF
        assert_eq!(stick_direction(0.0, -0.2, STICK_UP), STICK_NONE);
        assert_eq!(stick_direction(0.8, 0.1, STICK_NONE), STICK_RIGHT);
        assert_eq!(stick_direction(-0.1, 0.8, STICK_NONE), STICK_DOWN);
    }

    #[test]
    fn left_stick_moves_and_changes_like_dpad() {
        let (mut settings, mut game, profile) = (Settings::default(), GameSettings::default(), Profile::default());
        let mut menu = Menu { open: true, ..Menu::default() };
        let empty = HashSet::new();
        let mut axes = [0; 8];
        // Push stick down past ON (y positive = down).
        axes[1] = (0.75 * input::STICK) as i32;
        assert!(matches!(
            menu.input_with_calibration(&empty, &axes, &mut settings, &mut game, &profile, false),
            Action::Redraw
        ));
        assert_eq!(menu.cursor, 1);
        // Neutralize stick so next press is fresh; then push right to change Aspect.
        axes[1] = 0;
        let _ = menu.input_with_calibration(
            &empty,
            &axes,
            &mut settings,
            &mut game,
            &profile,
            false,
        );
        axes[0] = (0.75 * input::STICK) as i32;
        assert!(matches!(
            menu.input_with_calibration(&empty, &axes, &mut settings, &mut game, &profile, false),
            Action::Changed
        ));
        assert_eq!(settings.aspect, Aspect::Integer);
    }
}
