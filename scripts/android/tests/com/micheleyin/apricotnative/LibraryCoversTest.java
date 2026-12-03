package com.micheleyin.apricotnative;

/** JDK-only checks for Peanuts-style library cover sizing and focus tags. */
public final class LibraryCoversTest {
    public static void main(String[] args) {
        check(LibraryCovers.columns(800) == 4, "wide tablet uses 4 columns");
        check(LibraryCovers.columns(700) == 4, "700 dp uses 4 columns");
        check(LibraryCovers.columns(600) == 3, "600 dp uses 3 columns");
        check(LibraryCovers.columns(540) == 3, "540 dp uses 3 columns");
        check(LibraryCovers.columns(411) == 2, "phone uses 2 columns");

        int phoneCell = LibraryCovers.cellDp(411, 2);
        int tabletCell = LibraryCovers.cellDp(800, 4);
        int narrowGridCell = LibraryCovers.cellDp(411, 4, 12);
        int narrowCoversCell = LibraryCovers.cellDp(411, 4, 10);
        check(phoneCell >= 72, "phone cell is at least 72 dp");
        check(tabletCell >= 72, "tablet cell is at least 72 dp");
        check(narrowCoversCell > narrowGridCell,
                "Covers uses Peanuts' tighter 10 dp gaps to size narrow icons");
        check(LibraryCovers.artDp(phoneCell) == phoneCell - 8,
                "art is square cell minus 4 dp ring each side");
        check(LibraryCovers.artDp(tabletCell) == tabletCell - 8,
                "tablet art stays square with ring padding");

        // Gutters + gaps must fit: N cells and N-1 gaps inside width − sides.
        int width = 800;
        int cols = 4;
        int cell = LibraryCovers.cellDp(width, cols);
        int used = LibraryCovers.SIDE_DP * 2 + cell * cols
                + LibraryCovers.GAP_DP * (cols - 1);
        check(used <= width, "cells and gaps fit inside the page width");

        check(LibraryCovers.GAP_DP == 12, "gap matches PocketUi.GAP");
        check(LibraryCovers.SIDE_DP == 20, "side gutter matches PocketUi.SPACE_5");
        check(LibraryCovers.SIDE_NARROW_DP == 16, "narrow side matches PocketUi.SPACE_4");

        check(LibraryCovers.cardTag("0004000000123400").equals("game-card:0004000000123400"),
                "cover focus tag includes the title id");
        check(LibraryCovers.isCardTag("game-card:0004000000123400", "0004000000123400"),
                "focus restore matches the cover tag");
        check(!LibraryCovers.isCardTag("game-card:other", "0004000000123400"),
                "focus restore ignores other covers");
        check(!LibraryCovers.isCardTag(null, "0004000000123400"),
                "null tag is not a cover");

        System.out.println("LibraryCoversTest OK");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
