package com.micheleyin.apricotnative;

/**
 * When the per-game settings page must be built again.
 * <p>
 * Device Settings and Peanuts rebuild on a configuration change. The game
 * settings page is an inline {@link SettingsPage} inside {@link GamePage}'s
 * area shell, and that shell only changes shape at 600 dp or on rotation.
 * A Custom theme paints a picture on the main wallpaper and the second-screen
 * panel; the display churn that follows can report a new {@code screenLayout}
 * without changing the page. Rebuilding for that report re-reads the native
 * snapshot and replaces the list a few seconds after the page opens.
 */
final class GameSettingsPageLayout {
    static final int WIDE_DP = 600;

    private GameSettingsPageLayout() {}

    /** Graphics, Game options, Controls, Amiibo, and Advanced. */
    static boolean settingsArea(String areaId) {
        return GameAreas3ds.GRAPHICS.equals(areaId)
                || GameAreas3ds.OPTIONS.equals(areaId)
                || GameAreas3ds.CONTROLS.equals(areaId)
                || GameAreas3ds.AMIIBO.equals(areaId)
                || GameAreas3ds.ADVANCED.equals(areaId);
    }

    /**
     * @param previousOrientation orientation the page was laid out for, or a
     *         negative value when the page has no recorded layout yet
     * @param previousWidthDp width the page was laid out for, or negative
     */
    static boolean needsRelayout(int previousOrientation, int orientation,
            int previousWidthDp, int widthDp) {
        if (previousOrientation < 0 || previousWidthDp < 0) return true;
        if (previousOrientation != orientation) return true;
        return wide(previousWidthDp) != wide(widthDp);
    }

    static boolean wide(int widthDp) {
        return widthDp >= WIDE_DP;
    }
}
