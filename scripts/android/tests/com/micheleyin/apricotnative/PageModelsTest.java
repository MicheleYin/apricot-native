package com.micheleyin.apricotnative;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** JDK-only checks for the settings catalog used by Android page components. */
public final class PageModelsTest {
    public static void main(String[] args) {
        check("On".equals(PageModels.onOffLabel("true"))
                        && "Off".equals(PageModels.onOffLabel("false"))
                        && "Auto".equals(PageModels.onOffLabel("Auto")),
                "boolean display fallbacks use On/Off without changing other values");
        List<PageModels.Choice> inheritedBooleanChoices = PageModels.choices(
                "Default (global)", "default", "Off", "false", "On", "true");
        check(PageModels.selectedChoiceIndex(inheritedBooleanChoices, "true", true) == 0,
                "inherited boolean settings select Default instead of the effective value");
        check(PageModels.selectedChoiceIndex(inheritedBooleanChoices, "false", false) == 1,
                "game overrides select their explicit boolean value");
        check(PageModels.isBooleanToggle(PageModels.choices(
                        "On", "true", "Off", "false")),
                "binary true/false settings use a toggle");
        check(!PageModels.isBooleanToggle(PageModels.choices(
                        "Auto", "auto", "On", "true", "Off", "false")),
                "Auto remains a selectable option instead of becoming a binary toggle");
        check(new PageModels.Section("picture", "Picture", java.util.Collections.emptyList()).showTitle,
                "section headings show by default");
        check(!new PageModels.Section("picture", "Picture", java.util.Collections.emptyList(), false)
                        .showTitle,
                "a section can keep its rows without drawing the heading");
        check("Default · On".equals(PageModels.settingValueLabel(
                        "true", inheritedBooleanChoices, true)),
                "inherited boolean rows show the effective value in list and focus labels");
        check("Auto".equals(PageModels.settingValueLabel("auto",
                        PageModels.choices("Auto", "auto", "On", "true", "Off", "false"), false)),
                "multi-choice Auto values keep their readable label");
        check("Default (global)".equals(PageModels.settingValueLabel(
                        "default", inheritedBooleanChoices, true)),
                "inherited default selection does not duplicate its Default label");
        check("Default (C-stick)".equals(PageModels.settingValueLabel(
                        "Default (C-stick)",
                        PageModels.choices("Default", "default",
                                "C-stick + ZL/ZR", "CStick", "Touch cursor", "Cursor"), true)),
                "effective inherited labels that already say Default are not prefixed twice");
        Map<String, String> serializedSettings = new LinkedHashMap<>();
        serializedSettings.put("frame_cap", "60");
        serializedSettings.put("power", "Performance");
        serializedSettings.put("interpolate_to", "0");
        serializedSettings.put("show_fps", "false");
        serializedSettings.put("show_performance", "true");
        serializedSettings.put("show_clock", "true");
        serializedSettings.put("show_building", "true");
        serializedSettings.put("show_saving", "false");
        serializedSettings.put("touch_speed", "Normal");
        serializedSettings.put("cursor", "Auto");
        serializedSettings.put("buttons", "Nintendo");
        serializedSettings.put("left_stick", "CirclePad");
        serializedSettings.put("dpad", "Dpad");
        serializedSettings.put("right_stick", "CStick");
        serializedSettings.put("reverse_tilt_x", "false");
        serializedSettings.put("reverse_tilt_y", "true");
        serializedSettings.put("camera_enabled", "true");
        serializedSettings.put("microphone_enabled", "false");
        serializedSettings.put("motion_enabled", "true");
        serializedSettings.put("gyro_sensitivity", "150");
        serializedSettings.put("name", "Player");
        serializedSettings.put("advanced_override", "true");
        serializedSettings.put("advanced:frame_skip", "2");
        serializedSettings.put("advanced:skip_bottom", "true");
        serializedSettings.put("advanced:fast", "false");
        serializedSettings.put("language", "default");
        serializedSettings.put("region", "default");
        serializedSettings.put("button:A", "default");
        List<PageModels.Section> sections = PageModels.deviceSettings(new PageModels.DeviceValues(
                "portrait", "SixteenNine", "2.5", "false", "bottom", "bottom",
                "false", "/storage/games", "Total  ·  1.2 GB\n00040000  ·  800 MB",
                "Selected game folder", false, serializedSettings));
        PageModels.ProfileOptionDefault titleDefault = new PageModels.ProfileOptionDefault(
                "profile_option:0004000001234567:test_option", "Example game", "Test option",
                "General default for this title profile option.", "default",
                PageModels.choices("Default (On)", "default", "Off", "false", "On", "true"),
                true);
        List<PageModels.Section> profileDefaultSections = PageModels.deviceSettings(
                new PageModels.DeviceValues(
                        "auto", "Original", "1.0", "true", "bottom", "main", "auto",
                        "No packs folder", "No game data measured yet", "Packs folder",
                        "Originals folder", false, true, true, "No console keys",
                        "No games hidden", new LinkedHashMap<>(), "grid",
                        Arrays.asList(titleDefault)));
        check(!sectionIds(profileDefaultSections).contains("game-defaults"),
                "title profile defaults are omitted from the device Settings sections");

        check(sectionIds(sections).equals(Arrays.asList(
                "library", "display", "performance", "advanced", "controls",
                "amiibo", "system", "app", "help", "about")),
                "global settings hub includes Advanced, App, Help, and About");
        check(item(sections, "library", "library-list") instanceof PageModels.Subsection
                        && item(sections, "library", "storage-list") instanceof PageModels.Subsection,
                "Library and storage are subsections in one settings group");
        check(itemIds(sections, "advanced").containsAll(Arrays.asList(
                "advanced-speed-hacks", "advanced:frame_skip", "advanced:skip_bottom",
                "advanced:fast", "advanced-graphics", "advanced:gpu_drawing",
                "advanced-cpu", "advanced:recompiled", "advanced-loading",
                "advanced:read_ahead", "advanced-defaults", "advanced-reset")),
                "Advanced groups speed hacks, graphics, CPU, and loading");
        check(itemIds(sections, "display").containsAll(Arrays.asList(
                "display-screen", "orientation", "display-overlay", "small_corner",
                "display-scaling", "resolution", "advanced:dynamic_resolution",
                "advanced:dynamic_downscale", "display-api", "renderer",
                "display-second", "screens")),
                "Screen and display splits into Screen, Overlay, Scaling, Graphics API, and Second screen");
        setting(sections, "display", "advanced:dynamic_resolution", "true", "false", "true");
        check(itemIds(sections, "advanced").contains("advanced:dynamic_downscale"),
                "Advanced graphics includes the adaptive downscale slider");
        setting(sections, "advanced", "advanced:frame_skip", "2", "0", "1", "2", "3");
        setting(sections, "advanced", "advanced:skip_bottom", "true", "false", "true");
        setting(sections, "advanced", "advanced:fast", "false", "false", "true");
        check(item(sections, "advanced", "advanced:skip_bottom").description.toLowerCase()
                        .contains("flicker"),
                "Advanced Bottom screen skipping has a concrete help blurb");
        check(item(sections, "advanced", "advanced:fast").description.toLowerCase()
                        .contains("speed hack"),
                "Advanced Speed hacks help names the master switch");
        check(item(sections, "advanced", "advanced:new3ds").description.toLowerCase()
                        .contains("new 3ds"),
                "Advanced New 3DS mode help stays specific");
        check(item(sections, "advanced", "advanced-reset") instanceof PageModels.Action
                && item(sections, "advanced", "advanced-reset").enabled,
                "Reset advanced defaults is enabled when a global override exists");
        check(itemIds(sections, "performance").equals(Arrays.asList(
                "frame_cap", "fast_forward", "power", "interpolate_to", "show_performance",
                "show_building", "show_saving", "save_states")),
                "Performance exposes GPU backend/driver rows and supported serialized settings");
        check(itemIds(sections, "controls").equals(Arrays.asList(
                "controller-setup", "touch-controls", "controller-mapping",
                "buttons", "left_stick", "dpad", "right_stick",
                "input", "reverse_tilt_x", "reverse_tilt_y", "camera_enabled",
                "microphone_enabled", "motion_enabled", "gyro_sensitivity",
                "in-game", "panel-pad", "quick-menu-button", "fast_forward_shortcut",
                "shortcut_menu", "shortcut_quit", "shortcut_swap", "shortcut_one_screen",
                "shortcut_dpad", "shortcut_right_stick")),
                "Controls links to controller and touch subpages before global input settings");
        check(item(sections, "controls", "input") instanceof PageModels.Subsection,
                "Sensor and tilt settings share a dedicated Input subsection");
        check(item(sections, "controls", "controller-mapping") instanceof PageModels.Subsection
                        && "Default controller mapping".equals(
                                item(sections, "controls", "controller-mapping").title),
                "Default input routing is distinguished from per-controller setup");
        check(item(sections, "controls", "in-game") instanceof PageModels.Subsection,
                "Controller shortcuts are grouped under In game");
        check(item(sections, "controls", "controller-setup") instanceof PageModels.Action
                        && "Controllers".equals(
                                item(sections, "controls", "controller-setup").title),
                "General Settings leads Controls with the Peanuts-style Controllers entry");
        check(item(sections, "controls", "touch-controls") instanceof PageModels.Action
                        && "Touch controls".equals(
                                item(sections, "controls", "touch-controls").title),
                "Touch controls open a dedicated subpage");
        check(!itemIds(sections, "controls").contains("button:A"),
                "3DS button maps stay on per-game Controls, not general Settings");
        setting(sections, "controls", "camera_enabled", "true", "true", "false");
        setting(sections, "controls", "microphone_enabled", "false", "true", "false");
        setting(sections, "controls", "motion_enabled", "true", "true", "false");
        setting(sections, "controls", "gyro_sensitivity", "150",
                "50", "75", "100", "125", "150", "200");
        check(item(sections, "controls", "gyro_sensitivity").title
                        .equals("Gyroscope sensitivity"),
                "Controls names gyro sensitivity explicitly");
        check(itemIds(sections, "library").equals(Arrays.asList(
                "library-list", "rescan-games", "free-up-space",
                "hidden-games-summary", "manage-hidden-games", "build_precache", "storage-list",
                "packs-summary", "originals-summary", "storage-usage", "choose-packs-folder",
                "choose-originals-folder", "show-storage-usage")),
                "Library and storage settings share one group with separate subsections");
        check(item(sections, "library", "rescan-games") instanceof PageModels.Action
                && item(sections, "library", "rescan-games").description.contains("without building"),
                "library rescan lists games without building");
        check(item(sections, "library", "free-up-space") instanceof PageModels.Action
                && item(sections, "library", "free-up-space").description.toLowerCase()
                        .contains("original dump"),
                "library Free up space deletes built games' original dumps");
        check(item(sections, "library", "hidden-games-summary") instanceof PageModels.Info
                && item(sections, "library", "hidden-games-summary").description
                        .contains("No games are hidden"),
                "library reports when nothing is hidden");
        check(item(sections, "library", "manage-hidden-games") instanceof PageModels.Action
                && item(sections, "library", "manage-hidden-games").description.toLowerCase()
                        .contains("show one title or all"),
                "library can open the hidden-games sheet");
        setting(sections, "library", "build_precache", "true", "true", "false");
        check(item(sections, "library", "choose-packs-folder") instanceof PageModels.Action
                && item(sections, "library", "choose-originals-folder") instanceof PageModels.Action
                && item(sections, "library", "show-storage-usage") instanceof PageModels.Action
                && item(sections, "library", "packs-summary") instanceof PageModels.Info
                && item(sections, "library", "originals-summary") instanceof PageModels.Info
                && item(sections, "library", "storage-usage") instanceof PageModels.Info,
                "storage exposes packs + originals folders and utilization");
        check(item(sections, "help", "help-shortcuts") instanceof PageModels.Info
                && item(sections, "help", "help-shortcuts").description.toLowerCase()
                        .contains("c-stick"),
                "Help explains in-game C-stick / pause shortcuts");
        check(item(sections, "help", "help-back") instanceof PageModels.Info,
                "Help explains Back and B navigation");
        PageModels.Item saveReport = item(sections, "help", "save-report");
        PageModels.Item shareReport = item(sections, "help", "share-report");
        check(saveReport instanceof PageModels.Action && shareReport instanceof PageModels.Action,
                "save and share report actions are available under Help");
        check(saveReport.title.equals(GameHelp.actionTitle("save-report"))
                        && shareReport.title.equals(GameHelp.actionTitle("share-report")),
                "device and per-game Help use consistent report action labels");
        check(((PageModels.Setting) item(sections, "controls", "right_stick"))
                        .description.toLowerCase().contains("zl"),
                "Controller mapping Right stick blurb names ZL/ZR");
        check(item(sections, "performance", "frame_cap").description
                        .equals(Copy.get("frame_cap")),
                "Settings frame_cap help matches shared Copy catalog");
        check(item(sections, "controls", "right_stick").description
                        .equals(Copy.get("right_stick")),
                "Controller mapping right_stick help matches shared Copy catalog");
        check(item(sections, "library", "rescan-games").description
                        .equals(Copy.get("library.rescan")),
                "Library rescan copy comes from the shared catalog");
        check(item(sections, "library", "build_precache").description
                        .equals(Copy.get("library.build_precache")),
                "Precache shaders copy comes from the shared catalog");
        check(item(sections, "app", "check-app-update") instanceof PageModels.Action
                && item(sections, "app", "check-app-update").description.toLowerCase()
                        .contains("github"),
                "App settings expose Check for update from GitHub releases");
        setting(sections, "app", "menu_tones", "false", "true", "false");
        Map<String, String> menuToneSettings = new LinkedHashMap<>(serializedSettings);
        menuToneSettings.put("menu_tones", "true");
        List<PageModels.Section> withMenuTone = PageModels.deviceSettings(
                new PageModels.DeviceValues("auto", "Original", "1.0", "true", "off",
                        "main", "true", "Chosen folder", "Chosen folder discovery",
                        "Selected game folder", true, menuToneSettings));
        setting(withMenuTone, "app", "menu_tones", "true", "true", "false");
        Map<String, String> toneSettings = new LinkedHashMap<>(serializedSettings);
        toneSettings.put("menu_tones", "true");
        List<PageModels.Section> withMenuTones = PageModels.deviceSettings(
                new PageModels.DeviceValues("auto", "Original", "1.0", "true", "off",
                        "main", "true", "Chosen folder", "Chosen folder discovery",
                        "Selected game folder", true, toneSettings));
        setting(withMenuTones, "app", "menu_tones", "true", "true", "false");
        setting(sections, "app", "smooth_experience", "false", "true", "false");
        check(!itemIds(sections, "app").contains("smooth_warm"),
                "Smooth Experience parts stay hidden while the master is off");
        check(itemIds(sections, "app").contains("theme")
                        && item(sections, "app", "theme") instanceof PageModels.Action
                        && item(sections, "app", "theme").title.equals("Theme")
                        && item(sections, "app", "theme").description.toLowerCase()
                                .contains("orchard mist"),
                "App settings expose Theme stub with Classic Orchard Mist");
        PageModels.Setting homeView = (PageModels.Setting) item(sections, "app", "library_view");
        check("grid".equals(homeView.value) && homeView.choices.size() == HomeViews.COUNT,
                "App settings expose the saved home view and all supported layouts");
        PageModels.DeviceValues selectedHomeView = new PageModels.DeviceValues(
                "auto", "Original", "1.0", "true", "off", "main", "true",
                "Chosen folder", "Chosen folder discovery", "Selected game folder", "",
                true, true, true, "No console keys", "No hidden games", serializedSettings,
                HomeViews.key(HomeViews.COUNT - 1));
        List<PageModels.Section> selectedHomeSections =
                PageModels.deviceSettings(selectedHomeView);
        check(((PageModels.Setting) item(selectedHomeSections, "app", "library_view")).value
                        .equals(HomeViews.key(HomeViews.COUNT - 1)),
                "home view preference is restored in App settings");
        Map<String, String> smoothSettings = new LinkedHashMap<>(serializedSettings);
        smoothSettings.put("smooth_experience", "true");
        List<PageModels.Section> smoothSections = PageModels.deviceSettings(
                new PageModels.DeviceValues("auto", "Original", "1.0", "true", "off",
                        "main", "true", "Chosen folder", "Chosen folder discovery",
                        "Selected game folder", true, smoothSettings));
        check(itemIds(smoothSections, "app").containsAll(Arrays.asList(
                        "smooth_experience", "smooth_start_log", "smooth_warm", "smooth_skip")),
                "Smooth Experience reveals its nested notice preferences when enabled");
        setting(smoothSections, "app", "smooth_warm", "true", "true", "false");
        check(itemIds(sections, "app").containsAll(Arrays.asList(
                "theme",
                "haptics", "motion", "popups_on", "popups_place", "popups_time",
                "popups_size", "popups_at_once")),
                "App settings expose Feel and Pop-ups rows");
        check(item(sections, "app", "popups_on") instanceof PageModels.Setting
                && item(sections, "app", "popups_on").description.toLowerCase()
                        .contains("toast"),
                "Pop-ups row explains toast replacement");
        check(BuildInfo.RELEASES_API.contains(BuildInfo.RELEASES_REPO)
                && BuildInfo.RELEASES_REPO.equals("MicheleYin/apricot-native"),
                "self-update targets MicheleYin/apricot-native releases");
        check(item(sections, "about", "about-app") instanceof PageModels.Info
                && item(sections, "about", "about-app").title.contains(BuildInfo.CARGO),
                "About names the Apricot Native version");
        check(item(sections, "about", "about-zakuro") instanceof PageModels.Info
                && item(sections, "about", "about-zakuro").title.contains(BuildInfo.ZAKURO_ENGINE)
                && item(sections, "about", "about-zakuro").title.toLowerCase().contains("host")
                && item(sections, "about", "about-zakuro").description.contains("fearkov"),
                "About names the Zakuro host version explicitly");
        check(item(sections, "about", "about-recompiler") instanceof PageModels.Info
                && item(sections, "about", "about-recompiler").title.contains(BuildInfo.RECOMPILER),
                "About names the 3dsrecomp / recompiler version");
        check(itemIds(sections, "about").containsAll(Arrays.asList(
                "about-app", "about-zakuro", "about-recompiler", "about-base",
                "about-origins", "about-ui", "about-font", "about-crates", "about-credits",
                "about-github")),
                "About lists versions, credits, and the project link");
        check(PageModels.ABOUT_OVERVIEW.equals(PageModels.aboutTab("about-app"))
                        && PageModels.ABOUT_OVERVIEW.equals(PageModels.aboutTab("about-github"))
                        && PageModels.ABOUT_CREDITS.equals(PageModels.aboutTab("about-credits"))
                        && PageModels.ABOUT_LICENSES.equals(PageModels.aboutTab("about-crates")),
                "About tabs keep versions, credits, and licenses apart");
        check(item(sections, "about", "about-github") instanceof PageModels.Action
                && item(sections, "about", "about-github").description.toLowerCase()
                        .contains("github"),
                "About exposes a GitHub repository action");
        check(item(sections, "about", "about-base").title.contains(BuildInfo.POCKET_NATIVE_BASE)
                && item(sections, "about", "about-base").description.toLowerCase()
                        .contains("pocket native")
                && item(sections, "about", "about-base").description.toLowerCase()
                        .contains("whovian64"),
                "About credits Pocket Native as the original base with its version");
        check(item(sections, "about", "about-app").description.contains(BuildInfo.POCKET_NATIVE_BASE),
                "About app row names the Pocket Native baseline version");
        check(item(sections, "about", "about-ui").title.toLowerCase().contains("peanuts")
                && item(sections, "about", "about-ui").description.toLowerCase()
                        .contains("ui inspiration"),
                "About credits Peanuts Native as UI inspiration");
        check(sections.stream().allMatch(s -> s.icon != null && !s.icon.isEmpty()),
                "every settings section has a hub icon");
        check(sections.stream().allMatch(s -> s.summary != null && !s.summary.isEmpty()),
                "every settings section has a second-display summary");
        check("search".equals(PageModels.itemIcon("library", "rescan-games"))
                        && "trash".equals(PageModels.itemIcon("library", "free-up-space"))
                        && "storage".equals(PageModels.itemIcon("library", "storage-usage"))
                        && "gauge".equals(PageModels.itemIcon("performance", "frame_cap"))
                        && "check".equals(PageModels.itemIcon("help", "help-ready"))
                        && "share".equals(PageModels.itemIcon("help", "share-report"))
                        && uniqueIcons("library", "rescan-games",
                                "free-up-space", "hidden-games-summary", "manage-hidden-games",
                                "build_precache")
                        && uniqueIcons("library", "packs-summary", "originals-summary",
                                "storage-usage", "choose-packs-folder", "choose-originals-folder",
                                "show-storage-usage")
                        && uniqueIcons("performance", "frame_cap", "power", "interpolate_to",
                                "show_performance", "show_building", "show_saving")
                        && uniqueIcons("help", "help-shortcuts", "help-ready", "help-back",
                                "save-report", "share-report")
                        && uniqueIcons("about", "about-app", "about-zakuro", "about-recompiler",
                                "about-base", "about-origins", "about-ui", "about-font",
                                "about-crates", "about-credits", "about-github"),
                "settings rows use specific, distinct icons within each section");
        for (PageModels.Section section : sections) {
            for (PageModels.Item row : section.items) {
                check(row.description != null && !row.description.trim().isEmpty(),
                        section.id + "/" + row.id + " needs a second-display description");
                if (row instanceof PageModels.Setting) {
                    check(!SettingsDefaults.forItem(row).isEmpty(),
                            section.id + "/" + row.id + " needs a second-display default");
                }
            }
        }
        check(SettingsDefaults.forItem(item(sections, "display", "resolution"))
                        .contains("2x"),
                "resolution explains its device-dependent app default");
        check(SettingsDefaults.forItem(item(sections, "advanced", "advanced:third_core"))
                        .equals("On"),
                "advanced defaults include the New 3DS third core");
        check(SettingsDefaults.forItem(item(sections, "advanced", "advanced:second_core"))
                        .equals("On"),
                "advanced defaults include the 3DS second core");
        check(SettingsDefaults.forItem(item(sections, "amiibo", "amiibo_enabled"))
                        .equals("On"),
                "Amiibo support is enabled by default");
        check(SettingsDefaults.forItem(item(sections, "advanced", "advanced:fast"))
                        .equals("On")
                        && SettingsDefaults.forItem(
                                item(sections, "advanced", "advanced:skip_bottom"))
                                .contains("standard devices"),
                "advanced defaults match the host defaults, including device-dependent ones");
        check(SettingsDefaults.forItem(item(sections, "app", "theme")).equals("Classic"),
                "theme explains its app default");
        check(item(sections, "system", "edit-console-name") instanceof PageModels.Action
                && item(sections, "system", "edit-console-name").description.equals("Current name: Player"),
                "3DS console name is editable from global settings");
        check(item(sections, "system", "edit-play-coins") instanceof PageModels.Action
                && item(sections, "system", "edit-play-coins").description.contains("42 Play Coins"),
                "Play Coins show the unused-console count until a value is saved");
        Map<String, String> coinSettings = new LinkedHashMap<>(serializedSettings);
        coinSettings.put("play_coins", "120");
        List<PageModels.Section> coinSections = PageModels.deviceSettings(
                new PageModels.DeviceValues(
                        "auto", "Original", "1.0", "true", "bottom", "main", "auto",
                        "No packs folder", "No game data measured yet", "Packs folder",
                        "Originals folder", false, true, true, "No console keys",
                        "No games hidden", coinSettings, "grid",
                        Arrays.asList(titleDefault)));
        check(item(coinSections, "system", "edit-play-coins").description.contains("120 Play Coins"),
                "Play Coins settings row shows the saved count");
        check(item(sections, "system", "add-console-keys") instanceof PageModels.Action
                && item(sections, "system", "add-console-keys").description.toLowerCase().contains("keys"),
                "console keys are a top-level Settings action");
        check(item(sections, "system", "system-multiplayer") instanceof PageModels.Subsection
                        && "Multiplayer".equals(item(sections, "system", "system-multiplayer").title),
                "3DS system groups multiplayer settings");
        setting(sections, "system", "local_wireless", "false", "false", "true");
        setting(sections, "system", "room", "off", "off", "join", "host");
        check(item(sections, "system", "edit-wireless-peers") instanceof PageModels.Action
                        && item(sections, "system", "edit-room-address") instanceof PageModels.Action
                        && item(sections, "system", "edit-room-password") instanceof PageModels.Action
                        && item(sections, "system", "edit-wireless-port") instanceof PageModels.Action
                        && item(sections, "system", "manage-favorite-players") instanceof PageModels.Action
                        && item(sections, "system", "manage-blocked-players") instanceof PageModels.Action,
                "3DS system can edit the other multiplayer settings");
        check(SettingsDefaults.forItem(item(sections, "system", "local_wireless")).equals("Off")
                        && SettingsDefaults.forItem(item(sections, "system", "room")).equals("Off"),
                "multiplayer settings start off");

        setting(sections, "display", "orientation", "portrait",
                "auto", "landscape", "portrait");
        check("screen-rotate".equals(PageModels.valueIcon("display", "orientation", "auto"))
                && "screen-landscape".equals(
                        PageModels.valueIcon("display", "orientation", "landscape"))
                && PageModels.valueIcon("display", "orientation", "portrait") == null,
                "orientation uses value-specific icons where matching assets exist");
        setting(sections, "display", "aspect", "SixteenNine",
                "Original", "Integer", "FourThree", "SixteenTen", "SixteenNine", "Stretch");
        setting(sections, "display", "widescreen", "Auto", "Auto", "On", "Off");
        setting(sections, "display", "filter", "off", "off", "LCD grid", "Scanlines");
        check(item(sections, "display", "import-filters") instanceof PageModels.Action,
                "Import filters is a Settings action");
        java.util.ArrayList<String> resolutionValues = new java.util.ArrayList<>();
        for (PageModels.Choice choice : PageModels.resolutionChoices()) {
            resolutionValues.add(choice.value);
        }
        check(resolutionValues.contains("0.5") && resolutionValues.contains("0.75")
                        && resolutionValues.contains("1.0") && resolutionValues.contains("4.0")
                        && resolutionValues.contains("1.25")
                        && (PageModels.resolutionMax() <= 4.0f
                                || resolutionValues.contains("4.25"))
                        && resolutionValues.get(resolutionValues.size() - 1)
                                .equals(PageModels.resolutionMax() == 10.0f ? "10.0"
                                        : PageModels.resolutionMax() == 6.0f ? "6.0" : "4.0"),
                "resolution choices rise by 0.25 up to the device memory cap");
        setting(sections, "display", "resolution", "2.5",
                resolutionValues.toArray(new String[0]));
        setting(sections, "display", "smooth", "false", "true", "false");
        setting(sections, "display", "renderer", "gles", "gles", "vulkan");
        check(itemOrNull(sections, "display", "gpu_driver") == null,
                "GPU driver selection lives on the GPU drivers page");
        check(item(sections, "display", "open-gpu-drivers") instanceof PageModels.Action,
                "GPU drivers opens the page that picks, downloads, and installs a driver");
        check("System".equals(item(sections, "display", "open-gpu-drivers").description),
                "GPU drivers shows System when no driver is saved");
        Map<String, String> driverSettings = new LinkedHashMap<>(serializedSettings);
        driverSettings.put("gpu_driver", "turnip");
        driverSettings.put("gpu_driver_label", "Turnip 26.3.2 (built in)");
        List<PageModels.Section> driverSections = PageModels.deviceSettings(
                new PageModels.DeviceValues(
                        "auto", "Original", "1.0", "true", "bottom", "main", "auto",
                        "No packs folder", "No game data measured yet", "Packs folder",
                        "Originals folder", false, true, true, "No console keys",
                        "No games hidden", driverSettings, "grid",
                        Arrays.asList(titleDefault)));
        check("Turnip 26.3.2 (built in)".equals(
                        item(driverSections, "display", "open-gpu-drivers").description),
                "GPU drivers shows the driver currently in use");
        check(SettingsDefaults.forItem(item(sections, "display", "renderer")).contains("Vulkan"),
                "graphics defaults name Vulkan on Adreno phones");
        setting(sections, "display", "bottom-screen", "true", "true", "false");
        check("companion".equals(PageModels.valueIcon("display", "bottom-screen", "true"))
                && "screens-android".equals(
                        PageModels.valueIcon("display", "bottom-screen", "false")),
                "bottom screen icon reflects whether the companion is active");
        setting(sections, "display", "screens", "bottom",
                "off", "bottom", "top");
        check("screens-android".equals(PageModels.valueIcon("display", "screens", "off"))
                && "companion".equals(PageModels.valueIcon("display", "screens", "top")),
                "secondary display icon reflects the selected screen");
        setting(sections, "display", "paused-menu-screen", "bottom", "main", "bottom");
        check("screens-android".equals(
                        PageModels.valueIcon("display", "paused-menu-screen", "main"))
                && "companion".equals(
                        PageModels.valueIcon("display", "paused-menu-screen", "bottom")),
                "paused menu icon reflects the selected display");
        setting(sections, "controls", "panel-pad", "0", "0", "1", "2", "3");
        check(item(sections, "controls", "quick-menu-button") instanceof PageModels.Action,
                "Controller mapping has a Quick menu button action");
        setting(sections, "performance", "frame_cap", "60",
                "15", "20", "30", "40", "45", "60", "90", "120", "1000");
        setting(sections, "performance", "fast_forward", "2",
                "2", "3", "4", "1000");
        setting(sections, "performance", "save_states", "false", "false", "true");
        setting(sections, "controls", "fast_forward_shortcut", "off",
                "off", "FN+R2", "Select+R2");
        setting(sections, "controls", "shortcut_swap", "FN+L1",
                "FN+L1", "L3+L1", "FN+L2");
        check(item(sections, "advanced", "advanced:unlock_frame_rate") instanceof PageModels.Setting,
                "Advanced exposes unlock frame rate");
        setting(sections, "performance", "power", "Performance",
                "Saver", "Balanced", "Performance");
        setting(sections, "performance", "interpolate_to", "0", "0", "30", "60");
        setting(sections, "performance", "show_performance", "true", "false", "true");
        setting(sections, "performance", "show_building", "true", "false", "true");
        setting(sections, "performance", "show_saving", "false", "false", "true");
        setting(sections, "controls", "buttons", "Nintendo", "Nintendo", "Xbox");
        setting(sections, "controls", "left_stick", "CirclePad",
                "CirclePad", "Dpad", "Touch");
        setting(sections, "controls", "dpad", "Dpad", "Dpad", "CirclePad", "Touch");
        setting(sections, "controls", "right_stick", "CStick", "CStick", "Cursor");
        setting(sections, "system", "language", "default", "default",
                "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11");
        setting(sections, "system", "region", "default", "default",
                "0", "1", "2", "3", "4", "5", "6");
        setting(sections, "controls", "reverse_tilt_x", "false", "false", "true");
        setting(sections, "controls", "reverse_tilt_y", "true", "false", "true");
        check(!((PageModels.Setting) item(sections, "display", "bottom-screen")).enabled
                && !((PageModels.Setting) item(sections, "display", "screens")).enabled
                && !((PageModels.Setting) item(sections, "display", "paused-menu-screen")).enabled
                && ((PageModels.Setting) item(sections, "performance", "show_performance")).enabled,
                "second-display settings are disabled when no second display exists; Performance HUD stays available");

        List<PageModels.Section> withSecondDisplay = PageModels.deviceSettings(
                new PageModels.DeviceValues("auto", "Original", "1.0", "true", "off", "main",
                        "true", "Chosen folder", "Chosen folder discovery", true, false));
        check(((PageModels.Setting) item(withSecondDisplay, "display", "bottom-screen")).enabled
                && "false".equals(((PageModels.Setting) item(withSecondDisplay, "display",
                        "bottom-screen")).value)
                && ((PageModels.Setting) item(withSecondDisplay, "display", "screens")).enabled
                && ((PageModels.Setting) item(withSecondDisplay, "display", "paused-menu-screen")).enabled
                && ((PageModels.Setting) item(withSecondDisplay, "performance",
                        "show_performance")).enabled,
                "second-display settings enable when a second display exists; Bottom screen can be off");
        check(PageModels.ROM_EXTENSIONS.equals(Arrays.asList(
                ".3ds", ".cci", ".cia", ".zcci", ".zcia")),
                "build support retains all five 3DS file extensions");
        PageModels.Setting inherited = new PageModels.Setting("inherited", "Inherited setting",
                "", "", "enabled", PageModels.choices("On", "enabled", "Off", "disabled"),
                true, true);
        check(inherited.followsDefault,
                "per-game settings can distinguish inherited values from game overrides");
        List<PageModels.Item> grouped = new java.util.ArrayList<>();
        String[] groups = {"Screen", "Screen", "Scaling", "Scaling", "Performance", "Performance"};
        String[] ids = {"layout", "widescreen", "resolution", "smooth", "interpolate_to", "show_saving"};
        for (int i = 0; i < groups.length; i++) {
            String headingId = "game-section-0-" + groups[i].toLowerCase();
            if (PageModels.needsGroupHeading(grouped, headingId)) {
                grouped.add(new PageModels.Subsection(headingId, groups[i], groups[i] + ".", groups[i]));
            }
            grouped.add(new PageModels.Setting(ids[i], ids[i], "", ids[i], "default",
                    PageModels.choices("Default", "default"), true, true));
        }
        java.util.ArrayList<String> headings = new java.util.ArrayList<>();
        for (PageModels.Item item : grouped) {
            if (item instanceof PageModels.Subsection) headings.add(item.title);
        }
        check(headings.equals(Arrays.asList("Screen", "Scaling", "Performance")),
                "game settings show each group heading once");
        List<String> displayIds = itemIds(sections, "display");
        check(displayIds.indexOf("renderer") + 1 == displayIds.indexOf("open-gpu-drivers"),
                "Screen and display keeps GPU drivers next to Graphics API");
        List<PageModels.Item> gamePicture = new java.util.ArrayList<>();
        gamePicture.add(new PageModels.Subsection(
                "game-section-0-graphics-api", "Graphics API", "OpenGL ES or Vulkan.",
                "Graphics API"));
        gamePicture.add(new PageModels.Setting("renderer", "Graphics API", "", "renderer",
                "default", PageModels.choices("Default", "default", "Vulkan", "vulkan"),
                true, true));
        gamePicture.add(new PageModels.Subsection(
                "game-section-0-performance", "Performance", "Performance.", "Performance"));
        gamePicture.add(new PageModels.Setting("interpolate_to", "Frame interpolation", "",
                "interpolate_to", "default", PageModels.choices("Default", "default"),
                true, true));
        PageModels.insertGameGpuDrivers(gamePicture, new PageModels.Action(
                "open-gpu-drivers", "GPU drivers", "Default · System",
                "gpu driver", true));
        java.util.ArrayList<String> gamePictureIds = new java.util.ArrayList<>();
        for (PageModels.Item item : gamePicture) gamePictureIds.add(item.id);
        check(gamePictureIds.equals(Arrays.asList(
                        "game-section-0-graphics-api", "renderer", "open-gpu-drivers",
                        "game-section-0-performance", "interpolate_to")),
                "game Graphics keeps GPU drivers with Graphics API, matching general settings");
        System.out.println("PageModelsTest passed");
    }

