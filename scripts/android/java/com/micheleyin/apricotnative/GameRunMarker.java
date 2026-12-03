package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

final class GameRunMarker {
    private GameRunMarker() {}

    static File file(File filesDir) {
        return new File(filesDir, "playing");
    }

    static boolean isActive(File filesDir) {
        return file(filesDir).isFile();
    }

    static boolean matches(File filesDir, File folder, boolean processPresent) {
        File marker = file(filesDir);
        if (!processPresent || !marker.isFile()) return false;
        try {
            String running = new String(Files.readAllBytes(marker.toPath()), StandardCharsets.UTF_8).trim();
            return folder.getCanonicalPath().equals(new File(running).getCanonicalPath());
        } catch (IOException error) {
            return marker.isFile();
        }
    }

    static void clear(File filesDir) throws IOException {
        File marker = file(filesDir);
        if (marker.exists() && !marker.delete()) {
            throw new IOException("could not remove the active-game marker");
        }
    }
}
