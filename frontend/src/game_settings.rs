//! The Android launcher and the in-game menu share this game's settings file.

use std::path::{Path, PathBuf};

use serde_json::{json, Value};

use crate::profile::{self, Profile};
use crate::settings::{
    self, Advanced, Aspect, Buttons, Cursor, Dpad, GameSettings, GpuBackend, Key, Layout, Power,
    RightStick, SecondaryDisplay, Settings, Speed, Stick, Stretch, TouchControls, FRAME_CAPS,
};

#[derive(Clone)]
struct Choice {
    label: String,
    value: String,
}

fn choice(label: impl Into<String>, value: impl Into<String>) -> Choice {
    Choice {
        label: label.into(),
        value: value.into(),
    }
}

/// Matches the in-game Advanced menu: only a few advanced flags apply live;
/// language / region / resolution / the rest need a game restart.
fn requires_restart(id: &str) -> bool {
    match id {
        "language" | "region" | "gpu_backend" | "gpu_driver" | "global:resolution"
        | "advanced-reset" | "global:advanced-reset" => true,
        _ if id.starts_with("advanced:") => advanced_key_needs_restart(&id["advanced:".len()..]),
        _ if id.starts_with("global:advanced:") => {
            advanced_key_needs_restart(&id["global:advanced:".len()..])
        }
        _ => false,
    }
}

/// Installed custom Vulkan drivers under `files/gpu_drivers/<id>/` (id, label).
fn installed_gpu_drivers(internal: &Path) -> Vec<(String, String)> {
    let root = internal.join("gpu_drivers");
    let Ok(entries) = std::fs::read_dir(&root) else {
        return Vec::new();
    };
    let mut out = Vec::new();
    for entry in entries.flatten() {
        let path = entry.path();
        if !path.is_dir() {
            continue;
        }
        let Some(id) = path.file_name().and_then(|name| name.to_str()) else {
            continue;
        };
        if id.starts_with('.') {
            continue;
        }
        let meta_path = path.join("meta.json");
        let Ok(raw) = std::fs::read_to_string(&meta_path) else {
            continue;
        };
        let Ok(meta) = serde_json::from_str::<Value>(&raw) else {
            continue;
        };
        let library = meta
            .get("libraryName")
            .and_then(|value| value.as_str())
            .unwrap_or("");
        if library.is_empty() || !path.join(library).is_file() {
            continue;
        }
        let name = meta
            .get("name")
            .and_then(|value| value.as_str())
            .unwrap_or(id);
        let version = meta
            .get("driverVersion")
            .and_then(|value| value.as_str())
            .unwrap_or("");
        let label = if version.is_empty() {
            name.to_owned()
        } else {
            format!("{name} ({version})")
        };
        out.push((id.to_owned(), label));
    }
    out.sort_by(|a, b| a.0.cmp(&b.0));
    out
}

/// Resolve the Settings driver id against installed folders; unknown → system.
fn sanitize_driver_id(id: &str, installed: &[(String, String)]) -> String {
    if id.is_empty() || id == "system" {
        return "system".into();
    }
    if installed.iter().any(|(candidate, _)| candidate == id) {
        id.to_owned()
    } else {
        "system".into()
    }
}

/// Effective GPU backend and driver id for the next game start.
/// `global_gpu_driver` is the Settings pick (`system` or an installed folder id).
pub fn resolve_gpu(
    folder: &Path,
    internal: &Path,
    global_gpu_driver: &str,
) -> Result<(String, String), String> {
    let game: GameSettings = settings::load(&game_settings_path(folder));
    let global: Settings = settings::load(&internal.join("config").join("settings.toml"));
    let installed = installed_gpu_drivers(internal);
    let backend = game
        .gpu_backend
        .unwrap_or(global.gpu_backend)
        .as_str()
        .to_owned();
    let driver = match game.gpu_driver.as_deref() {
        None => sanitize_driver_id(global_gpu_driver, &installed),
        Some(id) => sanitize_driver_id(id, &installed),
    };
    Ok((backend, driver))
}

fn advanced_key_needs_restart(key: &str) -> bool {
    !matches!(
        key,
        "skip_bottom" | "skip_right_eye" | "shown_only" | "frame_skip"
    )
}

fn row(
    section: &str,
    id: &str,
    label: &str,
    value: impl Into<String>,
    follows_default: bool,
    choices: Vec<Choice>,
) -> Value {
    json!({
        "section": section,
        "id": id,
        "label": label,
        "value": value.into(),
        "followsDefault": follows_default,
        "requiresRestart": requires_restart(id),
        "help": setting_help(id),
        "choices": choices.into_iter().map(|choice| json!({"label": choice.label, "value": choice.value})).collect::<Vec<_>>(),
    })
}

/// Short blurbs for the Java pause sheet and second-display explain panel.
/// Keep in step with `menu::help` / `menu::TOGGLES` without matching every word.
fn setting_help(id: &str) -> &'static str {
    if let Some(key) = id.strip_prefix("advanced:") {
        return advanced_help(key);
    }
    // Pause / game sheets use both bare ids and `global:` for shared Settings.
    let key = id.strip_prefix("global:").unwrap_or(id);
    match key {
        "screens" => {
            "Off keeps both screens on the main panel. Bottom or Top sends that screen to the companion display."
        }
        "layout" => "Where the screens go on the main panel when Secondary display is Off.",
        "aspect" => {
            "Shape of the screens: original, integer, ratios, stretch to fill, or crop."
        }
        "stretched" => {
            "With a screen on each display: letterbox to keep shape, or stretch panels to fill."
        }
        "resolution" => "How sharp the 3D is drawn. Higher uses more GPU. Restart after changing.",
        "smooth" => "Filters pixels when scaling. Off keeps sharp (sometimes uneven) pixels.",
        "interpolate_to" => "Fills in frames between the game's, up to 30 or 60 a second.",
        "menu_bottom_screen" => "Puts the paused menu on the bottom screen when a second display is available.",
        "show_performance" => "Live FPS, frame bars, 1% low, temp, battery and clock while playing.",
        "show_building" => "Top-left notice while new shaders build. Off hides it; they still build.",
        "show_saving" => "Top-right Saving notice so you keep power on until writes finish.",
        "frame_cap" => "Max frames shown a second. Lower lasts longer and runs cooler.",
        "power" => "CPU and GPU speed. Performance is fastest and warmest; Saver lasts longest.",
        "touch_speed" => "Touch-cursor mode only: how fast the right stick moves the bottom-screen pointer.",
        "cursor" => "Touch-cursor mode: show the pointer. Auto hides on two screens until you move it.",
        "buttons" => "Nintendo or Xbox face-button layout for the same physical pads.",
        "left_stick" => "Circle pad by default, or D-pad / touch cursor on one-stick handhelds.",
        "dpad" => "D-pad, circle pad, or touch cursor. FN+Select (or L3+Select) cycles this in game.",
        "right_stick" => {
            "Default C-stick (L2/R2 = ZL/ZR). Touch cursor for bottom-screen pointing; R3 toggles."
        }
        "reverse_tilt_x" => {
            "Touch-cursor mode: hold L2 + right stick to tilt. On reverses left/right."
        }
        "reverse_tilt_y" => {
            "Touch-cursor mode: hold L2 + right stick to tilt. On reverses up/down."
        }
        "touch-controls" | "touch_controls" => {
            "On-screen pad with C-stick, ZL and ZR. Auto hides while a gamepad is used."
        }
        "language" => "Console language the game is told. Games without it pick their own.",
        "region" => "Console region the game is told. Another region's dump may want its own.",
        "gpu_backend" => "How 3D is drawn. Auto uses OpenGL ES on Android today.",
        "gpu_driver" => "Vulkan driver for the next start when the backend is Vulkan.",
        _ if id.starts_with("option:") => "Profile option for this title. Default follows the profile.",
        _ if id.starts_with("button:") => {
            "Handheld button that presses this 3DS button. Default follows the A/B layout."
        }
        _ => "Default follows the global setting, this game's profile, or built-in defaults.",
    }
}

