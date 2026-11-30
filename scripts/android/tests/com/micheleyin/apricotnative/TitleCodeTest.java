package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class TitleCodeTest {
    public static void main(String[] args) throws Exception {
        File work = Files.createTempDirectory("pocket-native-title-code").toFile();
        try {
            File pack = new File(work, "0004000001234567");
            File files = new File(work, "files");
            check(pack.mkdirs() && files.mkdirs(), "create folders");
            write(new File(pack, "game.3ds"), "rom");

            File app = TitleCode.inApp(files, pack.getName());
            check(!app.isFile(), "app code missing before sync");

            write(new File(pack, "title.so"), "compiled-from-pack");
            TitleCode.sync(pack, files);
            check(app.isFile(), "pack title.so installs into app storage");
            check(read(app).equals("compiled-from-pack"), "app copy matches pack");

            // Reinstall case: wipe app storage, keep pack.
            check(app.delete(), "remove app copy");
            TitleCode.sync(pack, files);
            check(app.isFile() && read(app).equals("compiled-from-pack"),
                    "missing app copy is restored from pack without rebuild");

            // Legacy settle: only app copy exists; backfill into pack.
            check(new File(pack, "title.so").delete(), "remove pack copy");
            // App install marks the file read-only; clear that to rewrite the fixture.
            check(app.setWritable(true) && app.delete(), "remove read-only app copy");
            write(app, "compiled-legacy");
            TitleCode.sync(pack, files);
            File restored = new File(pack, "title.so");
            check(restored.isFile() && read(restored).equals("compiled-legacy"),
                    "app copy is written back into the pack for later reinstall");
        } finally {
            remove(work);
        }
        System.out.println("TitleCodeTest passed");
    }

    private static void write(File file, String value) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not create " + parent);
        }
        Files.write(file.toPath(), value.getBytes(StandardCharsets.UTF_8));
    }

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static void remove(File file) throws IOException {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) remove(child);
        }
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.setWritable(true);
            if (!file.delete()) {
                throw new IOException("could not clean " + file);
            }
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
