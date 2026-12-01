package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Operations limited to one game's user savedata folder. */
final class SaveArchive {
    private static final String MANIFEST = "__pocket_native_save__/manifest.txt";
    private static final String MANIFEST_DIR = "__pocket_native_save__";
    private static final long MAX_BYTES = 2L * 1024 * 1024 * 1024;
    private static final byte[] BUFFER = new byte[32768];
    /** Default FormatInfo when a foreign save arrives without a Zakuro sidecar. */
    private static final byte[] DEFAULT_FORMAT = new byte[] {
            0x00, 0x00, 0x10, 0x00, // total_size 0x100000
            0x64, 0x00, 0x00, 0x00, // directories 100
            0x64, 0x00, 0x00, 0x00, // files 100
            0x00, 0x00, 0x00, 0x00  // duplicate_data false + pad
    };

    private SaveArchive() {}

    static String titleId(File gameFolder) throws IOException {
        String id = gameFolder.getName();
        if (!id.matches("(?i)[0-9a-f]{16}")) {
            throw new IOException("the game folder does not have a 16-digit title ID");
        }
        return id.toUpperCase(java.util.Locale.ROOT);
    }

    /** Sidecar Zakuro uses to mark a SaveData archive as formatted. */
    static File formatSidecar(File saveDirectory) {
        return new File(saveDirectory.getParentFile(), saveDirectory.getName() + ".format");
    }

