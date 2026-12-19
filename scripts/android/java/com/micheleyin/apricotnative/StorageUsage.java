package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Totals and per-game breakdown of user-visible game storage. */
final class StorageUsage {
    static final String PACK = "Pack";
    static final String SAVES = "Saves";
    static final String BUILD = "Shader/build";
    static final String CODE = "Compiled code";

    static final class Paths {
        final String id;
        final File gameFolder;
        final File saveFolder;
        final File buildFolder;
        final File codeFile;
        final String displayName;
        final boolean saveRequired;
        final boolean buildRequired;
        final boolean codeRequired;
        final String saveError;
        final String buildError;
        final String codeError;

        Paths(String id, File gameFolder, File saveFolder, File buildFolder, File codeFile) {
            this(id, gameFolder, saveFolder, buildFolder, codeFile, "", "", "", id);
        }

        Paths(String id, File gameFolder, File saveFolder, File buildFolder, File codeFile,
                String saveError, String buildError, String codeError) {
            this(id, gameFolder, saveFolder, buildFolder, codeFile,
                    saveError, buildError, codeError, id);
        }

        Paths(String id, File gameFolder, File saveFolder, File buildFolder, File codeFile,
                String saveError, String buildError, String codeError, String displayName) {
            this(id, gameFolder, saveFolder, buildFolder, codeFile,
                    saveError, buildError, codeError, displayName,
                    false, false, false);
        }

        Paths(String id, File gameFolder, File saveFolder, File buildFolder, File codeFile,
                String saveError, String buildError, String codeError, String displayName,
                boolean saveRequired, boolean buildRequired, boolean codeRequired) {
            if (id == null || id.isEmpty()) throw new IllegalArgumentException("game id is required");
            this.id = id;
            this.gameFolder = gameFolder;
            this.saveFolder = saveFolder;
            this.buildFolder = buildFolder;
            this.codeFile = codeFile;
            this.displayName = displayName == null || displayName.trim().isEmpty()
                    ? id : displayName;
            this.saveRequired = saveRequired;
            this.buildRequired = buildRequired;
            this.codeRequired = codeRequired;
            this.saveError = saveError == null ? "" : saveError;
            this.buildError = buildError == null ? "" : buildError;
            this.codeError = codeError == null ? "" : codeError;
        }
    }

    static final class Category {
        final String name;
        final long bytes;
        final String error;

        Category(String name, long bytes, String error) {
            this.name = name;
            this.bytes = Math.max(0L, bytes);
            this.error = error == null ? "" : error;
        }

        boolean available() { return error.isEmpty(); }
    }

    static final class GameBreakdown {
        final String id;
        final String displayName;
        final long bytes;
        final List<Category> categories;

        GameBreakdown(String id, List<Category> categories) {
            this(id, id, categories);
        }

        GameBreakdown(String id, String displayName, List<Category> categories) {
            this.id = id;
            this.displayName = displayName == null || displayName.trim().isEmpty()
                    ? id : displayName;
            this.categories = immutable(categories);
            long total = 0L;
            for (Category category : this.categories) total = safeAdd(total, category.bytes);
            this.bytes = total;
        }

        Category category(String name) {
            for (Category category : categories) if (category.name.equals(name)) return category;
            return new Category(name, 0L, "");
        }

        boolean complete() {
            for (Category category : categories) if (!category.available()) return false;
            return true;
        }
    }

    static final class OriginalBreakdown {
        final String name;
        final long bytes;
        final String error;

        OriginalBreakdown(String name, long bytes, String error) {
            this.name = name;
            this.bytes = Math.max(0L, bytes);
            this.error = error == null ? "" : error;
        }

        boolean available() { return error.isEmpty(); }
    }

    static final class Report {
        final long totalBytes;
        final List<GameBreakdown> games;
        final List<OriginalBreakdown> originals;
        final List<String> errors;
        final long reclaimableBytes;
        final boolean complete;

        Report(long totalBytes, List<GameBreakdown> games) {
            this(totalBytes, games, Collections.emptyList());
        }

        Report(long totalBytes, List<GameBreakdown> games, List<OriginalBreakdown> originals) {
            this(totalBytes, games, originals, Collections.emptyList());
        }

