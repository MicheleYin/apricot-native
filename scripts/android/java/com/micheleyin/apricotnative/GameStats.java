package com.micheleyin.apricotnative;

import org.json.JSONObject;

/** Derived rates for the pause-hosted stats card, fed by {@link FrameBridge}. */
final class GameStats {
    final int fps;
    final int presentedFps;
    final int targetFps;
    final Float medianMs;
    final Float onePercentLowFps;
    final boolean onPace;
    final int sampleCount;
    final long runElapsedMs;
    final float[] frameTimes;

    GameStats(int fps, int presentedFps, int targetFps, Float medianMs, Float onePercentLowFps, boolean onPace,
            int sampleCount, long runElapsedMs, float[] frameTimes) {
        this.fps = fps;
        this.presentedFps = presentedFps;
        this.targetFps = targetFps;
        this.medianMs = medianMs;
        this.onePercentLowFps = onePercentLowFps;
        this.onPace = onPace;
        this.sampleCount = sampleCount;
        this.runElapsedMs = runElapsedMs;
        this.frameTimes = frameTimes == null ? new float[0] : frameTimes.clone();
    }

    static GameStats poll() {
        float[] times = new float[512];
        int count = 0;
        try {
            count = Math.max(0, FrameBridge.frameTimes(times));
        } catch (UnsatisfiedLinkError ignored) {
        }
        if (count < times.length) {
            times = java.util.Arrays.copyOf(times, count);
        }
        String encoded = null;
        try {
            encoded = FrameBridge.snapshot();
        } catch (UnsatisfiedLinkError ignored) {
        }
        if (encoded == null || encoded.isEmpty()) {
            Float median = FrameStats.medianMs(times);
            Float one = FrameStats.onePercentLowFps(times);
            return new GameStats(0, 0, 0, median, one, false, times.length, 0L, times);
        }
        try {
            JSONObject json = new JSONObject(encoded);
            int fps = json.optInt("fps", 0);
            int presentedFps = json.optInt("presentedFps", fps);
            int target = json.optInt("targetFps", 0);
            Float median = json.isNull("medianMs") ? null : (float) json.getDouble("medianMs");
            Float one = json.isNull("onePercentLowFps")
                    ? null : (float) json.getDouble("onePercentLowFps");
            boolean onPace = json.optBoolean("onPace", FrameStats.onPace(fps, target));
            int samples = json.optInt("sampleCount", times.length);
            long runMs = json.optLong("runElapsedMs", 0L);
            return new GameStats(fps, presentedFps, target, median, one, onPace, samples, runMs, times);
        } catch (Exception error) {
            Float median = FrameStats.medianMs(times);
            Float one = FrameStats.onePercentLowFps(times);
            return new GameStats(0, 0, 0, median, one, false, times.length, 0L, times);
        }
    }

    static String formatRunClock(long elapsedMs) {
        long totalSeconds = Math.max(0L, elapsedMs / 1000L);
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return String.format("%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format("%d:%02d", minutes, seconds);
    }
}
