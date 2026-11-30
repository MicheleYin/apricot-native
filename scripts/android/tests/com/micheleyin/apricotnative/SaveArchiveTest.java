package com.micheleyin.apricotnative;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Small JDK-only checks for save archive boundaries and recovery behavior. */
public final class SaveArchiveTest {
    private static final String ID = "0004000001234567";
    private static final String OTHER_ID = "0004000007654321";
    private static final String MANIFEST = "__pocket_native_save__/manifest.txt";

    public static void main(String[] args) throws Exception {
        File work = new File("scripts/android/.save-archive-test");
        remove(work);
        if (!work.mkdirs()) {
            throw new IOException("could not create test workspace");
        }
        try {
            File source = game(work, ID);
            File saves = SaveArchive.saveDirectory(source);
            write(new File(saves, "slot/main.sav"), "new save");
            write(new File(source, "data/log.txt"), "keep log");
            write(new File(source, "data/extdata/untouched.bin"), "keep extdata");
            File otherSave = new File(new File(source, "data/user/savedata"), OTHER_ID);
            write(new File(otherSave, "other.sav"), "other title");

            ByteArrayOutputStream exported = new ByteArrayOutputStream();
            SaveArchive.export(source, exported);
            List<String> entries = entries(exported.toByteArray());
            check(entries.contains(MANIFEST), "archive has metadata");
            check(!entries.contains("log.txt") && entries.stream().noneMatch(entry ->
                    entry.contains("extdata") || entry.endsWith("other.sav")),
                    "archive excludes logs, other data, and other title saves");

            File selectedSave = new File(work, "selected-save");
            write(new File(selectedSave, "slot/selected.sav"), "selected save");
            ByteArrayOutputStream selectedExport = new ByteArrayOutputStream();
            SaveArchive.export(source, selectedSave, selectedExport);
            check(entries(selectedExport.toByteArray()).contains("slot/selected.sav"),
                    "export uses the selected save folder");

            File target = game(work, ID, "target");
            File targetSave = SaveArchive.saveDirectory(target);
            write(new File(targetSave, "slot/main.sav"), "old save");
            write(new File(target, "data/log.txt"), "target log");
            write(new File(target, "data/cec/untouched.bin"), "target cec");
            File targetOtherSave = new File(new File(target, "data/user/savedata"), OTHER_ID);
            write(new File(targetOtherSave, "other.sav"), "target other title");
            File appFiles = new File(work, "app-files");
            check(appFiles.mkdirs(), "create app files");
            SaveArchive.restore(new ByteArrayInputStream(exported.toByteArray()), target, appFiles);
            check(read(new File(targetSave, "slot/main.sav")).equals("new save"), "restore imports save");

            File selectedTarget = new File(work, "selected-target");
            check(selectedTarget.mkdir(), "create selected save target");
            SaveArchive.restore(target, selectedTarget, new ByteArrayInputStream(selectedExport.toByteArray()), appFiles);
            check(read(new File(selectedTarget, "slot/selected.sav")).equals("selected save"),
                    "restore uses the selected save folder");
            check(SaveArchive.latestBackup(appFiles, target, selectedTarget) != null,
                    "selected save's safety backups remain available separately");
            check(read(new File(targetSave, "slot/main.sav")).equals("new save"),
                    "selected restore leaves the game's default save unchanged");
            File prior = SaveArchive.latestBackup(appFiles, target);
            check(prior != null, "restore kept prior save backup");
            SaveArchive.restoreBackup(prior, target, appFiles);
            check(read(new File(targetSave, "slot/main.sav")).equals("old save"), "safety backup can be restored");

            byte[] traversal = maliciousArchive(ID, "../outside.txt");
            expectFailure(() -> SaveArchive.restore(new ByteArrayInputStream(traversal), target, appFiles),
                    "archive traversal is rejected");
            check(read(new File(targetSave, "slot/main.sav")).equals("old save"), "failed restore preserves current save");
            check(!new File(targetSave.getParentFile(), "outside.txt").exists(), "traversal did not write outside the save folder");
            byte[] wrongTitle = maliciousArchive(OTHER_ID, "slot/wrong.sav");
            expectFailure(() -> SaveArchive.restore(new ByteArrayInputStream(wrongTitle), target, appFiles),
                    "archive from another title is rejected");
            check(read(new File(targetSave, "slot/main.sav")).equals("old save"),
                    "wrong-title archive preserves current save");

            File deletionBackup = SaveArchive.delete(target, appFiles);
            check(!targetSave.exists(), "delete removes only this title's save folder");
            check(deletionBackup != null, "delete leaves a recoverable safety backup");
            SaveArchive.restoreBackup(deletionBackup, target, appFiles);
            check(read(new File(targetSave, "slot/main.sav")).equals("old save"), "deleted save can be recovered");

            check(read(new File(source, "data/log.txt")).equals("keep log"), "log remains untouched");
            check(read(new File(source, "data/extdata/untouched.bin")).equals("keep extdata"), "extdata remains untouched");
            check(read(new File(otherSave, "other.sav")).equals("other title"), "other title save remains untouched");
            check(read(new File(target, "data/log.txt")).equals("target log"), "delete leaves logs untouched");
            check(read(new File(target, "data/cec/untouched.bin")).equals("target cec"), "delete leaves cec untouched");
            check(read(new File(targetOtherSave, "other.sav")).equals("target other title"),
                    "delete leaves another title's save untouched");
            expectFailure(() -> SaveArchive.titleId(new File(work, "not-a-title-id")),
                    "invalid game folder IDs are rejected");
        } finally {
            remove(work);
        }
        System.out.println("SaveArchiveTest passed");
    }

    private static byte[] maliciousArchive(String id, String path) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(MANIFEST));
            zip.write(("Apricot Native save archive\nTitle ID: " + id + "\nFormat: 1\n")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(path));
            zip.write("bad".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    private static List<String> entries(byte[] bytes) throws IOException {
        List<String> found = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                found.add(entry.getName());
                zip.closeEntry();
            }
        }
        return found;
    }

    private static File game(File root, String id) throws IOException {
        return game(root, id, "source");
    }

    private static File game(File root, String id, String child) throws IOException {
        File folder = new File(new File(root, child), id);
        if (!folder.mkdirs()) {
            throw new IOException("could not create game folder");
        }
        return folder;
    }

    private static void write(File file, String value) throws IOException {
        File parent = file.getParentFile();
        if (!parent.exists() && !parent.mkdirs()) {
            throw new IOException("could not create test folder");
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
