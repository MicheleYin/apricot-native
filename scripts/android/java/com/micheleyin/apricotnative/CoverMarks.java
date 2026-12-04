package com.micheleyin.apricotnative;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Cover state marks for Home: ready/build-needed checks, queued hourglass, and
 * the yellow {@link BuildPill} with animated {@link Hammer}.
 */
final class CoverMarks {
    private CoverMarks() {}

    /** Mark diameter for a cover of this size (dp): 24 at 150+, never under 18. */
    static int size(float coverDp) {
        return CoverMarksLayout.size(coverDp);
    }

    /** Top-right of the cover; inset ≈ mark/3. */
    static FrameLayout.LayoutParams place(Context c, int markDp) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, PocketUi.dp(c, markDp),
                Gravity.TOP | Gravity.END);
        int m = PocketUi.dp(c, Math.max(6, Math.round(markDp / 3f)));
        lp.setMargins(m, m, m, m);
        return lp;
    }

    static Drawable icon(Context c, String name, int color) {
        Drawable d = Icons.get(c, name, Icons.Ink.NORMAL);
        if (d == null) return null;
        d = d.mutate();
        d.setTint(color);
        return d;
    }

    static TextView newPill(Context c, int coverDp) {
        TextView pill = PocketUi.text(c, "NEW", Math.min(10, Math.max(8, coverDp * 0.38f)),
                PocketUi.onBananaColor(c), 800);
        pill.setIncludeFontPadding(false);
        int horizontal = PocketUi.dp(c, 7);
        int vertical = PocketUi.dp(c, 3);
        pill.setPadding(horizontal, vertical, horizontal, vertical);
        pill.setBackground(PocketUi.round(c, PocketUi.bananaColor(c), 10, 0, 0));
        pill.setElevation(PocketUi.dp(c, 1.5f));
        pill.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        int margin = PocketUi.dp(c, 7);
        params.setMargins(margin, margin, margin, margin);
        pill.setLayoutParams(params);
        return pill;
    }

    static ImageView round(Context context, int markDp, int fill, int stroke,
            String iconName, int iconColor) {
        android.graphics.drawable.GradientDrawable background =
                new android.graphics.drawable.GradientDrawable();
        background.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        background.setColor(fill);
        if (stroke != 0) {
            background.setStroke(Math.max(1, PocketUi.dp(context, 1)), stroke);
        }
        ImageView mark = new ImageView(context);
        mark.setBackground(background);
        mark.setImageDrawable(icon(context, iconName, iconColor));
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int inset = Math.round(PocketUi.dp(context, markDp) * 0.2f);
        mark.setPadding(inset, inset, inset, inset);
        mark.setElevation(PocketUi.dp(context, 1.5f));
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        mark.setLayoutParams(new FrameLayout.LayoutParams(
                PocketUi.dp(context, markDp), PocketUi.dp(context, markDp)));
        return mark;
    }

    /**
     * Queued mark: hourglass + {@code #n} on pale banana (same yellow family as
     * the build pill, not yet its turn).
     */
    static View queued(Context c, int markDp, int place) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        int h = PocketUi.dp(c, markDp);
        int pale = BuildPill.blend(PocketUi.bananaColor(c), 0xFFFFFFFF, 0.7f);
        v.setBackground(PocketUi.round(c, pale, markDp / 2f,
                PocketUi.bananaDeepColor(c), 1));
        v.setPadding(Math.round(h * 0.22f), 0, Math.round(h * (place > 0 ? 0.34f : 0.22f)), 0);
        v.setMinimumWidth(h);
        v.setElevation(PocketUi.dp(c, 1.5f));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ImageView glass = new ImageView(c);
        glass.setImageDrawable(icon(c, "hourglass", PocketUi.onBananaColor(c)));
        int g = Math.round(h * 0.62f);
        v.addView(glass, new LinearLayout.LayoutParams(g, g));
        if (place > 0) {
            TextView t = PocketUi.text(c, "#" + place, markDp * 0.5f,
                    PocketUi.onBananaColor(c), 800);
            t.setIncludeFontPadding(false);
            LinearLayout.LayoutParams lp = PocketUi.wrap();
            lp.leftMargin = Math.round(h * 0.08f);
            v.addView(t, lp);
        }
        v.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, h));
        return v;
    }

    /**
     * Active-build mark: yellow pill grown from the round corner mark, hammer +
     * percent fill. {@code percent} −1 = indeterminate (hammer only).
     */
    static final class BuildPill extends View {
        private final Hammer hammer;
        private final Drawable tool;
        private final Drawable check;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF r = new RectF();
        private final int h;
        private final int banana;
        private final int deep;
        private final int leaf;
        private final int onBanana;
        private final int edge;
        private int percent;
        private float grow = 1f;
        private float done;
        private ValueAnimator anim;

        BuildPill(Context c, int markDp, int percent, boolean edged) {
            super(c);
            h = PocketUi.dp(c, markDp);
            banana = PocketUi.bananaColor(context);
            deep = PocketUi.bananaDeepColor(context);
            leaf = PocketUi.leafColor(c);
            onBanana = PocketUi.onBananaColor(context);
            edge = edged ? onBanana : 0;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(1, PocketUi.dp(c, 1.5f)));
            stroke.setColor(onBanana);
            hammer = new Hammer(onBanana);
            hammer.setCallback(this);
            hammer.still(!Motion.on());
            tool = icon(c, "build", onBanana);
            check = icon(c, "check", 0xFFFFFFFF);
            text.setColor(onBanana);
            text.setTypeface(Typeface.create(Typeface.SANS_SERIF, 800, false));
            text.setTextSize(h * 0.46f);
            this.percent = percent < 0 ? -1 : Math.max(0, Math.min(100, percent));
            setElevation(PocketUi.dp(c, 1.5f));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setLayoutParams(new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, h));
        }

        /** Live percent (−1 = indeterminate / prepare). */
        void percent(int p) {
            int next = p < 0 ? -1 : Math.max(0, Math.min(100, p));
            if (next == percent) return;
            boolean wider = String.valueOf(Math.max(0, next)).length()
                    != String.valueOf(Math.max(0, percent)).length()
                    || (next < 0) != (percent < 0);
            percent = next;
            if (wider) requestLayout();
            invalidate();
        }

        void grow() {
            if (!Motion.on()) return;
            run(0f, 1f, 220, Motion.OUT, x -> grow = x);
        }

        void finish(Runnable after) {
            if (!Motion.on()) {
                grow = 0;
                done = 1;
                hammer.stop();
                requestLayout();
                invalidate();
                if (after != null) after.run();
                return;
            }
            run(1f, 0f, 180, Motion.IN, x -> {
                grow = x;
                done = 1f - x;
            });
            anim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator x) {
                    hammer.stop();
                    if (after != null) after.run();
                }
            });
        }

        private void run(float from, float to, int ms,
                android.view.animation.Interpolator in,
                java.util.function.Consumer<Float> set) {
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(from, to);
            anim.setDuration(ms);
            anim.setInterpolator(in);
            anim.addUpdateListener(x -> {
                set.accept((float) x.getAnimatedValue());
                requestLayout();
                invalidate();
            });
            set.accept(from);
            anim.start();
        }

        private float fullWidth() {
            float hs = h * 0.67f;
            float padL = h * 0.17f;
            float padR = h * 0.34f;
            float gap = h * 0.12f;
            return percent < 0 ? padL + hs + padL
                    : padL + hs + gap + text.measureText(percent + " %") + padR;
        }

        @Override protected void onMeasure(int w, int hh) {
            setMeasuredDimension(Math.round(h + (fullWidth() - h) * grow), h);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (Motion.on() && done == 0) hammer.start();
        }

        @Override protected void onDetachedFromWindow() {
            hammer.stop();
            if (anim != null) anim.cancel();
            super.onDetachedFromWindow();
        }

        @Override protected boolean verifyDrawable(Drawable who) {
            return who == hammer || super.verifyDrawable(who);
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth();
            r.set(0, 0, w, h);
            clip.reset();
            clip.addRoundRect(r, h / 2f, h / 2f, Path.Direction.CW);
            int save = c.save();
            c.clipPath(clip);
            c.drawColor(blend(banana, leaf, done));
            if (percent > 0 && done == 0) {
                fill.setColor(deep);
                c.drawRect(0, 0, w * percent / 100f, h, fill);
            }
            float hs = h * 0.67f;
            float padL = h * 0.17f;
            int a = Math.round(255 * grow);
            if (a > 0) {
                int top = Math.round((h - hs) / 2f);
                int left = Math.round(padL);
                hammer.setBounds(left, top, left + Math.round(hs), top + Math.round(hs));
                hammer.setAlpha(a);
                hammer.draw(c);
                if (percent >= 0) {
                    text.setAlpha(a);
                    Paint.FontMetrics fm = text.getFontMetrics();
                    String s = percent + " %";
                    c.drawText(s, w - h * 0.34f - text.measureText(s),
                            h / 2f - (fm.ascent + fm.descent) / 2f, text);
                }
            }
            Drawable mark = done > 0.5f ? check : tool;
            if (mark != null && grow < 1f) {
                int s = Math.round(h * 0.6f);
                int x = w - h + (h - s) / 2;
                int y = (h - s) / 2;
                mark.setBounds(x, y, x + s, y + s);
                mark.setAlpha(Math.round(255 * (1f - grow)));
                mark.draw(c);
            }
            c.restoreToCount(save);
            if (edge != 0) {
                float sw = stroke.getStrokeWidth() / 2f;
                r.set(sw, sw, w - sw, h - sw);
                c.drawRoundRect(r, h / 2f - sw, h / 2f - sw, stroke);
            }
        }

        static int blend(int x, int y, float t) {
            if (t <= 0) return x;
            if (t >= 1) return y;
            int r = Math.round(((x >> 16) & 255) + (((y >> 16) & 255) - ((x >> 16) & 255)) * t);
            int g = Math.round(((x >> 8) & 255) + (((y >> 8) & 255) - ((x >> 8) & 255)) * t);
            int b = Math.round((x & 255) + ((y & 255) - (x & 255)) * t);
            return 0xFF000000 | (r << 16) | (g << 8) | b;
        }
    }
}
