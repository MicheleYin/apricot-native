package com.micheleyin.apricotnative;

import java.util.Collections;
import java.util.HashSet;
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
