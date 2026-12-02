package com.micheleyin.apricotnative;

import android.animation.ValueAnimator;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.View;
import android.view.animation.AnimationUtils;

/**
 * One wallpaper field across main + second launcher displays (Thor path).
 * Peanuts {@code BackgroundFlow}: shared phase so apricot grid / Backdrop line up.
 */
final class BackgroundFlow {
    private static Display top, bottom;
    private static double phase;
    private static final int[] AT = new int[2];
    private static int topId = -1, bottomId = -1;
    private static float topW, topH, bottomW, bottomH;

    private BackgroundFlow() {}

    static void field(Display t, Display b) {
        top = t;
        bottom = b;
        stale();
    }

    static void clear() {
        top = null;
        bottom = null;
    }

    static void stale() {
        topId = -1;
        bottomId = -1;
    }

    /**
     * Drift offsets for {@link BananaBackgroundView}, or null to use the view's
     * own phase.
     */
    static double[] drift(View v, float gridDeg, float speedX, float speedY) {
        Display t = top, b = bottom, d = v.getDisplay();
        if (t == null || b == null || d == null || !t.isValid() || !b.isValid()) {
            return null;
        }
        boolean onTop = d.getDisplayId() == t.getDisplayId();
        if (!onTop && d.getDisplayId() != b.getDisplayId()) return null;
        if (t.getDisplayId() != topId || b.getDisplayId() != bottomId) measure(t, b);
        if (ValueAnimator.areAnimatorsEnabled()) {
            phase = AnimationUtils.currentAnimationTimeMillis() / 1000.0;
        }
        float density = v.getResources().getDisplayMetrics().density;
        v.getLocationOnScreen(AT);
        float cx = (AT[0] + v.getWidth() / 2f) / density + (onTop ? 0 : (topW - bottomW) / 2f);
        float cy = (AT[1] + v.getHeight() / 2f) / density + (onTop ? 0 : topH);
        double dx = topW / 2f - cx, dy = topH / 2f - cy;
        double a = Math.toRadians(gridDeg), cos = Math.cos(a), sin = Math.sin(a);
        return new double[] {
                (dx * cos + dy * sin + phase * speedX) * density,
                (-dx * sin + dy * cos + phase * speedY) * density
        };
    }

    /**
     * Backdrop field place: {ox, oy, fieldW, fieldH, topH} in dp, or null.
     */
    static float[] place(View v) {
        Display t = top, b = bottom, d = v.getDisplay();
        if (t == null || b == null || d == null || !t.isValid() || !b.isValid()) {
            return null;
        }
        boolean onTop = d.getDisplayId() == t.getDisplayId();
        if (!onTop && d.getDisplayId() != b.getDisplayId()) return null;
        if (t.getDisplayId() != topId || b.getDisplayId() != bottomId) measure(t, b);
        float density = v.getResources().getDisplayMetrics().density;
        v.getLocationOnScreen(AT);
        return new float[] {
                AT[0] / density + (onTop ? 0 : (topW - bottomW) / 2f),
                AT[1] / density + (onTop ? 0 : topH),
                topW, topH + bottomH, topH
        };
    }

    @SuppressWarnings("deprecation")
    private static void measure(Display t, Display b) {
        DisplayMetrics m = new DisplayMetrics();
        t.getRealMetrics(m);
        topW = m.widthPixels / m.density;
        topH = m.heightPixels / m.density;
        b.getRealMetrics(m);
        bottomW = m.widthPixels / m.density;
        bottomH = m.heightPixels / m.density;
        topId = t.getDisplayId();
        bottomId = b.getDisplayId();
    }
}