        Report(long totalBytes, List<GameBreakdown> games, List<OriginalBreakdown> originals,
                List<String> errors) {
            this.totalBytes = Math.max(0L, totalBytes);
            this.games = immutable(games);
            this.originals = immutable(originals);
            this.errors = immutable(errors);
            long reclaimable = 0L;
            boolean allMeasured = true;
            for (GameBreakdown game : this.games) allMeasured &= game.complete();
            for (OriginalBreakdown original : this.originals) {
                allMeasured &= original.available();
                reclaimable = safeAdd(reclaimable, original.bytes);
            }
            this.reclaimableBytes = reclaimable;
            this.complete = allMeasured && this.errors.isEmpty();
        }
    }

    static final class OutputSpace {
        final String targetPath;
        final long currentGameBytes;
        final boolean currentGameBytesAvailable;
        final long freeBytes;
        final String error;

        OutputSpace(String targetPath, long currentGameBytes,
                boolean currentGameBytesAvailable, long freeBytes, String error) {
            this.targetPath = targetPath == null ? "" : targetPath;
            this.currentGameBytes = Math.max(0L, currentGameBytes);
            this.currentGameBytesAvailable = currentGameBytesAvailable;
            this.freeBytes = Math.max(0L, freeBytes);
            this.error = error == null ? "" : error;
        }
    }

    private static final class Root {
        final String name;
        final File file;
        final boolean required;
        final String error;

        Root(String name, File file, boolean required, String error) {
            this.name = name;
            this.file = file;
            this.required = required;
            this.error = error == null ? "" : error;
        }
    }

    private static final class Measurement {
        final long bytes;
        final String error;

        Measurement(long bytes, String error) {
            this.bytes = bytes;
            this.error = error == null ? "" : error;
        }
    }

    private StorageUsage() {}

    static Report measure(List<Paths> games) {
        return measure(games, Collections.emptyList());
    }

    static Report measure(List<Paths> games, List<File> looseOriginals) {
        List<GameBreakdown> breakdown = new ArrayList<>();
        List<OriginalBreakdown> originals = new ArrayList<>();
        long total = 0L;
        if (games != null) {
            for (Paths game : games) {
                if (game == null) continue;
                GameBreakdown measured = measureGame(game);
                breakdown.add(measured);
                total = safeAdd(total, measured.bytes);
            }
        }
        if (looseOriginals != null) {
            for (File original : distinctFiles(looseOriginals)) {
                if (original == null) continue;
                Measurement measurement = measurePath(original, true, Collections.emptyList());
                originals.add(new OriginalBreakdown(original.getName(),
                        measurement.bytes, measurement.error));
            }
        }
        breakdown.sort(Comparator.comparingLong((GameBreakdown entry) -> entry.bytes).reversed()
                .thenComparing(entry -> entry.id, String.CASE_INSENSITIVE_ORDER));
        originals.sort(Comparator.comparingLong((OriginalBreakdown entry) -> entry.bytes).reversed()
                .thenComparing(entry -> entry.name, String.CASE_INSENSITIVE_ORDER));
        return new Report(total, breakdown, originals);
    }

    static GameBreakdown measureGame(Paths game) {
        if (game == null) return new GameBreakdown("", Collections.emptyList());
        List<Root> roots = new ArrayList<>();
        roots.add(new Root(SAVES, game.saveFolder, game.saveRequired, game.saveError));
        roots.add(new Root(BUILD, game.buildFolder, game.buildRequired, game.buildError));
        roots.add(new Root(CODE, game.codeFile, game.codeRequired, game.codeError));
        roots.add(new Root(PACK, game.gameFolder, true, ""));

        List<File> claimedRoots = new ArrayList<>();
        List<Category> categories = new ArrayList<>();
        for (Root root : roots) {
            if (root.file == null) {
                categories.add(new Category(root.name, 0L,
                        root.error.isEmpty() ? "" : root.error));
                continue;
            }
            File canonical;
            try {
                canonical = root.file.getCanonicalFile();
            } catch (IOException | SecurityException error) {
                categories.add(new Category(root.name, 0L,
                        pathError(root.file, "could not resolve path")));
                continue;
            }
            boolean alreadyClaimed = false;
            for (File claimed : claimedRoots) {
                if (claimed.equals(canonical) || sameOrNested(claimed, canonical)) {
                    alreadyClaimed = true;
                    break;
                }
            }
            if (alreadyClaimed) {
                categories.add(new Category(root.name, 0L,
                        root.error.isEmpty() ? "" : root.error));
                continue;
            }
            claimedRoots.add(canonical);
            List<File> exclusions = new ArrayList<>();
            for (Root other : roots) {
                if (other == root || other.file == null) continue;
                try {
                    File otherCanonical = other.file.getCanonicalFile();
                    if (sameOrNested(canonical, otherCanonical)) exclusions.add(otherCanonical);
                } catch (IOException | SecurityException ignored) {
                    // The other category reports its own path error.
                }
            }
            Measurement measured = root.error.isEmpty()
                    ? measurePath(canonical, root.required, exclusions)
                    : new Measurement(0L, root.error);
            categories.add(new Category(root.name, measured.bytes, measured.error));
        }
        categories.sort(Comparator.comparingInt(category -> categoryOrder(category.name)));
        return new GameBreakdown(game.id, game.displayName, categories);
    }

