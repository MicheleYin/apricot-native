package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.Presentation;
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
 * The native methods are registered by frontend/src/android.rs.
 * <p>
 * A Presentation outlives its activity's stop, so Home / another app in front
 * must explicitly free Screen-2 ({@link #away}) and restore it when the game
 * returns ({@link #back}) — Peanuts {@code Companion.away} / {@code back}.
 */
public final class SecondScreen implements SurfaceHolder.Callback, View.OnTouchListener {
    static native void surfaceReady(Surface surface);

    static native void surfaceGone();

    static native void touched(boolean pressed, float x, float y, int width, int height);

    /** kept so that it is not collected while it shows. */
    private static Presentation shown;

    /** Desire / away flags; JDK-tested via {@link CompanionScreenState}. */
    private static final CompanionScreenState state = new CompanionScreenState();

    /** Whether the in-game second-display Presentation is currently up. */
    public static boolean isShowing() {
        return shown != null;
    }

    /**
     * Dismisses the companion Presentation so both 3DS screens can share the
     * activity display (Secondary display → Off). Safe no-op when nothing is
     * showing; surfaceDestroyed clears the native second window.
     */
    public static void hide() {
        state.hide();
        dismissShown();
    }

    /**
     * Game left the foreground ({@code Game.onStop}): take the companion off
     * Screen-2 so Home or another app can use it. Peanuts {@code Companion.away}:
     * a Presentation is not closed by its activity stopping.
     */
    public static void away() {
        if (state.goAway()) {
            Log.i("PocketNative", "game left the foreground: second screen off until back");
            dismissShown();
        }
    }

    /**
     * Game is in front again ({@code Game.onStart}): restore the companion when
     * this run still wants Secondary on. Peanuts {@code Companion.back}.
     */
    public static void back(Activity activity) {
        boolean usable = activity != null && !activity.isFinishing() && !activity.isDestroyed();
        if (!state.comeBack(usable)) {
            return;
        }
        Log.i("PocketNative", "game back in front: restoring second screen");
        show(activity);
    }

    /**
     * shows the screen on the first device-owned display that is not the activity's,
     * from the activity's own thread, and says whether there was such a display.
     */
    public static boolean show(final Activity activity) {
        final Display target = DisplayScreens.secondFor(activity);
        if (target == null) {
            return false;
        }
        state.markDesired();
        Log.i("PocketNative", "second screen on " + DisplayScreens.describe(activity, target));
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (state.away() || !state.desired()) {
                    return;
                }
                dismissShown();
                Presentation presentation = new Presentation(activity, target,
                        android.R.style.Theme_Black_NoTitleBar_Fullscreen);
                SurfaceView view = new SurfaceView(presentation.getContext());
                SecondScreen screen = new SecondScreen();
                view.getHolder().addCallback(screen);
                view.setOnTouchListener(screen);
                presentation.setContentView(view);
                presentation.setCancelable(false);
                Window window = presentation.getWindow();
                if (window != null) {
                    // Touchable, but never taking the buttons from the game.
                    window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_FULLSCREEN
                            | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    window.setDecorFitsSystemWindows(false);
                    window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.MATCH_PARENT);
                }
                try {
                    presentation.show();
                    shown = presentation;
                    SystemBars.hide(presentation.getWindow());
                    state.markPresented(true);
                } catch (WindowManager.InvalidDisplayException error) {
                    Log.w("PocketNative", "could not show the second screen", error);
                    state.markPresented(false);
                }
            }
        });
        return true;
    }

    private static void dismissShown() {
        Presentation previous = shown;
        shown = null;
        state.markDismissed();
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
