//! Shared setting blurbs for Settings, the pause sheet, and the Rust menu.
//!
//! Edit help text **here only**, then regenerate the Java mirror:
//! `python3 tools/regen_settings_help.py`
//! (`settings_help_java_matches_catalog` fails if the mirror drifts.)

/// Normalized id (no `global:` / `advanced:` prefix) → help.
const ENTRIES: &[(&str, &str)] = &[
    // Picture / display
    (
        "layout",
        "Where the screens go. Swap with FN+L1 (or tap L2 in touch-cursor mode). FN+R1 toggles one big screen.",
    ),
    (
        "layout.dual",
        "Secondary display is on: this only swaps which panel shows which. Set Secondary display to Off for Big top / Side by side on one panel.",
    ),
    (
        "layout.main",
        "Where the screens go on the main panel when Secondary display is Off.",
    ),
    (
        "aspect",
        "Shape of the screens: original, integer, ratios, stretch to fill, or crop. Dual-screen uses keep-shape or stretch only.",
    ),
    (
        "stretched",
        "With a screen on each display: letterbox to keep shape, or stretch one/both panels to fill (no bars, out of shape).",
    ),
    (
        "resolution",
        "How sharp the 3D is drawn, times the 3DS's own. Higher takes more GPU. Restart after changing.",
    ),
    (
        "smooth",
        "Filters pixels when scaling to the panel. Off keeps sharp (sometimes uneven) pixels.",
    ),
    (
        "interpolate_to",
        "Fills in pictures halfway between a game's, up to 30 or 60 a second.",
    ),
    (
        "orientation",
        "How games are held. Auto turns with the device.",
    ),
    (
        "screens",
        "Off keeps both screens on the main panel (layouts apply). Bottom or Top sends that screen to the companion display.",
    ),
    (
        "screens.unavailable",
        "For handhelds with a second display. This one has one.",
    ),
    (
        "bottom-screen.on",
        "On: a second screen shows the library game you are on, with Play and its page. Tap Off to leave that screen to Android.",
    ),
    (
        "bottom-screen.off",
        "Off: a second screen shows Android's own launcher while you are here. Tap On to use it for Apricot Native.",
    ),
    (
        "bottom-screen.unavailable",
        "For handhelds with a second display. This one has one.",
    ),
    (
        "menu_bottom_screen",
        "Puts the paused menu on the bottom screen when a second display is available.",
    ),
    (
        "paused-menu-screen",
        "Show the in-game menu over the bottom screen while paused. Both game screens stay in place; B, Back or Menu resumes.",
    ),
    (
        "paused-menu-screen.unavailable",
        "Needs an active second display. Without one, the menu stays on the main screen.",
    ),
    (
        "rotation",
        "Turns the picture for a screen that shows it the wrong way round. Takes effect when the game starts again.",
    ),
    // Performance / HUD
    (
        "frame_cap",
        "The most pictures shown a second. Lower lasts longer and runs cooler.",
    ),
    (
        "power",
        "How fast the CPU and GPU run. Performance is fastest and warmest; Saver lasts longest.",
    ),
    (
        "show_performance",
        "Live FPS, frame bars, 1% low, temp, battery and clock while playing.",
    ),
    (
        "show_building",
        "Top-left notice while new shaders build. Off hides it; they still build.",
    ),
    (
        "show_saving",
        "Top-right Saving notice so you keep power on until writes finish.",
    ),
    (
        "gpu_backend",
        "How the 3D picture is drawn. Auto uses OpenGL ES on Android today. Vulkan is the upstream Zakuro path; OpenGL ES is the current Android renderer.",
    ),
    (
        "gpu_driver",
        "Custom drivers (Turnip/Mesa) apply when GPU backend is Vulkan. OpenGL ES always uses the system GLES driver.",
    ),
    (
        "gpu_driver.vulkan",
        "Vulkan driver games start with: the phone's own, or an installed Turnip/Mesa zip. Applies at the next start.",
    ),
    // Controls
    (
        "touch_speed",
        "Touch-cursor mode only: how fast the right stick moves the bottom-screen pointer. R2 touches.",
    ),
    (
        "cursor",
        "Touch-cursor mode: show the pointer on the bottom screen. Auto hides on two screens until you move it.",
    ),
    (
        "buttons",
        "Nintendo or Xbox face-button layout for the same physical pads.",
    ),
    (
        "left_stick",
        "Circle pad by default, or D-pad / touch cursor on one-stick handhelds.",
    ),
    (
        "dpad",
        "D-pad, circle pad, or touch cursor. FN+Select (or L3+Select) cycles this in game.",
    ),
    (
        "right_stick",
        "Default C-stick (L2/R2 = ZL/ZR). Touch cursor for bottom-screen pointing; R3 toggles while playing.",
    ),
    (
        "reverse_tilt_x",
        "Touch-cursor mode: hold L2 + right stick to tilt. On reverses left/right. (C-stick mode: L2 is ZL.)",
    ),
    (
        "reverse_tilt_y",
        "Touch-cursor mode: hold L2 + right stick to tilt. On reverses up/down.",
    ),
    (
        "touch_controls",
        "On-screen pad with C-stick, ZL and ZR. Auto hides while a gamepad is used. Edit from pause.",
    ),
    (
        "panel-pad",
        "How a gamepad opens pause: Back/Home, hold Select+Start, both, or neither.",
    ),
    (
        "quick-menu-button",
        "Extra pad button that opens pause (handy on AYN Thor when Home/Back is awkward).",
    ),
    (
        "edit_controls",
        "Move and size the touch controls for how the screen is held now. Done or FN to finish.",
    ),
    // System
    (
        "language",
        "Console language the game is told. Games without it pick their own.",
    ),
    (
        "region",
        "Console region the game is told. Another region's dump may want its own.",
    ),
    (
        "name",
        "Console owner name every game is told, and their Mii's. A save keeps the name it was made with.",
    ),
    (
        "name.empty",
        "Set the name games see for this console.",
    ),
    // Advanced
    (
        "skip_bottom",
        "Draws the bottom screen less often while it stands still. Try Off if it flickers or goes black.",
    ),
    (
        "skip_right_eye",
        "Skips the right-eye picture (2D never shows it). Try Off if the top screen flickers.",
    ),
    (
        "frame_skip",
        "Most frames left out in a row while behind. Off is smoother and slower.",
    ),
    (
        "shown_only",
        "Skips frames the frame cap never shows. Try Off if it stutters.",
    ),
    (
        "fast",
        "Master switch for the speed hacks below. Off first when a game looks wrong.",
    ),
    (
        "quick_checks",
        "Checks pictures at a few spots only. Try Off if old pictures linger after a scene change.",
    ),
    (
        "half_precision",
        "Faster GPU color math. Try Off for banding, wrong colors or speckles.",
    ),
    (
        "plain_math",
        "Faster shape math. Try Off if shapes stretch, vanish or turn black.",
    ),
    (
        "tile_copies",
        "Moves depth between buffers on the GPU. Try Off if shadows or outlines go wrong.",
    ),
    (
        "gpu_clears",
        "Clears whole buffers on the GPU. Try Off for leftover pictures or black screens.",
    ),
    (
        "gpu_arrays",
        "Keeps shapes in GPU memory. Try Off if shapes flicker or break apart.",
    ),
    (
        "trust_meshes",
        "Reuses shapes briefly without rereading. Try Off if menus flicker or lag.",
    ),
    (
        "trust_textures",
        "Reuses textures briefly without rereading. Try Off if a texture is late to change.",
    ),
    (
        "small_cache",
        "Keeps fewer textures to save memory. Try Off if busy scenes stutter.",
    ),
    (
        "cull",
        "Skips big off-screen shapes. Try Off if things pop in at the edges.",
    ),
    (
        "gpu_drawing",
        "GPU is for play. Software is far too slow — use it only to tell GPU glitches apart.",
    ),
    (
        "gpu_vertices",
        "Where shapes are shaded. Try CPU if shapes are wrong (slower).",
    ),
    (
        "gpu_transfers",
        "How pictures reach the screens. Try CPU for garbage or the wrong picture.",
    ),
    (
        "gpu_texture_copies",
        "Drawn pictures reused as textures. Try Memory if it freezes or reflections look wrong.",
    ),
    (
        "in_place",
        "Reads those pictures without copying. Try Off for upside-down or shifted effects.",
    ),
    (
        "past_drawing",
        "Fills a texture past its picture with the edge. Try Off for streaks or missing glow.",
    ),
    (
        "etc1",
        "Leaves compressed textures to the GPU. Try Off for blocky or wrong colors.",
    ),
    (
        "etc1a4",
        "Keeps see-through compressed textures compressed. Try Off if a title is slower than expected.",
    ),
    (
        "generic_shaders",
        "One program for every draw. Slower, but no new builds. Try On for hitches.",
    ),
    (
        "generic_lighting",
        "Same idea for lit draws only — very slow on weak GPUs. Try On only for light-change hitches.",
    ),
    (
        "draw_ranges",
        "Reads only the vertices a draw uses. Try Off if shapes are missing or broken.",
    ),
    (
        "gpu_thread",
        "Draws on its own core. Try Off for intermittent crashes or glitches (slower).",
    ),
    (
        "realtime_gpu",
        "Time continues while the GPU draws, as on console. Try On if timing runs too fast.",
    ),
    (
        "recompiled",
        "Recompiled is for play. Interpreter is far too slow — use it to isolate recompiler crashes.",
    ),
    (
        "exact_events",
        "Runs code up to each event's exact time. Try On for freezes or stuttery sound.",
    ),
    (
        "prewarm",
        "Builds this game's known shaders at start. Try Off if it will not start.",
    ),
    (
        "read_ahead",
        "Reads recently loaded ROM parts ahead. Try Off if loading stalls.",
    ),
    (
        "background_shaders",
        "Background builds shaders with a stand-in. Try When needed for brief glitches.",
    ),
    (
        "stand_ins",
        "Stand-in draws new things plainly while shaders build. Leave out keeps frames faster.",
    ),
    (
        "separable_shaders",
        "Builds shader stages separately. Try Off if graphics glitch after a change.",
    ),
    (
        "new3ds",
        "On by default: New 3DS memory and features for titles that have a New mode. Off if slower or wrong.",
    ),
    (
        "third_core",
        "On by default: third CPU core on its own thread. Helps on 6+ cores; try Off on 4-core devices.",
    ),
    (
        "second_core",
        "Second 3DS core on its own thread. Often even; try On for a slow title.",
    ),
    // Generics / fallbacks
    (
        "option",
        "Profile option for this title. Default follows the profile.",
    ),
    (
        "button",
        "Handheld button that presses this 3DS button. Default follows the A/B layout.",
    ),
    (
        "advanced.fallback",
        "Speed or graphics switch. Most need a restart.",
    ),
    (
        "advanced.defaults",
        "Default for every game with no Advanced override. Most need a restart.",
    ),
    (
        "setting.fallback",
        "Default follows the global setting, this game's profile, or built-in defaults.",
    ),
];

