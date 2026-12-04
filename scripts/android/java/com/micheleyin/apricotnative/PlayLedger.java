package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Small cross-process play-time ledger shared by the launcher and game activity. */
final class PlayLedger {
    static final class Stats {
        final long lastPlayed;
        final long addedAt;
        final long playTime;
        final long lastRun;

        Stats(long lastPlayed, long addedAt, long playTime, long lastRun) {
            this.lastPlayed = Math.max(0, lastPlayed);
            this.addedAt = Math.max(0, addedAt);
            this.playTime = Math.max(0, playTime);
            this.lastRun = Math.max(0, lastRun);
        }
    }

    private PlayLedger() {}

    static Map<String, Stats> read(File file) throws IOException {
        Map<String, Stats> result = new LinkedHashMap<>();
        if (file == null || !file.isFile()) return result;
        for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
            String[] fields = line.split("\t", -1);
            if (fields.length < 3 || fields.length > 5) continue;
            try {
                String id = new String(Base64.getUrlDecoder().decode(fields[0]),
                        StandardCharsets.UTF_8).toUpperCase(Locale.ROOT);
                if (id.isEmpty()) continue;
                long addedAt = fields.length >= 4 ? Long.parseLong(fields[2]) : 0;
                long playTime = Long.parseLong(fields[fields.length == 3 ? 2 : 3]);
                long lastRun = fields.length == 5 ? Long.parseLong(fields[4]) : 0;
                result.put(id, new Stats(Long.parseLong(fields[1]), addedAt, playTime,
                        lastRun));
            } catch (IllegalArgumentException ignored) {
                // Ignore a malformed row without losing other games' statistics.
            }
        }
        return result;
    }

    static void record(File file, String id, long playedAt, long duration) throws IOException {
        record(file, id, playedAt, duration, duration);
    }

    static void record(File file, String id, long playedAt, long duration, long lastRun)
            throws IOException {
        if (file == null || id == null || id.isEmpty()) return;
        Map<String, Stats> stats = read(file);
        String key = id.toUpperCase(Locale.ROOT);
        Stats old = stats.get(key);
        long total = old == null ? 0 : old.playTime;
        stats.put(key, new Stats(Math.max(0, playedAt), old == null ? 0 : old.addedAt,
                saturatedAdd(total, duration), lastRun));
        write(file, stats);
    }

    static Stats rememberAdded(Map<String, Stats> stats, String id, long fileTime, long now) {
        if (id == null || id.isEmpty()) return new Stats(0, 0, 0, 0);
        String key = id.toUpperCase(Locale.ROOT);
        Stats old = stats.get(key);
        if (old != null && old.addedAt > 0) return old;
        long firstSeen = fileTime > 0 && fileTime <= now ? fileTime : now;
        Stats added = new Stats(old == null ? 0 : old.lastPlayed, firstSeen,
                old == null ? 0 : old.playTime, old == null ? 0 : old.lastRun);
        stats.put(key, added);
        return added;
    }

    static void write(File file, Map<String, Stats> stats) throws IOException {
        if (file == null) return;
        StringBuilder contents = new StringBuilder();
        for (Map.Entry<String, Stats> entry : stats.entrySet()) {
            String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(
                    entry.getKey().getBytes(StandardCharsets.UTF_8));
            contents.append(encoded).append('\t').append(entry.getValue().lastPlayed)
                    .append('\t').append(entry.getValue().addedAt)
                    .append('\t').append(entry.getValue().playTime)
                    .append('\t').append(entry.getValue().lastRun).append('\n');
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Could not create play history folder: " + parent);
        }
        File temp = new File(file.getPath() + ".tmp");
        Files.write(temp.toPath(), contents.toString().getBytes(StandardCharsets.UTF_8));
        try {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException error) {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static String text(long millis) {
        long minutes = Math.max(0, millis) / 60_000;
        if (minutes < 1) return "Less than a minute";
        long hours = minutes / 60;
        long remainder = minutes % 60;
        if (hours == 0) return minutes + " min";
        return remainder == 0 ? hours + " h" : hours + " h " + remainder + " min";
    }

    static String compact(long millis) {
        long minutes = Math.max(0, millis) / 60_000;
        if (minutes < 1) return "<1m";
        if (minutes < 60) return minutes + "m";
        long hours = minutes / 60;
        long remainder = minutes % 60;
        return hours >= 100 ? hours + "h"
                : String.format(Locale.ROOT, "%dh%02dm", hours, remainder);
    }

    private static long saturatedAdd(long a, long b) {
        long add = Math.max(0, b);
        return Long.MAX_VALUE - a < add ? Long.MAX_VALUE : a + add;
    }
}
