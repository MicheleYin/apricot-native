package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Title-update / DLC dumps that bake beside a base game and must not appear
 * as their own library covers. See {@code docs/title-updates.md}.
 */
final class TitleUpdateDump {
    static final int TID_HIGH_UPDATE = 0x0004000E;
    static final int TID_HIGH_DLC = 0x0004008C;

    /** Result of looking beside a base dump / pack for a title update. */
    static final class Search {
        final File update;
        final String detail;

        Search(File update, String detail) {
            this.update = update;
            this.detail = detail == null ? "" : detail;
        }
    }

    private TitleUpdateDump() {}

    /**
     * True when this file is an update/DLC dump: conventional sibling names
     * ({@code update.cia}, {@code Game.update.cia}) or a CIA whose TMD title
     * id high word is update/DLC.
     */
    static boolean isAddonContent(File file) {
        if (file == null || !file.isFile()) {
            return false;
        }
        if (isSiblingName(file.getName())) {
            return true;
        }
        Integer high = tryReadCiaTitleHigh(file);
        return high != null && (high == TID_HIGH_UPDATE || high == TID_HIGH_DLC);
    }

    /** Names the kit / Builder look for beside a base dump. */
    static boolean isSiblingName(String fileName) {
        if (fileName == null || fileName.isEmpty()) {
            return false;
        }
        String name = fileName.toLowerCase(Locale.ROOT);
        return name.equals("update.cia")
                || name.equals("update.zcia")
                || name.endsWith(".update.cia")
                || name.endsWith(".update.zcia");
    }

    /**
     * Loose title-update dump beside {@code fileRom}: conventional names, or
     * any {@code .cia} whose TMD id is {@code 0004000E} matching this title.
     */
    static File findSibling(File fileRom, String displayName) {
        return searchBeside(fileRom, displayName).update;
    }

    /**
     * Same as {@link #findSibling}, with a short detail line for UI / BuildTrace
     * explaining what matched or what was searched.
     */
    static Search searchBeside(File fileRom, String displayName) {
        if (fileRom == null) {
            return new Search(null, "no base dump path");
        }
        File parent = fileRom.getParentFile();
        if (parent == null || !parent.isDirectory()) {
            return new Search(null, "no folder beside " + fileRom.getName());
        }
        String stem = displayName == null ? fileRom.getName() : displayName;
        int dot = stem.lastIndexOf('.');
        if (dot > 0) {
            stem = stem.substring(0, dot);
        }
        String[] names = {
                stem + ".update.cia",
                stem + ".update.zcia",
                "update.cia",
                "update.zcia",
        };
        for (String name : names) {
            File candidate = new File(parent, name);
            if (candidate.isFile()) {
                return new Search(candidate, "matched name " + candidate.getName()
                        + " in " + parent.getPath());
            }
        }

        Long baseId = tryReadBaseTitleId(fileRom);
        List<File> updates = listUpdateCias(parent);
        if (updates.isEmpty()) {
            return new Search(null, "no update.cia / *.update.cia / 0004000E CIA in "
                    + parent.getPath()
                    + (baseId == null ? " (base title id unread)" : " for "
                    + String.format(Locale.ROOT, "%016X", baseId)));
        }
        if (baseId != null) {
            int low = (int) (baseId & 0xFFFF_FFFFL);
            for (File candidate : updates) {
                Long id = tryReadCiaTitleId(candidate);
                if (id != null && (id >>> 32) == TID_HIGH_UPDATE
                        && (int) (id & 0xFFFF_FFFFL) == low) {
                    return new Search(candidate, "matched TMD "
                            + String.format(Locale.ROOT, "%016X", id)
                            + " (" + candidate.getName() + ") in " + parent.getPath());
                }
            }
            return new Search(null, "found " + updates.size()
                    + " update CIA(s) in " + parent.getPath()
                    + " but none match base "
                    + String.format(Locale.ROOT, "%016X", baseId)
                    + " — names: " + namesOf(updates));
        }
        if (updates.size() == 1) {
            File only = updates.get(0);
            Long id = tryReadCiaTitleId(only);
            return new Search(only, "sole update CIA " + only.getName()
                    + (id == null ? "" : " (" + String.format(Locale.ROOT, "%016X", id) + ")")
                    + " in " + parent.getPath()
                    + " (base title id unread; rebuild after dumping title id preferred)");
        }
        return new Search(null, "multiple update CIAs in " + parent.getPath()
                + " and base title id unread — names: " + namesOf(updates)
                + ". Rename the matching one to update.cia");
    }