    private static int categoryOrder(String name) {
        if (PACK.equals(name)) return 0;
        if (SAVES.equals(name)) return 1;
        if (BUILD.equals(name)) return 2;
        return 3;
    }

    static OutputSpace measureOutput(File target, long currentGameBytes,
            boolean currentGameBytesAvailable) {
        if (target == null) {
            return new OutputSpace("", currentGameBytes, currentGameBytesAvailable,
                    0L, "build output folder is not configured");
        }
        try {
            File volume = target.getAbsoluteFile();
            while (volume != null && !volume.exists()) volume = volume.getParentFile();
            if (volume == null || !volume.isDirectory() || !volume.canRead()) {
                return new OutputSpace(target.getAbsolutePath(), currentGameBytes,
                        currentGameBytesAvailable, 0L,
                        pathError(target, "build output storage is unavailable"));
            }
            return new OutputSpace(target.getAbsolutePath(), currentGameBytes,
                    currentGameBytesAvailable, volume.getUsableSpace(), "");
        } catch (SecurityException error) {
            return new OutputSpace(target.getAbsolutePath(), currentGameBytes,
                    currentGameBytesAvailable, 0L,
                    pathError(target, "could not read free space"));
        }
    }

    static OutputSpace measureOutput(File target, File volumeRoot, long currentGameBytes,
            boolean currentGameBytesAvailable) {
        if (target == null || volumeRoot == null) {
            return new OutputSpace(target == null ? "" : target.getAbsolutePath(),
                    currentGameBytes, currentGameBytesAvailable, 0L,
                    "build output folder is not configured");
        }
        try {
            if (!volumeRoot.isDirectory() || !volumeRoot.canRead()) {
                return new OutputSpace(target.getAbsolutePath(), currentGameBytes,
                        currentGameBytesAvailable, 0L,
                        pathError(volumeRoot, "build output storage is unavailable"));
            }
            return new OutputSpace(target.getAbsolutePath(), currentGameBytes,
                    currentGameBytesAvailable, volumeRoot.getUsableSpace(), "");
        } catch (SecurityException error) {
            return new OutputSpace(target.getAbsolutePath(), currentGameBytes,
                    currentGameBytesAvailable, 0L,
                    pathError(volumeRoot, "could not read free space"));
        }
    }

    static OutputSpace measureRoot(File root) {
        if (root == null) {
            return new OutputSpace("", 0L, false, 0L, "storage folder is not configured");
        }
        try {
            if (!root.isDirectory() || !root.canRead()) {
                return new OutputSpace(root.getAbsolutePath(), 0L, false, 0L,
                        pathError(root, "storage folder is unavailable"));
            }
            return new OutputSpace(root.getAbsolutePath(), 0L, false,
                    root.getUsableSpace(), "");
        } catch (SecurityException error) {
            return new OutputSpace(root.getAbsolutePath(), 0L, false, 0L,
                    pathError(root, "could not read free space"));
        }
    }

    static String format(long bytes) {
        if (bytes < 0) bytes = 0;
        if (bytes < 1000L) return bytes + " B";
        if (bytes < 1_000_000L) return String.format(Locale.ROOT, "%.1f KB", bytes / 1000.0);
        if (bytes < 1_000_000_000L) return String.format(Locale.ROOT, "%.1f MB", bytes / 1_000_000.0);
        return String.format(Locale.ROOT, "%.1f GB", bytes / 1_000_000_000.0);
    }

    static int usedVsFreePermille(long usedBytes, long freeBytes) {
        if (usedBytes < 0 || freeBytes < 0) return -1;
        double total = (double) usedBytes + (double) freeBytes;
        if (total == 0d) return 0;
        return (int) Math.max(0, Math.min(1000, Math.round(1000d * usedBytes / total)));
    }

