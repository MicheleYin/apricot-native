package com.micheleyin.apricotnative;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

public final class HomeLibraryPolicyTest {
    public static void main(String[] args) {
        long now = 1_700_000_000_000L;
        long fourteenDays = 14L * 24 * 60 * 60 * 1000;
        check(HomeLibraryPolicy.isNew(now - 1, 0, now), "recent unplayed title is new");
        check(!HomeLibraryPolicy.isNew(now - fourteenDays, 0, now),
                "title at the 14-day boundary is not new");
        check(!HomeLibraryPolicy.isNew(now - 1, 1, now), "played title is not new");
        check(!HomeLibraryPolicy.isNew(0, 0, now), "unknown added date is not new");

        List<String> titles = Arrays.asList("Aardvark", "Apple", "Éclair", "Zelda", "3DS");
        Map<String, Integer> indexes = HomeLibraryPolicy.firstIndexes(titles);
        check(indexes.get("A") == 0 && indexes.get("E") == 2 && indexes.get("Z") == 3
                && indexes.get("#") == 4, "first indexes normalize accents and non-letters");
        check(HomeLibraryPolicy.jump(titles, 1, 1) == 2,
                "forward jump skips the current letter group");
        check(HomeLibraryPolicy.jump(titles, 2, -1) == 0,
                "reverse jump finds the previous letter group");
        check(HomeLibraryPolicy.jump(titles, 3, 1) == 4,
                "forward jump wraps after the last letter");
        System.out.println("HomeLibraryPolicyTest OK");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
