package com.micheleyin.apricotnative;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JDK-only checks for phone Settings overview glance lines. */
public final class SettingsGlanceTest {
    public static void main(String[] args) {
        Map<String, String> serialized = new LinkedHashMap<>();
        serialized.put("frame_cap", "60");
        serialized.put("power", "Performance");
        serialized.put("language", "1");
        serialized.put("launcher_theme", "classic");
        serialized.put("amiibo_enabled", "true");
        serialized.put("layout", "default");
        List<PageModels.Section> sections = PageModels.deviceSettings(
                new PageModels.DeviceValues(
                        "portrait", "Original", "1.0", "true", "bottom", "main",
                        "auto", "No packs folder", "No game data measured yet",
                        "Packs folder", "Originals folder", false, true, true,
                        "Added — needed for .cia files and encrypted games",
                        "No games hidden", serialized, "grid",
                        java.util.Collections.emptyList()));

        check("0.9.4".equals(SettingsGlance.aboutLine("0.9.4")),
                "About card shows the app version when it fits");
        check(SettingsGlance.brief("about").equals(SettingsGlance.aboutLine("")),
                "About card falls back to the brief when the version is empty");
        check("Folders, rescan and space".equals(SettingsGlance.brief("library")),
                "library brief is the fallback when a card has no glance");

        List<SettingsGlance.Fact> library = SettingsGlance.facts(
                section(sections, "library"), 12, -1);
        check(library.size() == 1 && "Games".equals(library.get(0).word)
                        && "12".equals(library.get(0).value),
                "library glance shows the game count");
        check(SettingsGlance.facts(section(sections, "library"), -1, -1).isEmpty(),
                "library glance is empty without a host game count");

        List<SettingsGlance.Fact> display = SettingsGlance.facts(
                section(sections, "display"), -1, -1);
        check(has(display, "Orientation", "Portrait") && has(display, "Layout", null),
                "display glance shows orientation and a short layout value");

        List<SettingsGlance.Fact> performance = SettingsGlance.facts(
                section(sections, "performance"), -1, -1);
        check(has(performance, "Frame rate", "60 fps")
                        && has(performance, "Power", "Performance"),
                "performance glance shows frame cap and power");

        List<SettingsGlance.Fact> controls = SettingsGlance.facts(
                section(sections, "controls"), -1, 0);
        check(has(controls, "Controllers", "None"),
                "controls glance shows no controllers as None");
        check("1 controller".equals(SettingsGlance.controllerLabel(1))
                        && "3 controllers".equals(SettingsGlance.controllerLabel(3)),
                "controller labels use singular and plural");

        List<SettingsGlance.Fact> amiibo = SettingsGlance.facts(
                section(sections, "amiibo"), -1, -1);
        check(has(amiibo, "Amiibo", "On"), "amiibo glance shows On or Off");

        List<SettingsGlance.Fact> system = SettingsGlance.facts(
                section(sections, "system"), -1, -1);
        check(has(system, "Keys", "Added") && !system.get(0).missing
                        && has(system, "Language", "English"),
                "system glance shows keys added and the game language");

        List<PageModels.Section> missingKeys = PageModels.deviceSettings(
                new PageModels.DeviceValues(
                        "auto", "Original", "1.0", "true", "off", "main",
                        "auto", "No packs folder", "No game data measured yet",
                        "Packs folder", "Originals folder", false, true, true,
                        "Not added — needed for .cia files and encrypted games.",
                        "No games hidden", new LinkedHashMap<>(), "grid",
                        java.util.Collections.emptyList()));
        List<SettingsGlance.Fact> missing = SettingsGlance.facts(
                section(missingKeys, "system"), -1, -1);
        check(has(missing, "Keys", "Missing") && missing.get(0).missing,
                "missing console keys are marked for the accent glance");

        List<SettingsGlance.Fact> app = SettingsGlance.facts(
                section(sections, "app"), -1, -1);
        check(has(app, "Theme", "Classic") && has(app, "Home", "Grid"),
                "app glance shows theme name and Home view");
        check(SettingsGlance.themeName("Classic · Classic is Orchard Mist")
                        .equals("Classic"),
                "theme glance keeps the name before the blurb");

        check(SettingsGlance.facts(section(sections, "help"), -1, -1).isEmpty()
                        && SettingsGlance.facts(section(sections, "advanced"), -1, -1)
                                .isEmpty()
                        && SettingsGlance.facts(section(sections, "about"), -1, -1)
                                .isEmpty(),
                "help, advanced, and about use the brief rather than a value glance");
        check(SettingsGlance.shorten("This value is longer than twenty-six") == null,
                "a long value is not shown on a glance card");
        System.out.println("SettingsGlanceTest OK");
    }

    private static PageModels.Section section(List<PageModels.Section> sections, String id) {
        for (PageModels.Section section : sections) {
            if (id.equals(section.id)) return section;
        }
        throw new AssertionError("missing section " + id);
    }

    private static boolean has(List<SettingsGlance.Fact> facts, String word, String value) {
        for (SettingsGlance.Fact fact : facts) {
            if (word.equals(fact.word)) {
                return value == null || value.equals(fact.value);
            }
        }
        return false;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
