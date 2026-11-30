package io.github.pocketnative;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Discovers game folders under a user-chosen root. A game folder contains
 * {@code game.3ds}; compiled {@code title.so} is optional and not required to
 * appear in the library (building stays deferred).
 */
final class GameLibraryScan {
    private GameLibraryScan() {}

    static List<File> findGameFolders(File root) {
        return findGameFolders(root, 4);
    }

    static List<File> findGameFolders(File root, int maxDepth) {
        if (root == null || !root.isDirectory() || maxDepth < 0) {
            return Collections.emptyList();
        }
        Map<String, File> found = new LinkedHashMap<>();
        walk(root, 0, Math.max(0, maxDepth), found);
        return new ArrayList<>(found.values());
    }

    static boolean looksLikeGameFolder(File folder) {
        return folder != null
                && folder.isDirectory()
                && !folder.getName().startsWith(".")
                && new File(folder, "game.3ds").isFile();
    }

    static File titleCodeIn(File folder) {
        if (folder == null) return null;
        File code = new File(folder, "title.so");
        return code.isFile() ? code : null;
    }

    private static void walk(File directory, int depth, int maxDepth, Map<String, File> found) {
        if (looksLikeGameFolder(directory)) {
            found.putIfAbsent(directory.getName().toUpperCase(Locale.ROOT), directory);
            return;
        }
        if (depth >= maxDepth) {
            return;
        }
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child != null && child.isDirectory() && !child.getName().startsWith(".")) {
                walk(child, depth + 1, maxDepth, found);
            }
        }
    }
}
