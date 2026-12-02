package com.micheleyin.apricotnative;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Setting blurbs shared with the Rust menu / pause sheet.
 * Source of truth: frontend/src/settings_help.rs. The CATALOG comment must
 * match settings_help::catalog_json() (enforced by a Rust unit test).
 */
final class SettingsHelp {
    /*
// BEGIN CATALOG
{
  "layout": "Where the screens go. Swap with FN+L1 (or tap L2 in touch-cursor mode). FN+R1 toggles one big screen.",
  "layout.dual": "Secondary display is on: this only swaps which panel shows which. Set Secondary display to Off for Big top / Side by side on one panel.",
  "layout.main": "Where the screens go on the main panel when Secondary display is Off.",
  "aspect": "Shape of the screens: original, integer, ratios, stretch to fill, or crop. Dual-screen uses keep-shape or stretch only.",
  "stretched": "With a screen on each display: letterbox to keep shape, or stretch one/both panels to fill (no bars, out of shape).",
  "resolution": "How sharp the 3D is drawn, times the 3DS's own. Higher takes more GPU. Restart after changing.",
  "smooth": "Filters pixels when scaling to the panel. Off keeps sharp (sometimes uneven) pixels.",
  "interpolate_to": "Fills in pictures halfway between a game's, up to 30 or 60 a second.",
  "orientation": "How games are held. Auto turns with the device.",
  "screens": "Off keeps both screens on the main panel (layouts apply). Bottom or Top sends that screen to the companion display.",
  "screens.unavailable": "For handhelds with a second display. This one has one.",
  "bottom-screen.on": "On: a second screen shows the library game you are on, with Play and its page. Tap Off to leave that screen to Android.",
  "bottom-screen.off": "Off: a second screen shows Android's own launcher while you are here. Tap On to use it for Apricot Native.",
  "bottom-screen.unavailable": "For handhelds with a second display. This one has one.",
  "menu_bottom_screen": "Puts the paused menu on the bottom screen when a second display is available.",
  "paused-menu-screen": "Show the in-game menu over the bottom screen while paused. Both game screens stay in place; B, Back or Menu resumes.",
  "paused-menu-screen.unavailable": "Needs an active second display. Without one, the menu stays on the main screen.",
  "rotation": "Turns the picture for a screen that shows it the wrong way round. Takes effect when the game starts again.",
  "frame_cap": "The most pictures shown a second. Lower lasts longer and runs cooler.",
  "power": "How fast the CPU and GPU run. Performance is fastest and warmest; Saver lasts longest.",
  "show_performance": "Live FPS, frame bars, 1% low, temp, battery and clock while playing.",
  "show_building": "Top-left notice while new shaders build. Off hides it; they still build.",
  "show_saving": "Top-right Saving notice so you keep power on until writes finish.",
  "gpu_backend": "How the 3D picture is drawn. Auto uses OpenGL ES on Android today. Vulkan is the upstream Zakuro path; OpenGL ES is the current Android renderer.",
  "gpu_driver": "Custom drivers (Turnip/Mesa) apply when GPU backend is Vulkan. OpenGL ES always uses the system GLES driver.",
  "gpu_driver.vulkan": "Vulkan driver games start with: the phone's own, or an installed Turnip/Mesa zip. Applies at the next start.",
  "touch_speed": "Touch-cursor mode only: how fast the right stick moves the bottom-screen pointer. R2 touches.",
  "cursor": "Touch-cursor mode: show the pointer on the bottom screen. Auto hides on two screens until you move it.",
  "buttons": "Nintendo or Xbox face-button layout for the same physical pads.",
  "left_stick": "Circle pad by default, or D-pad / touch cursor on one-stick handhelds.",
  "dpad": "D-pad, circle pad, or touch cursor. FN+Select (or L3+Select) cycles this in game.",
  "right_stick": "Default C-stick (L2/R2 = ZL/ZR). Touch cursor for bottom-screen pointing; R3 toggles while playing.",
  "reverse_tilt_x": "Touch-cursor mode: hold L2 + right stick to tilt. On reverses left/right. (C-stick mode: L2 is ZL.)",
  "reverse_tilt_y": "Touch-cursor mode: hold L2 + right stick to tilt. On reverses up/down.",
  "touch_controls": "On-screen pad with C-stick, ZL and ZR. Auto hides while a gamepad is used. Edit from pause.",
  "panel-pad": "How a gamepad opens pause: Back/Home, hold Select+Start, both, or neither.",
  "quick-menu-button": "Extra pad button that opens pause (handy on AYN Thor when Home/Back is awkward).",
  "edit_controls": "Move and size the touch controls for how the screen is held now. Done or FN to finish.",
  "language": "Console language the game is told. Games without it pick their own.",
  "region": "Console region the game is told. Another region's dump may want its own.",
  "name": "Console owner name every game is told, and their Mii's. A save keeps the name it was made with.",
  "name.empty": "Set the name games see for this console.",
  "skip_bottom": "Draws the bottom screen less often while it stands still. Try Off if it flickers or goes black.",
  "skip_right_eye": "Skips the right-eye picture (2D never shows it). Try Off if the top screen flickers.",
  "frame_skip": "Most frames left out in a row while behind. Off is smoother and slower.",
  "shown_only": "Skips frames the frame cap never shows. Try Off if it stutters.",
  "fast": "Master switch for the speed hacks below. Off first when a game looks wrong.",
  "quick_checks": "Checks pictures at a few spots only. Try Off if old pictures linger after a scene change.",
  "half_precision": "Faster GPU color math. Try Off for banding, wrong colors or speckles.",
  "plain_math": "Faster shape math. Try Off if shapes stretch, vanish or turn black.",
  "tile_copies": "Moves depth between buffers on the GPU. Try Off if shadows or outlines go wrong.",
  "gpu_clears": "Clears whole buffers on the GPU. Try Off for leftover pictures or black screens.",
  "gpu_arrays": "Keeps shapes in GPU memory. Try Off if shapes flicker or break apart.",
  "trust_meshes": "Reuses shapes briefly without rereading. Try Off if menus flicker or lag.",
  "trust_textures": "Reuses textures briefly without rereading. Try Off if a texture is late to change.",
  "small_cache": "Keeps fewer textures to save memory. Try Off if busy scenes stutter.",
  "cull": "Skips big off-screen shapes. Try Off if things pop in at the edges.",
  "gpu_drawing": "GPU is for play. Software is far too slow — use it only to tell GPU glitches apart.",
  "gpu_vertices": "Where shapes are shaded. Try CPU if shapes are wrong (slower).",
  "gpu_transfers": "How pictures reach the screens. Try CPU for garbage or the wrong picture.",
  "gpu_texture_copies": "Drawn pictures reused as textures. Try Memory if it freezes or reflections look wrong.",
  "in_place": "Reads those pictures without copying. Try Off for upside-down or shifted effects.",
  "past_drawing": "Fills a texture past its picture with the edge. Try Off for streaks or missing glow.",
  "etc1": "Leaves compressed textures to the GPU. Try Off for blocky or wrong colors.",
  "etc1a4": "Keeps see-through compressed textures compressed. Try Off if a title is slower than expected.",
  "generic_shaders": "One program for every draw. Slower, but no new builds. Try On for hitches.",
  "generic_lighting": "Same idea for lit draws only — very slow on weak GPUs. Try On only for light-change hitches.",
  "draw_ranges": "Reads only the vertices a draw uses. Try Off if shapes are missing or broken.",
  "gpu_thread": "Draws on its own core. Try Off for intermittent crashes or glitches (slower).",
  "realtime_gpu": "Time continues while the GPU draws, as on console. Try On if timing runs too fast.",
  "recompiled": "Recompiled is for play. Interpreter is far too slow — use it to isolate recompiler crashes.",
  "exact_events": "Runs code up to each event's exact time. Try On for freezes or stuttery sound.",
  "prewarm": "Builds this game's known shaders at start. Try Off if it will not start.",
  "read_ahead": "Reads recently loaded ROM parts ahead. Try Off if loading stalls.",
  "background_shaders": "Background builds shaders with a stand-in. Try When needed for brief glitches.",
  "stand_ins": "Stand-in draws new things plainly while shaders build. Leave out keeps frames faster.",
  "separable_shaders": "Builds shader stages separately. Try Off if graphics glitch after a change.",
  "new3ds": "On by default: New 3DS memory and features for titles that have a New mode. Off if slower or wrong.",
  "third_core": "On by default: third CPU core on its own thread. Helps on 6+ cores; try Off on 4-core devices.",
  "second_core": "Second 3DS core on its own thread. Often even; try On for a slow title.",
  "option": "Profile option for this title. Default follows the profile.",
  "button": "Handheld button that presses this 3DS button. Default follows the A/B layout.",
  "advanced.fallback": "Speed or graphics switch. Most need a restart.",
  "advanced.defaults": "Default for every game with no Advanced override. Most need a restart.",
  "setting.fallback": "Default follows the global setting, this game's profile, or built-in defaults."
}
// END CATALOG
    */

