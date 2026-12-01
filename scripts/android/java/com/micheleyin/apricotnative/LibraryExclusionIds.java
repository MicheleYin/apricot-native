package com.micheleyin.apricotnative;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Pure set helpers for {@link LibraryExclusion} (JDK-testable). */
final class LibraryExclusionIds {
    private LibraryExclusionIds() {}

    static Set<String> normalize(Set<String> raw) {
        if (raw == null || raw.isEmpty()) return Collections.emptySet();
        Set<String> out = new HashSet<>();
        for (String id : raw) {
            if (id != null && !id.isEmpty()) {
                out.add(id.toUpperCase(Locale.ROOT));
            }
        }
        return out;
    }

    /** Sorted uppercase title IDs for Settings › Library › Show hidden games. */
    static List<String> sorted(Set<String> raw) {
        List<String> out = new ArrayList<>(normalize(raw));
        Collections.sort(out);
        return out;
    }

    static String summary(int count) {
        if (count <= 0) return "No games are hidden from the list.";
        return count + " game" + (count == 1 ? " is" : "s are")
                + " hidden (Remove from list). Open Show hidden games to list them again.";
    }

    static Set<String> withHidden(Set<String> current, String id) {
        if (id == null || id.isEmpty()) {
            return current == null ? Collections.emptySet() : normalize(current);
        }
        Set<String> next = new HashSet<>(normalize(current));
        next.add(id.toUpperCase(Locale.ROOT));
        return next;
    }

    static Set<String> withoutHidden(Set<String> current, String id) {
        if (id == null || id.isEmpty()) {
            return current == null ? Collections.emptySet() : normalize(current);
        }
        Set<String> next = new HashSet<>(normalize(current));
        next.remove(id.toUpperCase(Locale.ROOT));
        return next;
    }
}
