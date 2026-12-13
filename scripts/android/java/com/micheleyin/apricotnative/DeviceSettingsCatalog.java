package com.micheleyin.apricotnative;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * GENERATED FILE — do not edit.
 * Source: shared/ui/settings.json
 * Regenerate: python3 tools/regen_settings_catalog.py
 *
 * Binds host {@link PageModels.DeviceValues} into Settings sections.
 */
final class DeviceSettingsCatalog {
    private DeviceSettingsCatalog() {}

    private static final Map<String, String> ADVANCED_LABELS = advancedLabels();
    private static final String[] FACE_BUTTONS = {
            "A", "B", "X", "Y", "L", "R", "ZL", "ZR", "Start", "Select"};

    private static Map<String, String> advancedLabels() {
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("skip_bottom", "Bottom screen skipping");
        labels.put("skip_right_eye", "Skip the right eye");
        labels.put("frame_skip", "Frame skip");
        labels.put("shown_only", "Draw only shown frames");
        labels.put("fast", "Speed hacks");
        labels.put("quick_checks", "Quick surface checks");
        labels.put("half_precision", "Half-precision color");
        labels.put("plain_math", "Fast vertex math");
        labels.put("tile_copies", "Depth tiles on the GPU");
        labels.put("gpu_clears", "Clears on the GPU");
        labels.put("gpu_arrays", "Vertex arrays on the GPU");
        labels.put("trust_meshes", "Trust cached meshes");
        labels.put("trust_textures", "Trust cached textures");
        labels.put("small_cache", "Small texture cache");
        labels.put("cull", "Hide scenery out of view");
        labels.put("gpu_drawing", "GPU renderer");
        labels.put("gpu_vertices", "GPU vertex shading");
        labels.put("gpu_transfers", "GPU display transfers");
        labels.put("gpu_texture_copies", "GPU drawn texture copies");
        labels.put("in_place", "Drawn textures in place");
        labels.put("past_drawing", "Textures past a drawing");
        labels.put("etc1", "Compressed textures");
        labels.put("etc1a4", "Compressed alpha textures");
        labels.put("generic_shaders", "Generic shaders");
        labels.put("generic_lighting", "Generic lighting");
        labels.put("draw_ranges", "Vertex ranges");
        labels.put("gpu_thread", "GPU thread");
        labels.put("realtime_gpu", "Real-time GPU");
        labels.put("recompiled", "Recompiled CPU");
        labels.put("exact_events", "Exact event timing");
        labels.put("prewarm", "Shader prewarm");
        labels.put("read_ahead", "ROM read-ahead");
        labels.put("background_shaders", "Background shader compiling");
        labels.put("stand_ins", "Shader stand-ins");
        labels.put("separable_shaders", "Separable shaders");
        labels.put("new3ds", "New 3DS mode");
        labels.put("third_core", "New 3DS third core");
        labels.put("second_core", "3DS second core");
        return Collections.unmodifiableMap(labels);
    }

