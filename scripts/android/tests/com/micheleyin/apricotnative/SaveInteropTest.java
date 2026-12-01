package com.micheleyin.apricotnative;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** JDK-only checks for foreign save detection and host-tree extraction. */
public final class SaveInteropTest {
    private static final String ID = "0004000001234567";
    private static final String OTHER = "0004000007654321";

    public static void main(String[] args) throws Exception {
        File work = new File("scripts/android/.save-interop-test");
        remove(work);
        if (!work.mkdirs()) {
            throw new IOException("could not create test workspace");
        }
        try {
            File game = game(work, ID);
            File save = SaveArchive.saveDirectory(game);
            write(new File(save, "slot/main"), "apricot-bytes");
            SaveArchive.ensureFormatSidecar(save);
            check(SaveArchive.formatSidecar(save).isFile(), "format sidecar created");

            ByteArrayOutputStream apricotOut = new ByteArrayOutputStream();
            SaveArchive.export(game, apricotOut);
            File apricotZip = new File(work, "apricot.zip");
            Files.write(apricotZip.toPath(), apricotOut.toByteArray());
            SaveInterop.Detection apricot = SaveInterop.identify(apricotZip);
            check(apricot.kind == SaveInterop.Kind.APRICOT_NATIVE, "detects Apricot ZIP");
            check(ID.equals(apricot.titleId), "Apricot ZIP carries title ID");

            File citraZip = new File(work, "citra.zip");
            writeCitraZip(citraZip, ID, "main", "citra-bytes");
            SaveInterop.Detection citra = SaveInterop.identify(citraZip);
            check(citra.kind == SaveInterop.Kind.CITRA_AZAHAR, "detects Citra/Azahar ZIP");
            check(ID.equals(citra.titleId), "Citra ZIP title ID from path");

            File stage = new File(work, "stage-citra");
            check(stage.mkdir(), "citra stage");
            SaveInterop.extractInto(citraZip, stage, ID);
            check(read(new File(stage, "main")).equals("citra-bytes"), "Citra ZIP extracts host files");

            File wrong = new File(work, "citra-wrong.zip");
            writeCitraZip(wrong, OTHER, "main", "other");
            expectFailure(() -> SaveInterop.extractInto(wrong, new File(work, "stage-wrong"), ID),
                    "rejects Citra ZIP for another title");

            File checkpoint = new File(work, "checkpoint.zip");
            writeFlatZip(checkpoint, "Game Name/main", "checkpoint-bytes");
            SaveInterop.Detection checkDetection = SaveInterop.identify(checkpoint);
            check(checkDetection.kind == SaveInterop.Kind.CHECKPOINT, "detects Checkpoint ZIP");
            File checkStage = new File(work, "stage-check");
            check(checkStage.mkdir(), "checkpoint stage");
            SaveInterop.extractInto(checkpoint, checkStage, ID);
            check(read(new File(checkStage, "main")).equals("checkpoint-bytes"),
                    "Checkpoint ZIP strips shared root folder");

            File disa = new File(work, "cart.sav");
            writeDisaStub(disa);
            SaveInterop.Detection disaDetection = SaveInterop.identify(disa);
            check(disaDetection.kind == SaveInterop.Kind.DISA_RAW, "detects raw DISA .sav");
            expectFailure(() -> SaveInterop.extractInto(disa, new File(work, "stage-disa"), ID),
                    "refuses to unpack DISA .sav");

            File appFiles = new File(work, "app-files");
            check(appFiles.mkdirs(), "app files");
            File target = game(work, ID, "target");
            File targetSave = SaveArchive.saveDirectory(target);
            write(new File(targetSave, "old"), "before");
            SaveArchive.restoreFile(citraZip, target, null, appFiles);
            check(read(new File(targetSave, "main")).equals("citra-bytes"), "restoreFile installs Citra save");
            check(SaveArchive.formatSidecar(targetSave).isFile(), "restore ensures .format sidecar");
            check(!new File(targetSave, "old").exists(), "restore replaces previous files");

            ByteArrayOutputStream exportedCitra = new ByteArrayOutputStream();
            SaveInterop.writeCitraZip(targetSave, ID, exportedCitra);
            File roundTrip = new File(work, "roundtrip-citra.zip");
            Files.write(roundTrip.toPath(), exportedCitra.toByteArray());
            List<String> titles = SaveInterop.citraTitlesIn(roundTrip);
            check(titles.size() == 1 && ID.equals(titles.get(0)), "Citra export round-trips title path");

            File deletedBackup = SaveArchive.delete(target, appFiles);
            check(deletedBackup != null, "delete makes a safety backup");
            check(!targetSave.exists(), "delete removes save folder");
            check(!SaveArchive.formatSidecar(targetSave).exists(), "delete removes .format sidecar");
        } finally {
            remove(work);
        }
        System.out.println("SaveInteropTest passed");
    }

    private static void writeCitraZip(File zip, String titleId, String relative, String payload)
            throws IOException {
        String high = titleId.substring(0, 8).toLowerCase(java.util.Locale.ROOT);
        String low = titleId.substring(8, 16).toLowerCase(java.util.Locale.ROOT);
        String path = "Nintendo 3DS/00000000000000000000000000000000/"
                + "00000000000000000000000000000000/title/" + high + "/" + low
                + "/data/00000001/" + relative;
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry(path));
            out.write(payload.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
    }

    private static void writeFlatZip(File zip, String path, String payload) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry(path));
            out.write(payload.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
    }

    private static void writeDisaStub(File file) throws IOException {
        byte[] bytes = new byte[0x110];
        bytes[0x100] = 'D';
        bytes[0x101] = 'I';
        bytes[0x102] = 'S';
        bytes[0x103] = 'A';
        Files.write(file.toPath(), bytes);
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
