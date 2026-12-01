package com.micheleyin.apricotnative;

import java.util.Arrays;

/**
 * Pure frame-time maths mirrored from {@code frontend/src/performance.rs}.
 * Prefer raw ms from {@link FrameBridge}; keep derived metrics here for JVM tests.
 */
final class FrameStats {
    /** Peanuts FrameStats.BUCKETS / level colours for HUD bars. */
    static final int BUCKETS = 8;
    static final int COLOR_OK = 0xFF4CAF50;
    static final int COLOR_WARN = 0xFFFFC107;
    static final int COLOR_BAD = 0xFFF44336;
    static final int COLOR_PLAIN = 0xFFBDBDBD;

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

    /** 0 when the frame took up to 115% of the target, 2 from twice the target, else 1. */
    static int level(float ms, float target) {
        if (!(target > 0f) || !(ms > 0f)) return 0;
        if (ms <= target * 1.15f) return 0;
        if (ms >= target * 2f) return 2;
        return 1;
    }

    /** Bar height class 0..7 against twice the target (Peanuts FrameStats.bucket). */
    static int bucket(float ms, float target) {
        if (!(target > 0f) || !(ms > 0f)) return 0;
        return Math.min(BUCKETS - 1, (int) (ms / (target * 2f) * BUCKETS));
    }

    static int barColor(int level) {
        if (level <= 0) return COLOR_PLAIN;
        if (level == 1) return COLOR_WARN;
        return COLOR_BAD;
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
