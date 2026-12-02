package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;

public final class TitleUpdateDumpTest {
    public static void main(String[] args) throws Exception {
        File work = Files.createTempDirectory("apricot-title-update-dump").toFile();
        try {
            File update = writeCia(work, "patch.cia", 0x0004_000E_0016_4800L);
            File game = writeCia(work, "game.cia", 0x0004_0000_0016_4800L);
            File dlc = writeCia(work, "dlc.cia", 0x0004_008C_0016_4800L);
            check(TitleUpdateDump.isAddonContent(update), "update CIA high word is detected");
            check(TitleUpdateDump.isAddonContent(dlc), "DLC CIA high word is detected");
            check(!TitleUpdateDump.isAddonContent(game), "base game CIA stays a dump");
            check(TitleUpdateDump.tryReadCiaTitleId(update) == 0x0004_000E_0016_4800L,
                    "TMD title id is read big-endian");
            File sibling = new File(work, "update.cia");
            check(sibling.createNewFile() || sibling.isFile(), "create sibling name");
            check(TitleUpdateDump.isAddonContent(sibling), "update.cia name is hidden");
            File base = new File(work, "Mario.3ds");
            check(base.createNewFile() || base.isFile(), "create base dump");
            check(TitleUpdateDump.findSibling(base, "Mario.3ds").equals(sibling),
                    "findSibling prefers update.cia beside the dump");
        } finally {
            remove(work);
        }
        System.out.println("TitleUpdateDumpTest passed");
    }

    /** Minimal CIA with a TMD title id, matching zakuro-fs test layout. */
    private static File writeCia(File dir, String name, long titleId) throws IOException {
        final int headerSize = 0x2020;
        final int certificates = 0xA00;
        final int ticket = 0x350;
        final int contentRecords = 0xC4 + 64 * 0x24;
        final int contentRecordSize = 0x30;
        int tmdSize = 0x140 + contentRecords + 2 * contentRecordSize;
        int tmdOffset = 0x2040 + 0xA00 + 0x380;
        byte[] data = new byte[tmdOffset + tmdSize];
        putU32le(data, 0, headerSize);
        putU32le(data, 0x08, certificates);
        putU32le(data, 0x0C, ticket);
        putU32le(data, 0x10, tmdSize);
        data[0x20] = (byte) 0xC0;
        putU32be(data, tmdOffset, 0x0001_0004);
        int header = tmdOffset + 0x140;
        putU64be(data, header + 0x4C, titleId);
        putU16be(data, header + 0x9E, 2);
        for (int i = 0; i < 2; i++) {
            int record = header + contentRecords + i * contentRecordSize;
            putU16be(data, record + 0x04, i);
            putU64be(data, record + 0x08, i == 0 ? 0x600L : 0x200L);
        }
        File file = new File(dir, name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(data);
        }
        return file;
    }

    private static void putU16be(byte[] data, int at, int value) {
        data[at] = (byte) (value >>> 8);
        data[at + 1] = (byte) value;
    }

    private static void putU32le(byte[] data, int at, int value) {
        data[at] = (byte) value;
        data[at + 1] = (byte) (value >>> 8);
        data[at + 2] = (byte) (value >>> 16);
        data[at + 3] = (byte) (value >>> 24);
    }

    private static void putU32be(byte[] data, int at, int value) {
        data[at] = (byte) (value >>> 24);
        data[at + 1] = (byte) (value >>> 16);
        data[at + 2] = (byte) (value >>> 8);
        data[at + 3] = (byte) value;
    }

    private static void putU64be(byte[] data, int at, long value) {
        for (int i = 7; i >= 0; i--) {
            data[at + (7 - i)] = (byte) (value >>> (i * 8));
        }
    }

    private static void remove(File file) throws IOException {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                remove(child);
            }
        }
        if (file.exists() && !file.delete()) {
            throw new IOException("could not clean " + file);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
