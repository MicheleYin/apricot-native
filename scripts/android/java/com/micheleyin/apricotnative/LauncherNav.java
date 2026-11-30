package com.micheleyin.apricotnative;

/**
 * Pure back-stack predicates for the launcher. Settings and game details sit
 * above the library (Peanuts Home); Back/B must pop to the library instead of
 * finishing the activity.
 */
final class LauncherNav {
    private LauncherNav() {}

    /**
     * True when the library covers are the active page (no Settings, game page,
     * or nested game settings).
     */
    static boolean onLibrary(boolean gameSettingsPage, boolean gameOverview,
            boolean deviceVisible) {
        return !gameSettingsPage && !gameOverview && !deviceVisible;
    }

    /** True when Back/B should pop one launcher level instead of leaving the app. */
    static boolean hasOverlay(boolean gameSettingsPage, boolean gameOverview,
            boolean deviceVisible) {
        return !onLibrary(gameSettingsPage, gameOverview, deviceVisible);
    }
}
