package com.micheleyin.apricotnative;

import java.io.File;

/**
 * Removes compiled-game and build-staging artifacts so a title shows as
 * Build needed and can be compiled again. Saves and {@code game.3ds} stay.
 */
final class BuildCleanup {
    private BuildCleanup() {}

    /**
     * @return short summary of what was removed (for a toast)
     */
    static String clear(File gameFolder, File filesDir, File packsRoot, File noBackupBuild) {
        if (gameFolder == null) return "nothing to clear";
        String id = gameFolder.getName();
        int removed = 0;
        removed += deleteFile(TitleCode.inApp(filesDir, id));
        removed += deleteFile(new File(gameFolder, "title.so"));
        removed += deleteFile(new File(gameFolder, "built.txt"));
        removed += deleteFile(new File(gameFolder, "kit.txt"));
        // Part files from an interrupted install
        removed += deleteFile(new File(TitleCode.inApp(filesDir, id).getPath() + ".part"));
        removed += deleteFile(new File(gameFolder, "title.so.part"));
        if (packsRoot != null) {
            removed += deleteTree(new File(packsRoot, ".built-" + id));
            // Shared staging dirs only when they look idle for this title
            File building = new File(packsRoot, ".building");
            if (building.isDirectory()) {
                removed += deleteTree(building);
            }
            File incoming = new File(packsRoot, ".incoming");
            if (incoming.isDirectory()) {
                removed += deleteTree(incoming);
            }
        }
        if (noBackupBuild != null && noBackupBuild.isDirectory()) {
            removed += deleteTree(noBackupBuild);
        }
        return removed == 0
                ? "No build files to clear"
                : ("Cleared " + removed + " build file" + (removed == 1 ? "" : "s")
                + ". Saves and the game file stay.");
    }

    private static int deleteFile(File file) {
        if (file == null || !file.isFile()) return 0;
        //noinspection ResultOfMethodCallIgnored
        file.setWritable(true);
        return file.delete() ? 1 : 0;
    }

    private static int deleteTree(File file) {
        if (file == null || !file.exists()) return 0;
        int count = 0;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                count += deleteTree(child);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.setWritable(true);
        if (file.delete()) count++;
        return count;
    }
}
