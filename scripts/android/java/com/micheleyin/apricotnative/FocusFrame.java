package com.micheleyin.apricotnative;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Draws PadFocus frame in scrolled coordinates (peanuts FocusFrame). */
final class FocusFrame extends Drawable {
    private final View view;
    private final Drawable frame;

    private FocusFrame(View view, Drawable frame) {
        this.view = view;
        this.frame = frame;
    }

    static Drawable at(View view, Drawable frame) {
        return frame == null ? null : new FocusFrame(view, frame);
    }

    @Override
    public void draw(Canvas canvas) {
        int sx = view.getScrollX(), sy = view.getScrollY();
        if (sx == 0 && sy == 0) {
            frame.draw(canvas);
            return;
        }
        int save = canvas.save();
        canvas.translate(sx, sy);
        frame.draw(canvas);
        canvas.restoreToCount(save);
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        frame.setBounds(bounds);
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    public boolean hasFocusStateSpecified() {
        return true;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        return false;
    }

    @Override
    public void setAlpha(int alpha) {
        frame.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        frame.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
