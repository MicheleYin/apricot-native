//! App-wide UI copy: Settings blurbs, library/storage chrome, pause actions,
//! and in-game overlay strings.
//!
//! Edit text **here only**, then regenerate the Java mirror:
//! `python3 tools/regen_copy.py`
//! (`copy::java_matches_catalog` fails if the mirror drifts).
//!
//! Key style: dotted namespaces (`library.rescan`, `overlay.saving`). Setting
//! row ids stay bare (`frame_cap`, `right_stick`) so pause snapshots and
//! Settings › rows share the same keys.

/// Normalized id → copy string.
const ENTRIES: &[(&str, &str)] = &[
    // Picture / display
    (
        "layout",
        "Where the screens go, including Overlay, Hybrid and Custom. Swap with FN+L1. FN+R1 toggles one big screen.",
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
        "widescreen",
        "Auto widens 3D on a panel wider than 5:3, including Thor. After five minutes with no 3D, Auto stays 5:3. Needs a restart.",
    ),
    (
        "filter",
        "LCD grid, Scanlines, or a filter file in the filters folder. Kept per game.",
    ),
    (
        "small_corner",
        "Where Overlay puts the small screen on the big one.",
    ),
    (
        "small_size",
        "How tall Overlay's small screen is, as a percent of the big one.",
    ),
    (
        "small_solid",
        "How solid Overlay's small screen is. Lower shows more of the big screen through it.",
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
        "renderer",
        "OpenGL ES or Vulkan from the next start. Adreno 6xx to 8xx phones start Vulkan. A crash falls back to OpenGL ES.",
    ),
    (
        "gpu_driver",
        "The driver Vulkan draws with. System uses the device driver. Needs a restart.",
    ),
    (
        "import-gpu-driver",
        "Add a Vulkan driver from a zip or a 64-bit ARM library. It stays in the app's drivers folder.",
    ),
    (
        "remove-gpu-driver",
        "Remove a driver you added. The system driver and a built-in Turnip stay.",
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
        "The most pictures shown a second. 90, 120 and Unlimited need a display that refreshes that fast.",
    ),
    (
        "fast_forward",
        "How many times as fast the game runs while fast forward is on.",
    ),
    (
        "fast_forward_shortcut",
        "The combo that turns fast forward on and off. Off leaves the existing Thor shortcuts alone.",
    ),
    (
        "save_states",
        "Experimental. A state loads only for the same game and this app version. Wireless play or a keyboard blocks it. Loading does not roll back the in-game save.",
    ),
    (
        "local_wireless",
        "Local play with nearby Apricot Native or Pocket Native 0.7.5 devices. Off until you turn it on. Both need the same processor.",
    ),
    (
        "room",
        "Experimental Azahar room in place of the LAN. Apricot Native and Pocket Native 0.7.5 can share a room.",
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
        "Use C-stick (L2/R2 map to ZL/ZR) or touch cursor. R3 switches; games can override.",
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
        "camera_enabled",
        "Allow this game to use the device camera. Android permission is still required; changing this takes effect after restarting the game.",
    ),
    (
        "microphone_enabled",
        "Allow this game to use the device microphone. Android permission is still required; changing this takes effect after restarting the game.",
    ),
    (
        "amiibo_enabled",
        "Allow this game to use Amiibo from the compatible offline catalog, simulated .bin files, or physical NFC. Choose Default to follow global Settings; changing this takes effect after restarting the game.",
    ),
    (
        "motion_enabled",
        "Allow this game to use the device accelerometer and gyroscope. Motion input can be changed while playing.",
    ),
    (
        "gyro_sensitivity",
        "Scale this game's gyroscope rotation input. Choose Default to follow the global Controls setting.",
    ),
    (
        "touch_controls",
        "On-screen pad with C-stick, ZL and ZR. Auto hides while a gamepad is used. Edit layout from Settings or pause.",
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
        "Move, size, hide and map the touch controls for how the screen is held now. Done or FN to finish.",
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
        "shared_shaders",
        "Reuses shader parts on Mali. Try Off if graphics look wrong.",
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
    (
        "unlock_frame_rate",
        "Lets the game draw up to the frame cap. Games that count frames run faster.",
    ),
    (
        "aa_cap",
        "Faster at 2x and up in games with built-in anti-aliasing. Edges look a bit rougher.",
    ),
    (
        "dynamic_resolution",
        "Lowers the resolution while the GPU can't keep up.",
    ),
    (
        "dynamic_downscale",
        "How far adaptive resolution may lower the drawn size.",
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

    // —— Library / storage (Settings hub) ——
    (
        "library.rescan",
        "Scan the packs folder again. Games are listed without building.",
    ),
    (
        "library.free_up_space",
        "Delete the original dump of a game that is already built. The pack stays; the game keeps playing.",
    ),
    (
        "library.manage_hidden",
        "Titles removed from the list without deleting packs. Open to show one title or all again.",
    ),
    (
        "library.build_precache",
        "Works out the shaders a game's 3D models need so the first start builds them ahead of time instead of while you play. That first start takes longer.",
    ),
    (
        "library.section_summary",
        "Where packs live, rescan, and build",
    ),
    (
        "storage.choose_packs",
        "Where Apricot Native stores built game packs (title folders with game.3ds) for the library.",
    ),
    (
        "storage.choose_originals",
        "Where your loose original dumps live (.3ds, .cia, …). Build reads them from here.",
    ),
    (
        "storage.breakdown",
        "Show total storage use and a per-game breakdown.",
    ),
    (
        "storage.section_summary",
        "Packs, originals, and space used",
    ),
    (
        "display.section_summary.dual",
        "Both screens, orientation, and the companion",
    ),
    (
        "display.section_summary.single",
        "Orientation, shape, and sharpness",
    ),
    (
        "performance.section_summary",
        "Frame cap, power, and performance meters",
    ),
    (
        "controls.section_summary",
        "Camera, microphone, motion sensors, sticks, touch, and how to open pause",
    ),
    (
        "system.section_summary",
        "Game language, region, console name, Play Coins, multiplayer, and aes_keys for .cia",
    ),
    (
        "wireless_peers",
        "Addresses of players that Wi-Fi broadcasts do not reach. Separate them with commas.",
    ),
    (
        "room_address",
        "Address of the Azahar room to join.",
    ),
    (
        "room_password",
        "Password for the Azahar room. Leave it empty for a room with no password.",
    ),
    (
        "wireless_port",
        "The first port local play listens on. The usual port is 24880.",
    ),
    (
        "play_coins",
        "Play Coins for every game, 0 to 300. A 3DS that has never walked starts at 42. Some games need a restart.",
    ),
    (
        "app.section_summary",
        "Theme, updates, game kits, haptics, motion, pop-ups, Smooth Experience, menu tones, and how the launcher feels",
    ),
    (
        "app.theme",
        "Classic is Orchard Mist. Pick Black, Paper, Contours, Game art, or Custom.",
    ),
    (
        "smooth_experience",
        "Hide selected startup and graphics notices while the game keeps working normally.",
    ),
    (
        "smooth_start_log",
        "Hide a startup log cover when Apricot Native provides one. No separate log cover is shown yet.",
    ),
    (
        "smooth_warm",
        "Hide the shader-preparation notice. Shader work still runs before play.",
    ),
    (
        "smooth_skip",
        "Hide a graphics-driver notice when one is shown. Apricot Native has no separate in-game driver notice yet.",
    ),
    (
        "help.section_summary",
        "Controls, game builds, and logs",
    ),
    (
        "about.section_summary",
        "Versions, credits, and what this app is built on",
    ),
    (
        "advanced.section_summary",
        "Speed hacks for every game unless overridden",
    ),
    (
        "about.github",
        "Open the Apricot Native project on GitHub.",
    ),
    (
        "app.check_update",
        "Look on GitHub for a newer Apricot Native APK and install it. Games and saves stay.",
    ),
    (
        "app.kits_download",
        "Allow Apricot Native to download signed game kits. Off until you turn it on.",
    ),
    (
        "app.check_kits",
        "Look for newer signed kits for your games. A profile change applies the next time the game starts. Shaders and overrides need that game built again.",
    ),
    (
        "app.import_kit",
        "Install a kit file. A signed kit can change patches and overrides. An unsigned kit can change a profile or shader list after you trust that file.",
    ),
    (
        "app.manage_kits",
        "Go back to the kit a game had before, or remove a kit and use the fixes bundled with the app.",
    ),
    (
        "haptics",
        "A light tap when you move or choose in the launcher.",
    ),
    (
        "motion",
        "Soft motion when pages open and when focus moves.",
    ),
    (
        "menu_tones",
        "Soft, optional tones for in-game menu focus and choices. Off by default.",
    ),
    (
        "popups_on",
        "Short messages over the launcher and game instead of Android toasts.",
    ),
    (
        "popups_place",
        "Which edge of the screen pop-ups slide in from.",
    ),
    (
        "popups_time",
        "How long each pop-up stays before it slides away.",
    ),
    (
        "popups_size",
        "Text size of pop-up cards.",
    ),
    (
        "popups_at_once",
        "How many pop-ups can show together before the rest wait.",
    ),
    (
        "help.shortcuts",
        "Pause: Back/Menu or Select+Start.\nC-stick: R3 toggles cursor; L2/R2 act as ZL/ZR.\nFN/L3 + L1 swaps screens; R1 enlarges; Select changes D-pad.\nTouch: R2 taps; L2 swaps screens; hold L2 + right stick to tilt.\nQuit from pause › Quit.",
    ),
    (
        "help.ready",
        "Ready games have built packs; Build needed games still need building. After a build, only the pack remains listed. Free originals in Settings › Library › Free up space.",
    ),
    (
        "help.back",
        "Back/B returns one page. Quit games from pause › Quit.",
    ),
    (
        "help.save_report",
        "Choose where to save the latest diagnostic report.",
    ),
    (
        "help.share_report",
        "Open Android's share sheet with the latest diagnostic report.",
    ),
    (
        "about.app",
        "AOT 3DS recompiler for Android handhelds. Packs, originals, and keys stay on this device.",
    ),
    (
        "about.zakuro",
        "Runtime host in engine/ for AOT-recompiled titles (CPU helpers, GPU, services, filesystems). Fork of the Zakuro tree by fearkov. Name this version when sharing packs or comparing builds.",
    ),
    (
        "about.recompiler",
        "Ahead-of-time recompiler in recompiler/. Fork of the 3dsrecomp tree by fearkov. Same workspace version as the Zakuro host crates in this tree.",
    ),
    (
        "about.base",
        "Original base: Pocket Native by whovian64 — the 3DS Android AOT recompiler this Apricot fork grew from.",
    ),
    (
        "about.origins",
        "Started from WINDROID-EMU/3dsrecomp (genrogamer), which put Zakuro and 3dsrecomp together. Android port began with gopnikcosmoslav2077 (#8).",
    ),
    (
        "about.ui",
        "UI inspiration: Peanuts Native — settings hub, game sheets, Free up space, and related launcher patterns. Apricot's Orchard Mist chrome adapts that feel.",
    ),
    (
        "about.font",
        "M PLUS Rounded 1c (SIL Open Font License). System font replacement for games from citra_system_archives / Azahar (Montserrat + GNU Unifont).",
    ),
    (
        "about.crates",
        "About seventy crates.io dependencies (mostly MIT/Apache-2.0). AAC via Symphonia (MPL-2.0). Release builds ship THIRD_PARTY_LICENSES.txt.",
    ),
    (
        "about.credits",
        "People and projects are listed in CREDITS.md in the Apricot Native repository and beside each build.",
    ),
    (
        "advanced.reset.on",
        "Clear the global advanced block so every game without its own override uses built-in (and title-profile) defaults again.",
    ),
    (
        "advanced.reset.off",
        "No global advanced override is set. Built-in defaults already apply unless a game overrides them.",
    ),
    (
        "pause.resume",
        "Back to the game",
    ),
    (
        "pause.edit_controls",
        "Move, size, hide and map the on-screen pad",
    ),
    (
        "pause.advanced",
        "Speed hacks and graphics that need a restart",
    ),
    (
        "pause.restart",
        "Reload this game; unsaved progress is lost",
    ),
    (
        "pause.quit",
        "Leave the game; unsaved progress is lost",
    ),
    (
        "pause.restart_apply.title",
        "Restart to apply?",
    ),
    (
        "pause.restart_apply.body",
        "This setting needs a restart. Unsaved progress is lost.",
    ),
    (
        "pause.advanced.intro",
        "Most need a restart. Reset advanced clears this game's overrides so Settings › Advanced applies again.",
    ),
    (
        "menu.resume",
        "Back to the game. B or FN does the same.",
    ),
    (
        "menu.advanced",
        "This game's switches for speed and for games that do not run right.",
    ),
    (
        "menu.reset",
        "Starts the game again from the beginning.",
    ),
    (
        "menu.quit.android",
        "Back to the game list.",
    ),
    (
        "menu.quit.linux",
        "Back to EmulationStation.",
    ),
    (
        "menu.restart",
        "Starts the game again, for the settings that require a restart.",
    ),
    (
        "menu.compatible",
        "Turns off every speed hack a game could trip over, then restart. If that helps, turn them back on one at a time.",
    ),
    (
        "menu.defaults",
        "Back to what this game starts with.",
    ),
    (
        "menu.back",
        "Back to the menu.",
    ),
    (
        "menu.mapping",
        "Which of the handheld's buttons press the 3DS's, for this game.",
    ),
    (
        "menu.unmap",
        "Every button back as the controls set them.",
    ),
    (
        "overlay.preparing.title.loading",
        "Loading shaders",
    ),
    (
        "overlay.preparing.title.building",
        "Preparing shaders",
    ),
    (
        "overlay.preparing.hint.loading",
        "Saved shaders — a few seconds each start",
    ),
    (
        "overlay.preparing.skip.loading",
        "Press B to skip; the rest load as you play",
    ),
    (
        "overlay.preparing.hint.building",
        "First start, or after new shaders last time",
    ),
    (
        "overlay.preparing.skip.building",
        "Press B to skip; the rest build as you play",
    ),
    (
        "overlay.saving",
        "Saving",
    ),
    (
        "overlay.building_shaders",
        "Building shaders",
    ),
    (
        "overlay.note.cstick",
        "Right stick: C-stick",
    ),
    (
        "overlay.note.cursor",
        "Right stick: touch cursor",
    ),
    (
        "overlay.note.dpad_circle",
        "D-pad: circle pad",
    ),
    (
        "overlay.note.dpad_touch",
        "D-pad: touch cursor",
    ),
    (
        "overlay.note.dpad",
        "D-pad: d-pad",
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
    "shared_shaders",
    "separable_shaders",
    "new3ds",
    "third_core",
    "second_core",
    "unlock_frame_rate",
    "aa_cap",
    "dynamic_resolution",
    "dynamic_downscale",
];

fn lookup(id: &str) -> Option<&'static str> {
    ENTRIES
        .iter()
        .find(|(key, _)| *key == id)
        .map(|(_, help)| *help)
}

/// Help for a settings row id (`frame_cap`, `right_stick`, `advanced:fast`, …).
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
        "widescreen" | "filter" | "small_corner" | "small_size" | "small_solid"
        | "fast_forward" => key,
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
                "advanced key {key} missing from copy catalog"
            );
        }
    }

    #[test]
    fn catalog_ids_are_unique() {
        let mut seen = std::collections::BTreeSet::new();
        for (key, _) in ENTRIES {
            assert!(seen.insert(*key), "duplicate copy id {key}");
        }
    }

    #[test]
    fn java_matches_catalog() {
        let root = PathBuf::from(env!("CARGO_MANIFEST_DIR"));
        let java_path = root.join("../scripts/android/java/com/micheleyin/apricotnative/Copy.java");
        let java = std::fs::read_to_string(&java_path).unwrap_or_else(|error| {
            panic!("read {}: {error}", java_path.display());
        });
        let start = java
            .find("// BEGIN CATALOG\n")
            .expect("Copy.java missing BEGIN CATALOG marker");
        let end = java
            .find("// END CATALOG")
            .expect("Copy.java missing END CATALOG marker");
        let body = &java[start + "// BEGIN CATALOG\n".len()..end];
        let expected = catalog_json();
        assert_eq!(
            body, expected,
            "Copy.java catalog drifted from copy.rs — update the Java BEGIN/END CATALOG block to:\n{expected}"
        );
    }
}