    /**
     * Creates a FormatInfo sidecar when missing so HostArchive::exists stays
     * true after foreign imports (and Apricot restores onto never-played packs).
     */
    static void ensureFormatSidecar(File saveDirectory) throws IOException {
        File sidecar = formatSidecar(saveDirectory);
        if (sidecar.isFile()) {
            return;
        }
        File parent = sidecar.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not create the savedata folder for .format");
        }
        try (FileOutputStream output = new FileOutputStream(sidecar)) {
            output.write(DEFAULT_FORMAT);
            output.getFD().sync();
        }
    }

    static File saveDirectory(File gameFolder) throws IOException {
        titleId(gameFolder);
        File game = gameFolder.getCanonicalFile();
        File data = new File(game, "data");
        File user = new File(data, "user");
        File savedata = new File(user, "savedata");
        if (Files.isSymbolicLink(data.toPath()) || Files.isSymbolicLink(user.toPath())
                || Files.isSymbolicLink(savedata.toPath())) {
            throw new IOException("the game's save path contains a symbolic link");
        }
        File save = new File(savedata, titleId(gameFolder));
        if (Files.isSymbolicLink(save.toPath())) {
            throw new IOException("the game's save folder is a symbolic link");
        }
        return save.getCanonicalFile();
    }

    static File saveDirectory(File gameFolder, File selected) throws IOException {
        return selected == null ? saveDirectory(gameFolder) : checkedSelectedSave(selected);
    }

    private static File checkedSelectedSave(File selected) throws IOException {
        if (Files.isSymbolicLink(selected.toPath())) {
            throw new IOException("the selected save folder is a symbolic link");
        }
        File canonical = selected.getCanonicalFile();
        File parent = canonical.getParentFile();
        if (parent == null || Files.isSymbolicLink(parent.toPath())) {
            throw new IOException("the selected save folder path is not safe");
        }
        return canonical;
    }

    static File backupDirectory(File appFiles, File gameFolder) throws IOException {
        return new File(new File(appFiles, "save-backups"), titleId(gameFolder)).getCanonicalFile();
    }

    static File backupDirectory(File appFiles, File gameFolder, File selectedSave) throws IOException {
        File gameBackups = backupDirectory(appFiles, gameFolder);
        File selected = saveDirectory(gameFolder, selectedSave);
        if (selected.equals(saveDirectory(gameFolder))) return gameBackups;
        return new File(gameBackups, "folder-" + pathDigest(selected)).getCanonicalFile();
    }

    static File latestBackup(File appFiles, File gameFolder) throws IOException {
        return latestBackup(appFiles, gameFolder, null);
    }

    static File latestBackup(File appFiles, File gameFolder, File selectedSave) throws IOException {
        File[] backups = backupDirectory(appFiles, gameFolder, selectedSave).listFiles(
                (dir, name) -> name.startsWith("save-") && name.endsWith(".zip"));
        if (backups == null || backups.length == 0) {
            return null;
        }
        File latest = backups[0];
        for (File backup : backups) {
            if (backup.lastModified() > latest.lastModified()) {
                latest = backup;
            }
        }
        return latest;
    }

    static File export(File gameFolder, OutputStream output) throws IOException {
        return export(gameFolder, null, output);
    }

    static File export(File gameFolder, File selectedSave, OutputStream output) throws IOException {
        File save = saveDirectory(gameFolder, selectedSave);
        writeArchive(save, titleId(gameFolder), output);
        return save;
    }

    static File backup(File gameFolder, File appFiles) throws IOException {
        return backup(gameFolder, null, appFiles);
    }

    static File backup(File gameFolder, File selectedSave, File appFiles) throws IOException {
        File save = saveDirectory(gameFolder, selectedSave);
        if (!save.exists()) {
            return null;
        }
        if (!save.isDirectory()) {
            throw new IOException("the savedata path is not a folder");
        }
        File directory = backupDirectory(appFiles, gameFolder, selectedSave);
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("could not create Apricot Native's safety-backup folder");
        }
        String stamp = Long.toString(System.currentTimeMillis());
        File target = new File(directory, "save-" + stamp + ".zip");
        for (int suffix = 1; target.exists() || new File(target.getPath() + ".part").exists(); suffix++) {
            target = new File(directory, "save-" + stamp + "-" + suffix + ".zip");
        }
        File part = new File(target.getPath() + ".part");
        if (!part.createNewFile()) {
            throw new IOException("could not create a safety backup");
        }
        boolean complete = false;
        try (FileOutputStream file = new FileOutputStream(part)) {
            writeArchive(save, titleId(gameFolder), file);
            file.getFD().sync();
            complete = true;
        } finally {
            if (!complete) {
                part.delete();
            }
        }
        if (!part.renameTo(target)) {
            part.delete();
            throw new IOException("could not finish the safety backup");
        }
        return target;
    }

    private static String pathDigest(File path) throws IOException {
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException error) {
            throw new IOException("could not identify this save folder", error);
        }
        byte[] bytes = digest.digest(path.getCanonicalPath().getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xFF));
        return hex.toString();
    }

    static File restore(InputStream archive, File gameFolder, File appFiles) throws IOException {
        return restore(gameFolder, null, archive, appFiles);
    }

    static File restore(File gameFolder, File selectedSave, InputStream archive, File appFiles) throws IOException {
        File spool = spoolArchive(archive, appFiles, titleId(gameFolder));
        try {
            return restoreFile(spool, gameFolder, selectedSave, appFiles);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            spool.delete();
        }
    }

    /**
     * Restores from a spooled backup file (Apricot, Citra/Azahar, or Checkpoint ZIP)
     * through {@link SaveInterop}.
     */
    static File restoreFile(File backupFile, File gameFolder, File selectedSave, File appFiles)
            throws IOException {
        return restoreInternal(backupFile, gameFolder, selectedSave, appFiles);
    }

    static File restoreBackup(File backup, File gameFolder, File appFiles) throws IOException {
        return restoreBackup(backup, gameFolder, null, appFiles);
    }

    static File restoreBackup(File backup, File gameFolder, File selectedSave, File appFiles) throws IOException {
        return restoreInternal(backup, gameFolder, selectedSave, appFiles);
    }

    static File delete(File gameFolder, File appFiles) throws IOException {
        return delete(gameFolder, null, appFiles);
    }

    static File delete(File gameFolder, File selectedSave, File appFiles) throws IOException {
        File save = saveDirectory(gameFolder, selectedSave);
        if (!save.exists()) {
            return null;
        }
        File backup = backup(gameFolder, selectedSave, appFiles);
        if (backup == null) {
            throw new IOException("the current save could not be backed up");
        }
        File savedata = save.getParentFile();
        File removed = uniqueSibling(savedata, ".pocket-native-delete-" + titleId(gameFolder));
        if (!save.renameTo(removed)) {
            throw new IOException("could not move the save aside after backing it up");
        }
        File sidecar = formatSidecar(save);
        File removedSidecar = null;
        if (sidecar.isFile()) {
            removedSidecar = uniqueSibling(savedata, ".pocket-native-delete-format-" + titleId(gameFolder));
            if (!sidecar.renameTo(removedSidecar)) {
                // Put the save folder back before failing.
                if (!removed.renameTo(save)) {
                    throw new IOException("could not move the .format sidecar aside; save left as "
                            + removed.getName());
                }
                throw new IOException("could not move the .format sidecar aside after backing up");
            }
        }
        try {
            deleteTree(removed);
            if (removedSidecar != null) {
                //noinspection ResultOfMethodCallIgnored
                removedSidecar.delete();
            }
        } catch (IOException error) {
            try {
                restoreBackupInto(backup, save, gameFolder);
                if (removedSidecar != null && removedSidecar.isFile() && !formatSidecar(save).exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    removedSidecar.renameTo(formatSidecar(save));
                }
            } catch (IOException restoreError) {
                throw new IOException("deletion failed and the save could not be put back; safety backup: "
                        + backup.getName(), restoreError);
            }
            throw new IOException("deletion failed; the save was restored from its safety backup", error);
        }
        return backup;
    }

    private static File restoreInternal(File backupFile, File gameFolder, File selectedSave, File appFiles)
            throws IOException {
        File save = saveDirectory(gameFolder, selectedSave);
        File savedata = save.getParentFile();
        if (!savedata.exists() && !savedata.mkdirs()) {
            throw new IOException("could not create the savedata folder");
        }
        if (!savedata.isDirectory() || Files.isSymbolicLink(savedata.toPath())) {
            throw new IOException("the savedata path is not a safe folder");
        }
        File stage = uniqueSibling(savedata, ".pocket-native-restore-" + titleId(gameFolder));
        if (!stage.mkdir()) {
            throw new IOException("could not prepare a safe restore");
        }
        boolean installed = false;
        try {
            SaveInterop.extractInto(backupFile, stage, titleId(gameFolder));
            File backup = backup(gameFolder, selectedSave, appFiles);
            File previous = null;
            if (save.exists()) {
                previous = uniqueSibling(savedata, ".pocket-native-old-" + titleId(gameFolder));
                if (!save.renameTo(previous)) {
                    throw new IOException("could not move the current save aside");
                }
            }
            if (!stage.renameTo(save)) {
                if (previous != null && !previous.renameTo(save)) {
                    throw new IOException("restore failed; the current save is backed up as "
                            + (backup == null ? "unknown" : backup.getName()));
                }
                throw new IOException("could not put the restored save in place");
            }
            ensureFormatSidecar(save);
            installed = true;
            if (previous != null) {
                try {
                    deleteTree(previous);
                } catch (IOException ignored) {
                    // The new save is installed and the prior save has a safety archive.
                }
            }
            return backup;
        } finally {
            if (!installed && stage.exists()) {
                deleteTreeQuietly(stage);
            }
        }
    }

    private static void restoreBackupInto(File backup, File save, File gameFolder) throws IOException {
        File savedata = save.getParentFile();
        File stage = uniqueSibling(savedata, ".pocket-native-recovery-" + titleId(gameFolder));
        if (!stage.mkdir()) {
            throw new IOException("could not prepare save recovery");
        }
        boolean installed = false;
        try {
            SaveInterop.extractInto(backup, stage, titleId(gameFolder));
            if (save.exists()) {
                throw new IOException("the save path is already occupied");
            }
            if (!stage.renameTo(save)) {
                throw new IOException("could not restore the safety backup");
            }
            ensureFormatSidecar(save);
            installed = true;
        } finally {
            if (!installed && stage.exists()) {
                deleteTreeQuietly(stage);
            }
        }
    }

    private static File spoolArchive(InputStream archive, File appFiles, String titleId) throws IOException {
        File directory = new File(appFiles, "save-import-spool");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("could not prepare save import staging");
        }
        File target = uniqueSibling(directory, ".pocket-native-import-" + titleId);
        boolean complete = false;
        try (FileOutputStream output = new FileOutputStream(target)) {
            copy(archive, output, MAX_BYTES);
            output.getFD().sync();
            complete = true;
        } finally {
            if (!complete) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
            }
        }
        return target;
    }

    private static void writeArchive(File save, String id, OutputStream output) throws IOException {
        if (save.exists() && !save.isDirectory()) {
            throw new IOException("the savedata path is not a folder");
        }
        ZipOutputStream zip = new ZipOutputStream(output);
        ZipEntry manifest = new ZipEntry(MANIFEST);
        zip.putNextEntry(manifest);
        zip.write(("Apricot Native save archive\nTitle ID: " + id + "\nFormat: 1\n")
                .getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
        if (save.isDirectory()) {
            writeDirectory(save, save, zip, new HashSet<>());
        }
        zip.finish();
        zip.flush();
    }

    private static void writeDirectory(File root, File directory, ZipOutputStream zip, Set<String> names) throws IOException {
        File canonicalRoot = root.getCanonicalFile();
        File[] children = directory.listFiles();
        if (children == null) {
            throw new IOException("could not read savedata");
        }
        for (File child : children) {
            if (Files.isSymbolicLink(child.toPath())) {
                throw new IOException("savedata contains a symbolic link");
            }
            File canonical = child.getCanonicalFile();
            if (!canonical.getPath().startsWith(canonicalRoot.getPath() + File.separator)) {
                throw new IOException("savedata contains a path outside its folder");
            }
            String relative = canonical.getPath().substring(canonicalRoot.getPath().length() + 1)
                    .replace(File.separatorChar, '/');
            validateEntryName(relative, child.isDirectory());
            if (relative.equals(MANIFEST_DIR) || relative.startsWith(MANIFEST_DIR + "/")) {
                throw new IOException("savedata uses a reserved archive path");
            }
            if (!names.add(relative)) {
                throw new IOException("savedata contains a duplicate path");
            }
            if (child.isDirectory()) {
                zip.putNextEntry(new ZipEntry(relative + "/"));
                zip.closeEntry();
                writeDirectory(root, child, zip, names);
            } else if (child.isFile()) {
                zip.putNextEntry(new ZipEntry(relative));
                try (InputStream input = new FileInputStream(child)) {
                    copy(input, zip, Long.MAX_VALUE);
                }
                zip.closeEntry();
            } else {
                throw new IOException("savedata contains an unsupported file");
            }
        }
    }

    private static void validateEntryName(String name, boolean directory) throws IOException {
        if (name.isEmpty() || name.startsWith("/") || name.indexOf('\\') >= 0
                || name.indexOf(':') >= 0 || name.indexOf('\0') >= 0) {
            throw new IOException("archive contains an unsafe path");
        }
        String checked = directory && name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
        if (checked.isEmpty()) {
            throw new IOException("archive contains an unsafe path");
        }
        for (String part : checked.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                throw new IOException("archive contains an unsafe path");
            }
        }
    }

    private static long copy(InputStream input, OutputStream output, long limit) throws IOException {
        long count = 0;
        int read;
        while ((read = input.read(BUFFER)) != -1) {
            if (read > limit - count) {
                throw new IOException("save archive is too large");
            }
            output.write(BUFFER, 0, read);
            count += read;
        }
        output.flush();
        return count;
    }

    private static File uniqueSibling(File parent, String prefix) throws IOException {
        for (int suffix = 0; suffix < 100; suffix++) {
            String name = prefix + "-" + System.currentTimeMillis() + (suffix == 0 ? "" : "-" + suffix);
            File candidate = new File(parent, name);
            if (!candidate.exists()) {
                return candidate;
            }
        }
        throw new IOException("could not choose a safe temporary path");
    }

    private static void deleteTree(File file) throws IOException {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteTree(child);
            }
        } else if (file.isDirectory()) {
            throw new IOException("could not read a save folder while cleaning up");
        }
        if (file.exists() && !file.delete()) {
            throw new IOException("could not remove " + file.getName());
        }
    }

    private static void deleteTreeQuietly(File file) {
        try {
            deleteTree(file);
        } catch (IOException ignored) {
        }
    }
}
