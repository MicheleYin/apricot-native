package com.micheleyin.apricotnative;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

/** JDK-only source checks for controller mapping layout. */
public final class ControllerMappingPanelTest {
    public static void main(String[] args) throws IOException {
        String panel = Files.readString(Paths.get(
                "scripts/android/java/com/micheleyin/apricotnative/ControllerMappingPanel.java"));
        String buttonMap = Files.readString(Paths.get(
                "scripts/android/java/com/micheleyin/apricotnative/ButtonMapUi.java"));
        String diagnostics = Files.readString(Paths.get(
                "scripts/android/java/com/micheleyin/apricotnative/ControllerDiagnosticsActivity.java"));
        check(!panel.contains("ControllerPadView"), "mapping has no controller preview");
        check(!panel.contains("Left side") && !panel.contains("Right side"),
                "mapping groups are not split by controller side");
        check(panel.contains("new TypeGroup(\"Face buttons\"")
                        && panel.contains("new TypeGroup(\"Shoulder buttons\"")
                        && panel.contains("new TypeGroup(\"D-pad\"")
                        && panel.contains("new TypeGroup(\"System buttons\""),
                "mapping rows are grouped by control type");
        check(panel.contains("HomeViews.columnsForWidth(availableWidth, 240, PocketUi.GAP, 4)"),
                "mapping group columns adapt to available width");
        check(panel.contains("int availableWidth = dialogContentWidthDp(activity);")
                        && panel.contains("dialogWidthDp - PocketUi.SPACE_5 * 2")
                        && panel.contains("int width = dialogWidthPx(activity);"),
                "mapping columns use the actual dialog content width");
        check(panel.contains("scroll.setFillViewport(false);")
                        && panel.contains("params.bottomMargin = 0;")
                        && panel.contains("ViewGroup.LayoutParams.WRAP_CONTENT);")
                        && !panel.contains("int listHeight"),
                "mapping dialog wraps its content without a forced blank bottom area");
        check(!buttonMap.contains("previewName(") && !buttonMap.contains(".highlight("),
                "button capture no longer drives a controller preview");
        check(!diagnostics.contains("buttonMappingPanel.highlight(")
                        && !diagnostics.contains("The preview highlights the pressed button."),
                "diagnostics mapping no longer shows a controller preview");
        System.out.println("ControllerMappingPanelTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
