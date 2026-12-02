package com.micheleyin.apricotnative;

/** JDK-only checks for Classic Orchard Mist + Wave 3B theme ids. */
public final class ThemesTest {
    public static void main(String[] args) {
        check(ThemeIds.CLASSIC.equals("classic"), "classic key");
        check(ThemeIds.ALL.length == 4, "wave 3B ships four themes");
        check(ThemeIds.known(null).equals(ThemeIds.CLASSIC), "null → classic");
        check(ThemeIds.known("nope").equals(ThemeIds.CLASSIC), "unknown → classic");
        check(ThemeIds.known("paper").equals(ThemeIds.PAPER), "paper known");
        check(ThemeIds.name(ThemeIds.CLASSIC).equals("Classic"), "classic name");
        check(ThemeIds.name(ThemeIds.BLACK).equals("Black"), "black name");
        check(ThemeIds.name(ThemeIds.PAPER).equals("Paper"), "paper name");
        check(ThemeIds.name(ThemeIds.CONTOURS).equals("Contours"), "contours name");
        check(ThemeIds.line(ThemeIds.CLASSIC).toLowerCase().contains("orchard mist"),
                "classic line names Orchard Mist");
        check(ThemeIds.line(ThemeIds.BLACK).toLowerCase().contains("black"), "black line");
        check(ThemeIds.styleName(ThemeIds.PAPER).equals("Paper"), "style Paper");
        check(ThemeIds.forcesLight(ThemeIds.PAPER), "paper forces light");
        check(!ThemeIds.forcesLight(ThemeIds.CLASSIC), "classic follows night");
        check(!ThemeIds.paintsBackdrop(ThemeIds.CLASSIC), "classic uses apricot grid");
        check(ThemeIds.paintsBackdrop(ThemeIds.BLACK), "black paints backdrop");
        check(ThemeIds.paintsBackdrop(ThemeIds.PAPER), "paper paints backdrop");
        check(ThemeIds.paintsBackdrop(ThemeIds.CONTOURS), "contours paints backdrop");
        check(!ThemeIds.backdropMoves(ThemeIds.BLACK), "black is still");
        check(!ThemeIds.backdropMoves(ThemeIds.PAPER), "paper is still");

        check(ThemeIds.classic(ThemeIds.Role.BG, false) == 0xFFEEF2F0, "light mist bg");
        check(ThemeIds.classic(ThemeIds.Role.BG, true) == 0xFF121614, "night mist bg");
        check(ThemeIds.colour(ThemeIds.Role.BG, ThemeIds.BLACK, false) == 0xFF000000,
                "black bg");
        check(ThemeIds.colour(ThemeIds.Role.BANANA, ThemeIds.PAPER, false) == 0xFF2D5BA8,
                "paper CTA blue");
        check(ThemeIds.colour(ThemeIds.Role.ACCENT, ThemeIds.CONTOURS, false) == 0xFFFF9F5A,
                "contours accent");
        check(ThemeIds.Role.values().length == 15, "fifteen colour roles");

        System.out.println("ThemesTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
