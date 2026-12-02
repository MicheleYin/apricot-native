package com.micheleyin.apricotnative;

public final class HomeViewsTest {
    public static void main(String[] args) {
        check(HomeViews.fromKey("carousel") == HomeViews.CAROUSEL, "view key");
        check(HomeViews.fromKey("unknown") == HomeViews.GRID, "unknown view defaults to grid");
        check(HomeViews.next(HomeViews.COVERS) == HomeViews.GRID, "view cycle wraps");
        check(HomeViews.shelf(HomeViews.ROW) && HomeViews.shelf(HomeViews.CAROUSEL),
                "row and carousel use the cover shelf");
        check(!HomeViews.shelf(HomeViews.GRID), "grid does not use the cover shelf");
        check(HomeViews.dock(390, 844, 390), "portrait phone uses dock");
        check(!HomeViews.dock(844, 390, 390), "landscape phone does not use dock");
        check(!HomeViews.dock(800, 1200, 800), "tablet does not use dock");
        check(HomeViews.icon(HomeViews.CAROUSEL).equals("pi_display"),
                "carousel has its own view icon");
        check(HomeViews.bigCover(HomeViews.ROW, 350, 844, true, 54) == 270,
                "upright row cover size");
        check(HomeViews.bigCover(HomeViews.CAROUSEL, 804, 390, false, 88) == 154,
                "landscape carousel fits the available height");
        check(HomeViews.smallCover(HomeViews.CAROUSEL, 200) == 138,
                "carousel neighbor size");
        check(HomeViews.size(0, 200, 138) == 200
                        && HomeViews.size(1, 200, 138) == 138,
                "selected cover is large and neighbors are small");
        check(HomeViews.rowX(1, 200, 138, 12) == 212,
                "row places the next cover after the selected one");
        check(HomeViews.carouselX(1, 200, 138, 12) == 181,
                "carousel centers the selected cover");
        check(HomeViews.settle(1.6f, 0f, 4) == 2,
                "shelf settles at the nearest game");
        check(HomeViews.settle(2.8f, 20f, 3) == 2,
                "shelf does not scroll past its last game");
        check(HomeViews.columns(HomeViews.GRID, 700) == 4, "grid columns");
        check(HomeViews.columns(HomeViews.COVERS, 700) == 6, "covers columns");
        check(HomeViews.columns(HomeViews.COMPACT, 390) == 1, "compact phone column");
        System.out.println("HomeViewsTest OK");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