const ADVANCED_KEYS: &[&str] = &[
    "skip_bottom",
    "skip_right_eye",
    "frame_skip",
    "shown_only",
    "fast",
    "quick_checks",
    "half_precision",
    "plain_math",
    "tile_copies",
    "gpu_clears",
    "gpu_arrays",
    "trust_meshes",
    "trust_textures",
    "small_cache",
    "cull",
    "gpu_drawing",
    "gpu_vertices",
    "gpu_transfers",
    "gpu_texture_copies",
    "in_place",
    "past_drawing",
    "etc1",
    "etc1a4",
    "generic_shaders",
    "generic_lighting",
    "draw_ranges",
    "gpu_thread",
    "realtime_gpu",
    "recompiled",
    "exact_events",
    "prewarm",
    "read_ahead",
    "background_shaders",
    "stand_ins",
    "separable_shaders",
    "new3ds",
    "third_core",
    "second_core",
];

fn lookup(id: &str) -> Option<&'static str> {
    ENTRIES
        .iter()
        .find(|(key, _)| *key == id)
        .map(|(_, help)| *help)
}

/// Help for a settings row id (`frame_cap`, `global:right_stick`, `advanced:fast`, …).
pub fn for_id(id: &str) -> &'static str {
    if let Some(key) = id.strip_prefix("advanced:") {
        return advanced(key);
    }
    if id.starts_with("option:") {
        return lookup("option").unwrap();
    }
    if id.starts_with("button:") {
        return lookup("button").unwrap();
    }
    let key = id.strip_prefix("global:").unwrap_or(id);
    // Pause / Settings sheets prefer the main-panel layout blurb; the Rust
    // menu uses `get("layout")` / `get("layout.dual")` directly.
    let key = match key {
        "touch-controls" => "touch_controls",
        "layout" => "layout.main",
        other => other,
    };
    lookup(key).unwrap_or_else(|| lookup("setting.fallback").unwrap())
}

