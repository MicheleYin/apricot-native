package com.micheleyin.apricotnative;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

/** JDK-only checks for responsive PauseMenu subsection navigation. */
public final class PauseMenuSubsectionTest {
    public static void main(String[] args) throws IOException {
        String source = Files.readString(Paths.get(
                "scripts/android/java/com/micheleyin/apricotnative/PauseMenu.java"));
        String game = Files.readString(Paths.get(
                "scripts/android/java/com/micheleyin/apricotnative/Game.java"));
        check(!source.contains("neutralizeIcon("),
                "pause-menu rows preserve theme-aware icon colors");
        check(source.contains("static void onConfigurationChanged()")
                        && source.contains("configurationRebuild = showMenu;")
                        && source.contains("showWideDrawerPage(title, page);")
                        && source.contains("showNarrowDrawerPage(activity, title, page);"),
                "an open pause menu rebuilds in its new width mode");
        check(game.contains("PauseMenu.onConfigurationChanged();"),
                "Game forwards configuration changes to the pause menu");
        checkMenuOrder(source);
        check(source.contains("Math.min(widthDp, metricsWidthDp)"),
                "the pause sheet uses the available device width");
        check(source.contains("Math.min(metrics.widthPixels, PocketUi.dp(activity, panelWidthDp))"),
                "the sheet width stays within the display");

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
        check(subsection.contains("showNarrowDrawerPage(activity, title, page);"),
                "narrow mode presents the subsection in the same sheet");
        check(subsection.contains("onClose.run();"),
                "the Amiibo status views are cleared when the subsection closes");

        String wide = method(source, "private static void showWideDrawerPage(",
                "private static void showNarrowDrawerHome(");
        check(wide.contains("ScrollView scroll = new ScrollView(page.getContext());"),
                "the wide detail pane scrolls");
        check(!wide.contains("PocketUi.back("), "wide mode has no detail back button");

        String narrow = method(source, "private static void showNarrowDrawerPage(",
                "private static void clearPauseNavigation(");
        check(narrow.contains("PocketUi.back(activity, view -> showNarrowDrawerHome())"),
                "narrow detail pages have a back button");
        check(narrow.contains("narrowContent.removeAllViews();"),
                "narrow detail pages replace the menu in the same space");
        System.out.println("PauseMenuSubsectionTest passed");
    }

    private static void checkMenuOrder(String source) {
        String[] options = {
            "menuRow(activity, \"game\", \"Game options\"",
            "menuRow(activity, \"controller\", \"Controls\"",
            "menuRow(activity, \"game\", \"Amiibo\"",
            "menuRow(activity, \"saves\", \"Save\"",
            "menuRow(activity, \"build\", \"Mods\"",
            "menuRow(activity, \"game\", \"Cheats\"",
            "menuRow(activity, \"game\", \"Multiplayer\"",
            "menuRow(activity, \"display\", \"Display\""
        };
        int previous = -1;
        for (String option : options) {
            int current = source.indexOf(option, previous + 1);
            check(current > previous, "pause menu order includes " + option);
            previous = current;
        }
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
