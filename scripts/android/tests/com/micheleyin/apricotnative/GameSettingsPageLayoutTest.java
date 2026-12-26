package com.micheleyin.apricotnative;

/** JDK-only checks for when the game settings page must be laid out again. */
public final class GameSettingsPageLayoutTest {
    public static void main(String[] args) {
        check(GameSettingsPageLayout.settingsArea(GameAreas3ds.GRAPHICS)
                        && GameSettingsPageLayout.settingsArea(GameAreas3ds.OPTIONS)
                        && GameSettingsPageLayout.settingsArea(GameAreas3ds.CONTROLS)
                        && GameSettingsPageLayout.settingsArea(GameAreas3ds.AMIIBO)
                        && GameSettingsPageLayout.settingsArea(GameAreas3ds.ADVANCED),
                "game settings areas use the settings page");
        check(!GameSettingsPageLayout.settingsArea(GameAreas3ds.FILES)
                        && !GameSettingsPageLayout.settingsArea(GameAreas3ds.SAVES)
                        && !GameSettingsPageLayout.settingsArea(GameAreas3ds.BUILD)
                        && !GameSettingsPageLayout.settingsArea(null),
                "other game areas stay outside the settings page");

        check(!GameSettingsPageLayout.needsRelayout(2, 2, 840, 836),
                "width jitter that stays on the wide side keeps the page");
        check(!GameSettingsPageLayout.needsRelayout(1, 1, 411, 400),
                "width jitter that stays on the narrow side keeps the page");
        check(GameSettingsPageLayout.needsRelayout(2, 1, 840, 840),
                "rotation lays the settings page out again");
        check(GameSettingsPageLayout.needsRelayout(2, 2, 640, 560),
                "crossing 600 dp lays the settings page out again");
        check(GameSettingsPageLayout.needsRelayout(-1, 2, 840, 840),
                "a page with no recorded layout is laid out");
        check(GameSettingsPageLayout.wide(600) && !GameSettingsPageLayout.wide(599),
                "600 dp is the wide game-page threshold");

        System.out.println("GameSettingsPageLayoutTest passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
