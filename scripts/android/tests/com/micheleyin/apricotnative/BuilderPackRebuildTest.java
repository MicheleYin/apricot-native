package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Pack rebuild vs originals decode/copy layout. */
public final class BuilderPackRebuildTest {
    public static void main(String[] args) throws Exception {
        File work = Files.createTempDirectory("apricot-pack-rebuild").toFile();
        try {
            File packs = new File(work, "packs");
            File originals = new File(work, "originals");
            File packGame = new File(packs, "0004000001111111");
            File originalGame = new File(originals, "0004000002222222");
            check(packGame.mkdirs() && originalGame.mkdirs(), "create title folders");
            File packRom = new File(packGame, "game.3ds");
            File originalRom = new File(originalGame, "game.3ds");
            write(packRom, "pack");
            write(originalRom, "original");

            check(GameLibraryScan.isPackRebuild(packRom, packs),
                    "packs/<id>/game.3ds is an in-place rebuild");
            check(!GameLibraryScan.isPackRebuild(originalRom, packs),
                    "originals/<id>/game.3ds is a first build into packs");
            check(!GameLibraryScan.isPackRebuild(new File(originals, "Mario.3ds"), packs),
                    "loose dumps are not pack rebuilds");
            check(!GameLibraryScan.isPackRebuild(packRom, null), "null packs root is never a rebuild");
        } finally {
            remove(work);
        }
        System.out.println("BuilderPackRebuildTest passed");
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
