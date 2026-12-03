package com.micheleyin.apricotnative;

import java.util.List;
import java.util.Set;

/** Pure queue-position rules shared by Builder and the Builds surface. */
final class BuildQueuePolicy {
    private BuildQueuePolicy() {}

    static boolean canRemove(List<String> keys, String key, int activeIndex,
            Set<String> removed) {
        if (keys == null || key == null || removed == null || removed.contains(key)) return false;
        int index = keys.indexOf(key);
        return index > Math.max(0, activeIndex);
    }

    static int position(List<String> keys, Set<String> removed, int index) {
        if (keys == null || removed == null || index < 0 || index >= keys.size()) return 0;
        int position = 0;
        for (int i = 0; i <= index; i++) {
            if (!removed.contains(keys.get(i))) position++;
        }
        return position;
    }

    static int remaining(List<String> keys, Set<String> removed) {
        if (keys == null) return 0;
        return Math.max(0, keys.size() - (removed == null ? 0 : removed.size()));
    }

    static int remainingFrom(List<String> keys, Set<String> removed, int start) {
        if (keys == null) return 0;
        int remaining = 0;
        for (int i = Math.max(0, start); i < keys.size(); i++) {
            if (removed == null || !removed.contains(keys.get(i))) remaining++;
        }
        return remaining;
    }

    static int next(List<String> keys, Set<String> removed, int start) {
        if (keys == null) return 0;
        for (int i = Math.max(0, start); i < keys.size(); i++) {
            if (removed == null || !removed.contains(keys.get(i))) return i;
        }
        return keys.size();
    }

    static boolean pageTargetChanged(boolean structureChanged, String pageGameId,
            List<String> changedKeys) {
        if (!structureChanged || pageGameId == null || changedKeys == null) return false;
        for (String key : changedKeys) {
            if (key != null && pageGameId.equalsIgnoreCase(key)) return true;
        }
        return false;
    }
}
