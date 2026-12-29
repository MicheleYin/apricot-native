//! The Android launcher and the in-game menu share this game's settings file.

use std::path::{Path, PathBuf};

use serde_json::{json, Value};

use crate::profile::{self, Profile};
use crate::settings::{
    self, Advanced, Aspect, Buttons, Corner, Cursor, Dpad, GameSettings, Key, Layout, PerformanceHudMode,
    Power, RightStick, SecondaryDisplay, Settings, Speed, Stick, Stretch, TouchControls, Widescreen,
    FAST_FORWARD, FRAME_CAPS, GYRO_SENSITIVITY_PERCENT, HUD_ITEM_BATTERY, HUD_ITEM_CLOCK,
    HUD_ITEM_FRAME_TIME, HUD_ITEM_FPS, HUD_ITEM_GRAPH, HUD_ITEM_ONE_PERCENT_LOW, HUD_ITEM_PACE,
    HUD_ITEM_POWER, HUD_ITEM_SOC_TEMP, HUD_ITEM_TIME_LEFT, SMALL_SIZES, SMALL_SOLIDS, UNLIMITED,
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

fn bool_override_choices() -> Vec<Choice> {
    vec![
        choice("Default (global)", "default"),
        choice("Off", "false"),
        choice("On", "true"),
    ]
}

fn hud_items_mask(value: &str) -> Result<u16, String> {
    let mut mask = 0;
    for item in value.split(',').filter(|item| !item.is_empty()) {
        let bit = match item {
            "fps" => HUD_ITEM_FPS,
            "pace" => HUD_ITEM_PACE,
            "graph" => HUD_ITEM_GRAPH,
            "frame" => HUD_ITEM_FRAME_TIME,
            "one_percent_low" => HUD_ITEM_ONE_PERCENT_LOW,
            "soc" => HUD_ITEM_SOC_TEMP,
            "battery" => HUD_ITEM_BATTERY,
            "power" => HUD_ITEM_POWER,
            "time_left" => HUD_ITEM_TIME_LEFT,
            "clock" => HUD_ITEM_CLOCK,
            _ => return Err(format!("unknown HUD item: {item}")),
        };
        mask |= bit;
    }
    Ok(mask)
}

fn hud_items_value(mask: u16) -> String {
    [
        ("fps", HUD_ITEM_FPS),
        ("pace", HUD_ITEM_PACE),
        ("graph", HUD_ITEM_GRAPH),
        ("frame", HUD_ITEM_FRAME_TIME),
        ("one_percent_low", HUD_ITEM_ONE_PERCENT_LOW),
        ("soc", HUD_ITEM_SOC_TEMP),
        ("battery", HUD_ITEM_BATTERY),
        ("power", HUD_ITEM_POWER),
        ("time_left", HUD_ITEM_TIME_LEFT),
        ("clock", HUD_ITEM_CLOCK),
    ]
    .into_iter()
    .filter_map(|(name, bit)| (mask & bit != 0).then_some(name))
    .collect::<Vec<_>>()
    .join(",")
}

fn sensitivity_label(percent: u16) -> &'static str {
    match percent {
        50 => "0.5x",
        75 => "0.75x",
        100 => "1.0x",
        125 => "1.25x",
        150 => "1.5x",
        200 => "2.0x",
        _ => "Custom",
    }
}

fn sensitivity_choices() -> Vec<Choice> {
    std::iter::once(choice("Default (global)", "default"))
        .chain(
            GYRO_SENSITIVITY_PERCENT
                .iter()
                .map(|&percent| choice(sensitivity_label(percent), percent.to_string())),
        )
        .collect()
}

/// Matches the in-game Advanced menu: only a few advanced flags apply live;
/// language / region / resolution / the rest need a game restart.
fn requires_restart(id: &str) -> bool {
    match id {
        "language"
        | "region"
        | "camera_enabled"
        | "microphone_enabled"
        | "amiibo_enabled"
        | "resolution"
        | "renderer"
        | "gpu_driver"
        | "widescreen"
        | "global:widescreen"
        | "advanced-reset"
        | "global:advanced-reset" => true,
        _ if id.starts_with("advanced:") => advanced_key_needs_restart(&id["advanced:".len()..]),
        _ if id.starts_with("global:advanced:") => {
            advanced_key_needs_restart(&id["global:advanced:".len()..])
        }
        _ => false,
    }
}

fn advanced_key_needs_restart(key: &str) -> bool {
    !matches!(
        key,
        "skip_bottom"
            | "skip_right_eye"
            | "shown_only"
            | "frame_skip"
            | "dynamic_resolution"
            | "dynamic_downscale"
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
        "help": crate::copy::for_id(id),
        "group": row_group(section, id),
        "choices": choices.into_iter().map(|choice| json!({"label": choice.label, "value": choice.value})).collect::<Vec<_>>(),
    })
}

fn row_group(section: &str, id: &str) -> &'static str {
    if section == "Advanced" {
        return id.strip_prefix("advanced:").map(advanced_group).unwrap_or("");
    }
    if section == "Picture" {
        return picture_group(id);
    }
    ""
}

fn renderer_name(renderer: settings::Renderer) -> &'static str {
    match renderer {
        settings::Renderer::Vulkan => "vulkan",
        settings::Renderer::Gles => "gles",
    }
}

fn driver_choices(internal: &Path, with_default: bool) -> Vec<Choice> {
    let dir = internal.join("drivers");
    let built_in = dir.join(settings::BUILT_IN).join("meta.json").is_file();
    let mut choices = Vec::new();
    if with_default {
        choices.push(choice("Default (global)", "default"));
    }
    choices.extend(
        settings::drivers(&dir, built_in)
            .into_iter()
            .map(|(value, label)| choice(label, value)),
    );
    choices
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

fn layouts() -> [(Layout, bool, &'static str, &'static str); 10] {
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
        (Layout::Overlay, false, "overlay", "Overlay"),
        (Layout::Hybrid, false, "hybrid", "Hybrid"),
        (Layout::Custom, false, "custom", "Custom (experimental)"),
    ]
}

fn resolution_label(scale: f32) -> String {
    if (scale - 1.0).abs() < 0.01 {
        "Native".into()
    } else if (scale - scale.round()).abs() < 0.01 {
        format!("{}x", scale.round() as i32)
    } else {
        format!("{scale}x")
    }
}

fn resolution_value(scale: f32) -> String {
    if (scale - 1.0).abs() < 0.01 {
        "1.0".into()
    } else {
        format!("{scale}")
    }
}

fn allowed_resolution(scale: f32) -> bool {
    settings::resolutions()
        .iter()
        .any(|candidate| (*candidate - scale).abs() < 0.01)
        || ((0.5..=settings::resolution_max()).contains(&scale)
            && ((scale * 4.0).round() - scale * 4.0).abs() < 0.01)
}

fn downscale_choices(include_default: bool) -> Vec<Choice> {
    let mut choices = Vec::new();
    if include_default {
        choices.push(choice("Default (global)", "default"));
    }
    choices.extend(crate::pacing::downscale_steps().map(|percent| {
        choice(format!("{percent}%"), percent.to_string())
    }));
    choices
}

fn frame_cap_choices(include_default: bool) -> Vec<Choice> {
    let caps = crate::pacing::caps(zakuro_gpu::refresh_rate());
    let mut choices = Vec::new();
    if include_default {
        choices.push(choice("Default", "default"));
    }
    choices.extend(caps.into_iter().map(|cap| {
        choice(
            if cap == UNLIMITED {
                "Unlimited".into()
            } else {
                format!("{cap} FPS")
            },
            cap.to_string(),
        )
    }));
    choices
}

fn filter_choices(include_default: bool) -> Vec<Choice> {
    let mut choices = Vec::new();
    if include_default {
        choices.push(choice("Default (global)", "default"));
    }
    choices.extend(
        crate::filters::choices()
            .into_iter()
            .map(|(label, value)| choice(label, value)),
    );
    choices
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
        "shared_shaders" => advanced.shared_shaders.to_string(),
        "separable_shaders" => advanced.separable_shaders.to_string(),
        "new3ds" => advanced.new3ds.to_string(),
        "third_core" => advanced.third_core.to_string(),
        "second_core" => advanced.second_core.to_string(),
        "unlock_frame_rate" => advanced.unlock_frame_rate.to_string(),
        "aa_cap" => advanced.aa_cap.to_string(),
        "dynamic_resolution" => advanced.dynamic_resolution.to_string(),
        "dynamic_downscale" => crate::pacing::clamp_downscale(advanced.dynamic_downscale).to_string(),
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
    if name == "dynamic_downscale" {
        let Ok(parsed) = value.parse::<u32>() else {
            return false;
        };
        if parsed > crate::pacing::DOWNSCALE_MAX || parsed % crate::pacing::DOWNSCALE_STEP != 0 {
            return false;
        }
        advanced.dynamic_downscale = parsed;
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
        "shared_shaders" => &mut advanced.shared_shaders,
        "separable_shaders" => &mut advanced.separable_shaders,
        "new3ds" => &mut advanced.new3ds,
        "third_core" => &mut advanced.third_core,
        "second_core" => &mut advanced.second_core,
        "unlock_frame_rate" => &mut advanced.unlock_frame_rate,
        "aa_cap" => &mut advanced.aa_cap,
        "dynamic_resolution" => &mut advanced.dynamic_resolution,
        _ => return false,
    };
    *target = parsed;
    true
}

