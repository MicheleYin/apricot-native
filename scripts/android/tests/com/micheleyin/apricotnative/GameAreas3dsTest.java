package com.micheleyin.apricotnative;

public final class GameAreas3dsTest {
    public static void main(String[] args) {
        String[] ids = GameAreas3ds.ids();
        check(ids.length == 11, "3DS area count");
        check(GameAreas3ds.AMIIBO.equals(ids[3]), "Amiibo has a first-class area");
        check(GameAreas3ds.CONTENT.equals(ids[5]), "Mods, cheats, and textures share one area");
        check(GameAreas3ds.MULTIPLAYER.equals(ids[6]), "Multiplayer has a first-class area");
        check(GameAreas3ds.BUILD.equals(ids[7]), "Build is a first-class area");
        check(GameAreas3ds.FILES.equals(ids[8]), "Files follows Build");
        check(GameAreas3ds.ADVANCED.equals(ids[10]), "Advanced remains last");
        check(GameAreas3ds.area(GameAreas3ds.MODS) != null
                        && GameAreas3ds.CONTENT.equals(GameAreas3ds.area(GameAreas3ds.MODS).id)
                        && GameAreas3ds.CONTENT.equals(GameAreas3ds.area(GameAreas3ds.CHEATS).id)
                        && GameAreas3ds.CONTENT.equals(GameAreas3ds.area(GameAreas3ds.TEXTURES).id),
                "older mods, cheats, and textures ids open the combined area");
        check(GameAreas3ds.step(GameAreas3ds.CHEATS, 1).equals(GameAreas3ds.MULTIPLAYER),
                "stepping from an older content id continues after the combined area");
        check(GameAreas3ds.step(GameAreas3ds.ADVANCED, 1).equals(GameAreas3ds.GRAPHICS),
                "area stepping wraps forward");
        check(GameAreas3ds.step(GameAreas3ds.GRAPHICS, -1).equals(GameAreas3ds.ADVANCED),
                "area stepping wraps backward");
        check(GameAreas3ds.step("unknown", 1) == null, "unknown area is not stepped");
        check(GameHelp.area(GameAreas3ds.BUILD).contains("Build"),
                "Build area has 3DS help copy");
        check(GameHelp.area(GameAreas3ds.FILES).contains("folders"),
                "Files area help explains its contents");
        check(GameHelp.area(GameAreas3ds.CONTENT).contains("rebuild")
                        && GameHelp.area(GameAreas3ds.CONTENT).contains("PNG"),
                "content help covers mods that need a rebuild and PNG texture packs");
        check(GameHelp.area(GameAreas3ds.MULTIPLAYER).contains("Pocket Native 0.7.2"),
                "Multiplayer help says nearby play works with Pocket Native 0.7.2");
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
