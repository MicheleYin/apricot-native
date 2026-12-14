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
            StorageUsage.GameBreakdown categorized = StorageUsage.measureGame(
                    new StorageUsage.Paths("0004000001234567", game, save, build, code));
            check(categorized.category(StorageUsage.PACK).bytes == StorageLane.directorySize(game)
                            && categorized.category(StorageUsage.SAVES).bytes
                                    == StorageLane.directorySize(save)
                            && categorized.category(StorageUsage.BUILD).bytes
                                    == StorageLane.directorySize(build)
                            && categorized.category(StorageUsage.CODE).bytes == code.length(),
                    "breakdown assigns pack, saves, shader/build, and compiled code separately");

            // Save nested under the game folder must not be double-counted.
            File nestedSave = new File(game, "data/user/savedata");
            write(new File(nestedSave, "slot.sav"), "nested-save");
            StorageUsage.Report nested = StorageUsage.measure(Collections.singletonList(
                    new StorageUsage.Paths("0004000001234567", game, nestedSave, null, null)));
            long gameOnly = StorageLane.directorySize(game);
            check(nested.totalBytes == gameOnly, "nested save under the game folder is counted once");
            StorageUsage.GameBreakdown nestedBreakdown = StorageUsage.measureGame(
                    new StorageUsage.Paths("0004000001234567", game, nestedSave, null, null));
            check(nestedBreakdown.category(StorageUsage.SAVES).bytes
                            == new File(nestedSave, "slot.sav").length(),
                    "nested save bytes are assigned to the saves category");
            check(nestedBreakdown.category(StorageUsage.PACK).bytes
                            == gameOnly - new File(nestedSave, "slot.sav").length(),
                    "pack category excludes nested saves");

            File original = new File(work, "originals/loose.3ds");
            write(original, "reclaimable-dump");
            StorageUsage.Report withOriginal = StorageUsage.measure(
                    Collections.singletonList(new StorageUsage.Paths(
                            "0004000001234567", game, save, build, code)),
                    Collections.singletonList(original));
            check(withOriginal.totalBytes == StorageUsage.measure(Collections.singletonList(
                            new StorageUsage.Paths("0004000001234567", game, save, build, code)))
                            .totalBytes,
                    "loose originals are not mixed into installed storage");
            check(withOriginal.reclaimableBytes == original.length()
                            && withOriginal.originals.size() == 1,
                    "loose originals are measured separately as reclaimable");

            StorageUsage.GameBreakdown missing = StorageUsage.measureGame(
                    new StorageUsage.Paths("missing", new File(work, "not-mounted"),
                            null, null, null));
            check(!missing.complete()
                            && !missing.category(StorageUsage.PACK).error.isEmpty(),
                    "inaccessible required packs are surfaced instead of reported as zero");
            StorageUsage.GameBreakdown missingBuild = StorageUsage.measureGame(
                    new StorageUsage.Paths("0004000001234567", game, null,
                            new File(work, "unmounted-shaders"), null, "", "", "",
                            "Example", false, true, false));
            check(!missingBuild.category(StorageUsage.BUILD).available(),
                    "configured shader locations missing from a volume are not reported as zero");
            StorageUsage.OutputSpace output = StorageUsage.measureOutput(
                    new File(work, "packs/.building"), 123L, true);
            check(output.error.isEmpty() && output.currentGameBytes == 123L
                            && output.freeBytes > 0L,
                    "output metadata reads free space from the target volume");
            check(StorageUsage.usedVsFreePermille(1L, 3L) == 250
                            && StorageUsage.usedVsFreePermille(3L, 1L) == 750
                            && StorageUsage.usedVsFreePermille(0L, 0L) == 0
                            && StorageUsage.usedVsFreePermille(-1L, 1L) == -1,
                    "storage meter compares used bytes with free bytes and rejects unknown values");
            check(StorageUsage.measureRoot(work).error.isEmpty()
                            && !StorageUsage.measureRoot(new File(work, "unavailable-root"))
                                    .error.isEmpty(),
                    "storage roots report usable space or an explicit unavailable status");
            check(!StorageUsage.measureOutput(new File(work, "packs/.building"),
                            new File(work, "unavailable-root"), 0L, false)
                            .error.isEmpty(),
                    "build output free space never falls back to another volume");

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
