package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * Peanuts {@code pi_*} shell/kernel icons. Styles live in {@code peanuts_icons.xml};
 * drawables load by name so a build without them keeps emoji tiles.
 */
final class Icons {
    enum Ink {
        NORMAL("PeanutsIcon"), QUIET("PeanutsIconQuiet"), ON_BANANA("PeanutsIconOnBanana");
        final String style;
        Ink(String style) { this.style = style; }
    }

    private static final Map<String, Integer> IDS = new HashMap<>();
    private static final Map<Ink, Resources.Theme> THEMES = new HashMap<>();
    private static int night = -1;
    private static String themeSignature;
    private static Resources themeResources;
    private static Resources.Theme solidMenuTheme;

    private Icons() {}

    private static int id(Context c, String name, String type) {
        String key = type + "/" + name;
        Integer v = IDS.get(key);
        if (v == null) {
            v = c.getResources().getIdentifier(name, type, c.getPackageName());
            IDS.put(key, v);
        }
        return v;
    }

    private static String paletteSignature(Context c) {
        return Themes.signature(c) + ":"
                + Integer.toHexString(Themes.colour(c, ThemeIds.Role.TEXT, false)) + ":"
                + Integer.toHexString(Themes.colour(c, ThemeIds.Role.TEXT_2, false)) + ":"
                + Integer.toHexString(Themes.colour(c, ThemeIds.Role.ACCENT, false)) + ":"
                + Integer.toHexString(Themes.colour(c, ThemeIds.Role.ON_BANANA, false));
    }

    /** {@code pi_<name>} in these colours; null when missing. */
    static Drawable get(Context c, String name, Ink ink) {
        if (name == null || name.isEmpty()) return null;
        // Skip emoji / multi-codepoint labels — those stay as text tiles.
        if (name.codePointCount(0, name.length()) <= 2 && !name.matches("[a-z0-9_\\-]+")) {
            return null;
        }
        int d = id(c, "pi_" + name.replace('-', '_'), "drawable");
        if (d == 0) return null;
        Resources resources = c.getResources();
        int mode = c.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        String signature = paletteSignature(c);
        if (mode != night || resources != themeResources || !signature.equals(themeSignature)) {
            THEMES.clear();
            solidMenuTheme = null;
            night = mode;
            themeSignature = signature;
            themeResources = resources;
        }
        Resources.Theme t = THEMES.get(ink);
        if (t == null) {
            int s = id(c, ink.style, "style");
            if (s == 0) return null;
            t = c.getResources().newTheme();
            t.setTo(c.getTheme());
            Themes.apply(c, t);
            t.applyStyle(s, true);
            THEMES.put(ink, t);
        }
        try {
            return resources.getDrawable(d, t);
        } catch (Resources.NotFoundException e) {
            return null;
        }
    }

    /** Replace a Setting row's emoji tile with {@code pi_<name>}; false keeps emoji. */
    static boolean tile(TextView tile, String name) {
        return tile(tile, get(tile.getContext(), name, Ink.NORMAL));
    }

    /** Replace a pause-menu tile with its solid {@code pis_<name>} Look icon. */
    static boolean inGameTile(TextView tile, String name) {
        return tile(tile, inGame(tile.getContext(), name));
    }

    private static boolean tile(TextView tile, Drawable d) {
        if (d == null) return false;
        Context c = tile.getContext();
        int size = tile.getLayoutParams() != null && tile.getLayoutParams().width > 0
                ? tile.getLayoutParams().width : PocketUi.dp(c, 36);
        int inset = Math.max(0, (size - PocketUi.dp(c, size >= PocketUi.dp(c, 32) ? 22 : 18)) / 2);
        tile.setText("");
        tile.setForeground(new InsetDrawable(d, inset));
        return true;
    }

    private static Drawable inGame(Context c, String name) {
        if (name == null || name.isEmpty()) return null;
        int drawable = id(c, "pis_" + name.replace('-', '_'), "drawable");
        if (drawable == 0) return null;
        int mode = c.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        if (mode != night) {
            THEMES.clear();
            solidMenuTheme = null;
            night = mode;
        }
        if (solidMenuTheme == null) {
            int style = id(c, "PeanutsSolidMenu", "style");
            if (style == 0) return null;
            solidMenuTheme = c.getResources().newTheme();
            solidMenuTheme.setTo(c.getTheme());
            solidMenuTheme.applyStyle(style, true);
        }
        try {
            return c.getResources().getDrawable(drawable, solidMenuTheme);
        } catch (Resources.NotFoundException e) {
            return null;
        }
    }
}