    private static final Map<String, String> BY_ID = load();

    private SettingsHelp() {}

    private static Map<String, String> load() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("layout", "Where the screens go. Swap with FN+L1 (or tap L2 in touch-cursor mode). FN+R1 toggles one big screen.");
        map.put("layout.dual", "Secondary display is on: this only swaps which panel shows which. Set Secondary display to Off for Big top / Side by side on one panel.");
        map.put("layout.main", "Where the screens go on the main panel when Secondary display is Off.");
        map.put("aspect", "Shape of the screens: original, integer, ratios, stretch to fill, or crop. Dual-screen uses keep-shape or stretch only.");
        map.put("stretched", "With a screen on each display: letterbox to keep shape, or stretch one/both panels to fill (no bars, out of shape).");
        map.put("resolution", "How sharp the 3D is drawn, times the 3DS's own. Higher takes more GPU. Restart after changing.");
        map.put("smooth", "Filters pixels when scaling to the panel. Off keeps sharp (sometimes uneven) pixels.");
        map.put("interpolate_to", "Fills in pictures halfway between a game's, up to 30 or 60 a second.");
        map.put("orientation", "How games are held. Auto turns with the device.");
        map.put("screens", "Off keeps both screens on the main panel (layouts apply). Bottom or Top sends that screen to the companion display.");
        map.put("screens.unavailable", "For handhelds with a second display. This one has one.");
        map.put("bottom-screen.on", "On: a second screen shows the library game you are on, with Play and its page. Tap Off to leave that screen to Android.");
        map.put("bottom-screen.off", "Off: a second screen shows Android's own launcher while you are here. Tap On to use it for Apricot Native.");
        map.put("bottom-screen.unavailable", "For handhelds with a second display. This one has one.");
        map.put("menu_bottom_screen", "Puts the paused menu on the bottom screen when a second display is available.");
        map.put("paused-menu-screen", "Show the in-game menu over the bottom screen while paused. Both game screens stay in place; B, Back or Menu resumes.");
        map.put("paused-menu-screen.unavailable", "Needs an active second display. Without one, the menu stays on the main screen.");
        map.put("rotation", "Turns the picture for a screen that shows it the wrong way round. Takes effect when the game starts again.");
        map.put("frame_cap", "The most pictures shown a second. Lower lasts longer and runs cooler.");
        map.put("power", "How fast the CPU and GPU run. Performance is fastest and warmest; Saver lasts longest.");
        map.put("show_performance", "Live FPS, frame bars, 1% low, temp, battery and clock while playing.");
        map.put("show_building", "Top-left notice while new shaders build. Off hides it; they still build.");
        map.put("show_saving", "Top-right Saving notice so you keep power on until writes finish.");
        map.put("gpu_backend", "How the 3D picture is drawn. Auto uses OpenGL ES on Android today. Vulkan is the upstream Zakuro path; OpenGL ES is the current Android renderer.");
        map.put("gpu_driver", "Custom drivers (Turnip/Mesa) apply when GPU backend is Vulkan. OpenGL ES always uses the system GLES driver.");
        map.put("gpu_driver.vulkan", "Vulkan driver games start with: the phone's own, or an installed Turnip/Mesa zip. Applies at the next start.");
        map.put("touch_speed", "Touch-cursor mode only: how fast the right stick moves the bottom-screen pointer. R2 touches.");
        map.put("cursor", "Touch-cursor mode: show the pointer on the bottom screen. Auto hides on two screens until you move it.");
        map.put("buttons", "Nintendo or Xbox face-button layout for the same physical pads.");
        map.put("left_stick", "Circle pad by default, or D-pad / touch cursor on one-stick handhelds.");
        map.put("dpad", "D-pad, circle pad, or touch cursor. FN+Select (or L3+Select) cycles this in game.");
        map.put("right_stick", "Default C-stick (L2/R2 = ZL/ZR). Touch cursor for bottom-screen pointing; R3 toggles while playing.");
        map.put("reverse_tilt_x", "Touch-cursor mode: hold L2 + right stick to tilt. On reverses left/right. (C-stick mode: L2 is ZL.)");
        map.put("reverse_tilt_y", "Touch-cursor mode: hold L2 + right stick to tilt. On reverses up/down.");
        map.put("touch_controls", "On-screen pad with C-stick, ZL and ZR. Auto hides while a gamepad is used. Edit from pause.");
        map.put("panel-pad", "How a gamepad opens pause: Back/Home, hold Select+Start, both, or neither.");
        map.put("quick-menu-button", "Extra pad button that opens pause (handy on AYN Thor when Home/Back is awkward).");
        map.put("edit_controls", "Move and size the touch controls for how the screen is held now. Done or FN to finish.");
        map.put("language", "Console language the game is told. Games without it pick their own.");
        map.put("region", "Console region the game is told. Another region's dump may want its own.");
        map.put("name", "Console owner name every game is told, and their Mii's. A save keeps the name it was made with.");
        map.put("name.empty", "Set the name games see for this console.");
        map.put("skip_bottom", "Draws the bottom screen less often while it stands still. Try Off if it flickers or goes black.");
        map.put("skip_right_eye", "Skips the right-eye picture (2D never shows it). Try Off if the top screen flickers.");
        map.put("frame_skip", "Most frames left out in a row while behind. Off is smoother and slower.");
        map.put("shown_only", "Skips frames the frame cap never shows. Try Off if it stutters.");
        map.put("fast", "Master switch for the speed hacks below. Off first when a game looks wrong.");
        map.put("quick_checks", "Checks pictures at a few spots only. Try Off if old pictures linger after a scene change.");
        map.put("half_precision", "Faster GPU color math. Try Off for banding, wrong colors or speckles.");
        map.put("plain_math", "Faster shape math. Try Off if shapes stretch, vanish or turn black.");
        map.put("tile_copies", "Moves depth between buffers on the GPU. Try Off if shadows or outlines go wrong.");
        map.put("gpu_clears", "Clears whole buffers on the GPU. Try Off for leftover pictures or black screens.");
        map.put("gpu_arrays", "Keeps shapes in GPU memory. Try Off if shapes flicker or break apart.");
        map.put("trust_meshes", "Reuses shapes briefly without rereading. Try Off if menus flicker or lag.");
        map.put("trust_textures", "Reuses textures briefly without rereading. Try Off if a texture is late to change.");
        map.put("small_cache", "Keeps fewer textures to save memory. Try Off if busy scenes stutter.");
        map.put("cull", "Skips big off-screen shapes. Try Off if things pop in at the edges.");
        map.put("gpu_drawing", "GPU is for play. Software is far too slow — use it only to tell GPU glitches apart.");
        map.put("gpu_vertices", "Where shapes are shaded. Try CPU if shapes are wrong (slower).");
        map.put("gpu_transfers", "How pictures reach the screens. Try CPU for garbage or the wrong picture.");
        map.put("gpu_texture_copies", "Drawn pictures reused as textures. Try Memory if it freezes or reflections look wrong.");
        map.put("in_place", "Reads those pictures without copying. Try Off for upside-down or shifted effects.");
        map.put("past_drawing", "Fills a texture past its picture with the edge. Try Off for streaks or missing glow.");
        map.put("etc1", "Leaves compressed textures to the GPU. Try Off for blocky or wrong colors.");
        map.put("etc1a4", "Keeps see-through compressed textures compressed. Try Off if a title is slower than expected.");
        map.put("generic_shaders", "One program for every draw. Slower, but no new builds. Try On for hitches.");
        map.put("generic_lighting", "Same idea for lit draws only — very slow on weak GPUs. Try On only for light-change hitches.");
        map.put("draw_ranges", "Reads only the vertices a draw uses. Try Off if shapes are missing or broken.");
        map.put("gpu_thread", "Draws on its own core. Try Off for intermittent crashes or glitches (slower).");
        map.put("realtime_gpu", "Time continues while the GPU draws, as on console. Try On if timing runs too fast.");
        map.put("recompiled", "Recompiled is for play. Interpreter is far too slow — use it to isolate recompiler crashes.");
        map.put("exact_events", "Runs code up to each event's exact time. Try On for freezes or stuttery sound.");
        map.put("prewarm", "Builds this game's known shaders at start. Try Off if it will not start.");
        map.put("read_ahead", "Reads recently loaded ROM parts ahead. Try Off if loading stalls.");
        map.put("background_shaders", "Background builds shaders with a stand-in. Try When needed for brief glitches.");
        map.put("stand_ins", "Stand-in draws new things plainly while shaders build. Leave out keeps frames faster.");
        map.put("separable_shaders", "Builds shader stages separately. Try Off if graphics glitch after a change.");
        map.put("new3ds", "On by default: New 3DS memory and features for titles that have a New mode. Off if slower or wrong.");
        map.put("third_core", "On by default: third CPU core on its own thread. Helps on 6+ cores; try Off on 4-core devices.");
        map.put("second_core", "Second 3DS core on its own thread. Often even; try On for a slow title.");
        map.put("option", "Profile option for this title. Default follows the profile.");
        map.put("button", "Handheld button that presses this 3DS button. Default follows the A/B layout.");
        map.put("advanced.fallback", "Speed or graphics switch. Most need a restart.");
        map.put("advanced.defaults", "Default for every game with no Advanced override. Most need a restart.");
        map.put("setting.fallback", "Default follows the global setting, this game's profile, or built-in defaults.");
        return Collections.unmodifiableMap(map);
    }

    static String get(String id) {
        if (id == null || id.isEmpty()) {
            return BY_ID.getOrDefault("setting.fallback", "");
        }
        if (id.startsWith("advanced:")) {
            return advanced(id.substring("advanced:".length()));
        }
        if (id.startsWith("option:")) {
            return BY_ID.getOrDefault("option", "");
        }
        if (id.startsWith("button:")) {
            return BY_ID.getOrDefault("button", "");
        }
        String key = id.startsWith("global:") ? id.substring("global:".length()) : id;
        if ("touch-controls".equals(key)) {
            key = "touch_controls";
        }
        String help = BY_ID.get(key);
        return help != null ? help : BY_ID.getOrDefault("setting.fallback", "");
    }

    static String advanced(String key) {
        String help = BY_ID.get(key);
        return help != null ? help : BY_ID.getOrDefault("advanced.fallback", "");
    }

    static String getOr(String key, String fallback) {
        String help = BY_ID.get(key);
        return help != null ? help : (fallback == null ? "" : fallback);
    }
}
