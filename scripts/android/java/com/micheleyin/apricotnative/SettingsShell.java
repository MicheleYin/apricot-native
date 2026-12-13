package com.micheleyin.apricotnative;

/**
 * Peanuts Settings layout mode from screen size. Pure Java so JDK tests can
 * check thresholds without the Android SDK.
 */
final class SettingsShell {
    static final int WIDE_DP = UiKit.SETTINGS_WIDE_DP;
    static final int SIDEBAR_DP = UiKit.SETTINGS_SIDEBAR_DP;

    enum Mode {
        /** Tablet: section tiles, then a section page; Back returns to tiles. */
        HUB,
        /** Wide phone: left sidebar + right detail. */
        SIDEBAR,
        /** Narrow phone: one section page + drawer of sections. */
        PAGE,
        /** Non-device settings: caller chooses its own section presentation. */
        NONE
    }

    private SettingsShell() {}

    static Mode mode(boolean deviceShell, int smallestWidthDp, int widthDp) {
        if (!deviceShell) return Mode.NONE;
        if (smallestWidthDp >= WIDE_DP) return Mode.HUB;
        if (widthDp >= WIDE_DP) return Mode.SIDEBAR;
        return Mode.PAGE;
    }
}
