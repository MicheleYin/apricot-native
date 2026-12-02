package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Locale;

/**
 * Title-update / DLC dumps that bake beside a base game and must not appear
 * as their own library covers. See {@code docs/title-updates.md}.
 */
final class TitleUpdateDump {
    static final int TID_HIGH_UPDATE = 0x0004000E;
    static final int TID_HIGH_DLC = 0x0004008C;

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
     * Loose title-update dump beside {@code fileRom}: {@code update.cia} or
     * {@code Game.update.cia} / {@code .zcia}.
     */
    static File findSibling(File fileRom, String displayName) {
        if (fileRom == null) {
            return null;
        }
        File parent = fileRom.getParentFile();
        if (parent == null) {
            return null;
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
                return candidate;
            }
        }
        return null;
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
