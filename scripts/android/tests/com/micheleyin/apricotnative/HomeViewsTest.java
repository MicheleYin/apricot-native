package com.micheleyin.apricotnative;

public final class HomeViewsTest {
    public static void main(String[] args) {
        check(HomeViews.fromKey("carousel") == HomeViews.CAROUSEL, "view key");
        check(HomeViews.fromKey("unknown") == HomeViews.GRID, "unknown view defaults to grid");
        check(HomeViews.next(HomeViews.COVERS) == HomeViews.GRID, "view cycle wraps");
        check(HomeViews.shelf(HomeViews.ROW) && HomeViews.shelf(HomeViews.CAROUSEL),
                "row and carousel use the cover shelf");
        check(!HomeViews.shelf(HomeViews.GRID), "grid does not use the cover shelf");
        check(HomeViews.locksShelfScroll(HomeViews.ROW, false)
                        && HomeViews.locksShelfScroll(HomeViews.CAROUSEL, false),
                "non-docked shelves lock vertical scrolling");
        check(!HomeViews.locksShelfScroll(HomeViews.ROW, true)
                        && !HomeViews.locksShelfScroll(HomeViews.GRID, false),
                "docked shelves and grids can scroll");
        check(HomeViews.locksShelfScrollAfterFitFailure(
                        HomeViews.CAROUSEL, false, 844, 390),
                "wide carousel stays vertically locked when its shelf cannot fit");
        check(!HomeViews.locksShelfScrollAfterFitFailure(
                        HomeViews.CAROUSEL, false, 390, 844),
                "upright carousel can use vertical scrolling after a fit failure");
        check(!HomeViews.locksShelfScrollAfterFitFailure(
                        HomeViews.ROW, false, 844, 390)
                        && !HomeViews.locksShelfScrollAfterFitFailure(
                        HomeViews.CAROUSEL, true, 844, 390),
                "fit-failure scrolling remains available outside wide unfolded carousel mode");
        check(HomeViews.controllerKeyBar(HomeViews.ROW)
                        && HomeViews.controllerKeyBar(HomeViews.CAROUSEL),
                "controller hints show in row and carousel");
        check(!HomeViews.controllerKeyBar(HomeViews.GRID)
                        && !HomeViews.controllerKeyBar(HomeViews.COMPACT)
                        && !HomeViews.controllerKeyBar(HomeViews.COVERS),
                "controller hints are hidden in other views");
        check(HomeViews.dock(390, 844, 390), "portrait phone uses dock");
        check(!HomeViews.dock(844, 390, 390), "landscape phone does not use dock");
        check(!HomeViews.dock(800, 1200, 800), "tablet does not use dock");
        check(HomeViews.split(HomeViews.GRID, false, false, 900, 600),
                "wide single-screen home splits");
        check(!HomeViews.split(HomeViews.GRID, true, false, 900, 600),
                "second display disables split");
        check(!HomeViews.split(HomeViews.CAROUSEL, false, false, 900, 600),
                "cover shelves do not split");
        check(!HomeViews.split(HomeViews.GRID, false, true, 900, 600),
                "docked home does not split");
        check(!HomeViews.split(HomeViews.GRID, false, false, 839, 600),
                "split requires the wide-screen threshold");
        check(!HomeViews.split(HomeViews.GRID, false, false, 900, 559),
                "split requires enough vertical room");
        check(HomeViews.icon(HomeViews.CAROUSEL).equals("pi_display"),
                "carousel has its own view icon");
        check(HomeViews.bigCover(HomeViews.ROW, 350, 844, true, 54) == 270,
                "upright row cover size");
        check(HomeViews.shelfCoverSize(HomeViews.ROW, 350, 844, true, 54, 600) == 270,
                "portrait row keeps its width-based cover size");
        check(HomeViews.shelfCoverSize(HomeViews.CAROUSEL, 350, 844, true, 88, 600) == 280,
                "portrait carousel keeps its width-based cover size");
        check(HomeViews.shelfCoverSize(HomeViews.CAROUSEL, 350, 844, true, 88, 260) == 204,
                "short viewport still fits the carousel cover");
        check(HomeViews.bigCover(HomeViews.CAROUSEL, 804, 390, false, 88) == 154,
                "landscape carousel fits the available height");
        check(HomeViews.bigCover(HomeViews.CAROUSEL, 400, 900, false, 88) == 120,
                "landscape carousel matches Peanuts width fit");
        check(HomeViews.fitShelfCover(220, 260) == 204,
                "shelf cover leaves room for its title and status");
        check(HomeViews.fitShelfCover(220, 0) == 220,
                "shelf cover keeps its width-based size before layout");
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
        check(HomeViews.columns(HomeViews.GRID, 700) == 3, "grid columns fit tile width");
        check(HomeViews.columns(HomeViews.COVERS, 700) == 4, "cover columns fit tile width");
        check(HomeViews.columns(HomeViews.GRID, 320) == 1,
                "narrow screens use one grid column");
        check(HomeViews.columnsForWidth(320, 220, 12, 4) == 1,
                "responsive columns never force a second narrow column");
        check(HomeViews.columnsForWidth(900, 220, 12, 3) == 3,
                "responsive columns respect their maximum");
        check(HomeViews.columns(HomeViews.COMPACT, 390) == 1, "compact phone column");
        check(HomeViews.columns(HomeViews.COMPACT, 540) == 2,
                "compact uses two columns on wider screens");
        check(HomeViews.columns(HomeViews.GRID, 700, 1) == 4,
                "grid zoom adds a column");
        check(HomeViews.columns(HomeViews.COVERS, 700, -1) == 3,
                "covers zoom removes a column");
        check(HomeViews.columns(HomeViews.COVERS, 700, 20) == 10,
                "covers zoom is capped");
        check(HomeViews.columns(HomeViews.COVERS, 700, -20) == 3,
                "covers zoom keeps its minimum");
        check(HomeViews.zoomStep(HomeViews.GRID, 700, 4, 1) == 4,
                "grid zoom stops at its maximum");
        check(HomeViews.zoomStep(HomeViews.ROW, 700, 0, 1) == 0,
                "row does not zoom");
        check(HomeViews.splitGridWidth(900) == 584, "split pane reserves its width");
        System.out.println("HomeViewsTest OK");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
