package com.micheleyin.apricotnative;

import java.util.List;

/** JDK-only checks for per-game Saves page contract (#47). */
public final class GameSavesCatalogTest {
    public static void main(String[] args) {
        List<String> actions = GameSavesCatalog.alwaysVisibleActions();
        check(actions.contains(GameSavesCatalog.EXPORT_BACKUP), "export row");
        check(actions.contains(GameSavesCatalog.IMPORT_SAVE), "import row");
        check(actions.contains(GameSavesCatalog.CLEAR_SAVE), "clear row");
        check(actions.contains(GameSavesCatalog.SAVE_FOLDER), "save folder row");
        check(!actions.contains(GameSavesCatalog.RESTORE_SAFETY),
                "restore is conditional, not always listed");

        check(GameSavesCatalog.includesRestoreWhenBackupExists(true),
                "restore shown when backup exists");
        check(!GameSavesCatalog.includesRestoreWhenBackupExists(false),
                "restore hidden without backup");

        List<String> formats = GameSavesCatalog.exportFormatChoices();
        check(formats.contains(GameSavesCatalog.EXPORT_APRICOT), "Apricot ZIP choice");
        check(formats.contains(GameSavesCatalog.EXPORT_CITRA), "Citra/Azahar ZIP choice");
        check(formats.size() == 2, "two export formats");

        System.out.println("GameSavesCatalogTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
