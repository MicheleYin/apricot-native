package com.micheleyin.apricotnative;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

/** JDK-only check that the Amiibo pause-menu page uses the shared wide-drawer route. */
public final class PauseMenuSubsectionTest {
    public static void main(String[] args) throws IOException {
        String source = Files.readString(Paths.get(
                "scripts/android/java/com/micheleyin/apricotnative/PauseMenu.java"));
        String amiibo = method(source, "private static void showAmiiboOptions(",
                "private static void showUsedAmiiboRows(");
        check(amiibo.contains("showPauseSheet(activity, \"Amiibo\", page,"),
                "Amiibo uses the shared pause subsection");
        check(!amiibo.contains("PocketUi.sheet(activity, \"Amiibo\""),
                "Amiibo does not open a separate sheet");

        String subsection = method(source,
                "private static void showPauseSheet(Game activity, String title, LinearLayout page,",
                "private static void refreshPauseChild(");
        check(subsection.contains("showWideDrawerPage(title, page);"),
                "wide mode presents the subsection in the drawer");
        check(subsection.contains("onClose.run();"),
                "the Amiibo status views are cleared when the subsection closes");
        System.out.println("PauseMenuSubsectionTest passed");
    }

    private static String method(String source, String start, String end) {
        int from = source.indexOf(start);
        int to = source.indexOf(end, from);
        check(from >= 0 && to > from, "source method markers exist: " + start);
        return source.substring(from, to);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
