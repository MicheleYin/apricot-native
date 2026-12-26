package com.micheleyin.apricotnative;

/** JDK-only checks that Builds Back returns to the page that opened it. */
public final class BuildsReturnTest {
    public static void main(String[] args) {
        BuildsReturn.Target build = BuildsReturn.fromGamePage(
                true, false, "0004000000123400", "build");
        check(build != null && build.buildPage && "0004000000123400".equals(build.gameId),
                "Build area returns to that Build page");

        BuildsReturn.Target overview = BuildsReturn.fromGamePage(
                false, true, "0004000000123400", null);
        check(overview != null && !overview.buildPage
                        && "0004000000123400".equals(overview.gameId),
                "game overview returns to that game page");

        check(BuildsReturn.fromGamePage(false, false, "0004000000123400", null) == null,
                "library entry returns to the library");
        check(BuildsReturn.fromGamePage(true, false, "0004000000123400", "files") == null,
                "another game area does not claim the Builds return");
        check(BuildsReturn.fromGamePage(true, false, null, "build") == null,
                "missing game id returns to the library");
        check(BuildsReturn.fromGamePage(true, false, "", "build") == null,
                "empty game id returns to the library");

        System.out.println("BuildsReturnTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
