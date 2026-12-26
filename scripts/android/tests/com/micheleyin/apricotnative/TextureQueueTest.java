package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;

public final class TextureQueueTest {
    public static void main(String[] args) throws Exception {
        File work = Files.createTempDirectory("apricot-textures").toFile();
        TextureQueue queue = new TextureQueue();
        try {
            File pack = new File(work, "0004000000030800");
            File source = new File(work, "incoming");
            write(new File(pack, "game.3ds"), "rom");
            write(new File(source, "pack.json"), "{}");
            write(new File(source, "tex1_1x1_0_0.png"), "png");
            write(new File(source, "nested/skip.dds"), "dds");

            queue.enqueue(pack, "Example", TextureQueue.Kind.IMPORT, source);
            queue.awaitIdle(10_000);
            TextureQueue.Job imported = queue.lastFinished();
            check(imported != null && imported.stage == TextureQueue.Stage.DONE, "import finishes");
            check(new File(ContentFiles.texturesDir(pack), "tex1_1x1_0_0.png").isFile(),
                    "import copies the pack into the game");
            check(new File(source, "tex1_1x1_0_0.png").isFile(), "import leaves the source folder");
            check(imported.unread, "imported DDS is reported after the check");
            check(!new File(new File(pack, "data"), TextureQueue.STAGING).exists(),
                    "staging folder is gone after import");

            File replacement = new File(work, "replacement");
            write(new File(replacement, "pack.json"), "{\"flip\":true}");
            write(new File(replacement, "tex1_2x2_0_0.png"), "new-png");
            queue.enqueue(pack, "Example", TextureQueue.Kind.REPLACE, replacement);
            queue.awaitIdle(10_000);
            check(queue.lastFinished().stage == TextureQueue.Stage.DONE, "replace finishes");
            check(new File(ContentFiles.texturesDir(pack), "tex1_2x2_0_0.png").isFile(),
                    "replace installs the new pack");
            check(!new File(ContentFiles.texturesDir(pack), "tex1_1x1_0_0.png").exists(),
                    "replace removes the previous pictures");
            check(!queue.lastFinished().unread, "PNG-only replacement has no unread pictures");

            File missing = new File(work, "missing-source");
            boolean failed = false;
            try {
                queue.enqueue(pack, "Example", TextureQueue.Kind.REPLACE, missing);
            } catch (IOException error) {
                failed = true;
            }
            check(failed, "replace refuses a missing source before it touches the pack");
            check(new File(ContentFiles.texturesDir(pack), "tex1_2x2_0_0.png").isFile(),
                    "a refused replace leaves the installed pack");

            File broken = new File(work, "broken");
            if (!broken.mkdir()) throw new AssertionError("broken source");
            write(new File(broken, "pack.json"), "{}");
            // A file where a folder is required makes the copy fail after staging starts.
            File clashPack = new File(work, "0004000000030801");
            write(new File(clashPack, "game.3ds"), "rom");
            File oldPack = ContentFiles.texturesDir(clashPack);
            write(new File(oldPack, "keep.png"), "keep");
            File badSource = new File(work, "bad-source");
            write(badSource, "not-a-folder");
            boolean copyFailed = false;
            try {
                queue.enqueue(clashPack, "Clash", TextureQueue.Kind.REPLACE, badSource);
            } catch (IOException error) {
                copyFailed = true;
            }
            check(copyFailed, "a file is not a texture pack folder");
            check(new File(oldPack, "keep.png").isFile(), "failed enqueue keeps the old pack");

            queue.enqueue(pack, "Example", TextureQueue.Kind.REMOVE, null);
            queue.awaitIdle(10_000);
            check(queue.lastFinished().stage == TextureQueue.Stage.DONE, "remove finishes");
            check(!ContentFiles.texturePackPresent(pack), "remove clears the texture pack");

            File first = new File(work, "0004000000000001");
            File second = new File(work, "0004000000000002");
            write(new File(first, "game.3ds"), "rom");
            write(new File(second, "game.3ds"), "rom");
            File one = new File(work, "one");
            File two = new File(work, "two");
            write(new File(one, "a.png"), "a");
            write(new File(two, "b.png"), "b");
            CountDownLatch gate = new CountDownLatch(1);
            queue.holdWorkerForTest(gate);
            queue.enqueue(first, "First", TextureQueue.Kind.IMPORT, one);
            boolean sameGame = false;
            try {
                queue.enqueue(first, "First", TextureQueue.Kind.IMPORT, two);
            } catch (IOException error) {
                sameGame = error.getMessage().contains("already has a texture job");
            }
            check(sameGame, "one game cannot queue two texture jobs");
            String waiting = queue.enqueue(second, "Second", TextureQueue.Kind.IMPORT, two);
            check(queue.dropWaiting(waiting), "a waiting job can be dropped");
            queue.enqueue(second, "Second", TextureQueue.Kind.IMPORT, two);
            gate.countDown();
            queue.holdWorkerForTest(null);
            queue.awaitIdle(10_000);
            check(ContentFiles.texturePackPresent(first) && ContentFiles.texturePackPresent(second),
                    "queued games both install");

            File recoverPack = new File(work, "0004000000000003");
            File data = new File(recoverPack, "data");
            write(new File(new File(data, TextureQueue.OLD), "kept.png"), "kept");
            write(new File(new File(data, TextureQueue.STAGING), "partial.png"), "partial");
            TextureQueue.recover(recoverPack);
            check(new File(new File(data, "textures"), "kept.png").isFile(),
                    "recover restores a pack interrupted during the swap");
            check(!new File(data, TextureQueue.STAGING).exists(), "recover deletes unfinished staging");

            check(TextureQueue.progressLine(imported).contains("Texture pack installed"),
                    "finished import has a progress line");

            File symlinkPack = new File(work, "0004000000000004");
            write(new File(symlinkPack, "game.3ds"), "rom");
            write(new File(ContentFiles.texturesDir(symlinkPack), "keep.png"), "keep");
            File linked = new File(work, "linked-source");
            if (!linked.mkdir()) throw new AssertionError("linked source");
            Files.createSymbolicLink(new File(linked, "alias.png").toPath(),
                    new File(source, "pack.json").toPath());
            queue.enqueue(symlinkPack, "Linked", TextureQueue.Kind.REPLACE, linked);
            queue.awaitIdle(10_000);
            check(queue.lastFinished().stage == TextureQueue.Stage.FAILED,
                    "a symbolic link fails the replace");
            check(new File(ContentFiles.texturesDir(symlinkPack), "keep.png").isFile(),
                    "a failed replace leaves the previous pack");
            System.out.println("TextureQueueTest passed");
        } finally {
            remove(work);
        }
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
        if (file.exists() && !file.delete()) throw new IOException("could not clean " + file);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