pub fn advanced(key: &str) -> &'static str {
    lookup(key).unwrap_or_else(|| lookup("advanced.fallback").unwrap())
}

pub fn get(key: &str) -> Option<&'static str> {
    lookup(key)
}

/// Stable JSON object of every catalog entry (for Java sync checks).
pub fn catalog_json() -> String {
    let mut out = String::from("{\n");
    for (index, (key, help)) in ENTRIES.iter().enumerate() {
        if index > 0 {
            out.push_str(",\n");
        }
        out.push_str("  ");
        out.push_str(&serde_json::to_string(key).unwrap());
        out.push_str(": ");
        out.push_str(&serde_json::to_string(help).unwrap());
    }
    out.push_str("\n}\n");
    out
}

pub fn advanced_keys() -> &'static [&'static str] {
    ADVANCED_KEYS
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::PathBuf;

    #[test]
    fn every_advanced_key_has_help() {
        for key in ADVANCED_KEYS {
            assert!(
                lookup(key).is_some(),
                "advanced key {key} missing from settings_help catalog"
            );
        }
    }

    #[test]
    fn catalog_ids_are_unique() {
        let mut seen = std::collections::BTreeSet::new();
        for (key, _) in ENTRIES {
            assert!(seen.insert(*key), "duplicate settings_help id {key}");
        }
    }

    #[test]
    fn settings_help_java_matches_catalog() {
        let root = PathBuf::from(env!("CARGO_MANIFEST_DIR"));
        let java_path = root.join("../scripts/android/java/com/micheleyin/apricotnative/SettingsHelp.java");
        let java = std::fs::read_to_string(&java_path).unwrap_or_else(|error| {
            panic!("read {}: {error}", java_path.display());
        });
        let start = java
            .find("// BEGIN CATALOG\n")
            .expect("SettingsHelp.java missing BEGIN CATALOG marker");
        let end = java
            .find("// END CATALOG")
            .expect("SettingsHelp.java missing END CATALOG marker");
        let body = &java[start + "// BEGIN CATALOG\n".len()..end];
        let expected = catalog_json();
        assert_eq!(
            body, expected,
            "SettingsHelp.java catalog drifted from settings_help.rs — update the Java BEGIN/END CATALOG block to:\n{expected}"
        );
    }
}
