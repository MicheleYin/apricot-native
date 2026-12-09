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
    static final class Paths {
        final String id;
        final File gameFolder;
        final File saveFolder;
        final File buildFolder;
        final File codeFile;

        Paths(String id, File gameFolder, File saveFolder, File buildFolder, File codeFile) {
            if (id == null || id.isEmpty()) {
                throw new IllegalArgumentException("game id is required");
            }
            this.id = id;
            this.gameFolder = gameFolder;
            this.saveFolder = saveFolder;
            this.buildFolder = buildFolder;
            this.codeFile = codeFile;
        }
    }

    static final class GameBreakdown {
        final String id;
        final long bytes;

        GameBreakdown(String id, long bytes) {
            this.id = id;
            this.bytes = Math.max(0L, bytes);
        }
    }

    static final class Report {
        final long totalBytes;
        final List<GameBreakdown> games;

        Report(long totalBytes, List<GameBreakdown> games) {
            this.totalBytes = Math.max(0L, totalBytes);
            this.games = Collections.unmodifiableList(new ArrayList<>(
                    games == null ? Collections.emptyList() : games));
        }
    }

    private StorageUsage() {}

    static Report measure(List<Paths> games) {
        List<GameBreakdown> breakdown = new ArrayList<>();
        long total = 0L;
        if (games != null) {
            for (Paths game : games) {
                if (game == null) continue;
                long bytes = bytesFor(game);
                breakdown.add(new GameBreakdown(game.id, bytes));
                total = safeAdd(total, bytes);
            }
        }
        breakdown.sort(Comparator
                .comparingLong((GameBreakdown entry) -> entry.bytes).reversed()
                .thenComparing(entry -> entry.id, String.CASE_INSENSITIVE_ORDER));
        return new Report(total, breakdown);
    }

    static String format(long bytes) {
        if (bytes < 0) bytes = 0;
        if (bytes < 1000L) {
            return bytes + " B";
        }
        if (bytes < 1_000_000L) {
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1000.0);
        }
        if (bytes < 1_000_000_000L) {
            return String.format(Locale.ROOT, "%.1f MB", bytes / 1_000_000.0);
        }
        return String.format(Locale.ROOT, "%.1f GB", bytes / 1_000_000_000.0);
    }

    static String summarize(Report report, int limit) {
        if (report == null || report.games.isEmpty()) {
            return "No game data measured yet";
        }
        StringBuilder text = new StringBuilder("Total  ·  ").append(format(report.totalBytes));
        int shown = 0;
        for (GameBreakdown game : report.games) {
            if (game.bytes <= 0) continue;
            if (shown >= Math.max(0, limit)) break;
            text.append('\n').append(game.id).append("  ·  ").append(format(game.bytes));
            shown++;
        }
        int remaining = 0;
        for (GameBreakdown game : report.games) {
            if (game.bytes > 0) remaining++;
        }
        remaining -= shown;
        if (remaining > 0) {
            text.append('\n').append('+').append(remaining)
                    .append(remaining == 1 ? " more game" : " more games");
        }
        return text.toString();
    }

    private static long bytesFor(Paths game) {
        List<File> roots = new ArrayList<>();
        addExisting(roots, game.gameFolder);
        addExisting(roots, game.saveFolder);
        addExisting(roots, game.buildFolder);
        addExisting(roots, game.codeFile);
        return sizeOfDistinct(roots);
    }

    private static void addExisting(List<File> roots, File file) {
        if (file == null) return;
        try {
            File canonical = file.getCanonicalFile();
            if (canonical.exists()) {
                roots.add(canonical);
            }
        } catch (IOException ignored) {
        }
    }

    static long sizeOfDistinct(List<File> roots) {
        List<File> distinct = new ArrayList<>();
        for (File candidate : roots) {
            if (candidate == null) continue;
            boolean nested = false;
            for (int i = 0; i < distinct.size(); i++) {
                File existing = distinct.get(i);
                if (sameOrNested(existing, candidate)) {
                    nested = true;
                    break;
                }
                if (sameOrNested(candidate, existing)) {
                    distinct.set(i, candidate);
                    nested = true;
                    break;
                }
            }
            if (!nested) {
                distinct.add(candidate);
            }
        }
        long total = 0L;
        for (File root : distinct) {
            total = safeAdd(total, sizeQuietly(root));
        }
        return total;
    }

    private static boolean sameOrNested(File parent, File child) {
        String a = parent.getPath();
        String b = child.getPath();
        return a.equals(b) || b.startsWith(a + File.separator);
    }

    private static long sizeQuietly(File file) {
        try {
            if (file.isFile()) {
                return Math.max(0L, file.length());
            }
            if (file.isDirectory()) {
                return StorageLane.directorySize(file);
            }
        } catch (IOException ignored) {
        }
        return 0L;
    }

    private static long safeAdd(long total, long addition) {
        if (addition <= 0) return total;
        if (Long.MAX_VALUE - total < addition) return Long.MAX_VALUE;
        return total + addition;
    }
}
