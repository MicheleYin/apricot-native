package com.micheleyin.apricotnative;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.view.animation.LinearInterpolator;

/**
 * Building-cover hammer (Peanuts {@code Hammer}): 24×24 stroke icon that rests,
 * lifts, holds, and strikes with sparks. Motion-off freezes at the blow.
 */
final class Hammer extends Drawable implements Animatable {
    private static final long STRIKE_MS = 1900;
    private static final float PIVOT_X = 3.5f;
    private static final float PIVOT_Y = 12f;
    /** Sparks: start x/y, direction, distance, fade-out phase. */
    private static final float[][] SPARKS = {
            {18.5f, 15.9f, 0.62f, -0.78f, 4.6f, 0.90f},
            {19.0f, 16.6f, 0.96f, -0.28f, 4.4f, 0.88f},
            {11.3f, 15.9f, -0.55f, -0.83f, 4.7f, 0.89f},
            {10.8f, 16.6f, -0.95f, -0.30f, 4.2f, 0.87f}
    };

    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path anvil = new Path();
    private final Path handle = new Path();
    private final Path head = new Path();
    private ValueAnimator clock;
    private float phase;
    private boolean still;

    Hammer(int color) {
        for (Paint p : new Paint[] {ink, spark}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(color);
        }
        ink.setStrokeWidth(1.75f);
        spark.setStrokeWidth(1.35f);
        anvil.moveTo(11f, 17.25f);
        anvil.lineTo(21.5f, 17.25f);
        anvil.lineTo(20f, 20.75f);
        anvil.lineTo(12.5f, 20.75f);
        anvil.close();
        handle.moveTo(3.5f, 12f);
        handle.lineTo(12.3f, 12f);
        head.moveTo(13f, 8.4f);
        head.lineTo(16.6f, 8.4f);
        head.lineTo(17.7f, 16.4f);
        head.lineTo(11.9f, 16.4f);
        head.close();
    }

    void still(boolean on) {
        still = on;
        if (on) stop();
        invalidateSelf();
    }

    static float angle(float t) {
        return HammerStrike.angle(t);
    }

    static float give(float t) {
        return HammerStrike.give(t);
    }

    @Override public void draw(Canvas c) {
        float w = getBounds().width();
        float h = getBounds().height();
        if (w <= 0 || h <= 0) return;
        float t = still ? 0.80f : phase;
        int save = c.save();
        c.translate(getBounds().left, getBounds().top);
        c.scale(w / 24f, h / 24f);
        c.translate(0, still ? 0 : give(t));
        c.drawPath(anvil, ink);
        int turn = c.save();
        c.rotate(still ? 0 : angle(t), PIVOT_X, PIVOT_Y);
        c.drawPath(handle, ink);
        c.drawPath(head, ink);
        c.restoreToCount(turn);
        if (t >= 0.749f) {
            for (float[] s : SPARKS) {
                if (t >= s[5]) continue;
                float k = Math.max(0f, (t - 0.755f) / (s[5] - 0.755f));
                float alpha = t < 0.755f ? (t - 0.749f) / 0.006f : 1f - k;
                float off = still ? 1.6f : k * s[4];
                float len = 2f * (1f - 0.5f * k);
                float x0 = s[0] + s[2] * off;
                float y0 = s[1] + s[3] * off;
                spark.setAlpha(Math.round(255 * Math.max(0f, Math.min(1f, alpha))
                        * ink.getAlpha() / 255f));
                c.drawLine(x0, y0, x0 + s[2] * len, y0 + s[3] * len, spark);
            }
        }
        c.restoreToCount(save);
    }

    @Override public void start() {
        if (still || (clock != null && clock.isRunning())) return;
        clock = ValueAnimator.ofFloat(0f, 1f);
        clock.setDuration(STRIKE_MS);
        clock.setRepeatCount(ValueAnimator.INFINITE);
        clock.setInterpolator(new LinearInterpolator());
        clock.addUpdateListener(x -> {
            phase = (float) x.getAnimatedValue();
            invalidateSelf();
        });
        clock.start();
    }

    @Override public void stop() {
        if (clock != null) {
            clock.cancel();
            clock = null;
        }
        phase = 0;
    }

    @Override public boolean isRunning() {
        return clock != null && clock.isRunning();
    }

    @Override public void setAlpha(int a) {
        if (a == ink.getAlpha()) return;
        ink.setAlpha(a);
        invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter f) {
        ink.setColorFilter(f);
        spark.setColorFilter(f);
        invalidateSelf();
    }

    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override public int getIntrinsicWidth() {
        return -1;
    }

    @Override public int getIntrinsicHeight() {
        return -1;
    }
}
