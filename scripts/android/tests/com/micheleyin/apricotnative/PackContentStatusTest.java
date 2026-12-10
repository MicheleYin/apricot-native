package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class PackContentStatusTest {
    public static void main(String[] args) throws Exception {
        File work = Files.createTempDirectory("apricot-pack-content").toFile();
        try {
            File pack = new File(work, "0004000000164800");
            check(pack.mkdirs(), "create pack");
            write(new File(pack, "game.3ds"), new byte[2048]);
            PackContentStatus.Summary empty = PackContentStatus.forPack(pack);
            check(empty.base.startsWith("Present"), "base present");
            check(empty.gameUpdate.startsWith("None"),
                    "no update yet: " + empty.gameUpdate);
            check(empty.dlc.equals("None found"), "dlc unavailable");

            File update = writeNcch(work, "update.cia", 0x0004_000E_0016_4800L, 42);
            write(new File(pack, "update.cia"), readAll(update));
            write(new File(pack, "update.txt"),
                    "title=0004000E00164800\nsource=test\n".getBytes(StandardCharsets.UTF_8));
            PackContentStatus.Summary baked = PackContentStatus.forPack(pack);
            check(baked.gameUpdate.startsWith("Baked"), "baked update status");
            check(baked.gameUpdate.contains("0004000E00164800"), "shows update title id");
            check(baked.gameUpdate.contains("v42"), "shows NCCH version");
            File bakedDlc = new File(pack, "dlc");
            check(bakedDlc.mkdir(), "create baked DLC folder");
            write(new File(bakedDlc, "0004008C00164800.cia"), new byte[128]);
            check(PackContentStatus.forPack(pack).dlc.startsWith("Baked · 1 DLC title"),
                    "baked DLC shown in pack status");

            File originals = new File(work, "originals");
            check(originals.mkdirs(), "create originals");
            File dump = new File(originals, "Mario.3ds");
            write(dump, new byte[512]);
            File sibling = new File(originals, "update.cia");
            write(sibling, readAll(update));
            PackContentStatus.Summary pending = PackContentStatus.forDump(dump);
            check(pending.gameUpdate.startsWith("Will bake on Build"), "dump sibling update");
            check(pending.base.startsWith("Original dump"), "dump base line");
        } finally {
            remove(work);
        }
        System.out.println("PackContentStatusTest passed");
    }

    private static File writeNcch(File dir, String name, long programId, int version)
            throws IOException {
        byte[] data = new byte[0x400];
        data[0x100] = 'N';
        data[0x101] = 'C';
        data[0x102] = 'C';
        data[0x103] = 'H';
        data[0x112] = (byte) version;
        data[0x113] = (byte) (version >>> 8);
        for (int i = 0; i < 8; i++) {
            data[0x118 + i] = (byte) (programId >>> (i * 8));
        }
        File file = new File(dir, name);
        write(file, data);
        return file;
    }

    private static byte[] readAll(File file) throws IOException {
        byte[] data = new byte[(int) file.length()];
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            in.read(data);
        }
        return data;
    }

    private static void write(File file, byte[] data) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(data);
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