    private static void setting(List<PageModels.Section> sections, String section, String id,
            String value, String... expectedValues) {
        PageModels.Item item = item(sections, section, id);
        check(item instanceof PageModels.Setting, id + " is represented as a setting");
        PageModels.Setting setting = (PageModels.Setting) item;
        check(setting.value.equals(value), id + " preserves the provided current value");
        java.util.ArrayList<String> actual = new java.util.ArrayList<>();
        for (PageModels.Choice choice : setting.choices) actual.add(choice.value);
        check(actual.equals(Arrays.asList(expectedValues)),
                id + " preserves supported option values and their order");
    }

    private static PageModels.Item item(List<PageModels.Section> sections, String sectionId, String id) {
        PageModels.Item found = itemOrNull(sections, sectionId, id);
        if (found == null) throw new AssertionError("missing " + sectionId + "/" + id);
        return found;
    }

    private static PageModels.Item itemOrNull(List<PageModels.Section> sections, String sectionId,
            String id) {
        for (PageModels.Section section : sections) {
            if (section.id.equals(sectionId)) {
                for (PageModels.Item item : section.items) {
                    if (item.id.equals(id)) return item;
                }
            }
        }
        return null;
    }

    private static List<String> sectionIds(List<PageModels.Section> sections) {
        java.util.ArrayList<String> ids = new java.util.ArrayList<>();
        for (PageModels.Section section : sections) ids.add(section.id);
        return ids;
    }

    private static List<String> itemIds(List<PageModels.Section> sections, String sectionId) {
        java.util.ArrayList<String> ids = new java.util.ArrayList<>();
        for (PageModels.Section section : sections) {
            if (section.id.equals(sectionId)) {
                for (PageModels.Item item : section.items) ids.add(item.id);
                return ids;
            }
        }
        throw new AssertionError("missing section " + sectionId);
    }

    private static boolean uniqueIcons(String sectionId, String... itemIds) {
        Set<String> icons = new HashSet<>();
        for (String itemId : itemIds) {
            if (!icons.add(PageModels.itemIcon(sectionId, itemId))) return false;
        }
        return true;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
