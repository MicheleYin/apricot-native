package com.micheleyin.apricotnative;

import android.app.Activity;
import android.content.res.Configuration;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import java.util.WeakHashMap;

/**
 * Launcher windows hide Android's status and navigation bars in landscape,
 * the way a game does. A swipe from the edge shows them for a moment.
 * Portrait keeps the bars. The secondary-screen panel is one of these windows.
 * Pages already pad for the bars and the cutout, so hiding them only gives
 * the page that room.
 */
final class SystemBars {
    private static final WeakHashMap<Window, Boolean> watched = new WeakHashMap<>();

    private SystemBars() {}

    /** After setContentView. Fits now, and again when the window turns or gets the focus back. */
    static void watch(Activity activity) {
        if (activity == null) return;
        watch(activity.getWindow());
    }

    /**
     * A window that can take the focus. Android lets only that window hide the
     * bars on its display, so a {@code FLAG_NOT_FOCUSABLE} presentation cannot.
     */
    static void watch(Window window) {
        View decor = window == null ? null : window.peekDecorView();
        if (decor == null) return;
        fit(window);
        decor.post(() -> fit(window));
        if (watched.put(window, Boolean.TRUE) != null) return;
        decor.getViewTreeObserver().addOnWindowFocusChangeListener(focused -> {
            if (focused) fit(window);
        });
        decor.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                fit(window);
            }
        });
    }

    static void fit(Activity activity) {
        if (activity != null) fit(activity.getWindow());
    }

    /** Game windows hide the bars in every orientation. */
    static void hide(Window window) {
        if (window == null) return;
        applyHide(window);
        View decor = window.peekDecorView();
        if (decor != null) decor.post(() -> applyHide(window));
    }

    private static void fit(Window window) {
        if (window == null) return;
        WindowInsetsController bars = window.getInsetsController();
        if (bars == null) return;
        if (window.getContext().getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE) {
            applyHide(window);
        } else {
            bars.show(WindowInsets.Type.systemBars());
        }
    }

    private static void applyHide(Window window) {
        WindowInsetsController bars = window.getInsetsController();
        if (bars == null) return;
        bars.setSystemBarsBehavior(
                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsets.Type.systemBars());
    }
}
