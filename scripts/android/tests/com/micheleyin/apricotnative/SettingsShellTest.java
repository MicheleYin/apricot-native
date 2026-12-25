package com.micheleyin.apricotnative;

/** JDK-only checks for Peanuts-style Settings layout mode selection. */
public final class SettingsShellTest {
    public static void main(String[] args) {
        check(SettingsShell.mode(false, 800, 1280) == SettingsShell.Mode.NONE,
                "per-game settings do not use the device shell");
        check(SettingsShell.mode(true, 600, 600) == SettingsShell.Mode.HUB,
                "tablet smallestWidth 600 uses hub tiles");
        check(SettingsShell.mode(true, 800, 1280) == SettingsShell.Mode.HUB,
                "tablet uses hub even when width is large");
        check(SettingsShell.mode(true, 400, 800) == SettingsShell.Mode.SIDEBAR,
                "wide phone uses sidebar + detail");
        check(SettingsShell.mode(true, 400, 600) == SettingsShell.Mode.SIDEBAR,
                "width 600 without tablet smallestWidth uses sidebar");
        check(SettingsShell.mode(true, 360, 411) == SettingsShell.Mode.PAGE,
                "narrow phone uses overview cards + Back section pages");
        check(SettingsShell.WIDE_DP == 600, "wide threshold matches Peanuts");
        check(SettingsShell.SIDEBAR_DP == 196, "sidebar width matches Peanuts");
        System.out.println("SettingsShellTest OK");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
