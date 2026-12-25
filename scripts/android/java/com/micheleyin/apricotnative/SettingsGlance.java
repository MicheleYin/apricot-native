package com.micheleyin.apricotnative;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Phone overview card lines for Settings sections. JDK-safe so tests can check
 * glance facts without the Android SDK. Mapped from Peanuts 0.2 overview cards
 * onto Apricot's 3DS section set.
 */
final class SettingsGlance {
    static final int LONGEST = 26;

    static final class Fact {
        final String word;
        final String value;
        final boolean missing;

        Fact(String word, String value, boolean missing) {
            this.word = word;
            this.value = value;
            this.missing = missing;
        }
    }

    private SettingsGlance() {}

    static String aboutLine(String version) {
        String shown = shorten(version);
        return shown == null ? brief("about") : shown;
    }

    static String brief(String sectionId) {
        if (sectionId == null) return "";
        switch (sectionId) {
            case "library":
                return "Folders, rescan and space";
            case "display":
                return "Orientation, picture and screens";
            case "performance":
                return "Frame cap, power and meters";
            case "advanced":
                return "Speed hacks for every game";
            case "controls":
                return "Controllers, touch and sensors";
            case "amiibo":
                return "Amiibo tags and NFC";
            case "system":
                return "Keys, language and multiplayer";
            case "app":
                return "Theme, Home view and feel";
            case "help":
                return "Controls, builds and logs";
            case "about":
                return "Versions, credits and what this is";
            default:
                return "";
        }
    }

    /**
     * Facts a phone card shows now. Empty means the card uses {@link #brief}.
     * {@code libraryGames} or {@code controllers} below 0 skips that host count.
     */
    static List<Fact> facts(PageModels.Section section, int libraryGames, int controllers) {
        if (section == null) return Collections.emptyList();
        List<Fact> out = new ArrayList<>();
        switch (section.id) {
            case "library":
                add(out, "Games", libraryGames < 0 ? null : String.valueOf(libraryGames));
                break;
            case "display":
                add(out, "Orientation", settingLabel(section, "orientation"));
                add(out, "Layout", settingLabel(section, "layout"));
                break;
            case "performance":
                add(out, "Frame rate", settingLabel(section, "frame_cap"));
                add(out, "Power", settingLabel(section, "power"));
                break;
            case "controls":
                add(out, "Controllers", controllerLabel(controllers));
                break;
            case "amiibo":
                add(out, "Amiibo", settingLabel(section, "amiibo_enabled"));
                break;
            case "system":
                addKeys(out, actionDescription(section, "add-console-keys"));
                add(out, "Language", settingLabel(section, "language"));
                break;
            case "app":
                add(out, "Theme", themeName(actionDescription(section, "theme")));
                add(out, "Home", settingLabel(section, "library_view"));
                break;
            default:
                break;
        }
        return out;
    }

    static String controllerLabel(int count) {
        if (count < 0) return null;
        if (count == 0) return "None";
        if (count == 1) return "1 controller";
        return count + " controllers";
    }

    static String themeName(String description) {
        if (description == null || description.isEmpty()) return null;
        int at = description.indexOf(" · ");
        return shorten(at > 0 ? description.substring(0, at) : description);
    }

    static boolean keysAdded(String status) {
        if (status == null) return false;
        String text = status.trim();
        return text.regionMatches(true, 0, "Added", 0, 5);
    }

    static String shorten(String value) {
        if (value == null) return null;
        String text = value.trim();
        if (text.isEmpty()) return null;
        if (text.length() > LONGEST) return null;
        return text;
    }

    private static void addKeys(List<Fact> out, String status) {
        boolean added = keysAdded(status);
        out.add(new Fact("Keys", added ? "Added" : "Missing", !added));
    }

    private static void add(List<Fact> out, String word, String value) {
        String shown = shorten(value);
        if (shown != null) out.add(new Fact(word, shown, false));
    }

    private static String settingLabel(PageModels.Section section, String itemId) {
        PageModels.Item item = item(section, itemId);
        if (!(item instanceof PageModels.Setting)) return null;
        PageModels.Setting setting = (PageModels.Setting) item;
        return PageModels.settingValueLabel(
                setting.value, setting.choices, setting.followsDefault);
    }

    private static String actionDescription(PageModels.Section section, String itemId) {
        PageModels.Item item = item(section, itemId);
        return item == null ? null : item.description;
    }

    private static PageModels.Item item(PageModels.Section section, String itemId) {
        if (section.items == null || itemId == null) return null;
        for (PageModels.Item item : section.items) {
            if (itemId.equals(item.id)) return item;
        }
        return null;
    }
}
