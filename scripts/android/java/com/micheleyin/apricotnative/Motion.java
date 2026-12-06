package com.micheleyin.apricotnative;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/**
 * Peanuts-style launcher motion (press dip, page enter, focus scale).
 * Prefs: {@code pocket_ui} → {@code motion_reduced}.
 */
final class Motion {
    static final int SNAP = 90, FOCUS = 130, ENTER = 180, EXIT = 120, STAGGER = 24;
    static final Interpolator OUT = new PathInterpolator(0.2f, 0f, 0f, 1f);
    /** Ease-in for BuildPill finish (Peanuts {@code Motion.IN}). */
    static final Interpolator IN = new PathInterpolator(0.3f, 0f, 1f, 1f);

    private static final float FOCUSED = 1.035f, PRESSED = 0.97f;
    private static final long RAPID_MS = 120;
    private static final int MAX_ROWS = 3;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final android.graphics.Rect RECT = new android.graphics.Rect();

    private static boolean enabled = true, reduced, held;
    private static long lastFocusAt;
    private static View landing;

    private Motion() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("pocket_ui", Context.MODE_PRIVATE);
    }

    static boolean motionReduced(Context c) {
        return prefs(c).getBoolean("motion_reduced", false);
    }

    static void setMotionReduced(Context c, boolean value) {
        prefs(c).edit().putBoolean("motion_reduced", value).apply();
        reduced = value || Haptics.strained(c);
    }

    static void refresh(Context c) {
        enabled = ValueAnimator.areAnimatorsEnabled();
        reduced = motionReduced(c) || Haptics.strained(c);
    }

    static boolean on() {
        return enabled && !reduced;
    }

    static void held(boolean on) {
        held = on;
    }

    private static void set(View v, float s) {
        v.setScaleX(s);
        v.setScaleY(s);
    }

    private static void scale(View v, float s, int ms) {
        v.animate().scaleX(s).scaleY(s).setStartDelay(0).setDuration(ms).setInterpolator(OUT);
    }

    static void focus(View tile, boolean gained, boolean snap) {
        long now = SystemClock.uptimeMillis();
        boolean rapid = held || now - lastFocusAt < RAPID_MS;
        tile.animate().cancel();
        if (landing == tile) landing = null;
        if (!gained) {
            if (rapid || snap || !on()) set(tile, 1f);
            else scale(tile, 1f, SNAP);
            return;
        }
        lastFocusAt = now;
        if (!on()) {
            set(tile, 1f);
            return;
        }
        if (snap) {
            set(tile, FOCUSED);
            return;
        }
        if (!rapid) {
            scale(tile, FOCUSED, FOCUS);
            return;
        }
        set(tile, 1f);
        landing = tile;
        UI.removeCallbacks(LAND);
        UI.postDelayed(LAND, RAPID_MS + 10);
    }

    private static final Runnable LAND = () -> {
        View t = landing;
        landing = null;
        if (t != null && on() && t.isAttachedToWindow()) scale(t, FOCUSED, FOCUS);
    };

    static void press(View tile) {
        if (!on()) return;
        tile.animate().cancel();
        tile.animate().scaleX(PRESSED).scaleY(PRESSED).setStartDelay(0).setDuration(SNAP)
                .setInterpolator(OUT)
                .withEndAction(() -> scale(tile, 1f, SNAP));
    }

    static void pressed(View view) {
        press(view);
    }

    static void fadeIn(View v) {
        if (!enabled) return;
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(ENTER).setInterpolator(OUT).withLayer();
    }

    static void enterPage(ViewGroup column, int first) {
        if (!enabled || first >= column.getChildCount()) return;
        column.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                ViewTreeObserver o = column.getViewTreeObserver();
                if (o.isAlive()) o.removeOnPreDrawListener(this);
                float rise = on() ? 8 * column.getResources().getDisplayMetrics().density : 0f;
                int n = 0;
                for (int i = first; i < column.getChildCount() && n < MAX_ROWS; i++) {
                    View r = column.getChildAt(i);
                    if (!r.getGlobalVisibleRect(RECT)) {
                        if (n > 0) break;
                        continue;
                    }
                    r.setAlpha(0f);
                    r.setTranslationY(rise);
                    r.animate().alpha(1f).translationY(0f)
                            .setStartDelay((long) n * STAGGER)
                            .setDuration(ENTER).setInterpolator(OUT).withLayer();
                    n++;
                }
                return true;
            }
        });
    }
}
