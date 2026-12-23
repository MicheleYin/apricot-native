package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Discovers game folders and loose ROM dumps under a user-chosen root.
 * A game folder contains {@code game.3ds}. Compiled {@code title.so} is kept
 * in the pack after a build so the app can reinstall {@code code/&lt;id&gt;.so}
 * without rebuilding; it is optional for listing (building stays deferred).
 */
final class GameLibraryScan {
    static final int DEFAULT_MAX_DEPTH = 6;

    private GameLibraryScan() {}

    static List<File> findGameFolders(File root) {
        return findGameFolders(root, DEFAULT_MAX_DEPTH);
    }

    static List<File> findGameFolders(File root, int maxDepth) {
        if (root == null || !root.isDirectory() || maxDepth < 0) {
            return Collections.emptyList();
        }
        Map<String, File> found = new LinkedHashMap<>();
        walkGames(root, 0, Math.max(0, maxDepth), found);
        return new ArrayList<>(found.values());
    }

    /**
     * ROM dumps under {@code root} that are not already inside a title folder
     * ({@code …/&lt;titleId&gt;/game.3ds}). The library shows these as Build
     * needed covers; compile settles them into packs.
     */
    static List<File> findLooseRoms(File root) {
        return findLooseRoms(root, DEFAULT_MAX_DEPTH);
    }

    static List<File> findLooseRoms(File root, int maxDepth) {
        if (root == null || !root.isDirectory() || maxDepth < 0) {
            return Collections.emptyList();
        }
        List<File> found = new ArrayList<>();
        walkRoms(root, 0, Math.max(0, maxDepth), found);
        return found;
    }

    /** Finds another dump of a title under a configured root, excluding one path. */
    static File findRomForTitle(File root, long titleId, File excluded) {
        if (root == null || !root.isDirectory()) {
            return null;
        }
        return findRomForTitle(root, 0, DEFAULT_MAX_DEPTH, titleId, excluded);
    }

    private static File findRomForTitle(File directory, int depth, int maxDepth,
                                        long titleId, File excluded) {
        File[] children = directory.listFiles();
        if (children == null) {
            return null;
        }
        for (File child : children) {
            if (child == null || child.getName().startsWith(".")) {
                continue;
            }
            if (child.isFile() && isSupportedRom(child) && !TitleUpdateDump.isAddonContent(child)
                    && !sameFile(child, excluded)) {
                Long foundId = TitleUpdateDump.tryReadBaseTitleId(child);
                if (foundId != null && foundId == titleId) {
                    return child;
                }
            }
        }
        if (depth >= maxDepth) {
            return null;
        }
        for (File child : children) {
            if (child != null && child.isDirectory() && !child.getName().startsWith(".")) {
                File found = findRomForTitle(child, depth + 1, maxDepth, titleId, excluded);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean sameFile(File first, File second) {
        if (first == null || second == null) {
            return false;
        }
        try {
            return first.getCanonicalFile().equals(second.getCanonicalFile());
        } catch (IOException error) {
            return first.getAbsoluteFile().equals(second.getAbsoluteFile());
        }
    }

    static boolean looksLikeGameFolder(File folder) {
        return folder != null
                && folder.isDirectory()
                && !folder.getName().startsWith(".")
                && new File(folder, "game.3ds").isFile();
    }

    static boolean isSupportedRom(File file) {
        if (file == null || !file.isFile() || file.getName().startsWith(".")) {
            return false;
        }
        String name = file.getName().toLowerCase(Locale.ROOT);
        for (String extension : PageModels.ROM_EXTENSIONS) {
            if (name.endsWith(extension)) {
                return true;
            }
        }
        return false;
    }

    static File titleCodeIn(File folder) {
        if (folder == null) return null;
        File code = new File(folder, "title.so");
        return code.isFile() ? code : null;
    }

    /**
     * True when {@code rom} is {@code packsRoot/<titleId>/game.3ds} — rebuild
     * in place. Title folders under originals are first builds into packs.
     */
    static boolean isPackRebuild(File rom, File packsRoot) {
        if (rom == null || packsRoot == null || !rom.isFile()
                || !"game.3ds".equalsIgnoreCase(rom.getName())) {
            return false;
        }
        File folder = rom.getParentFile();
        File parent = folder == null ? null : folder.getParentFile();
        if (parent == null) {
            return false;
        }
        try {
            return parent.getCanonicalFile().equals(packsRoot.getCanonicalFile());
        } catch (IOException error) {
            return false;
        }
    }

    private static void walkGames(File directory, int depth, int maxDepth, Map<String, File> found) {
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
            if (child != null && child.isDirectory() && !child.getName().startsWith(".")
                    && !"download-play".equals(child.getName())) {
                walkGames(child, depth + 1, maxDepth, found);
            }
        }
    }

    private static void walkRoms(File directory, int depth, int maxDepth, List<File> found) {
        if (looksLikeGameFolder(directory)) {
            // Settled library folders are listed separately; skip their game.3ds.
            return;
        }
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child == null || child.getName().startsWith(".")) {
                continue;
            }
            if (child.isFile()
                    && isSupportedRom(child)
                    && !"game.3ds".equalsIgnoreCase(child.getName())
                    && !TitleUpdateDump.isAddonContent(child)) {
                // Title updates / DLC bake beside a base dump — not their own covers.
                found.add(child);
            } else if (child.isDirectory() && depth < maxDepth) {
                walkRoms(child, depth + 1, maxDepth, found);
            }
        }
    }
}
