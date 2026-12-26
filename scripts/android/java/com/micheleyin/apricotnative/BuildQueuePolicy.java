package com.micheleyin.apricotnative;

import java.util.ArrayList;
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

    /** First waiting slot: the entry just after the active build. */
    static boolean buildNext(List<String> keys, String key, int activeIndex,
            Set<String> removed) {
        return moveTo(keys, key, activeIndex, removed, firstWaiting(keys, activeIndex, removed));
    }

    /**
     * Move a waiting key by {@code delta} among the games still waiting.
     * {@code -1} is up, {@code +1} is down.
     */
    static boolean move(List<String> keys, String key, int activeIndex,
            Set<String> removed, int delta) {
        if (delta == 0) return false;
        int from = waitingPlace(keys, key, activeIndex, removed);
        if (from < 0) return false;
        return moveTo(keys, key, activeIndex, removed, from + delta);
    }

    static int waitingPlace(List<String> keys, String key, int activeIndex,
            Set<String> removed) {
        if (!canRemove(keys, key, activeIndex, removed)) return -1;
        int place = 0;
        for (int i = Math.max(0, activeIndex) + 1; i < keys.size(); i++) {
            String id = keys.get(i);
            if (removed != null && removed.contains(id)) continue;
            if (key.equals(id)) return place;
            place++;
        }
        return -1;
    }

    private static int firstWaiting(List<String> keys, int activeIndex, Set<String> removed) {
        if (keys == null) return -1;
        for (int i = Math.max(0, activeIndex) + 1; i < keys.size(); i++) {
            if (removed == null || !removed.contains(keys.get(i))) return 0;
        }
        return -1;
    }

    private static boolean moveTo(List<String> keys, String key, int activeIndex,
            Set<String> removed, int targetPlace) {
        int fromPlace = waitingPlace(keys, key, activeIndex, removed);
        if (fromPlace < 0 || targetPlace < 0 || targetPlace == fromPlace) return false;
        List<Integer> slots = new ArrayList<>();
        List<String> waiting = new ArrayList<>();
        for (int i = Math.max(0, activeIndex) + 1; i < keys.size(); i++) {
            if (removed == null || !removed.contains(keys.get(i))) {
                slots.add(i);
                waiting.add(keys.get(i));
            }
        }
        if (targetPlace >= waiting.size()) return false;
        String moving = waiting.remove(fromPlace);
        waiting.add(targetPlace, moving);
        for (int i = 0; i < slots.size(); i++) {
            keys.set(slots.get(i), waiting.get(i));
        }
        return true;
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
