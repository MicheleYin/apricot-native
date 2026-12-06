package com.micheleyin.apricotnative;

/** JDK-only checks that second-display labels stay paired with actions (#34). */
public final class SecondDisplayChromeTest {
    public static void main(String[] args) {
        check(SecondDisplayChrome.buildPrimaryLabel().equals("Open Builds"),
                "build primary label");
        check(SecondDisplayChrome.buildSecondaryLabel().equals("Details"),
                "build secondary label");
        check(SecondDisplayChrome.buildPrimaryAction()
                        == SecondDisplayChrome.Action.OPEN_BUILDS,
                "build primary opens Builds");
        check(SecondDisplayChrome.buildSecondaryAction()
                        == SecondDisplayChrome.Action.SHOW_DETAILS,
                "build secondary opens game details");
        check(SecondDisplayChrome.buildSecondaryKey().equals("Y"),
                "build details keeps the Y shortcut");
        check(SecondDisplayChrome.buildTouchActionLabel().equals("Screens off"),
                "build screens-off is a touch-only action");
        check(SecondDisplayChrome.buildTouchAction() == SecondDisplayChrome.Action.SCREENS_OFF,
                "build touch action turns screens off");
        check(SecondDisplayChrome.isSelectedBuild("game-a", "game-a"),
                "focused active build shows build progress");
        check(!SecondDisplayChrome.isSelectedBuild("game-b", "game-a"),
                "another focused game keeps its own card");
        check(!SecondDisplayChrome.isSelectedBuild(null, "game-a"),
                "no focused game does not show build progress");

        check(SecondDisplayChrome.gamePrimaryLabel(true).equals("Play"), "ready → Play");
        check(SecondDisplayChrome.gamePrimaryLabel(false).equals("Build"), "unbuilt → Build");
        check(SecondDisplayChrome.gameSecondaryLabel().equals("Settings"), "game secondary");
        check(SecondDisplayChrome.gamePrimaryAction()
                        == SecondDisplayChrome.Action.PLAY_OR_BUILD,
                "game primary plays or builds");
        check(SecondDisplayChrome.gameSecondaryAction()
                        == SecondDisplayChrome.Action.OPEN_GAME_SETTINGS,
                "game secondary opens settings");
        check(SecondDisplayChrome.gamePageSecondaryLabel().equals("Close"),
                "game page secondary label");
        check(SecondDisplayChrome.gamePageSecondaryAction()
                        == SecondDisplayChrome.Action.BACK_TO_LIBRARY,
                "game page secondary closes to library");

        check(SecondDisplayChrome.settingsPrimaryLabel(true).equals("Back to library"),
                "hub/focused → Back to library");
        check(SecondDisplayChrome.settingsPrimaryLabel(false).equals("Back to hub"),
                "section → Back to hub");
        check(SecondDisplayChrome.settingsPrimaryAction(true)
                        == SecondDisplayChrome.Action.BACK_TO_LIBRARY,
                "hub action leaves Settings");
        check(SecondDisplayChrome.settingsPrimaryAction(false)
                        == SecondDisplayChrome.Action.BACK_TO_HUB,
                "section action returns to hub, not library");

        System.out.println("SecondDisplayChromeTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
