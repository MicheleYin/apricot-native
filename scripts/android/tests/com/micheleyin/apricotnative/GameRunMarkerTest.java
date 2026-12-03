package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class GameRunMarkerTest {
    public static void main(String[] args) throws Exception {
        File filesDir = Files.createTempDirectory("game-run-marker").toFile();
        File game = new File(filesDir, "game");
        File otherGame = new File(filesDir, "other-game");
        game.mkdir();
        otherGame.mkdir();

        check(!GameRunMarker.isActive(filesDir), "missing marker is inactive");
        check(!GameRunMarker.matches(filesDir, game, true), "missing marker does not mark a game running");
        try (FileOutputStream output = new FileOutputStream(GameRunMarker.file(filesDir))) {
            output.write(game.getCanonicalPath().getBytes(StandardCharsets.UTF_8));
        }
        check(GameRunMarker.isActive(filesDir), "marker identifies an active game");
        check(GameRunMarker.matches(filesDir, game, true), "marker matches the active game");
        check(!GameRunMarker.matches(filesDir, otherGame, true), "marker does not match another game");
        check(!GameRunMarker.matches(filesDir, game, false), "marker without a process is inactive");

        GameRunMarker.clear(filesDir);
        check(!GameRunMarker.isActive(filesDir), "clearing marker makes game inactive");
        check(!GameRunMarker.matches(filesDir, game, true), "cleared marker is not a running game");

        Files.delete(game.toPath());
        Files.delete(otherGame.toPath());
        Files.delete(filesDir.toPath());
        System.out.println("GameRunMarkerTest passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
