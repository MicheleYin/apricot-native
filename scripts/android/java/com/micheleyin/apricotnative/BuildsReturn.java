package com.micheleyin.apricotnative;

/**
 * Where Back from the Builds page should land. A game page that opened Builds
 * is restored; library, notification, and second-display entries return home.
 */
final class BuildsReturn {
    static final class Target {
        final String gameId;
        final boolean buildPage;

        Target(String gameId, boolean buildPage) {
            this.gameId = gameId;
            this.buildPage = buildPage;
        }
    }

    private BuildsReturn() {}

    /**
     * @param settingsPageVisible a nested game area is showing
     * @param overviewVisible the game overview is showing
     * @param gameId the open game, or null
     * @param settingsArea the nested area id, or null
     */
    static Target fromGamePage(boolean settingsPageVisible, boolean overviewVisible,
            String gameId, String settingsArea) {
        if (gameId == null || gameId.isEmpty()) return null;
        if (settingsPageVisible && GameAreas3ds.BUILD.equals(settingsArea)) {
            return new Target(gameId, true);
        }
        if (overviewVisible) return new Target(gameId, false);
        return null;
    }
}
