package com.micheleyin.apricotnative;

/**
 * Peanuts-style library cover sizing: square art in a weighted cell, with
 * room for a 4 dp focus ring on each side. Constants match {@link PocketUi}
 * gutters so this class stays JDK-testable without android.jar.
 */
final class LibraryCovers {
    /** {@link PocketUi#GAP} */
    static final int GAP_DP = 12;
    /** {@link PocketUi#SPACE_4} page side on narrow screens */
    static final int SIDE_NARROW_DP = 16;
    /** {@link PocketUi#SPACE_5} page side otherwise */
    static final int SIDE_DP = 20;

    private LibraryCovers() {
    }

    /** Columns match peanuts Home: 4 / 3 / 2 by width. */
    static int columns(int widthDp) {
        if (widthDp >= 700) return 4;
        if (widthDp >= 540) return 3;
        return 2;
    }

    /**
     * Cell width in dp for a page with Banana gutters and gaps between cells.
     */
    static int cellDp(int widthDp, int columns) {
        return cellDp(widthDp, columns, GAP_DP);
    }

    static int cellDp(int widthDp, int columns, int gapDp) {
        int cols = Math.max(1, columns);
        int gaps = Math.max(0, gapDp) * (cols - 1);
        return Math.max(72, (contentWidthDp(widthDp) - gaps) / cols);
    }

    static int contentWidthDp(int widthDp) {
        int side = widthDp < 360 ? SIDE_NARROW_DP : SIDE_DP;
        return Math.max(1, Math.min(widthDp, 900) - side * 2);
    }

    /** Square art size: cell less 4 dp padding on each side for the focus ring. */
    static int artDp(int cellDp) {
        return Math.max(48, cellDp - 8);
    }

    static String cardTag(String gameId) {
        return "game-card:" + gameId;
    }

    static boolean isCardTag(Object tag, String gameId) {
        return tag instanceof String && tag.equals(cardTag(gameId));
    }
}
