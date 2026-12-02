package com.micheleyin.apricotnative;

/** JVM checks for BuildPill mark sizing and hammer strike timing. */
public final class BuildPillTest {
    public static void main(String[] args) {
        check(CoverMarksLayout.size(150f) == 24, "150 dp cover → 24 dp mark");
        check(CoverMarksLayout.size(200f) == 24, "large cover caps at 24");
        check(CoverMarksLayout.size(80f) == 18, "small cover floors at 18");
        check(CoverMarksLayout.size(112.5f) == 18, "112.5 → 18 (0.16×)");

        check(near(HammerStrike.angle(0f), 0f), "rest angle 0");
        check(near(HammerStrike.angle(0.23f), 0f), "still resting before lift");
        check(HammerStrike.angle(0.4f) < -1f, "lifting is negative");
        check(near(HammerStrike.angle(0.8f), 0f), "after strike angle returns");
        check(near(HammerStrike.give(0.7f), 0f), "give before blow");
        check(HammerStrike.give(0.75f) > 0.1f, "give at blow");
        check(near(HammerStrike.give(0.85f), 0f), "give settled");

        check(near(HammerStrike.ease(0.45f, 0f, 0.55f, 1f, 0f), 0f), "ease start");
        check(near(HammerStrike.ease(0.45f, 0f, 0.55f, 1f, 1f), 1f), "ease end");
        System.out.println("BuildPillTest passed");
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.05f;
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
