package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;

public final class StorageUsageTest {
    public static void main(String[] args) throws Exception {
        File work = Files.createTempDirectory("pocket-native-storage-usage").toFile();
        try {
            File game = new File(work, "0004000001234567");
            File save = new File(work, "saves/0004000001234567");
            File build = new File(work, "build/0004000001234567");
            File code = new File(work, "code/0004000001234567.so");
            write(new File(game, "game.3ds"), "rom-bytes-here");
            write(new File(game, "data/nested.txt"), "inside-game");
            write(new File(save, "slot.sav"), "save-bytes");
            write(new File(build, "shaders.txt"), "shaders");
            write(code, "native-code");

            StorageUsage.Report report = StorageUsage.measure(Collections.singletonList(
                    new StorageUsage.Paths("0004000001234567", game, save, build, code)));
            check(report.games.size() == 1, "one game in the breakdown");
            check(report.totalBytes == report.games.get(0).bytes, "total matches the only game");
            long expected = new File(game, "game.3ds").length()
                    + new File(game, "data/nested.txt").length()
                    + new File(save, "slot.sav").length()
                    + new File(build, "shaders.txt").length()
                    + code.length();
            check(report.totalBytes == expected, "sums game, save, build, and code without gaps");

            // Save nested under the game folder must not be double-counted.
            File nestedSave = new File(game, "data/user/savedata");
            write(new File(nestedSave, "slot.sav"), "nested-save");
            StorageUsage.Report nested = StorageUsage.measure(Collections.singletonList(
                    new StorageUsage.Paths("0004000001234567", game, nestedSave, null, null)));
            long gameOnly = StorageLane.directorySize(game);
            check(nested.totalBytes == gameOnly, "nested save under the game folder is counted once");

            StorageUsage.Report empty = StorageUsage.measure(Collections.emptyList());
            check(empty.totalBytes == 0 && empty.games.isEmpty(), "empty library reports zero");
            check(StorageUsage.format(500).equals("500 B"), "formats bytes");
            check(StorageUsage.format(12_500).startsWith("12.5 KB"), "formats kilobytes");
            check(StorageUsage.format(1_800_000_000L).equals("1.8 GB"),
                    "formats large sizes in gigabytes");
            check(StorageUsage.summarize(report, 3).contains("Total"), "summary includes total");
            check(StorageUsage.summarize(report, 0).contains("+1 more game"),
                    "summary can hide per-game rows behind a remainder");

            File second = new File(work, "0004000007654321");
            write(new File(second, "game.3ds"), "bbbbbbbbbb");
            StorageUsage.Report two = StorageUsage.measure(Arrays.asList(
                    new StorageUsage.Paths("small", second, null, null, null),
                    new StorageUsage.Paths("large", game, save, build, code)));
            check(two.games.get(0).id.equals("large"), "breakdown sorts largest first");
        } finally {
            remove(work);
        }
        System.out.println("StorageUsageTest passed");
    }

    private static void write(File file, String value) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not create " + parent);
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void remove(File file) throws IOException {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) remove(child);
        }
        if (file.exists() && !file.delete()) {
            throw new IOException("could not clean " + file);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
