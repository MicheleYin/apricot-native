package com.micheleyin.apricotnative;

/** Short, 3DS-specific explanations for game areas on the launcher companion. */
final class GameHelp {
    private GameHelp() {}

    static String area(String id) {
        if (GameAreas3ds.GRAPHICS.equals(id)) {
            return "Picture and speed settings for this game. Unchanged values follow Settings.";
        }
        if (GameAreas3ds.OPTIONS.equals(id)) {
            return "This game's profile options and per-game overrides.";
        }
        if (GameAreas3ds.CONTROLS.equals(id)) {
            return "Button mapping, touch controls, sticks, and input for this game. Unset values follow Settings.";
        }
        if (GameAreas3ds.SAVES.equals(id)) {
            return "Back up, import, restore, or clear this game's savedata.";
        }
        if (GameAreas3ds.contentArea(id)) {
            return "Import mods, Citra or Azahar cheats, or a PNG texture pack. Texture import, replace, and remove run in the background and show progress. A mod without a title ID is matched by folder name. Code mods and code cheats need a rebuild. Only PNG pictures load, not DDS or KTX.";
        }
        if (GameAreas3ds.MULTIPLAYER.equals(id)) {
            return "Local wireless starts off. Nearby play works with Apricot Native and Pocket Native 0.7.5 on the same processor. Azahar rooms are experimental.";
        }
        if (GameAreas3ds.BUILD.equals(id)) {
            return "Build or rebuild the native game pack, review baked content, or clear the build.";
        }
        if (GameAreas3ds.FILES.equals(id)) {
            return "Open the game's folders, move or pin it, or remove it from the library.";
        }
        if (GameAreas3ds.HELP.equals(id)) {
            return "Game details, diagnostics, and logs for a report.";
        }
        if (GameAreas3ds.ADVANCED.equals(id)) {
            return "Per-game advanced overrides. Without an override, global and built-in defaults apply.";
        }
        return "Game settings and actions.";
    }

    static String action(String id) {
        if ("play".equals(id)) return "Start this built game.";
        if ("build".equals(id)) return "Compile this 3DS title on the device.";
        if ("rebuild".equals(id)) return "Compile this game again with the current app version.";
        if ("update".equals(id)) return "Rebuild this pack with the current Apricot Native.";
        if ("clear-build".equals(id)) return "Remove compiled code and build metadata. Saves stay.";
        if ("folders".equals(id)) return "Choose which existing game, save, or shader folder this title uses.";
        if ("remove".equals(id)) return "Hide this title from the library. Its files stay on storage.";
        if ("pin".equals(id)) return "Add a shortcut that opens this game page.";
        if ("move".equals(id)) return "Move the game pack to another storage volume.";
        if ("save-report".equals(id)) return "Choose where to save this game's diagnostic report.";
        if ("share-report".equals(id)) return "Share this game's diagnostic report.";
        if ("save-export".equals(id)) return "Back up this game's savedata in an interop format.";
        if ("save-import".equals(id)) return "Import a backup after first making a safety copy of the current save.";
        if ("save-restore".equals(id)) return "Restore the last in-app safety backup.";
        if ("save-clear".equals(id)) return "Back up, then clear this game's savedata.";
        if ("save-folder".equals(id)) return "Choose the folder used for this game's savedata.";
        if ("open-builds".equals(id)) return "Open Builds to see this compile's stages and the queue.";
        return "";
    }

    static String actionTitle(String id) {
        if ("play".equals(id)) return "Play";
        if ("build".equals(id)) return "Build";
        if ("rebuild".equals(id)) return "Rebuild";
        if ("update".equals(id)) return "App version";
        if ("clear-build".equals(id)) return "Clear build";
        if ("folders".equals(id)) return "Game folders";
        if ("remove".equals(id)) return "Remove from list";
        if ("pin".equals(id)) return "Pin shortcut";
        if ("move".equals(id)) return "Move game";
        if ("save-report".equals(id)) return "Save report";
        if ("share-report".equals(id)) return "Share report";
        if ("save-export".equals(id)) return "Export save";
        if ("save-import".equals(id)) return "Import save";
        if ("save-restore".equals(id)) return "Restore save";
        if ("save-clear".equals(id)) return "Clear save";
        if ("save-folder".equals(id)) return "Save folder";
        if ("open-builds".equals(id)) return "Open Builds";
        return "Game action";
    }
}
