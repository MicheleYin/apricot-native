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
        check(BuildQueuePolicy.pageTargetChanged(true, "TWO",
                        Arrays.asList("one", "two")),
                "rebuild a page when its game completed");
        check(!BuildQueuePolicy.pageTargetChanged(true, "other",
                        Arrays.asList("one", "two")),
                "do not rebuild an unrelated game page");
        check(!BuildQueuePolicy.pageTargetChanged(false, "two",
                        Arrays.asList("two")),
                "live ticks update the page in place rather than rebuilding it");

        List<String> order = new java.util.ArrayList<>(
                Arrays.asList("active", "one", "two", "three"));
        Set<String> waiting = new HashSet<>();
        check(BuildQueuePolicy.buildNext(order, "three", 0, waiting)
                        && order.equals(Arrays.asList("active", "three", "one", "two")),
                "build next moves a waiting game directly behind the active build");
        check(BuildQueuePolicy.move(order, "one", 0, waiting, 1)
                        && order.equals(Arrays.asList("active", "three", "two", "one")),
                "move down swaps a waiting game with the next waiting game");
        check(BuildQueuePolicy.move(order, "two", 0, waiting, -1)
                        && order.equals(Arrays.asList("active", "two", "three", "one")),
                "move up swaps a waiting game with the previous waiting game");
        check(!BuildQueuePolicy.move(order, "active", 0, waiting, 1),
                "the active build cannot be reordered");
        check(!BuildQueuePolicy.buildNext(order, "two", 0, waiting),
                "build next is a no-op when the game is already next");
        System.out.println("BuildQueuePolicyTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
