package com.micheleyin.apricotnative;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable, Android-independent models shared by the launcher page components. */
final class PageModels {
    static final List<String> ROM_EXTENSIONS = Collections.unmodifiableList(
            Arrays.asList(".3ds", ".cci", ".cia", ".zcci", ".zcia"));

    /**
     * Keys under Settings › Advanced / per-game Advanced, matching
     * {@code frontend::game_settings::ADVANCED}.
     */
    static final List<String> ADVANCED_SETTING_KEYS = Collections.unmodifiableList(Arrays.asList(
            "skip_bottom", "skip_right_eye", "frame_skip", "shown_only", "fast", "quick_checks",
            "half_precision", "plain_math", "tile_copies", "gpu_clears", "gpu_arrays",
            "trust_meshes", "trust_textures", "small_cache", "cull", "gpu_drawing",
            "gpu_vertices", "gpu_transfers", "gpu_texture_copies", "in_place", "past_drawing",
            "etc1", "etc1a4", "generic_shaders", "generic_lighting", "draw_ranges", "gpu_thread",
            "realtime_gpu", "recompiled", "exact_events", "prewarm", "read_ahead",
            "background_shaders", "stand_ins", "separable_shaders", "new3ds", "third_core",
            "second_core"));

    abstract static class Item {
        final String id;
        final String title;
        String description;
        final String searchTerms;
        boolean enabled;

        Item(String id, String title, String description, String searchTerms, boolean enabled) {
            this.id = required(id, "id");
            this.title = required(title, "title");
            this.description = description == null ? "" : description;
            this.searchTerms = searchTerms == null ? "" : searchTerms;
            this.enabled = enabled;
        }
    }

    static final class Choice {
        final String label;
        final String value;

        Choice(String label, String value) {
            this.label = required(label, "choice label");
            this.value = required(value, "choice value");
        }
    }

    static final class Setting extends Item {
        /** Current selection; mutable so Settings can update a row without rebuilding. */
        String value;
        final List<Choice> choices;
        boolean followsDefault;

        Setting(String id, String title, String description, String searchTerms,
                String value, List<Choice> choices, boolean enabled, boolean followsDefault) {
            super(id, title, description, searchTerms, enabled);
            this.value = value == null ? "" : value;
            this.choices = immutable(choices);
            this.followsDefault = followsDefault;
            if (this.choices.isEmpty()) {
                throw new IllegalArgumentException("a setting needs at least one choice");
            }
        }
    }

    static final class Action extends Item {
        Action(String id, String title, String description, String searchTerms, boolean enabled) {
            super(id, title, description, searchTerms, enabled);
        }
    }

    static final class Info extends Item {
        Info(String id, String title, String description, String searchTerms) {
            super(id, title, description, searchTerms, true);
        }
    }

    static final class Section {
        final String id;
        final String title;
        /** Peanuts {@code pi_*} name for hub tiles and nav. */
        final String icon;
        /** Short line under the hub tile title. */
        final String summary;
        final List<Item> items;

        Section(String id, String title, List<Item> items) {
            this(id, title, "settings", "", items);
        }

        Section(String id, String title, String icon, String summary, List<Item> items) {
            this.id = required(id, "section id");
            this.title = required(title, "section title");
            this.icon = icon == null || icon.isEmpty() ? "settings" : icon;
            this.summary = summary == null ? "" : summary;
            this.items = immutable(items);
        }
    }

