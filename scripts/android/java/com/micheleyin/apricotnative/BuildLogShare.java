package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * One finished build's log bundle: a short summary and that build's log.
 * Keys, game files, and saves are never included.
 */
final class BuildLogShare {
    private BuildLogShare() {}

    static String safeId(String id) {
        if (id == null || id.isEmpty()) return "build";
        return id.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    /** A kept log name is one path segment ending in .log. */
    static boolean keptName(String name) {
        return name != null && name.endsWith(".log") && name.equals(new File(name).getName())
                && !name.contains("..");
    }

    static String outcome(boolean built, String message) {
        if (built) return "Built";
        if (message != null && message.toLowerCase(java.util.Locale.ROOT).contains("stopped")) {
            return "Stopped";
        }
        return "Failed";
    }

    /** Newest saved log for this game, or null. */
    static File newestLog(File dir, String id) {
        if (dir == null || !dir.isDirectory()) return null;
        String prefix = safeId(id) + "-";
        File[] files = dir.listFiles((folder, name) ->
                name.startsWith(prefix) && name.endsWith(".log"));
        if (files == null || files.length == 0) return null;
        File best = files[0];
        for (File file : files) {
            if (file.lastModified() > best.lastModified()) best = file;
        }
        return best;
    }

    static String summary(String version, String device, String name, String id,
            boolean built, String message) {
        StringBuilder text = new StringBuilder();
        text.append("Apricot Native ").append(version == null ? "" : version).append('\n');
        text.append(device == null ? "" : device).append('\n');
        if (name != null && !name.isEmpty()) text.append(name).append('\n');
        if (id != null && !id.isEmpty()) text.append(id).append('\n');
        text.append(outcome(built, message)).append('\n');
        if (message != null && !message.isEmpty()) text.append(message).append('\n');
        text.append("This bundle holds the build log and this summary. ");
        text.append("It does not include keys, game files, or saves.\n");
        return text.toString();
    }

    static void writeZip(File zip, String summary, File log) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            put(out, "summary.txt", summary.getBytes(StandardCharsets.UTF_8));
            if (log != null && log.isFile()) {
                out.putNextEntry(new ZipEntry("build.log"));
                try (FileInputStream in = new FileInputStream(log)) {
                    byte[] buffer = new byte[1 << 16];
                    int read;
                    while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
                }
                out.closeEntry();
            }
        }
    }

    private static void put(ZipOutputStream out, String name, byte[] bytes) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        OutputStream stream = out;
        stream.write(bytes);
        out.closeEntry();
    }
}
