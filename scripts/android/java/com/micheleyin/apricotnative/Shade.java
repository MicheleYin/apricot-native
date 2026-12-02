package com.micheleyin.apricotnative;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import java.io.File;

/**
 * Picture helpers for Game art / Custom: read, blur, contrast dim, cover-draw.
 * Contrast math is JDK-testable via {@link #contrast} / {@link #blend} / {@link #least(int, int, int)}.
 */
final class Shade {
    static final double QUIET = 4.6;
    private static final int SAMPLE = 48;

    private Shade() {}

    static Bitmap read(File f, int max) {
        if (f == null || !f.isFile()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= max) {
            o.inSampleSize *= 2;
        }
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    static Bitmap fit(Bitmap b, int max) {
        int w = b.getWidth(), h = b.getHeight(), l = Math.max(w, h);
        if (l <= max) return b;
        return Bitmap.createScaledBitmap(b,
                Math.max(1, Math.round(w * (float) max / l)),
                Math.max(1, Math.round(h * (float) max / l)), true);
    }

    static Bitmap blurred(Bitmap src, int side, int radius) {
        Bitmap s = fit(src, side).copy(Bitmap.Config.ARGB_8888, true);
        int w = s.getWidth(), h = s.getHeight();
        int[] a = new int[w * h], b = new int[w * h];
        s.getPixels(a, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            box(a, b, w, h, radius, true);
            box(b, a, w, h, radius, false);
        }
        s.setPixels(a, 0, w, 0, 0, w, h);
        return s;
    }

    private static void box(int[] in, int[] out, int w, int h, int r, boolean rows) {
        int lines = rows ? h : w, len = rows ? w : h, n = 2 * r + 1;
        for (int line = 0; line < lines; line++) {
            int ra = 0, ga = 0, ba = 0;
            for (int i = -r; i <= r; i++) {
                int p = in[at(line, Math.min(len - 1, Math.max(0, i)), w, rows)];
                ra += (p >> 16) & 0xFF;
                ga += (p >> 8) & 0xFF;
                ba += p & 0xFF;
            }
            for (int i = 0; i < len; i++) {
                out[at(line, i, w, rows)] = 0xFF000000 | (ra / n) << 16 | (ga / n) << 8 | (ba / n);
                int add = in[at(line, Math.min(len - 1, i + r + 1), w, rows)];
                int drop = in[at(line, Math.max(0, i - r), w, rows)];
                ra += ((add >> 16) & 0xFF) - ((drop >> 16) & 0xFF);
                ga += ((add >> 8) & 0xFF) - ((drop >> 8) & 0xFF);
                ba += (add & 0xFF) - (drop & 0xFF);
            }
        }
    }

    private static int at(int line, int i, int w, boolean rows) {
        return rows ? line * w + i : i * w + line;
    }

    static float least(Bitmap picture, int ground, int quiet) {
        Bitmap s = fit(picture, SAMPLE);
        int w = s.getWidth(), h = s.getHeight();
        int[] px = new int[w * h];
        s.getPixels(px, 0, w, 0, 0, w, h);
        for (int step = 0; step <= 95; step++) {
            float a = step / 100f;
            boolean ok = true;
            for (int p : px) {
                if (contrast(blend(p, ground, a), quiet) < QUIET) {
                    ok = false;
                    break;
                }
            }
            if (ok) return a;
        }
        return 0.95f;
    }

    static float least(int colour, int ground, int quiet) {
        for (int step = 0; step <= 95; step++) {
            if (contrast(blend(colour, ground, step / 100f), quiet) >= QUIET) {
                return step / 100f;
            }
        }
        return 0.95f;
    }

    static int blend(int p, int over, float a) {
        int r = Math.round(((p >> 16) & 0xFF) * (1 - a) + ((over >> 16) & 0xFF) * a);
        int g = Math.round(((p >> 8) & 0xFF) * (1 - a) + ((over >> 8) & 0xFF) * a);
        int b = Math.round((p & 0xFF) * (1 - a) + (over & 0xFF) * a);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    static double contrast(int a, int b) {
        double la = lum(a), lb = lum(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double lum(int c) {
        return 0.2126 * lin((c >> 16) & 0xFF)
                + 0.7152 * lin((c >> 8) & 0xFF)
                + 0.0722 * lin(c & 0xFF);
    }

    private static double lin(int v) {
        double s = v / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    static void cover(Canvas c, Bitmap b, RectF dest, Paint p) {
        float bw = b.getWidth(), bh = b.getHeight();
        float s = Math.max(dest.width() / bw, dest.height() / bh);
        float cw = dest.width() / s, ch = dest.height() / s;
        Rect src = new Rect(
                Math.round((bw - cw) / 2), Math.round((bh - ch) / 2),
                Math.round((bw + cw) / 2), Math.round((bh + ch) / 2));
        c.drawBitmap(b, src, dest, p);
    }
}
