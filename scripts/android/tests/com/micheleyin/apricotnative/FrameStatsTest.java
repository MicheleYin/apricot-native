package com.micheleyin.apricotnative;

/** JDK-only checks for frame-stat maths mirrored from Rust performance.rs. */
public final class FrameStatsTest {
    public static void main(String[] args) {
        float[] odd = {9f, 1f, 5f};
        check(FrameStats.medianMs(odd) != null && Math.abs(FrameStats.medianMs(odd) - 5f) < 0.001f,
                "median of three samples is the middle value");

        float[] even = {9f, 1f, 5f, 7f};
        check(FrameStats.medianMs(even) != null && Math.abs(FrameStats.medianMs(even) - 6f) < 0.001f,
                "median of four samples interpolates between the middle pair");

        float[] shortHistory = {1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f};
        check(FrameStats.onePercentLowFps(shortHistory) == null,
                "1% low needs at least ten samples");

        float[] ten = {1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f};
        Float one = FrameStats.onePercentLowFps(ten);
        float expected = 1000f / 9.91f;
        check(one != null && Math.abs(one - expected) < 0.01f,
                "1% low uses the 99th percentile frame time");

        check(FrameStats.onPace(60f, 60), "exact target is on pace");
        check(FrameStats.onPace(59.6f, 60), "half-FPS slack counts as on pace");
        check(!FrameStats.onPace(59.4f, 60), "below slack is behind");
        check(!FrameStats.onPace(60f, 0), "zero target is never on pace");
        check(FrameStats.aimMs(60) != null
                        && Math.abs(FrameStats.aimMs(60) - (1000f / 60f)) < 0.0001f,
                "aim ms is 1000/target");
        check(FrameStats.aimMs(0) == null, "aim ms is null without a target");
        check(FrameStats.percentileMs(new float[0], 0.5) == null, "empty history has no percentile");

        System.out.println("FrameStatsTest passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
