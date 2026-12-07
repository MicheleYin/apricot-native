package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONObject;

/**
 * Custom Vulkan GPU drivers for the Zakuro Vulkan and bundled ANGLE/Vulkan paths.
 * Same zip layout Eden / Peanuts use: a {@code meta.json} with {@code libraryName}
 * naming the driver {@code .so}, unpacked under {@code files/gpu_drivers/<id>/}.
 * Loading through libadrenotools / Turnip happens only once the Android host
 * presents with Vulkan; until then the preference is stored and logged.
 */
final class GpuDriver {
    static final String PREF_KEY = "gpu_driver";
    static final String SYSTEM = "system";

    private GpuDriver() {}

    static final class Info {
        final File dir;
        final String name;
        final String version;
        final String library;

        Info(File dir, JSONObject meta) {
            this.dir = dir;
            this.name = meta.optString("name", dir.getName());
            this.version = meta.optString("driverVersion", "");
            this.library = meta.optString("libraryName", "");
        }

        String id() {
            return dir.getName();
        }

        String label() {
            return version.isEmpty() ? name : name + " (" + version + ")";
        }
    }

    static File root(Context context) {
        return new File(context.getFilesDir(), "gpu_drivers");
    }

    static List<Info> installed(Context context) {
        List<Info> out = new ArrayList<>();
        File[] dirs = root(context).listFiles(file ->
                file.isDirectory() && !file.getName().startsWith("."));
        if (dirs == null) return out;
        Arrays.sort(dirs);
        for (File dir : dirs) {
            JSONObject meta = meta(new File(dir, "meta.json"));
            if (meta == null) continue;
            String library = meta.optString("libraryName", "");
            if (library.isEmpty() || !new File(dir, library).isFile()) continue;
            out.add(new Info(dir, meta));
        }
        return out;
    }

    /** Folder name of the picked custom driver, or {@link #SYSTEM}. */
    static String selectedId(Context context) {
        String id = prefs(context).getString(PREF_KEY, SYSTEM);
        if (id == null || id.isEmpty() || SYSTEM.equals(id)) return SYSTEM;
        for (Info info : installed(context)) {
            if (info.id().equals(id)) return id;
        }
        return SYSTEM;
    }

    static Info selected(Context context) {
        return byId(context, selectedId(context));
    }

    /** Installed driver for {@code id}, or null for {@link #SYSTEM} / missing. */
    static Info byId(Context context, String id) {
        if (id == null || id.isEmpty() || SYSTEM.equals(id)) return null;
        for (Info info : installed(context)) {
            if (info.id().equals(id)) return info;
        }
        return null;
    }

    static void select(Context context, String id) {
        String value = id == null || id.isEmpty() ? SYSTEM : id;
        prefs(context).edit().putString(PREF_KEY, value).commit();
    }

    static String summary(Context context) {
        Info info = selected(context);
        return info == null ? "System (the phone's own driver)" : info.label();
    }

    /** Choices for Settings: System first, then installed drivers. */
    static List<PageModels.Choice> choices(Context context) {
        List<PageModels.Choice> out = new ArrayList<>();
        out.add(new PageModels.Choice("System (the phone's own driver)", SYSTEM));
        for (Info info : installed(context)) {
            out.add(new PageModels.Choice(info.label(), info.id()));
        }
        return out;
    }

    /**
     * Unpacks a driver zip into {@code gpu_drivers/<safe-name>/}. Returns the
     * installed driver. Call off the UI thread.
     */
    static Info install(Context context, InputStream zip) throws IOException {
        File staging = new File(root(context), ".installing");
        deleteTree(staging);
        if (!staging.mkdirs()) {
            throw new IOException("could not create " + staging);
        }
        unzip(zip, staging);
        JSONObject meta = meta(new File(staging, "meta.json"));
        if (meta == null) {
            deleteTree(staging);
            throw new IOException("driver zip needs a meta.json");
        }
        String library = meta.optString("libraryName", "");
        if (library.isEmpty() || !new File(staging, library).isFile()) {
            deleteTree(staging);
            throw new IOException("meta.json libraryName is missing or the .so is absent");
        }
        String name = meta.optString("name", "driver");
        String id = safe(name);
        File dest = new File(root(context), id);
        File backup = new File(root(context), ".replaced-" + id);
        deleteTree(backup);
        if (dest.exists() && !dest.renameTo(backup)) {
            deleteTree(staging);
            throw new IOException("could not replace the earlier " + id);
        }
        if (!staging.renameTo(dest)) {
            if (backup.exists()) backup.renameTo(dest);
            deleteTree(staging);
            throw new IOException("could not finish installing " + id);
        }
        deleteTree(backup);
        return new Info(dest, meta);
    }

    static void remove(Context context, String id) throws IOException {
        if (id == null || id.isEmpty() || SYSTEM.equals(id)) return;
        File dir = new File(root(context), id);
        if (!dir.isDirectory()) return;
        deleteTree(dir);
        if (id.equals(selectedId(context))) select(context, SYSTEM);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("launcher", Context.MODE_PRIVATE);
    }

    private static JSONObject meta(File file) {
        if (!file.isFile()) return null;
        try (InputStream in = new FileInputStream(file)) {
            byte[] bytes = readAll(in);
            return new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void unzip(InputStream zip, File dest) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new BufferedInputStream(zip))) {
            ZipEntry entry;
            byte[] buffer = new byte[16 * 1024];
            while ((entry = in.getNextEntry()) != null) {
                String name = entry.getName();
                if (name == null || name.isEmpty()) continue;
                while (name.startsWith("/")) name = name.substring(1);
                if (name.contains("..")) {
                    throw new IOException("unsafe path in driver zip: " + entry.getName());
                }
                File out = new File(dest, name);
                if (entry.isDirectory()) {
                    if (!out.isDirectory() && !out.mkdirs()) {
                        throw new IOException("could not create " + out);
                    }
                    continue;
                }
                File parent = out.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("could not create " + parent);
                }
                try (OutputStream stream = new FileOutputStream(out)) {
                    int n;
                    while ((n = in.read(buffer)) >= 0) stream.write(buffer, 0, n);
                }
            }
        }
    }

    private static String safe(String name) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.') {
                out.append(c);
            } else if (c == ' ') {
                out.append('_');
            }
        }
        String id = out.toString();
        if (id.isEmpty()) id = "driver";
        return id.toLowerCase(Locale.ROOT);
    }

    private static void deleteTree(File file) throws IOException {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteTree(child);
            }
        }
        if (!file.delete() && file.exists()) {
            throw new IOException("could not delete " + file);
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        byte[] buffer = new byte[4096];
        int total = 0;
        byte[] out = new byte[0];
        int n;
        while ((n = in.read(buffer)) >= 0) {
            byte[] next = new byte[total + n];
            System.arraycopy(out, 0, next, 0, total);
            System.arraycopy(buffer, 0, next, total, n);
            out = next;
            total += n;
        }
        return out;
    }

    /** JDK-safe defaults for PageModels tests (no Android Context). */
    static List<PageModels.Choice> systemOnlyChoices() {
        return Collections.singletonList(
                new PageModels.Choice("System (the phone's own driver)", SYSTEM));
    }
}
