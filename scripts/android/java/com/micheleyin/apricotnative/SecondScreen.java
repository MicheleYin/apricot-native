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
 * One of the 3DS's screens on the handheld's second display, the bottom one
 * on the RG DS / AYN Thor Screen-2: a Presentation holding a SurfaceView, whose
 * surface the renderer draws into and whose touches go to the 3DS's touch screen.
 * Only a {@link ScreenRole#DEVICE} display is used — never a TV or cast target.
 * The native methods are registered by android/src/lib.rs.
 * <p>
 * When Secondary display is Off — or the device has only a virtual / overlay
 * second display — {@link #blank} owns that panel with a solid black view.
 * Otherwise Android mirrors the activity onto it (Thor Screen-2, emulator
 * extras, {@code overlay_display_devices}). Blank uses no SurfaceView, so the
 * renderer keeps {@code second_window} off and lays both screens out on main.
 * <p>
 * A Presentation outlives its activity's stop, so Home / another app in front
 * must explicitly free Screen-2 ({@link #away}) and restore it when the game
 * returns ({@link #back}) — Peanuts {@code Companion.away} / {@code back}.
 */
public final class SecondScreen implements SurfaceHolder.Callback, View.OnTouchListener {
    static native void surfaceReady(Surface surface);

    static native void surfaceGone();

    static native void touched(boolean pressed, float x, float y, int width, int height);

    /** No Presentation (fully leave Screen-2 to Android). */
    private static final int MODE_OFF = 0;
    /** SurfaceView for one 3DS screen (Secondary Bottom / Top). */
    private static final int MODE_CONTENT = 1;
    /** Solid black, no native surface (Secondary Off — block system mirror). */
    private static final int MODE_BLANK = 2;

    /** kept so that it is not collected while it shows. */
    private static Presentation shown;

    /** What this run wants on Screen-2; survives {@link #away}. */
    private static int desired = MODE_OFF;

    /** Game activity is stopped (Home / other app); Presentation is off Screen-2. */
    private static boolean away;

    /**
     * Whether the content SurfaceView Presentation is up (Secondary Bottom/Top).
     * Blank (Secondary Off) returns false so Picture settings treat dual as off.
     */
    public static boolean isShowing() {
        return shown != null && desired == MODE_CONTENT;
    }

    /**
     * Fully releases Screen-2 (destroy / leave to Android). Prefer {@link #blank}
     * for Secondary → Off so the system does not mirror the main panel.
     */
    public static void hide() {
        desired = MODE_OFF;
        away = false;
        dismissShown();
    }

    /**
     * Own the companion (or a virtual / overlay mirror sink) with solid black
     * so Android cannot mirror the activity onto it. Used for Secondary Off and
     * when there is no device Screen-2 for game content.
     */
    public static boolean blank(final Activity activity) {
        return present(activity, MODE_BLANK);
    }

    /**
     * Game left the foreground ({@code Game.onStop}): take the companion off
     * Screen-2 so Home or another app can use it. Peanuts {@code Companion.away}:
     * a Presentation is not closed by its activity stopping.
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
     * Game is in front again ({@code Game.onStart}): restore content or blank
     * when this run still wants Screen-2. Peanuts {@code Companion.back}.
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
     * Shows one 3DS screen on the first device-owned display that is not the
     * activity's, from the activity's own thread, and says whether there was
     * such a display.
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
                    // Swallow touches so the mirrored Android launcher cannot
                    // sit under a pass-through; blank owns the panel alone.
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
                    // touchable, but never taking the buttons from the game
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
