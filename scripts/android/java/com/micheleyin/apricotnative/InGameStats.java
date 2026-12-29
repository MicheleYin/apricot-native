package com.micheleyin.apricotnative;

import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pause-hosted performance card for the running NativeActivity.
 * Kept for JNI callers; the in-game Speed menu uses the toggleable Performance HUD.
 */
final class InGameStats {
    private static Game screen;
    private static final AtomicBoolean OPEN = new AtomicBoolean(false);

    private InGameStats() {}

    static void screen(Game activity) {
        screen = activity;
    }

    static void gone(Game activity) {
        if (screen == activity) screen = null;
    }

    static boolean isOpen() {
        return OPEN.get();
    }

    /** Cancel the pause-hosted stats sheet (Back / B). True when it was open. */
    static boolean cancelOpen() {
        return StatsView.cancelOpen();
    }

    /**
     * Shows the performance card; returns whether settings may have changed.
     * Called from the game thread; blocks until the dialog is dismissed.
     */
    static boolean present() {
        Game activity = screen;
        if (activity == null) return false;
        if (!OPEN.compareAndSet(false, true)) return false;

        CountDownLatch done = new CountDownLatch(1);
        AtomicBoolean changed = new AtomicBoolean(false);
        activity.runOnUiThread(() -> {
            try {
                String title = gameTitle(activity);
                File folder = gameFolder(activity);
                StatsView.show(activity, title,
                        folder == null ? null : folder.getAbsolutePath(), new StatsView.Host() {
                    @Override
                    public void setFrameCap(int fps) {
                        if (folder == null) return;
                        boolean ok = GameSettingsBridge.set(folder.getAbsolutePath(),
                                activity.getFilesDir().getAbsolutePath(),
                                "frame_cap", Integer.toString(fps));
                        if (ok) changed.set(true);
                        else {
                            Popups.warning(activity, "Could not set frame cap", null);
                        }
                    }

                    @Override
                    public void onDismissed(boolean settingsChanged) {
                        if (settingsChanged) changed.set(true);
                        OPEN.set(false);
                        done.countDown();
                    }
                });
            } catch (RuntimeException error) {
                OPEN.set(false);
                done.countDown();
            }
        });
        try {
            done.await();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            OPEN.set(false);
        }
        return changed.get();
    }

    private static File gameFolder(Game activity) {
        String path = activity.getIntent().getStringExtra("game");
        return path == null ? null : new File(path);
    }

    private static String gameTitle(Game activity) {
        File folder = gameFolder(activity);
        return folder == null ? "Performance" : folder.getName();
    }
}
