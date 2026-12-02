package com.micheleyin.apricotnative;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Titles and export-format choices on the per-game Saves page (#47).
 * Keeps the UI contract testable without wiring PocketUi.
 */
final class GameSavesCatalog {
    static final String EXPORT_BACKUP = "Export backup";
    static final String IMPORT_SAVE = "Import save";
    static final String RESTORE_SAFETY = "Restore last safety backup";
    static final String CLEAR_SAVE = "Clear save";
    static final String SAVE_FOLDER = "Save folder";
    static final String SECTION_ACTIONS = "Save data";
    static final String SECTION_FOLDER = "Save folder";

    /** Export format picker labels (order shown to the player). */
    static final String EXPORT_APRICOT = "Apricot Native ZIP";
    static final String EXPORT_CITRA = "Citra / Azahar ZIP";

    private GameSavesCatalog() {}

    /** Always-visible action rows (restore appears only when a backup exists). */
    static List<String> alwaysVisibleActions() {
        return Collections.unmodifiableList(Arrays.asList(
                EXPORT_BACKUP, IMPORT_SAVE, CLEAR_SAVE, SAVE_FOLDER));
    }

    static List<String> exportFormatChoices() {
        return Collections.unmodifiableList(Arrays.asList(EXPORT_APRICOT, EXPORT_CITRA));
    }

    static boolean includesRestoreWhenBackupExists(boolean backupExists) {
        return backupExists;
    }
}
