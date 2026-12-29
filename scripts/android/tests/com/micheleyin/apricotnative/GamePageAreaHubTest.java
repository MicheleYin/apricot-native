package com.micheleyin.apricotnative;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

/** JDK-only check for the responsive game-area card grid. */
public final class GamePageAreaHubTest {
    public static void main(String[] args) throws IOException {
        String source = Files.readString(Paths.get(
                "scripts/android/java/com/micheleyin/apricotnative/GamePage.java"));
        String hub = method(source, "private static View areaHub(",
                "private static View areaTile(");
        check(hub.contains("int cols = wide\n"
                        + "                ? HomeViews.columnsForWidth(availableWidth, 240,"
                        + " PocketUi.GAP, 3)\n"
                        + "                : 2;"),
                "narrow game settings use two columns while wide layout remains responsive");
        System.out.println("GamePageAreaHubTest passed");
    }

    private static String method(String source, String startMarker, String endMarker) {
        int start = source.indexOf(startMarker);
        int end = source.indexOf(endMarker, start);
        if (start < 0 || end < 0) throw new AssertionError("method not found: " + startMarker);
        return source.substring(start, end);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
