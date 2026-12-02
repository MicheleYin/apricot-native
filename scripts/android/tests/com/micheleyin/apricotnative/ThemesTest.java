package com.micheleyin.apricotnative;

/** JDK-only checks for Classic Orchard Mist theme ids and palette. */
public final class ThemesTest {
    public static void main(String[] args) {
        check(ThemeIds.CLASSIC.equals("classic"), "classic key");
        check(ThemeIds.ALL.length == 1 && ThemeIds.ALL[0].equals(ThemeIds.CLASSIC),
                "wave 3A ships Classic only");
        check(ThemeIds.known(null).equals(ThemeIds.CLASSIC), "null → classic");
        check(ThemeIds.known("nope").equals(ThemeIds.CLASSIC), "unknown → classic");
        check(ThemeIds.known("classic").equals(ThemeIds.CLASSIC), "classic known");
        check(ThemeIds.name(ThemeIds.CLASSIC).equals("Classic"), "display name");
        check(ThemeIds.line(ThemeIds.CLASSIC).toLowerCase().contains("orchard mist"),
                "line names Orchard Mist");
        check(ThemeIds.styleName(ThemeIds.CLASSIC).equals("Classic"), "style Classic");

        check(ThemeIds.classic(ThemeIds.Role.BG, false) == 0xFFEEF2F0, "light mist bg");
        check(ThemeIds.classic(ThemeIds.Role.BG, true) == 0xFF121614, "night mist bg");
        check(ThemeIds.classic(ThemeIds.Role.BANANA, false) == 0xFFFF6B35, "apricot CTA");
        check(ThemeIds.classic(ThemeIds.Role.BANANA, true) == 0xFFFF6B35, "CTA same night");
        check(ThemeIds.classic(ThemeIds.Role.ACCENT, false) == 0xFFE04E1C, "light accent");
        check(ThemeIds.classic(ThemeIds.Role.ACCENT, true) == 0xFFFF6B35, "night accent");
        check(ThemeIds.Role.BG.attr.equals("anBg"), "attr name for bg");
        check(ThemeIds.Role.values().length == 15, "fifteen colour roles");

        System.out.println("ThemesTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
