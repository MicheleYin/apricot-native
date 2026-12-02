package com.micheleyin.apricotnative;

/**
 * Desire / away flags for the in-game second-display Presentation.
 * Peanuts {@code Companion.away} / {@code back}: a Presentation outlives
 * activity stop, so Home must clear Screen-2 and restore it when the game
 * returns — without needing the Android runtime to unit-test the rules.
 */
final class CompanionScreenState {
    private boolean desired;
    private boolean away;
    private boolean showing;

    boolean desired() {
        return desired;
    }

    boolean away() {
        return away;
    }

    boolean showing() {
        return showing;
    }

    /**
     * Secondary display → On: companion should own Screen-2 for this run.
     * Does not mark {@link #showing()} until {@link #markPresented(boolean)}.
     */
    void markDesired() {
        desired = true;
        away = false;
    }

    /** Secondary display → Off. */
    void hide() {
        desired = false;
        away = false;
        showing = false;
    }

    /**
     * Game left the foreground. Keeps {@link #desired} so
     * {@link #comeBack(boolean)} can restore later.
     *
     * @return whether a live Presentation should be dismissed now
     */
    boolean goAway() {
        away = true;
        boolean dismiss = showing;
        showing = false;
        return dismiss;
    }

    /**
     * Game is in front again. Clears the away flag.
     *
     * @param activityUsable false when the activity is null / finishing / destroyed
     * @return whether {@code show()} should run to restore the companion
     */
    boolean comeBack(boolean activityUsable) {
        if (!away) {
            return false;
        }
        away = false;
        return desired && activityUsable;
    }

    /** UI thread finished presenting (or failed before show). */
    void markPresented(boolean up) {
        showing = up;
    }

    /** Drop the Presentation reference after dismiss without changing desire. */
    void markDismissed() {
        showing = false;
    }
}
