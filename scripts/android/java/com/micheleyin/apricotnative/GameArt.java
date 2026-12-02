package com.micheleyin.apricotnative;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Choreographer;

import java.io.File;

/**
 * Game art theme: focused pack {@code icon.png} fills the field, dimmed for text.
 */
final class GameArt {
    static final int FADE_MS = 320;
    private static final int GROUND = 0xFF0E0D0C, QUIET = 0xFFB8AFA3;

    interface Icons {
        File iconFor(String titleId);
        String latestTitleId();
    }

    private static final class Art {
        final String id;
        final Bitmap picture;
        Art(String id, Bitmap picture) {
            this.id = id;
            this.picture = picture;
        }
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final Paint BITMAP = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static volatile Icons icons;
    private static volatile String focused, loading;
    private static Art now, was;
    private static long fadeAt;

    private GameArt() {}

    static void setIcons(Icons source) {
        icons = source;
    }

    static void focus(String titleId) {
        if (titleId == null || titleId.isEmpty()) return;
        focused = titleId;
        Context c = Themes.appContext();
        if (c != null && ThemeIds.GAMEART.equals(Themes.current(c))) {
            want(c, focused);
        }
    }

    static boolean fading() {
        return was != null && SystemClock.uptimeMillis() - fadeAt < FADE_MS;
    }

    static void paint(Canvas c, Context ctx, float ox, float oy, float vw, float vh) {
        c.drawColor(GROUND);
        Art a = now;
        if (a == null && loading == null) {
            want(ctx.getApplicationContext(), focused);
        }
        RectF field = new RectF(ox, oy, ox + vw, oy + vh);
        long t = SystemClock.uptimeMillis() - fadeAt;
        Art w = was;
        if (w != null && t < FADE_MS && w.picture != null) {
            BITMAP.setAlpha(255);
            Shade.cover(c, w.picture, field, BITMAP);
        }
        if (a != null && a.picture != null) {
            BITMAP.setAlpha(w == null || t >= FADE_MS ? 255 : (int) (255f * t / FADE_MS));
            Shade.cover(c, a.picture, field, BITMAP);
        }
        BITMAP.setAlpha(255);
        if (t >= FADE_MS) was = null;
    }

    private static void want(Context c, String id) {
        String key = id == null ? "" : id;
        if (key.equals(loading) || (now != null && id != null && now.id.equalsIgnoreCase(id))) {
            return;
        }
        loading = key;
        new Thread(() -> {
            String tid = id;
            if (tid == null || tid.isEmpty()) {
                Icons src = icons;
                tid = src == null ? null : src.latestTitleId();
            }
            Bitmap b = tid == null ? null : make(tid);
            String done = tid;
            UI.post(() -> {
                if (!key.equals(loading)) return;
                loading = null;
                if (now != null && done != null && now.id.equalsIgnoreCase(done)
                        && now.picture != null) {
                    return;
                }
                was = now;
                now = new Art(done == null ? "" : done, b);
                fadeAt = Motion.on() && was != null ? SystemClock.uptimeMillis() : 0;
                if (fadeAt == 0) was = null;
                changed();
            });
        }, "apricot-game-art").start();
    }

    static Bitmap make(String titleId) {
        Icons src = icons;
        File icon = src == null ? null : src.iconFor(titleId);
        Bitmap raw = Shade.read(icon, 256);
        if (raw == null) return null;
        Bitmap b = Shade.blurred(raw, 256, 2);
        if (b == null) return null;
        float dim = Shade.least(b, GROUND, QUIET);
        new Canvas(b).drawColor((Math.round(dim * 255) << 24) | (GROUND & 0xFFFFFF));
        return b;
    }

    private static void changed() {
        Backdrop.redraw();
        if (was == null) return;
        Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() {
            @Override public void doFrame(long ns) {
                Backdrop.redraw();
                if (fading()) Choreographer.getInstance().postFrameCallback(this);
            }
        });
    }
}
