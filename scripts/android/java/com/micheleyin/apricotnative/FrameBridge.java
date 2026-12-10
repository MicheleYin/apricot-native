package com.micheleyin.apricotnative;

/**
 * JNI surface for Zakuro present intervals, analogous to peanuts Bridge.frameTimes.
 * Raw ms are oldest→newest; median / 1% low / on-pace live in {@link FrameStats}.
 */
final class FrameBridge {
    static {
        System.loadLibrary("apricotnative");
    }

    private FrameBridge() {}

    /** Fills {@code out} with the latest present intervals (ms). Returns count written. */
    static native int frameTimes(float[] out);

    /*    * JSON: fps, presentedFps, targetFps, medianMs, onePercentLowFps, onPace, sampleCount, runElapsedMs. */
    static native String snapshotNative();

    static String snapshot() {
        return snapshotNative();
    }
}
