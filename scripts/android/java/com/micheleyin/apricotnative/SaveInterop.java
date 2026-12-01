package com.micheleyin.apricotnative;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Compatibility layer that identifies and parses save backups from Apricot
 * Native and other 3DS emulators into Zakuro's expanded host SaveData tree.
 *
 * <p>See {@code docs/save-interop.md} for the format map and parser plan.
 */
final class SaveInterop {
    enum Kind {
        APRICOT_NATIVE("Apricot Native ZIP"),
        CITRA_AZAHAR("Citra / Azahar ZIP"),
        CHECKPOINT("Checkpoint-style ZIP"),
        DISA_RAW("Raw DISA .sav"),
        UNKNOWN("Unknown");

        final String label;

        Kind(String label) {
            this.label = label;
        }
    }

    /** Result of sniffing a backup before or while extracting it. */
    static final class Detection {
        final Kind kind;
        final String titleId; // nullable when the wire form carries no ID
        final String detail;

        Detection(Kind kind, String titleId, String detail) {
            this.kind = kind;
            this.titleId = titleId;
            this.detail = detail;
        }
    }

    private static final String APRICOT_MANIFEST = "__pocket_native_save__/manifest.txt";
    private static final String APRICOT_MANIFEST_DIR = "__pocket_native_save__";
    private static final String CITRA_ID0 =
            "00000000000000000000000000000000";
    private static final Pattern CITRA_SAVE_ROOT = Pattern.compile(
            "(?i)(?:^|/)(?:nintendo 3ds/)?(?:[0-9a-f]{32}/){0,2}title/"
                    + "([0-9a-f]{8})/([0-9a-f]{8})/data/00000001(?:/|$)(.*)");
    private static final int MAX_ENTRIES = 20000;
    private static final long MAX_BYTES = 2L * 1024 * 1024 * 1024;
    private static final byte[] BUFFER = new byte[32768];

    private SaveInterop() {}

    static String exportFileName(Kind kind, String titleId) {
        String id = titleId.toUpperCase(Locale.ROOT);
        if (kind == Kind.CITRA_AZAHAR) {
            return "Citra-Azahar-save-" + id + ".zip";
        }
        return "Apricot-Native-save-" + id + ".zip";
    }

    /**
     * Sniffs a spooled backup file. Prefer this before showing a confirm
     * dialog so the UI can name the detected format.
     */
    static Detection identify(File backup) throws IOException {
        if (!backup.isFile()) {
            throw new IOException("the selected save is not a file");
        }
        byte[] head = readHead(backup, 0x200);
        if (isZipLocalHeader(head)) {
            return identifyZip(backup);
        }
        if (isDisaSav(head)) {
            return new Detection(Kind.DISA_RAW, null,
                    "Raw DISA cartridge/SD images are detected but not unpacked yet. "
                            + "Export an expanded save from Checkpoint or Azahar instead.");
        }
        return new Detection(Kind.UNKNOWN, null,
                "Not a ZIP save backup or a recognizable DISA .sav");
    }

    /**
     * Parses {@code backup} into Zakuro host SaveData files under {@code stage}.
     * Returns the detection used for messaging.
     */
    static Detection extractInto(File backup, File stage, String expectedTitleId) throws IOException {
        Detection detected = identify(backup);
        switch (detected.kind) {
            case APRICOT_NATIVE:
                extractApricotZip(backup, stage, expectedTitleId);
                return detected;
            case CITRA_AZAHAR:
                extractCitraZip(backup, stage, expectedTitleId, detected.titleId);
                return detected;
            case CHECKPOINT:
                extractCheckpointZip(backup, stage);
                return detected;
            case DISA_RAW:
                throw new IOException(detected.detail);
            default:
                throw new IOException(detected.detail != null
                        ? detected.detail
                        : "unrecognized save backup");
        }
    }

    static void writeCitraZip(File save, String titleId, OutputStream output) throws IOException {
        String id = titleId.toUpperCase(Locale.ROOT);
        if (!id.matches("[0-9A-F]{16}")) {
            throw new IOException("title ID is not 16 hex digits");
        }
        if (save.exists() && !save.isDirectory()) {
            throw new IOException("the savedata path is not a folder");
        }
        String high = id.substring(0, 8).toLowerCase(Locale.ROOT);
        String low = id.substring(8, 16).toLowerCase(Locale.ROOT);
        String prefix = "Nintendo 3DS/" + CITRA_ID0 + "/" + CITRA_ID0
                + "/title/" + high + "/" + low + "/data/00000001/";
        ZipOutputStream zip = new ZipOutputStream(output);
        zip.putNextEntry(new ZipEntry(prefix));
        zip.closeEntry();
        if (save.isDirectory()) {
            writeDirectory(save, save, zip, prefix, new HashSet<>());
        }
        zip.finish();
        zip.flush();
    }