    /**
     * Finds an update in a shared sibling directory without accepting a
     * conventional {@code update.cia} that belongs to another pack.
     */
    static Search searchMatchingInDirectory(File fileRom, String displayName, File directory) {
        if (fileRom == null) {
            return new Search(null, "no base dump path");
        }
        if (directory == null || !directory.isDirectory()) {
            return new Search(null, "no sibling folder beside " + fileRom.getName());
        }
        Long baseId = tryReadBaseTitleId(fileRom);
        if (baseId == null) {
            return new Search(null, "could not read base title id from " + fileRom.getName());
        }
        int low = (int) (baseId & 0xFFFF_FFFFL);
        List<File> updates = listUpdateCias(directory);
        for (File candidate : updates) {
            Long id = tryReadCiaTitleId(candidate);
            if (id != null && (id >>> 32) == TID_HIGH_UPDATE
                    && (int) (id & 0xFFFF_FFFFL) == low) {
                return new Search(candidate, "matched sibling TMD "
                        + String.format(Locale.ROOT, "%016X", id)
                        + " (" + candidate.getName() + ") in " + directory.getPath());
            }
        }

        String stem = displayName == null ? "" : displayName;
        int dot = stem.lastIndexOf('.');
        if (dot > 0) {
            stem = stem.substring(0, dot);
        }
        if (!stem.isEmpty()) {
            File compressed = new File(directory, stem + ".update.zcia");
            if (compressed.isFile()) {
                return new Search(compressed, "matched sibling name " + compressed.getName()
                        + " in " + directory.getPath());
            }
        }
        return new Search(null, "no matching update CIA in " + directory.getPath()
                + " for " + String.format(Locale.ROOT, "%016X", baseId)
                + (updates.isEmpty() ? "" : "; found " + updates.size()
                + " other update CIA(s): " + namesOf(updates)));
    }

    /** Base application title id from a dump ({@code .3ds}/{@code .cia}), or null. */
    static Long tryReadBaseTitleId(File rom) {
        if (rom == null || !rom.isFile()) {
            return null;
        }
        String ncsd = NcsdTitleId.tryRead(rom);
        if (ncsd != null) {
            try {
                return Long.parseUnsignedLong(ncsd, 16);
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        Long cia = tryReadCiaTitleId(rom);
        if (cia != null && (cia >>> 32) == 0x0004_0000L) {
            return cia;
        }
        return null;
    }

    static List<File> listUpdateCias(File directory) {
        return listCiasWithHigh(directory, TID_HIGH_UPDATE);
    }

    static List<File> listDlcCias(File directory) {
        List<File> found = listCiasWithHigh(directory, TID_HIGH_DLC);
        if (directory == null || !directory.isDirectory()) {
            return found;
        }
        File[] children = directory.listFiles();
        if (children == null) {
            return found;
        }
        for (File child : children) {
            if (child == null || !child.isFile()) {
                continue;
            }
            String name = child.getName().toLowerCase(Locale.ROOT);
            if (name.equals("dlc.cia") || name.equals("dlc.zcia")
                    || name.endsWith(".dlc.cia") || name.endsWith(".dlc.zcia")) {
                if (!found.contains(child)) {
                    found.add(child);
                }
            }
        }
        return found;
    }

    private static List<File> listCiasWithHigh(File directory, int highWord) {
        List<File> found = new ArrayList<>();
        if (directory == null || !directory.isDirectory()) {
            return found;
        }
        File[] children = directory.listFiles();
        if (children == null) {
            return found;
        }
        for (File child : children) {
            if (child == null || !child.isFile()) {
                continue;
            }
            String name = child.getName().toLowerCase(Locale.ROOT);
            if (!name.endsWith(".cia")) {
                continue;
            }
            Integer high = tryReadCiaTitleHigh(child);
            if (high != null && high == highWord) {
                found.add(child);
            }
        }
        return found;
    }

    /**
     * Loose update / DLC dumps beside {@code dump} that Free up space may
     * delete with the base dump. Updates are included only when the pack
     * already baked {@code update.cia}; DLC is included only when the pack
     * contains baked DLC CIAs.
     */
    static List<File> cleanupAddons(File dump, File pack) {
        List<File> remove = new ArrayList<>();
        if (dump == null || !dump.isFile()) {
            return remove;
        }
        File parent = dump.getParentFile();
        if (parent == null) {
            return remove;
        }
        boolean updateBaked = pack != null && new File(pack, "update.cia").isFile();
        if (updateBaked) {
            File matched = findSibling(dump, dump.getName());
            if (matched != null && matched.isFile() && !matched.equals(dump)) {
                remove.add(matched);
            }
            Long baseId = tryReadBaseTitleId(dump);
            if (baseId != null) {
                int low = (int) (baseId & 0xFFFF_FFFFL);
                for (File candidate : listUpdateCias(parent)) {
                    if (candidate.equals(dump) || remove.contains(candidate)) {
                        continue;
                    }
                    Long id = tryReadCiaTitleId(candidate);
                    if (id != null && (id >>> 32) == TID_HIGH_UPDATE
                            && (int) (id & 0xFFFF_FFFFL) == low) {
                        remove.add(candidate);
                    }
                }
            }
        }
        if (hasBakedDlc(pack)) {
            Long baseId = tryReadBaseTitleId(dump);
            int low = baseId == null ? 0 : (int) (baseId & 0xFFFF_FFFFL);
            for (File dlc : listDlcCias(parent)) {
                Long id = tryReadCiaTitleId(dlc);
                if (!dlc.equals(dump) && !remove.contains(dlc) && baseId != null
                        && id != null && (id >>> 32) == TID_HIGH_DLC
                        && (int) (id & 0xFFFF_FFFFL) == low) {
                    remove.add(dlc);
                }
            }
        }
        return remove;
    }

    /** Short confirm line for Free up: what else is deleted or kept. */
    static String cleanupSummary(File dump, File pack) {
        if (dump == null) {
            return "";
        }
        File parent = dump.getParentFile();
        List<File> remove = cleanupAddons(dump, pack);
        boolean updateBaked = pack != null && new File(pack, "update.cia").isFile();
        File update = findSibling(dump, dump.getName());
        List<File> dlc = parent == null ? Collections.emptyList() : listDlcCias(parent);
        StringBuilder text = new StringBuilder();
        if (!remove.isEmpty()) {
            text.append("Also deletes ");
            text.append(namesOf(remove));
            text.append(" (baked into the pack).");
        } else if (update != null && update.isFile() && !updateBaked) {
            text.append("Keeps ").append(update.getName())
                    .append(" — game update was not baked into the pack.");
        }
        if (!dlc.isEmpty() && !hasBakedDlc(pack)) {
            if (text.length() > 0) {
                text.append(' ');
            }
            text.append("Keeps DLC dump")
                    .append(dlc.size() == 1 ? " " + dlc.get(0).getName() : "s")
                    .append(" — DLC was not baked into the pack.");
        }

        return text.toString();
    }

    private static boolean hasBakedDlc(File pack) {
        File directory = pack == null ? null : new File(pack, "dlc");
        File[] files = directory == null ? null : directory.listFiles((dir, name) ->
                name.toLowerCase(Locale.ROOT).endsWith(".cia"));
        return files != null && files.length > 0;
    }

    private static String namesOf(List<File> files) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < files.size(); i++) {
            if (i > 0) {
                text.append(", ");
            }
            text.append(files.get(i).getName());
        }
        return text.toString();
    }

