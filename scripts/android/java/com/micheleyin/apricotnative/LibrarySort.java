package com.micheleyin.apricotnative;

import java.util.Comparator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/** Sort modes for Home, optionally grouped by build state. */
final class LibrarySort {
    static final String LAST = "last";
    static final String AZ = "az";
    static final String ADDED = "added";
    static final String TIME = "time";
    static final String[] MODES = {LAST, AZ, ADDED, TIME};
    static final String[] LABELS = {"Last played", "Name A-Z", "Recently added", "Play time"};

    private LibrarySort() {}

    static int index(String mode) {
        if (mode != null) {
            for (int i = 0; i < MODES.length; i++) {
                if (MODES[i].equals(mode)) return i;
            }
        }
        return 0;
    }

    static String label(String mode) {
        return LABELS[index(mode)];
    }

    static <T> Comparator<T> order(String mode, Function<T, String> name,
            ToLongFunction<T> lastPlayed, ToLongFunction<T> added,
            ToLongFunction<T> playTime, Predicate<T> building, Predicate<T> ready) {
        return order(mode, name, lastPlayed, added, playTime, building, ready, true);
    }

    static <T> Comparator<T> order(String mode, Function<T, String> name,
            ToLongFunction<T> lastPlayed, ToLongFunction<T> added,
            ToLongFunction<T> playTime, Predicate<T> building, Predicate<T> ready,
            boolean groupByState) {
        Comparator<T> az = Comparator.comparing(name,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
        Comparator<T> selected;
        switch (MODES[index(mode)]) {
            case AZ:
                selected = az;
                break;
            case ADDED:
                selected = Comparator.comparingLong(added).reversed().thenComparing(az);
                break;
            case TIME:
                selected = Comparator.comparingLong(playTime).reversed().thenComparing(az);
                break;
            default:
                selected = Comparator.comparingLong(lastPlayed).reversed().thenComparing(az);
                break;
        }
        Comparator<T> stateOrder = Comparator.comparingInt(item -> {
            if (building.test(item)) return 0;
            return ready.test(item) ? 1 : 2;
        });
        return groupByState ? stateOrder.thenComparing(selected) : selected;
    }
}
