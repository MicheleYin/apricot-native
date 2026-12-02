package com.micheleyin.apricotnative;

/**
 * Coarse remaining-time words for Builds (Peanuts {@code BuildTime}, v1).
 */
final class BuildTime {
    private BuildTime() {}

    /** Human remaining time; empty when unknown. */
    static String leftWords(long ms) {
        if (ms < 0) return "";
        if (ms < 60_000) return "Less than a minute left";
        long min = Math.round(ms / 60_000.0);
        if (min == 1) return "About 1 min left";
        return "About " + min + " min left";
    }

    /**
     * Rough ETA from overall percent and elapsed wall time. {@code startedAtMs}
     * ≤0 or percent &lt; 3 → unknown (−1).
     */
    static long leftMs(long startedAtMs, int percent, long nowMs) {
        if (startedAtMs <= 0 || percent < 3 || percent >= 100) return -1;
        long elapsed = nowMs - startedAtMs;
        if (elapsed < 5_000) return -1;
        double total = elapsed * (100.0 / percent);
        return Math.max(0, Math.round(total - elapsed));
    }
}
