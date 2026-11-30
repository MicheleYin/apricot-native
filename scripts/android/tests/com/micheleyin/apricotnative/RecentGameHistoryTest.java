package com.micheleyin.apricotnative;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** JDK-only checks for recent shortcut ordering and the persisted record format. */
public final class RecentGameHistoryTest {
    public static void main(String[] args) {
        RecentGameHistory.Entry one = entry("game-1", "/games/1", "One");
        RecentGameHistory.Entry two = entry("game-2", "/games/2", "Two");
        RecentGameHistory.Entry three = entry("game-3", "/games/3", "Three");
        RecentGameHistory.Entry four = entry("game-4", "/games/4", "Four");
        List<RecentGameHistory.Entry> history = RecentGameHistory.record(
                Arrays.asList(one, two, three), four);
        check(ids(history).equals(Arrays.asList("game-4", "game-1", "game-2")),
                "new launch is first and history is capped at three");

        history = RecentGameHistory.record(history, entry("GAME-1", "/games/1", "One renamed"));
        check(ids(history).equals(Arrays.asList("GAME-1", "game-4", "game-2")),
                "relaunch moves an existing title to the front without duplicating it");
        check("One renamed".equals(history.get(0).name), "latest metadata replaces older metadata");

        String encoded = RecentGameHistory.encode(Arrays.asList(
                entry("title-\u2603", "/games/title\twith\nseparators", "A \u2603 title"),
                history.get(1), history.get(2)));
        List<RecentGameHistory.Entry> decoded = RecentGameHistory.decode(encoded);
        check(decoded.size() == 3, "encoded rows round-trip");
        check(decoded.get(0).path.equals("/games/title\twith\nseparators"),
                "field delimiters in paths survive encoding");
        check(decoded.get(0).name.equals("A \u2603 title"), "unicode labels survive encoding");

        String duplicate = RecentGameHistory.encode(Arrays.asList(one, two, three))
                + RecentGameHistory.encode(Collections.singletonList(entry("GAME-1", "/games/new", "New")));
        List<RecentGameHistory.Entry> deduplicated = RecentGameHistory.decode(duplicate);
        check(deduplicated.size() == 3 && "/games/1".equals(deduplicated.get(0).path),
                "duplicate stored IDs keep their newest row");
        check(RecentGameHistory.decode("bad\trow\n" + encoded).size() == 3,
                "malformed rows do not discard later valid entries");
        check("0001".equals(RecentGameHistory.shortcutId("0001")),
                "shortcut IDs stay compatible with existing title-folder IDs");
        check(RecentGameHistory.shortcutId(null) == null, "missing folder names cannot form IDs");
        System.out.println("RecentGameHistoryTest passed");
    }

    private static RecentGameHistory.Entry entry(String id, String path, String name) {
        return new RecentGameHistory.Entry(id, path, name);
    }

    private static List<String> ids(List<RecentGameHistory.Entry> entries) {
        java.util.ArrayList<String> ids = new java.util.ArrayList<>();
        for (RecentGameHistory.Entry entry : entries) {
            ids.add(entry.id);
        }
        return ids;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