fn advanced_help(key: &str) -> &'static str {
    match key {
        "skip_bottom" => {
            "Draws the bottom screen less often while it stands still. Try Off if it flickers or goes black."
        }
        "skip_right_eye" => {
            "Skips the right-eye picture (2D never shows it). Try Off if the top screen flickers."
        }
        "frame_skip" => {
            "Most frames left out in a row while behind. Off is smoother and slower."
        }
        "shown_only" => {
            "Skips frames the frame cap never shows. Try Off if it stutters."
        }
        "fast" => {
            "Master switch for the speed hacks below. Off first when a game looks wrong."
        }
        "quick_checks" => {
            "Checks pictures at a few spots only. Try Off if old pictures linger after a scene change."
        }
        "half_precision" => {
            "Faster GPU color math. Try Off for banding, wrong colors or speckles."
        }
        "plain_math" => {
            "Faster shape math. Try Off if shapes stretch, vanish or turn black."
        }
        "tile_copies" => {
            "Moves depth between buffers on the GPU. Try Off if shadows or outlines go wrong."
        }
        "gpu_clears" => {
            "Clears whole buffers on the GPU. Try Off for leftover pictures or black screens."
        }
        "gpu_arrays" => {
            "Keeps shapes in GPU memory. Try Off if shapes flicker or break apart."
        }
        "trust_meshes" => {
            "Reuses shapes briefly without rereading. Try Off if menus flicker or lag."
        }
        "trust_textures" => {
            "Reuses textures briefly without rereading. Try Off if a texture is late to change."
        }
        "small_cache" => {
            "Keeps fewer textures to save memory. Try Off if busy scenes stutter."
        }
        "cull" => {
            "Skips big off-screen shapes. Try Off if things pop in at the edges."
        }
        "gpu_drawing" => {
            "GPU is for play. Software is far too slow — use it only to tell GPU glitches apart."
        }
        "gpu_vertices" => "Where shapes are shaded. Try CPU if shapes are wrong (slower).",
        "gpu_transfers" => {
            "How pictures reach the screens. Try CPU for garbage or the wrong picture."
        }
        "gpu_texture_copies" => {
            "Drawn pictures reused as textures. Try Memory if it freezes or reflections look wrong."
        }
        "in_place" => {
            "Reads those pictures without copying. Try Off for upside-down or shifted effects."
        }
        "past_drawing" => {
            "Fills a texture past its picture with the edge. Try Off for streaks or missing glow."
        }
        "etc1" => {
            "Leaves compressed textures to the GPU. Try Off for blocky or wrong colors."
        }
        "etc1a4" => {
            "Keeps see-through compressed textures compressed. Try Off if a title is slower than expected."
        }
        "generic_shaders" => {
            "One program for every draw. Slower, but no new builds. Try On for hitches."
        }
        "generic_lighting" => {
            "Same idea for lit draws only — very slow on weak GPUs. Try On only for light-change hitches."
        }
        "draw_ranges" => {
            "Reads only the vertices a draw uses. Try Off if shapes are missing or broken."
        }
        "gpu_thread" => {
            "Draws on its own core. Try Off for intermittent crashes or glitches (slower)."
        }
        "realtime_gpu" => {
            "Time continues while the GPU draws, as on console. Try On if timing runs too fast."
        }
        "recompiled" => {
            "Recompiled is for play. Interpreter is far too slow — use it to isolate recompiler crashes."
        }
        "exact_events" => {
            "Runs code up to each event's exact time. Try On for freezes or stuttery sound."
        }
        "prewarm" => {
            "Builds this game's known shaders at start. Try Off if it will not start."
        }
        "read_ahead" => {
            "Reads recently loaded ROM parts ahead. Try Off if loading stalls."
        }
        "background_shaders" => {
            "Background builds shaders with a stand-in. Try When needed for brief glitches."
        }
        "stand_ins" => {
            "Stand-in draws new things plainly while shaders build. Leave out keeps frames faster."
        }
        "separable_shaders" => {
            "Builds shader stages separately. Try Off if graphics glitch after a change."
        }
        "new3ds" => {
            "On by default: New 3DS memory and features for titles that have a New mode. Off if slower or wrong."
        }
        "third_core" => {
            "On by default: third CPU core on its own thread. Helps on 6+ cores; try Off on 4-core devices."
        }
        "second_core" => {
            "Second 3DS core on its own thread. Often even; try On for a slow title."
        }
        _ => "Speed or graphics switch for this game. Most need a restart.",
    }
}

fn game_settings_path(folder: &Path) -> PathBuf {
    folder.join("data").join("settings.toml")
}

fn title_profile(folder: &Path, titles: &Path) -> Profile {
    folder
        .file_name()
        .and_then(|name| name.to_str())
        .and_then(|name| u64::from_str_radix(name, 16).ok())
        .and_then(|title_id| profile::find(titles, title_id))
        .unwrap_or_default()
}

/// Resolve Azahar-style secondary display: `config/one-screen` means Off;
/// otherwise Top/Bottom follow the saved setting, with per-game swap as a hint
/// when the setting is still the default Bottom.
fn effective_secondary(
    internal: &Path,
    global: &Settings,
    game: &GameSettings,
) -> SecondaryDisplay {
    if internal.join("config").join("one-screen").is_file()
        || global.secondary_display == SecondaryDisplay::Off
    {
        return SecondaryDisplay::Off;
    }
    if global.secondary_display == SecondaryDisplay::Top {
        return SecondaryDisplay::Top;
    }
    // Bottom (default dual): honour an explicit per-game swap as Top.
    if game.swapped == Some(true) {
        SecondaryDisplay::Top
    } else {
        SecondaryDisplay::Bottom
    }
}

fn sync_one_screen_flag(internal: &Path, secondary: SecondaryDisplay) -> Result<(), String> {
    let flag = internal.join("config").join("one-screen");
    match secondary {
        SecondaryDisplay::Off => {
            if let Some(parent) = flag.parent() {
                std::fs::create_dir_all(parent).map_err(|error| error.to_string())?;
            }
            std::fs::File::create(&flag).map_err(|error| error.to_string())?;
        }
        SecondaryDisplay::Bottom | SecondaryDisplay::Top => {
            let _ = std::fs::remove_file(&flag);
        }
    }
    Ok(())
}

fn layouts() -> [(Layout, bool, &'static str, &'static str); 7] {
    [
        (Layout::BigTop, false, "big-top", "Big top"),
        (Layout::BigTop, true, "swapped", "Swapped"),
        (Layout::TopOnly, false, "top-only", "Top only"),
        (Layout::TopOnly, true, "bottom-only", "Bottom only"),
        (Layout::SideBySide, false, "side-by-side", "Side by side"),
        (
            Layout::BigBeside,
            false,
            "big-beside",
            "Big top, small beside",
        ),
        (Layout::Original, false, "original", "Original size"),
    ]
}

