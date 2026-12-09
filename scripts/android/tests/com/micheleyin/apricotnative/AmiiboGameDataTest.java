package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/** JDK-only checks for per-game Amiibo data discovery and reset. */
public final class AmiiboGameDataTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        File work = Files.createTempDirectory("apricot-amiibo-game-data").toFile();
        try {
            File game = new File(work, "00040000000EE000");
            String key = "01000000034f0902-046a17ef366990";
            File amiibo = new File(new File(game, "data/amiibo"), key);
            write(new File(amiibo, "area-10110E00.bin"));
            write(new File(amiibo, "area-00000001.bin"));
            write(new File(amiibo, "notes.txt"));
            File otherAmiibo = new File(new File(game, "data/amiibo"),
                    "01000000034f0902-046a17ef36699f");
            write(new File(otherAmiibo, "area-00000002.bin"));
            File otherGame = new File(work, "other-game");
            File otherGameAmiibo = new File(new File(otherGame, "data/amiibo"), key);
            write(new File(otherGameAmiibo, "area-10110E00.bin"));
            write(new File(new File(game, "data/amiibo"), "not-an-amiibo/area-00000001.bin"));
            new File(new File(game, "data/amiibo"), "0000000000000000-00000000000000")
                    .mkdirs();

            List<AmiiboGameData.Saved> saved = AmiiboGameData.list(game);
            check(saved.size() == 2, "only valid Amiibo folders with area files are listed");
            check("01000000034f0902".equals(saved.get(0).id)
                            && "046a17ef366990".equals(saved.get(0).uid)
                            && saved.get(0).areaCount == 2,
                    "the list reports the identity and number of saved game areas");

            check(AmiiboGameData.reset(game, saved.get(0)) == 2,
                    "reset deletes all saved areas for this Amiibo");
            check(!new File(amiibo, "area-10110E00.bin").exists()
                            && new File(amiibo, "notes.txt").isFile(),
                    "reset preserves unrelated files in the Amiibo folder");
            check(AmiiboGameData.list(game).size() == 1
                            && new File(otherGameAmiibo, "area-10110E00.bin").isFile(),
                    "reset preserves other Amiibo entries and other game packs");

            expectFailure(() -> AmiiboGameData.reset(game,
                    new AmiiboGameData.Saved("../outside", "00000000000000", 1)),
                    "invalid identities cannot escape the game data folder");
            check(AmiiboGameData.list(new File(work, "empty-game")).isEmpty(),
                    "a game with no Amiibo data lists an empty set");
        } finally {
            remove(work);
        }
        System.out.println("AmiiboGameDataTest passed (" + checks + " checks)");
    }

    private static void write(File file) throws IOException {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not create fixture folder");
        }
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(1);
        }
    }

    private static void expectFailure(Throwing action, String description) throws Exception {
        try {
            action.run();
        } catch (IOException expected) {
            check(true, description);
            return;
        }
        throw new AssertionError(description);
    }

    private static void check(boolean result, String description) {
        checks++;
        if (!result) throw new AssertionError(description);
    }

    private static void remove(File file) throws IOException {
        if (!file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        if (!file.delete()) throw new IOException("could not clean test file " + file);
    }

    private interface Throwing {
        void run() throws Exception;
    }
}
