package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONException;
import org.json.JSONObject;

/** App-private Turnip/Mesa Vulkan driver packages. */
final class GpuDriver {
    static final String SYSTEM = "system";
    private static final String PREF_KEY = "gpu_driver";
    private static final long MAX_UNCOMPRESSED_BYTES = 512L * 1024L * 1024L;
    private static final int MAX_ENTRIES = 2048;
    private static final int MAX_METADATA_BYTES = 1024 * 1024;

    private GpuDriver() {}

    static final class Info {
        final File directory;
        final String name;
        final String version;

        Info(File directory, JSONObject metadata) {
            this.directory = directory;
            name = metadata.optString("name", directory.getName());
            version = metadata.optString("driverVersion", "");
        }

        String id() {
            return directory.getName();
        }

        String label() {
            return version.isEmpty() ? name : name + " (" + version + ")";
        }
    }

    static File root(Context context) {
        return new File(context.getFilesDir(), "gpu_drivers");
    }

    static List<Info> installed(Context context) {
        File[] directories = root(context).listFiles(file ->
                file.isDirectory() && !file.getName().startsWith("."));
        List<Info> installed = new ArrayList<>();
        if (directories == null) return installed;
        Arrays.sort(directories);
        for (File directory : directories) {
            JSONObject metadata = readMetadata(new File(directory, "meta.json"));
            if (metadata == null || !validLibrary(directory, metadata)) continue;
            installed.add(new Info(directory, metadata));
        }
        return installed;
    }

    static List<PageModels.Choice> choices(Context context) {
        List<PageModels.Choice> choices = new ArrayList<>();
        choices.add(new PageModels.Choice("System driver", SYSTEM));
        for (Info info : installed(context)) {
            choices.add(new PageModels.Choice(info.label(), info.id()));
        }
        return choices;
    }

    static String selectedId(Context context) {
        String id = preferences(context).getString(PREF_KEY, SYSTEM);
        if (id == null || SYSTEM.equals(id) || id.isEmpty()) return SYSTEM;
        for (Info info : installed(context)) {
            if (info.id().equals(id)) return id;
        }
        return SYSTEM;
    }

    static String selectedPath(Context context) {
        String id = selectedId(context);
        for (Info info : installed(context)) {
            if (info.id().equals(id)) return info.directory.getAbsolutePath();
        }
        return SYSTEM;
    }

    static void select(Context context, String id) {
        String selected = SYSTEM.equals(id) ? SYSTEM : null;
        if (id != null && !SYSTEM.equals(id)) {
            for (Info info : installed(context)) {
                if (info.id().equals(id)) {
                    selected = id;
                    break;
                }
            }
        }
        if (selected == null) throw new IllegalArgumentException("The selected GPU driver is not installed");
        if (!preferences(context).edit().putString(PREF_KEY, selected).commit()) {
            throw new IllegalStateException("Could not save the selected GPU driver");
        }
    }

    static Info install(Context context, InputStream archive) throws IOException {
        File root = root(context);
        if (!root.isDirectory() && !root.mkdirs()) {
            throw new IOException("Could not create the GPU driver folder");
        }
        File staging = new File(root, ".installing");
        deleteTree(staging);
        if (!staging.mkdirs()) throw new IOException("Could not prepare GPU driver installation");
        try {
            unpack(archive, staging);
            JSONObject metadata = readMetadataStrict(new File(staging, "meta.json"));
            if (!validLibrary(staging, metadata)) {
                throw new IOException("Driver ZIP must contain meta.json and its libraryName .so");
            }
            String id = safeId(metadata.optString("name", "driver"));
            File destination = new File(root, id);
            File backup = new File(root, ".replaced-" + id);
            deleteTree(backup);
            if (destination.exists() && !destination.renameTo(backup)) {
                throw new IOException("Could not replace the installed driver " + id);
            }
            if (!staging.renameTo(destination)) {
                if (backup.exists() && !backup.renameTo(destination)) {
                    throw new IOException("Could not restore the previous driver " + id);
                }
                throw new IOException("Could not finish installing driver " + id);
            }
            deleteTree(backup);
            return new Info(destination, metadata);
        } catch (IOException | RuntimeException error) {
            deleteTree(staging);
            throw error;
        }
    }

