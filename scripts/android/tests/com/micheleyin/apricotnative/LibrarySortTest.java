package com.micheleyin.apricotnative;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class LibrarySortTest {
    private static final class Item {
        final String name;
        final long last, added, time;
        final boolean building, ready;

        Item(String name, long last, long added, long time, boolean building, boolean ready) {
            this.name = name;
            this.last = last;
            this.added = added;
            this.time = time;
            this.building = building;
            this.ready = ready;
        }
    }

    public static void main(String[] args) {
        Item alpha = new Item("Alpha", 10, 10, 30, false, true);
        Item beta = new Item("Beta", 20, 20, 10, false, false);
        Item gamma = new Item("Gamma", 30, 5, 5, false, true);
        Item building = new Item("Zeta", 0, 0, 0, true, false);
        List<Item> items = new ArrayList<>(Arrays.asList(alpha, beta, gamma, building));

        items.sort(order(LibrarySort.AZ));
        check(items.get(0) == building && items.get(1) == alpha && items.get(3) == beta,
                "building comes first, then ready, then build-needed");
        items.sort(order(LibrarySort.LAST));
        check(items.get(1) == gamma && items.get(2) == alpha, "last played within readiness groups");
        items.sort(order(LibrarySort.ADDED));
        check(items.get(1) == alpha && items.get(2) == gamma, "added within readiness groups");
        items.sort(order(LibrarySort.TIME));
        check(items.get(1) == alpha && items.get(2) == gamma, "play time within readiness groups");
        items.sort(order(LibrarySort.LAST, false));
        check(items.get(0) == gamma && items.get(1) == beta && items.get(3) == building,
                "disabling state grouping sorts every game by the selected order");
        check(LibrarySort.index("not-a-mode") == 0, "unknown sort defaults to last played");
        System.out.println("LibrarySortTest OK");
    }

    private static java.util.Comparator<Item> order(String mode) {
        return order(mode, true);
    }

    private static java.util.Comparator<Item> order(String mode, boolean grouped) {
        return LibrarySort.order(mode, item -> item.name, item -> item.last,
                item -> item.added, item -> item.time, item -> item.building, item -> item.ready,
                grouped);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