    static final class DeviceValues {
        final String orientation;
        final String aspect;
        final String resolution;
        final String smooth;
        final String screens;
        final String pausedMenuScreen;
        final String touchControls;
        final String storageSummary;
        final String storageUsageSummary;
        final String gameRootSummary;
        final String originalsSummary;
        final boolean secondDisplayAvailable;
        /** Peanuts Bottom screen: launcher companion on the second display (false leaves it to Android). */
        final boolean bottomScreen;
        /** Whether builds precache shaders before first play. */
        final boolean buildPrecache;
        /** Status line for aes_keys.txt (added / needed). */
        final String consoleKeysStatus;
        /** How many titles Remove from list has hidden (packs stay on disk). */
        final String hiddenGamesSummary;
        /** Current values keyed by the serialized fields in frontend::settings::Settings. */
        final Map<String, String> serializedSettings;
        /** System + installed custom Vulkan drivers (Turnip/Mesa zips). */
        final List<Choice> gpuDriverChoices;

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String gameRootSummary, boolean secondDisplayAvailable) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, "No game data measured yet", gameRootSummary, "",
                    secondDisplayAvailable, true, true, null, null, Collections.emptyMap(), null);
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String gameRootSummary, boolean secondDisplayAvailable,
                boolean bottomScreen) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, "No game data measured yet", gameRootSummary, "",
                    secondDisplayAvailable, bottomScreen, true, null, null, Collections.emptyMap(),
                    null);
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String storageUsageSummary, String gameRootSummary,
                boolean secondDisplayAvailable, Map<String, String> serializedSettings) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, storageUsageSummary, gameRootSummary, "",
                    secondDisplayAvailable, true, true, null, null, serializedSettings, null);
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String storageUsageSummary, String gameRootSummary,
                boolean secondDisplayAvailable, boolean bottomScreen,
                Map<String, String> serializedSettings) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, storageUsageSummary, gameRootSummary, "",
                    secondDisplayAvailable, bottomScreen, true, null, null, serializedSettings,
                    null);
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String storageUsageSummary, String gameRootSummary,
                String originalsSummary, boolean secondDisplayAvailable, boolean bottomScreen,
                Map<String, String> serializedSettings) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, storageUsageSummary, gameRootSummary, originalsSummary,
                    secondDisplayAvailable, bottomScreen, true, null, null, serializedSettings,
                    null);
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String storageUsageSummary, String gameRootSummary,
                String originalsSummary, boolean secondDisplayAvailable, boolean bottomScreen,
                boolean buildPrecache, String consoleKeysStatus,
                Map<String, String> serializedSettings) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, storageUsageSummary, gameRootSummary, originalsSummary,
                    secondDisplayAvailable, bottomScreen, buildPrecache, consoleKeysStatus, null,
                    serializedSettings, null);
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String storageUsageSummary, String gameRootSummary,
                String originalsSummary, boolean secondDisplayAvailable, boolean bottomScreen,
                boolean buildPrecache, String consoleKeysStatus, String hiddenGamesSummary,
                Map<String, String> serializedSettings) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, storageUsageSummary, gameRootSummary, originalsSummary,
                    secondDisplayAvailable, bottomScreen, buildPrecache, consoleKeysStatus,
                    hiddenGamesSummary, serializedSettings, null);
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String storageUsageSummary, String gameRootSummary,
                String originalsSummary, boolean secondDisplayAvailable, boolean bottomScreen,
                boolean buildPrecache, String consoleKeysStatus, String hiddenGamesSummary,
                Map<String, String> serializedSettings, List<Choice> gpuDriverChoices) {
            this.orientation = or(orientation, "auto");
            this.aspect = or(aspect, "Original");
            this.resolution = or(resolution, "1.0");
            this.smooth = or(smooth, "true");
            this.screens = or(screens, "both");
            this.pausedMenuScreen = or(pausedMenuScreen, "main");
            this.touchControls = or(touchControls, "true");
            this.storageSummary = or(storageSummary, "No packs folder chosen yet");
            this.storageUsageSummary = or(storageUsageSummary, "No game data measured yet");
            this.gameRootSummary = or(gameRootSummary,
                    "Choose a packs folder. Apricot Native lists settled games there without building.");
            this.originalsSummary = or(originalsSummary,
                    "Choose an originals folder for loose dumps, or leave it to match packs.");
            this.secondDisplayAvailable = secondDisplayAvailable;
            this.bottomScreen = bottomScreen;
            this.buildPrecache = buildPrecache;
            this.consoleKeysStatus = or(consoleKeysStatus,
                    "Console keys: none, needed for .cia files and encrypted games");
            this.hiddenGamesSummary = or(hiddenGamesSummary,
                    "No games are hidden from the list.");
            this.serializedSettings = Collections.unmodifiableMap(new LinkedHashMap<>(
                    serializedSettings == null ? Collections.emptyMap() : serializedSettings));
            List<Choice> drivers = gpuDriverChoices == null || gpuDriverChoices.isEmpty()
                    ? Collections.singletonList(new Choice(
                            "System (the phone's own driver)", "system"))
                    : gpuDriverChoices;
            this.gpuDriverChoices = Collections.unmodifiableList(new ArrayList<>(drivers));
        }

        String settingValue(String serializedKey) {
            return or(serializedSettings.get(serializedKey), "");
        }
    }

    private PageModels() {
    }

    /** Normalize touch_controls toml / prefs into Auto / true / false. */
    static String touchControlsValue(String raw) {
        if (raw == null || raw.isEmpty()) return "auto";
        String v = raw.replace("\"", "").trim();
        if ("auto".equalsIgnoreCase(v)) return "auto";
        if ("false".equalsIgnoreCase(v) || "off".equalsIgnoreCase(v)) return "false";
        if ("true".equalsIgnoreCase(v) || "on".equalsIgnoreCase(v)) return "true";
        return "auto";
    }

    /** The global settings shipped by Apricot Native, with current values supplied by the host. */
    static List<Section> deviceSettings(DeviceValues values) {
        return deviceSettings(values, BuildInfo.CARGO);
    }

    /**
     * @param appVersion Apricot Native version shown in About (usually the APK
     *                   {@code versionName}); Zakuro engine / recompiler lines
     *                   use {@link BuildInfo}.
     */
    static List<Section> deviceSettings(DeviceValues values, String appVersion) {
        String pocket = appVersion == null || appVersion.isEmpty() ? BuildInfo.CARGO : appVersion;
        List<Section> sections = new ArrayList<>();
        sections.add(section("library", "Library", "library",
                "Where packs live, rescan, and build",
                new Info("game-discovery", "Game packs", values.gameRootSummary,
                        "automatic discover scan packs title folders game.3ds"),
                new Action("rescan-games", "Rescan game packs",
                        "Scan the packs folder again. Games are listed without building.",
                        "rescan refresh discover packs game folders", true),
                new Action("free-up-space", "Free up space",
                        "Delete the original dump of a game that is already built. The pack stays; the game keeps playing.",
                        "free up space delete original dump rom 3ds cia storage", true),
                new Info("hidden-games-summary", "Hidden games", values.hiddenGamesSummary,
                        "hidden remove from list restore packs unhide show again"),
                new Action("manage-hidden-games", "Show hidden games",
                        "Titles removed from the list without deleting packs. Open to show one title or all again.",
                        "show hidden games restore unhide remove from list packs", true),
                setting("build_precache", "Precache shaders",
                        "Works out the shaders a game's 3D models need so the first start builds them ahead of time instead of while you play. That first start takes longer.",
                        values.buildPrecache ? "true" : "false",
                        choices("On", "true", "Off", "false"),
                        "precache shaders build first start", true)));
        sections.add(section("storage", "Storage", "storage",
                "Packs, originals, and space used",
                new Info("packs-summary", "Game packs", values.storageSummary,
                        "packs settled title folders game.3ds library"),
                new Info("originals-summary", "Original dumps", values.originalsSummary,
                        "loose originals dumps roms 3ds cia build queue"),
                new Info("storage-usage", "Storage used", values.storageUsageSummary,
                        "storage utilization total per game breakdown size"),
                new Action("choose-packs-folder", "Choose packs folder",
                        "Where Apricot Native stores built game packs (title folders with game.3ds) for the library.",
                        "packs folder settled games library game.3ds", true),
                new Action("choose-originals-folder", "Choose originals folder",
                        "Where your loose original dumps live (.3ds, .cia, …). Build reads them from here.",
                        "original dumps loose roms 3ds cia folder", true),
                new Action("show-storage-usage", "Storage breakdown",
                        "Show total storage use and a per-game breakdown.",
                        "storage utilization total per game breakdown", true)));

        List<Item> display = new ArrayList<>();
        display.add(setting("orientation", "Orientation",
                "How games are held. Auto turns with the device.", values.orientation,
                choices("Auto", "auto", "Landscape", "landscape", "Portrait", "portrait"),
                "device turns auto landscape portrait", true));
        display.add(setting("aspect", "Aspect ratio",
                "The screens' shape: as on the 3DS, scaled by whole pixels, the top one wider or narrower, or both stretched to fill.",
                values.aspect, choices("Original", "Original", "Integer scale", "Integer",
                        "4:3", "FourThree", "16:10", "SixteenTen", "16:9", "SixteenNine",
                        "Stretch", "Stretch"),
                "screen shape original integer 4:3 16:10 16:9 stretch", true));
        display.add(setting("resolution", "Resolution",
                "How sharp the 3D is drawn, times the 3DS's own. Higher takes more of the GPU.",
                values.resolution, choices("Native", "1.0", "1.25x", "1.25", "1.5x", "1.5",
                        "1.75x", "1.75", "2x", "2.0", "2.25x", "2.25", "2.5x", "2.5",
                        "2.75x", "2.75", "3x", "3.0", "3.25x", "3.25", "3.5x", "3.5"),
                "sharp 3d gpu native scale", true));
        display.add(setting("smooth", "Smooth scaling",
                "Blends the pixels as the screens are scaled to fit. Off is sharper, with uneven pixels.",
                values.smooth, choices("On", "true", "Off", "false"),
                "blends pixels sharp scaling", true));
        display.add(setting("bottom-screen", "Bottom screen",
                values.secondDisplayAvailable
                        ? (values.bottomScreen
                                ? "On: a second screen shows the library game you are on, with Play and its page. Tap Off to leave that screen to Android."
                                : "Off: a second screen shows Android's own launcher while you are here. Tap On to use it for Apricot Native.")
                        : "For handhelds with a second display. This one has one.",
                values.bottomScreen ? "true" : "false",
                choices("On", "true", "Off", "false"),
                "bottom screen second display launcher companion android",
                values.secondDisplayAvailable));
        display.add(setting("screens", "Secondary display",
                values.secondDisplayAvailable
                        ? "Azahar-style: Off keeps both 3DS screens on the main panel (layouts "
                                + "apply — docked monitor). Bottom or Top puts that screen on the "
                                + "companion display."
                        : "For handhelds with a second display. This one has one.",
                values.screens, choices("Off (both on main)", "off",
                        "Bottom screen", "bottom", "Top screen", "top"),
                "secondary display azahar companion bottom top docked monitor layout",
                values.secondDisplayAvailable));
        display.add(setting("paused-menu-screen", "Paused menu screen",
                values.secondDisplayAvailable
                        ? "Show the in-game menu over the bottom screen while paused. Both game screens stay in place; B, Back or Menu resumes the game."
                        : "Needs an active second display. Without one, the menu stays on the main screen.",
                values.pausedMenuScreen, choices("Main screen", "main",
                        "Bottom screen", "bottom"),
                "paused menu overlay second display bottom screen", values.secondDisplayAvailable));
        String screensIcon = values.secondDisplayAvailable ? "companion" : "screen-landscape";
        String screensSummary = values.secondDisplayAvailable
                ? "Both screens, orientation, and the companion"
                : "Orientation, shape, and sharpness";
        sections.add(new Section("display", "Screen & display", screensIcon, screensSummary, display));

        String gpuBackend = values.settingValue("gpu_backend");
        if (gpuBackend.isEmpty()) gpuBackend = "auto";
        String gpuDriver = values.settingValue("gpu_driver");
        if (gpuDriver.isEmpty()) gpuDriver = "system";
        boolean vulkanPicked = "vulkan".equalsIgnoreCase(gpuBackend);
        sections.add(section("performance", "Performance", "gauge",
                "GPU backend, frame cap, power, and meters",
                setting("gpu_backend", "GPU backend",
                        "How the 3D picture is drawn. Auto uses OpenGL ES on Android today. "
                                + "Vulkan is the upstream Zakuro path (zakuro-gpu-standard); "
                                + "pick it to prepare for that backend. OpenGL ES is the current "
                                + "Android renderer.",
                        gpuBackend,
                        choices("Auto", "auto", "OpenGL ES", "gles", "Vulkan", "vulkan"),
                        "gpu backend vulkan opengl gles renderer ash", true),
                setting("gpu_driver", "GPU driver",
                        vulkanPicked
                                ? "Vulkan driver games start with: the phone's own, or an installed "
                                        + "Turnip/Mesa zip. Applies at the next start once Vulkan "
                                        + "presentation is wired."
                                : "Custom drivers (Turnip/Mesa) apply when GPU backend is Vulkan. "
                                        + "OpenGL ES always uses the system GLES driver.",
                        gpuDriver, values.gpuDriverChoices,
                        "gpu driver turnip mesa vulkan system custom adrenotools", true),
                new Action("install-gpu-driver", "Install GPU driver…",
                        "Install a Vulkan driver zip (meta.json + libraryName .so), as Eden and "
                                + "other Android emulators use. Needed for Turnip and similar "
                                + "custom drivers when the backend is Vulkan.",
                        "install gpu driver zip turnip mesa meta.json", true),
                new Action("remove-gpu-driver", "Remove picked GPU driver",
                        "system".equals(gpuDriver)
                                ? "No custom driver is picked. Install one first, or pick System."
                                : "Deletes the app's copy of the picked custom driver. Games then "
                                        + "use the system Vulkan driver.",
                        "remove gpu driver uninstall turnip",
                        !"system".equals(gpuDriver)),
                setting("frame_cap", "Frame cap",
                        "The most pictures shown a second. Lower lasts longer and runs cooler.",
                        values.settingValue("frame_cap"),
                        choices("15 fps", "15", "20 fps", "20", "30 fps", "30",
                                "40 fps", "40", "45 fps", "45", "60 fps", "60"),
                        "frame rate pictures per second", true),
                setting("power", "Power",
                        "How fast the CPU and GPU run. Performance is fastest and warmest, Saver lasts longest.",
                        values.settingValue("power"),
                        choices("Saver", "Saver", "Balanced", "Balanced",
                                "Performance", "Performance"),
                        "cpu gpu speed saver balanced performance", true),
                setting("interpolate_to", "Frame interpolation",
                        "Fills in pictures halfway between a game's, up to 30 or 60 a second.",
                        values.settingValue("interpolate_to"),
                        choices("Off", "0", "Up to 30 fps", "30", "Up to 60 fps", "60"),
                        "frame interpolation fps", true),
                setting("show_performance", "Performance HUD",
                        "Live FPS, frame bars, 1% low, temp, battery and clock while playing.",
                        values.settingValue("show_performance"),
                        choices("Off", "false", "On", "true"),
                        "performance hud fps battery clock temperature", true),
                setting("show_building", "Shader popup",
                        "Top-left notice while new shaders build. Off hides it; they still build.",
                        values.settingValue("show_building"),
                        choices("Off", "false", "On", "true"), "shader building popup", true),
                setting("show_saving", "Saving popup",
                        "Top-right Saving notice so you keep power on until writes finish.",
                        values.settingValue("show_saving"),
                        choices("Off", "false", "On", "true"), "saving popup", true)));

        sections.add(advancedSection(values));

        sections.add(section("controls", "Controls", "controller",
                "C-stick / ZL / ZR, sticks, touch, and how to open pause",
                setting("touch_speed", "Touch cursor speed",
                        "Only when Right stick is Touch cursor: how fast that stick moves the cursor over the bottom screen.",
                        values.settingValue("touch_speed"),
                        choices("Slow", "Slow", "Normal", "Normal", "Fast", "Fast"),
                        "touch cursor speed right stick", true),
                setting("cursor", "Touch cursor",
                        "When the stick is in Touch cursor mode, whether that pointer is drawn on the bottom screen. Auto hides it on two screens until you move it.",
                        values.settingValue("cursor"),
                        choices("Auto", "Auto", "Shown", "Shown", "Hidden", "Hidden"),
                        "touch cursor visibility", true),
                setting("buttons", "A/B layout",
                        "Nintendo puts A on the right and B below; Xbox swaps those face labels for the same physical pads.",
                        values.settingValue("buttons"),
                        choices("Nintendo", "Nintendo", "Xbox", "Xbox"),
                        "a b button layout nintendo xbox", true),
                setting("left_stick", "Left stick",
                        "Usually the circle pad. Set to D-pad or Touch cursor on one-stick handhelds.",
                        values.settingValue("left_stick"),
                        choices("Circle pad", "CirclePad", "D-pad", "Dpad",
                                "Touch cursor", "Touch"),
                        "left stick circle pad dpad touch cursor", true),
                setting("dpad", "D-pad",
                        "Usually the D-pad. Can act as circle pad or touch cursor. In-game: FN+Select (or L3+Select) cycles this.",
                        values.settingValue("dpad"),
                        choices("D-pad", "Dpad", "Circle pad", "CirclePad",
                                "Touch cursor", "Touch"),
                        "dpad circle pad touch cursor select", true),
                setting("right_stick", "Right stick",
                        "Default C-stick (L2/R2 = ZL/ZR). Touch cursor for bottom-screen pointing; R3 toggles while playing.",
                        values.settingValue("right_stick"),
                        choices("C-stick + ZL/ZR", "CStick", "Touch cursor", "Cursor"),
                        "right stick c-stick zl zr touch cursor r3 new 3ds", true),
                setting("reverse_tilt_x", "Reverse tilt X",
                        "Touch-cursor mode: hold L2 + right stick to tilt. On reverses left/right. (C-stick mode: L2 is ZL.)",
                        values.settingValue("reverse_tilt_x"),
                        choices("Off", "false", "On", "true"), "reverse tilt horizontal l2", true),
                setting("reverse_tilt_y", "Reverse tilt Y",
                        "Touch-cursor mode: hold L2 + right stick to tilt. On reverses up/down.",
                        values.settingValue("reverse_tilt_y"),
                        choices("Off", "false", "On", "true"), "reverse tilt vertical l2", true),
                setting("touch-controls", "Touch controls",
                        "On-screen pad with C-stick, ZL and ZR. Auto hides while a gamepad is used. Edit from pause.",
                        touchControlsValue(values.touchControls),
                        choices("Auto", "auto", "On", "true", "Off", "false"),
                        "buttons circle pad c-stick zl zr gamepad auto", true),
                setting("panel-pad", "Controller: pause menu",
                        "How a gamepad opens pause: Back/Home, hold Select+Start, both, or neither.",
                        values.settingValue("panel_pad").isEmpty() ? "0" : values.settingValue("panel_pad"),
                        choices(
                                "Home / Back, or hold Select and Start", "0",
                                "Home / Back only", "1",
                                "Hold Select and Start only", "2",
                                "Off", "3"),
                        "controller pause menu home select start hold", true),
                new Action("quick-menu-button", "Quick menu button",
                        "Extra pad button that opens pause (handy on AYN Thor when Home/Back is awkward).",
                        "quick menu button controller thor pause", true)));
        sections.add(section("system", "3DS system", "console",
                "Console name and aes_keys for .cia",
                new Action("edit-console-name", "Console name",
                        values.settingValue("name").isEmpty()
                                ? "Set the name games see for this console."
                                : "Current name: " + values.settingValue("name"),
                        "3ds console owner name system", true),
                new Action("add-console-keys", "Console keys",
                        values.consoleKeysStatus,
                        "aes_keys.txt console keys cia encrypted games", true)));
        boolean hapticsOn = !"false".equalsIgnoreCase(values.settingValue("haptics"));
        boolean motionOn = !"false".equalsIgnoreCase(values.settingValue("motion"));
        sections.add(section("app", "App", "settings",
                "Updates, haptics, motion, and how the launcher feels",
                new Action("check-app-update", "Check for update",
                        "Look on GitHub for a newer Apricot Native APK and install it. Games and saves stay.",
                        "update app apk github release download install self update", true),
                setting("haptics", "Haptics",
                        "A light tap when you move or choose in the launcher.",
                        hapticsOn ? "true" : "false",
                        choices("On", "true", "Off", "false"),
                        "haptics vibrate feel touch feedback", true),
                setting("motion", "Motion",
                        "Soft motion when pages open and when focus moves.",
                        motionOn ? "true" : "false",
                        choices("On", "true", "Off", "false"),
                        "motion animation reduced feel", true)));
        sections.add(section("help", "Help", "info",
                "Shortcuts, Back behaviour, readiness, and logs",
                new Info("help-shortcuts", "In-game shortcuts",
                        "Open pause: Back / on-screen Menu, or hold Select+Start (see Controls › pause). "
                                + "R3: C-stick ↔ touch cursor (C-stick mode: L2=ZL, R2=ZR). "
                                + "FN+L1 (or L3+L1): swap screens. FN+R1 (or L3+R1): one big screen. "
                                + "FN+Select (or L3+Select): cycle D-pad job. "
                                + "In touch-cursor mode only: R2 touches, tap L2 swaps screens, hold L2+right stick tilts. "
                                + "Quit only from pause › Quit.",
                        "shortcuts hotkeys pause r3 c-stick zl zr fn l2 l3 select start help"),
                new Info("help-ready", "Ready vs build needed",
                        "Ready games already have a pack. Build needed is a loose dump or an unfinished title — once a dump is built into a pack, only the pack cover stays (the original dump is not listed again). Settings › Library › Free up space can delete the dump file to reclaim storage.",
                        "ready build needed packs originals free up space duplicate dump help"),
                new Info("help-back", "Back and B",
                        "Back or controller B pops one sheet or page. Leave a running game from the pause menu Quit row — Back alone does not quit the game.",
                        "back button b navigate up quit help"),
                new Action("copy-logs", "Copy game logs to Downloads",
                        "Copy the latest game logs and Android exit details.",
                        "copy game logs downloads diagnostics report help", true)));
        sections.add(section("about", "About", "apricot",
                "Versions, credits, and what this app is built on",
                new Info("about-app", "Apricot Native " + pocket,
                        "AOT 3DS recompiler for Android handhelds (fork line "
                                + BuildInfo.CARGO + ", based on Pocket Native "
                                + BuildInfo.POCKET_NATIVE_BASE
                                + "). Packs, originals, and keys stay on this device.",
                        "about apricot native 3ds aot recompiler version fork"),
                new Info("about-zakuro", "Zakuro host " + BuildInfo.ZAKURO_ENGINE,
                        "Runtime host in engine/ for AOT-recompiled titles (CPU helpers, GPU, services, filesystems). Fork of "
                                + BuildInfo.ZAKURO_UPSTREAM
                                + " by fearkov. Name this version when sharing packs or comparing builds.",
                        "about zakuro engine host fearkov version fork credits"),
                new Info("about-recompiler", "3dsrecomp " + BuildInfo.RECOMPILER,
                        "Ahead-of-time recompiler in recompiler/. Fork of "
                                + BuildInfo.RECOMPILER_UPSTREAM
                                + " by fearkov. Same workspace version as the Zakuro host crates in this tree.",
                        "about 3dsrecomp recompiler aot fearkov version credits"),
                new Info("about-base", "Pocket Native " + BuildInfo.POCKET_NATIVE_BASE,
                        "Original base: Pocket Native "
                                + BuildInfo.POCKET_NATIVE_BASE
                                + " by whovian64 — the 3DS Android AOT recompiler this Apricot fork grew from.",
                        "about pocket native whovian64 original base credits"),
                new Info("about-origins", "Fork origins",
                        "Started from WINDROID-EMU/3dsrecomp (genrogamer), which put Zakuro and 3dsrecomp together. Android port began with gopnikcosmoslav2077 (#8).",
                        "about windroid genrogamer android port credits"),
                new Info("about-ui", "Peanuts Native",
                        "UI inspiration: Peanuts Native — settings hub, game sheets, Free up space, and related launcher patterns. Apricot's Orchard Mist chrome adapts that feel.",
                        "about peanuts native ui inspiration orchard mist credits"),
                new Info("about-font", "Menu font",
                        "M PLUS Rounded 1c (SIL Open Font License). System font replacement for games from citra_system_archives / Azahar (Montserrat + GNU Unifont).",
                        "about font mplus ofl citra system archives credits"),
                new Info("about-crates", "Rust crates",
                        "About seventy crates.io dependencies (mostly MIT/Apache-2.0). AAC via Symphonia (MPL-2.0). Release builds ship THIRD_PARTY_LICENSES.txt.",
                        "about rust crates symphonia licenses third party credits"),
                new Info("about-credits", "Full credits",
                        "People and projects are listed in CREDITS.md in the Apricot Native repository and beside each build.",
                        "about credits contributors license")));
        return Collections.unmodifiableList(sections);
    }

    static List<Choice> choices(String... labelValuePairs) {
        if (labelValuePairs == null || labelValuePairs.length == 0
                || labelValuePairs.length % 2 != 0) {
            throw new IllegalArgumentException("choices must be label/value pairs");
        }
        List<Choice> result = new ArrayList<>();
        for (int i = 0; i < labelValuePairs.length; i += 2) {
            result.add(new Choice(labelValuePairs[i], labelValuePairs[i + 1]));
        }
        return Collections.unmodifiableList(result);
    }

    private static final Map<String, String> ADVANCED_LABELS = advancedLabels();
    private static final Map<String, String> ADVANCED_HELP = advancedHelp();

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

    private static Map<String, String> advancedHelp() {
        // Keep aligned with frontend menu::TOGGLES / game_settings::advanced_help.
        Map<String, String> help = new LinkedHashMap<>();
        help.put("skip_bottom",
                "Draws the bottom screen less often while it stands still. Try Off if it flickers or goes black.");
        help.put("skip_right_eye",
                "Skips the right-eye picture (2D never shows it). Try Off if the top screen flickers.");
        help.put("frame_skip",
                "Most frames left out in a row while behind. Off is smoother and slower.");
        help.put("shown_only",
                "Skips frames the frame cap never shows. Try Off if it stutters.");
        help.put("fast",
                "Master switch for the speed hacks below. Off first when a game looks wrong.");
        help.put("quick_checks",
                "Checks pictures at a few spots only. Try Off if old pictures linger after a scene change.");
        help.put("half_precision",
                "Faster GPU color math. Try Off for banding, wrong colors or speckles.");
        help.put("plain_math",
                "Faster shape math. Try Off if shapes stretch, vanish or turn black.");
        help.put("tile_copies",
                "Moves depth between buffers on the GPU. Try Off if shadows or outlines go wrong.");
        help.put("gpu_clears",
                "Clears whole buffers on the GPU. Try Off for leftover pictures or black screens.");
        help.put("gpu_arrays",
                "Keeps shapes in GPU memory. Try Off if shapes flicker or break apart.");
        help.put("trust_meshes",
                "Reuses shapes briefly without rereading. Try Off if menus flicker or lag.");
        help.put("trust_textures",
                "Reuses textures briefly without rereading. Try Off if a texture is late to change.");
        help.put("small_cache",
                "Keeps fewer textures to save memory. Try Off if busy scenes stutter.");
        help.put("cull",
                "Skips big off-screen shapes. Try Off if things pop in at the edges.");
        help.put("gpu_drawing",
                "GPU is for play. Software is far too slow — use it only to tell GPU glitches apart.");
        help.put("gpu_vertices",
                "Where shapes are shaded. Try CPU if shapes are wrong (slower).");
        help.put("gpu_transfers",
                "How pictures reach the screens. Try CPU for garbage or the wrong picture.");
        help.put("gpu_texture_copies",
                "Drawn pictures reused as textures. Try Memory if it freezes or reflections look wrong.");
        help.put("in_place",
                "Reads those pictures without copying. Try Off for upside-down or shifted effects.");
        help.put("past_drawing",
                "Fills a texture past its picture with the edge. Try Off for streaks or missing glow.");
        help.put("etc1",
                "Leaves compressed textures to the GPU. Try Off for blocky or wrong colors.");
        help.put("etc1a4",
                "Keeps see-through compressed textures compressed. Try Off if a title is slower than expected.");
        help.put("generic_shaders",
                "One program for every draw. Slower, but no new builds. Try On for hitches.");
        help.put("generic_lighting",
                "Same idea for lit draws only — very slow on weak GPUs. Try On only for light-change hitches.");
        help.put("draw_ranges",
                "Reads only the vertices a draw uses. Try Off if shapes are missing or broken.");
        help.put("gpu_thread",
                "Draws on its own core. Try Off for intermittent crashes or glitches (slower).");
        help.put("realtime_gpu",
                "Time continues while the GPU draws, as on console. Try On if timing runs too fast.");
        help.put("recompiled",
                "Recompiled is for play. Interpreter is far too slow — use it to isolate recompiler crashes.");
        help.put("exact_events",
                "Runs code up to each event's exact time. Try On for freezes or stuttery sound.");
        help.put("prewarm",
                "Builds this game's known shaders at start. Try Off if it will not start.");
        help.put("read_ahead",
                "Reads recently loaded ROM parts ahead. Try Off if loading stalls.");
        help.put("background_shaders",
                "Background builds shaders with a stand-in. Try When needed for brief glitches.");
        help.put("stand_ins",
                "Stand-in draws new things plainly while shaders build. Leave out keeps frames faster.");
        help.put("separable_shaders",
                "Builds shader stages separately. Try Off if graphics glitch after a change.");
        help.put("new3ds",
                "On by default: New 3DS memory and features for titles that have a New mode. Off if slower or wrong.");
        help.put("third_core",
                "On by default: third CPU core on its own thread. Helps on 6+ cores; try Off on 4-core devices.");
        help.put("second_core",
                "Second 3DS core on its own thread. Often even; try On for a slow title.");
        return Collections.unmodifiableMap(help);
    }

    private static String advancedHelpText(String key) {
        String specific = ADVANCED_HELP.get(key);
        if (specific != null) {
            return specific;
        }
        return "Default for every game with no Advanced override. Most need a restart.";
    }

    private static Section advancedSection(DeviceValues values) {
        boolean override = "true".equalsIgnoreCase(values.settingValue("advanced_override"));
        List<Item> items = new ArrayList<>();
        for (String key : ADVANCED_SETTING_KEYS) {
            String id = "advanced:" + key;
            String label = ADVANCED_LABELS.get(key);
            if (label == null) continue;
            String value = values.settingValue(id);
            List<Choice> choices;
            if ("frame_skip".equals(key)) {
                if (value.isEmpty()) value = "3";
                choices = choices("Off", "0", "Up to 1", "1", "Up to 2", "2", "Up to 3", "3");
            } else {
                if (value.isEmpty()) {
                    // Match Advanced::default — New 3DS mode / third core on.
                    value = ("new3ds".equals(key) || "third_core".equals(key)) ? "true" : "false";
                }
                choices = choices("Off", "false", "On", "true");
            }
            items.add(setting(id, label, advancedHelpText(key),
                    value, choices, "advanced " + key.replace('_', ' ') + " speed hack new 3ds", true));
        }
        items.add(new Action("advanced-reset", "Reset advanced defaults",
                override
                        ? "Clear the global advanced block so every game without its own "
                                + "override uses built-in (and title-profile) defaults again."
                        : "No global advanced override is set. Built-in defaults already apply "
                                + "unless a game overrides them.",
                "reset advanced defaults global speed hacks",
                override));
        return new Section("advanced", "Advanced", "settings",
                "Speed hacks for every game unless overridden", items);
    }

    private static Section section(String id, String title, Item... items) {
        return new Section(id, title, Arrays.asList(items));
    }

    private static Section section(String id, String title, String icon, String summary,
            Item... items) {
        return new Section(id, title, icon, summary, Arrays.asList(items));
    }

    private static Setting setting(String id, String title, String description, String value,
            List<Choice> choices, String terms, boolean enabled) {
        return new Setting(id, title, description, terms, value, choices, enabled, false);
    }

    private static <T> List<T> immutable(List<T> values) {
        return Collections.unmodifiableList(new ArrayList<>(values == null
                ? Collections.emptyList() : values));
    }

    private static String required(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " must not be empty");
        }
        return value;
    }

    private static String or(String value, String fallback) {
        return value == null || value.isEmpty() ? fallback : value;
    }
}
