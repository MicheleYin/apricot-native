package com.micheleyin.apricotnative;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.animation.LinearInterpolator;
import android.widget.ProgressBar;

/** Peanuts-style 6 dp banana progress strip for build progress. */
final class Strip {
    private Strip() {
    }

    static ProgressBar card(Context context) {
        return of(context, PocketUi.outlineColor(context), false);
    }

    static ProgressBar of(Context context, int trackColor, boolean indeterminate) {
        ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(indeterminate);
        GradientDrawable fill = (GradientDrawable) PocketUi.round(context,
                PocketUi.bananaDeepColor(context), 3, 0, 0);
        LayerDrawable layers = new LayerDrawable(new Drawable[] {
                PocketUi.round(context, trackColor, 3, 0, 0),
                new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL)
        });
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        bar.setProgressDrawable(layers);
        bar.setIndeterminateDrawable(new Sweep(trackColor, PocketUi.bananaDeepColor(context),
                PocketUi.dp(context, 6)));
        bar.setMinHeight(PocketUi.dp(context, 6));
        bar.setMaxHeight(PocketUi.dp(context, 6));
        return bar;
    }

    static final class Sweep extends Drawable implements Animatable {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lit = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int height;
        private final int fillColor;
        private final RectF rect = new RectF();
        private final Path clip = new Path();
        private final Matrix shift = new Matrix();
        private ValueAnimator animator;
        private LinearGradient gradient;
        private float gradientBand;
        private float position = 0.5f;

        Sweep(int trackColor, int fillColor, int heightPx) {
            track.setColor(trackColor);
            lit.setColor(alpha(fillColor, 0.3f));
            this.fillColor = fillColor;
            height = heightPx;
        }

        private static int alpha(int color, float amount) {
            return (Math.round(Color.alpha(color) * amount) << 24) | (color & 0x00FFFFFF);
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect bounds = getBounds();
            float h = Math.min(height, bounds.height());
            float top = bounds.centerY() - h / 2f;
            float radius = h / 2f;
            float width = bounds.width();
            float band = width * 0.45f;
            float x0 = bounds.left - band + position * (width + band);
            rect.set(bounds.left, top, bounds.right, top + h);
            canvas.drawRoundRect(rect, radius, radius, track);
            canvas.drawRoundRect(rect, radius, radius, lit);
            if (gradient == null || gradientBand != band) {
                gradient = new LinearGradient(0, 0, band, 0,
                        new int[] {alpha(fillColor, 0f), fillColor, alpha(fillColor, 0f)},
                        null, Shader.TileMode.CLAMP);
                gradientBand = band;
                light.setShader(gradient);
            }
            shift.setTranslate(x0, 0);
            gradient.setLocalMatrix(shift);
            canvas.save();
            clip.reset();
            clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
            canvas.clipPath(clip);
            canvas.drawRect(rect, light);
            canvas.restore();
        }

        @Override
        public int getIntrinsicHeight() {
            return height;
        }

        @Override
        public void setAlpha(int alpha) {
            track.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
            track.setColorFilter(filter);
            lit.setColorFilter(filter);
            light.setColorFilter(filter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public void start() {
            if (isRunning()) return;
            if (!ValueAnimator.areAnimatorsEnabled()) {
                position = 0.5f;
                invalidateSelf();
                return;
            }
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1500);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(value -> {
                position = (float) value.getAnimatedValue();
                invalidateSelf();
            });
            animator.start();
        }

        @Override
        public void stop() {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
        }

        @Override
        public boolean isRunning() {
            return animator != null && animator.isRunning();
        }
    }
}
