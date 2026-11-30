package com.micheleyin.apricotnative;

import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;

/**
 * User-chosen storage roots.
 * <ul>
 *   <li>{@link #PACKS_ROOT} — settled title folders ({@code game.3ds} packs) for the library</li>
 *   <li>{@link #ORIGINALS_ROOT} — loose ROM dumps for the build queue</li>
 *   <li>Optional {@link #SAVE_ROOT} / {@link #BUILD_ROOT} — defaults stay inside each pack</li>
 * </ul>
 * Legacy key {@code game_files_root} is the packs root (same value).
 */
final class FolderLocations {
    /** Settled packs / library game folders (legacy name kept for prefs compatibility). */
    static final String PACKS_ROOT = "game_files_root";
    /** @deprecated use {@link #PACKS_ROOT} */
    @Deprecated
    static final String GAME_ROOT = PACKS_ROOT;
    /** Loose original dumps (.3ds / .cia / …) for building. */
    static final String ORIGINALS_ROOT = "originals_root";
    static final String SAVE_ROOT = "save_files_root";
    static final String BUILD_ROOT = "build_data_root";

    private FolderLocations() {}

    static String saveKey(String id) { return "save_folder_" + id; }
    static String buildKey(String id) { return "build_folder_" + id; }

    static File configuredRoot(SharedPreferences prefs, String key) {
        String path = prefs.getString(key, null);
        return path == null || path.isEmpty() ? null : new File(path);
    }

    static File requireRoot(SharedPreferences prefs, String key, String label) throws IOException {
        File root = configuredRoot(prefs, key);
        if (root == null) {
            throw new IOException("choose a " + label + " folder in Settings > Storage");
        }
        if (!root.isDirectory() || !root.canRead() || !root.canWrite()) {
            throw new IOException("the selected " + label + " folder is not available or writable");
        }
        return root;
    }

    /** Library packs folder (settled title IDs). */
    static File packsRoot(SharedPreferences prefs) {
        return configuredRoot(prefs, PACKS_ROOT);
    }

    static File requirePacksRoot(SharedPreferences prefs) throws IOException {
        return requireRoot(prefs, PACKS_ROOT, "game packs");
    }

    /**
     * Loose originals folder. Falls back to packs root when unset so existing
     * installs that used one shared base folder keep working.
     */
    static File originalsRoot(SharedPreferences prefs) {
        File originals = configuredRoot(prefs, ORIGINALS_ROOT);
        return originals != null ? originals : packsRoot(prefs);
    }

    static File requireOriginalsRoot(SharedPreferences prefs) throws IOException {
        File originals = configuredRoot(prefs, ORIGINALS_ROOT);
        if (originals != null) {
            return requireRoot(prefs, ORIGINALS_ROOT, "original dumps");
        }
        return requirePacksRoot(prefs);
    }

    static boolean originalsExplicit(SharedPreferences prefs) {
        return configuredRoot(prefs, ORIGINALS_ROOT) != null;
    }

    static File saveDirectory(SharedPreferences prefs, String id, File gameFolder) throws IOException {
        String path = prefs.getString(saveKey(id), null);
        if (path != null) return SaveArchive.saveDirectory(gameFolder, new File(path));
        String root = prefs.getString(SAVE_ROOT, null);
        return SaveArchive.saveDirectory(gameFolder, root == null ? null : new File(new File(root), id));
    }

    static File shaderDataDirectory(SharedPreferences prefs, String id) {
        String path = prefs.getString(buildKey(id), null);
        if (path != null) return new File(path);
        String root = prefs.getString(BUILD_ROOT, null);
        return root == null ? null : new File(new File(root), id);
    }
}