fn advanced_value(advanced: &Advanced, name: &str) -> Option<String> {
    Some(match name {
        "skip_bottom" => advanced.skip_bottom.to_string(),
        "skip_right_eye" => advanced.skip_right_eye.to_string(),
        "frame_skip" => advanced.frame_skip.to_string(),
        "shown_only" => advanced.shown_only.to_string(),
        "fast" => advanced.fast.to_string(),
        "quick_checks" => advanced.quick_checks.to_string(),
        "half_precision" => advanced.half_precision.to_string(),
        "plain_math" => advanced.plain_math.to_string(),
        "tile_copies" => advanced.tile_copies.to_string(),
        "gpu_clears" => advanced.gpu_clears.to_string(),
        "gpu_arrays" => advanced.gpu_arrays.to_string(),
        "trust_meshes" => advanced.trust_meshes.to_string(),
        "trust_textures" => advanced.trust_textures.to_string(),
        "small_cache" => advanced.small_cache.to_string(),
        "cull" => advanced.cull.to_string(),
        "gpu_drawing" => advanced.gpu_drawing.to_string(),
        "gpu_vertices" => advanced.gpu_vertices.to_string(),
        "gpu_transfers" => advanced.gpu_transfers.to_string(),
        "gpu_texture_copies" => advanced.gpu_texture_copies.to_string(),
        "in_place" => advanced.in_place.to_string(),
        "past_drawing" => advanced.past_drawing.to_string(),
        "etc1" => advanced.etc1.to_string(),
        "etc1a4" => advanced.etc1a4.to_string(),
        "generic_shaders" => advanced.generic_shaders.to_string(),
        "generic_lighting" => advanced.generic_lighting.to_string(),
        "draw_ranges" => advanced.draw_ranges.to_string(),
        "gpu_thread" => advanced.gpu_thread.to_string(),
        "realtime_gpu" => advanced.realtime_gpu.to_string(),
        "recompiled" => advanced.recompiled.to_string(),
        "exact_events" => advanced.exact_events.to_string(),
        "prewarm" => advanced.prewarm.to_string(),
        "read_ahead" => advanced.read_ahead.to_string(),
        "background_shaders" => advanced.background_shaders.to_string(),
        "stand_ins" => advanced.stand_ins.to_string(),
        "separable_shaders" => advanced.separable_shaders.to_string(),
        "new3ds" => advanced.new3ds.to_string(),
        "third_core" => advanced.third_core.to_string(),
        "second_core" => advanced.second_core.to_string(),
        _ => return None,
    })
}

fn set_advanced(advanced: &mut Advanced, name: &str, value: &str) -> bool {
    if name == "frame_skip" {
        let Ok(parsed) = value.parse::<u32>() else {
            return false;
        };
        if parsed > 3 {
            return false;
        }
        advanced.frame_skip = parsed;
        return true;
    }
    let Ok(parsed) = value.parse::<bool>() else {
        return false;
    };
    let target = match name {
        "skip_bottom" => &mut advanced.skip_bottom,
        "skip_right_eye" => &mut advanced.skip_right_eye,
        "shown_only" => &mut advanced.shown_only,
        "fast" => &mut advanced.fast,
        "quick_checks" => &mut advanced.quick_checks,
        "half_precision" => &mut advanced.half_precision,
        "plain_math" => &mut advanced.plain_math,
        "tile_copies" => &mut advanced.tile_copies,
        "gpu_clears" => &mut advanced.gpu_clears,
        "gpu_arrays" => &mut advanced.gpu_arrays,
        "trust_meshes" => &mut advanced.trust_meshes,
        "trust_textures" => &mut advanced.trust_textures,
        "small_cache" => &mut advanced.small_cache,
        "cull" => &mut advanced.cull,
        "gpu_drawing" => &mut advanced.gpu_drawing,
        "gpu_vertices" => &mut advanced.gpu_vertices,
        "gpu_transfers" => &mut advanced.gpu_transfers,
        "gpu_texture_copies" => &mut advanced.gpu_texture_copies,
        "in_place" => &mut advanced.in_place,
        "past_drawing" => &mut advanced.past_drawing,
        "etc1" => &mut advanced.etc1,
        "etc1a4" => &mut advanced.etc1a4,
        "generic_shaders" => &mut advanced.generic_shaders,
        "generic_lighting" => &mut advanced.generic_lighting,
        "draw_ranges" => &mut advanced.draw_ranges,
        "gpu_thread" => &mut advanced.gpu_thread,
        "realtime_gpu" => &mut advanced.realtime_gpu,
        "recompiled" => &mut advanced.recompiled,
        "exact_events" => &mut advanced.exact_events,
        "prewarm" => &mut advanced.prewarm,
        "read_ahead" => &mut advanced.read_ahead,
        "background_shaders" => &mut advanced.background_shaders,
        "stand_ins" => &mut advanced.stand_ins,
        "separable_shaders" => &mut advanced.separable_shaders,
        "new3ds" => &mut advanced.new3ds,
        "third_core" => &mut advanced.third_core,
        "second_core" => &mut advanced.second_core,
        _ => return false,
    };
    *target = parsed;
    true
}

const ADVANCED: [(&str, &str, bool); 38] = [
    ("skip_bottom", "Bottom screen skipping", true),
    ("skip_right_eye", "Skip the right eye", true),
    ("frame_skip", "Frame skip", false),
    ("shown_only", "Draw only shown frames", true),
    ("fast", "Speed hacks", true),
    ("quick_checks", "Quick surface checks", true),
    ("half_precision", "Half-precision color", true),
    ("plain_math", "Fast vertex math", true),
    ("tile_copies", "Depth tiles on the GPU", true),
    ("gpu_clears", "Clears on the GPU", true),
    ("gpu_arrays", "Vertex arrays on the GPU", true),
    ("trust_meshes", "Trust cached meshes", true),
    ("trust_textures", "Trust cached textures", true),
    ("small_cache", "Small texture cache", true),
    ("cull", "Hide scenery out of view", true),
    ("gpu_drawing", "GPU renderer", true),
    ("gpu_vertices", "GPU vertex shading", true),
    ("gpu_transfers", "GPU display transfers", true),
    ("gpu_texture_copies", "GPU drawn texture copies", true),
    ("in_place", "Drawn textures in place", true),
    ("past_drawing", "Textures past a drawing", true),
    ("etc1", "Compressed textures", true),
    ("etc1a4", "Compressed alpha textures", true),
    ("generic_shaders", "Generic shaders", true),
    ("generic_lighting", "Generic lighting", true),
    ("draw_ranges", "Vertex ranges", true),
    ("gpu_thread", "GPU thread", true),
    ("realtime_gpu", "Real-time GPU", true),
    ("recompiled", "Recompiled CPU", true),
    ("exact_events", "Exact event timing", true),
    ("prewarm", "Shader prewarm", true),
    ("read_ahead", "ROM read-ahead", true),
    ("background_shaders", "Background shader compiling", true),
    ("stand_ins", "Shader stand-ins", true),
    ("separable_shaders", "Separable shaders", true),
    ("new3ds", "New 3DS mode", true),
    ("third_core", "New 3DS third core", true),
    ("second_core", "3DS second core", true),
];

