package com.micheleyin.apricotnative;

/** JDK-only checks for Peanuts Companion away/back/hide on Screen-2. */
public final class CompanionScreenStateTest {
    public static void main(String[] args) {
        CompanionScreenState state = new CompanionScreenState();
        check(!state.desired() && !state.away() && !state.showing(), "fresh state is idle");

        state.markDesired();
        check(state.desired() && !state.showing() && !state.away(),
                "desire before Presentation is up");
        check(!state.goAway(), "away before show does not dismiss");
        check(state.away() && state.desired() && !state.showing(),
                "away keeps desire when nothing was showing");
        check(state.comeBack(true), "back restores after away-without-show");
        check(!state.away(), "back clears away");

        state.markDesired();
        state.markPresented(true);
        check(state.showing(), "presented marks showing");
        check(state.goAway(), "away dismisses a live Presentation");
        check(state.away() && state.desired() && !state.showing(),
                "away keeps desire, clears showing");
        check(!state.goAway(), "second away does not dismiss again");

        check(state.comeBack(true), "back restores when desired and activity usable");
        check(!state.comeBack(true), "back is a no-op when not away");

        state.markDesired();
        state.markPresented(true);
        state.goAway();
        check(!state.comeBack(false), "back skips restore when activity unusable");
        check(!state.away(), "away cleared even when restore skipped");
        check(state.desired() && !state.showing(), "desire survives a skipped restore");

        state.markDesired();
        state.markPresented(true);
        state.hide();
        check(!state.desired() && !state.away() && !state.showing(), "hide clears everything");
        check(!state.goAway(), "away after hide has nothing to dismiss");
        check(!state.comeBack(true), "back after hide does not restore");

        state.markDesired();
        state.markPresented(true);
        state.markDismissed();
        check(state.desired() && !state.showing(), "dismiss keeps desire");
        check(!state.goAway(), "away with desire but not showing");
        check(state.comeBack(true), "back still restores after dismiss+away");

        System.out.println("CompanionScreenStateTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
