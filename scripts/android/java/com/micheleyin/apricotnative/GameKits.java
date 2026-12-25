package com.micheleyin.apricotnative;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * Game kits installed beside the bundled titles. The native library checks
 * signatures, lays each kit over its title folder, and records what a build
 * compiled from.
 */
final class GameKits {
    private GameKits() {}

    static void ensureNative() {
        System.loadLibrary("apricotnative");
    }

    static void prepare(File files) {
        ensureNative();
        nativeMaterialize(files.getAbsolutePath());
    }

    static String inspect(byte[] kit) {
        ensureNative();
        return nativeInspect(kit);
    }

    static String install(File files, byte[] kit, boolean trusted) {
        ensureNative();
        return nativeInstall(files.getAbsolutePath(), kit, trusted);
    }

    static String goBack(File files, String title) {
        ensureNative();
        return nativeGoBack(files.getAbsolutePath(), title);
    }

    static String remove(File files, String title) {
        ensureNative();
        return nativeRemove(files.getAbsolutePath(), title);
    }

    static List<String> installed(File files) {
        ensureNative();
        return lines(nativeInstalled(files.getAbsolutePath()));
    }

    static String offers(File files, String feed) {
        ensureNative();
        return nativeOffers(files.getAbsolutePath(), feed);
    }

    static String digest(File titles, String title) {
        ensureNative();
        return nativeDigest(titles.getAbsolutePath(), title);
    }

    static String sha256(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) hex.append(String.format("%02x", value));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException error) {
            return "";
        }
    }

    static String summary(File files) {
        try {
            List<String> kits = installed(files);
            if (kits.isEmpty()) return "No game kit installed. Bundled fixes stay in use.";
            if (kits.size() == 1) return "1 game kit installed.";
            return kits.size() + " game kits installed.";
        } catch (LinkageError | RuntimeException error) {
            return "Game kits could not be read.";
        }
    }

    /** True when shaders or overrides changed since this pack was built. */
    static boolean needsRebuild(File folder, File titles) {
        if (folder == null || titles == null) return false;
        File stamp = new File(folder, "kit.txt");
        String current = digest(titles, folder.getName());
        if (stamp.isFile()) {
            try {
                String built = new String(read(stamp), StandardCharsets.UTF_8).trim();
                return !built.isEmpty() && !built.equals(current);
            } catch (Exception error) {
                return false;
            }
        }
        String bundled = digest(new File(titles.getParentFile(), "titles-bundled"), folder.getName());
        return !bundled.isEmpty() && !bundled.equals(current);
    }

    static List<String> lines(String text) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty() || !text.contains("\t") && text.indexOf('\n') < 0 && !text.startsWith("ok")) {
            if (text != null && text.contains("\t")) {
                // fall through
            } else if (text == null || text.isEmpty()) {
                return lines;
            }
        }
        if (text == null || text.isEmpty()) return lines;
        for (String line : text.split("\n")) {
            if (!line.isEmpty()) lines.add(line);
        }
        return lines;
    }

    private static byte[] read(File file) throws java.io.IOException {
        java.io.FileInputStream in = new java.io.FileInputStream(file);
        try {
            byte[] bytes = new byte[(int) file.length()];
            int off = 0;
            while (off < bytes.length) {
                int read = in.read(bytes, off, bytes.length - off);
                if (read < 0) break;
                off += read;
            }
            return bytes;
        } finally {
            in.close();
        }
    }

    private static native String nativeMaterialize(String files);
    private static native String nativeInstall(String files, byte[] kit, boolean trusted);
    private static native String nativeInspect(byte[] kit);
    private static native String nativeGoBack(String files, String title);
    private static native String nativeRemove(String files, String title);
    private static native String nativeInstalled(String files);
    private static native String nativeDigest(String titles, String title);
    private static native String nativeOffers(String files, String feed);
}
