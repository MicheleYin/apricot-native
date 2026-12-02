package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.Presentation;
import android.graphics.Color;
import android.util.Log;
import android.view.Display;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

/**
 * In-game ownership of a second Android display (Thor Screen-2, RG DS bottom,
 * emulator / overlay sinks). Native methods are registered by android/src/lib.rs.
 * <p>
 * One policy covers physical and virtual seconds:
 * <ul>
 *   <li>{@link #MODE_CONTENT} — SurfaceView on a {@link ScreenRole#DEVICE}
 *       companion; the renderer draws one 3DS screen there.</li>
 *   <li>{@link #MODE_BLANK} — solid black, no SurfaceView, on a device companion
 *       <em>or</em> a public virtual/overlay sink. Blocks Android from mirroring
 *       the activity onto that panel while both 3DS screens stay on main.</li>
 *   <li>{@link #MODE_OFF} — Presentation gone (destroy / leave to Android).</li>
 * </ul>
 * Prefer {@link #applySecondary} from pause and startup so those paths stay
 * aligned. A Presentation outlives activity stop, so Home must {@link #away}
 * and {@link #back} (Peanuts Companion).
 */
public final class SecondScreen implements SurfaceHolder.Callback, View.OnTouchListener {
    static native void surfaceReady(Surface surface);

    static native void surfaceGone();

    static native void touched(boolean pressed, float x, float y, int width, int height);

    /** No Presentation (fully leave the second display to Android). */
    private static final int MODE_OFF = 0;
    /** SurfaceView for one 3DS screen on a device companion. */
    private static final int MODE_CONTENT = 1;
    /** Solid black, no native surface — block system mirroring. */
    private static final int MODE_BLANK = 2;

    /** kept so that it is not collected while it shows. */
    private static Presentation shown;

    /** What this run wants on the second display; survives {@link #away}. */
    private static int desired = MODE_OFF;

    /** Game activity is stopped (Home / other app); Presentation is off. */
    private static boolean away;

    /**
     * Whether the content SurfaceView is up. Blank returns false so Picture
     * settings treat dual as off.
     */
    public static boolean isShowing() {
        return shown != null && desired == MODE_CONTENT;
    }

    /**
     * Shared Secondary policy for pause toggles and game startup.
     *
     * @param wantContent true for Bottom/Top (device companion); false for Off
     * @return {@code "content"}, {@code "blank"}, or {@code "none"}
     */
    public static String applySecondary(Activity activity, boolean wantContent) {
        if (wantContent && DisplayScreens.available(activity) && show(activity)) {
            return "content";
        }
        if (blank(activity)) {
            return "blank";
        }
        hide();
        return "none";
    }

    /**
     * Fully releases the second display (destroy / leave to Android). Prefer
     * {@link #applySecondary}{@code (…, false)} so unused sinks stay blank.
     */
    public static void hide() {
        desired = MODE_OFF;
        away = false;
        dismissShown();
    }

    /**
     * Own a mirror sink with solid black (device companion, virtual, or overlay).
     */
    public static boolean blank(final Activity activity) {
        return present(activity, MODE_BLANK);
    }

    /**
     * Game left the foreground ({@code Game.onStop}): take the Presentation off
     * so Home or another app can use the display. Peanuts {@code Companion.away}.
     */
    public static void away() {
        away = true;
        if (shown == null) {
            return;
        }
        Log.i("PocketNative", "game left the foreground: second screen off until back");
        dismissShown();
    }

    /**
     * Game is in front again ({@code Game.onStart}): restore content or blank.
     * Peanuts {@code Companion.back}.
     */
    public static void back(Activity activity) {
        if (!away) {
            return;
        }
        away = false;
        if (desired == MODE_OFF || activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        Log.i("PocketNative", desired == MODE_BLANK
                ? "game back in front: restoring blank second screen"
                : "game back in front: restoring second screen");
        present(activity, desired);
    }

    /**
     * Shows one 3DS screen on the first device-owned second display.
     */
    public static boolean show(final Activity activity) {
        return present(activity, MODE_CONTENT);
    }

    private static boolean present(final Activity activity, final int mode) {
        if (activity == null || (mode != MODE_CONTENT && mode != MODE_BLANK)) {
            return false;
        }
        // Content only on a real device companion; blank also covers virtual /
        // overlay sinks that would otherwise show a system mirror of main.
        final Display target = mode == MODE_BLANK
                ? DisplayScreens.blankFor(activity)
                : DisplayScreens.secondFor(activity);
        if (target == null) {
            return false;
        }
        desired = mode;
        away = false;
        Log.i("PocketNative", (mode == MODE_BLANK ? "blank second screen on " : "second screen on ")
                + DisplayScreens.describe(activity, target));
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (away || desired != mode) {
                    return;
                }
                dismissShown();
                Presentation presentation = new Presentation(activity, target);
                if (mode == MODE_BLANK) {
                    View black = new View(presentation.getContext());
                    black.setBackgroundColor(Color.BLACK);
                    black.setOnTouchListener(new View.OnTouchListener() {
                        @Override
                        public boolean onTouch(View v, MotionEvent event) {
                            return true;
                        }
                    });
                    presentation.setContentView(black);
                } else {
                    SurfaceView view = new SurfaceView(presentation.getContext());
                    SecondScreen screen = new SecondScreen();
                    view.getHolder().addCallback(screen);
                    view.setOnTouchListener(screen);
                    presentation.setContentView(view);
                }
                presentation.setCancelable(false);
                Window window = presentation.getWindow();
                if (window != null) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_FULLSCREEN
                            | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                }
                try {
                    presentation.show();
                    shown = presentation;
                } catch (WindowManager.InvalidDisplayException error) {
                    Log.w("PocketNative", mode == MODE_BLANK
                            ? "could not blank the second screen"
                            : "could not show the second screen", error);
                }
            }
        });
        return true;
    }

    private static void dismissShown() {
        Presentation previous = shown;
        shown = null;
        if (previous == null) {
            return;
        }
        try {
            previous.dismiss();
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        surfaceReady(holder.getSurface());
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceGone();
    }

    @Override
    public boolean onTouch(View view, MotionEvent event) {
        int action = event.getActionMasked();
        boolean pressed = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE
                || action == MotionEvent.ACTION_POINTER_DOWN;
        touched(pressed, event.getX(), event.getY(), view.getWidth(), view.getHeight());
        return true;
    }
}
