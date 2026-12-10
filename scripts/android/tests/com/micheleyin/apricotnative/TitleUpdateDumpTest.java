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
            check(sibling.delete(), "remove conventional name");
            check(update.delete(), "remove early patch.cia so only the odd name remains");

            // Odd dump name: library hides via TMD, discovery must match by id.
            File named = writeCia(work, "0004000E00164800.cia", 0x0004_000E_0016_4800L);
            TitleUpdateDump.Search byId = TitleUpdateDump.searchBeside(game, "game.cia");
            check(named.equals(byId.update), "searchBeside matches TMD low word: " + byId.detail);
            check(byId.detail.contains("matched TMD"), "search detail names TMD match");

            File other = writeCia(work, "other-update.cia", 0x0004_000E_000F_F400L);
            TitleUpdateDump.Search mismatch = TitleUpdateDump.searchBeside(game, "game.cia");
            check(named.equals(mismatch.update), "still picks matching low word among several");
            check(other.delete() && named.delete(), "clean oddly named CIAs");

            File pack = new File(work, "pack");
            File shared = new File(work, "shared");
            check(pack.mkdir() && shared.mkdir(), "create pack and sibling folders");
            File packGame = new File(pack, "game.3ds");
            writeNcsd(packGame, 0x0004_0000_0016_4800L);
            File wrongSibling = writeCia(shared, "update.cia", 0x0004_000E_000F_F400L);
            File matchingSibling = writeCia(shared, "0004000E00164800.cia", 0x0004_000E_0016_4800L);
            TitleUpdateDump.Search siblingSearch =
                    TitleUpdateDump.searchMatchingInDirectory(packGame, "Game", shared);
            check(matchingSibling.equals(siblingSearch.update),
                    "shared sibling lookup matches the pack title id, not generic update.cia");
            check(wrongSibling.delete() && matchingSibling.delete(), "clean sibling update CIAs");
            File namedCompressed = new File(shared, "Game.update.zcia");
            check(namedCompressed.createNewFile(), "create named compressed sibling update");
            check(namedCompressed.equals(
                    TitleUpdateDump.searchMatchingInDirectory(packGame, "Game", shared).update),
                    "shared sibling lookup accepts game-specific compressed update names");

            File alone = writeCia(work, "lonely-patch.cia", 0x0004_000E_00AB_CDEFL);
            File emptyBase = new File(work, "Encrypted.3ds");
            check(emptyBase.createNewFile() || emptyBase.isFile(), "empty .3ds has no readable id");
            TitleUpdateDump.Search sole = TitleUpdateDump.searchBeside(emptyBase, "Encrypted.3ds");
            check(alone.equals(sole.update), "sole update CIA used when base id unread: " + sole.detail);

            File nowhere = Files.createTempDirectory("apricot-title-update-empty").toFile();
            try {
                File lonelyBase = new File(nowhere, "Alone.3ds");
                check(lonelyBase.createNewFile() || lonelyBase.isFile(), "create empty-folder dump");
                TitleUpdateDump.Search miss = TitleUpdateDump.searchBeside(lonelyBase, "Alone.3ds");
                check(miss.update == null, "empty folder reports no update");
                check(miss.detail.contains("no update.cia"), "miss detail explains search: " + miss.detail);
            } finally {
                remove(nowhere);
            }

            // Free up space: delete only add-ons baked into this pack.
            File freeDir = Files.createTempDirectory("apricot-free-up-addons").toFile();
            try {
                File freeDump = new File(freeDir, "Kart.3ds");
                writeNcsd(freeDump, 0x0004_0000_000F_F400L);
                File freeUpdate = writeCia(freeDir, "update.cia", 0x0004_000E_000F_F400L);
                File freeDlc = writeCia(freeDir, "dlc.cia", 0x0004_008C_000F_F400L);
                File packNoBake = Files.createTempDirectory("apricot-pack-no-bake").toFile();
                check(new File(packNoBake, "game.3ds").createNewFile(), "pack without update.cia");
                check(TitleUpdateDump.cleanupAddons(freeDump, packNoBake).isEmpty(),
                        "unbaked update is not deleted with Free up");
                check(TitleUpdateDump.cleanupSummary(freeDump, packNoBake).contains("Keeps"),
                        "summary explains unbaked keep: "
                                + TitleUpdateDump.cleanupSummary(freeDump, packNoBake));

                File packBaked = Files.createTempDirectory("apricot-pack-baked").toFile();
                check(new File(packBaked, "game.3ds").createNewFile()
                        && new File(packBaked, "update.cia").createNewFile(),
                        "pack with baked update.cia");
                File bakedDlcDir = new File(packBaked, "dlc");
                check(bakedDlcDir.mkdir()
                        && new File(bakedDlcDir, "0004008C000FF400.cia").createNewFile(),
                        "pack with baked DLC");
                java.util.List<File> remove = TitleUpdateDump.cleanupAddons(freeDump, packBaked);
                check(remove.contains(freeUpdate), "baked update is deleted with Free up");
                check(remove.contains(freeDlc), "baked DLC is deleted with Free up");
                String bakedSummary = TitleUpdateDump.cleanupSummary(freeDump, packBaked);
                check(bakedSummary.contains("Also deletes"), "summary lists baked delete: " + bakedSummary);
                check(bakedSummary.contains("dlc.cia"),
                        "summary includes baked DLC cleanup: " + bakedSummary);
                remove(packNoBake);
                remove(packBaked);
            } finally {
                remove(freeDir);
            }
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

    private static void writeNcsd(File file, long titleId) throws IOException {
        byte[] data = new byte[0x200];
        data[0x100] = 'N';
        data[0x101] = 'C';
        data[0x102] = 'S';
        data[0x103] = 'D';
        for (int i = 0; i < 8; i++) {
            data[0x108 + i] = (byte) (titleId >>> (i * 8));
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(data);
        }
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
