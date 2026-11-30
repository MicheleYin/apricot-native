package com.micheleyin.apricotnative;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure-Java ordering and persistence format for the launcher's recent-game shortcuts. */
final class RecentGameHistory {
    static final int LIMIT = 3;

    private RecentGameHistory() {}

    static final class Entry {
        final String id;
        final String path;
        final String name;

        Entry(String id, String path, String name) {
            this.id = id;
            this.path = path;
            this.name = name == null ? "" : name;
        }
    }

    static String shortcutId(String folderName) {
        return folderName == null || folderName.isEmpty() ? null : folderName;
    }

    static List<Entry> record(List<Entry> current, Entry latest) {
        List<Entry> result = new ArrayList<>();
        if (valid(latest)) {
            result.add(latest);
        }
        if (current != null) {
            for (Entry entry : current) {
                if (!valid(entry) || (valid(latest) && entry.id.equalsIgnoreCase(latest.id))) {
                    continue;
                }
                result.add(entry);
                if (result.size() == LIMIT) {
                    break;
                }
            }
        }
        return result;
    }

    static String encode(List<Entry> entries) {
        StringBuilder out = new StringBuilder();
        if (entries == null) {
            return "";
        }
        int count = 0;
        for (Entry entry : entries) {
            if (!valid(entry)) {
                continue;
            }
            if (count++ == LIMIT) {
                break;
            }
            out.append(field(entry.id)).append('\t')
                    .append(field(entry.path)).append('\t')
                    .append(field(entry.name)).append('\n');
        }
        return out.toString();
    }

    static List<Entry> decode(String contents) {
        List<Entry> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (contents == null || contents.isEmpty()) {
            return result;
        }
        for (String line : contents.split("\\r?\\n")) {
            if (result.size() == LIMIT) {
                break;
            }
            String[] fields = line.split("\t", -1);
            if (fields.length != 3) {
                continue;
            }
            try {
                Entry entry = new Entry(unfield(fields[0]), unfield(fields[1]), unfield(fields[2]));
                if (valid(entry) && seen.add(entry.id.toLowerCase(java.util.Locale.ROOT))) {
                    result.add(entry);
                }
            } catch (IllegalArgumentException ignored) {
                // Skip a malformed persisted row without discarding the other recent titles.
            }
        }
        return result;
    }

    private static boolean valid(Entry entry) {
        return entry != null && notEmpty(entry.id) && notEmpty(entry.path);
    }

    private static boolean notEmpty(String value) {
        return value != null && !value.isEmpty();
    }

    private static String field(String value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String unfield(String value) {
        return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
    }
}
