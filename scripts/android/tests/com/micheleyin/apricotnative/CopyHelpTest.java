package com.micheleyin.apricotnative;

public final class CopyHelpTest {
    public static void main(String[] args) {
        String shortcuts = Copy.get("help.shortcuts");
        check(shortcuts.length() <= 300 && shortcuts.split("\n").length == 5,
                "shortcuts are concise and grouped by task");
        check(shortcuts.contains("C-stick mode") && shortcuts.contains("Touch mode")
                        && shortcuts.contains("Quit from pause"),
                "shortcuts retain the important controls");
        String ready = Copy.get("help.ready");
        check(ready.length() <= 200 && ready.contains("Free up space"),
                "readiness help stays concise and preserves the storage action");
        check(Copy.get("help.back").length() <= 100,
                "back help stays concise");
        check(Copy.get("help.save_report").contains("Choose where")
                        && Copy.get("help.share_report").contains("share sheet"),
                "report actions explain save location and sharing");
        System.out.println("CopyHelpTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
