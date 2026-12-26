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

    static final String ABOUT_OVERVIEW = "overview";
    static final String ABOUT_CREDITS = "credits";
    static final String ABOUT_LICENSES = "licenses";

    /** Which About tab shows this row. Unknown rows stay on Overview. */
    static String aboutTab(String itemId) {
        if (itemId == null) return ABOUT_OVERVIEW;
        switch (itemId) {
            case "about-origins":
            case "about-ui":
            case "about-font":
            case "about-credits":
                return ABOUT_CREDITS;
            case "about-crates":
                return ABOUT_LICENSES;
            default:
                return ABOUT_OVERVIEW;
        }
    }

    /**
     * Icon for the current value of a setting. Null keeps the row's usual icon.
     * Matched by setting id so a game's settings page follows the same values.
     */
    static String valueIcon(String sectionId, String settingId, String value) {
        if (settingId == null) return null;
        String current = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        switch (settingId) {
            case "orientation":
                if ("auto".equals(current)) return "screen-rotate";
                if ("landscape".equals(current)) return "screen-landscape";
                if ("portrait".equals(current)) return "display";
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
            case "aspect":
                return "aspect";
            case "layout":
                if ("swapped".equals(current)) return "swap-on";
                if ("bottom-only".equals(current) || "overlay".equals(current)) return "companion";
                if ("top-only".equals(current)) return "display";
                if ("side-by-side".equals(current) || "big-beside".equals(current)) {
                    return "screens-cover";
                }
                return "screens-android";
            case "widescreen":
                if ("off".equals(current)) return "close";
                if ("on".equals(current)) return "aspect";
                return "display";
            case "filter":
                return "off".equals(current) || current.isEmpty() ? "display" : "picture";
            case "resolution":
            case "advanced:dynamic_downscale":
                return "resolution";
            case "advanced:dynamic_resolution":
                return "true".equals(current) ? "dynamic" : "close";
            case "smooth":
                return "true".equals(current) ? "scale" : "clarity";
            case "renderer":
                return "vulkan".equals(current) ? "driver" : "gpu";
            case "gpu_driver":
                return "system".equals(current) || current.isEmpty() ? "gpu" : "driver";
            case "small_corner":
            case "small_size":
            case "small_solid":
                return "companion";
            case "frame_cap":
                return "gauge";
            case "fast_forward":
                return "fast-forward";
            case "power":
                if ("saver".equals(current)) return "battery";
                if ("performance".equals(current)) return "cpu";
                return "gauge";
            case "interpolate_to":
                return "0".equals(current) || "off".equals(current) ? "close" : "frame";
            case "show_performance":
                return onOff(current, "gauge");
            case "show_building":
                return onOff(current, "build");
            case "show_saving":
            case "save_states":
                return onOff(current, "saves");
            case "build_precache":
                return onOff(current, "build");
            case "buttons":
            case "left_stick":
            case "dpad":
            case "right_stick":
                return "controller";
            case "panel-pad":
                return "3".equals(current) ? "close" : "pause";
            case "fast_forward_shortcut":
                return "off".equals(current) ? "close" : "fast-forward";
            case "shortcut_menu":
            case "shortcut_quit":
            case "shortcut_swap":
            case "shortcut_one_screen":
            case "shortcut_dpad":
            case "shortcut_right_stick":
                return "shortcut";
            case "haptics":
                return "true".equals(current) ? "rumble" : "close";
            case "motion":
            case "motion_enabled":
                return "true".equals(current) ? "play" : "close";
            case "menu_tones":
                return onOff(current, "play");
            case "popups_on":
                return onOff(current, "info");
            case "smooth_experience":
            case "smooth_start_log":
            case "smooth_warm":
            case "smooth_skip":
                return onOff(current, "awake");
            case "library_view":
                if ("row".equals(current)) return "screen-landscape";
                if ("compact".equals(current)) return "list";
                if ("carousel".equals(current)) return "display";
                if ("covers".equals(current)) return "picture";
                return "library";
            case "language":
                return "language";
            case "region":
                return "console";
            case "local_wireless":
                return "true".equals(current) ? "link" : "close";
            case "room":
                return "off".equals(current) ? "close" : "users";
            case "amiibo_enabled":
                return onOff(current, "mii");
            case "camera_enabled":
                return onOff(current, "picture");
            default:
                break;
        }
        if ("true".equals(current)) return "check";
        if ("false".equals(current)) return "close";
        return null;
    }

    private static String onOff(String current, String onIcon) {
        if ("true".equals(current)) return onIcon;
        if ("false".equals(current)) return "close";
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
            "trust_meshes", "trust_textures", "small_cache", "cull", "unlock_frame_rate",
            "gpu_drawing", "gpu_vertices", "gpu_transfers", "gpu_texture_copies", "in_place",
            "past_drawing", "etc1", "etc1a4", "generic_shaders", "generic_lighting",
            "draw_ranges", "gpu_thread", "background_shaders", "stand_ins", "shared_shaders", "separable_shaders",
            "new3ds", "recompiled", "realtime_gpu", "third_core", "second_core",
            "exact_events", "prewarm", "read_ahead", "aa_cap", "dynamic_resolution",
            "dynamic_downscale"));

    /** Pocket Native Advanced pages, used as headings on the Android lists. */
    static String advancedGroup(String key) {
        if (key == null) return "Speed hacks";
        switch (key) {
            case "gpu_drawing":
            case "gpu_vertices":
            case "gpu_transfers":
            case "gpu_texture_copies":
            case "in_place":
            case "past_drawing":
            case "etc1":
            case "etc1a4":
            case "generic_shaders":
            case "generic_lighting":
            case "draw_ranges":
            case "gpu_thread":
            case "background_shaders":
            case "stand_ins":
            case "shared_shaders":
            case "separable_shaders":
            case "new3ds":
            case "aa_cap":
            case "dynamic_resolution":
            case "dynamic_downscale":
                return "Graphics";
            case "recompiled":
            case "realtime_gpu":
            case "third_core":
            case "second_core":
                return "CPU";
            case "exact_events":
            case "prewarm":
            case "read_ahead":
                return "Loading";
            default:
                return "Speed hacks";
        }
    }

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

    /**
     * A group heading belongs once, above the first row of that group.
     * Later rows in the same group must not repeat the label.
     */
    static boolean needsGroupHeading(List<Item> items, String headingId) {
        if (items == null || headingId == null || headingId.isEmpty()) return false;
        for (int i = items.size() - 1; i >= 0; i--) {
            Item item = items.get(i);
            if (item instanceof Subsection) return !headingId.equals(item.id);
        }
        return true;
    }

    static final class Section {
        final String id;
        final String title;
        /** Peanuts {@code pi_*} name for hub tiles and nav. */
        final String icon;
        /** Short line under the hub tile title. */
        final String summary;
        final List<Item> items;
        /** Inline lists can keep a section without drawing its heading. */
        final boolean showTitle;

        Section(String id, String title, List<Item> items) {
            this(id, title, "settings", "", items, true);
        }

        Section(String id, String title, List<Item> items, boolean showTitle) {
            this(id, title, "settings", "", items, showTitle);
        }

        Section(String id, String title, String icon, String summary, List<Item> items) {
            this(id, title, icon, summary, items, true);
        }

        Section(String id, String title, String icon, String summary, List<Item> items,
                boolean showTitle) {
            this.id = required(id, "section id");
            this.title = required(title, "section title");
            this.icon = icon == null || icon.isEmpty() ? "settings" : icon;
            this.summary = summary == null ? "" : summary;
            this.items = immutable(items);
            this.showTitle = showTitle;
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
     */
    static List<Section> deviceSettings(DeviceValues values, String appVersion) {
        String pocket = appVersion == null || appVersion.isEmpty() ? BuildInfo.CARGO : appVersion;
        List<Section> sections = new ArrayList<>();
        List<Item> library = new ArrayList<>();
        library.add(new Subsection("library-list", "Library",
                "Discover, manage, and prepare your game library.",
                "library games rescan hidden precache"));
        library.add(new Action("rescan-games", "Rescan game packs",
                Copy.get("library.rescan"),
                "rescan refresh discover packs game folders", true));
        library.add(new Action("free-up-space", "Free up space",
                Copy.get("library.free_up_space"),
                "free up space delete original dump rom 3ds cia storage", true));
        library.add(new Info("hidden-games-summary", "Hidden games", values.hiddenGamesSummary,
                "hidden remove from list restore packs unhide show again"));
        library.add(new Action("manage-hidden-games", "Show hidden games",
                Copy.get("library.manage_hidden"),
                "show hidden games restore unhide remove from list packs", true));
        library.add(setting("build_precache", "Precache shaders",
                Copy.get("library.build_precache"),
                values.buildPrecache ? "true" : "false",
                choices("On", "true", "Off", "false"),
                "precache shaders build first start", true));
        library.add(new Subsection("storage-list", "Storage",
                "Choose folders and see how much space game data uses.",
                "storage folders packs originals space"));
        library.add(new Info("packs-summary", "Game packs", values.storageSummary,
                "packs settled title folders game.3ds library"));
        library.add(new Info("originals-summary", "Original dumps", values.originalsSummary,
                "loose originals dumps roms 3ds cia build queue"));
        library.add(new Info("storage-usage", "Storage used", values.storageUsageSummary,
                "storage utilization total per game breakdown size"));
        library.add(new Action("choose-packs-folder", "Choose packs folder",
                Copy.get("storage.choose_packs"),
                "packs folder settled games library game.3ds", true));
        library.add(new Action("choose-originals-folder", "Choose originals folder",
                Copy.get("storage.choose_originals"),
                "original dumps loose roms 3ds cia folder", true));
        library.add(new Action("show-storage-usage", "Storage breakdown",
                Copy.get("storage.breakdown"),
                "storage utilization total per game breakdown", true));
        sections.add(new Section("library", "Library & storage", "library",
                "Manage your library, folders, and storage.", library));

        List<Item> display = new ArrayList<>();
        display.add(new Subsection("display-screen", "Screen",
                "Orientation, aspect, layout, widescreen, and the picture filter.",
                "screen orientation aspect layout widescreen filter"));
        display.add(shared("orientation", "Orientation", values.orientation,
                choices("Auto", "auto", "Landscape", "landscape", "Portrait", "portrait"),
                "device turns auto landscape portrait", true));
        display.add(shared("aspect", "Aspect ratio", values.aspect,
                choices("Original", "Original", "Integer scale", "Integer",
                        "4:3", "FourThree", "16:10", "SixteenTen", "16:9", "SixteenNine",
                        "Stretch", "Stretch"),
                "screen shape original integer 4:3 16:10 16:9 stretch", true));
        display.add(shared("layout", "Screen layout",
                layoutChoice(values.settingValue("layout"), values.settingValue("swapped")),
                layoutChoices(),
                "screen layout overlay hybrid custom big top swapped", true));
        String widescreen = or(values.settingValue("widescreen"), "Auto");
        display.add(shared("widescreen", "Widescreen", widescreen,
                choices("Auto", "Auto", "On", "On", "Off", "Off"),
                "widescreen 16:9 thor auto 5:3", true));
        String filter = values.settingValue("filter");
        if (filter.isEmpty()) filter = "off";
        display.add(shared("filter", "Filter", filter,
                filterChoices(values.settingValue("filter_choices")),
                "filter lcd grid scanlines import", true));
        display.add(new Action("import-filters", "Import filters",
                "Copy shader filters into the app. They appear in this list.",
                "import filters shader glsl slang", true));
        display.add(new Subsection("display-overlay", "Overlay",
                "Where the small screen sits, and how large and solid it is.",
                "overlay corner size opacity small screen"));
        display.add(shared("small_corner", "Overlay corner",
                or(values.settingValue("small_corner"), "BottomRight"),
                choices("Top right", "TopRight", "Top left", "TopLeft",
                        "Bottom right", "BottomRight", "Bottom left", "BottomLeft"),
                "overlay corner small screen", true));
        display.add(shared("small_size", "Overlay size",
                or(values.settingValue("small_size"), "35"),
                choices("25%", "25", "35%", "35", "50%", "50", "75%", "75"),
                "overlay size small screen", true));
        display.add(shared("small_solid", "Overlay opacity",
                or(values.settingValue("small_solid"), "75"),
                choices("25%", "25", "50%", "50", "75%", "75", "100%", "100"),
                "overlay opacity solid small screen", true));
        display.add(new Subsection("display-scaling", "Scaling",
                "Render resolution, adaptive resolution, and smooth filtering.",
                "resolution adaptive dynamic downscale smooth scaling"));
        display.add(shared("resolution", "Resolution", values.resolution,
                resolutionChoices(),
                "sharp 3d gpu native scale", true));
        String adaptive = or(values.settingValue("advanced:dynamic_resolution"), "true");
        boolean adaptiveOn = "true".equalsIgnoreCase(adaptive);
        display.add(setting("advanced:dynamic_resolution", "Adaptive resolution",
                Copy.advanced("dynamic_resolution"), adaptive,
                choices("Off", "false", "On", "true"),
                "adaptive dynamic resolution downscale gpu", true));
        display.add(setting("advanced:dynamic_downscale", "Downscale",
                Copy.advanced("dynamic_downscale"),
                or(values.settingValue("advanced:dynamic_downscale"), "50"),
                downscaleChoices(),
                "adaptive dynamic resolution downscale percent", adaptiveOn));
        display.add(shared("smooth", "Smooth scaling", values.smooth,
                choices("On", "true", "Off", "false"),
                "blends pixels sharp scaling", true));
        display.add(new Subsection("display-api", "Graphics API",
                "OpenGL ES or Vulkan, and the driver Vulkan draws with.",
                "graphics api renderer vulkan gpu driver"));
        String renderer = or(values.settingValue("renderer"), "gles");
        String rendererHelp = Copy.get("renderer");
        String crash = values.settingValue("renderer_note");
        if (!crash.isEmpty()) rendererHelp = crash;
        display.add(setting("renderer", "Graphics API", rendererHelp, renderer,
                choices("OpenGL ES", "gles", "Vulkan", "vulkan"),
                "graphics api renderer vulkan opengl gles driver", true));
        List<Choice> driverChoices = driverChoices(values.settingValue("gpu_drivers"));
        String driver = or(values.settingValue("gpu_driver"), "system");
        display.add(shared("gpu_driver", "GPU driver", driver, driverChoices,
                "gpu driver vulkan turnip system custom", "vulkan".equals(renderer)));
        display.add(new Action("import-gpu-driver", "Import GPU driver",
                Copy.get("import-gpu-driver"),
                "import gpu driver vulkan zip library", true));
        display.add(new Action("remove-gpu-driver", "Remove added GPU driver",
                Copy.get("remove-gpu-driver"),
                "remove delete gpu driver vulkan",
                driverChoices.size() > 1));
        display.add(new Subsection("display-second", "Second screen",
                "The companion screen, secondary display, and paused menu.",
                "bottom screen secondary display paused menu"));
        String bottomHelp = !values.secondDisplayAvailable
                ? Copy.get("bottom-screen.unavailable")
                : (values.bottomScreen
                        ? Copy.get("bottom-screen.on")
                        : Copy.get("bottom-screen.off"));
        display.add(setting("bottom-screen", "Bottom screen", bottomHelp,
                values.bottomScreen ? "true" : "false",
                choices("On", "true", "Off", "false"),
                "bottom screen second display launcher companion android",
                values.secondDisplayAvailable));
        display.add(setting("screens", "Secondary display",
                values.secondDisplayAvailable
                        ? Copy.get("screens")
                        : Copy.get("screens.unavailable"),
                values.screens, choices("Off (both on main)", "off",
                        "Bottom screen", "bottom", "Top screen", "top"),
                "secondary display azahar companion bottom top docked monitor layout",
                values.secondDisplayAvailable));
        display.add(setting("paused-menu-screen", "Paused menu screen",
                values.secondDisplayAvailable
                        ? Copy.get("paused-menu-screen")
                        : Copy.get("paused-menu-screen.unavailable"),
                values.pausedMenuScreen, choices("Main screen", "main",
                        "Bottom screen", "bottom"),
                "paused menu overlay second display bottom screen", values.secondDisplayAvailable));
        String screensIcon = values.secondDisplayAvailable ? "companion" : "screen-landscape";
        String screensSummary = values.secondDisplayAvailable
                ? Copy.get("display.section_summary.dual")
                : Copy.get("display.section_summary.single");
        sections.add(new Section("display", "Screen & display", screensIcon, screensSummary, display));

        sections.add(section("performance", "Performance", "gauge",
                Copy.get("performance.section_summary"),
                shared("frame_cap", "Frame cap", values.settingValue("frame_cap"),
                        frameCapChoices(),
                        "frame rate pictures per second", true),
                shared("fast_forward", "Fast forward",
                        or(values.settingValue("fast_forward"), "2"),
                        choices("2×", "2", "3×", "3", "4×", "4", "Unlimited", "1000"),
                        "fast forward speed", true),
                shared("power", "Power", values.settingValue("power"),
                        choices("Saver", "Saver", "Balanced", "Balanced",
                                "Performance", "Performance"),
                        "cpu gpu speed saver balanced performance", true),
                shared("interpolate_to", "Frame interpolation",
                        values.settingValue("interpolate_to"),
                        choices("Off", "0", "Up to 30 fps", "30", "Up to 60 fps", "60"),
                        "frame interpolation fps", true),
                shared("show_performance", "Performance HUD",
                        values.settingValue("show_performance"),
                        choices("Off", "false", "On", "true"),
                        "performance hud fps battery clock temperature", true),
                shared("show_building", "Shader popup",
                        values.settingValue("show_building"),
                        choices("Off", "false", "On", "true"), "shader building popup", true),
                shared("show_saving", "Saving popup",
                        values.settingValue("show_saving"),
                        choices("Off", "false", "On", "true"), "saving popup", true),
                shared("save_states", "Save states",
                        or(values.settingValue("save_states"), "false"),
                        choices("Off", "false", "On", "true"),
                        "save states experimental slot", true)));

        sections.add(advancedSection(values));

        List<Item> controls = new ArrayList<>();
        controls.add(new Action("controller-setup", "Controllers",
                "Per-controller button setup, stick calibration, button mappings, and input testing.",
                "controller gamepad setup test input mapping buttons sticks calibration rumble",
                true));
        controls.add(new Action("touch-controls", "Touch controls",
                "On-screen controls, touch cursor speed, and cursor visibility.",
                "touch controls circle pad cursor speed visibility", true));

        controls.add(new Subsection("controller-mapping", "Default controller mapping",
                "Face-button layout and stick routing used unless a game overrides them.",
                "controller mapping gamepad buttons layout sticks defaults"));
        controls.add(shared("buttons", "Default face-button layout", values.settingValue("buttons"),
                        choices("Nintendo", "Nintendo", "Xbox", "Xbox"),
                        "a b button layout nintendo xbox default", true));
        controls.add(shared("left_stick", "Left stick", values.settingValue("left_stick"),
                        choices("Circle pad", "CirclePad", "D-pad", "Dpad",
                                "Touch cursor", "Touch"),
                        "left stick circle pad dpad touch cursor", true));
        controls.add(shared("dpad", "D-pad", values.settingValue("dpad"),
                        choices("D-pad", "Dpad", "Circle pad", "CirclePad",
                                "Touch cursor", "Touch"),
                        "dpad circle pad touch cursor select", true));
        controls.add(shared("right_stick", "Right stick", values.settingValue("right_stick"),
                        choices("C-stick + ZL/ZR", "CStick", "Touch cursor", "Cursor"),
                        "right stick c-stick zl zr touch cursor r3 new 3ds", true));

        controls.add(new Subsection("input", "Input",
                "Device sensors and tilt behavior.",
                "input sensors camera microphone motion gyro tilt"));
        controls.add(shared("reverse_tilt_x", "Reverse tilt X",
                        values.settingValue("reverse_tilt_x"),
                        choices("Off", "false", "On", "true"), "reverse tilt horizontal l2", true));
        controls.add(shared("reverse_tilt_y", "Reverse tilt Y",
                        values.settingValue("reverse_tilt_y"),
                        choices("Off", "false", "On", "true"), "reverse tilt vertical l2", true));
        controls.add(shared("camera_enabled", "Camera input",
                        values.settingValue("camera_enabled"),
                        choices("On", "true", "Off", "false"),
                        "Allow games to use the camera when requested. Android permission is still required; changes apply when a game next starts.",
                        true));
        controls.add(shared("microphone_enabled", "Microphone input",
                        values.settingValue("microphone_enabled"),
                        choices("On", "true", "Off", "false"),
                        "Allow games to use the microphone when requested. Android permission is still required; changes apply when a game next starts.",
                        true));
        controls.add(shared("motion_enabled", "Motion sensors",
                        values.settingValue("motion_enabled"),
                        choices("On", "true", "Off", "false"),
                        "Allow games to use the device accelerometer and gyroscope.",
                        true));
        controls.add(shared("gyro_sensitivity", "Gyroscope sensitivity",
                        values.settingValue("gyro_sensitivity"),
                        choices("0.5x", "50", "0.75x", "75", "1.0x", "100",
                                "1.25x", "125", "1.5x", "150", "2.0x", "200"),
                        "Scale gyroscope rotation input. Games can override this value.",
                        true));

        controls.add(new Subsection("in-game", "In game",
                "Controller shortcuts for the in-game menu.",
                "controller pause menu quick menu"));
        controls.add(shared("panel-pad", "Controller: pause menu",
                        values.settingValue("panel_pad").isEmpty() ? "0" : values.settingValue("panel_pad"),
                        choices(
                                "Home / Back, or hold Select and Start", "0",
                                "Home / Back only", "1",
                                "Hold Select and Start only", "2",
                                "Off", "3"),
                        "controller pause menu home select start hold", true));
        controls.add(new Action("quick-menu-button", "Quick menu button",
                        Copy.get("quick-menu-button"),
                        "quick menu button controller thor pause", true));
        controls.add(shared("fast_forward_shortcut", "Fast forward shortcut",
                        or(values.settingValue("fast_forward_shortcut"), "off"),
                        choices("Off", "off", "FN+R2", "FN+R2", "Select+R2", "Select+R2"),
                        "fast forward shortcut combo", true));
        controls.add(shared("shortcut_menu", "Menu shortcut",
                        or(values.settingValue("shortcut_menu"), "L3+R2"),
                        choices("L3+R2", "L3+R2", "FN+R2", "FN+R2", "Select+R2", "Select+R2"),
                        "menu shortcut combo", true));
        controls.add(shared("shortcut_quit", "Quit shortcut",
                        or(values.settingValue("shortcut_quit"), "FN+Start"),
                        choices("FN+Start", "FN+Start", "L3+Start", "L3+Start", "Select+Start", "Select+Start"),
                        "quit shortcut combo", true));
        controls.add(shared("shortcut_swap", "Swap screens shortcut",
                        or(values.settingValue("shortcut_swap"), "FN+L1"),
                        choices("FN+L1", "FN+L1", "L3+L1", "L3+L1", "FN+L2", "FN+L2"),
                        "swap screens shortcut combo", true));
        controls.add(shared("shortcut_one_screen", "One big screen shortcut",
                        or(values.settingValue("shortcut_one_screen"), "FN+R1"),
                        choices("FN+R1", "FN+R1", "L3+R1", "L3+R1"),
                        "one big screen shortcut combo", true));
        controls.add(shared("shortcut_dpad", "D-pad mode shortcut",
                        or(values.settingValue("shortcut_dpad"), "FN+Select"),
                        choices("FN+Select", "FN+Select", "L3+Select", "L3+Select"),
                        "dpad shortcut combo", true));
        controls.add(shared("shortcut_right_stick", "Right stick shortcut",
                        or(values.settingValue("shortcut_right_stick"), "R3"),
                        choices("R3", "R3", "FN+R3", "FN+R3"),
                        "right stick shortcut combo", true));
        sections.add(new Section("controls", "Controls", "controller",
                Copy.get("controls.section_summary"), controls));
        sections.add(section("amiibo", "NFC & Amiibo", "game",
                "Choose whether games can use Amiibo tags.",
                shared("amiibo_enabled", "Amiibo support",
                        values.settingValue("amiibo_enabled"),
                        choices("Off", "false", "On", "true"),
                        "Allow games to use catalog Amiibo, simulated .bin files, or physical NFC tags. Changes apply when a game next starts.",
                        true),
                new Info("amiibo-sources", "Tag sources",
                        "Choose a compatible Amiibo from the offline catalog, load a .bin file, or use physical NFC from the in-game pause menu.",
                        "amiibo catalog virtual simulated file bin physical real tag nfc pause menu"),
                new Info("amiibo-compatibility", "Keyless support",
                        "Apricot reads public Amiibo identity data only; games that require encrypted tag data may not work correctly.",
                        "amiibo keys encrypted identity compatibility keyless")));
        List<Item> system = new ArrayList<>();
        system.add(shared("language", "Game language", values.settingValue("language"),
                choices("Default (English)", "default",
                        "Japanese", "0", "English", "1", "French", "2",
                        "German", "3", "Italian", "4", "Spanish", "5",
                        "Chinese (simplified)", "6", "Korean", "7",
                        "Dutch", "8", "Portuguese", "9", "Russian", "10",
                        "Chinese (traditional)", "11"),
                "3ds game language console language", true));
        system.add(shared("region", "Game region", values.settingValue("region"),
                choices("Default (Auto)", "default", "Japan", "0", "USA", "1",
                        "Europe", "2", "Australia", "3", "China", "4",
                        "Korea", "5", "Taiwan", "6"),
                "3ds game region console region", true));
        system.add(new Action("edit-console-name", "Console name",
                values.settingValue("name").isEmpty()
                        ? Copy.get("name.empty")
                        : "Current name: " + values.settingValue("name"),
                "3ds console owner name system", true));
        system.add(new Action("edit-play-coins", "Play Coins",
                PlayCoins.description(PlayCoins.parse(values.settingValue("play_coins"))),
                "play coins gamecoin 3ds system", true));
        system.add(new Action("add-console-keys", "Console keys",
                values.consoleKeysStatus,
                "aes_keys.txt console keys cia encrypted games", true));
        system.add(new Subsection("system-multiplayer", "Multiplayer",
                "Local wireless, Azahar rooms, and saved players.",
                "multiplayer local wireless room players"));
        String wireless = or(values.settingValue("local_wireless"), "false");
        system.add(shared("local_wireless", "Local wireless",
                "true".equalsIgnoreCase(wireless) ? "true" : "false",
                choices("Off", "false", "On", "true"),
                "local wireless multiplayer nearby play on off", true));
        String peers = values.settingValue("wireless_peers");
        system.add(new Action("edit-wireless-peers", "Addresses broadcasts miss",
                peers.isEmpty() ? "None" : peers,
                "wireless peers addresses broadcasts multiplayer", true));
        system.add(new Action("edit-wireless-port", "Local play port",
                or(values.settingValue("wireless_port"), "24880"),
                "wireless port local play multiplayer", true));
        String room = or(values.settingValue("room"), "off");
        system.add(shared("room", "Azahar room", room,
                choices("Off", "off", "Join", "join", "Host", "host"),
                "azahar room host join multiplayer", true));
        String roomAddress = values.settingValue("room_address");
        system.add(new Action("edit-room-address", "Room address",
                roomAddress.isEmpty() ? "None" : roomAddress,
                "azahar room address multiplayer", true));
        system.add(new Action("edit-room-password", "Room password",
                "true".equalsIgnoreCase(values.settingValue("room_password")) ? "Set" : "None",
                "azahar room password multiplayer", true));
        system.add(new Action("manage-favorite-players", "Favorite players",
                or(values.settingValue("favorites_summary"), "No favorite players."),
                "favorite players multiplayer", true));
        system.add(new Action("manage-blocked-players", "Blocked players",
                or(values.settingValue("blocked_summary"), "No blocked players."),
                "blocked players multiplayer", true));
        sections.add(new Section("system", "3DS system", "console",
                Copy.get("system.section_summary"), system));
        boolean hapticsOn = !"false".equalsIgnoreCase(values.settingValue("haptics"));
        boolean motionOn = !"false".equalsIgnoreCase(values.settingValue("motion"));
        boolean menuTones = "true".equalsIgnoreCase(values.settingValue("menu_tones"));
        String themeKey = ThemeIds.known(values.settingValue("launcher_theme"));
        boolean popupsOn = !"false".equalsIgnoreCase(values.settingValue("popups_on"));
        String popupsPlace = or(values.settingValue("popups_place"), PopupQueue.PLACES[0]);
        String popupsTime = or(values.settingValue("popups_time"), PopupQueue.TIMES[1]);
        String popupsSize = or(values.settingValue("popups_size"), PopupQueue.SIZES[1]);
        String popupsAtOnce = or(values.settingValue("popups_at_once"), PopupQueue.AT_ONCE[0]);
        List<Item> app = new ArrayList<>();
        app.add(new Action("check-app-update", "Check for update",
                Copy.get("app.check_update"),
                "update app apk github release download install self update", true));
        app.add(new Action("theme", "Theme",
                ThemeIds.name(themeKey) + " · " + Copy.get("app.theme"),
                "theme look classic orchard mist wallpaper contrast", true));
        List<Choice> homeViews = new ArrayList<>();
        for (int i = 0; i < HomeViews.COUNT; i++) {
            homeViews.add(new Choice(HomeViews.label(i), HomeViews.key(i)));
        }
        app.add(setting("library_view", "Home view",
                "Choose how games are arranged in the library.",
                values.homeView, homeViews, "home view library layout grid row carousel cover",
                true));
        app.add(shared("haptics", "Haptics", hapticsOn ? "true" : "false",
                choices("On", "true", "Off", "false"),
                "haptics vibrate feel touch feedback", true));
        app.add(shared("motion", "Motion", motionOn ? "true" : "false",
                choices("On", "true", "Off", "false"),
                "motion animation reduced feel", true));
        app.add(shared("menu_tones", "In-game menu tones",
                menuTones ? "true" : "false", choices("On", "true", "Off", "false"),
                "in-game menu sounds tones focus choices", true));
        app.add(shared("popups_on", "Pop-ups", popupsOn ? "true" : "false",
                choices("On", "true", "Off", "false"),
                "popups toast notification message feel", true));
        app.add(shared("popups_place", "Pop-up place", popupsPlace,
                choices(
                        PopupQueue.PLACES[0], PopupQueue.PLACES[0],
                        PopupQueue.PLACES[1], PopupQueue.PLACES[1],
                        PopupQueue.PLACES[2], PopupQueue.PLACES[2],
                        PopupQueue.PLACES[3], PopupQueue.PLACES[3],
                        PopupQueue.PLACES[4], PopupQueue.PLACES[4],
                        PopupQueue.PLACES[5], PopupQueue.PLACES[5]),
                "popup place edge corner top bottom", popupsOn));
        app.add(shared("popups_time", "Pop-up time", popupsTime,
                choices(
                        PopupQueue.TIMES[0], PopupQueue.TIMES[0],
                        PopupQueue.TIMES[1], PopupQueue.TIMES[1],
                        PopupQueue.TIMES[2], PopupQueue.TIMES[2],
                        PopupQueue.TIMES[3], PopupQueue.TIMES[3]),
                "popup time duration seconds", popupsOn));
        app.add(shared("popups_size", "Pop-up size", popupsSize,
                choices(
                        PopupQueue.SIZES[0], PopupQueue.SIZES[0],
                        PopupQueue.SIZES[1], PopupQueue.SIZES[1],
                        PopupQueue.SIZES[2], PopupQueue.SIZES[2]),
                "popup size text large small", popupsOn));
        app.add(shared("popups_at_once", "Pop-ups at once", popupsAtOnce,
                choices(
                        PopupQueue.AT_ONCE[0], PopupQueue.AT_ONCE[0],
                        PopupQueue.AT_ONCE[1], PopupQueue.AT_ONCE[1],
                        PopupQueue.AT_ONCE[2], PopupQueue.AT_ONCE[2]),
                "popup queue at once how many", popupsOn));
        String smoothExperience = values.settingValue("smooth_experience");
        boolean smoothOn = "true".equalsIgnoreCase(smoothExperience);
        app.add(shared("smooth_experience", "Smooth Experience",
                smoothOn ? "true" : "false", choices("On", "true", "Off", "false"),
                "smooth experience hide startup and graphics notices", true));
        if (smoothOn) {
            app.add(shared("smooth_start_log", "Start screen",
                    defaultOn(values.settingValue("smooth_start_log")),
                    choices("On", "true", "Off", "false"),
                    "smooth experience startup log cover", true));
            app.add(shared("smooth_warm", "Preparing graphics notice",
                    defaultOn(values.settingValue("smooth_warm")),
                    choices("On", "true", "Off", "false"),
                    "smooth experience shader preparation notice", true));
            app.add(shared("smooth_skip", "Graphics driver notice",
                    defaultOn(values.settingValue("smooth_skip")),
                    choices("On", "true", "Off", "false"),
                    "smooth experience graphics driver warning", true));
        }
        sections.add(new Section("app", "App", "settings",
                Copy.get("app.section_summary"), app));
        sections.add(section("help", "Help", "info",
                Copy.get("help.section_summary"),
                new Info("help-shortcuts", "In-game shortcuts",
                        Copy.get("help.shortcuts"),
                        "shortcuts hotkeys pause r3 c-stick zl zr fn l2 l3 select start help"),
                new Info("help-ready", "Ready vs build needed",
                        Copy.get("help.ready"),
                        "ready build needed packs originals free up space duplicate dump help"),
                new Info("help-back", "Back and B",
                        Copy.get("help.back"),
                        "back button b navigate up quit help"),
                new Action("save-report", "Save report",
                        Copy.get("help.save_report"),
                        "save report logs diagnostics choose location help", true),
                new Action("share-report", "Share report",
                        Copy.get("help.share_report"),
                        "share report logs diagnostics android sheet help", true)));
        sections.add(section("about", "About", "apricot",
                Copy.get("about.section_summary"),
                new Info("about-app", "Apricot Native " + pocket,
                        Copy.get("about.app") + " Fork line " + BuildInfo.CARGO
                                + ", based on Pocket Native " + BuildInfo.POCKET_NATIVE_BASE + ".",
                        "about apricot native 3ds aot recompiler version fork"),
                new Info("about-zakuro", "Zakuro host " + BuildInfo.ZAKURO_ENGINE,
                        Copy.get("about.zakuro") + " Upstream: " + BuildInfo.ZAKURO_UPSTREAM + ".",
                        "about zakuro engine host fearkov version fork credits"),
                new Info("about-recompiler", "3dsrecomp " + BuildInfo.RECOMPILER,
                        Copy.get("about.recompiler") + " Upstream: "
                                + BuildInfo.RECOMPILER_UPSTREAM + ".",
                        "about 3dsrecomp recompiler aot fearkov version credits"),
                new Info("about-base", "Pocket Native " + BuildInfo.POCKET_NATIVE_BASE,
                        Copy.get("about.base") + " Base line " + BuildInfo.POCKET_NATIVE_BASE + ".",
                        "about pocket native whovian64 original base credits"),
                new Info("about-origins", "Fork origins",
                        Copy.get("about.origins"),
                        "about windroid genrogamer android port credits"),
                new Info("about-ui", "Peanuts Native",
                        Copy.get("about.ui"),
                        "about peanuts native ui inspiration orchard mist credits"),
                new Info("about-font", "Menu font",
                        Copy.get("about.font"),
                        "about font mplus ofl citra system archives credits"),
                new Info("about-crates", "Rust crates",
                        Copy.get("about.crates"),
                        "about rust crates symphonia licenses third party credits"),
                new Info("about-credits", "Full credits",
                        Copy.get("about.credits"),
                        "about credits contributors license"),
                new Action("about-github", "Apricot Native on GitHub",
                        Copy.get("about.github"),
                        "about apricot native github source repository", true)));
        return Collections.unmodifiableList(sections);
    }

    static List<Choice> layoutChoices() {
        return choices(
                "Big top", "big-top",
                "Swapped", "swapped",
                "Top only", "top-only",
                "Bottom only", "bottom-only",
                "Side by side", "side-by-side",
                "Big top, small beside", "big-beside",
                "Original size", "original",
                "Overlay", "overlay",
                "Hybrid", "hybrid",
                "Custom (experimental)", "custom");
    }

    static String layoutChoice(String layout, String swapped) {
        boolean swap = "true".equalsIgnoreCase(swapped);
        if ("BigTop".equals(layout) || layout == null || layout.isEmpty()) {
            return swap ? "swapped" : "big-top";
        }
        if ("TopOnly".equals(layout)) return swap ? "bottom-only" : "top-only";
        if ("SideBySide".equals(layout)) return "side-by-side";
        if ("BigBeside".equals(layout)) return "big-beside";
        if ("Original".equals(layout)) return "original";
        if ("Overlay".equals(layout)) return "overlay";
        if ("Hybrid".equals(layout)) return "hybrid";
        if ("Custom".equals(layout)) return "custom";
        return "big-top";
    }

    static List<Choice> downscaleChoices() {
        List<Choice> choices = new ArrayList<>();
        for (int percent : DownscaleScale.steps()) {
            choices.add(new Choice(DownscaleScale.label(percent), DownscaleScale.value(percent)));
        }
        return Collections.unmodifiableList(choices);
    }

    static List<Choice> resolutionChoices() {
        List<Choice> choices = new ArrayList<>();
        for (float scale : ResolutionScale.steps()) {
            choices.add(new Choice(ResolutionScale.label(scale), ResolutionScale.value(scale)));
        }
        return Collections.unmodifiableList(choices);
    }

    static float resolutionMax() {
        long kib = memTotalKib();
        if (kib >= 6_815_744L) return 10.0f;
        if (kib >= 3_145_728L) return 6.0f;
        return 4.0f;
    }

    static long memTotalKib() {
        try {
            java.nio.file.Path path = java.nio.file.Paths.get("/proc/meminfo");
            for (String line : java.nio.file.Files.readAllLines(path)) {
                if (!line.startsWith("MemTotal:")) continue;
                String[] parts = line.substring("MemTotal:".length()).trim().split("\\s+");
                return Long.parseLong(parts[0]);
            }
        } catch (Exception ignored) {
        }
        return 0L;
    }

    static List<Choice> frameCapChoices() {
        return choices(
                "15 fps", "15", "20 fps", "20", "30 fps", "30",
                "40 fps", "40", "45 fps", "45", "60 fps", "60",
                "90 fps", "90", "120 fps", "120", "Unlimited", "1000");
    }

    /** Driver rows packed as name, tab, label, one driver a line. */
    static List<Choice> filterChoices(String packed) {
        List<Choice> choices = new ArrayList<>();
        if (packed == null || packed.isEmpty()) {
            choices.add(new Choice("Off", "off"));
            choices.add(new Choice("LCD grid", "LCD grid"));
            choices.add(new Choice("Scanlines", "Scanlines"));
            return Collections.unmodifiableList(choices);
        }
        for (String line : packed.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            choices.add(new Choice(line.substring(0, tab), line.substring(tab + 1)));
        }
        if (choices.isEmpty()) choices.add(new Choice("Off", "off"));
        return Collections.unmodifiableList(choices);
    }

    static List<Choice> driverChoices(String packed) {
        List<Choice> choices = new ArrayList<>();
        choices.add(new Choice("System", "system"));
        if (packed == null || packed.isEmpty()) return Collections.unmodifiableList(choices);
        for (String line : packed.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            String name = line.substring(0, tab);
            if ("system".equals(name)) continue;
            choices.add(new Choice(line.substring(tab + 1), name));
        }
        return Collections.unmodifiableList(choices);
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
        labels.put("shared_shaders", "Shared shaders");
        labels.put("separable_shaders", "Separable shaders");
        labels.put("new3ds", "New 3DS mode");
        labels.put("third_core", "New 3DS third core");
        labels.put("second_core", "3DS second core");
        labels.put("unlock_frame_rate", "Unlock frame rate");
        labels.put("aa_cap", "Cap AA upscaling");
        labels.put("dynamic_resolution", "Adaptive resolution");
        labels.put("dynamic_downscale", "Downscale");
        return Collections.unmodifiableMap(labels);
    }

    private static Section advancedSection(DeviceValues values) {
        boolean override = "true".equalsIgnoreCase(values.settingValue("advanced_override"));
        List<Item> items = new ArrayList<>();
        String group = "";
        for (String key : ADVANCED_SETTING_KEYS) {
            String next = advancedGroup(key);
            if (!next.equals(group)) {
                group = next;
                items.add(new Subsection("advanced-" + group.toLowerCase(Locale.ROOT).replace(' ', '-'),
                        group, group + " options for every game.", "advanced " + group));
            }
            String id = "advanced:" + key;
            String label = ADVANCED_LABELS.get(key);
            if (label == null) continue;
            String value = values.settingValue(id);
            List<Choice> choices;
            boolean enabled = true;
            if ("frame_skip".equals(key)) {
                if (value.isEmpty()) value = "3";
                choices = choices("Off", "0", "Up to 1", "1", "Up to 2", "2", "Up to 3", "3");
            } else if ("dynamic_downscale".equals(key)) {
                if (value.isEmpty()) value = "50";
                choices = downscaleChoices();
                enabled = "true".equalsIgnoreCase(or(values.settingValue("advanced:dynamic_resolution"), "true"));
            } else {
                if (value.isEmpty()) {
                    // Match Advanced::default — New 3DS mode, third core, and adaptive resolution on.
                    value = ("new3ds".equals(key) || "third_core".equals(key)
                            || "dynamic_resolution".equals(key)) ? "true" : "false";
                }
                choices = choices("Off", "false", "On", "true");
            }
            String terms = "advanced " + key.replace('_', ' ') + " speed hack new 3ds";
            if (key.contains("dynamic")) terms += " adaptive resolution downscale";
            items.add(setting(id, label, Copy.advanced(key), value, choices, terms, enabled));
        }
        items.add(new Subsection("advanced-defaults", "Defaults",
                "Clear Advanced overrides so every game follows these choices.",
                "reset advanced defaults"));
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
