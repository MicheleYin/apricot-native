package com.micheleyin.apricotnative;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** JDK-only checks for settings scroll/focus row picking after a rebuild. */
public final class PlacePickTest {
    public static void main(String[] args) {
        List<String> words = Arrays.asList("Aspect ratio", "Resolution", "Smooth scaling",
                "Aspect ratio");
        check(PlacePick.nth(words, 0) == 0, "first Aspect is nth 0");
        check(PlacePick.nth(words, 3) == 1, "second Aspect is nth 1");
        check(PlacePick.nth(words, -1) == -1, "missing index");
        check(PlacePick.pick(words, "Resolution", 0, 1) == 1, "pick Resolution by word");
        check(PlacePick.pick(words, "Aspect ratio", 1, 3) == 3, "pick second Aspect by nth");
        check(PlacePick.pick(words, "Missing", 0, 2) == 2, "missing word falls back to index");
        check(PlacePick.pick(Collections.emptyList(), "x", 0, 0) == -1, "empty page");
        check(PlacePick.pick(words, "Aspect ratio", 5, 0) == 3,
                "too-high nth uses last matching word");
        System.out.println("PlacePickTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
