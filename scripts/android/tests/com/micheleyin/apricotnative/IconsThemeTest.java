package com.micheleyin.apricotnative;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

/** JDK-only check that shell icons use the active Apricot theme palette. */
public final class IconsThemeTest {
    public static void main(String[] args) throws IOException {
        String styles = Files.readString(Paths.get(
                "scripts/android/res/values/peanuts_icons.xml"));
        String icons = Files.readString(Paths.get(
                "scripts/android/java/com/micheleyin/apricotnative/Icons.java"));
        check(styles.contains("<item name=\"pnIconInk\">?attr/anText</item>"),
                "normal icon ink follows the active theme");
        check(styles.contains("<item name=\"pnIconKernel\">?attr/anAccent</item>"),
                "icon accents follow the active theme");
        check(styles.contains("<item name=\"pnIconInk\">?attr/anText2</item>"),
                "quiet icon ink follows the active theme");
        check(styles.contains("<item name=\"pnIconInk\">?attr/anOnBanana</item>")
                        && styles.contains("<item name=\"pnIconKernel\">?attr/anOnBanana</item>"),
                "selected icon colors follow the active theme");
        int copyTheme = icons.indexOf("t.setTo(c.getTheme());");
        int applyPalette = icons.indexOf("Themes.apply(c, t);");
        int applyIconStyle = icons.indexOf("t.applyStyle(s, true);");
        check(copyTheme >= 0 && copyTheme < applyPalette && applyPalette < applyIconStyle,
                "icons apply the active palette when the Activity theme omits its color attrs");
        System.out.println("IconsThemeTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
