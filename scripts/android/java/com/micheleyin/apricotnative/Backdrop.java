package com.micheleyin.apricotnative;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.AnimationUtils;

import java.util.LinkedHashMap;
import java.util.function.Supplier;

/**
 * Non-Classic launcher wallpapers drawn by {@link BananaBackgroundView}.
 * Classic returns false so the apricot grid paints as before.
 */
final class Backdrop {
    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint LINE = new Paint(Paint.ANTI_ALIAS_FLAG);
    static {
        LINE.setStyle(Paint.Style.STROKE);
        LINE.setStrokeCap(Paint.Cap.ROUND);
    }

    private static final java.util.Set<View> SHOWN =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final android.os.Handler MAIN =
            new android.os.Handler(android.os.Looper.getMainLooper());

    private static final LinkedHashMap<String, Object> MADE =
            new LinkedHashMap<String, Object>(16, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Entry<String, Object> e) {
                    return size() > 24;
                }
            };

    private Backdrop() {}

    static void watch(View v) {
        if (v != null) SHOWN.add(v);
    }

    static void redraw() {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            MAIN.post(Backdrop::redraw);
            return;
        }
        for (View v : SHOWN) v.invalidate();
    }

    /** @return true when this theme drew the background (skip apricot grid). */
    static boolean draw(View v, Canvas c) {
        String k = Themes.current(v.getContext());
        if (!ThemeIds.paintsBackdrop(k)) return false;
        SHOWN.add(v);
        int w = v.getWidth(), h = v.getHeight();
        if (w == 0 || h == 0) return true;
        float d = v.getResources().getDisplayMetrics().density;
        float[] f = BackgroundFlow.place(v);
        float ox = 0, oy = 0, fw = w / d, fh = h / d;
        if (f != null) {
            ox = f[0];
            oy = f[1];
            fw = f[2];
            fh = f[3];
        }
        paint(c, v.getContext(), k, ox, oy, fw, fh, w / d, h / d, d,
                AnimationUtils.currentAnimationTimeMillis() / 1000.0);
        return true;
    }

    /** Whether the background needs Choreographer frames. */
    static boolean moves(View v) {
        Context c = v.getContext();
        String k = Themes.current(c);
        if (ThemeIds.CLASSIC.equals(k)) return Motion.on();
        if (ThemeIds.GAMEART.equals(k) && GameArt.fading()) return true;
        if (!ThemeIds.backdropMoves(k)) return false;
        return Motion.on();
    }

    /** @return true to allow Classic apricot pop; false for other themes. */
    static boolean taps(View v, float x, float y) {
        return ThemeIds.CLASSIC.equals(Themes.current(v.getContext()));
    }

    static void paint(Canvas c, Context ctx, String k, float ox, float oy, float fw, float fh,
            float vw, float vh, float d, double t) {
        c.save();
        c.scale(d, d);
        c.translate(-ox, -oy);
        switch (ThemeIds.known(k)) {
            case ThemeIds.BLACK:
                FILL.setColor(0xFF000000);
                c.drawRect(ox, oy, ox + vw, oy + vh, FILL);
                break;
            case ThemeIds.PAPER:
                paper(c, ox, oy, vw, vh, d);
                break;
            case ThemeIds.CONTOURS:
                FILL.setColor(0xFF12171A);
                c.drawRect(0, 0, fw, fh, FILL);
                contours(c, fw, fh);
                break;
            case ThemeIds.GAMEART:
                GameArt.paint(c, ctx, ox, oy, vw, vh);
                break;
            case ThemeIds.CUSTOM:
                CustomTheme.paint(c, ctx, ox, oy, fw, fh, vw, vh);
                break;
            default:
                break;
        }
        c.restore();
    }

    private static void paper(Canvas c, float ox, float oy, float vw, float vh, float d) {
        FILL.setShader(made("dots", d, 0, 0, () -> {
            int px = Math.max(1, Math.round(22 * d));
            Bitmap tile = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFFCFC5B3);
            new Canvas(tile).drawCircle(px / 2f, px / 2f, 1.1f * d, p);
            BitmapShader dots = new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            Matrix m = new Matrix();
            m.setScale(1 / d, 1 / d);
            dots.setLocalMatrix(m);
            return dots;
        }));
        c.drawRect(ox, oy, ox + vw, oy + vh, FILL);
        FILL.setShader(null);
    }

    private static void contours(Canvas c, float fw, float fh) {
        Path[] rings = made("rings", fw, fh, 0, () -> rings(fw, fh));
        for (int i = 0; i < rings.length; i++) {
            boolean index = i % 5 == 4;
            LINE.setColor(index ? 0xFF35434B : 0xFF263037);
            LINE.setStrokeWidth(index ? 1.8f : 1.3f);
            c.drawPath(rings[i], LINE);
        }
    }

    private static Path[] rings(float fw, float fh) {
        Path blob = new Path();
        blob.moveTo(100, 0);
        blob.cubicTo(100, 48, 66, 98, 12, 102);
        blob.cubicTo(-44, 106, -98, 66, -104, 12);
        blob.cubicTo(-110, -46, -74, -96, -20, -104);
        blob.cubicTo(38, -112, 100, -58, 100, 0);
        blob.close();
        float sc = (float) Math.hypot(fw, fh) / 1100f, cx = fw * 0.52f, cy = fh * 0.572f;
        Path[] out = new Path[18];
        Matrix m = new Matrix();
        for (int i = 0; i < out.length; i++) {
            m.reset();
            m.postScale((0.30f + 0.34f * i) * sc, (0.30f + 0.34f * i) * sc);
            m.postRotate(6 * i);
            m.postTranslate(cx - 2 * i * sc, cy - 2 * i * sc);
            out[i] = new Path();
            blob.transform(m, out[i]);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static <T> T made(String what, float a, float b, float c2, Supplier<T> make) {
        String key = what + ':' + a + 'x' + b + 'x' + c2;
        Object o = MADE.get(key);
        if (o == null) {
            o = make.get();
            MADE.put(key, o);
        }
        return (T) o;
    }
}
