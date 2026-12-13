package com.micheleyin.apricotnative;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Immutable, Android-independent models shared by the launcher page components. */
final class PageModels {
    static final List<String> ROM_EXTENSIONS = Collections.unmodifiableList(
            Arrays.asList(".3ds", ".cci", ".cia", ".zcci", ".zcia"));

    /** Value-dependent Peanuts icons for global settings with a clear state mapping. */
    static String valueIcon(String sectionId, String settingId, String value) {
        if (!"display".equals(sectionId) || settingId == null) return null;
        String current = value == null ? "" : value.toLowerCase(Locale.ROOT);
        switch (settingId) {
            case "orientation":
                if ("auto".equals(current)) return "screen-rotate";
                if ("landscape".equals(current)) return "screen-landscape";
                break;
            case "bottom-screen":
                if ("true".equals(current)) return "companion";
                if ("false".equals(current)) return "screens-android";
                break;
            case "screens":
                if ("off".equals(current)) return "screens-android";
                if ("bottom".equals(current) || "top".equals(current)) return "companion";
                break;
            case "paused-menu-screen":
                if ("main".equals(current)) return "screens-android";
                if ("bottom".equals(current)) return "companion";
                break;
            default:
                break;
        }
        return null;
    }

    static String itemIcon(String sectionId, String itemId) {
        String key = (sectionId + "/" + itemId).toLowerCase(Locale.ROOT);
        switch (key) {
            case "library/rescan-games": return "search";
            case "library/free-up-space": return "trash";
            case "library/hidden-games-summary": return "labels";
            case "library/manage-hidden-games": return "list";
            case "library/build_precache": return "build";
            case "library/packs-summary": return "pack-in";
            case "library/originals-summary": return "cartridge";
            case "library/storage-usage": return "storage";
            case "library/choose-packs-folder": return "folder";
            case "library/choose-originals-folder": return "external";
            case "library/show-storage-usage": return "pie";
            case "performance/frame_cap": return "gauge";
            case "performance/power": return "cpu";
            case "performance/interpolate_to": return "frame";
            case "performance/show_performance": return "list";
            case "performance/show_building": return "build";
            case "performance/show_saving": return "saves";
            case "help/help-shortcuts": return "shortcut";
            case "help/help-ready": return "check";
            case "help/help-back": return "undo";
            case "help/save-report": return "save_up";
            case "help/share-report": return "share";
            case "about/about-app": return "apricot";
            case "about/about-zakuro": return "pipeline";
            case "about/about-recompiler": return "build";
            case "about/about-base": return "history";
            case "about/about-origins": return "link";
            case "about/about-ui": return "contrast";
            case "about/about-font": return "language";
            case "about/about-crates": return "layers";
            case "about/about-credits": return "users";
            case "about/about-github": return "external";
            default: break;
        }
        if (key.contains("haptic")) return "controller";
        if (key.contains("theme") || key.contains("look")) return "contrast";
        if (key.contains("motion")) return "play";
        if (key.contains("storage") || key.contains("folder") || key.contains("files")
                || key.contains("packs") || key.contains("originals")) return "folder";
        if (key.contains("build") || key.contains("shader") || key.contains("precache")) {
            return "build";
        }
        if (key.contains("bottom-screen") || key.contains("companion")) return "companion";
        if (key.contains("display") || key.contains("screen") || key.contains("layout")
                || key.contains("orientation") || key.contains("aspect")
                || key.contains("resolution") || key.contains("smooth")) {
            return "display";
        }
        if (key.contains("control") || key.contains("input") || key.contains("touch")
                || key.contains("stick") || key.contains("dpad") || key.contains("buttons")
                || key.contains("tilt") || key.contains("cursor")) {
            return "controller";
        }
        if (key.contains("save")) return "saves";
        if (key.contains("performance") || key.contains("frame") || key.contains("speed")
                || key.contains("power") || key.contains("fps") || key.contains("interpolat")
                || key.contains("clock") || key.contains("building") || key.contains("saving")) {
            return "gauge";
        }
        if (key.contains("update") || key.contains("download")) return "download";
        if (key.contains("help") || key.contains("about") || key.contains("log")
                || key.contains("diagnos")) {
            return "info";
        }
        if (key.contains("key") || key.contains("aes")) return "key";
        if (key.contains("system") || key.contains("3ds") || key.contains("console")
                || key.contains("name")) {
            return "console";
        }
        if (key.contains("library") || key.contains("game") || key.contains("rescan")) {
            return "library";
        }
        if (key.contains("advanced") || key.contains("settings")) return "settings";
        if ("library".equals(sectionId)) return "library";
        if ("storage".equals(sectionId)) return "storage";
        if ("display".equals(sectionId)) return "display";
        if ("performance".equals(sectionId)) return "gauge";
        if ("advanced".equals(sectionId)) return "settings";
        if ("controls".equals(sectionId)) return "controller";
        if ("controller-mapping".equals(sectionId)) return "controller";
        if ("app".equals(sectionId)) return "settings";
        if ("system".equals(sectionId)) return "console";
        if ("diagnostics".equals(sectionId)) return "info";
        return "settings";
    }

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

