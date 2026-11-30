package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** JDK-only checks for hiding dumps once a pack covers the title. */
public final class LibraryCoverageTest {
    public static void main(String[] args) throws Exception {
        File work = Files.createTempDirectory("apricot-library-coverage").toFile();
        try {
            File packs = new File(work, "packs");
            File originals = new File(work, "originals");
            File pack = new File(packs, "0004000001234567");
            File originalFolder = new File(originals, "0004000001234567");
            check(pack.mkdirs() && originalFolder.mkdirs(),
                    "create packs and originals");
            write(new File(pack, "game.3ds"), "pack-rom");
            write(new File(originalFolder, "game.3ds"), "orig-rom");
            File dump = new File(originals, "Mario.3ds");
            writeNcsd(dump, 0x0004000001234567L);
            write(new File(pack, "original.txt"), dump.getCanonicalPath());

            File chosen = LibraryCoverage.preferPackOverOriginals(
                    originalFolder, pack, packs, originals);
            check(chosen.equals(pack), "packs folder wins over originals title folder");
            chosen = LibraryCoverage.preferPackOverOriginals(
                    pack, originalFolder, packs, originals);
            check(chosen.equals(pack), "existing packs folder is kept");

            Set<String> packIds = LibraryCoverage.packTitleIds(Collections.singletonList(pack));
            check(packIds.contains("0004000001234567"), "pack title ids collected");
            Set<String> linked = LibraryCoverage.rememberedDumpPaths(
                    Collections.singletonList(pack), id -> "");
            check(linked.contains(dump.getCanonicalPath()),
                    "original.txt links the dump path");
            check(LibraryCoverage.dumpSupersededByPack(dump, packIds, linked),
                    "linked dump is hidden once the pack exists");
            check(LibraryCoverage.dumpSupersededByPack(dump, packIds, Collections.emptySet()),
                    "NCSD title ID also hides the dump against the pack id");

            File otherDump = new File(originals, "Zelda.3ds");
            writeNcsd(otherDump, 0x0004000009999999L);
            check(!LibraryCoverage.dumpSupersededByPack(otherDump, packIds, linked),
                    "unrelated dump stays visible");

            File cia = new File(originals, "Game.cia");
            write(cia, "not-ncsd");
            check(!LibraryCoverage.dumpSupersededByPack(cia, packIds, Collections.emptySet()),
                    "cia without link stays visible without a title-id match");
            check(LibraryCoverage.dumpSupersededByPack(cia, packIds,
                            new HashSet<>(Arrays.asList(cia.getCanonicalPath()))),
                    "cia hidden when remembered dump path matches");
        } finally {
            remove(work);
        }
        System.out.println("LibraryCoverageTest passed");
    }

    /** Minimal decrypted NCSD header with title id at 0x108. */
    private static void writeNcsd(File file, long titleId) throws IOException {
        byte[] header = new byte[0x200];
        header[0x100] = 'N';
        header[0x101] = 'C';
        header[0x102] = 'S';
        header[0x103] = 'D';
        for (int i = 0; i < 8; i++) {
            header[0x108 + i] = (byte) ((titleId >> (8 * i)) & 0xFF);
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(header);
        }
    }

    private static void write(File file, String value) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void remove(File file) throws IOException {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) remove(child);
        }
        if (file.exists() && !file.delete()) {
            throw new IOException("could not clean " + file);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
