package io.github.pocketnative;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** JDK-only rules for choosing app-specific volumes and safely copying folders. */
final class StorageLane {
    private static final byte[] BUFFER = new byte[1 << 16];

    private StorageLane() {}

    static File chooseVolume(List<File> mounted, String selection) throws IOException {
        if (selection != null && !selection.isEmpty()) {
            for (File volume : mounted) {
                if (samePath(volume, new File(selection))) {
                    return volume;
                }
            }
            return null;
        }
        File selected = null;
        for (File volume : mounted) {
            if (selected == null || volume.getUsableSpace() > selected.getUsableSpace()) {
                selected = volume;
            }
        }
        return selected;
    }

    static boolean samePath(File first, File second) throws IOException {
        return first.getCanonicalFile().equals(second.getCanonicalFile());
    }

    static long directorySize(File directory) throws IOException {
        if (!directory.isDirectory()) {
            throw new IOException("the game folder is not available");
        }
        long size = 0;
        File[] children = directory.listFiles();
        if (children == null) {
            throw new IOException("could not read the game folder");
        }
        for (File child : children) {
            if (java.nio.file.Files.isSymbolicLink(child.toPath())) {
                throw new IOException("the game folder contains a symbolic link");
            }
            if (child.isDirectory()) {
                size = addSize(size, directorySize(child));
            } else if (child.isFile()) {
                size = addSize(size, child.length());
            } else {
                throw new IOException("the game folder contains an unsupported file");
            }
        }
        return size;
    }

