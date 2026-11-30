package com.micheleyin.apricotnative;

import java.util.Arrays;

/**
 * Pure frame-time maths mirrored from {@code frontend/src/performance.rs}.
 * Prefer raw ms from {@link FrameBridge}; keep derived metrics here for JVM tests.
 */
final class FrameStats {
    private FrameStats() {}

    static Float medianMs(float[] samples) {
        return percentileMs(samples, 0.5);
    }

    static Float onePercentLowFps(float[] samples) {
        if (samples == null || samples.length < 10) return null;
        Float frameMs = percentileMs(samples, 0.99);
        if (frameMs == null || !(frameMs > 0f)) return null;
        return (float) Math.min(Float.MAX_VALUE, 1000.0 / frameMs);
    }

    static boolean onPace(float fps, int targetFps) {
        return targetFps > 0 && Float.isFinite(fps) && fps + 0.5f >= targetFps;
    }

    static Float aimMs(int targetFps) {
        return targetFps > 0 ? 1000f / targetFps : null;
    }

    static Float percentileMs(float[] samples, double percentile) {
        if (samples == null || samples.length == 0) return null;
        float[] sorted = Arrays.copyOf(samples, samples.length);
        Arrays.sort(sorted);
        double index = percentile * (sorted.length - 1);
        int lower = (int) Math.floor(index);
        int upper = (int) Math.ceil(index);
        double fraction = index - lower;
        double value = sorted[lower] + (sorted[upper] - sorted[lower]) * fraction;
        return (float) value;
    }
}