    private static Detection identifyZip(File backup) throws IOException {
        boolean apricot = false;
        String apricotId = null;
        LinkedHashSet<String> citraTitles = new LinkedHashSet<>();
        boolean sawFiles = false;
        boolean sawNintendoTree = false;
        try (ZipInputStream zip = openZip(backup)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = normalizeZipName(entry.getName());
                if (APRICOT_MANIFEST.equals(name)) {
                    apricot = true;
                    apricotId = readApricotTitleId(zip);
                } else if (!name.isEmpty()) {
                    sawFiles = true;
                    if (name.toLowerCase(Locale.ROOT).contains("nintendo 3ds/")
                            || name.toLowerCase(Locale.ROOT).contains("/title/")) {
                        sawNintendoTree = true;
                    }
                    Matcher match = CITRA_SAVE_ROOT.matcher(name);
                    if (match.find()) {
                        citraTitles.add((match.group(1) + match.group(2)).toUpperCase(Locale.ROOT));
                    }
                }
                zip.closeEntry();
            }
        }
        if (apricot) {
            return new Detection(Kind.APRICOT_NATIVE, apricotId, Kind.APRICOT_NATIVE.label);
        }
        if (!citraTitles.isEmpty()) {
            String only = citraTitles.size() == 1 ? citraTitles.iterator().next() : null;
            String detail = only != null
                    ? Kind.CITRA_AZAHAR.label + " for " + only
                    : Kind.CITRA_AZAHAR.label + " with " + citraTitles.size() + " titles";
            return new Detection(Kind.CITRA_AZAHAR, only, detail);
        }
        if (sawNintendoTree) {
            return new Detection(Kind.UNKNOWN, null,
                    "ZIP looks like a Citra/Azahar tree but has no data/00000001 save folder");
        }
        if (sawFiles) {
            return new Detection(Kind.CHECKPOINT, null, Kind.CHECKPOINT.label);
        }
        return new Detection(Kind.UNKNOWN, null, "ZIP archive has no save files");
    }

    private static void extractApricotZip(File backup, File stage, String expectedId) throws IOException {
        String root = stage.getCanonicalPath();
        Set<String> names = new HashSet<>();
        boolean foundManifest = false;
        int entries = 0;
        long bytes = 0;
        try (ZipInputStream zip = openZip(backup)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > MAX_ENTRIES) {
                    throw new IOException("archive has too many entries");
                }
                String name = normalizeZipName(entry.getName());
                if (APRICOT_MANIFEST.equals(name)) {
                    if (foundManifest) {
                        throw new IOException("archive has more than one manifest");
                    }
                    String manifest = new String(readLimited(zip, 256), StandardCharsets.UTF_8);
                    String modern = "Apricot Native save archive\nTitle ID: " + expectedId + "\nFormat: 1\n";
                    String legacy = "Pocket Native save archive\nTitle ID: " + expectedId + "\nFormat: 1\n";
                    if (!manifest.equals(modern) && !manifest.equals(legacy)) {
                        throw new IOException("archive is not an Apricot Native save for this game");
                    }
                    foundManifest = true;
                    zip.closeEntry();
                    continue;
                }
                if (name.equals(APRICOT_MANIFEST_DIR) || name.startsWith(APRICOT_MANIFEST_DIR + "/")) {
                    throw new IOException("archive contains an unsupported reserved path");
                }
                if (name.isEmpty()) {
                    zip.closeEntry();
                    continue;
                }
                boolean directory = entry.isDirectory() || name.endsWith("/");
                validateEntryName(name, directory);
                String normalized = directory ? name.substring(0, name.length() - 1) : name;
                if (!names.add(normalized)) {
                    throw new IOException("archive contains duplicate paths");
                }
                File target = new File(stage, normalized);
                String canonical = target.getCanonicalPath();
                if (!canonical.startsWith(root + File.separator)) {
                    throw new IOException("archive path escapes the save folder");
                }
                if (directory) {
                    if (!target.isDirectory() && !target.mkdirs()) {
                        throw new IOException("could not create a save folder");
                    }
                } else {
                    File parent = target.getParentFile();
                    if (!parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("could not create a save folder");
                    }
                    try (OutputStream output = new FileOutputStream(target)) {
                        bytes += copy(zip, output, MAX_BYTES - bytes);
                    }
                }
                zip.closeEntry();
            }
        }
        if (!foundManifest) {
            throw new IOException("archive is missing its Apricot Native save manifest");
        }
    }

    private static void extractCitraZip(File backup, File stage, String expectedId, String detectedId)
            throws IOException {
        String expect = expectedId.toUpperCase(Locale.ROOT);
        if (detectedId != null && !detectedId.equals(expect)) {
            throw new IOException("Citra/Azahar save is for title " + detectedId
                    + ", not " + expect);
        }
        String root = stage.getCanonicalPath();
        Set<String> names = new HashSet<>();
        int entries = 0;
        long bytes = 0;
        boolean wrote = false;
        try (ZipInputStream zip = openZip(backup)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > MAX_ENTRIES) {
                    throw new IOException("archive has too many entries");
                }
                String name = normalizeZipName(entry.getName());
                Matcher match = CITRA_SAVE_ROOT.matcher(name);
                if (!match.find()) {
                    zip.closeEntry();
                    continue;
                }
                String title = (match.group(1) + match.group(2)).toUpperCase(Locale.ROOT);
                if (!title.equals(expect)) {
                    zip.closeEntry();
                    continue;
                }
                String relative = match.group(3) == null ? "" : match.group(3);
                boolean directory = entry.isDirectory() || name.endsWith("/") || relative.isEmpty();
                if (relative.isEmpty()) {
                    zip.closeEntry();
                    continue;
                }
                if (relative.endsWith("/")) {
                    relative = relative.substring(0, relative.length() - 1);
                    directory = true;
                }
                validateEntryName(relative, directory);
                if (!names.add(relative)) {
                    throw new IOException("archive contains duplicate paths");
                }
                File target = new File(stage, relative);
                String canonical = target.getCanonicalPath();
                if (!canonical.startsWith(root + File.separator)) {
                    throw new IOException("archive path escapes the save folder");
                }
                if (directory) {
                    if (!target.isDirectory() && !target.mkdirs()) {
                        throw new IOException("could not create a save folder");
                    }
                } else {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("could not create a save folder");
                    }
                    try (OutputStream output = new FileOutputStream(target)) {
                        bytes += copy(zip, output, MAX_BYTES - bytes);
                    }
                    wrote = true;
                }
                zip.closeEntry();
            }
        }
        if (!wrote) {
            throw new IOException("Citra/Azahar ZIP has no save files for title " + expect);
        }
    }

    private static void extractCheckpointZip(File backup, File stage) throws IOException {
        Map<String, Boolean> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = openZip(backup)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = normalizeZipName(entry.getName());
                if (!name.isEmpty()) {
                    entries.put(name, entry.isDirectory() || name.endsWith("/"));
                }
                zip.closeEntry();
            }
        }
        if (entries.isEmpty()) {
            throw new IOException("Checkpoint ZIP has no save files");
        }
        for (String name : entries.keySet()) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.contains("nintendo 3ds/") || CITRA_SAVE_ROOT.matcher(name).find()) {
                throw new IOException("ZIP looks like a Citra tree; use a matching title path");
            }
            if (name.startsWith(APRICOT_MANIFEST_DIR + "/") || name.equals(APRICOT_MANIFEST_DIR)) {
                throw new IOException("archive contains an unsupported reserved path");
            }
        }
        String strip = sharedRootPrefix(entries.keySet());
        String root = stage.getCanonicalPath();
        Set<String> names = new HashSet<>();
        int count = 0;
        long bytes = 0;
        try (ZipInputStream zip = openZip(backup)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > MAX_ENTRIES) {
                    throw new IOException("archive has too many entries");
                }
                String name = normalizeZipName(entry.getName());
                if (name.isEmpty()) {
                    zip.closeEntry();
                    continue;
                }
                String relative = strip.isEmpty() ? name : name.substring(strip.length());
                if (relative.isEmpty()) {
                    zip.closeEntry();
                    continue;
                }
                boolean directory = entry.isDirectory() || relative.endsWith("/");
                validateEntryName(relative, directory);
                String normalized = directory ? relative.substring(0, relative.length() - 1) : relative;
                if (!names.add(normalized)) {
                    throw new IOException("archive contains duplicate paths");
                }
                File target = new File(stage, normalized);
                String canonical = target.getCanonicalPath();
                if (!canonical.startsWith(root + File.separator)) {
                    throw new IOException("archive path escapes the save folder");
                }
                if (directory) {
                    if (!target.isDirectory() && !target.mkdirs()) {
                        throw new IOException("could not create a save folder");
                    }
                } else {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("could not create a save folder");
                    }
                    try (OutputStream output = new FileOutputStream(target)) {
                        bytes += copy(zip, output, MAX_BYTES - bytes);
                    }
                }
                zip.closeEntry();
            }
        }
        if (names.isEmpty()) {
            throw new IOException("Checkpoint ZIP has no save files");
        }
    }

    /** One shared top-level folder prefix (`Game/`) when every entry uses it. */
    private static String sharedRootPrefix(Set<String> names) {
        String prefix = null;
        for (String name : names) {
            int slash = name.indexOf('/');
            if (slash <= 0) {
                return "";
            }
            String root = name.substring(0, slash + 1);
            if (prefix == null) {
                prefix = root;
            } else if (!prefix.equals(root)) {
                return "";
            }
        }
        return prefix == null ? "" : prefix;
    }

    private static void writeDirectory(File root, File directory, ZipOutputStream zip, String prefix,
            Set<String> names) throws IOException {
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
            if (!canonical.getPath().startsWith(canonicalRoot.getPath() + File.separator)
                    && !canonical.equals(canonicalRoot)) {
                throw new IOException("savedata contains a path outside its folder");
            }
            String relative = canonical.getPath().substring(canonicalRoot.getPath().length() + 1)
                    .replace(File.separatorChar, '/');
            validateEntryName(relative, child.isDirectory());
            if (!names.add(relative)) {
                throw new IOException("savedata contains a duplicate path");
            }
            String entryName = prefix + relative;
            if (child.isDirectory()) {
                zip.putNextEntry(new ZipEntry(entryName + "/"));
                zip.closeEntry();
                writeDirectory(root, child, zip, prefix, names);
            } else if (child.isFile()) {
                zip.putNextEntry(new ZipEntry(entryName));
                try (InputStream input = new FileInputStream(child)) {
                    copy(input, zip, Long.MAX_VALUE);
                }
                zip.closeEntry();
            } else {
                throw new IOException("savedata contains an unsupported file");
            }
        }
    }

    private static String readApricotTitleId(InputStream zip) throws IOException {
        String manifest = new String(readLimited(zip, 256), StandardCharsets.UTF_8);
        for (String line : manifest.split("\n")) {
            if (line.startsWith("Title ID: ")) {
                return line.substring("Title ID: ".length()).trim().toUpperCase(Locale.ROOT);
            }
        }
        return null;
    }

    private static ZipInputStream openZip(File backup) throws IOException {
        return new ZipInputStream(new BufferedInputStream(new FileInputStream(backup)));
    }

    private static String normalizeZipName(String name) {
        String normalized = name.replace('\\', '/');
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        if (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return normalized;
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

    private static boolean isZipLocalHeader(byte[] head) {
        return head.length >= 4
                && head[0] == 'P' && head[1] == 'K'
                && (head[2] == 3 || head[2] == 5 || head[2] == 7)
                && (head[3] == 4 || head[3] == 6 || head[3] == 8);
    }

    /** DISA header sits at 0x100 after the AES-CMAC block on cart/NAND/SD images. */
    static boolean isDisaSav(byte[] head) {
        return head.length >= 0x104
                && head[0x100] == 'D'
                && head[0x101] == 'I'
                && head[0x102] == 'S'
                && head[0x103] == 'A';
    }

    private static byte[] readHead(File file, int limit) throws IOException {
        byte[] buffer = new byte[limit];
        try (InputStream input = new FileInputStream(file)) {
            int offset = 0;
            while (offset < buffer.length) {
                int read = input.read(buffer, offset, buffer.length - offset);
                if (read < 0) {
                    break;
                }
                offset += read;
            }
            if (offset == buffer.length) {
                return buffer;
            }
            byte[] clipped = new byte[offset];
            System.arraycopy(buffer, 0, clipped, 0, offset);
            return clipped;
        }
    }

    private static byte[] readLimited(InputStream input, int limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int read;
        while ((read = input.read(BUFFER, 0, Math.min(BUFFER.length, limit + 1 - output.size()))) != -1) {
            output.write(BUFFER, 0, read);
            if (output.size() > limit) {
                throw new IOException("archive manifest is too large");
            }
        }
        return output.toByteArray();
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

    /** Lists title IDs present as Citra-style save roots (for tests/diagnostics). */
    static List<String> citraTitlesIn(File backup) throws IOException {
        Detection detection = identify(backup);
        List<String> titles = new ArrayList<>();
        if (detection.kind == Kind.CITRA_AZAHAR && detection.titleId != null) {
            titles.add(detection.titleId);
            return titles;
        }
        LinkedHashSet<String> found = new LinkedHashSet<>();
        try (ZipInputStream zip = openZip(backup)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                Matcher match = CITRA_SAVE_ROOT.matcher(normalizeZipName(entry.getName()));
                if (match.find()) {
                    found.add((match.group(1) + match.group(2)).toUpperCase(Locale.ROOT));
                }
                zip.closeEntry();
            }
        }
        titles.addAll(found);
        return titles;
    }
}
