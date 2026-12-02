package com.micheleyin.apricotnative;

/** JDK-only checks for theme ids through Wave 3C. */
public final class ThemesTest {
    public static void main(String[] args) {
        check(ThemeIds.ALL.length == 6, "wave 3C ships six themes");
        check(ThemeIds.known("gameart").equals(ThemeIds.GAMEART), "gameart known");
        check(ThemeIds.known("custom").equals(ThemeIds.CUSTOM), "custom known");
        check(ThemeIds.name(ThemeIds.GAMEART).equals("Game art"), "game art name");
        check(ThemeIds.name(ThemeIds.CUSTOM).equals("Custom"), "custom name");
        check(ThemeIds.line(ThemeIds.GAMEART).toLowerCase().contains("game"), "game art line");
        check(ThemeIds.paintsBackdrop(ThemeIds.GAMEART), "gameart paints backdrop");
        check(ThemeIds.paintsBackdrop(ThemeIds.CUSTOM), "custom paints backdrop");
        check(ThemeIds.backdropMoves(ThemeIds.GAMEART), "gameart may move while fading");
        check(!ThemeIds.backdropMoves(ThemeIds.CUSTOM), "custom is still");
        check(ThemeIds.styleName(ThemeIds.GAMEART).equals("GameArt"), "GameArt style");
        check(ThemeIds.colour(ThemeIds.Role.BG, ThemeIds.GAMEART, false) == 0xFF0E0D0C,
                "gameart ground");
        check(ThemeIds.classic(ThemeIds.Role.BG, false) == 0xFFEEF2F0, "light mist bg");
        check(ThemeIds.colour(ThemeIds.Role.BG, ThemeIds.BLACK, false) == 0xFF000000, "black bg");
        System.out.println("ThemesTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
