package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Recompiled game code ({@code title.so}).
 * <p>
 * Android loads the library from app-private storage
 * ({@code files/code/&lt;id&gt;.so}). The pack also keeps a copy as
 * {@code title.so} so uninstall / clear-data can reinstall it without a
 * rebuild. Shader caches may stay in app storage; this file is the build.
 */
final class TitleCode {
    private TitleCode() {}

    static File inPack(File gameFolder) {
        return GameLibraryScan.titleCodeIn(gameFolder);
    }

    static File inApp(File filesDir, String id) {
        return new File(new File(filesDir, "code"), id + ".so");
    }

    /**
     * Pack → app when the playable copy is missing; app → pack when an older
     * settle left only the app copy (so a later reinstall can recover).
     */
    static void sync(File gameFolder, File filesDir) {
        if (gameFolder == null || filesDir == null) return;
        File pack = inPack(gameFolder);
        File app = inApp(filesDir, gameFolder.getName());
        if (pack != null && !app.isFile()) {
            install(pack, app, true);
        } else if (pack == null && app.isFile()) {
            install(app, new File(gameFolder, "title.so"), false);
        }
    }

    static boolean install(File source, File dest, boolean readOnly) {
        if (source == null || !source.isFile() || dest == null) return false;
        try {
            File parent = dest.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                return false;
            }
            File part = new File(dest.getPath() + ".part");
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            try (InputStream in = new FileInputStream(source);
                 OutputStream out = new FileOutputStream(part)) {
                byte[] buffer = new byte[1 << 16];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                }
            }
            if (readOnly) {
                //noinspection ResultOfMethodCallIgnored
                part.setReadOnly();
            }
            if (!part.renameTo(dest)) {
                //noinspection ResultOfMethodCallIgnored
                part.delete();
                return false;
            }
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }
}