    static String summarize(Report report, int limit) {
        if (report == null || report.games.isEmpty()) return "No game data measured yet";
        StringBuilder text = new StringBuilder(report.complete ? "Total  ·  " : "At least  ·  ")
                .append(format(report.totalBytes));
        int shown = 0;
        for (GameBreakdown game : report.games) {
            if (game.bytes <= 0) continue;
            if (shown >= Math.max(0, limit)) break;
            text.append('\n').append(game.id).append("  ·  ").append(format(game.bytes));
            shown++;
        }
        int remaining = 0;
        for (GameBreakdown game : report.games) if (game.bytes > 0) remaining++;
        remaining -= shown;
        if (remaining > 0) {
            text.append('\n').append('+').append(remaining)
                    .append(remaining == 1 ? " more game" : " more games");
        }
        if (!report.complete) text.append("\nSome locations could not be read");
        return text.toString();
    }

    static long sizeOfDistinct(List<File> roots) {
        long total = 0L;
        for (File root : distinctFiles(roots)) {
            Measurement measured = measurePath(root, true, Collections.emptyList());
            if (!measured.error.isEmpty()) throw new IllegalStateException(measured.error);
            total = safeAdd(total, measured.bytes);
        }
        return total;
    }

    private static Measurement measurePath(File file, boolean required, List<File> exclusions) {
        if (file == null) return new Measurement(0L, "");
        try {
            File canonical = file.getCanonicalFile();
            if (!canonical.exists()) {
                return required
                        ? new Measurement(0L, pathError(file, "location is unavailable"))
                        : new Measurement(0L, "");
            }
            return new Measurement(sizeTree(canonical, exclusions), "");
        } catch (IOException | SecurityException error) {
            return new Measurement(0L, pathError(file,
                    error.getMessage() == null ? "could not read location" : error.getMessage()));
        }
    }

    private static long sizeTree(File file, List<File> exclusions) throws IOException {
        for (File exclusion : exclusions) if (exclusion.equals(file)) return 0L;
        if (java.nio.file.Files.isSymbolicLink(file.toPath())) {
            throw new IOException("contains a symbolic link");
        }
        if (file.isFile()) {
            if (!file.canRead()) throw new IOException("file is not readable");
            return Math.max(0L, file.length());
        }
        if (!file.isDirectory() || !file.canRead()) throw new IOException("folder is not readable");
        File[] children = file.listFiles();
        if (children == null) throw new IOException("could not list folder contents");
        long total = 0L;
        for (File child : children) total = safeAdd(total, sizeTree(child, exclusions));
        return total;
    }

    private static List<File> distinctFiles(List<File> files) {
        List<File> distinct = new ArrayList<>();
        if (files == null) return distinct;
        for (File candidate : files) {
            if (candidate == null) continue;
            boolean nested = false;
            for (int i = 0; i < distinct.size(); i++) {
                File existing = distinct.get(i);
                try {
                    File canonicalExisting = existing.getCanonicalFile();
                    File canonicalCandidate = candidate.getCanonicalFile();
                    if (sameOrNested(canonicalExisting, canonicalCandidate)) {
                        nested = true;
                        break;
                    }
                    if (sameOrNested(canonicalCandidate, canonicalExisting)) {
                        distinct.set(i, candidate);
                        nested = true;
                        break;
                    }
                } catch (IOException | SecurityException ignored) {
                    if (existing.equals(candidate)) {
                        nested = true;
                        break;
                    }
                }
            }
            if (!nested) distinct.add(candidate);
        }
        return distinct;
    }

    private static boolean sameOrNested(File parent, File child) {
        String a = parent.getPath();
        String b = child.getPath();
        return a.equals(b) || b.startsWith(a + File.separator);
    }

    private static String pathError(File file, String reason) {
        return (file == null ? "(unknown path)" : file.getPath()) + " — " + reason;
    }

    private static long safeAdd(long total, long addition) {
        if (addition <= 0) return total;
        if (Long.MAX_VALUE - total < addition) return Long.MAX_VALUE;
        return total + addition;
    }

    private static <T> List<T> immutable(List<T> values) {
        return Collections.unmodifiableList(new ArrayList<>(
                values == null ? Collections.emptyList() : values));
    }
}
