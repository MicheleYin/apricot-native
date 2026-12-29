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
    private static final String[] ICONS = {
            "pi_library", "pi_screen_landscape", "pi_list", "pi_display", "pi_picture"
    };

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

    static String icon(int view) {
        return ICONS[clamp(view)];
    }

    static boolean shelf(int view) {
        return clamp(view) == ROW || clamp(view) == CAROUSEL;
    }

    static boolean locksShelfScroll(int view, boolean docked) {
        return shelf(view) && !docked;
    }

    static boolean locksShelfScrollAfterFitFailure(int view, boolean docked,
            int widthDp, int heightDp) {
        return widthDp >= heightDp && clamp(view) == CAROUSEL
                && locksShelfScroll(view, docked);
    }

    static boolean controllerKeyBar(int view) {
        return shelf(view);
    }

    static boolean dock(int widthDp, int heightDp, int smallestWidthDp) {
        return smallestWidthDp < 600 && heightDp > widthDp;
    }

    static boolean split(int view, boolean hasSecondDisplay, boolean docked,
            int widthDp, int heightDp) {
        return !hasSecondDisplay && !docked && !shelf(view)
                && widthDp >= 840 && heightDp >= 560;
    }

    static int splitGridWidth(int widthDp) {
        return Math.max(1, widthDp - 316);
    }

    static boolean zooms(int view) {
        int clamped = clamp(view);
        return clamped == GRID || clamped == COVERS;
    }

    static int bigCover(int view, int contentDp, int screenHeightDp, boolean upright,
            int belowDp) {
        if (upright) {
            return Math.round(contentDp * (clamp(view) == CAROUSEL ? 0.80f : 0.77f));
        }
        int byWidth = Math.round(contentDp * (clamp(view) == CAROUSEL ? 0.30f : 0.31f));
        return Math.max(96, Math.min(byWidth, screenHeightDp - 148 - belowDp));
    }

    static int smallCover(int view, int big) {
        return Math.round(big * (clamp(view) == CAROUSEL ? 0.69f : 0.67f));
    }

    static String played(long at, long now) {
        if (at <= 0) return "Not played";
        java.util.Calendar then = java.util.Calendar.getInstance();
        java.util.Calendar today = java.util.Calendar.getInstance();
        then.setTimeInMillis(at);
        today.setTimeInMillis(now);
        java.util.Calendar first = (java.util.Calendar) then.clone();
        java.util.Calendar second = (java.util.Calendar) today.clone();
        for (java.util.Calendar day : new java.util.Calendar[] {first, second}) {
            day.set(java.util.Calendar.HOUR_OF_DAY, 12);
            day.set(java.util.Calendar.MINUTE, 0);
            day.set(java.util.Calendar.SECOND, 0);
            day.set(java.util.Calendar.MILLISECOND, 0);
        }
        int days = (int) Math.round((second.getTimeInMillis() - first.getTimeInMillis())
                / 86_400_000d);
        if (days <= 0) return "Played today";
        if (days == 1) return "Played yesterday";
        if (days < 7) return "Played " + days + " days ago";
        return "Played on " + java.text.DateFormat.getDateInstance(
                java.text.DateFormat.MEDIUM).format(new java.util.Date(at));
    }

    static int fitShelfCover(int desiredDp, int viewportDp) {
        return viewportDp <= 0 ? desiredDp : Math.max(80, Math.min(desiredDp, viewportDp - 56));
    }

    static int shelfCoverSize(int view, int contentDp, int screenHeightDp, boolean upright,
            int belowDp, int viewportDp) {
        int desiredDp = Math.max(80,
                bigCover(view, contentDp, screenHeightDp, upright, belowDp));
        return fitShelfCover(desiredDp, viewportDp);
    }

    static float size(float distance, float big, float small) {
        float fraction = Math.min(1f, Math.abs(distance));
        return big + (small - big) * fraction;
    }

    static float rowX(float distance, float big, float small, float gap) {
        if (distance >= 1) return big + gap + (distance - 1) * (small + gap);
        if (distance >= 0) return distance * (big + gap);
        return distance * (small + gap);
    }

    static float carouselX(float distance, float big, float small, float gap) {
        float absolute = Math.abs(distance);
        float near = (big + small) / 2f + gap;
        return absolute <= 1 ? distance * near
                : Math.signum(distance) * (near + (absolute - 1) * (small + gap));
    }

    static int settle(float position, float velocity, int count) {
        if (count <= 0) return 0;
        int nearest = Math.round(position);
        int target = Math.round(position + velocity * 0.12f);
        if (target == nearest && Math.abs(velocity) > 1.2f) {
            target += velocity > 0 ? 1 : -1;
        }
        return Math.max(0, Math.min(count - 1, target));
    }

    static int columns(int view, int widthDp) {
        int contentWidth = LibraryCovers.contentWidthDp(widthDp);
        switch (clamp(view)) {
            case COVERS:
                return columnsForWidth(contentWidth, 130, 10, 6);
            case COMPACT:
                return columnsForWidth(contentWidth, 210, 12, 2);
            case ROW:
            case CAROUSEL:
                return 1;
            default:
                return columnsForWidth(contentWidth, 168, 12, 4);
        }
    }

    static int columnsForWidth(int availableWidthDp, int minimumCellWidthDp, int gapDp,
            int maximumColumns) {
        int cell = Math.max(1, minimumCellWidthDp);
        int gap = Math.max(0, gapDp);
        int fitting = (Math.max(0, availableWidthDp) + gap) / (cell + gap);
        return Math.max(1, Math.min(Math.max(1, maximumColumns), fitting));
    }

    static int columns(int view, int widthDp, int zoom) {
        int clamped = clamp(view);
        int base = columns(clamped, widthDp);
        if (!zooms(clamped)) return base;
        boolean covers = clamped == COVERS;
        int min = covers ? 3 : 2;
        int max = covers
                ? (widthDp >= 700 ? 10 : widthDp >= 540 ? 7 : 6)
                : (widthDp >= 700 ? 7 : widthDp >= 540 ? 5 : 4);
        return Math.max(min, Math.min(max, base + zoom));
    }

    static int zoomStep(int view, int widthDp, int zoom, int direction) {
        if (!zooms(view) || direction == 0) return zoom;
        int next = zoom + (direction > 0 ? 1 : -1);
        return columns(view, widthDp, next) == columns(view, widthDp, zoom) ? zoom : next;
    }
}
