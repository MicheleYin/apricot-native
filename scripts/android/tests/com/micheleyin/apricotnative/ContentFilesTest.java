package com.micheleyin.apricotnative;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

public final class ContentFilesTest {
    public static void main(String[] args) throws Exception {
        File pack = Files.createTempDirectory("apricot-content").toFile();
        try {
            File mod = new File(ContentFiles.modsDir(pack), "translation");
            if (!new File(mod, "romfs").mkdirs()) throw new AssertionError("mod folder");
            File code = new File(ContentFiles.modsDir(pack), "sixty");
            if (!code.mkdirs()) throw new AssertionError("code mod folder");
            Files.write(new File(code, "code.ips").toPath(), "PATCHEOF".getBytes(StandardCharsets.US_ASCII));
            List<ContentFiles.Mod> mods = ContentFiles.mods(pack);
            check(mods.size() == 2, "both mods are listed");
            check(mods.get(0).name.equals("sixty") && mods.get(0).code, "code mod is marked");
            check(mods.get(1).name.equals("translation") && mods.get(1).on, "romfs mod starts on");
            check(ContentFiles.matchedByName(mods.get(1).folder, "0004000000030800"),
                    "a mod with no title ID folder is matched by name");
            ContentFiles.setModOn(mods.get(1), false);
            check(!ContentFiles.mods(pack).get(1).on, "off file turns a mod off");

            List<ContentFiles.Cheat> parsed = ContentFiles.parse(
                    "[Moon jump]\n*citra_enabled\n*hold B\n00100000 00000001\n\n[Off]\n00200000 00000002\n");
            check(parsed.size() == 2, "two cheats parse");
            check(parsed.get(0).on && parsed.get(0).codes.size() == 1, "enabled cheat keeps its code");
            check(ContentFiles.writesCode(parsed.get(0)), "a 001 write is a code cheat");
            check(!ContentFiles.writesCode(parsed.get(1)), "a 002 write stays a memory cheat");
            check(!parsed.get(1).on, "a cheat without the mark stays off");
            ContentFiles.save(pack, parsed);
            ContentFiles.setCheatOn(pack, 1, true);
            check(ContentFiles.cheats(pack).get(1).on, "toggle writes the cheat file");
            List<ContentFiles.Cheat> have = ContentFiles.cheats(pack);
            check(ContentFiles.merge(have, parsed) == 0, "merge skips names already there");

            File emptyBeside = new File(pack, "textures");
            if (!emptyBeside.mkdir()) throw new AssertionError("empty textures folder");
            File textures = ContentFiles.texturesDir(pack);
            check(textures.getPath().endsWith("data/textures") || textures.getPath().endsWith("data" + File.separator + "textures"),
                    "an empty textures folder does not hide the pack under data");
            check(!ContentFiles.texturePackPresent(pack), "empty pack has no textures");
            check(!ContentFiles.hasEntries(emptyBeside), "an empty folder has no entries");
            File dataTextures = new File(new File(pack, "data"), "textures");
            if (!dataTextures.mkdirs()) throw new AssertionError("data textures");
            Files.write(new File(dataTextures, "tex1_1x1_0_0.png").toPath(), new byte[] {1});
            check(ContentFiles.texturesDir(pack).equals(dataTextures), "data textures win over an empty beside folder");
            check(ContentFiles.texturePackPresent(pack), "one picture is enough to count as a pack");
            check(ContentFiles.hasEntries(dataTextures), "a folder with a picture has an entry");
            check(!ContentFiles.hasUnreadTextures(dataTextures), "PNG pictures are readable");
            Files.write(new File(dataTextures, "skip.dds").toPath(), new byte[] {1});
            check(ContentFiles.hasUnreadTextures(dataTextures), "DDS pictures are named as unread");
            Files.write(new File(emptyBeside, "tex1_2x2_0_0.png").toPath(), new byte[] {1});
            check(ContentFiles.texturesDir(pack).equals(emptyBeside), "a beside pack wins over data/textures");
            System.out.println("ContentFilesTest passed");
        } finally {
            delete(pack);
        }
    }

    private static void delete(File file) {
        File[] inside = file.listFiles();
        if (inside != null) for (File child : inside) delete(child);
        file.delete();
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
