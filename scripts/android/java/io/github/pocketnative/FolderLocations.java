package io.github.pocketnative;

import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;

/** Global storage roots and per-game folder overrides (user-chosen paths only). */
final class FolderLocations {
    static final String GAME_ROOT = "game_files_root";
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