    static final class ProfileOptionDefault {
        final String id;
        final String gameTitle;
        final String label;
        final String description;
        final String value;
        final List<Choice> choices;
        final boolean followsDefault;

        ProfileOptionDefault(String id, String gameTitle, String label, String description,
                String value, List<Choice> choices, boolean followsDefault) {
            this.id = required(id, "id");
            this.gameTitle = gameTitle == null ? "" : gameTitle;
            this.label = required(label, "label");
            this.description = description == null ? "" : description;
            this.value = value == null ? "" : value;
            this.choices = immutable(choices);
            this.followsDefault = followsDefault;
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

    static final class Subsection extends Item {
        Subsection(String id, String title, String description, String searchTerms) {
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
        final String homeView;
        final List<ProfileOptionDefault> profileOptions;
        boolean vulkanAvailable;
        String gpuDriver = "system";
        List<Choice> gpuDriverChoices = Collections.emptyList();

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String gameRootSummary, boolean secondDisplayAvailable) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, "No game data measured yet", gameRootSummary, "",
                    secondDisplayAvailable, true, true, null, null, Collections.emptyMap());
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String gameRootSummary, boolean secondDisplayAvailable,
                boolean bottomScreen) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, "No game data measured yet", gameRootSummary, "",
                    secondDisplayAvailable, bottomScreen, true, null, null, Collections.emptyMap());
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String storageUsageSummary, String gameRootSummary,
                boolean secondDisplayAvailable, Map<String, String> serializedSettings) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, storageUsageSummary, gameRootSummary, "",
                    secondDisplayAvailable, true, true, null, null, serializedSettings);
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String storageUsageSummary, String gameRootSummary,
                boolean secondDisplayAvailable, boolean bottomScreen,
                Map<String, String> serializedSettings) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, storageUsageSummary, gameRootSummary, "",
                    secondDisplayAvailable, bottomScreen, true, null, null, serializedSettings);
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String storageUsageSummary, String gameRootSummary,
                String originalsSummary, boolean secondDisplayAvailable, boolean bottomScreen,
                Map<String, String> serializedSettings) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen, touchControls,
                    storageSummary, storageUsageSummary, gameRootSummary, originalsSummary,
                    secondDisplayAvailable, bottomScreen, true, null, null, serializedSettings);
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
                    serializedSettings);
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
                    hiddenGamesSummary, serializedSettings, HomeViews.KEYS[HomeViews.GRID]);
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String storageUsageSummary, String gameRootSummary,
                String originalsSummary, boolean secondDisplayAvailable, boolean bottomScreen,
                boolean buildPrecache, String consoleKeysStatus, String hiddenGamesSummary,
                Map<String, String> serializedSettings, String homeView) {
            this(orientation, aspect, resolution, smooth, screens, pausedMenuScreen,
                    touchControls, storageSummary, storageUsageSummary, gameRootSummary,
                    originalsSummary, secondDisplayAvailable, bottomScreen, buildPrecache,
                    consoleKeysStatus, hiddenGamesSummary, serializedSettings, homeView,
                    Collections.emptyList());
        }

        DeviceValues(String orientation, String aspect, String resolution, String smooth,
                String screens, String pausedMenuScreen, String touchControls,
                String storageSummary, String storageUsageSummary, String gameRootSummary,
                String originalsSummary, boolean secondDisplayAvailable, boolean bottomScreen,
                boolean buildPrecache, String consoleKeysStatus, String hiddenGamesSummary,
                Map<String, String> serializedSettings, String homeView,
                List<ProfileOptionDefault> profileOptions) {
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
            this.homeView = HomeViews.key(HomeViews.fromKey(homeView));
            this.profileOptions = immutable(profileOptions);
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
     *
     * <p>Row catalog is generated from {@code shared/ui/settings.json} via
     * {@link DeviceSettingsCatalog} ({@code python3 tools/regen_settings_catalog.py}).
     */
    static List<Section> deviceSettings(DeviceValues values, String appVersion) {
        return DeviceSettingsCatalog.bind(values, appVersion);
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

    static int selectedChoiceIndex(List<Choice> choices, String value, boolean followsDefault) {
        if (followsDefault) {
            for (int i = 0; i < choices.size(); i++) {
                if ("default".equals(choices.get(i).value)) return i;
            }
        }
        for (int i = 0; i < choices.size(); i++) {
            if (choices.get(i).value.equals(value)) return i;
        }
        return -1;
    }

    static String onOffLabel(String value) {
        if ("true".equals(value)) return "On";
        if ("false".equals(value)) return "Off";
        return value;
    }

    static String settingValueLabel(String value, List<Choice> choices,
            boolean followsDefault) {
        String label = value == null || value.isEmpty() ? "Not set" : value;
        boolean selectedDefault = false;
        if (choices != null) {
            for (Choice choice : choices) {
                if (choice.value.equals(value)) {
                    label = choice.label;
                    selectedDefault = "default".equals(choice.value);
                    break;
                }
            }
        }
        label = onOffLabel(label);
        return followsDefault && !selectedDefault && !label.startsWith("Default")
                ? "Default · " + label : label;
    }

    static boolean isBooleanToggle(List<Choice> choices) {
        if (choices == null || choices.size() != 2) return false;
        boolean on = false;
        boolean off = false;
        for (Choice choice : choices) {
            on |= "true".equals(choice.value);
            off |= "false".equals(choice.value);
        }
        return on && off;
    }

    private static final Map<String, String> ADVANCED_LABELS = advancedLabels();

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
            items.add(setting(id, label, Copy.advanced(key),
                    value, choices, "advanced " + key.replace('_', ' ') + " speed hack new 3ds", true));
        }
        items.add(new Action("advanced-reset", "Reset advanced defaults",
                override ? Copy.get("advanced.reset.on") : Copy.get("advanced.reset.off"),
                "reset advanced defaults global speed hacks",
                override));
        return new Section("advanced", "Advanced", "settings",
                Copy.get("advanced.section_summary"), items);
    }

    private static Section section(String id, String title, Item... items) {
        return new Section(id, title, Arrays.asList(items));
    }

    private static Section section(String id, String title, String icon, String summary,
            Item... items) {
        return new Section(id, title, icon, summary, Arrays.asList(items));
    }

    /** Shared Settings / in-game blurb from {@link Copy}. */
    private static Setting shared(String id, String title, String value,
            List<Choice> choices, String terms, boolean enabled) {
        return setting(id, title, Copy.get(id), value, choices, terms, enabled);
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

    private static String defaultOn(String value) {
        return value == null || value.isEmpty() ? "true" : value;
    }
}
