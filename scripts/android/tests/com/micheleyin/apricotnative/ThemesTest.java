package com.micheleyin.apricotnative;

/** JDK-only checks for theme ids and fallback palettes. */
public final class ThemesTest {
    public static void main(String[] args) {
        check(ThemeIds.ALL.length == 11, "all standard themes are listed");
        check(ThemeIds.known("aurora").equals(ThemeIds.AURORA), "aurora known");
        check(ThemeIds.known("gameart").equals(ThemeIds.GAMEART), "gameart known");
        check(ThemeIds.known("custom").equals(ThemeIds.CUSTOM), "custom known");
        check(ThemeIds.name(ThemeIds.MONO).equals("Monochrome"), "monochrome name");
        check(ThemeIds.name(ThemeIds.GAMEART).equals("Game art"), "game art name");
        check(ThemeIds.name(ThemeIds.CUSTOM).equals("Custom"), "custom name");
        check(ThemeIds.line(ThemeIds.GAMEART).toLowerCase().contains("game"), "game art line");
        check(ThemeIds.paintsBackdrop(ThemeIds.GAMEART), "gameart paints backdrop");
        check(ThemeIds.paintsBackdrop(ThemeIds.CUSTOM), "custom paints backdrop");
        check(ThemeIds.paintsBackdrop(ThemeIds.AURORA), "aurora paints backdrop");
        check(ThemeIds.forcesLight(ThemeIds.FROST), "frost uses light system bars");
        check(ThemeIds.backdropMoves(ThemeIds.GAMEART), "gameart may move while fading");
        check(!ThemeIds.backdropMoves(ThemeIds.CUSTOM), "custom is still");
        check(ThemeIds.styleName(ThemeIds.GAMEART).equals("GameArt"), "GameArt style");
        check(ThemeIds.colour(ThemeIds.Role.BG, ThemeIds.GAMEART, false) == 0xFF0E0D0C,
                "gameart ground");
        check(ThemeIds.classic(ThemeIds.Role.BG, false) == 0xFFEEF2F0, "light mist bg");
        check(ThemeIds.colour(ThemeIds.Role.BG, ThemeIds.BLACK, false) == 0xFF000000, "black bg");
        check(ThemeIds.colour(ThemeIds.Role.BG, ThemeIds.AURORA, false) == 0xFF071219,
                "aurora palette");
        check(ThemeIds.colour(ThemeIds.Role.ACCENT, ThemeIds.IRIDESCENT, false) == 0xFF8FE3E0,
                "iridescent has a distinct focus accent");
        check(ThemeIds.colour(ThemeIds.Role.BANANA, ThemeIds.PAPER, false) == 0xFF2D5BA8
                        && ThemeIds.colour(ThemeIds.Role.ON_BANANA, ThemeIds.PAPER, false)
                                == 0xFFFFFFFF,
                "primary controls use each theme's primary fill and contrast color");
        check(ThemeIds.colour(ThemeIds.Role.BANANA, ThemeIds.IRIDESCENT, false)
                        != ThemeIds.colour(ThemeIds.Role.ACCENT, ThemeIds.IRIDESCENT, false),
                "primary and accent roles remain distinct when a theme defines both");
        System.out.println("ThemesTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
