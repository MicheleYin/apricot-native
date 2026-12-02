package com.micheleyin.apricotnative;

public final class HomeViewsTest {
    public static void main(String[] args) {
        check(HomeViews.fromKey("carousel") == HomeViews.CAROUSEL, "view key");
        check(HomeViews.fromKey("unknown") == HomeViews.GRID, "unknown view defaults to grid");
        check(HomeViews.next(HomeViews.COVERS) == HomeViews.GRID, "view cycle wraps");
        check(HomeViews.dock(390, 844, 390), "portrait phone uses dock");
        check(!HomeViews.dock(844, 390, 390), "landscape phone does not use dock");
        check(!HomeViews.dock(800, 1200, 800), "tablet does not use dock");
        check(HomeViews.columns(HomeViews.GRID, 700) == 4, "grid columns");
        check(HomeViews.columns(HomeViews.COVERS, 700) == 6, "covers columns");
        check(HomeViews.columns(HomeViews.COMPACT, 390) == 1, "compact phone column");
        System.out.println("HomeViewsTest OK");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
