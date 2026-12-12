package com.micheleyin.apricotnative;

/** Typed native access to the GameSettings state shared with the game menu. */
final class GameSettingsBridge {
    private static String loadedLibrary;

    private GameSettingsBridge() {}

    private static native String snapshotNative(String folder, String internalPath);
    private static native boolean setNative(String folder, String internalPath, String id, String value);
    private static native boolean resetNative(String folder);
    private static native boolean resetCategoryNative(String folder, String category);
    private static native String globalSettingsSnapshotNative(String internalPath);

    static synchronized void loadLibrary(String library) {
        if (loadedLibrary != null) {
            if (!loadedLibrary.equals(library)) {
                throw new IllegalStateException("A different Apricot Native engine is already loaded.");
            }
            return;
        }
        System.loadLibrary(library);
        loadedLibrary = library;
    }

    private static synchronized void ensureDefaultLibrary() {
        if (loadedLibrary == null) loadLibrary("apricotnative");
    }

    static String snapshot(String folder, String internalPath) {
        ensureDefaultLibrary();
        return snapshotNative(folder, internalPath);
    }

    static boolean set(String folder, String internalPath, String id, String value) {
        ensureDefaultLibrary();
        return setNative(folder, internalPath, id, value);
    }

    static boolean reset(String folder) {
        ensureDefaultLibrary();
        return resetNative(folder);
    }

    static boolean resetCategory(String folder, String category) {
        ensureDefaultLibrary();
        return resetCategoryNative(folder, category);
    }

    /** Global game defaults and their profile-derived Settings rows. */
    static String globalSettingsSnapshot(String internalPath) {
        ensureDefaultLibrary();
        return globalSettingsSnapshotNative(internalPath);
    }
}
