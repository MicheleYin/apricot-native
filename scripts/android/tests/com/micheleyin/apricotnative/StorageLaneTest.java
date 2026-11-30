package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** JDK-only checks for non-destructive game-folder copies. */
public final class StorageLaneTest {
    public static void main(String[] args) throws Exception {
        File work = new File("scripts/android/.storage-lane-test").getAbsoluteFile();
        remove(work);
        check(work.mkdirs(), "create test workspace");
        try {
            File sourceVolume = new File(work, "source-volume");
            File targetVolume = new File(work, "target-volume");
            check(sourceVolume.mkdir() && targetVolume.mkdir(), "create test volumes");

            File source = new File(sourceVolume, "games/0004000001234567");
            write(new File(source, "game.3ds"), "rom bytes");
            write(new File(source, "sysdata/font.bin"), "system data");
            write(new File(source, "data/user/savedata/slot.sav"), "save bytes");
            write(new File(source, "data/log.txt"), "log bytes");
            write(new File(source, "settings.toml"), "game settings");
            write(new File(source, "data/shaders/cache.bin"), "shader state");
            check(new File(source, "data/empty").mkdir(), "create empty game folder");
            File targetGames = new File(targetVolume, "games");
            check(targetGames.mkdir(), "create target game root");
            File target = new File(targetGames, source.getName());
            StorageLane.copyVerified(source, target);
            for (String relative : new String[] {"game.3ds", "sysdata/font.bin",
                    "data/user/savedata/slot.sav", "data/log.txt", "settings.toml", "data/shaders/cache.bin"}) {
                check(read(new File(source, relative)).equals(read(new File(target, relative))),
                        "copied and verified " + relative);
            }
            check(StorageLane.directorySize(source) == StorageLane.directorySize(target),
                    "copy contains all game data");
            check(new File(target, "data/empty").isDirectory(), "empty folders are copied too");
            check(read(new File(source, "data/log.txt")).equals("log bytes"), "original remains unchanged");
            expectFailure(() -> StorageLane.copyVerified(source, target), "existing target is never overwritten");
            expectFailure(() -> StorageLane.copyVerified(source, new File(source, "nested-copy")),
                    "refuse copies into the source folder");

            File saveTarget = new File(targetVolume, "selected-save");
            check(saveTarget.mkdir(), "create empty save target");
            File oldSave = new File(source, "data/user/savedata/slot.sav");
            StorageLane.copyIntoEmpty(new File(source, "data/user/savedata"), saveTarget);
            check(read(new File(saveTarget, "slot.sav")).equals("save bytes"),
                    "copy a save into a selected empty folder");
            check(read(oldSave).equals("save bytes"), "copying a save keeps the source unchanged");
            expectFailure(() -> StorageLane.copyIntoEmpty(source, saveTarget),
                    "never overwrite a non-empty selected folder");
            File nestedTarget = new File(source, "nested-empty");
            check(nestedTarget.mkdir(), "create nested copy target");
            expectFailure(() -> StorageLane.copyIntoEmpty(source, nestedTarget),
                    "refuse copies into a nested source folder");

            File linked = new File(source, "unsafe-link");
            try {
                Files.createSymbolicLink(linked.toPath(), new File(source, "game.3ds").toPath());
                expectFailure(() -> StorageLane.copyVerified(source, new File(targetGames, "another")),
                        "symbolic links are rejected");
            } catch (UnsupportedOperationException | SecurityException ignored) {
            } finally {
                Files.deleteIfExists(linked.toPath());
            }
        } finally {
            remove(work);
        }
        System.out.println("StorageLaneTest passed");
    }

    private static void write(File file, String value) throws IOException {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not create fixture folder");
        }
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static void expectFailure(Throwing action, String description) throws Exception {
        try {
            action.run();
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError(description);
    }

    private static void check(boolean result, String description) {
        if (!result) {
            throw new AssertionError(description);
        }
    }

    private static void remove(File file) throws IOException {
        if (!file.exists()) {
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                remove(child);
            }
        }
        if (!file.delete()) {
            throw new IOException("could not clean test file " + file);
        }
    }

    private interface Throwing {
        void run() throws Exception;
    }
}