pub const ADVANCED: [(&str, &str, bool); 43] = [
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
    ("unlock_frame_rate", "Unlock frame rate", true),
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
    ("background_shaders", "Background shader compiling", true),
    ("stand_ins", "Shader stand-ins", true),
    ("shared_shaders", "Shared shaders", true),
    ("separable_shaders", "Separable shaders", true),
    ("new3ds", "New 3DS mode", true),
    ("recompiled", "Recompiled CPU", true),
    ("realtime_gpu", "Real-time GPU", true),
    ("third_core", "New 3DS third core", true),
    ("second_core", "3DS second core", true),
    ("exact_events", "Exact event timing", true),
    ("prewarm", "Shader prewarm", true),
    ("read_ahead", "ROM read-ahead", true),
    ("aa_cap", "Cap AA upscaling", true),
    ("dynamic_resolution", "Adaptive resolution", true),
    ("dynamic_downscale", "Downscale", false),
];

/// Pocket Native's Advanced pages, used as headings on the Android lists.
fn advanced_group(key: &str) -> &'static str {
    match key {
        "gpu_drawing" | "gpu_vertices" | "gpu_transfers" | "gpu_texture_copies" | "in_place"
        | "past_drawing" | "etc1" | "etc1a4" | "generic_shaders" | "generic_lighting"
        | "draw_ranges" | "gpu_thread" | "background_shaders" | "stand_ins"
        | "shared_shaders" | "separable_shaders" | "new3ds" | "aa_cap" | "dynamic_resolution"
        | "dynamic_downscale" => "Graphics",
        "recompiled" | "realtime_gpu" | "third_core" | "second_core" => "CPU",
        "exact_events" | "prewarm" | "read_ahead" => "Loading",
        _ => "Speed hacks",
    }
}

fn picture_group(id: &str) -> &'static str {
    match id {
        "small_corner" | "small_size" | "small_solid" => "Overlay",
        "resolution" | "smooth" | "advanced:dynamic_resolution" | "advanced:dynamic_downscale" => {
            "Scaling"
        }
        "renderer" | "gpu_driver" => "Graphics API",
        "interpolate_to" | "show_building" | "show_saving" => "Performance",
        _ => "Screen",
    }
}