/// A typed JSON view of the same TOML `GameSettings` the game menu loads.
/// `global_gpu_driver` is the Settings › GPU driver pick (`system` or folder id).
pub fn snapshot(folder: &Path, internal: &Path, global_gpu_driver: &str) -> Result<String, String> {
    let game_path = game_settings_path(folder);
    let game: GameSettings = settings::load(&game_path);
    let profile = title_profile(folder, &internal.join("titles"));
    let global: Settings = settings::load(&internal.join("config").join("settings.toml"));
    let mut rows = Vec::new();

    let (layout, swapped) = (
        game.layout.unwrap_or(global.layout),
        game.swapped.unwrap_or(global.swapped),
    );
    let layout_choice = layouts()
        .iter()
        .find(|(candidate, candidate_swapped, ..)| {
            (*candidate, *candidate_swapped) == (layout, swapped)
        })
        .copied()
        .or_else(|| {
            layouts()
                .iter()
                .find(|(candidate, ..)| *candidate == layout)
                .copied()
        })
        .unwrap_or(layouts()[0]);
    // Azahar-style: Secondary display first, then Screen layout (layout applies on
    // the main panel when secondary is Off; when On, dual path uses Top/Bottom).
    let secondary = effective_secondary(internal, &global, &game);
    rows.push(row(
        "Picture",
        "global:screens",
        "Secondary display",
        secondary.as_str(),
        false,
        vec![
            choice("Off (both on main)", SecondaryDisplay::Off.as_str()),
            choice("Bottom screen", SecondaryDisplay::Bottom.as_str()),
            choice("Top screen", SecondaryDisplay::Top.as_str()),
        ],
    ));

    rows.push(row(
        "Picture",
        "layout",
        "Screen layout",
        layout_choice.3,
        game.layout.is_none() && game.swapped.is_none(),
        std::iter::once(choice("Default", "default"))
            .chain(
                layouts()
                    .iter()
                    .map(|(_, _, value, label)| choice(*label, *value)),
            )
            .collect(),
    ));

    rows.push(row(
        "Picture",
        "global:aspect",
        "Aspect ratio",
        match global.aspect {
            Aspect::Original => "Original",
            Aspect::Integer => "Integer",
            Aspect::FourThree => "FourThree",
            Aspect::SixteenTen => "SixteenTen",
            Aspect::SixteenNine => "SixteenNine",
            Aspect::Stretch => "Stretch",
            Aspect::Crop => "Crop",
        },
        false,
        vec![
            choice("Original", "Original"),
            choice("Integer scale", "Integer"),
            choice("4:3", "FourThree"),
            choice("16:10", "SixteenTen"),
            choice("16:9", "SixteenNine"),
            // Distinct from Stretch panels: fills the layout area, not per-display.
            choice("Stretch to fill", "Stretch"),
            choice("Crop (4:3 middle)", "Crop"),
        ],
    ));
    // Dual-screen only (PauseMenu hides when no companion): letterbox vs stretch each panel.
    rows.push(row(
        "Picture",
        "global:stretched",
        "Stretch panels",
        match global.stretched {
            Stretch::Off => "Off",
            Stretch::Top => "Top",
            Stretch::Bottom => "Bottom",
            Stretch::Both => "Both",
        },
        false,
        vec![
            choice("Letterbox (keep shape)", "Off"),
            choice("Top panel only", "Top"),
            choice("Bottom panel only", "Bottom"),
            choice("Both panels", "Both"),
        ],
    ));
    let resolution = if (global.resolution - 1.0).abs() < 0.01 {
        "1.0".into()
    } else {
        format!("{}", global.resolution)
    };
    rows.push(row(
        "Picture",
        "global:resolution",
        "Render resolution",
        resolution,
        false,
        [
            1.0, 1.25, 1.5, 1.75, 2.0, 2.25, 2.5, 2.75, 3.0, 3.25, 3.5,
        ]
        .into_iter()
        .map(|scale: f32| {
            let value = if (scale - 1.0).abs() < 0.01 {
                "1.0".into()
            } else {
                format!("{scale}")
            };
            let label = if (scale - 1.0).abs() < 0.01 {
                "Native".into()
            } else {
                format!("{scale}x")
            };
            choice(label, value)
        })
        .collect(),
    ));
    rows.push(row(
        "Picture",
        "global:smooth",
        "Smooth filtering",
        if global.smooth { "true" } else { "false" },
        false,
        vec![
            choice("On (softer)", "true"),
            choice("Off (sharp pixels)", "false"),
        ],
    ));
    rows.push(row(
        "Picture",
        "global:interpolate_to",
        "Frame interpolation",
        global.interpolate_to.to_string(),
        false,
        vec![
            choice("Off", "0"),
            choice("Up to 30 fps", "30"),
            choice("Up to 60 fps", "60"),
        ],
    ));
    rows.push(row(
        "Picture",
        "global:show_building",
        "Shader popup",
        if global.show_building { "true" } else { "false" },
        false,
        vec![choice("Off", "false"), choice("On", "true")],
    ));
    rows.push(row(
        "Picture",
        "global:show_saving",
        "Saving popup",
        if global.show_saving { "true" } else { "false" },
        false,
        vec![choice("Off", "false"), choice("On", "true")],
    ));

    let backend = game.gpu_backend.unwrap_or(global.gpu_backend);
    rows.push(row(
        "Picture",
        "gpu_backend",
        "GPU backend",
        backend.as_str(),
        game.gpu_backend.is_none(),
        vec![
            choice("Default", "default"),
            choice("Auto", "auto"),
            choice("OpenGL ES", "gles"),
            choice("Vulkan", "vulkan"),
        ],
    ));
    let installed = installed_gpu_drivers(internal);
    let driver = match game.gpu_driver.as_deref() {
        None => sanitize_driver_id(global_gpu_driver, &installed),
        Some(id) => sanitize_driver_id(id, &installed),
    };
    rows.push(row(
        "Picture",
        "gpu_driver",
        "GPU driver",
        driver,
        game.gpu_driver.is_none(),
        std::iter::once(choice("Default", "default"))
            .chain(std::iter::once(choice(
                "System (the phone's own driver)",
                "system",
            )))
            .chain(
                installed
                    .into_iter()
                    .map(|(id, label)| choice(label, id)),
            )
            .collect(),
    ));

    let cap = game.frame_cap.unwrap_or(global.frame_cap);
    let mut caps: Vec<u32> = FRAME_CAPS.to_vec();
    if !caps.contains(&cap) {
        caps.push(cap);
        caps.sort_unstable();
    }
    rows.push(row(
        "Speed",
        "frame_cap",
        "Frame cap",
        cap.to_string(),
        game.frame_cap.is_none(),
        std::iter::once(choice("Default", "default"))
            .chain(
                caps.into_iter()
                    .map(|cap| choice(format!("{cap} FPS"), cap.to_string())),
            )
            .collect(),
    ));
    rows.push(row(
        "Speed",
        "global:power",
        "Power",
        format!("{:?}", global.power),
        false,
        vec![
            choice("Saver", "Saver"),
            choice("Balanced", "Balanced"),
            choice("Performance", "Performance"),
        ],
    ));
    rows.push(row(
        "Speed",
        "global:show_performance",
        "Performance HUD",
        if global.show_performance { "true" } else { "false" },
        false,
        vec![choice("Off", "false"), choice("On", "true")],
    )); // FPS, battery and clock are drawn on this pill — no separate toggles.

    rows.push(row(
        "Controls",
        "global:touch_speed",
        "Touch cursor speed",
        format!("{:?}", global.touch_speed),
        false,
        vec![
            choice("Slow", "Slow"),
            choice("Normal", "Normal"),
            choice("Fast", "Fast"),
        ],
    ));
    rows.push(row(
        "Controls",
        "global:cursor",
        "Touch cursor",
        format!("{:?}", global.cursor),
        false,
        vec![
            choice("Auto", "Auto"),
            choice("Shown", "Shown"),
            choice("Hidden", "Hidden"),
        ],
    ));
    rows.push(row(
        "Controls",
        "global:buttons",
        "A/B layout",
        format!("{:?}", global.buttons),
        false,
        vec![choice("Nintendo", "Nintendo"), choice("Xbox", "Xbox")],
    ));
    rows.push(row(
        "Controls",
        "global:left_stick",
        "Left stick",
        match global.left_stick {
            Stick::CirclePad => "CirclePad",
            Stick::Dpad => "Dpad",
            Stick::Touch => "Touch",
        },
        false,
        vec![
            choice("Circle pad", "CirclePad"),
            choice("D-pad", "Dpad"),
            choice("Touch cursor", "Touch"),
        ],
    ));
    rows.push(row(
        "Controls",
        "global:dpad",
        "D-pad",
        match global.dpad {
            Dpad::Dpad => "Dpad",
            Dpad::CirclePad => "CirclePad",
            Dpad::Touch => "Touch",
        },
        false,
        vec![
            choice("D-pad", "Dpad"),
            choice("Circle pad", "CirclePad"),
            choice("Touch cursor", "Touch"),
        ],
    ));
    rows.push(row(
        "Controls",
        "global:right_stick",
        "Right stick",
        match global.right_stick {
            RightStick::Cursor => "Cursor",
            RightStick::CStick => "CStick",
        },
        false,
        vec![
            choice("C-stick + ZL/ZR", "CStick"),
            choice("Touch cursor", "Cursor"),
        ],
    ));

    let language_names = [
        "Japanese",
        "English",
        "French",
        "German",
        "Italian",
        "Spanish",
        "Chinese (simplified)",
        "Korean",
        "Dutch",
        "Portuguese",
        "Russian",
        "Chinese (traditional)",
    ];
    let language = game
        .language
        .unwrap_or(zakuro_core::services::cfg::LANGUAGE_ENGLISH) as usize;
    rows.push(row(
        "Profile",
        "language",
        "Game language",
        language_names.get(language).copied().unwrap_or("Unknown"),
        game.language.is_none(),
        std::iter::once(choice("Default (English)", "default"))
            .chain(
                language_names
                    .iter()
                    .enumerate()
                    .map(|(index, name)| choice(*name, index.to_string())),
            )
            .collect(),
    ));
    let region_names = [
        "Japan",
        "USA",
        "Europe",
        "Australia",
        "China",
        "Korea",
        "Taiwan",
    ];
    let region = game
        .region
        .unwrap_or(zakuro_core::services::cfg::REGION_USA) as usize;
    rows.push(row(
        "Profile",
        "region",
        "Game region",
        if game.region.is_none() {
            "Default"
        } else {
            region_names.get(region).copied().unwrap_or("Unknown")
        },
        game.region.is_none(),
        std::iter::once(choice("Default", "default"))
            .chain(
                region_names
                    .iter()
                    .enumerate()
                    .map(|(index, name)| choice(*name, index.to_string())),
            )
            .collect(),
    ));

    for option in &profile.options {
        let follows_default = !game.options.contains_key(&option.name);
        let enabled = game
            .options
            .get(&option.name)
            .copied()
            .unwrap_or(option.default);
        rows.push(row(
            "Profile options",
            &format!("option:{}", option.name),
            &option.name,
            &option.values[enabled as usize],
            follows_default,
            vec![
                choice("Default", "default"),
                choice(&option.values[0], "false"),
                choice(&option.values[1], "true"),
            ],
        ));
    }

    for (name, _, _) in crate::input::MAPPED {
        let follows_default = !game.buttons.contains_key(name);
        let selected = game
            .buttons
            .get(name)
            .map(|key| format!("{key:?}"))
            .unwrap_or_else(|| "Default".into());
        let button_choices = std::iter::once(choice("Default", "default"))
            .chain(
                ["A", "B", "X", "Y", "L", "R", "Select", "Start", "Off"]
                    .into_iter()
                    .map(|value| choice(value, value)),
            )
            .collect();
        rows.push(row(
            "Controls",
            &format!("button:{name}"),
            &format!("3DS {name}"),
            selected,
            follows_default,
            button_choices,
        ));
    }

    let advanced = Advanced::of(&game, &profile, &global.advanced);
    for (key, label, is_bool) in ADVANCED {
        let value = advanced_value(&advanced, key).expect("known advanced setting");
        let choices = if is_bool {
            vec![choice("Off", "false"), choice("On", "true")]
        } else {
            vec![
                choice("Off", "0"),
                choice("Up to 1", "1"),
                choice("Up to 2", "2"),
                choice("Up to 3", "3"),
            ]
        };
        rows.push(row(
            "Advanced",
            &format!("advanced:{key}"),
            label,
            value,
            game.advanced.is_none(),
            choices,
        ));
    }

    serde_json::to_string(&json!({
        "title": folder.file_name().unwrap_or_default().to_string_lossy(),
        "advancedOverride": game.advanced.is_some(),
        "rows": rows
    }))
    .map_err(|error| error.to_string())
}

