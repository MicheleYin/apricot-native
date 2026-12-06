package com.micheleyin.apricotnative;

/**
 * Second-display button labels that must stay paired with
 * {@code Launcher} primary/secondary handlers (PR #34-style label alignment).
 */
final class SecondDisplayChrome {
    static final String SHOW_LIBRARY = "Show library";
    static final String BACK_TO_LIBRARY = "Back to library";
    static final String BACK_TO_HUB = "Back to hub";
    static final String BACK_TO_GAME = "Back to game";
    static final String OPEN_BUILDS = "Open Builds";
    static final String SCREENS_OFF = "Screens off";
    static final String PLAY = "Play";
    static final String BUILD = "Build";
    static final String SETTINGS = "Settings";
    static final String CLOSE = "Close";
    static final String DETAILS = "Details";
    static final String DONE = "Done";

    enum Action {
        OPEN_BUILDS,
        SCREENS_OFF,
        PLAY_OR_BUILD,
        OPEN_GAME_SETTINGS,
        BACK_TO_GAME,
        BACK_TO_LIBRARY,
        BACK_TO_HUB,
        SHOW_DETAILS,
        DONE,
        NONE
    }

    private SecondDisplayChrome() {}

    /** Labels while the focused library game is building. */
    static String buildPrimaryLabel() {
        return OPEN_BUILDS;
    }

    static String buildSecondaryLabel() {
        return DETAILS;
    }

    static Action buildPrimaryAction() {
        return Action.OPEN_BUILDS;
    }

    static Action buildSecondaryAction() {
        return Action.SHOW_DETAILS;
    }

    static String buildSecondaryKey() {
        return "Y";
    }

    static String buildTouchActionLabel() {
        return SCREENS_OFF;
    }

    static Action buildTouchAction() {
        return Action.SCREENS_OFF;
    }

    static boolean isSelectedBuild(String selectedId, String activeBuildId) {
        return selectedId != null && !selectedId.isEmpty()
                && selectedId.equals(activeBuildId);
    }

    /** Game overview card on the companion display. */
    static String gamePrimaryLabel(boolean ready) {
        return ready ? PLAY : BUILD;
    }

    static String gameSecondaryLabel() {
        return SETTINGS;
    }

    static Action gamePrimaryAction() {
        return Action.PLAY_OR_BUILD;
    }

    static Action gameSecondaryAction() {
        return Action.OPEN_GAME_SETTINGS;
    }

    static String gamePageSecondaryLabel() {
        return CLOSE;
    }

    static Action gamePageSecondaryAction() {
        return Action.BACK_TO_LIBRARY;
    }

    /**
     * Settings companion primary: hub / focused row → library; open section → hub.
     */
    static String settingsPrimaryLabel(boolean atHubOrFocusedRow) {
        return atHubOrFocusedRow ? BACK_TO_LIBRARY : BACK_TO_HUB;
    }

    static Action settingsPrimaryAction(boolean atHubOrFocusedRow) {
        return atHubOrFocusedRow ? Action.BACK_TO_LIBRARY : Action.BACK_TO_HUB;
    }
}
