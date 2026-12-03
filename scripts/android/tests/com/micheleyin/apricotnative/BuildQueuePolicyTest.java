package com.micheleyin.apricotnative;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class BuildQueuePolicyTest {
    public static void main(String[] args) {
        List<String> keys = Arrays.asList("active", "one", "two", "three");
        Set<String> removed = new HashSet<>();
        check(!BuildQueuePolicy.canRemove(keys, "active", 0, removed),
                "active build cannot be removed");
        check(BuildQueuePolicy.canRemove(keys, "two", 0, removed),
                "waiting build can be removed");
        removed.add("one");
        check(!BuildQueuePolicy.canRemove(keys, "one", 0, removed),
                "removed build cannot be removed twice");
        check(BuildQueuePolicy.position(keys, removed, 2) == 2,
                "position excludes removed queue entries");
        check(BuildQueuePolicy.remaining(keys, removed) == 3,
                "remaining count excludes removed queue entries");
        check(BuildQueuePolicy.remainingFrom(keys, removed, 2) == 2,
                "remaining count excludes completed and removed queue entries");
        check(BuildQueuePolicy.remainingFrom(keys, removed, keys.size()) == 0,
                "remaining count is zero after the final target");
        check(BuildQueuePolicy.next(keys, removed, 1) == 2,
                "next index skips removed entries");
        System.out.println("BuildQueuePolicyTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