/// Changes one typed setting in the file consumed by the running frontend.
pub fn set(folder: &Path, internal: &Path, id: &str, value: &str) -> Result<(), String> {
    let game_path = game_settings_path(folder);
    let mut game: GameSettings = settings::load(&game_path);
    let profile = title_profile(folder, &internal.join("titles"));
    // Secondary display needs the game folder (swap) and config (one-screen).
    if id == "global:screens" {
        return set_secondary_display(folder, internal, value);
    }
    if let Some(global_id) = id.strip_prefix("global:") {
        return set_global(internal, global_id, value);
    }
    match id {
        "layout" => {
            if value == "default" {
                game.layout = None;
                game.swapped = None;
            } else if let Some((layout, swapped, ..)) = layouts()
                .into_iter()
                .find(|(_, _, candidate, _)| *candidate == value)
            {
                game.layout = Some(layout);
                game.swapped = Some(swapped);
            } else {
                return Err("unknown screen layout".into());
            }
        }
        "frame_cap" => {
            game.frame_cap = if value == "default" {
                None
            } else {
                let cap = value.parse::<u32>().map_err(|_| "invalid frame cap")?;
                if !FRAME_CAPS.contains(&cap) {
                    return Err("invalid frame cap".into());
                }
                Some(cap)
            };
        }
        "gpu_backend" => {
            game.gpu_backend = if value == "default" {
                None
            } else {
                Some(match value {
                    "auto" => GpuBackend::Auto,
                    "gles" => GpuBackend::Gles,
                    "vulkan" => GpuBackend::Vulkan,
                    _ => return Err("unknown gpu backend".into()),
                })
            };
        }
        "gpu_driver" => {
            game.gpu_driver = if value == "default" {
                None
            } else if value == "system" {
                Some("system".into())
            } else {
                let installed = installed_gpu_drivers(internal);
                if !installed.iter().any(|(id, _)| id == value) {
                    return Err("unknown gpu driver".into());
                }
                Some(value.to_owned())
            };
        }
        "language" => {
            game.language = if value == "default" {
                None
            } else {
                let language = value.parse::<u8>().map_err(|_| "invalid language")?;
                if language >= 12 {
                    return Err("invalid language".into());
                }
                Some(language)
            };
        }
        "region" => {
            game.region = if value == "default" {
                None
            } else {
                let region = value.parse::<u8>().map_err(|_| "invalid region")?;
                if region >= 7 {
                    return Err("invalid region".into());
                }
                Some(region)
            };
        }
        "advanced-reset" if value == "default" => game.advanced = None,
        _ if id.starts_with("option:") => {
            let name = &id["option:".len()..];
            if !profile.options.iter().any(|option| option.name == name) {
                return Err("unknown profile option".into());
            }
            if value == "default" {
                game.options.remove(name);
            } else {
                game.options.insert(
                    name.to_owned(),
                    value
                        .parse::<bool>()
                        .map_err(|_| "invalid profile option")?,
                );
            }
        }
        _ if id.starts_with("button:") => {
            let name = &id["button:".len()..];
            if !crate::input::MAPPED
                .iter()
                .any(|(mapped, ..)| *mapped == name)
            {
                return Err("unknown 3DS button".into());
            }
            if value == "default" {
                game.buttons.remove(name);
            } else {
                let key = match value {
                    "A" => Key::A,
                    "B" => Key::B,
                    "X" => Key::X,
                    "Y" => Key::Y,
                    "L" => Key::L,
                    "R" => Key::R,
                    "Select" => Key::Select,
                    "Start" => Key::Start,
                    "Off" => Key::Off,
                    _ => return Err("unknown handheld button".into()),
                };
                game.buttons.insert(name.to_owned(), key);
            }
        }
        _ if id.starts_with("advanced:") => {
            if value == "default" {
                game.advanced = None;
            } else {
                let key = &id["advanced:".len()..];
                let global: Settings = settings::load(&internal.join("config").join("settings.toml"));
                let mut advanced = Advanced::of(&game, &profile, &global.advanced);
                if !set_advanced(&mut advanced, key, value) {
                    return Err("unknown advanced setting or invalid value".into());
                }
                game.advanced = Some(advanced);
            }
        }
        _ => return Err("unknown per-game setting".into()),
    }
    let encoded = toml::to_string(&game).map_err(|error| error.to_string())?;
    game_path
        .parent()
        .map_or(Ok(()), std::fs::create_dir_all)
        .map_err(|error| error.to_string())?;
    settings::write_safely(&game_path, encoded.as_bytes()).map_err(|error| error.to_string())
}

