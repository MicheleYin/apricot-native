package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Set;

public final class LibraryExclusionTest {
    public static void main(String[] args) throws Exception {
        Set<String> empty = LibraryExclusionIds.normalize(null);
        check(empty.isEmpty(), "null normalizes empty");
        Set<String> one = LibraryExclusionIds.withHidden(Collections.emptySet(), "0004000001234567");
        check(one.contains("0004000001234567"), "hide adds uppercase id");
        check(LibraryExclusionIds.withHidden(one, "0004000001234567").size() == 1, "hide is idempotent");
        check(LibraryExclusionIds.withHidden(one, "0004000001234567".toLowerCase()).size() == 1,
                "hide merges case");
        Set<String> two = LibraryExclusionIds.withHidden(one, "0004000007654321");
        check(two.size() == 2, "second id");
        Set<String> back = LibraryExclusionIds.withoutHidden(two, "0004000001234567");
        check(back.size() == 1 && back.contains("0004000007654321"), "unhide removes one");
        check(LibraryExclusionIds.sorted(two).equals(
                        java.util.Arrays.asList("0004000001234567", "0004000007654321")),
                "sorted hidden ids");
        check(LibraryExclusionIds.summary(0).contains("No games are hidden"), "empty summary");
        check(LibraryExclusionIds.summary(1).contains("1 game is hidden"), "one hidden summary");
        check(LibraryExclusionIds.summary(2).contains("2 games are hidden"), "many hidden summary");

        File work = java.nio.file.Files.createTempDirectory("pocket-build-cleanup").toFile();
        try {
            File pack = new File(work, "packs/0004000001234567");
            File files = new File(work, "files");
            File packsRoot = new File(work, "packs");
            check(pack.mkdirs() && files.mkdirs(), "fixture folders");
            write(new File(pack, "game.3ds"), "rom");
            write(new File(pack, "title.so"), "code");
            write(new File(pack, "built.txt"), "1.0");
            write(new File(pack, "data/user/savedata/slot.sav"), "save");
            write(TitleCode.inApp(files, pack.getName()), "app-code");
            write(new File(packsRoot, ".built-" + pack.getName() + "/extra"), "staging");
            String summary = BuildCleanup.clear(pack, files, packsRoot, null);
            check(summary.contains("Cleared"), "summary mentions clear");
            check(!new File(pack, "title.so").exists(), "pack title.so removed");
            check(!new File(pack, "built.txt").exists(), "built.txt removed");
            check(!TitleCode.inApp(files, pack.getName()).exists(), "app code removed");
            check(new File(pack, "game.3ds").isFile(), "rom kept");
            check(new File(pack, "data/user/savedata/slot.sav").isFile(), "save kept");
            check(!new File(packsRoot, ".built-" + pack.getName()).exists(), "staging removed");
        } finally {
            delete(work);
        }
        System.out.println("LibraryExclusionTest passed");
    }

    private static void write(File file, String value) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("mkdir " + parent);
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void delete(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) delete(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.setWritable(true);
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
