package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Vulkan drivers a game may draw with: the device's own, a Turnip the app
 * carries when the build packed one, and drivers the player added. Each
 * added driver is a folder with meta.json, as adrenotools packs them.
 */
final class GpuDrivers {
    static final String BUILT_IN = "turnip";
    static final String TURNIP = "26.3.2";
    private static final long MOST = 256L << 20;
    private static final int ARM64 = 183;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9._-]*");
    private static final Pattern JSON_STRING = Pattern.compile(
            "\"(name|driverVersion|libraryName)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");

    private GpuDrivers() {}

    static final class NotDriver extends IOException {
        NotDriver(String why) {
            super(why);
        }
    }

    static List<String> list(File drivers, boolean builtIn) {
        List<String> added = new ArrayList<>();
        File[] folders = drivers.listFiles();
        if (folders != null) {
            for (File folder : folders) {
                String name = folder.getName();
                if (NAME.matcher(name).matches() && !(builtIn && BUILT_IN.equals(name))
                        && new File(folder, "meta.json").isFile()) {
                    added.add(name);
                }
            }
        }
        Collections.sort(added);
        if (builtIn) added.add(0, BUILT_IN);
        added.add(0, "system");
        return added;
    }

    static String label(File drivers, String name) {
        if ("system".equals(name)) return "System";
        if (BUILT_IN.equals(name)) return "Turnip " + TURNIP + " (built in)";
        String label = name;
        try {
            String meta = new String(read(new File(new File(drivers, name), "meta.json"), 1 << 16),
                    StandardCharsets.UTF_8);
            String shown = json(meta, "name");
            if (shown.isEmpty()) shown = name;
            String version = json(meta, "driverVersion");
            label = (shown + " " + version).replaceAll("\\p{Cntrl}", " ").trim();
        } catch (IOException ignored) {
        }
        if (label.length() > 60) label = label.substring(0, 60);
        return label + " (added)";
    }

    /** Driver name for the On this phone list, without the version or a status suffix. */
    static String title(File drivers, String name) {
        if ("system".equals(name)) return "System";
        if (BUILT_IN.equals(name)) return "Turnip " + TURNIP;
        String shown = meta(drivers, name, "name");
        if (shown.isEmpty()) shown = name == null ? "" : name;
        return shown.replaceAll("\\p{Cntrl}", " ").trim();
    }

    /** Second line under a driver name: what it is, or its version. */
    static String detail(File drivers, String name) {
        if ("system".equals(name)) return "This device's own driver";
        if (BUILT_IN.equals(name)) return "Built in";
        String version = meta(drivers, name, "driverVersion").replaceAll("\\p{Cntrl}", " ").trim();
        return version.isEmpty() ? "Added driver" : version;
    }

    private static String meta(File drivers, String name, String key) {
        if (drivers == null || name == null) return "";
        try {
            String text = new String(read(new File(new File(drivers, name), "meta.json"), 1 << 16),
                    StandardCharsets.UTF_8);
            return json(text, key);
        } catch (IOException ignored) {
            return "";
        }
    }

    static void delete(File drivers, String name, File settings) throws IOException {
        if ("system".equals(name) || BUILT_IN.equals(name) || !NAME.matcher(name).matches()) {
            throw new IOException("no driver " + name);
        }
        deleteAll(new File(drivers, name));
    }

    static String install(File drivers, InputStream in, String fileName) throws IOException {
        File incoming = new File(drivers, ".incoming");
        File part = new File(drivers, ".incoming.part");
        deleteAll(incoming);
        part.delete();
        drivers.mkdirs();
        try {
            copy(in, part, MOST);
            byte[] head = read(part, 4);
            String meta;
            if (head.length == 4 && head[0] == 'P' && head[1] == 'K') {
                meta = fromZip(part, incoming);
            } else if (head.length == 4 && head[0] == 0x7f && head[1] == 'E'
                    && head[2] == 'L' && head[3] == 'F') {
                meta = fromLibrary(part, fileName, incoming);
            } else {
                throw new NotDriver("it is neither a driver zip nor a .so");
            }
            String library = json(meta, "libraryName");
            String name = folderName(json(meta, "name"));
            if (name.isEmpty()) name = folderName(library.replaceAll("\\.so$", ""));
            if (name.isEmpty()) name = "driver";
            String free = name;
            for (int n = 2; "system".equals(free) || BUILT_IN.equals(free)
                    || new File(drivers, free).exists(); n++) {
                free = name + "-" + n;
            }
            if (!incoming.renameTo(new File(drivers, free))) {
                throw new IOException("could not keep it in " + free);
            }
            return free;
        } catch (ZipException error) {
            throw new NotDriver("the zip does not read, " + error.getMessage());
        } finally {
            part.delete();
            deleteAll(incoming);
        }
    }

    /** Remember which release file or picked file this driver came from. */
    static void rememberOrigin(File drivers, String name, String url, String file) {
        if (name == null || !NAME.matcher(name).matches()) return;
        File folder = new File(drivers, name);
        if (!new File(folder, "meta.json").isFile()) return;
        StringBuilder text = new StringBuilder();
        if (url != null && !url.isEmpty()) text.append("url=").append(url).append('\n');
        if (file != null && !file.isEmpty()) text.append("file=").append(file).append('\n');
        if (text.length() == 0) return;
        try (FileOutputStream out = new FileOutputStream(new File(folder, "apricot-origin"))) {
            out.write(text.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    /**
     * True when an added driver came from this release address, or from a
     * picked file with this name and no release address.
     */
    static boolean hasAsset(File drivers, String url, String file) {
        File[] folders = drivers == null ? null : drivers.listFiles();
        if (folders == null) return false;
        for (File folder : folders) {
            if (!new File(folder, "meta.json").isFile()) continue;
            String origin;
            try {
                origin = new String(read(new File(folder, "apricot-origin"), 4096),
                        StandardCharsets.UTF_8);
            } catch (IOException ignored) {
                continue;
            }
            String savedUrl = originValue(origin, "url");
            String savedFile = originValue(origin, "file");
            if (url != null && !url.isEmpty() && url.equals(savedUrl)) return true;
            if (savedUrl.isEmpty() && file != null && !file.isEmpty() && file.equals(savedFile)) {
                return true;
            }
        }
        return false;
    }

    private static String originValue(String text, String key) {
        String prefix = key + "=";
        for (String line : text.split("\n")) {
            if (line.startsWith(prefix)) return line.substring(prefix.length()).trim();
        }
        return "";
    }

    static String folderName(String name) {
        String folder = name.replaceAll("[^A-Za-z0-9._-]+", "-").replaceAll("^[-.]+|-+$", "");
        return folder.length() > 64 ? folder.substring(0, 64) : folder;
    }

    private static String fromZip(File zipped, File to) throws IOException {
        try (ZipFile zip = new ZipFile(zipped)) {
            if (zip.size() > 1024) throw new NotDriver("the zip has more files than a driver");
            String folder = null;
            List<ZipEntry> entries = new ArrayList<>();
            Enumeration<? extends ZipEntry> all = zip.entries();
            while (all.hasMoreElements()) {
                ZipEntry entry = all.nextElement();
                String path = entry.getName();
                if (path.startsWith("/") || path.contains("\\") || path.contains(":")
                        || ("/" + path + "/").contains("/../")) {
                    throw new NotDriver("the zip has a path out of it, " + path);
                }
                entries.add(entry);
                if (path.endsWith("meta.json") && (path.equals("meta.json")
                        || path.indexOf('/') == path.length() - "meta.json".length())) {
                    String at = path.substring(0, path.length() - "meta.json".length());
                    if (folder == null || at.length() < folder.length()) folder = at;
                }
            }
            if (folder == null) throw new NotDriver("the zip has no meta.json");
            byte[] metaBytes;
            try (InputStream metaIn = zip.getInputStream(zip.getEntry(folder + "meta.json"))) {
                metaBytes = readAll(metaIn, 1 << 16);
            }
            String meta = new String(metaBytes, StandardCharsets.UTF_8);
            String library = json(meta, "libraryName");
            if (!plainLibrary(library)) {
                throw new NotDriver("its libraryName is not a library's name, " + library);
            }
            to.mkdirs();
            try (OutputStream out = new FileOutputStream(new File(to, "meta.json"))) {
                out.write(metaBytes);
            }
            long left = MOST;
            for (ZipEntry entry : entries) {
                String name = entry.getName().substring(Math.min(folder.length(), entry.getName().length()));
                if (entry.isDirectory() || !entry.getName().startsWith(folder) || !plainLibrary(name)) {
                    continue;
                }
                File file = new File(to, name);
                try (InputStream entryIn = zip.getInputStream(entry)) {
                    left -= copy(entryIn, file, left);
                }
                checkLibrary(file);
            }
            if (!new File(to, library).isFile()) throw new NotDriver("the zip has no " + library);
            List<String> kept = new ArrayList<>();
            kept.add(library);
            for (int at = 0; at < kept.size(); at++) {
                for (String needed : needed(new File(to, kept.get(at)))) {
                    if (!kept.contains(needed) && new File(to, needed).isFile()) kept.add(needed);
                }
            }
            String[] names = to.list();
            if (names != null) {
                for (String name : names) {
                    if (!"meta.json".equals(name) && !kept.contains(name)) new File(to, name).delete();
                }
            }
            return meta;
        }
    }

    private static List<String> needed(File library) throws IOException {
        List<String> names = new ArrayList<>();
        try (RandomAccessFile file = new RandomAccessFile(library, "r")) {
            ByteBuffer header = at(file, 0, 64);
            long sections = header.getLong(0x28);
            int size = header.getShort(0x3a) & 0xffff;
            int count = Math.min(header.getShort(0x3c) & 0xffff, 256);
            if (size < 64 || sections <= 0) return names;
            for (int i = 0; i < count; i++) {
                ByteBuffer section = at(file, sections + (long) i * size, 64);
                if (section.limit() < 64 || section.getInt(4) != 6) continue;
                ByteBuffer dynamic = at(file, section.getLong(0x18),
                        (int) Math.min(section.getLong(0x20), 1 << 16));
                int link = section.getInt(0x28);
                if (link < 0 || link >= count) break;
                ByteBuffer strings = at(file, sections + (long) link * size, 64);
                long text = strings.getLong(0x18);
                for (int entry = 0; entry + 16 <= dynamic.limit() && dynamic.getLong(entry) != 0
                        && names.size() < 64; entry += 16) {
                    if (dynamic.getLong(entry) == 1) {
                        ByteBuffer name = at(file, text + dynamic.getLong(entry + 8), 256);
                        StringBuilder built = new StringBuilder();
                        while (name.hasRemaining() && name.get(name.position()) != 0) {
                            built.append((char) name.get());
                        }
                        names.add(built.toString());
                    }
                }
                break;
            }
        } catch (RuntimeException error) {
            throw new NotDriver(library.getName() + " is not a library that loads");
        }
        return names;
    }

    private static ByteBuffer at(RandomAccessFile file, long offset, int size) throws IOException {
        byte[] bytes = new byte[(int) Math.max(0, Math.min(size, file.length() - offset))];
        file.seek(offset);
        file.readFully(bytes);
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static String fromLibrary(File library, String name, File to) throws IOException {
        if (name == null || !plainLibrary(name)) name = "libvulkan_added.so";
        checkLibrary(library);
        to.mkdirs();
        if (!library.renameTo(new File(to, name))) throw new IOException("could not keep " + name);
        String meta = "{\n  \"schemaVersion\": 1,\n  \"name\": \""
                + name.replaceAll("^lib", "").replaceAll("\\.so$", "")
                + "\",\n  \"libraryName\": \"" + name + "\"\n}\n";
        try (OutputStream out = new FileOutputStream(new File(to, "meta.json"))) {
            out.write(meta.getBytes(StandardCharsets.UTF_8));
        }
        return meta;
    }

    private static boolean plainLibrary(String name) {
        return name.endsWith(".so") && name.length() > 3 && !name.startsWith(".")
                && !name.contains("/") && !name.contains("\\");
    }

    private static void checkLibrary(File file) throws IOException {
        byte[] head = read(file, 20);
        boolean elf = head.length == 20 && head[0] == 0x7f && head[1] == 'E'
                && head[2] == 'L' && head[3] == 'F';
        if (!elf || head[4] != 2 || ((head[18] & 0xff) | (head[19] & 0xff) << 8) != ARM64) {
            throw new NotDriver(file.getName() + " is not a 64-bit ARM library");
        }
    }

    private static String json(String text, String key) {
        Matcher match = JSON_STRING.matcher(text);
        while (match.find()) {
            if (key.equals(match.group(1))) {
                return match.group(2).replace("\\\"", "\"").replace("\\n", " ");
            }
        }
        return "";
    }

    private static long copy(InputStream in, File to, long most) throws IOException {
        File parent = to.getParentFile();
        if (parent != null) parent.mkdirs();
        byte[] buffer = new byte[1 << 16];
        long done = 0;
        try (FileOutputStream out = new FileOutputStream(to)) {
            int read;
            while ((read = in.read(buffer)) > 0) {
                done += read;
                if (done > most) throw new NotDriver("it is bigger than a driver should be");
                out.write(buffer, 0, read);
            }
        }
        return done;
    }

    private static byte[] read(File file, int most) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            return readAll(in, most);
        }
    }

    private static byte[] readAll(InputStream in, int most) throws IOException {
        byte[] bytes = new byte[most];
        int at = 0;
        while (at < most) {
            int read = in.read(bytes, at, most - at);
            if (read < 0) break;
            at += read;
        }
        byte[] out = new byte[at];
        System.arraycopy(bytes, 0, out, 0, at);
        return out;
    }

    static void deleteAll(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteAll(child);
        }
        file.delete();
    }
}