/// A typed JSON view of the same TOML `GameSettings` the game menu loads.
pub fn snapshot(folder: &Path, internal: &Path) -> Result<String, String> {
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

    let widescreen = game.widescreen.unwrap_or(global.widescreen);
    rows.push(row(
        "Picture",
        "widescreen",
        "Widescreen",
        widescreen.as_str(),
        game.widescreen.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain([
                choice("Auto", "Auto"),
                choice("On", "On"),
                choice("Off", "Off"),
            ])
            .collect(),
    ));
    let filter = game
        .filter
        .clone()
        .unwrap_or_else(|| global.filter.clone());
    rows.push(row(
        "Picture",
        "filter",
        "Filter",
        if filter.is_empty() { "off".into() } else { filter },
        game.filter.is_none(),
        filter_choices(true),
    ));
    rows.push(row(
        "Picture",
        "aspect",
        "Aspect ratio",
        match game.aspect.unwrap_or(global.aspect) {
            Aspect::Original => "Original",
            Aspect::Integer => "Integer",
            Aspect::FourThree => "FourThree",
            Aspect::SixteenTen => "SixteenTen",
            Aspect::SixteenNine => "SixteenNine",
            Aspect::Stretch => "Stretch",
            Aspect::Crop => "Crop",
        },
        game.aspect.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain([
                choice("Original", "Original"),
                choice("Integer scale", "Integer"),
                choice("4:3", "FourThree"),
                choice("16:10", "SixteenTen"),
                choice("16:9", "SixteenNine"),
                // Distinct from Stretch panels: fills the layout area, not per-display.
                choice("Stretch to fill", "Stretch"),
                choice("Crop (4:3 middle)", "Crop"),
            ])
            .collect(),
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
    if matches!(
        game.layout.unwrap_or(global.layout),
        Layout::Overlay
    ) {
        let corner = game.small_corner.unwrap_or(global.small_corner);
        rows.push(row(
            "Picture",
            "small_corner",
            "Overlay corner",
            corner.as_str(),
            game.small_corner.is_none(),
            std::iter::once(choice("Default (global)", "default"))
                .chain(Corner::ALL.map(|corner| {
                    choice(
                        match corner {
                            Corner::TopRight => "Top right",
                            Corner::TopLeft => "Top left",
                            Corner::BottomRight => "Bottom right",
                            Corner::BottomLeft => "Bottom left",
                        },
                        corner.as_str(),
                    )
                }))
                .collect(),
        ));
        let size = game.small_size.unwrap_or(global.small_size);
        rows.push(row(
            "Picture",
            "small_size",
            "Overlay size",
            size.to_string(),
            game.small_size.is_none(),
            std::iter::once(choice("Default (global)", "default"))
                .chain(SMALL_SIZES.iter().map(|size| choice(format!("{size}%"), size.to_string())))
                .collect(),
        ));
        let solid = game.small_solid.unwrap_or(global.small_solid);
        rows.push(row(
            "Picture",
            "small_solid",
            "Overlay opacity",
            solid.to_string(),
            game.small_solid.is_none(),
            std::iter::once(choice("Default (global)", "default"))
                .chain(SMALL_SOLIDS.iter().map(|solid| choice(format!("{solid}%"), solid.to_string())))
                .collect(),
        ));
    }

    let resolution = game.resolution.unwrap_or(global.resolution);
    rows.push(row(
        "Picture",
        "resolution",
        "Render resolution",
        resolution_value(resolution),
        game.resolution.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain(
                settings::resolutions()
                    .into_iter()
                    .map(|scale| choice(resolution_label(scale), resolution_value(scale))),
            )
            .collect(),
    ));
    rows.push(row(
        "Picture",
        "smooth",
        "Smooth filtering",
        if game.smooth.unwrap_or(global.smooth) {
            "true"
        } else {
            "false"
        },
        game.smooth.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain([
                choice("On (softer)", "true"),
                choice("Off (sharp pixels)", "false"),
            ])
            .collect(),
    ));
    let advanced = Advanced::of(&game, &profile, &global.advanced);
    rows.push(row(
        "Picture",
        "advanced:dynamic_resolution",
        "Adaptive resolution",
        advanced.dynamic_resolution.to_string(),
        game.advanced.is_none() || game.advanced_defaults.contains("dynamic_resolution"),
        vec![
            choice("Default (global)", "default"),
            choice("Off", "false"),
            choice("On", "true"),
        ],
    ));
    rows.push(row(
        "Picture",
        "advanced:dynamic_downscale",
        "Downscale",
        crate::pacing::clamp_downscale(advanced.dynamic_downscale).to_string(),
        game.advanced.is_none() || game.advanced_defaults.contains("dynamic_downscale"),
        downscale_choices(true),
    ));
    let crashed = settings::crashed() != settings::Crashed::No;
    let gpu = settings::remembered_gpu();
    let renderer = game.renderer.unwrap_or_else(|| global.renderer(&gpu, crashed));
    rows.push(row(
        "Picture",
        "renderer",
        "Graphics API",
        renderer_name(renderer),
        game.renderer.is_none(),
        vec![
            choice("Default (global)", "default"),
            choice("OpenGL ES", "gles"),
            choice("Vulkan", "vulkan"),
        ],
    ));
    let driver = game
        .gpu_driver
        .clone()
        .unwrap_or_else(|| global.gpu_driver(&gpu, crashed).to_owned());
    let mut drivers = driver_choices(internal, true);
    if !drivers.iter().any(|choice| choice.value == driver) {
        drivers.push(choice(driver.clone(), driver.clone()));
    }
    rows.push(row(
        "Picture",
        "gpu_driver",
        "GPU driver",
        driver,
        game.gpu_driver.is_none(),
        drivers,
    ));
    rows.push(row(
        "Picture",
        "interpolate_to",
        "Frame interpolation",
        game.interpolate_to
            .unwrap_or(global.interpolate_to)
            .to_string(),
        game.interpolate_to.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain([
                choice("Off", "0"),
                choice("Up to 30 fps", "30"),
                choice("Up to 60 fps", "60"),
            ])
            .collect(),
    ));
    rows.push(row(
        "Picture",
        "show_building",
        "Shader popup",
        if game.show_building.unwrap_or(global.show_building) {
            "true"
        } else {
            "false"
        },
        game.show_building.is_none(),
        bool_override_choices(),
    ));
    rows.push(row(
        "Picture",
        "show_saving",
        "Saving popup",
        if game.show_saving.unwrap_or(global.show_saving) {
            "true"
        } else {
            "false"
        },
        game.show_saving.is_none(),
        bool_override_choices(),
    ));

    let cap = game.frame_cap.unwrap_or(global.frame_cap);
    let mut cap_choices = frame_cap_choices(true);
    if !cap_choices.iter().any(|choice| choice.value == cap.to_string()) {
        cap_choices.push(choice(
            if cap == UNLIMITED {
                "Unlimited".into()
            } else {
                format!("{cap} FPS")
            },
            cap.to_string(),
        ));
    }
    rows.push(row(
        "Speed",
        "frame_cap",
        "Frame cap",
        cap.to_string(),
        game.frame_cap.is_none(),
        cap_choices,
    ));
    let fast = game.fast_forward.unwrap_or(global.fast_forward);
    rows.push(row(
        "Speed",
        "fast_forward",
        "Fast forward",
        fast.to_string(),
        game.fast_forward.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain(FAST_FORWARD.iter().map(|&speed| {
                choice(settings::fast_forward_label(speed), speed.to_string())
            }))
            .collect(),
    ));
    rows.push(row(
        "Speed",
        "power",
        "Power",
        format!("{:?}", game.power.unwrap_or(global.power)),
        game.power.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain([
                choice("Saver", "Saver"),
                choice("Balanced", "Balanced"),
                choice("Performance", "Performance"),
            ])
            .collect(),
    ));
    rows.push(row(
        "Speed",
        "global:save_states",
        "Save states",
        if global.save_states { "true" } else { "false" },
        false,
        vec![choice("Off", "false"), choice("On", "true")],
    ));
    let hud_follows_default =
        game.performance_hud_mode.is_none() && game.show_performance.is_none();
    let hud_mode = game
        .performance_hud_mode
        .or_else(|| {
            game.show_performance.map(|enabled| {
                if enabled {
                    PerformanceHudMode::Full
                } else {
                    PerformanceHudMode::Off
                }
            })
        })
        .unwrap_or_else(|| global.resolved_performance_hud_mode());
    rows.push(row(
        "Speed",
        "hud_mode",
        "Performance HUD mode",
        hud_mode.as_str(),
        hud_follows_default,
        std::iter::once(choice("Default (global)", "default"))
            .chain([
                choice("Off", "off"),
                choice("Minimal", "minimal"),
                choice("Normal", "normal"),
                choice("Full", "full"),
                choice("Custom", "custom"),
            ])
            .collect(),
    ));

    rows.push(row(
        "Controls",
        "global:fast_forward_shortcut",
        "Fast forward shortcut",
        if global.fast_forward_shortcut.is_empty() {
            "off".into()
        } else {
            global.fast_forward_shortcut.clone()
        },
        false,
        vec![
            choice("Off", "off"),
            choice("FN+R2", "FN+R2"),
            choice("Select+R2", "Select+R2"),
        ],
    ));
    rows.push(row(
        "Controls",
        "touch_speed",
        "Touch cursor speed",
        format!("{:?}", game.touch_speed.unwrap_or(global.touch_speed)),
        game.touch_speed.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain([
                choice("Slow", "Slow"),
                choice("Normal", "Normal"),
                choice("Fast", "Fast"),
            ])
            .collect(),
    ));
    rows.push(row(
        "Controls",
        "cursor",
        "Touch cursor",
        format!("{:?}", game.cursor.unwrap_or(global.cursor)),
        game.cursor.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain([
                choice("Auto", "Auto"),
                choice("Shown", "Shown"),
                choice("Hidden", "Hidden"),
            ])
            .collect(),
    ));
    rows.push(row(
        "Controls",
        "buttons_layout",
        "A/B layout",
        format!("{:?}", game.buttons_layout.unwrap_or(global.buttons)),
        game.buttons_layout.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain([choice("Nintendo", "Nintendo"), choice("Xbox", "Xbox")])
            .collect(),
    ));
    rows.push(row(
        "Controls",
        "left_stick",
        "Left stick",
        match game.left_stick.unwrap_or(global.left_stick) {
            Stick::CirclePad => "CirclePad",
            Stick::Dpad => "Dpad",
            Stick::Touch => "Touch",
        },
        game.left_stick.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain([
                choice("Circle pad", "CirclePad"),
                choice("D-pad", "Dpad"),
                choice("Touch cursor", "Touch"),
            ])
            .collect(),
    ));
    rows.push(row(
        "Controls",
        "dpad",
        "D-pad",
        match game.dpad.unwrap_or(global.dpad) {
            Dpad::Dpad => "Dpad",
            Dpad::CirclePad => "CirclePad",
            Dpad::Touch => "Touch",
        },
        game.dpad.is_none(),
        std::iter::once(choice("Default (global)", "default"))
            .chain([
                choice("D-pad", "Dpad"),
                choice("Circle pad", "CirclePad"),
                choice("Touch cursor", "Touch"),
            ])
            .collect(),
    ));
    for (id, label, enabled) in [
        (
            "camera_enabled",
            "Camera",
            game.camera_enabled.unwrap_or(global.camera_enabled),
        ),
        (
            "microphone_enabled",
            "Microphone",
            game.microphone_enabled.unwrap_or(global.microphone_enabled),
        ),
        (
            "motion_enabled",
            "Motion sensors",
            game.motion_enabled.unwrap_or(global.motion_enabled),
        ),
    ] {
        rows.push(row(
            "Controls",
            id,
            label,
            if enabled { "true" } else { "false" },
            match id {
                "camera_enabled" => game.camera_enabled.is_none(),
                "microphone_enabled" => game.microphone_enabled.is_none(),
                _ => game.motion_enabled.is_none(),
            },
            bool_override_choices(),
        ));
    }
    let amiibo_enabled = game.amiibo_enabled.unwrap_or(global.amiibo_enabled);
    rows.push(row(
        "NFC / Amiibo",
        "amiibo_enabled",
        "Amiibo support",
        if amiibo_enabled { "true" } else { "false" },
        game.amiibo_enabled.is_none(),
        vec![
            choice("Default (global)", "default"),
            choice("Off", "false"),
            choice("On", "true"),
        ],
    ));
    // Show Amiibo data status
    let amiibo_data_dir = folder.join("data/amiibo");
    let amiibo_with_data = if amiibo_data_dir.exists() {
        std::fs::read_dir(&amiibo_data_dir)
            .ok()
            .map(|entries| entries.filter_map(|e| e.ok()).count())
            .unwrap_or(0)
    } else {
        0
    };
    if amiibo_with_data > 0 {
        rows.push(json!({
            "section": "NFC / Amiibo",
            "id": "amiibo_data_status",
            "label": "Saved Amiibo data",
            "value": format!("{} Amiibo", amiibo_with_data),
            "help": "Game data saved on these Amiibo. Reset data in-game or via Advanced settings.",
            "choices": [],
            "followsDefault": false,
            "requiresRestart": false
        }));
    }
    let gyro_sensitivity = game
        .gyro_sensitivity
        .unwrap_or(global.gyro_sensitivity);
    rows.push(row(
        "Controls",
        "gyro_sensitivity",
        "Gyroscope sensitivity",
        gyro_sensitivity.to_string(),
        game.gyro_sensitivity.is_none(),
        sensitivity_choices(),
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
    let default_language = global
        .language
        .unwrap_or(zakuro_core::services::cfg::LANGUAGE_ENGLISH);
    let language = game.language.unwrap_or(default_language) as usize;
    rows.push(row(
        "Profile",
        "language",
        "Game language",
        language_names.get(language).copied().unwrap_or("Unknown"),
        game.language.is_none(),
        std::iter::once(choice(
            format!(
                "Default ({})",
                language_names
                    .get(default_language as usize)
                    .copied()
                    .unwrap_or("English")
            ),
            "default",
        ))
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
    let default_region = global.region;
    let region = game.region.or(default_region).map(|region| region as usize);
    rows.push(row(
        "Profile",
        "region",
        "Game region",
        region
            .and_then(|region| region_names.get(region).copied())
            .unwrap_or("Default"),
        game.region.is_none(),
        std::iter::once(choice(
            default_region
                .map(|region| {
                    format!(
                        "Default ({})",
                        region_names.get(region as usize).copied().unwrap_or("Unknown")
                    )
                })
                .unwrap_or_else(|| "Default (Auto)".into()),
            "default",
        ))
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
        let global_option = profile
            .title_id
            .map(|title_id| profile::option_key(title_id, &option.name))
            .and_then(|key| global.profile_options.get(&key).copied());
        let enabled = game
            .options
            .get(&option.name)
            .copied()
            .or(global_option)
            .unwrap_or(option.default);
        rows.push(row(
            "Profile options",
            &format!("option:{}", option.name),
            &option.name,
            &option.values[enabled as usize],
            follows_default,
            vec![
                choice("Default (global)", "default"),
                choice(&option.values[0], "false"),
                choice(&option.values[1], "true"),
            ],
        ));
    }

    let default_right_stick = match global.right_stick {
        RightStick::CStick => "Default (C-stick)",
        RightStick::Cursor => "Default (touch cursor)",
    };
    let right_stick_value = match game.right_stick {
        Some(RightStick::CStick) => "C-stick + ZL/ZR",
        Some(RightStick::Cursor) => "Touch cursor",
        None => default_right_stick,
    };
    rows.push(row(
        "Controls",
        "right_stick",
        "Right stick",
        right_stick_value,
        game.right_stick.is_none(),
        vec![
            choice("Default", "default"),
            choice("C-stick + ZL/ZR", "CStick"),
            choice("Touch cursor", "Cursor"),
        ],
    ));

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
            .chain([
                choice("L2 / ZL", "L2"),
                choice("R2 / ZR", "R2"),
            ])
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
            vec![
                choice("Default (global)", "default"),
                choice("Off", "false"),
                choice("On", "true"),
            ]
        } else if key == "dynamic_downscale" {
            downscale_choices(true)
        } else {
            vec![
                choice("Default (global)", "default"),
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
            game.advanced.is_none() || game.advanced_defaults.contains(key),
            choices,
        ));
    }

    serde_json::to_string(&json!({
        "title": folder.file_name().unwrap_or_default().to_string_lossy(),
        "advancedOverride": game.advanced.is_some() || !game.advanced_defaults.is_empty(),
        "hudItems": hud_items_value(game.performance_hud_items.unwrap_or(global.performance_hud_items)),
        "hudItemsOverride": game.performance_hud_items.is_some(),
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
        "aspect" => {
            game.aspect = if value == "default" {
                None
            } else {
                Some(match value {
                    "Original" => Aspect::Original,
                    "Integer" => Aspect::Integer,
                    "FourThree" => Aspect::FourThree,
                    "SixteenTen" => Aspect::SixteenTen,
                    "SixteenNine" => Aspect::SixteenNine,
                    "Stretch" => Aspect::Stretch,
                    "Crop" => Aspect::Crop,
                    _ => return Err("unknown aspect".into()),
                })
            };
        }
        "widescreen" => {
            game.widescreen = if value == "default" {
                None
            } else {
                Some(Widescreen::parse(value).ok_or("unknown widescreen")?)
            };
        }
        "filter" => {
            game.filter = if value == "default" {
                None
            } else if value == "off" || value.is_empty() {
                Some(String::new())
            } else {
                Some(value.to_owned())
            };
        }
        "small_corner" => {
            game.small_corner = if value == "default" {
                None
            } else {
                Some(Corner::parse(value).ok_or("unknown overlay corner")?)
            };
        }
        "small_size" => {
            game.small_size = if value == "default" {
                None
            } else {
                let size = value.parse::<u32>().map_err(|_| "invalid overlay size")?;
                if !SMALL_SIZES.contains(&size) {
                    return Err("invalid overlay size".into());
                }
                Some(size)
            };
        }
        "small_solid" => {
            game.small_solid = if value == "default" {
                None
            } else {
                let solid = value.parse::<u32>().map_err(|_| "invalid overlay opacity")?;
                if !SMALL_SOLIDS.contains(&solid) {
                    return Err("invalid overlay opacity".into());
                }
                Some(solid)
            };
        }
        "resolution" => {
            game.resolution = if value == "default" {
                None
            } else {
                let scale = value.parse::<f32>().map_err(|_| "invalid resolution")?;
                if !allowed_resolution(scale) {
                    return Err("invalid resolution".into());
                }
                Some(scale)
            };
        }
        "renderer" => {
            game.renderer = match value {
                "default" => None,
                "gles" => Some(settings::Renderer::Gles),
                "vulkan" => Some(settings::Renderer::Vulkan),
                _ => return Err("unknown renderer".into()),
            };
        }
        "gpu_driver" => {
            if value == "default" {
                game.gpu_driver = None;
            } else if value.is_empty()
                || value.len() > 64
                || !value.bytes().enumerate().all(|(at, byte)| {
                    byte.is_ascii_alphanumeric()
                        || byte == b'_'
                        || (at > 0 && matches!(byte, b'.' | b'-'))
                })
            {
                return Err("unknown GPU driver".into());
            } else {
                game.gpu_driver = Some(value.to_owned());
            }
        }
        "smooth" => {
            game.smooth = if value == "default" {
                None
            } else {
                Some(value.parse::<bool>().map_err(|_| "invalid smooth value")?)
            };
        }
        "interpolate_to" => {
            game.interpolate_to = if value == "default" {
                None
            } else {
                let fps = value.parse::<u32>().map_err(|_| "invalid interpolate_to")?;
                if fps != 0 && fps != 30 && fps != 60 {
                    return Err("invalid interpolate_to".into());
                }
                Some(fps)
            };
        }
        "hud_mode" => {
            if value == "default" {
                game.performance_hud_mode = None;
                game.show_performance = None;
            } else {
                let mode = PerformanceHudMode::parse(value)
                    .ok_or_else(|| "unknown performance HUD mode".to_string())?;
                game.performance_hud_mode = Some(mode);
                game.show_performance = Some(mode != PerformanceHudMode::Off);
            }
        }
        "hud_items" => {
            game.performance_hud_items = if value == "default" {
                None
            } else {
                Some(hud_items_mask(value)?)
            };
        }
        "show_performance" => {
            if value == "default" {
                game.show_performance = None;
                game.performance_hud_mode = None;
            } else {
                let enabled = value.parse::<bool>().map_err(|_| "invalid show_performance")?;
                game.performance_hud_mode = Some(if enabled {
                    PerformanceHudMode::Full
                } else {
                    PerformanceHudMode::Off
                });
                game.show_performance = Some(enabled);
            }
        }
        "show_building" => {
            game.show_building = if value == "default" {
                None
            } else {
                Some(value.parse::<bool>().map_err(|_| "invalid show_building")?)
            };
        }
        "show_saving" => {
            game.show_saving = if value == "default" {
                None
            } else {
                Some(value.parse::<bool>().map_err(|_| "invalid show_saving")?)
            };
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
        "fast_forward" => {
            game.fast_forward = if value == "default" {
                None
            } else {
                let speed = value.parse::<u32>().map_err(|_| "invalid fast forward")?;
                if !FAST_FORWARD.contains(&speed) {
                    return Err("invalid fast forward".into());
                }
                Some(speed)
            };
        }
        "power" => {
            game.power = if value == "default" {
                None
            } else {
                Some(match value {
                    "Saver" => Power::Saver,
                    "Balanced" => Power::Balanced,
                    "Performance" => Power::Performance,
                    _ => return Err("unknown power".into()),
                })
            };
        }
        "touch_speed" => {
            game.touch_speed = if value == "default" {
                None
            } else {
                Some(match value {
                    "Slow" => Speed::Slow,
                    "Normal" => Speed::Normal,
                    "Fast" => Speed::Fast,
                    _ => return Err("unknown touch_speed".into()),
                })
            };
        }
        "cursor" => {
            game.cursor = if value == "default" {
                None
            } else {
                Some(match value {
                    "Auto" => Cursor::Auto,
                    "Shown" => Cursor::Shown,
                    "Hidden" => Cursor::Hidden,
                    _ => return Err("unknown cursor".into()),
                })
            };
        }
        "buttons_layout" => {
            game.buttons_layout = if value == "default" {
                None
            } else {
                Some(match value {
                    "Nintendo" => Buttons::Nintendo,
                    "Xbox" => Buttons::Xbox,
                    _ => return Err("unknown buttons layout".into()),
                })
            };
        }
        "left_stick" => {
            game.left_stick = if value == "default" {
                None
            } else {
                Some(match value {
                    "CirclePad" => Stick::CirclePad,
                    "Dpad" => Stick::Dpad,
                    "Touch" => Stick::Touch,
                    _ => return Err("unknown left_stick".into()),
                })
            };
        }
        "dpad" => {
            game.dpad = if value == "default" {
                None
            } else {
                Some(match value {
                    "Dpad" => Dpad::Dpad,
                    "CirclePad" => Dpad::CirclePad,
                    "Touch" => Dpad::Touch,
                    _ => return Err("unknown dpad".into()),
                })
            };
        }
        "camera_enabled" => {
            game.camera_enabled = if value == "default" {
                None
            } else {
                Some(value.parse::<bool>().map_err(|_| "invalid camera setting")?)
            };
        }
        "microphone_enabled" => {
            game.microphone_enabled = if value == "default" {
                None
            } else {
                Some(
                    value
                        .parse::<bool>()
                        .map_err(|_| "invalid microphone setting")?,
                )
            };
        }
        "amiibo_enabled" => {
            game.amiibo_enabled = if value == "default" {
                None
            } else {
                Some(value.parse::<bool>().map_err(|_| "invalid Amiibo setting")?)
            };
        }
        "motion_enabled" => {
            game.motion_enabled = if value == "default" {
                None
            } else {
                Some(
                    value
                        .parse::<bool>()
                        .map_err(|_| "invalid motion setting")?,
                )
            };
        }
        "gyro_sensitivity" => {
            game.gyro_sensitivity = if value == "default" {
                None
            } else {
                let percent = value
                    .parse::<u16>()
                    .map_err(|_| "invalid gyro sensitivity")?;
                if !GYRO_SENSITIVITY_PERCENT.contains(&percent) {
                    return Err("invalid gyro sensitivity".into());
                }
                Some(percent)
            };
        }
        "right_stick" => {
            game.right_stick = if value == "default" {
                None
            } else {
                Some(match value {
                    "CStick" => RightStick::CStick,
                    "Cursor" => RightStick::Cursor,
                    _ => return Err("unknown right stick mode".into()),
                })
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
        "advanced-reset" if value == "default" => {
            game.advanced = None;
            game.advanced_defaults.clear();
        }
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
                    "L2" => Key::L2,
                    "R2" => Key::R2,
                    "Select" => Key::Select,
                    "Start" => Key::Start,
                    "Off" => Key::Off,
                    _ => return Err("unknown handheld button".into()),
                };
                game.buttons.insert(name.to_owned(), key);
            }
        }
        _ if id.starts_with("advanced:") => {
            let key = &id["advanced:".len()..];
            if !ADVANCED.iter().any(|(candidate, _, _)| *candidate == key) {
                return Err("unknown advanced setting or invalid value".into());
            }
            if value == "default" {
                if game.advanced.is_some() {
                    game.advanced_defaults.insert(key.to_owned());
                    if ADVANCED
                        .iter()
                        .all(|(candidate, _, _)| game.advanced_defaults.contains(*candidate))
                    {
                        game.advanced = None;
                        game.advanced_defaults.clear();
                    }
                } else {
                    game.advanced_defaults.remove(key);
                }
            } else {
                let global: Settings = settings::load(&internal.join("config").join("settings.toml"));
                let was_default = game.advanced.is_none();
                let mut advanced = Advanced::of(&game, &profile, &global.advanced);
                if !set_advanced(&mut advanced, key, value) {
                    return Err("unknown advanced setting or invalid value".into());
                }
                if was_default {
                    for (candidate, _, _) in ADVANCED {
                        if candidate != key {
                            game.advanced_defaults.insert(candidate.to_owned());
                        }
                    }
                }
                game.advanced_defaults.remove(key);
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
        "widescreen" => {
            settings.widescreen = Widescreen::parse(value).ok_or("unknown widescreen")?;
        }
        "filter" => {
            settings.filter = if value == "off" || value.is_empty() {
                String::new()
            } else {
                value.to_owned()
            };
        }
        "small_corner" => {
            settings.small_corner = Corner::parse(value).ok_or("unknown overlay corner")?;
        }
        "small_size" => {
            let size = value.parse::<u32>().map_err(|_| "invalid overlay size")?;
            if !SMALL_SIZES.contains(&size) {
                return Err("invalid overlay size".into());
            }
            settings.small_size = size;
        }
        "small_solid" => {
            let solid = value.parse::<u32>().map_err(|_| "invalid overlay opacity")?;
            if !SMALL_SOLIDS.contains(&solid) {
                return Err("invalid overlay opacity".into());
            }
            settings.small_solid = solid;
        }
        "layout" => {
            if let Some((layout, swapped, ..)) = layouts()
                .into_iter()
                .find(|(_, _, candidate, _)| *candidate == value)
            {
                settings.layout = layout;
                settings.swapped = swapped;
            } else {
                return Err("unknown screen layout".into());
            }
        }
        "resolution" => {
            let scale = value.parse::<f32>().map_err(|_| "invalid resolution")?;
            if !allowed_resolution(scale) {
                return Err("invalid resolution".into());
            }
            settings.resolution = scale;
        }
        "frame_cap" => {
            let cap = value.parse::<u32>().map_err(|_| "invalid frame cap")?;
            if !FRAME_CAPS.contains(&cap) {
                return Err("invalid frame cap".into());
            }
            settings.frame_cap = cap;
        }
        "fast_forward" => {
            let speed = value.parse::<u32>().map_err(|_| "invalid fast forward")?;
            if !FAST_FORWARD.contains(&speed) {
                return Err("invalid fast forward".into());
            }
            settings.fast_forward = speed;
        }
        "local_wireless" => {
            settings.local_wireless = value
                .parse::<bool>()
                .map_err(|_| "invalid local wireless")?;
        }
        "save_states" => {
            settings.save_states = value.parse::<bool>().map_err(|_| "invalid save states")?;
        }
        "fast_forward_shortcut" => {
            let name = if value == "off" { "" } else { value };
            if crate::play::shortcut_keys(name).is_none() {
                return Err("unknown fast forward shortcut".into());
            }
            settings.fast_forward_shortcut = name.to_owned();
        }
        "shortcut_menu" | "shortcut_quit" | "shortcut_swap" | "shortcut_one_screen" | "shortcut_dpad" | "shortcut_right_stick" => {
            if crate::play::shortcut_keys(value).is_none() {
                return Err("unknown shortcut".into());
            }
            let slot = match id {
                "shortcut_menu" => &mut settings.shortcut_menu,
                "shortcut_quit" => &mut settings.shortcut_quit,
                "shortcut_swap" => &mut settings.shortcut_swap,
                "shortcut_one_screen" => &mut settings.shortcut_one_screen,
                "shortcut_dpad" => &mut settings.shortcut_dpad,
                _ => &mut settings.shortcut_right_stick,
            };
            *slot = value.to_owned();
        }
        "name" => {
            let name = value.trim();
            if name.is_empty() || name.chars().count() > 10 {
                return Err("invalid console name".into());
            }
            settings.name = name.to_owned();
        }
        "wireless_peers" => {
            settings.wireless_peers = value
                .split([',', ' ', '\n'])
                .map(str::trim)
                .filter(|peer| !peer.is_empty())
                .map(str::to_owned)
                .collect();
        }
        "wireless_port" => {
            let port = value.parse::<u16>().map_err(|_| "invalid wireless port")?;
            if port == 0 {
                return Err("invalid wireless port".into());
            }
            settings.wireless_port = port;
        }
        "room" => {
            settings.room = match value {
                "off" => settings::RoomMode::Off,
                "join" => settings::RoomMode::Join,
                "host" => settings::RoomMode::Host,
                _ => return Err("unknown room mode".into()),
            };
        }
        "room_address" => settings.room_address = value.trim().to_owned(),
        "room_password" => settings.room_password = value.to_owned(),
        "player_favorite" | "player_block" | "player_forget" => {
            let mut parts = value.splitn(3, '\t');
            let player = parts.next().unwrap_or("").trim();
            let name = parts.next().unwrap_or("").trim();
            let address = parts.next().unwrap_or("").trim();
            if player.is_empty() {
                return Err("missing player".into());
            }
            match id {
                "player_favorite" => {
                    crate::play::keep_player(&mut settings.favorites, player, name, address, true);
                    settings.blocked.retain(|kept| kept.id != player);
                }
                "player_block" => {
                    crate::play::keep_player(&mut settings.blocked, player, name, address, true);
                    settings.favorites.retain(|kept| kept.id != player);
                }
                _ => {
                    settings.favorites.retain(|kept| kept.id != player);
                    settings.blocked.retain(|kept| kept.id != player);
                }
            }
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
        "hud_mode" => {
            let mode = PerformanceHudMode::parse(value)
                .ok_or_else(|| "unknown performance HUD mode".to_string())?;
            settings.performance_hud_mode = Some(mode);
            settings.show_performance = mode != PerformanceHudMode::Off;
        }
        "hud_items" => {
            settings.performance_hud_items = hud_items_mask(value)?;
        }
        "show_performance" => {
            settings.show_performance = value
                .parse::<bool>()
                .map_err(|_| "invalid show_performance")?;
            settings.performance_hud_mode = Some(if settings.show_performance {
                PerformanceHudMode::Full
            } else {
                PerformanceHudMode::Off
            });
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
        "language" => {
            settings.language = if value == "default" {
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
            settings.region = if value == "default" {
                None
            } else {
                let region = value.parse::<u8>().map_err(|_| "invalid region")?;
                if region >= 7 {
                    return Err("invalid region".into());
                }
                Some(region)
            };
        }
        _ if id.starts_with("profile_option:") => {
            let (title_id, name) = id["profile_option:".len()..]
                .split_once(':')
                .ok_or("invalid profile option")?;
            let title_id = u64::from_str_radix(title_id, 16)
                .map_err(|_| "invalid profile option title ID")?;
            let profile = profile::find(&internal.join("titles"), title_id)
                .ok_or("unknown profile option")?;
            if !profile.options.iter().any(|option| option.name == name) {
                return Err("unknown profile option".into());
            }
            let key = profile::option_key(title_id, name);
            if value == "default" {
                settings.profile_options.remove(&key);
            } else {
                settings.profile_options.insert(
                    key,
                    value.parse::<bool>().map_err(|_| "invalid profile option")?,
                );
            }
        }
        "camera_enabled" => {
            settings.camera_enabled = value
                .parse::<bool>()
                .map_err(|_| "invalid camera setting")?;
        }
        "amiibo_enabled" => {
            settings.amiibo_enabled = value
                .parse::<bool>()
                .map_err(|_| "invalid Amiibo setting")?;
        }
        "microphone_enabled" => {
            settings.microphone_enabled = value
                .parse::<bool>()
                .map_err(|_| "invalid microphone setting")?;
        }
        "motion_enabled" => {
            settings.motion_enabled = value
                .parse::<bool>()
                .map_err(|_| "invalid motion setting")?;
        }
        "renderer" => {
            settings.renderer = match value {
                "gles" => Some(settings::Renderer::Gles),
                "vulkan" => Some(settings::Renderer::Vulkan),
                _ => return Err("unknown renderer".into()),
            };
        }
        "gpu_driver" => {
            if value.is_empty()
                || value.len() > 64
                || !value.bytes().enumerate().all(|(at, byte)| {
                    byte.is_ascii_alphanumeric()
                        || byte == b'_'
                        || (at > 0 && matches!(byte, b'.' | b'-'))
                })
            {
                return Err("unknown GPU driver".into());
            }
            settings.gpu_driver = Some(value.to_owned());
        }
        "gyro_sensitivity" => {
            let percent = value
                .parse::<u16>()
                .map_err(|_| "invalid gyro sensitivity")?;
            if !GYRO_SENSITIVITY_PERCENT.contains(&percent) {
                return Err("invalid gyro sensitivity".into());
            }
            settings.gyro_sensitivity = percent;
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
pub fn global_settings_snapshot(internal: &Path) -> Result<String, String> {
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
    rows.insert("save_states".into(), json!(settings.save_states.to_string()));
    rows.insert(
        "hud_mode".into(),
        json!(settings.resolved_performance_hud_mode().as_str()),
    );
    rows.insert(
        "hud_items".into(),
        json!(hud_items_value(settings.performance_hud_items)),
    );
    rows.insert(
        "renderer".into(),
        json!(match settings.renderer(&settings::remembered_gpu(), settings::crashed() != settings::Crashed::No) {
            settings::Renderer::Vulkan => "vulkan",
            settings::Renderer::Gles => "gles",
        }),
    );
    rows.insert(
        "gpu_driver".into(),
        json!(settings.gpu_driver(&settings::remembered_gpu(), settings::crashed() != settings::Crashed::No)),
    );
    rows.insert("local_wireless".into(), json!(settings.local_wireless.to_string()));
    rows.insert(
        "fast_forward_shortcut".into(),
        json!(if settings.fast_forward_shortcut.is_empty() {
            "off".to_owned()
        } else {
            settings.fast_forward_shortcut.clone()
        }),
    );
    rows.insert(
        "room".into(),
        json!(match settings.room {
            settings::RoomMode::Off => "off",
            settings::RoomMode::Join => "join",
            settings::RoomMode::Host => "host",
        }),
    );
    rows.insert("room_address".into(), json!(settings.room_address));
    rows.insert("room_password".into(), json!(!settings.room_password.is_empty()));
    rows.insert("wireless_peers".into(), json!(settings.wireless_peers.join(", ")));
    rows.insert("wireless_port".into(), json!(settings.wireless_port.to_string()));
    rows.insert("name".into(), json!(settings.name));
    rows.insert("favorites".into(), json!(settings.favorites));
    rows.insert("blocked".into(), json!(settings.blocked));
    rows.insert(
        "language".into(),
        json!(settings.language.map(|value| value.to_string()).unwrap_or_else(|| "default".into())),
    );
    rows.insert(
        "region".into(),
        json!(settings.region.map(|value| value.to_string()).unwrap_or_else(|| "default".into())),
    );
    rows.insert(
        "profileOptions".into(),
        Value::Array(global_profile_option_rows(internal, &settings)?),
    );
    serde_json::to_string(&Value::Object(rows)).map_err(|error| error.to_string())
}

fn global_profile_option_rows(internal: &Path, settings: &Settings) -> Result<Vec<Value>, String> {
    let titles = internal.join("titles");
    let entries = match std::fs::read_dir(&titles) {
        Ok(entries) => entries,
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => return Ok(Vec::new()),
        Err(error) => return Err(error.to_string()),
    };
    let mut rows = Vec::new();
    for entry in entries {
        let entry = entry.map_err(|error| error.to_string())?;
        if !entry.file_type().map_err(|error| error.to_string())?.is_dir() {
            continue;
        }
        let Some(title_id) = entry
            .file_name()
            .to_str()
            .and_then(|name| u64::from_str_radix(name, 16).ok())
        else {
            continue;
        };
        let Some(profile) = profile::find(&titles, title_id) else {
            continue;
        };
        for option in profile.options {
            let key = profile::option_key(title_id, &option.name);
            let value = settings
                .profile_options
                .get(&key)
                .map(|enabled| enabled.to_string())
                .unwrap_or_else(|| "default".into());
            let default_label = format!(
                "Default ({})",
                option.values[if option.default { 1 } else { 0 }]
            );
            rows.push(json!({
                "id": format!("profile_option:{key}"),
                "gameTitle": profile.name.clone(),
                "label": option.name,
                "description": option.help,
                "value": value,
                "followsDefault": !settings.profile_options.contains_key(&key),
                "choices": [
                    {"label": default_label, "value": "default"},
                    {"label": option.values[0], "value": "false"},
                    {"label": option.values[1], "value": "true"}
                ]
            }));
        }
    }
    rows.sort_by(|left, right| {
        left["gameTitle"]
            .as_str()
            .cmp(&right["gameTitle"].as_str())
            .then_with(|| left["label"].as_str().cmp(&right["label"].as_str()))
    });
    Ok(rows)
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

/// Clears only the per-game overrides belonging to one settings area.
pub fn reset_category(folder: &Path, category: &str) -> Result<(), String> {
    let path = game_settings_path(folder);
    let mut game: GameSettings = settings::load(&path);
    match category {
        "graphics" => {
            game.layout = None;
            game.swapped = None;
            game.aspect = None;
            game.widescreen = None;
            game.filter = None;
            game.small_corner = None;
            game.small_size = None;
            game.small_solid = None;
            game.custom_sideways = None;
            game.custom_upright = None;
            game.resolution = None;
            game.smooth = None;
            game.renderer = None;
            game.gpu_driver = None;
            game.interpolate_to = None;
            game.show_performance = None;
            game.performance_hud_mode = None;
            game.performance_hud_items = None;
            game.show_building = None;
            game.show_saving = None;
            game.frame_cap = None;
            game.fast_forward = None;
            game.power = None;
        }
        "options" => {
            game.language = None;
            game.region = None;
            game.options.clear();
        }
        "controls" => {
            game.buttons.clear();
            game.touch_speed = None;
            game.cursor = None;
            game.buttons_layout = None;
            game.left_stick = None;
            game.dpad = None;
            game.right_stick = None;
            game.camera_enabled = None;
            game.microphone_enabled = None;
            game.motion_enabled = None;
            game.gyro_sensitivity = None;
        }
        "amiibo" => game.amiibo_enabled = None,
        "advanced" => {
            game.advanced = None;
            game.advanced_defaults.clear();
        }
        _ => return Err(format!("unknown game settings category: {category}")),
    }
    let encoded = toml::to_string(&game).map_err(|error| error.to_string())?;
    path.parent()
        .map_or(Ok(()), std::fs::create_dir_all)
        .map_err(|error| error.to_string())?;
    settings::write_safely(&path, encoded.as_bytes()).map_err(|error| error.to_string())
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
    fn global_resolution_allows_up_to_the_device_cap() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        set(&folder, &fixture.0, "global:resolution", "4.0").unwrap();
        let settings: Settings = settings::load(&fixture.0.join("config/settings.toml"));
        assert_eq!(settings.resolution, 4.0);
        let max = settings::resolution_max();
        if max >= 10.0 {
            set(&folder, &fixture.0, "global:resolution", "10.0").unwrap();
            let settings: Settings = settings::load(&fixture.0.join("config/settings.toml"));
            assert_eq!(settings.resolution, 10.0);
        }
        assert!(set(&folder, &fixture.0, "global:resolution", "10.25").is_err());
        fixture.drop_fixture();
    }

    #[test]
    fn stage_two_rows_persist_and_widescreen_needs_a_restart() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        set(&folder, internal, "widescreen", "On").unwrap();
        set(&folder, internal, "filter", "Scanlines").unwrap();
        set(&folder, internal, "layout", "overlay").unwrap();
        set(&folder, internal, "small_corner", "TopLeft").unwrap();
        set(&folder, internal, "fast_forward", "3").unwrap();
        set(&folder, internal, "frame_cap", "90").unwrap();
        set(&folder, internal, "advanced:unlock_frame_rate", "true").unwrap();
        set(&folder, internal, "global:local_wireless", "false").unwrap();
        set(&folder, internal, "global:save_states", "true").unwrap();
        set(&folder, internal, "global:fast_forward_shortcut", "FN+R2").unwrap();
        set(&folder, internal, "global:room", "host").unwrap();
        let encoded = snapshot(&folder, internal).unwrap();
        let parsed: Value = serde_json::from_str(&encoded).unwrap();
        let rows = parsed["rows"].as_array().unwrap();
        let row = |id: &str| rows.iter().find(|row| row["id"] == id).unwrap();
        assert_eq!(row("widescreen")["value"], "On");
        assert_eq!(row("widescreen")["requiresRestart"], true);
        assert_eq!(row("filter")["value"], "Scanlines");
        set(&folder, internal, "filter", "off").unwrap();
        let off: Value = serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
        let off_rows = off["rows"].as_array().unwrap();
        assert_eq!(
            off_rows.iter().find(|row| row["id"] == "filter").unwrap()["value"],
            "off"
        );
        assert_eq!(row("layout")["value"], "Overlay");
        assert_eq!(row("small_corner")["value"], "TopLeft");
        assert_eq!(row("fast_forward")["value"], "3");
        assert_eq!(row("frame_cap")["value"], "90");
        assert_eq!(row("advanced:unlock_frame_rate")["value"], "true");
        let settings: Settings = settings::load(&internal.join("config/settings.toml"));
        assert!(!settings.local_wireless);
        assert!(settings.save_states);
        assert_eq!(settings.fast_forward_shortcut, "FN+R2");
        assert_eq!(settings.room, settings::RoomMode::Host);
        fixture.drop_fixture();
    }

    #[test]
    fn amiibo_setting_inherits_global_and_persists_per_game_override() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        let read_row = |id: &str| {
            let snapshot: Value =
                serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
            snapshot["rows"]
                .as_array()
                .unwrap()
                .iter()
                .find(|row| row["id"] == id)
                .unwrap()
                .clone()
        };

        let initial = read_row("amiibo_enabled");
        assert_eq!(initial["value"], "true");
        assert_eq!(initial["followsDefault"], true);
        assert_eq!(initial["choices"][1]["label"], "Off");
        assert_eq!(initial["choices"][2]["label"], "On");

        set(&folder, internal, "global:amiibo_enabled", "false").unwrap();
        assert_eq!(read_row("amiibo_enabled")["value"], "false");

        set(&folder, internal, "global:amiibo_enabled", "true").unwrap();
        let inherited = read_row("amiibo_enabled");
        assert_eq!(inherited["value"], "true");
        assert_eq!(inherited["followsDefault"], true);
        assert_eq!(inherited["requiresRestart"], true);

        set(&folder, internal, "amiibo_enabled", "false").unwrap();
        assert!(set(&folder, internal, "amiibo_enabled", "sometimes").is_err());
        let overridden = read_row("amiibo_enabled");
        assert_eq!(overridden["value"], "false");
        assert_eq!(overridden["followsDefault"], false);

        set(&folder, internal, "amiibo_enabled", "default").unwrap();
        assert_eq!(read_row("amiibo_enabled")["value"], "true");
        reset_category(&folder, "amiibo").unwrap();
        assert_eq!(read_row("amiibo_enabled")["followsDefault"], true);

        fixture.drop_fixture();
    }

    #[test]
    fn media_and_motion_controls_inherit_validate_and_persist() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        set(&folder, internal, "global:camera_enabled", "false").unwrap();
        set(&folder, internal, "global:microphone_enabled", "true").unwrap();
        set(&folder, internal, "global:motion_enabled", "false").unwrap();
        set(&folder, internal, "global:gyro_sensitivity", "150").unwrap();
        assert!(set(&folder, internal, "global:gyro_sensitivity", "80").is_err());

        let before: Value =
            serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
        let rows = before["rows"].as_array().unwrap();
        let row = |id: &str| rows.iter().find(|row| row["id"] == id).unwrap();
        assert_eq!(row("camera_enabled")["value"], "false");
        assert_eq!(row("camera_enabled")["followsDefault"], true);
        assert_eq!(row("camera_enabled")["requiresRestart"], true);
        assert_eq!(row("microphone_enabled")["value"], "true");
        assert_eq!(row("microphone_enabled")["requiresRestart"], true);
        assert_eq!(row("motion_enabled")["value"], "false");
        assert_eq!(row("gyro_sensitivity")["value"], "150");
        assert_eq!(row("gyro_sensitivity")["followsDefault"], true);

        set(&folder, internal, "camera_enabled", "true").unwrap();
        set(&folder, internal, "microphone_enabled", "false").unwrap();
        set(&folder, internal, "motion_enabled", "true").unwrap();
        set(&folder, internal, "gyro_sensitivity", "75").unwrap();
        assert!(set(&folder, internal, "gyro_sensitivity", "80").is_err());
        assert!(set(&folder, internal, "microphone_enabled", "sometimes").is_err());

        let after: Value =
            serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
        let rows = after["rows"].as_array().unwrap();
        let row = |id: &str| rows.iter().find(|row| row["id"] == id).unwrap();
        assert_eq!(row("camera_enabled")["value"], "true");
        assert_eq!(row("camera_enabled")["followsDefault"], false);
        assert_eq!(row("motion_enabled")["value"], "true");
        assert_eq!(row("gyro_sensitivity")["value"], "75");

        set(&folder, internal, "camera_enabled", "default").unwrap();
        set(&folder, internal, "gyro_sensitivity", "default").unwrap();
        let inherited: Value =
            serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
        let rows = inherited["rows"].as_array().unwrap();
        let row = |id: &str| rows.iter().find(|row| row["id"] == id).unwrap();
        assert_eq!(row("camera_enabled")["value"], "false");
        assert_eq!(row("camera_enabled")["followsDefault"], true);
        assert_eq!(row("gyro_sensitivity")["value"], "150");
        assert_eq!(row("gyro_sensitivity")["followsDefault"], true);

        fixture.drop_fixture();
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
        let encoded = global_settings_snapshot(internal).unwrap();
        let global: Value = serde_json::from_str(&encoded).unwrap();
        assert_eq!(global["override"], true);
        assert_eq!(global["advanced:frame_skip"], "2");

        let before: Value =
            serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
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
        let after: Value = serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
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
            serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
        let frame_skip = reset["rows"]
            .as_array()
            .unwrap()
            .iter()
            .find(|row| row["id"] == "advanced:frame_skip")
            .unwrap();
        assert_eq!(frame_skip["value"], "2");
        assert_eq!(frame_skip["followsDefault"], true);

        set(&folder, internal, "global:advanced-reset", "default").unwrap();
        let cleared = global_settings_snapshot(internal).unwrap();
        let global: Value = serde_json::from_str(&cleared).unwrap();
        assert_eq!(global["override"], false);
        let profile_again: Value =
            serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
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
    fn language_and_region_inherit_general_defaults() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        set(&folder, internal, "global:language", "2").unwrap();
        set(&folder, internal, "global:region", "3").unwrap();
        assert!(set(&folder, internal, "global:button:A", "B").is_err());

        let global: Value =
            serde_json::from_str(&global_settings_snapshot(internal).unwrap()).unwrap();
        assert_eq!(global["language"], "2");
        assert_eq!(global["region"], "3");
        assert!(global.get("buttonMapping").is_none());

        let read_row = |id: &str| {
            let encoded = snapshot(&folder, internal).unwrap();
            let snapshot: Value = serde_json::from_str(&encoded).unwrap();
            snapshot["rows"]
                .as_array()
                .unwrap()
                .iter()
                .find(|row| row["id"] == id)
                .unwrap()
                .clone()
        };
        let language = read_row("language");
        assert_eq!(language["value"], "French");
        assert_eq!(language["followsDefault"], true);
        assert_eq!(language["choices"][0]["value"], "default");
        let region = read_row("region");
        assert_eq!(region["value"], "Australia");
        assert_eq!(region["followsDefault"], true);
        let button = read_row("button:A");
        assert_eq!(button["value"], "Default");
        assert_eq!(button["followsDefault"], true);

        set(&folder, internal, "language", "1").unwrap();
        set(&folder, internal, "region", "0").unwrap();
        set(&folder, internal, "button:A", "X").unwrap();
        assert_eq!(read_row("language")["value"], "English");
        assert_eq!(read_row("region")["value"], "Japan");
        assert_eq!(read_row("button:A")["value"], "X");

        set(&folder, internal, "language", "default").unwrap();
        set(&folder, internal, "region", "default").unwrap();
        set(&folder, internal, "button:A", "default").unwrap();
        assert_eq!(read_row("language")["value"], "French");
        assert_eq!(read_row("language")["followsDefault"], true);
        assert_eq!(read_row("region")["value"], "Australia");
        assert_eq!(read_row("button:A")["value"], "Default");
        assert_eq!(read_row("button:A")["followsDefault"], true);

        fixture.drop_fixture();
    }

    #[test]
    fn shared_settings_inherit_global_values_and_reset_by_category() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        let ids = [
            "aspect",
            "resolution",
            "smooth",
            "interpolate_to",
            "hud_mode",
            "show_building",
            "show_saving",
            "power",
            "touch_speed",
            "cursor",
            "buttons_layout",
            "left_stick",
            "dpad",
        ];
        let global_values = [
            ("aspect", "Integer"),
            ("resolution", "2.0"),
            ("smooth", "false"),
            ("interpolate_to", "60"),
            ("hud_mode", "normal"),
            ("show_building", "false"),
            ("show_saving", "true"),
            ("power", "Saver"),
            ("touch_speed", "Fast"),
            ("cursor", "Hidden"),
            ("buttons", "Xbox"),
            ("left_stick", "Dpad"),
            ("dpad", "CirclePad"),
        ];
        for (id, value) in global_values {
            set(&folder, internal, &format!("global:{id}"), value).unwrap();
        }

        let read_row = |id: &str| {
            let encoded = snapshot(&folder, internal).unwrap();
            let snapshot: Value = serde_json::from_str(&encoded).unwrap();
            snapshot["rows"]
                .as_array()
                .unwrap()
                .iter()
                .find(|row| row["id"] == id)
                .unwrap()
                .clone()
        };
        for id in ids {
            let row = read_row(id);
            assert_eq!(row["followsDefault"], true, "{id}");
            assert_eq!(row["choices"][0]["value"], "default", "{id}");
        }
        assert_eq!(read_row("resolution")["value"], "2");
        assert_eq!(read_row("global:screens")["label"], "Secondary display");

        let overrides = [
            ("aspect", "Crop"),
            ("resolution", "3.0"),
            ("smooth", "true"),
            ("interpolate_to", "30"),
            ("hud_mode", "custom"),
            ("show_building", "true"),
            ("show_saving", "false"),
            ("power", "Performance"),
            ("touch_speed", "Slow"),
            ("cursor", "Shown"),
            ("buttons_layout", "Nintendo"),
            ("left_stick", "Touch"),
            ("dpad", "Touch"),
        ];
        for (id, value) in overrides {
            set(&folder, internal, id, value).unwrap();
            assert_eq!(read_row(id)["followsDefault"], false, "{id}");
        }
        assert_eq!(read_row("resolution")["value"], "3");

        reset_category(&folder, "graphics").unwrap();
        for id in [
            "aspect",
            "resolution",
            "smooth",
            "interpolate_to",
            "hud_mode",
            "show_building",
            "show_saving",
            "power",
        ] {
            assert_eq!(read_row(id)["followsDefault"], true, "{id}");
        }
        assert_eq!(read_row("touch_speed")["followsDefault"], false);

        reset_category(&folder, "controls").unwrap();
        for id in ["touch_speed", "cursor", "buttons_layout", "left_stick", "dpad"] {
            assert_eq!(read_row(id)["followsDefault"], true, "{id}");
        }
        fixture.drop_fixture();
    }

    #[test]
    fn hud_mode_and_custom_items_inherit_and_reset_together() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        set(&folder, internal, "global:hud_mode", "normal").unwrap();
        set(&folder, internal, "global:hud_items", "fps,pace,power").unwrap();
        assert!(set(&folder, internal, "global:hud_items", "fps,invalid").is_err());

        let global: Value =
            serde_json::from_str(&global_settings_snapshot(internal).unwrap()).unwrap();
        assert_eq!(global["hud_mode"], "normal");
        assert_eq!(global["hud_items"], "fps,pace,power");

        let read_game = || {
            serde_json::from_str::<Value>(&snapshot(&folder, internal).unwrap()).unwrap()
        };
        let mode_row = |game: &Value| {
            game["rows"]
                .as_array()
                .unwrap()
                .iter()
                .find(|row| row["id"] == "hud_mode")
                .unwrap()
                .clone()
        };
        let inherited = read_game();
        assert_eq!(mode_row(&inherited)["value"], "normal");
        assert_eq!(mode_row(&inherited)["followsDefault"], true);
        assert_eq!(inherited["hudItems"], "fps,pace,power");
        assert_eq!(inherited["hudItemsOverride"], false);

        set(&folder, internal, "hud_mode", "custom").unwrap();
        set(&folder, internal, "hud_items", "fps,clock").unwrap();
        let overridden = read_game();
        assert_eq!(mode_row(&overridden)["value"], "custom");
        assert_eq!(mode_row(&overridden)["followsDefault"], false);
        assert_eq!(overridden["hudItems"], "fps,clock");
        assert_eq!(overridden["hudItemsOverride"], true);

        reset_category(&folder, "graphics").unwrap();
        let reset = read_game();
        assert_eq!(mode_row(&reset)["followsDefault"], true);
        assert_eq!(reset["hudItems"], "fps,pace,power");
        assert_eq!(reset["hudItemsOverride"], false);
        fixture.drop_fixture();
    }

    #[test]
    fn title_profile_options_use_general_defaults_then_allow_game_reset() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        let global_id = "global:profile_option:0004000001234567:test_option";
        set(&folder, internal, global_id, "false").unwrap();

        let global: Value =
            serde_json::from_str(&global_settings_snapshot(internal).unwrap()).unwrap();
        let profile_option = global["profileOptions"]
            .as_array()
            .unwrap()
            .iter()
            .find(|row| row["id"] == "profile_option:0004000001234567:test_option")
            .unwrap();
        assert_eq!(profile_option["value"], "false");
        assert_eq!(profile_option["followsDefault"], false);
        assert_eq!(profile_option["choices"][0]["value"], "default");

        let read_game_option = || {
            let encoded = snapshot(&folder, internal).unwrap();
            let snapshot: Value = serde_json::from_str(&encoded).unwrap();
            snapshot["rows"]
                .as_array()
                .unwrap()
                .iter()
                .find(|row| row["id"] == "option:test_option")
                .unwrap()
                .clone()
        };
        assert_eq!(read_game_option()["value"], "Off");
        assert_eq!(read_game_option()["followsDefault"], true);

        set(&folder, internal, "option:test_option", "true").unwrap();
        assert_eq!(read_game_option()["value"], "On");
        assert_eq!(read_game_option()["followsDefault"], false);
        set(&folder, internal, "option:test_option", "default").unwrap();
        assert_eq!(read_game_option()["value"], "Off");
        assert_eq!(read_game_option()["followsDefault"], true);

        set(&folder, internal, global_id, "default").unwrap();
        assert_eq!(read_game_option()["value"], "On");
        fixture.drop_fixture();
    }

    #[test]
    fn resetting_one_advanced_setting_preserves_other_game_overrides() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        set(&folder, internal, "global:advanced:frame_skip", "2").unwrap();
        set(&folder, internal, "global:advanced:fast", "false").unwrap();
        set(&folder, internal, "advanced:frame_skip", "3").unwrap();
        set(&folder, internal, "advanced:fast", "true").unwrap();

        set(&folder, internal, "advanced:frame_skip", "default").unwrap();
        let encoded = snapshot(&folder, internal).unwrap();
        let snapshot_json: Value = serde_json::from_str(&encoded).unwrap();
        let rows = snapshot_json["rows"].as_array().unwrap();
        let frame_skip = rows
            .iter()
            .find(|row| row["id"] == "advanced:frame_skip")
            .unwrap();
        let fast = rows
            .iter()
            .find(|row| row["id"] == "advanced:fast")
            .unwrap();
        assert_eq!(frame_skip["value"], "2");
        assert_eq!(frame_skip["followsDefault"], true);
        assert_eq!(fast["value"], "true");
        assert_eq!(fast["followsDefault"], false);

        set(&folder, internal, "global:advanced:frame_skip", "1").unwrap();
        let encoded = snapshot(&folder, internal).unwrap();
        let snapshot_json: Value = serde_json::from_str(&encoded).unwrap();
        let frame_skip = snapshot_json["rows"]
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
            serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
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
            &frame_choices[..7],
            ["default", "15", "20", "30", "40", "45", "60"]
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
            .find(|row| row["id"] == "right_stick")
            .unwrap()["help"]
            .as_str()
            .unwrap()
            .to_ascii_lowercase();
        assert!(
            stick_help.contains("c-stick") || stick_help.contains("zl"),
            "controls rows carry concrete help: {stick_help}"
        );
        assert!(
            rows.iter().all(|row| row["id"] != "global:right_stick"),
            "game Controls uses the per-game right stick override"
        );
        assert_eq!(
            rows.iter().find(|row| row["id"] == "language").unwrap()["requiresRestart"],
            true
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "resolution")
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
                .find(|row| row["id"] == "smooth")
                .unwrap()["label"],
            "Smooth filtering"
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "resolution")
                .unwrap()["label"],
            "Render resolution"
        );
        set(&folder, internal, "global:screens", "off").unwrap();
        assert!(internal.join("config").join("one-screen").is_file());
        let with_off: Value =
            serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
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
            serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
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
            serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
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
            serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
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
    fn legacy_gpu_backend_is_ignored_and_vulkan_is_opt_in() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let internal = &fixture.0;
        fs::write(
            internal.join("config/settings.toml"),
            "frame_cap = 60\ngpu_backend = \"vulkan\"\n",
        )
        .unwrap();
        fs::write(
            game_settings_path(&folder),
            "gpu_backend = \"vulkan\"\n",
        )
        .unwrap();

        let snapshot: Value = serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
        let rows = snapshot["rows"].as_array().unwrap();
        assert!(rows.iter().all(|row| row["id"] != "gpu_backend"));
        let renderer = rows.iter().find(|row| row["id"] == "renderer").unwrap();
        let driver = rows.iter().find(|row| row["id"] == "gpu_driver").unwrap();
        assert_eq!(renderer["value"], "gles");
        assert_eq!(renderer["followsDefault"], true);
        assert_eq!(renderer["group"], "Graphics API");
        assert_eq!(driver["value"], "system");
        assert_eq!(driver["followsDefault"], true);
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "advanced:fast")
                .unwrap()["group"],
            "Speed hacks"
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "advanced:gpu_drawing")
                .unwrap()["group"],
            "Graphics"
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "advanced:recompiled")
                .unwrap()["group"],
            "CPU"
        );
        assert_eq!(
            rows.iter()
                .find(|row| row["id"] == "advanced:read_ahead")
                .unwrap()["group"],
            "Loading"
        );
        assert!(set(&folder, internal, "gpu_backend", "vulkan").is_err());
        set(&folder, internal, "renderer", "vulkan").unwrap();
        set(&folder, internal, "gpu_driver", "system").unwrap();
        let snapshot: Value =
            serde_json::from_str(&super::snapshot(&folder, internal).unwrap()).unwrap();
        let rows = snapshot["rows"].as_array().unwrap();
        let renderer = rows.iter().find(|row| row["id"] == "renderer").unwrap();
        assert_eq!(renderer["value"], "vulkan");
        assert_eq!(renderer["followsDefault"], false);
        set(&folder, internal, "renderer", "default").unwrap();
        set(&folder, internal, "gpu_driver", "default").unwrap();
        let saved = fs::read_to_string(game_settings_path(&folder)).unwrap();
        assert!(!saved.contains("renderer"));
        assert!(!saved.contains("gpu_driver"));

        let global: Value =
            serde_json::from_str(&global_settings_snapshot(internal).unwrap()).unwrap();
        assert_eq!(global["renderer"], "gles");
        assert_eq!(global["gpu_driver"], "system");
        set(internal, internal, "global:renderer", "vulkan").unwrap();
        set(internal, internal, "global:gpu_driver", "system").unwrap();
        let global: Value =
            serde_json::from_str(&global_settings_snapshot(internal).unwrap()).unwrap();
        assert_eq!(global["renderer"], "vulkan");
        let saved = fs::read_to_string(internal.join("config/settings.toml")).unwrap();
        assert!(saved.contains("renderer = \"vulkan\""));
        assert!(!saved.contains("gpu_backend"));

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
        let reset: Value = serde_json::from_str(&snapshot(&folder, internal).unwrap()).unwrap();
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

    #[test]
    fn category_reset_clears_only_the_requested_game_overrides() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        let game_settings = game_settings_path(&folder);
        let mut game = GameSettings::default();
        game.layout = Some(Layout::BigTop);
        game.swapped = Some(true);
        game.frame_cap = Some(30);
        game.language = Some(1);
        game.region = Some(2);
        game.options.insert("example".into(), true);
        game.buttons.insert("A".into(), Key::B);
        game.camera_enabled = Some(false);
        game.microphone_enabled = Some(false);
        game.motion_enabled = Some(false);
        game.gyro_sensitivity = Some(150);
        game.advanced = Some(Advanced::default());
        std::fs::write(&game_settings, toml::to_string(&game).unwrap()).unwrap();

        reset_category(&folder, "graphics").unwrap();
        let game: GameSettings = settings::load(&game_settings);
        assert!(game.layout.is_none());
        assert!(game.swapped.is_none());
        assert!(game.frame_cap.is_none());
        assert_eq!(game.language, Some(1));
        assert_eq!(game.region, Some(2));
        assert_eq!(game.options.get("example"), Some(&true));
        assert_eq!(game.buttons.get("A"), Some(&Key::B));
        assert!(game.advanced.is_some());

        reset_category(&folder, "options").unwrap();
        let game: GameSettings = settings::load(&game_settings);
        assert!(game.language.is_none());
        assert!(game.region.is_none());
        assert!(game.options.is_empty());
        assert_eq!(game.buttons.get("A"), Some(&Key::B));
        assert!(game.advanced.is_some());

        reset_category(&folder, "controls").unwrap();
        let game: GameSettings = settings::load(&game_settings);
        assert!(game.buttons.is_empty());
        assert!(game.camera_enabled.is_none());
        assert!(game.microphone_enabled.is_none());
        assert!(game.motion_enabled.is_none());
        assert!(game.gyro_sensitivity.is_none());
        assert!(game.advanced.is_some());

        reset_category(&folder, "advanced").unwrap();
        let game: GameSettings = settings::load(&game_settings);
        assert!(game.advanced.is_none());
        assert!(reset_category(&folder, "unknown").is_err());
        fixture.drop_fixture();
    }

    #[test]
    fn new_3ds_controls_are_available_and_reset_with_game_controls() {
        let fixture = Fixture::new();
        let folder = fixture.folder();
        set(&folder, &fixture.0, "right_stick", "Cursor").unwrap();
        set(&folder, &fixture.0, "button:ZL", "L2").unwrap();
        set(&folder, &fixture.0, "button:ZR", "R2").unwrap();

        let snapshot: Value =
            serde_json::from_str(&snapshot(&folder, &fixture.0).unwrap()).unwrap();
        let rows = snapshot["rows"].as_array().unwrap();
        let right_stick = rows.iter().find(|row| row["id"] == "right_stick").unwrap();
        assert_eq!(right_stick["value"], "Touch cursor");
        assert_eq!(right_stick["followsDefault"], false);
        assert!(rows.iter().any(|row| row["id"] == "button:ZL"));
        assert!(rows.iter().any(|row| row["id"] == "button:ZR"));

        let game: GameSettings = settings::load(&game_settings_path(&folder));
        assert_eq!(game.buttons.get("ZL"), Some(&Key::L2));
        assert_eq!(game.buttons.get("ZR"), Some(&Key::R2));

        set(&folder, &fixture.0, "right_stick", "default").unwrap();
        reset_category(&folder, "controls").unwrap();
        let game: GameSettings = settings::load(&game_settings_path(&folder));
        assert!(game.right_stick.is_none());
        assert!(game.buttons.is_empty());
        fixture.drop_fixture();
    }
}
