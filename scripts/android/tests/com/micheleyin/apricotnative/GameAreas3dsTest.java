package com.micheleyin.apricotnative;

public final class GameAreas3dsTest {
    public static void main(String[] args) {
        String[] ids = GameAreas3ds.ids();
        check(ids.length == 13, "3DS area count");
        check(GameAreas3ds.AMIIBO.equals(ids[3]), "Amiibo has a first-class area");
        check(GameAreas3ds.MODS.equals(ids[5]), "Mods has a first-class area");
        check(GameAreas3ds.CHEATS.equals(ids[6]), "Cheats has a first-class area");
        check(GameAreas3ds.TEXTURES.equals(ids[7]), "Textures has a first-class area");
        check(GameAreas3ds.MULTIPLAYER.equals(ids[8]), "Multiplayer has a first-class area");
        check(GameAreas3ds.BUILD.equals(ids[9]), "Build is a first-class area");
        check(GameAreas3ds.FILES.equals(ids[10]), "Files follows Build");
        check(GameAreas3ds.ADVANCED.equals(ids[12]), "Advanced remains last");
        check(GameAreas3ds.step(GameAreas3ds.ADVANCED, 1).equals(GameAreas3ds.GRAPHICS),
                "area stepping wraps forward");
        check(GameAreas3ds.step(GameAreas3ds.GRAPHICS, -1).equals(GameAreas3ds.ADVANCED),
                "area stepping wraps backward");
        check(GameAreas3ds.step("unknown", 1) == null, "unknown area is not stepped");
        check(GameHelp.area(GameAreas3ds.BUILD).contains("Build"),
                "Build area has 3DS help copy");
        check(GameHelp.area(GameAreas3ds.FILES).contains("folders"),
                "Files area help explains its contents");
        check(GameHelp.area(GameAreas3ds.MODS).contains("rebuild"),
                "Mods help says code mods need a rebuild");
        check(GameHelp.area(GameAreas3ds.TEXTURES).contains("PNG"),
                "Textures help says only PNG loads");
        check(GameHelp.area(GameAreas3ds.MULTIPLAYER).contains("same app version"),
                "Multiplayer help says everyone needs the same app version");
        for (String action : new String[] {
                "build", "rebuild", "update", "clear-build", "folders", "move", "pin",
                "remove", "save-report", "share-report", "save-export", "save-import",
                "save-restore", "save-clear", "save-folder"}) {
            check(!GameHelp.action(action).isEmpty(), action + " help copy exists");
        }
        System.out.println("GameAreas3dsTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