    static File copyVerified(File source, File target) throws IOException {
        if (!source.isDirectory() || java.nio.file.Files.isSymbolicLink(source.toPath())) {
            throw new IOException("the game's current folder is not available");
        }
        if (target.exists()) {
            throw new IOException("a game folder already exists on that storage; it was left unchanged");
        }
        File parent = target.getAbsoluteFile().getParentFile();
        if (java.nio.file.Files.isSymbolicLink(target.toPath())
                || parent != null && java.nio.file.Files.isSymbolicLink(parent.toPath())) {
            throw new IOException("the selected game folder path contains a symbolic link");
        }
        if (overlaps(source, target)) {
            throw new IOException("the selected game folder overlaps the current game folder");
        }
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IOException("could not prepare the selected storage");
        }
        long needed = directorySize(source);
        if (parent.getUsableSpace() < needed) {
            throw new IOException("not enough free space on the selected storage; choose another volume or free space");
        }
        String prefix = ".moving-" + source.getName() + "-";
        File stage = null;
        for (int suffix = 0; suffix < 100; suffix++) {
            File candidate = new File(parent, prefix + System.currentTimeMillis() + (suffix == 0 ? "" : "-" + suffix));
            if (!candidate.exists()) {
                stage = candidate;
                break;
            }
        }
        if (stage == null || !stage.mkdir()) {
            throw new IOException("could not create a temporary folder on the selected storage");
        }
        boolean installed = false;
        try {
            Map<String, String> before = manifest(source);
            copyDirectory(source, stage);
            Map<String, String> after = manifest(source);
            if (!before.equals(after) || !before.equals(manifest(stage))) {
                throw new IOException("the game changed while it was being copied; the original is untouched");
            }
            if (!stage.renameTo(target)) {
                throw new IOException("could not finish the copy on the selected storage");
            }
            installed = true;
            return target;
        } finally {
            if (!installed) {
                deleteTree(stage);
            }
        }
    }

    static void copyIntoEmpty(File source, File target) throws IOException {
        if (!source.isDirectory() || java.nio.file.Files.isSymbolicLink(source.toPath())) {
            throw new IOException("the current folder is not available");
        }
        if (samePath(source, target)) {
            return;
        }
        if (!target.isDirectory() || java.nio.file.Files.isSymbolicLink(target.toPath())) {
            throw new IOException("the selected folder is not available");
        }
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent == null || java.nio.file.Files.isSymbolicLink(parent.toPath())) {
            throw new IOException("the selected folder path is not safe");
        }
        if (overlaps(source, target)) {
            throw new IOException("the selected folder overlaps the current folder");
        }
        File[] existing = target.listFiles();
        if (existing == null || existing.length != 0) {
            throw new IOException("the selected folder is not empty; it was left unchanged");
        }
        long needed = directorySize(source);
        if (parent.getUsableSpace() < needed) {
            throw new IOException("not enough free space in the selected folder");
        }
        File stage = uniqueSibling(parent, ".pocket-native-copy-" + target.getName());
        if (!stage.mkdir()) {
            throw new IOException("could not prepare a safe folder copy");
        }
        File empty = uniqueSibling(parent, ".pocket-native-empty-" + target.getName());
        boolean installed = false;
        boolean keepEmpty = false;
        try {
            Map<String, String> before = manifest(source);
            copyDirectory(source, stage);
            if (!before.equals(manifest(source)) || !before.equals(manifest(stage))) {
                throw new IOException("the source changed while it was being copied; the selected folder is untouched");
            }
            File[] stillEmpty = target.listFiles();
            if (stillEmpty == null || stillEmpty.length != 0) {
                throw new IOException("the selected folder changed while the save was being copied; it was left unchanged");
            }
            if (!target.renameTo(empty)) {
                throw new IOException("could not prepare the selected folder for copying");
            }
            if (!stage.renameTo(target)) {
                if (!empty.renameTo(target)) {
                    keepEmpty = true;
                    throw new IOException("the copy could not finish and the selected empty folder could not be restored");
                }
                throw new IOException("could not finish the folder copy");
            }
            installed = true;
        } finally {
            if (!installed && stage.exists()) {
                deleteTree(stage);
            }
            if (!keepEmpty && empty.exists()) {
                deleteTree(empty);
            }
        }
    }

    private static File uniqueSibling(File parent, String prefix) throws IOException {
        for (int suffix = 0; suffix < 100; suffix++) {
            File candidate = new File(parent, prefix + "-" + System.currentTimeMillis() + (suffix == 0 ? "" : "-" + suffix));
            if (!candidate.exists()) {
                return candidate;
            }
        }
        throw new IOException("could not choose a safe temporary folder");
    }

    private static boolean overlaps(File first, File second) throws IOException {
        String a = first.getCanonicalPath(), b = second.getCanonicalPath();
        return a.equals(b) || a.startsWith(b + File.separator) || b.startsWith(a + File.separator);
    }

    private static long addSize(long size, long addition) throws IOException {
        if (addition < 0 || Long.MAX_VALUE - size < addition) {
            throw new IOException("the game folder is too large to copy safely");
        }
        return size + addition;
    }

    private static void copyDirectory(File source, File destination) throws IOException {
        File[] children = source.listFiles();
        if (children == null) {
            throw new IOException("could not read the game folder");
        }
        for (File child : children) {
            if (java.nio.file.Files.isSymbolicLink(child.toPath())) {
                throw new IOException("the game folder contains a symbolic link");
            }
            File copy = new File(destination, child.getName());
            if (child.isDirectory()) {
                if (!copy.mkdir()) {
                    throw new IOException("could not create a game folder on the selected storage");
                }
                copyDirectory(child, copy);
            } else if (child.isFile()) {
                try (InputStream input = new FileInputStream(child);
                     FileOutputStream output = new FileOutputStream(copy)) {
                    copy(input, output);
                    output.getFD().sync();
                }
            } else {
                throw new IOException("the game folder contains an unsupported file");
            }
        }
    }

    private static Map<String, String> manifest(File root) throws IOException {
        Map<String, String> files = new TreeMap<>();
        manifest(root, root, files);
        return files;
    }

    private static void manifest(File root, File directory, Map<String, String> files) throws IOException {
        File[] children = directory.listFiles();
        if (children == null) {
            throw new IOException("could not read the game folder while verifying its copy");
        }
        for (File child : children) {
            if (java.nio.file.Files.isSymbolicLink(child.toPath())) {
                throw new IOException("the game folder contains a symbolic link");
            }
            String relative = root.toPath().relativize(child.toPath()).toString();
            if (child.isDirectory()) {
                files.put(relative + "/", "directory");
                manifest(root, child, files);
            } else if (child.isFile()) {
                files.put(relative, digest(child));
            } else {
                throw new IOException("the game folder contains an unsupported file");
            }
        }
    }

    private static String digest(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException error) {
            throw new IOException(error);
        }
        try (InputStream input = new FileInputStream(file)) {
            int read;
            while ((read = input.read(BUFFER)) != -1) {
                digest.update(BUFFER, 0, read);
            }
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte value : digest.digest()) {
            hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xFF));
        }
        return hex.toString();
    }

    private static void copy(InputStream input, OutputStream output) throws IOException {
        int read;
        while ((read = input.read(BUFFER)) != -1) {
            output.write(BUFFER, 0, read);
        }
    }

    private static void deleteTree(File file) throws IOException {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) {
                throw new IOException("could not clean up an incomplete copy");
            }
            for (File child : children) {
                deleteTree(child);
            }
        }
        if (file.exists() && !file.delete()) {
            throw new IOException("could not clean up an incomplete copy");
        }
    }
}
