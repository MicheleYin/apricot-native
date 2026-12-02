package com.micheleyin.apricotnative;

/** Typed native access to the GameSettings state shared with the game menu. */
final class GameSettingsBridge {
    static {
        System.loadLibrary("apricotnative");
    }

    private GameSettingsBridge() {}

    private static native String snapshotNative(
            String folder, String internalPath, String globalGpuDriverId);
    private static native String resolveGpuNative(
            String folder, String internalPath, String globalGpuDriverId);
    private static native boolean setNative(String folder, String internalPath, String id, String value);
    private static native boolean resetNative(String folder);
    private static native boolean resetCategoryNative(String folder, String category);
    private static native String globalAdvancedSnapshotNative(String internalPath);

    static String snapshot(String folder, String internalPath, String globalGpuDriverId) {
        String driver = globalGpuDriverId == null || globalGpuDriverId.isEmpty()
                ? GpuDriver.SYSTEM : globalGpuDriverId;
        return snapshotNative(folder, internalPath, driver);
    }

    /**
     * Effective GPU backend and driver id for the next start:
     * {@code {"backend":"auto","driver":"system"}}.
     */
    static String resolveGpu(String folder, String internalPath, String globalGpuDriverId) {
        String driver = globalGpuDriverId == null || globalGpuDriverId.isEmpty()
                ? GpuDriver.SYSTEM : globalGpuDriverId;
        return resolveGpuNative(folder, internalPath, driver);
    }

    static boolean set(String folder, String internalPath, String id, String value) {
        return setNative(folder, internalPath, id, value);
    }

    static boolean reset(String folder) {
        return resetNative(folder);
    }

    static boolean resetCategory(String folder, String category) {
        return resetCategoryNative(folder, category);
    }

    /** Flattened global `[advanced]` defaults for Settings (`advanced:<key>` + `override`). */
    static String globalAdvancedSnapshot(String internalPath) {
        return globalAdvancedSnapshotNative(internalPath);
    }
}