    static void remove(Context context, String id) throws IOException {
        if (id == null || SYSTEM.equals(id)) return;
        boolean selected = id.equals(selectedId(context));
        for (Info info : installed(context)) {
            if (!info.id().equals(id)) continue;
            deleteTree(info.directory);
            if (selected) select(context, SYSTEM);
            return;
        }
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("launcher", Context.MODE_PRIVATE);
    }

    private static JSONObject readMetadata(File file) {
        if (!file.isFile()) return null;
        try (InputStream input = new FileInputStream(file)) {
            return new JSONObject(new String(readLimited(input, MAX_METADATA_BYTES),
                    java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException | JSONException error) {
            Log.w("ApricotNative", "Ignoring invalid GPU driver metadata: " + file, error);
            return null;
        }
    }

    private static JSONObject readMetadataStrict(File file) throws IOException {
        JSONObject metadata = readMetadata(file);
        if (metadata == null) throw new IOException("Driver ZIP has no valid meta.json");
        return metadata;
    }

    private static boolean validLibrary(File directory, JSONObject metadata) {
        String library = metadata.optString("libraryName", "");
        if (library.isEmpty() || !new File(library).getName().equals(library)) return false;
        File file = new File(directory, library);
        try {
            return file.isFile()
                    && file.getCanonicalPath().startsWith(directory.getCanonicalPath() + File.separator);
        } catch (IOException error) {
            return false;
        }
    }

    private static void unpack(InputStream archive, File destination) throws IOException {
        String rootPath = destination.getCanonicalPath() + File.separator;
        byte[] buffer = new byte[16 * 1024];
        long totalBytes = 0;
        int entries = 0;
        try (ZipInputStream input = new ZipInputStream(new BufferedInputStream(archive))) {
            ZipEntry entry;
            while ((entry = input.getNextEntry()) != null) {
                if (++entries > MAX_ENTRIES) throw new IOException("Driver ZIP contains too many files");
                File output = new File(destination, entry.getName());
                String path = output.getCanonicalPath();
                if (!path.startsWith(rootPath)) throw new IOException("Unsafe path in driver ZIP");
                if (entry.isDirectory()) {
                    if (!output.isDirectory() && !output.mkdirs()) {
                        throw new IOException("Could not create a driver folder");
                    }
                    continue;
                }
                File parent = output.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Could not create a driver folder");
                }
                try (FileOutputStream stream = new FileOutputStream(output)) {
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        totalBytes += count;
                        if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
                            throw new IOException("Driver ZIP expands beyond the 512 MiB limit");
                        }
                        stream.write(buffer, 0, count);
                    }
                }
            }
        }
    }

    private static byte[] readLimited(InputStream input, int limit) throws IOException {
        byte[] buffer = new byte[4096];
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > limit) throw new IOException("GPU driver metadata is too large");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private static String safeId(String name) {
        StringBuilder safe = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char character = name.charAt(i);
            if ((character >= 'a' && character <= 'z')
                    || (character >= 'A' && character <= 'Z')
                    || (character >= '0' && character <= '9')
                    || character == '-' || character == '_' || character == '.') {
                safe.append(character);
            } else if (character == ' ') {
                safe.append('_');
            }
        }
        String id = safe.toString().toLowerCase(Locale.ROOT);
        if (id.isEmpty() || id.startsWith(".")) return "driver";
        return id;
    }

    private static void deleteTree(File file) throws IOException {
        if (!file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) throw new IOException("Could not list " + file);
            for (File child : children) deleteTree(child);
        }
        if (!file.delete() && file.exists()) throw new IOException("Could not delete " + file);
    }
}
