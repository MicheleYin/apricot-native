package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

public final class GameLibraryScanTest {
    public static void main(String[] args) throws Exception {
        File work = Files.createTempDirectory("pocket-native-library-scan").toFile();
        try {
            File nested = new File(work, "Apricot Native/apricot-native/games/0004000001111111");
            File shallow = new File(work, "0004000002222222");
            File ignored = new File(work, ".incoming");
            File incomplete = new File(work, "0004000003333333");
            File dumps = new File(work, "dumps");
            File deep = new File(work, "a/b/c/d/e/0004000004444444");
            check(nested.mkdirs() && shallow.mkdirs() && ignored.mkdirs() && incomplete.mkdirs()
                            && dumps.mkdirs() && deep.mkdirs(),
                    "create fixture folders");
            write(new File(nested, "game.3ds"), "rom");
            write(new File(nested, "title.so"), "code");
            write(new File(shallow, "game.3ds"), "rom");
            write(new File(ignored, "game.3ds"), "hidden");
            write(new File(incomplete, "readme.txt"), "no rom");
            write(new File(dumps, "Mario.3ds"), "dump-rom");
            write(new File(dumps, "Zelda.cia"), "cia-rom");
            write(new File(dumps, "update.cia"), "update-rom");
            write(new File(dumps, "Mario.update.cia"), "named-update");
            write(new File(deep, "game.3ds"), "deep-rom");

            List<File> found = GameLibraryScan.findGameFolders(work);
            check(found.size() == 3, "finds nested, shallow, and depth-5 game folders");
            check(GameLibraryScan.looksLikeGameFolder(nested)
                    && GameLibraryScan.looksLikeGameFolder(shallow)
                    && GameLibraryScan.looksLikeGameFolder(deep),
                    "game.3ds marks a library folder");
            check(!GameLibraryScan.looksLikeGameFolder(incomplete)
                    && !GameLibraryScan.looksLikeGameFolder(ignored),
                    "incomplete and dot folders are ignored");
            check(GameLibraryScan.titleCodeIn(nested) != null
                    && GameLibraryScan.titleCodeIn(shallow) == null,
                    "optional title.so is detected when present");
            check(GameLibraryScan.findGameFolders(work, 1).size() == 1,
                    "depth limit still finds top-level games only");
            check(GameLibraryScan.findGameFolders(null).isEmpty()
                    && GameLibraryScan.findGameFolders(new File(work, "missing")).isEmpty(),
                    "missing roots yield an empty scan");

            List<File> loose = GameLibraryScan.findLooseRoms(work);
            check(loose.size() == 2, "finds loose dumps and skips settled game.3ds");
            check(GameLibraryScan.isSupportedRom(new File(dumps, "Mario.3ds"))
                    && GameLibraryScan.isSupportedRom(new File(dumps, "Zelda.cia"))
                    && !GameLibraryScan.isSupportedRom(new File(incomplete, "readme.txt")),
                    "ROM extension helper matches supported dumps");
            for (File rom : loose) {
                check(!"game.3ds".equalsIgnoreCase(rom.getName()),
                        "settled game.3ds is not a loose dump");
                check(!TitleUpdateDump.isAddonContent(rom),
                        "title updates are not listed as loose dumps");
            }
            check(TitleUpdateDump.isSiblingName("update.cia")
                    && TitleUpdateDump.isSiblingName("Mario.update.cia")
                    && !TitleUpdateDump.isSiblingName("Zelda.cia"),
                    "sibling update names are recognized");

            File roms = new File(work, "roms");
            File packs = new File(work, "packs");
            File originalTitle = new File(roms, "0004000000001234");
            File packTitle = new File(packs, "0004000000001234");
            check(originalTitle.mkdirs() && packTitle.mkdirs(), "create separate ROM and pack roots");
            File originalRom = new File(originalTitle, "game.3ds");
            File packRom = new File(packTitle, "game.3ds");
            writeNcsd(originalRom, 0x0004_0000_0000_1234L);
            writeNcsd(packRom, 0x0004_0000_0000_1234L);
            check(originalRom.equals(GameLibraryScan.findRomForTitle(
                            roms, 0x0004_0000_0000_1234L, packRom)),
                    "rebuild can find the matching original in a separate ROM root");
            check(GameLibraryScan.findRomForTitle(packs, 0x0004_0000_0000_1234L, packRom) == null,
                    "matching lookup excludes the pack ROM itself");
        } finally {
            remove(work);
        }
        System.out.println("GameLibraryScanTest passed");
    }

    private static void write(File file, String value) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void writeNcsd(File file, long titleId) throws IOException {
        byte[] header = new byte[0x200];
        header[0x100] = 'N';
        header[0x101] = 'C';
        header[0x102] = 'S';
        header[0x103] = 'D';
        for (int i = 0; i < 8; i++) {
            header[0x108 + i] = (byte) (titleId >>> (i * 8));
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(header);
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
