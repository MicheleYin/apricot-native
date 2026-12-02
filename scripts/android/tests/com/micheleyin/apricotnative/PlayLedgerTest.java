package com.micheleyin.apricotnative;

import java.io.File;
import java.nio.file.Files;
import java.util.Map;

public final class PlayLedgerTest {
    public static void main(String[] args) throws Exception {
        File directory = Files.createTempDirectory("apricot-play-ledger").toFile();
        File file = new File(directory, "history.tsv");
        try {
            PlayLedger.record(file, "0100abc", 100, 60_000);
            PlayLedger.record(file, "0100ABC", 200, 30_000);
            Map<String, PlayLedger.Stats> stats = PlayLedger.read(file);
            PlayLedger.Stats added = PlayLedger.rememberAdded(stats, "0100abc", 150, 300);
            check(added.addedAt == 150, "first-seen time uses the original file time");
            check(PlayLedger.rememberAdded(stats, "0100ABC", 250, 400).addedAt == 150,
                    "first-seen time does not change on later scans");
            PlayLedger.write(file, stats);
            stats = PlayLedger.read(file);
            PlayLedger.Stats game = stats.get("0100ABC");
            check(game != null && game.lastPlayed == 200, "latest play time");
            check(game.playTime == 90_000, "play durations accumulate case-insensitively");
            check(game.addedAt == 150, "first-seen time persists");
            check("1 h 5 min".equals(PlayLedger.text(3_900_000)), "play time display");
            System.out.println("PlayLedgerTest OK");
        } finally {
            Files.deleteIfExists(file.toPath());
            Files.deleteIfExists(new File(file.getPath() + ".tmp").toPath());
            Files.deleteIfExists(directory.toPath());
        }
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