    static List<PageModels.Section> bind(PageModels.DeviceValues values, String appVersion) {
        String pocket = appVersion == null || appVersion.isEmpty() ? BuildInfo.CARGO : appVersion;
        List<PageModels.Section> sections = new ArrayList<>();
        boolean advancedOverride = "true".equalsIgnoreCase(values.settingValue("advanced_override"));
        boolean popupsOn = !"false".equalsIgnoreCase(values.settingValue("popups_on"));
        boolean smoothOn = "true".equalsIgnoreCase(values.settingValue("smooth_experience"));
        String themeKey = ThemeIds.known(values.settingValue("launcher_theme"));
        String themeHelp = ThemeIds.name(themeKey) + " · " + Copy.get("app.theme");
        String bottomHelp = !values.secondDisplayAvailable
                ? Copy.get("bottom-screen.unavailable")
                : (values.bottomScreen
                        ? Copy.get("bottom-screen.on")
                        : Copy.get("bottom-screen.off"));
        String screensHelp = values.secondDisplayAvailable
                ? Copy.get("screens") : Copy.get("screens.unavailable");
        String pausedMenuHelp = values.secondDisplayAvailable
                ? Copy.get("paused-menu-screen")
                : Copy.get("paused-menu-screen.unavailable");
        String advancedResetHelp = advancedOverride
                ? Copy.get("advanced.reset.on") : Copy.get("advanced.reset.off");
        String consoleNameHelp = values.settingValue("name").isEmpty()
                ? Copy.get("name.empty")
                : "Current name: " + values.settingValue("name");
        String aboutAppTitle = "Apricot Native " + pocket;
        String aboutAppBody = Copy.get("about.app") + " Fork line " + BuildInfo.CARGO
                + ", based on Pocket Native " + BuildInfo.POCKET_NATIVE_BASE + ".";
        String aboutZakuroTitle = "Zakuro host " + BuildInfo.ZAKURO_ENGINE;
        String aboutZakuroBody = Copy.get("about.zakuro") + " Upstream: "
                + BuildInfo.ZAKURO_UPSTREAM + ".";
        String aboutRecompilerTitle = "3dsrecomp " + BuildInfo.RECOMPILER;
        String aboutRecompilerBody = Copy.get("about.recompiler") + " Upstream: "
                + BuildInfo.RECOMPILER_UPSTREAM + ".";
        String aboutBaseTitle = "Pocket Native " + BuildInfo.POCKET_NATIVE_BASE;
        String aboutBaseBody = Copy.get("about.base") + " Base line "
                + BuildInfo.POCKET_NATIVE_BASE + ".";
        List<PageModels.Choice> homeViewChoices = new ArrayList<>();
        for (int i = 0; i < HomeViews.COUNT; i++) {
            homeViewChoices.add(new PageModels.Choice(HomeViews.label(i), HomeViews.key(i)));
        }

        { // section library
            List<PageModels.Item> items = new ArrayList<>();
            items.add(new PageModels.Subsection("library-list", "Library", "Discover, manage, and prepare your game library.", "library games rescan hidden precache"));
            items.add(new PageModels.Action("rescan-games", "Rescan game packs", Copy.get("library.rescan"), "rescan refresh discover packs game folders", true));
            items.add(new PageModels.Action("free-up-space", "Free up space", Copy.get("library.free_up_space"), "free up space delete original dump rom 3ds cia storage", true));
            items.add(new PageModels.Info("hidden-games-summary", "Hidden games", values.hiddenGamesSummary, "hidden remove from list restore packs unhide show again"));
            items.add(new PageModels.Action("manage-hidden-games", "Show hidden games", Copy.get("library.manage_hidden"), "show hidden games restore unhide remove from list packs", true));
            items.add(new PageModels.Setting("build_precache", "Precache shaders", Copy.get("library.build_precache"), "precache shaders build first start",
                    (values.buildPrecache ? "true" : "false"), PageModels.choices("On", "true", "Off", "false"), true, false));
            items.add(new PageModels.Subsection("storage-list", "Storage", "Choose folders and see how much space game data uses.", "storage folders packs originals space"));
            items.add(new PageModels.Info("packs-summary", "Game packs", values.storageSummary, "packs settled title folders game.3ds library"));
            items.add(new PageModels.Info("originals-summary", "Original dumps", values.originalsSummary, "loose originals dumps roms 3ds cia build queue"));
            items.add(new PageModels.Info("storage-usage", "Storage used", values.storageUsageSummary, "storage utilization total per game breakdown size"));
            items.add(new PageModels.Action("choose-packs-folder", "Choose packs folder", Copy.get("storage.choose_packs"), "packs folder settled games library game.3ds", true));
            items.add(new PageModels.Action("choose-originals-folder", "Choose originals folder", Copy.get("storage.choose_originals"), "original dumps loose roms 3ds cia folder", true));
            items.add(new PageModels.Action("show-storage-usage", "Storage breakdown", Copy.get("storage.breakdown"), "storage utilization total per game breakdown", true));
            sections.add(new PageModels.Section("library", "Library & storage", "library", "Manage your library, folders, and storage.", items));
        }

        { // section display
            List<PageModels.Item> items = new ArrayList<>();
            items.add(new PageModels.Setting("orientation", "Orientation", Copy.get("orientation"), "device turns auto landscape portrait",
                    values.orientation, PageModels.choices("Auto", "auto", "Landscape", "landscape", "Portrait", "portrait"), true, false));
            items.add(new PageModels.Setting("aspect", "Aspect ratio", Copy.get("aspect"), "screen shape original integer 4:3 16:10 16:9 stretch",
                    values.aspect, PageModels.choices("Original", "Original", "Integer scale", "Integer", "4:3", "FourThree", "16:10", "SixteenTen", "16:9", "SixteenNine", "Stretch", "Stretch"), true, false));
            items.add(new PageModels.Setting("resolution", "Resolution", Copy.get("resolution"), "sharp 3d gpu native scale",
                    values.resolution, PageModels.choices("Native", "1.0", "1.25x", "1.25", "1.5x", "1.5", "1.75x", "1.75", "2x", "2.0", "2.25x", "2.25", "2.5x", "2.5", "2.75x", "2.75", "3x", "3.0", "3.25x", "3.25", "3.5x", "3.5", "3.75x", "3.75", "4x", "4.0"), true, false));
            items.add(new PageModels.Setting("smooth", "Smooth scaling", Copy.get("smooth"), "blends pixels sharp scaling",
                    values.smooth, PageModels.choices("On", "true", "Off", "false"), true, false));
            items.add(new PageModels.Setting("bottom-screen", "Bottom screen", bottomHelp, "bottom screen second display launcher companion android",
                    (values.bottomScreen ? "true" : "false"), PageModels.choices("On", "true", "Off", "false"), values.secondDisplayAvailable, false));
            items.add(new PageModels.Setting("screens", "Secondary display", screensHelp, "secondary display azahar companion bottom top docked monitor layout",
                    values.screens, PageModels.choices("Off (both on main)", "off", "Bottom screen", "bottom", "Top screen", "top"), values.secondDisplayAvailable, false));
            items.add(new PageModels.Setting("paused-menu-screen", "Paused menu screen", pausedMenuHelp, "paused menu overlay second display bottom screen",
                    values.pausedMenuScreen, PageModels.choices("Main screen", "main", "Bottom screen", "bottom"), values.secondDisplayAvailable, false));
            String screensIcon = values.secondDisplayAvailable ? "companion" : "screen-landscape";
            String screensSummary = values.secondDisplayAvailable
                    ? Copy.get("display.section_summary.dual")
                    : Copy.get("display.section_summary.single");
            sections.add(new PageModels.Section("display", "Screen & display", screensIcon, screensSummary, items));
        }

        { // section performance
            List<PageModels.Item> items = new ArrayList<>();
            if (values.vulkanAvailable) {
                items.add(new PageModels.Setting("gpu_backend", "Graphics backend", Copy.get("gpu_backend"), "graphics renderer backend vulkan opengl es next game start",
                        values.settingValue("gpu_backend"), PageModels.choices("Automatic (OpenGL ES)", "auto", "OpenGL ES", "gles", "Vulkan", "vulkan"), true, false));
            }
            if (values.vulkanAvailable) {
                items.add(new PageModels.Setting("gpu_driver", "Vulkan driver", "Select the system driver or an imported Turnip/Mesa driver.", "vulkan custom driver turnip mesa adreno",
                        values.gpuDriver, values.gpuDriverChoices, true, false));
            }
            if (values.vulkanAvailable) {
                items.add(new PageModels.Action("import-gpu-driver", "Import GPU driver", "Install a Turnip or Mesa driver from a ZIP file.", "vulkan custom driver turnip mesa import zip", true));
            }
            if (values.vulkanAvailable && values.gpuDriverChoices.size() > 1) {
                items.add(new PageModels.Action("remove-gpu-driver", "Remove GPU driver", "Remove an imported Vulkan driver from app storage.", "vulkan custom driver turnip mesa remove", true));
            }
            items.add(new PageModels.Setting("frame_cap", "Frame cap", Copy.get("frame_cap"), "frame rate pictures per second",
                    values.settingValue("frame_cap"), PageModels.choices("15 fps", "15", "20 fps", "20", "30 fps", "30", "40 fps", "40", "45 fps", "45", "60 fps", "60"), true, false));
            items.add(new PageModels.Setting("power", "Power", Copy.get("power"), "cpu gpu speed saver balanced performance",
                    values.settingValue("power"), PageModels.choices("Saver", "Saver", "Balanced", "Balanced", "Performance", "Performance"), true, false));
            items.add(new PageModels.Setting("interpolate_to", "Frame interpolation", Copy.get("interpolate_to"), "frame interpolation fps",
                    values.settingValue("interpolate_to"), PageModels.choices("Off", "0", "Up to 30 fps", "30", "Up to 60 fps", "60"), true, false));
            items.add(new PageModels.Setting("show_performance", "Performance HUD", Copy.get("show_performance"), "performance hud fps battery clock temperature",
                    values.settingValue("show_performance"), PageModels.choices("Off", "false", "On", "true"), true, false));
            items.add(new PageModels.Setting("show_building", "Shader popup", Copy.get("show_building"), "shader building popup",
                    values.settingValue("show_building"), PageModels.choices("Off", "false", "On", "true"), true, false));
            items.add(new PageModels.Setting("show_saving", "Saving popup", Copy.get("show_saving"), "saving popup",
                    values.settingValue("show_saving"), PageModels.choices("Off", "false", "On", "true"), true, false));
            sections.add(new PageModels.Section("performance", "Performance", "gauge", Copy.get("performance.section_summary"), items));
        }

        { // section advanced
            List<PageModels.Item> items = new ArrayList<>();
            for (String key : PageModels.ADVANCED_SETTING_KEYS) {
                String id = "advanced:" + key;
                String label = ADVANCED_LABELS.get(key);
                if (label == null) continue;
                String value = values.settingValue(id);
                java.util.List<PageModels.Choice> choices;
                if ("frame_skip".equals(key)) {
                    if (value.isEmpty()) value = "3";
                    choices = PageModels.choices("Off", "0", "Up to 1", "1", "Up to 2", "2", "Up to 3", "3");
                } else {
                    if (value.isEmpty()) {
                        value = ("new3ds".equals(key) || "third_core".equals(key)) ? "true" : "false";
                    }
                    choices = PageModels.choices("Off", "false", "On", "true");
                }
                items.add(new PageModels.Setting(id, label, Copy.advanced(key),
                        "advanced " + key.replace('_', ' ') + " speed hack new 3ds",
                        value, choices, true, false));
            }
            items.add(new PageModels.Action("advanced-reset", "Reset advanced defaults", advancedResetHelp, "reset advanced defaults global speed hacks", advancedOverride));
            sections.add(new PageModels.Section("advanced", "Advanced", "settings", Copy.get("advanced.section_summary"), items));
        }

        { // section controls
            List<PageModels.Item> items = new ArrayList<>();
            items.add(new PageModels.Subsection("input", "Input", "Input, touch, and device sensor settings.", "input touch sticks sensors camera microphone"));
            items.add(new PageModels.Setting("touch_speed", "Touch cursor speed", Copy.get("touch_speed"), "touch cursor speed right stick",
                    values.settingValue("touch_speed"), PageModels.choices("Slow", "Slow", "Normal", "Normal", "Fast", "Fast"), true, false));
            items.add(new PageModels.Setting("cursor", "Touch cursor", Copy.get("cursor"), "touch cursor visibility",
                    values.settingValue("cursor"), PageModels.choices("Auto", "Auto", "Shown", "Shown", "Hidden", "Hidden"), true, false));
            items.add(new PageModels.Setting("reverse_tilt_x", "Reverse tilt X", Copy.get("reverse_tilt_x"), "reverse tilt horizontal l2",
                    values.settingValue("reverse_tilt_x"), PageModels.choices("Off", "false", "On", "true"), true, false));
            items.add(new PageModels.Setting("reverse_tilt_y", "Reverse tilt Y", Copy.get("reverse_tilt_y"), "reverse tilt vertical l2",
                    values.settingValue("reverse_tilt_y"), PageModels.choices("Off", "false", "On", "true"), true, false));
            items.add(new PageModels.Setting("camera_enabled", "Camera input", Copy.get("camera_enabled"), "Allow games to use the camera when requested. Android permission is still required; changes apply when a game next starts.",
                    values.settingValue("camera_enabled"), PageModels.choices("On", "true", "Off", "false"), true, false));
            items.add(new PageModels.Setting("microphone_enabled", "Microphone input", Copy.get("microphone_enabled"), "Allow games to use the microphone when requested. Android permission is still required; changes apply when a game next starts.",
                    values.settingValue("microphone_enabled"), PageModels.choices("On", "true", "Off", "false"), true, false));
            items.add(new PageModels.Setting("motion_enabled", "Motion sensors", Copy.get("motion_enabled"), "Allow games to use the device accelerometer and gyroscope.",
                    values.settingValue("motion_enabled"), PageModels.choices("On", "true", "Off", "false"), true, false));
            items.add(new PageModels.Setting("gyro_sensitivity", "Gyroscope sensitivity", Copy.get("gyro_sensitivity"), "Scale gyroscope rotation input. Games can override this value.",
                    values.settingValue("gyro_sensitivity"), PageModels.choices("0.5x", "50", "0.75x", "75", "1.0x", "100", "1.25x", "125", "1.5x", "150", "2.0x", "200"), true, false));
            items.add(new PageModels.Setting("touch-controls", "Touch controls", Copy.get("touch_controls"), "buttons circle pad touch gamepad auto",
                    PageModels.touchControlsValue(values.touchControls), PageModels.choices("Auto", "auto", "On", "true", "Off", "false"), true, false));
            items.add(new PageModels.Subsection("controller-mapping", "Controller mapping", "Map a controller's buttons and sticks to 3DS controls.", "controller mapping gamepad buttons layout"));
            items.add(new PageModels.Setting("buttons", "A/B layout", Copy.get("buttons"), "a b button layout nintendo xbox",
                    values.settingValue("buttons"), PageModels.choices("Nintendo", "Nintendo", "Xbox", "Xbox"), true, false));
            items.add(new PageModels.Setting("left_stick", "Left stick", Copy.get("left_stick"), "left stick circle pad dpad touch cursor",
                    values.settingValue("left_stick"), PageModels.choices("Circle pad", "CirclePad", "D-pad", "Dpad", "Touch cursor", "Touch"), true, false));
            items.add(new PageModels.Setting("dpad", "D-pad", Copy.get("dpad"), "dpad circle pad touch cursor select",
                    values.settingValue("dpad"), PageModels.choices("D-pad", "Dpad", "Circle pad", "CirclePad", "Touch cursor", "Touch"), true, false));
            items.add(new PageModels.Setting("right_stick", "Right stick", Copy.get("right_stick"), "right stick c-stick zl zr touch cursor r3 new 3ds",
                    values.settingValue("right_stick"), PageModels.choices("C-stick + ZL/ZR", "CStick", "Touch cursor", "Cursor"), true, false));
            items.add(new PageModels.Setting("panel-pad", "Controller: pause menu", Copy.get("panel-pad"), "controller pause menu home select start hold",
                    (values.settingValue("panel_pad").isEmpty() ? "0" : values.settingValue("panel_pad")), PageModels.choices("Home / Back, or hold Select and Start", "0", "Home / Back only", "1", "Hold Select and Start only", "2", "Off", "3"), true, false));
            items.add(new PageModels.Action("quick-menu-button", "Quick menu button", Copy.get("quick-menu-button"), "quick menu button controller thor pause", true));
            for (String name : FACE_BUTTONS) {
                items.add(new PageModels.Setting("button:" + name, "3DS " + name,
                        "Default handheld mapping for the 3DS " + name
                                + " button. Individual games can override it.",
                        "3ds " + name + " button mapping controller input",
                        values.settingValue("button:" + name),
                        PageModels.choices("Default", "default", "A", "A", "B", "B", "X", "X", "Y", "Y", "L", "L", "R", "R", "L2 / ZL", "L2", "R2 / ZR", "R2", "Select", "Select", "Start", "Start", "Off", "Off"),
                        true, false));
            }
            sections.add(new PageModels.Section("controls", "Controls", "controller", Copy.get("controls.section_summary"), items));
        }

        { // section amiibo
            List<PageModels.Item> items = new ArrayList<>();
            items.add(new PageModels.Setting("amiibo_enabled", "Amiibo support", Copy.get("amiibo_enabled"), "Allow games to use catalog Amiibo, simulated .bin files, or physical NFC tags. Changes apply when a game next starts.",
                    values.settingValue("amiibo_enabled"), PageModels.choices("Off", "false", "On", "true"), true, false));
            items.add(new PageModels.Info("amiibo-sources", "Tag sources", "Choose a compatible Amiibo from the offline catalog, load a .bin file, or use physical NFC from the in-game pause menu.", "amiibo catalog virtual simulated file bin physical real tag nfc pause menu"));
            items.add(new PageModels.Info("amiibo-compatibility", "Keyless support", "Apricot reads public Amiibo identity data only; games that require encrypted tag data may not work correctly.", "amiibo keys encrypted identity compatibility keyless"));
            sections.add(new PageModels.Section("amiibo", "NFC & Amiibo", "game", "Choose whether games can use Amiibo tags.", items));
        }

        { // section system
            List<PageModels.Item> items = new ArrayList<>();
            items.add(new PageModels.Setting("language", "Game language", Copy.get("language"), "3ds game language console language",
                    values.settingValue("language"), PageModels.choices("Default (English)", "default", "Japanese", "0", "English", "1", "French", "2", "German", "3", "Italian", "4", "Spanish", "5", "Chinese (simplified)", "6", "Korean", "7", "Dutch", "8", "Portuguese", "9", "Russian", "10", "Chinese (traditional)", "11"), true, false));
            items.add(new PageModels.Setting("region", "Game region", Copy.get("region"), "3ds game region console region",
                    values.settingValue("region"), PageModels.choices("Default (Auto)", "default", "Japan", "0", "USA", "1", "Europe", "2", "Australia", "3", "China", "4", "Korea", "5", "Taiwan", "6"), true, false));
            items.add(new PageModels.Action("edit-console-name", "Console name", consoleNameHelp, "3ds console owner name system", true));
            items.add(new PageModels.Action("add-console-keys", "Console keys", values.consoleKeysStatus, "aes_keys.txt console keys cia encrypted games", true));
            sections.add(new PageModels.Section("system", "3DS system", "console", Copy.get("system.section_summary"), items));
        }

        { // section app
            List<PageModels.Item> items = new ArrayList<>();
            items.add(new PageModels.Action("check-app-update", "Check for update", Copy.get("app.check_update"), "update app apk github release download install self update", true));
            items.add(new PageModels.Action("theme", "Theme", themeHelp, "theme look classic orchard mist wallpaper contrast", true));
            items.add(new PageModels.Setting("library_view", "Home view", "Choose how games are arranged in the library.", "home view library layout grid row carousel cover",
                    values.homeView, homeViewChoices, true, false));
            items.add(new PageModels.Setting("haptics", "Haptics", Copy.get("haptics"), "haptics vibrate feel touch feedback",
                    !"false".equalsIgnoreCase(values.settingValue("haptics")) ? "true" : "false", PageModels.choices("On", "true", "Off", "false"), true, false));
            items.add(new PageModels.Setting("motion", "Motion", Copy.get("motion"), "motion animation reduced feel",
                    !"false".equalsIgnoreCase(values.settingValue("motion")) ? "true" : "false", PageModels.choices("On", "true", "Off", "false"), true, false));
            items.add(new PageModels.Setting("menu_tones", "In-game menu tones", Copy.get("menu_tones"), "in-game menu sounds tones focus choices",
                    "true".equalsIgnoreCase(values.settingValue("menu_tones")) ? "true" : "false", PageModels.choices("On", "true", "Off", "false"), true, false));
            items.add(new PageModels.Setting("popups_on", "Pop-ups", Copy.get("popups_on"), "popups toast notification message feel",
                    !"false".equalsIgnoreCase(values.settingValue("popups_on")) ? "true" : "false", PageModels.choices("On", "true", "Off", "false"), true, false));
            items.add(new PageModels.Setting("popups_place", "Pop-up place", Copy.get("popups_place"), "popup place edge corner top bottom",
                    (values.settingValue("popups_place").isEmpty() ? "Top center" : values.settingValue("popups_place")), PageModels.choices("Top center", "Top center", "Top left", "Top left", "Top right", "Top right", "Bottom left", "Bottom left", "Bottom center", "Bottom center", "Bottom right", "Bottom right"), popupsOn, false));
            items.add(new PageModels.Setting("popups_time", "Pop-up time", Copy.get("popups_time"), "popup time duration seconds",
                    (values.settingValue("popups_time").isEmpty() ? "3 seconds" : values.settingValue("popups_time")), PageModels.choices("2 seconds", "2 seconds", "3 seconds", "3 seconds", "5 seconds", "5 seconds", "8 seconds", "8 seconds"), popupsOn, false));
            items.add(new PageModels.Setting("popups_size", "Pop-up size", Copy.get("popups_size"), "popup size text large small",
                    (values.settingValue("popups_size").isEmpty() ? "Normal" : values.settingValue("popups_size")), PageModels.choices("Small", "Small", "Normal", "Normal", "Large", "Large"), popupsOn, false));
            items.add(new PageModels.Setting("popups_at_once", "Pop-ups at once", Copy.get("popups_at_once"), "popup queue at once how many",
                    (values.settingValue("popups_at_once").isEmpty() ? "Up to four" : values.settingValue("popups_at_once")), PageModels.choices("Up to four", "Up to four", "Up to two", "Up to two", "One at a time", "One at a time"), popupsOn, false));
            items.add(new PageModels.Setting("smooth_experience", "Smooth Experience", Copy.get("smooth_experience"), "smooth experience hide startup and graphics notices",
                    "true".equalsIgnoreCase(values.settingValue("smooth_experience")) ? "true" : "false", PageModels.choices("On", "true", "Off", "false"), true, false));
            if (smoothOn) {
                items.add(new PageModels.Setting("smooth_start_log", "Start screen", Copy.get("smooth_start_log"), "smooth experience startup log cover",
                        (values.settingValue("smooth_start_log").isEmpty() ? "true" : values.settingValue("smooth_start_log")), PageModels.choices("On", "true", "Off", "false"), true, false));
            }
            if (smoothOn) {
                items.add(new PageModels.Setting("smooth_warm", "Preparing graphics notice", Copy.get("smooth_warm"), "smooth experience shader preparation notice",
                        (values.settingValue("smooth_warm").isEmpty() ? "true" : values.settingValue("smooth_warm")), PageModels.choices("On", "true", "Off", "false"), true, false));
            }
            if (smoothOn) {
                items.add(new PageModels.Setting("smooth_skip", "Graphics driver notice", Copy.get("smooth_skip"), "smooth experience graphics driver warning",
                        (values.settingValue("smooth_skip").isEmpty() ? "true" : values.settingValue("smooth_skip")), PageModels.choices("On", "true", "Off", "false"), true, false));
            }
            sections.add(new PageModels.Section("app", "App", "settings", Copy.get("app.section_summary"), items));
        }

        { // section help
            List<PageModels.Item> items = new ArrayList<>();
            items.add(new PageModels.Info("help-shortcuts", "In-game shortcuts", Copy.get("help.shortcuts"), "shortcuts hotkeys pause r3 c-stick zl zr fn l2 l3 select start help"));
            items.add(new PageModels.Info("help-ready", "Ready vs build needed", Copy.get("help.ready"), "ready build needed packs originals free up space duplicate dump help"));
            items.add(new PageModels.Info("help-back", "Back and B", Copy.get("help.back"), "back button b navigate up quit help"));
            items.add(new PageModels.Action("save-report", "Save report", Copy.get("help.save_report"), "save report logs diagnostics choose location help", true));
            items.add(new PageModels.Action("share-report", "Share report", Copy.get("help.share_report"), "share report logs diagnostics android sheet help", true));
            sections.add(new PageModels.Section("help", "Help", "info", Copy.get("help.section_summary"), items));
        }

        { // section about
            List<PageModels.Item> items = new ArrayList<>();
            items.add(new PageModels.Info("about-app", aboutAppTitle, aboutAppBody, "about apricot native 3ds aot recompiler version fork"));
            items.add(new PageModels.Info("about-zakuro", aboutZakuroTitle, aboutZakuroBody, "about zakuro engine host fearkov version fork credits"));
            items.add(new PageModels.Info("about-recompiler", aboutRecompilerTitle, aboutRecompilerBody, "about 3dsrecomp recompiler aot fearkov version credits"));
            items.add(new PageModels.Info("about-base", aboutBaseTitle, aboutBaseBody, "about pocket native whovian64 original base credits"));
            items.add(new PageModels.Info("about-origins", "Fork origins", Copy.get("about.origins"), "about windroid genrogamer android port credits"));
            items.add(new PageModels.Info("about-ui", "Peanuts Native", Copy.get("about.ui"), "about peanuts native ui inspiration orchard mist credits"));
            items.add(new PageModels.Info("about-font", "Menu font", Copy.get("about.font"), "about font mplus ofl citra system archives credits"));
            items.add(new PageModels.Info("about-crates", "Rust crates", Copy.get("about.crates"), "about rust crates symphonia licenses third party credits"));
            items.add(new PageModels.Info("about-credits", "Full credits", Copy.get("about.credits"), "about credits contributors license"));
            items.add(new PageModels.Action("about-github", "Apricot Native on GitHub", Copy.get("about.github"), "about apricot native github source repository", true));
            sections.add(new PageModels.Section("about", "About", "apricot", Copy.get("about.section_summary"), items));
        }

        return Collections.unmodifiableList(sections);
    }
}