/// Pause / in-game: secondary display plus per-game swap for Top vs Bottom.
fn set_secondary_display(folder: &Path, internal: &Path, value: &str) -> Result<(), String> {
    let secondary =
        SecondaryDisplay::parse(value).ok_or_else(|| "unknown screens mode".to_string())?;
    let path = internal.join("config").join("settings.toml");
    let mut settings: Settings = settings::load(&path);
    settings.secondary_display = secondary;
    sync_one_screen_flag(internal, secondary)?;
    settings::save(&path, &settings);

    match secondary {
        SecondaryDisplay::Off => Ok(()),
        SecondaryDisplay::Bottom | SecondaryDisplay::Top => {
            let game_path = game_settings_path(folder);
            let mut game: GameSettings = settings::load(&game_path);
            let layout = game.layout.unwrap_or(settings.layout);
            game.layout = Some(layout);
            game.swapped = Some(matches!(secondary, SecondaryDisplay::Top));
            let encoded = toml::to_string(&game).map_err(|error| error.to_string())?;
            game_path
                .parent()
                .map_or(Ok(()), std::fs::create_dir_all)
                .map_err(|error| error.to_string())?;
            settings::write_safely(&game_path, encoded.as_bytes()).map_err(|error| error.to_string())
        }
    }
}

fn set_global(internal: &Path, id: &str, value: &str) -> Result<(), String> {
    let path = internal.join("config").join("settings.toml");
    let mut settings: Settings = settings::load(&path);
    match id {
        "aspect" => {
            settings.aspect = match value {
                "Original" => Aspect::Original,
                "Integer" => Aspect::Integer,
                "FourThree" => Aspect::FourThree,
                "SixteenTen" => Aspect::SixteenTen,
                "SixteenNine" => Aspect::SixteenNine,
                "Stretch" => Aspect::Stretch,
                "Crop" => Aspect::Crop,
                _ => return Err("unknown aspect".into()),
            };
        }
        "screens" => {
            // Launcher path without a game folder (no per-game swap).
            let secondary =
                SecondaryDisplay::parse(value).ok_or_else(|| "unknown screens mode".to_string())?;
            settings.secondary_display = secondary;
            sync_one_screen_flag(internal, secondary)?;
            settings::save(&path, &settings);
            return Ok(());
        }
        "resolution" => {
            let scale = value.parse::<f32>().map_err(|_| "invalid resolution")?;
            if !(1.0..=3.5).contains(&scale) {
                return Err("invalid resolution".into());
            }
            settings.resolution = scale;
        }
        "smooth" => {
            settings.smooth = value
                .parse::<bool>()
                .map_err(|_| "invalid smooth value")?;
        }
        "interpolate_to" => {
            let fps = value.parse::<u32>().map_err(|_| "invalid interpolate_to")?;
            if fps != 0 && fps != 30 && fps != 60 {
                return Err("invalid interpolate_to".into());
            }
            settings.interpolate_to = fps;
        }
        "show_fps" => {
            settings.show_fps = value.parse::<bool>().map_err(|_| "invalid show_fps")?;
        }
        "show_performance" => {
            settings.show_performance = value
                .parse::<bool>()
                .map_err(|_| "invalid show_performance")?;
        }
        "show_clock" => {
            settings.show_clock = value
                .parse::<bool>()
                .map_err(|_| "invalid show_clock")?;
        }
        "show_building" => {
            settings.show_building = value
                .parse::<bool>()
                .map_err(|_| "invalid show_building")?;
        }
        "show_saving" => {
            settings.show_saving = value
                .parse::<bool>()
                .map_err(|_| "invalid show_saving")?;
        }
        "power" => {
            settings.power = match value {
                "Saver" => Power::Saver,
                "Balanced" => Power::Balanced,
                "Performance" => Power::Performance,
                _ => return Err("unknown power".into()),
            };
        }
        "touch_speed" => {
            settings.touch_speed = match value {
                "Slow" => Speed::Slow,
                "Normal" => Speed::Normal,
                "Fast" => Speed::Fast,
                _ => return Err("unknown touch_speed".into()),
            };
        }
        "cursor" => {
            settings.cursor = match value {
                "Auto" => Cursor::Auto,
                "Shown" => Cursor::Shown,
                "Hidden" => Cursor::Hidden,
                _ => return Err("unknown cursor".into()),
            };
        }
        "buttons" => {
            settings.buttons = match value {
                "Nintendo" => Buttons::Nintendo,
                "Xbox" => Buttons::Xbox,
                _ => return Err("unknown buttons".into()),
            };
        }
        "left_stick" => {
            settings.left_stick = match value {
                "CirclePad" => Stick::CirclePad,
                "Dpad" => Stick::Dpad,
                "Touch" => Stick::Touch,
                _ => return Err("unknown left_stick".into()),
            };
        }
        "dpad" => {
            settings.dpad = match value {
                "Dpad" => Dpad::Dpad,
                "CirclePad" => Dpad::CirclePad,
                "Touch" => Dpad::Touch,
                _ => return Err("unknown dpad".into()),
            };
        }
        "right_stick" => {
            settings.right_stick = match value {
                "Cursor" => RightStick::Cursor,
                "CStick" => RightStick::CStick,
                _ => return Err("unknown right_stick".into()),
            };
        }
        "stretched" => {
            settings.stretched = match value {
                "Off" => Stretch::Off,
                "Top" => Stretch::Top,
                "Bottom" => Stretch::Bottom,
                "Both" => Stretch::Both,
                _ => return Err("unknown stretched".into()),
            };
        }
        "touch_controls" => {
            settings.touch_controls = match value {
                "auto" => TouchControls::Auto,
                "true" | "on" => TouchControls::On,
                "false" | "off" => TouchControls::Off,
                _ => return Err("unknown touch_controls".into()),
            };
        }
        "advanced-reset" if value == "default" => settings.advanced = None,
        _ if id.starts_with("advanced:") => {
            let key = &id["advanced:".len()..];
            let mut advanced = settings.advanced.clone().unwrap_or_default();
            if !set_advanced(&mut advanced, key, value) {
                return Err("unknown advanced setting or invalid value".into());
            }
            settings.advanced = Some(advanced);
        }
        _ => return Err("unknown global setting".into()),
    }
    settings::save(&path, &settings);
    Ok(())
}

