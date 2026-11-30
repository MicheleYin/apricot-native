package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Avoids duplicate library covers: once a title has a pack (settled
 * {@code game.3ds} folder), its loose original dump and a stale originals
 * title folder should not appear beside it.
 */
final class LibraryCoverage {
    private LibraryCoverage() {}

    /** Uppercase title IDs already represented by pack / game folders. */
    static Set<String> packTitleIds(Collection<File> gameFolders) {
        Set<String> ids = new HashSet<>();
        if (gameFolders == null) return ids;
        for (File folder : gameFolders) {
            if (folder == null) continue;
            ids.add(folder.getName().toUpperCase(Locale.ROOT));
        }
        return ids;
    }

    /**
     * Absolute paths of dumps remembered on packs ({@code original.txt} or
     * the {@code dump_source_*} preference value).
     */
    static Set<String> rememberedDumpPaths(Collection<File> gameFolders,
            java.util.function.Function<String, String> dumpSourcePref) {
        Set<String> paths = new HashSet<>();
        if (gameFolders == null) return paths;
        for (File folder : gameFolders) {
            if (folder == null) continue;
            String fromFile = readOriginalMarker(folder);
            if (!fromFile.isEmpty()) {
                addPath(paths, fromFile);
            }
            if (dumpSourcePref != null) {
                String fromPref = dumpSourcePref.apply(folder.getName());
                if (fromPref != null && !fromPref.isEmpty()) {
                    addPath(paths, fromPref);
                }
            }
        }
        return paths;
    }

    /**
     * True when {@code dump} should stay out of the library because a pack
     * already covers its title (by remembered path or NCSD title ID).
     */
    static boolean dumpSupersededByPack(File dump, Set<String> packTitleIds,
            Set<String> rememberedDumpPaths) {
        if (dump == null || !dump.isFile()) return true;
        if (rememberedDumpPaths != null && !rememberedDumpPaths.isEmpty()) {
            try {
                if (rememberedDumpPaths.contains(dump.getCanonicalPath())) {
                    return true;
                }
            } catch (IOException error) {
                if (rememberedDumpPaths.contains(dump.getAbsolutePath())) {
                    return true;
                }
            }
        }
        if (packTitleIds == null || packTitleIds.isEmpty()) return false;
        String id = NcsdTitleId.tryRead(dump);
        return id != null && packTitleIds.contains(id.toUpperCase(Locale.ROOT));
    }

    /**
     * When the same title ID exists under packs and under originals, keep the
     * packs folder (or any folder not under {@code originalsRoot}).
     */
    static File preferPackOverOriginals(File existing, File candidate, File packsRoot,
            File originalsRoot) {
        if (existing == null) return candidate;
        if (candidate == null) return existing;
        boolean existingInPacks = underRoot(existing, packsRoot);
        boolean candidateInPacks = underRoot(candidate, packsRoot);
        if (candidateInPacks && !existingInPacks) return candidate;
        if (existingInPacks && !candidateInPacks) return existing;
        boolean existingInOriginals = underRoot(existing, originalsRoot);
        boolean candidateInOriginals = underRoot(candidate, originalsRoot);
        if (existingInOriginals && !candidateInOriginals) return candidate;
        return existing;
    }

    static boolean underRoot(File folder, File root) {
        if (folder == null || root == null) return false;
        try {
            String folderPath = folder.getCanonicalPath();
            String rootPath = root.getCanonicalPath();
            return folderPath.equals(rootPath)
                    || folderPath.startsWith(rootPath + File.separator);
        } catch (IOException error) {
            return false;
        }
    }

    private static String readOriginalMarker(File packFolder) {
        File marker = new File(packFolder, "original.txt");
        if (!marker.isFile()) return "";
        try {
            return new String(Files.readAllBytes(marker.toPath()), StandardCharsets.UTF_8).trim();
        } catch (IOException error) {
            return "";
        }
    }

    private static void addPath(Set<String> paths, String path) {
        if (path == null || path.isEmpty()) return;
        File file = new File(path);
        try {
            paths.add(file.getCanonicalPath());
        } catch (IOException error) {
            paths.add(file.getAbsolutePath());
        }
    }
}