    /**
     * High word of a CIA's TMD title id, or null when the file is not a
     * readable CIA (or is truncated). Title id lives in the TMD plaintext.
     */
    static Integer tryReadCiaTitleHigh(File file) {
        Long id = tryReadCiaTitleId(file);
        return id == null ? null : (int) (id >>> 32);
    }

    static Long tryReadCiaTitleId(File file) {
        if (file == null || !file.isFile() || file.length() < 0x2020) {
            return null;
        }
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (!(name.endsWith(".cia"))) {
            return null;
        }
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            byte[] header = new byte[0x2020];
            in.readFully(header);
            if (u32le(header, 0) != 0x2020) {
                return null;
            }
            long certificates = u32le(header, 0x08) & 0xFFFF_FFFFL;
            long ticket = u32le(header, 0x0C) & 0xFFFF_FFFFL;
            long tmdSize = u32le(header, 0x10) & 0xFFFF_FFFFL;
            if (tmdSize < 0x200 || tmdSize > (1 << 20)) {
                return null;
            }
            long tmdOffset = align64(align64(align64(0x2020) + certificates) + ticket);
            if (tmdOffset + tmdSize > file.length()) {
                return null;
            }
            byte[] tmd = new byte[(int) tmdSize];
            in.seek(tmdOffset);
            in.readFully(tmd);
            int sigType = u32be(tmd, 0) & 0xFFFF;
            int signature;
            if (sigType == 0x0000 || sigType == 0x0003) {
                signature = 0x240;
            } else if (sigType == 0x0001 || sigType == 0x0004) {
                signature = 0x140;
            } else if (sigType == 0x0002 || sigType == 0x0005) {
                signature = 0x80;
            } else {
                signature = -1;
            }
            if (signature < 0 || signature + 0x54 > tmd.length) {
                return null;
            }
            return u64be(tmd, signature + 0x4C);
        } catch (IOException ignored) {
            return null;
        }
    }

    private static long align64(long n) {
        return (n + 63) & ~63L;
    }

    private static int u32le(byte[] data, int at) {
        return (data[at] & 0xFF)
                | ((data[at + 1] & 0xFF) << 8)
                | ((data[at + 2] & 0xFF) << 16)
                | ((data[at + 3] & 0xFF) << 24);
    }

    private static int u32be(byte[] data, int at) {
        return ((data[at] & 0xFF) << 24)
                | ((data[at + 1] & 0xFF) << 16)
                | ((data[at + 2] & 0xFF) << 8)
                | (data[at + 3] & 0xFF);
    }

    private static long u64be(byte[] data, int at) {
        long value = 0;
        for (int i = 0; i < 8; i++) {
            value = (value << 8) | (data[at + i] & 0xFF);
        }
        return value;
    }
}