/// Flattened global advanced values for the launcher Settings page
/// (`advanced:<key>` → string), plus whether Settings has an explicit override.
pub fn global_advanced_snapshot(internal: &Path) -> Result<String, String> {
    let settings: Settings = settings::load(&internal.join("config").join("settings.toml"));
    let advanced = settings.advanced.clone().unwrap_or_default();
    let mut rows = serde_json::Map::new();
    rows.insert("override".into(), json!(settings.advanced.is_some()));
    for (key, _, _) in ADVANCED {
        rows.insert(
            format!("advanced:{key}"),
            json!(advanced_value(&advanced, key).expect("known advanced setting")),
        );
    }
    serde_json::to_string(&Value::Object(rows)).map_err(|error| error.to_string())
}

/// Removes only per-game settings; saves, shader data, the ROM and global config stay put.
pub fn reset(folder: &Path) -> Result<(), String> {
    let path = game_settings_path(folder);
    for path in [path.with_extension("new"), path] {
        match std::fs::remove_file(path) {
            Ok(()) => {}
            Err(error) if error.kind() == std::io::ErrorKind::NotFound => {}
            Err(error) => return Err(error.to_string()),
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;
    use std::sync::atomic::{AtomicUsize, Ordering};

    struct Fixture(PathBuf);

    impl Fixture {
        fn new() -> Self {
            static NEXT_FIXTURE: AtomicUsize = AtomicUsize::new(0);
            let path = std::env::temp_dir().join(format!(
                "pocket-native-game-settings-test-{}-{}",
                std::process::id(),
                NEXT_FIXTURE.fetch_add(1, Ordering::Relaxed)
            ));
            fs::create_dir_all(path.join("games/0004000001234567/data")).unwrap();
            fs::create_dir_all(path.join("titles/0004000001234567")).unwrap();
            fs::create_dir_all(path.join("config")).unwrap();
            fs::write(
                path.join("titles/0004000001234567/profile.toml"),
                r#"
                name = "Fixture"
                [advanced]
                frame_skip = 1

                [[option]]
                name = "test_option"
                default = true
                values = ["Off", "On"]
            "#,
            )
            .unwrap();
            fs::write(path.join("config/settings.toml"), "frame_cap = 60\n").unwrap();
            Fixture(path)
        }

        fn folder(&self) -> PathBuf {
            self.0.join("games/0004000001234567")
        }

        fn drop_fixture(&self) {
            fs::remove_dir_all(&self.0).unwrap();
        }
    }

    #[test]
    fn global_advanced_applies_until_a_game_overrides_it() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        set(
            &folder,
            internal,
            "global:advanced:frame_skip",
            "2",
        )
        .unwrap();
        let encoded = global_advanced_snapshot(internal).unwrap();
        let global: Value = serde_json::from_str(&encoded).unwrap();
        assert_eq!(global["override"], true);
        assert_eq!(global["advanced:frame_skip"], "2");

        let before: Value =
            serde_json::from_str(&snapshot(&folder, internal, "system").unwrap()).unwrap();
        let frame_skip = before["rows"]
            .as_array()
            .unwrap()
            .iter()
            .find(|row| row["id"] == "advanced:frame_skip")
            .unwrap();
        // Global wins over the profile's frame_skip = 1 while the game has no override.
        assert_eq!(frame_skip["value"], "2");
        assert_eq!(frame_skip["followsDefault"], true);

        set(&folder, internal, "advanced:frame_skip", "3").unwrap();
        let after: Value =
            serde_json::from_str(&snapshot(&folder, internal, "system").unwrap()).unwrap();
        let frame_skip = after["rows"]
            .as_array()
            .unwrap()
            .iter()
            .find(|row| row["id"] == "advanced:frame_skip")
            .unwrap();
        assert_eq!(frame_skip["value"], "3");
        assert_eq!(frame_skip["followsDefault"], false);

        set(&folder, internal, "advanced-reset", "default").unwrap();
        let reset: Value =
            serde_json::from_str(&snapshot(&folder, internal, "system").unwrap()).unwrap();
        let frame_skip = reset["rows"]
            .as_array()
            .unwrap()
            .iter()
            .find(|row| row["id"] == "advanced:frame_skip")
            .unwrap();
        assert_eq!(frame_skip["value"], "2");
        assert_eq!(frame_skip["followsDefault"], true);

        set(&folder, internal, "global:advanced-reset", "default").unwrap();
        let cleared = global_advanced_snapshot(internal).unwrap();
        let global: Value = serde_json::from_str(&cleared).unwrap();
        assert_eq!(global["override"], false);
        let profile_again: Value =
            serde_json::from_str(&snapshot(&folder, internal, "system").unwrap()).unwrap();
        let frame_skip = profile_again["rows"]
            .as_array()
            .unwrap()
            .iter()
            .find(|row| row["id"] == "advanced:frame_skip")
            .unwrap();
        assert_eq!(frame_skip["value"], "1");
        fixture.drop_fixture();
    }

    #[test]
    fn snapshot_resolves_profile_and_global_defaults_then_persists_overrides() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        let before: Value =
            serde_json::from_str(&snapshot(&folder, internal, "system").unwrap()).unwrap();
        let rows = before["rows"].as_array().unwrap();
        assert_eq!(
            rows.iter().find(|row| row["id"] == "layout").unwrap()["section"],
            "Picture"
        );
        assert_eq!(
            rows.iter().find(|row| row["id"] == "frame_cap").unwrap()["section"],
            "Speed"
        );
        assert_eq!(
            rows.iter().find(|row| row["id"] == "frame_cap").unwrap()["value"],
            "60"
        );
        assert_eq!(
            rows.iter().find(|row| row["id"] == "frame_cap").unwrap()["followsDefault"],
            true
        );
        assert_eq!(
            rows.iter().find(|row| row["id"] == "frame_cap").unwrap()["requiresRestart"],
            false
        );
        let frame_choices: Vec<&str> = rows
            .iter()
            .find(|row| row["id"] == "frame_cap")
            .unwrap()["choices"]
            .as_array()
            .unwrap()
            .iter()
            .map(|choice| choice["value"].as_str().unwrap())
            .collect();
        assert_eq!(
            frame_choices,
            vec!["default", "15", "20", "30", "40", "45", "60"]
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "advanced:frame_skip")
                .unwrap()["requiresRestart"],
            false
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "advanced:fast")
                .unwrap()["requiresRestart"],
            true
        );
        let fast_help = rows
            .iter()
            .find(|row| row["id"] == "advanced:fast")
            .unwrap()["help"]
            .as_str()
            .unwrap()
            .to_ascii_lowercase();
        assert!(
            fast_help.contains("speed hack"),
            "advanced rows carry concrete help for the pause sheet: {fast_help}"
        );
        let stick_help = rows
            .iter()
            .find(|row| row["id"] == "global:right_stick")
            .unwrap()["help"]
            .as_str()
            .unwrap()
            .to_ascii_lowercase();
        assert!(
            stick_help.contains("c-stick") || stick_help.contains("zl"),
            "controls rows carry concrete help: {stick_help}"
        );
        assert_eq!(
            rows.iter().find(|row| row["id"] == "language").unwrap()["requiresRestart"],
            true
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "global:resolution")
                .unwrap()["requiresRestart"],
            true
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "global:screens")
                .unwrap()["value"],
            "bottom"
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "global:screens")
                .unwrap()["label"],
            "Secondary display"
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "global:stretched")
                .unwrap()["label"],
            "Stretch panels"
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "global:stretched")
                .unwrap()["value"],
            "Off"
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "global:smooth")
                .unwrap()["label"],
            "Smooth filtering"
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "global:resolution")
                .unwrap()["label"],
            "Render resolution"
        );
        set(&folder, internal, "global:screens", "off").unwrap();
        assert!(internal.join("config").join("one-screen").is_file());
        let with_off: Value =
            serde_json::from_str(&snapshot(&folder, internal, "system").unwrap()).unwrap();
        assert_eq!(
            with_off["rows"]
                .as_array()
                .unwrap()
                .iter()
                .find(|row| row["id"] == "global:screens")
                .unwrap()["value"],
            "off"
        );
        set(&folder, internal, "global:screens", "top").unwrap();
        assert!(!internal.join("config").join("one-screen").is_file());
        let with_top: Value =
            serde_json::from_str(&snapshot(&folder, internal, "system").unwrap()).unwrap();
        assert_eq!(
            with_top["rows"]
                .as_array()
                .unwrap()
                .iter()
                .find(|row| row["id"] == "global:screens")
                .unwrap()["value"],
            "top"
        );
        set(&folder, internal, "global:screens", "bottom").unwrap();
        assert!(!internal.join("config").join("one-screen").is_file());
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "option:test_option")
                .unwrap()["value"],
            "On"
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "option:test_option")
                .unwrap()["followsDefault"],
            true
        );
        let frame_skip = rows
            .iter()
            .find(|row| row["id"] == "advanced:frame_skip")
            .unwrap();
        assert_eq!(frame_skip["value"], "1");
        assert_eq!(frame_skip["followsDefault"], true);

        set(&folder, internal, "frame_cap", "30").unwrap();
        set(&folder, internal, "option:test_option", "false").unwrap();
        set(&folder, internal, "advanced:frame_skip", "3").unwrap();
        let after: Value =
            serde_json::from_str(&snapshot(&folder, internal, "system").unwrap()).unwrap();
        let rows = after["rows"].as_array().unwrap();
        assert_eq!(
            rows.iter().find(|row| row["id"] == "frame_cap").unwrap()["value"],
            "30"
        );
        assert_eq!(
            rows.iter().find(|row| row["id"] == "frame_cap").unwrap()["followsDefault"],
            false
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "option:test_option")
                .unwrap()["value"],
            "Off"
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "option:test_option")
                .unwrap()["followsDefault"],
            false
        );
        let frame_skip = rows
            .iter()
            .find(|row| row["id"] == "advanced:frame_skip")
            .unwrap();
        assert_eq!(frame_skip["value"], "3");
        assert_eq!(frame_skip["followsDefault"], false);
        set(&folder, internal, "advanced-reset", "default").unwrap();
        let reset_advanced: Value =
            serde_json::from_str(&snapshot(&folder, internal, "system").unwrap()).unwrap();
        let frame_skip = reset_advanced["rows"]
            .as_array()
            .unwrap()
            .iter()
            .find(|row| row["id"] == "advanced:frame_skip")
            .unwrap();
        assert_eq!(frame_skip["value"], "1");
        assert_eq!(frame_skip["followsDefault"], true);
        fixture.drop_fixture();
    }

    #[test]
    fn per_game_gpu_defaults_to_settings_then_overrides() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        fs::write(
            internal.join("config/settings.toml"),
            "frame_cap = 60\ngpu_backend = \"vulkan\"\n",
        )
        .unwrap();
        let driver_dir = internal.join("gpu_drivers/turnip");
        fs::create_dir_all(&driver_dir).unwrap();
        fs::write(
            driver_dir.join("meta.json"),
            r#"{"name":"Turnip","driverVersion":"1","libraryName":"lib.so"}"#,
        )
        .unwrap();
        fs::write(driver_dir.join("lib.so"), "so").unwrap();

        let before: Value =
            serde_json::from_str(&snapshot(&folder, internal, "turnip").unwrap()).unwrap();
        let rows = before["rows"].as_array().unwrap();
        let backend = rows.iter().find(|row| row["id"] == "gpu_backend").unwrap();
        assert_eq!(backend["value"], "vulkan");
        assert_eq!(backend["followsDefault"], true);
        assert_eq!(backend["requiresRestart"], true);
        let driver = rows.iter().find(|row| row["id"] == "gpu_driver").unwrap();
        assert_eq!(driver["value"], "turnip");
        assert_eq!(driver["followsDefault"], true);
        assert_eq!(driver["requiresRestart"], true);
        let driver_choices: Vec<&str> = driver["choices"]
            .as_array()
            .unwrap()
            .iter()
            .map(|choice| choice["value"].as_str().unwrap())
            .collect();
        assert_eq!(driver_choices, vec!["default", "system", "turnip"]);

        set(&folder, internal, "gpu_backend", "gles").unwrap();
        set(&folder, internal, "gpu_driver", "system").unwrap();
        let after: Value =
            serde_json::from_str(&snapshot(&folder, internal, "turnip").unwrap()).unwrap();
        let rows = after["rows"].as_array().unwrap();
        assert_eq!(
            rows.iter().find(|row| row["id"] == "gpu_backend").unwrap()["value"],
            "gles"
        );
        assert_eq!(
            rows.iter().find(|row| row["id"] == "gpu_backend").unwrap()["followsDefault"],
            false
        );
        assert_eq!(
            rows.iter().find(|row| row["id"] == "gpu_driver").unwrap()["value"],
            "system"
        );
        assert_eq!(
            rows.iter().find(|row| row["id"] == "gpu_driver").unwrap()["followsDefault"],
            false
        );

        let (launch_backend, launch_driver) =
            resolve_gpu(&folder, internal, "turnip").unwrap();
        assert_eq!(launch_backend, "gles");
        assert_eq!(launch_driver, "system");

        set(&folder, internal, "gpu_backend", "default").unwrap();
        set(&folder, internal, "gpu_driver", "default").unwrap();
        let (backend, driver) = resolve_gpu(&folder, internal, "turnip").unwrap();
        assert_eq!(backend, "vulkan");
        assert_eq!(driver, "turnip");

        // Missing installed id falls through to system.
        set(&folder, internal, "gpu_driver", "turnip").unwrap();
        fs::remove_dir_all(internal.join("gpu_drivers")).unwrap();
        let (_, driver) = resolve_gpu(&folder, internal, "turnip").unwrap();
        assert_eq!(driver, "system");

        fixture.drop_fixture();
    }

    #[test]
    fn full_reset_removes_only_the_game_settings_file() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        let game_settings = game_settings_path(&folder);
        fs::write(&game_settings, "frame_cap = 20\n").unwrap();
        fs::write(game_settings.with_extension("new"), "frame_cap = 30\n").unwrap();
        fs::write(folder.join("game.3ds"), "rom").unwrap();
        fs::write(folder.join("data/user-save.sav"), "save").unwrap();
        fs::write(folder.join("data/shaders-cache.bin"), "shader").unwrap();
        let global = internal.join("config/settings.toml");

        reset(&folder).unwrap();

        assert!(!game_settings.exists());
        assert!(!game_settings.with_extension("new").exists());
        assert_eq!(fs::read_to_string(folder.join("game.3ds")).unwrap(), "rom");
        assert_eq!(
            fs::read_to_string(folder.join("data/user-save.sav")).unwrap(),
            "save"
        );
        assert_eq!(
            fs::read_to_string(folder.join("data/shaders-cache.bin")).unwrap(),
            "shader"
        );
        assert_eq!(fs::read_to_string(&global).unwrap(), "frame_cap = 60\n");
        let reset: Value =
            serde_json::from_str(&snapshot(&folder, internal, "system").unwrap()).unwrap();
        let cap = reset["rows"]
            .as_array()
            .unwrap()
            .iter()
            .find(|row| row["id"] == "frame_cap")
            .unwrap();
        assert_eq!(cap["value"], "60");
        assert_eq!(cap["followsDefault"], true);
        fixture.drop_fixture();
    }
}
