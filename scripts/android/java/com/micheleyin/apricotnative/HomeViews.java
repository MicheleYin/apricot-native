package com.micheleyin.apricotnative;

/** Home view sizing and phone-dock rules, kept independent of Android views. */
final class HomeViews {
    static final int GRID = 0;
    static final int ROW = 1;
    static final int COMPACT = 2;
    static final int CAROUSEL = 3;
    static final int COVERS = 4;
    static final int COUNT = 5;

    static final String[] KEYS = {"grid", "row", "compact", "carousel", "covers"};
    static final String[] LABELS = {"Grid", "Row", "Compact", "Carousel", "Covers"};

    private HomeViews() {}

    static int clamp(int view) {
        return view < 0 || view >= COUNT ? GRID : view;
    }

    static int next(int view) {
        return (clamp(view) + 1) % COUNT;
    }

    static int fromKey(String key) {
        if (key != null) {
            for (int i = 0; i < KEYS.length; i++) {
                if (KEYS[i].equals(key)) return i;
            }
        }
        return GRID;
    }

    static String key(int view) {
        return KEYS[clamp(view)];
    }

    static String label(int view) {
        return LABELS[clamp(view)];
    }

    static boolean dock(int widthDp, int heightDp, int smallestWidthDp) {
        return smallestWidthDp < 600 && heightDp > widthDp;
    }

    static int columns(int view, int widthDp) {
        switch (clamp(view)) {
            case COVERS:
                return widthDp >= 700 ? 6 : widthDp >= 540 ? 5 : 4;
            case COMPACT:
                return widthDp >= 540 ? 2 : 1;
            case ROW:
            case CAROUSEL:
                return 1;
            default:
                return widthDp >= 700 ? 4 : widthDp >= 540 ? 3 : 2;
        }
    }
}
