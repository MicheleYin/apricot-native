package io.github.pocketnative;

/** JDK-only checks for launcher Back stack above the library. */
public final class LauncherNavTest {
    public static void main(String[] args) {
        check(LauncherNav.onLibrary(false, false, false, false),
                "library with nothing else is home");
        check(!LauncherNav.onLibrary(false, false, false, true),
                "Settings (device page) is above library");
        check(!LauncherNav.onLibrary(false, true, false, true),
                "game details are above library");
        check(!LauncherNav.onLibrary(true, false, false, true),
                "game settings page is above library");
        check(!LauncherNav.onLibrary(false, false, true, false),
                "Build page is above library");
        check(LauncherNav.hasOverlay(false, false, false, true),
                "Settings consumes Back");
        check(LauncherNav.hasOverlay(false, true, false, true),
                "game details consume Back");
        check(!LauncherNav.hasOverlay(false, false, false, false),
                "library does not consume Back as overlay");
        System.out.println("LauncherNavTest OK");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
