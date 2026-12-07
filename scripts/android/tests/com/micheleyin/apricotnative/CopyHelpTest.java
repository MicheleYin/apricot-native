package com.micheleyin.apricotnative;

public final class CopyHelpTest {
    public static void main(String[] args) {
        String shortcuts = Copy.get("help.shortcuts");
        check(shortcuts.length() <= 240 && shortcuts.contains("Back/Menu")
                        && shortcuts.contains("C-stick") && shortcuts.contains("Touch"),
                "shortcuts explain the controls concisely");
        check(shortcuts.contains("Select+Start")
                        && shortcuts.contains("Quit from pause"),
                "shortcuts retain the important controls");
        String ready = Copy.get("help.ready");
        check(ready.length() <= 190 && ready.contains("built packs")
                        && ready.contains("Free up space"),
                "readiness help explains builds concisely and preserves the storage action");
        check(Copy.get("help.back").contains("Back/B"),
                "back help remains available");
        check(Copy.get("help.save_report").contains("Choose where")
                        && Copy.get("help.share_report").contains("share sheet"),
                "report actions explain save location and sharing");
        System.out.println("CopyHelpTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
