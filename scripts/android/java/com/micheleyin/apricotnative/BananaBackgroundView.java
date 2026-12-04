package com.micheleyin.apricotnative;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

/**
 * Orchard Mist wallpaper: faint tilted apricot grid that drifts; tap pops a mark.
 */
final class BananaBackgroundView extends View implements Choreographer.FrameCallback {
    private static final long POP_MS = 260, RESPAWN_MS = 5000, GROW_MS = 380;
    private static final int SHARDS = 7;
    private static final long MIN_FRAME_NS = 15_000_000L;

    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint shard = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final int baseAlpha;
    private final java.util.HashMap<Long, Long> popped = new java.util.HashMap<>();
    private Bitmap banana;
    private boolean wanted, attached, posted;
    private long lastNs;
    private double phase;
    private Runnable onPop;

    BananaBackgroundView(Context c) {
        super(c);
        density = getResources().getDisplayMetrics().density;
        boolean night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        baseAlpha = night ? 40 : 72;
        paint.setAlpha(baseAlpha);
        shard.setColor(PocketUi.bananaDeepColor(c));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        // Tap pops a banana; never take D-pad / keyboard focus from the library grid.
        setClickable(true);
        setFocusable(false);
        setFocusableInTouchMode(false);
    }

    void setRunning(boolean on) {
        wanted = on;
        update();
    }

    void setOnPop(Runnable r) {
        onPop = r;
    }

    private boolean running() {
        return wanted && attached && ValueAnimator.areAnimatorsEnabled()
                && Backdrop.moves(this);
    }

    private void update() {
        boolean run = running();
        if (run && !posted) {
            lastNs = 0;
            posted = true;
            Choreographer.getInstance().postFrameCallback(this);
        } else if (!run && posted) {
            posted = false;
            Choreographer.getInstance().removeFrameCallback(this);
        }
    }

    @Override public void doFrame(long nowNs) {
        posted = false;
        if (!running()) return;
        if (lastNs == 0) lastNs = nowNs;
        long dt = nowNs - lastNs;
        if (dt >= MIN_FRAME_NS) {
            phase += Math.min(dt, 100_000_000L) / 1e9;
            lastNs = nowNs;
            invalidate();
        }
        posted = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        update();
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        update();
        super.onDetachedFromWindow();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN
                && popAt(event.getX(), event.getY())) {
            return true;
        }
        return super.onTouchEvent(event);
    }

    boolean popAt(float x, float y) {
        if (!Backdrop.taps(this, x, y)) return false;
        double[] drift = BackgroundFlow.drift(this, BananaGrid.GRID_DEG,
                BananaGrid.SPEED_X_DP, BananaGrid.SPEED_Y_DP);
        double wx = drift != null ? drift[0] : phase * BananaGrid.SPEED_X_DP * density;
        double wy = drift != null ? drift[1] : phase * BananaGrid.SPEED_Y_DP * density;
        long k = BananaGrid.hit(x, y, getWidth(), getHeight(), wx, wy, density);
        if (k == BananaGrid.NONE) return false;
        long now = SystemClock.uptimeMillis();
        Long at = popped.get(k);
        if (at != null && now - at < RESPAWN_MS + GROW_MS) return false;
        popped.put(k, now);
        invalidate();
        if (!running()) postInvalidateDelayed(RESPAWN_MS + GROW_MS);
        Haptics.play(this, Haptics.Word.TICK);
        if (onPop != null) onPop.run();
        return true;
    }

    private Bitmap banana() {
        if (banana == null) {
            int px = Math.max(1, Math.round(BananaGrid.TILE_DP * density));
            // Brand apricot mark (traced/baked PNG); fall back to legacy vector id.
            int id = getResources().getIdentifier("ic_apricot", "drawable",
                    getContext().getPackageName());
            if (id == 0) {
                id = getResources().getIdentifier("ic_banana", "drawable",
                        getContext().getPackageName());
            }
            banana = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            if (id != 0) {
                Drawable d = getContext().getDrawable(id);
                if (d != null) {
                    d.setBounds(0, 0, px, px);
                    d.draw(new Canvas(banana));
                }
            }
        }
        return banana;
    }

    private void drawBanana(Canvas canvas, Bitmap b, float half, Long at, long now, boolean odd) {
        float scale = 1f, alpha = 1f, burst = -1f;
        if (at != null) {
            long age = now - at;
            boolean anim = ValueAnimator.areAnimatorsEnabled();
            if (age < POP_MS && anim) {
                float t = age / (float) POP_MS, e = 1f - (1f - t) * (1f - t);
                scale = 1f + 0.45f * e;
                alpha = 1f - t;
                burst = e;
            } else if (age < RESPAWN_MS || (!anim && age < RESPAWN_MS + GROW_MS)) {
                return;
            } else {
                float t = Math.min(1f, (age - RESPAWN_MS) / (float) GROW_MS);
                float o = t - 1f;
                scale = Math.max(0f, 1f + 2.2f * o * o * o + 1.2f * o * o);
                alpha = Math.min(1f, t * 2f);
            }
        }
        if (burst >= 0) {
            float reach = BananaGrid.HIT_DP * density * 1.3f * burst;
            float r = 3.2f * density * (1f - burst * 0.6f);
            shard.setAlpha((int) (Math.min(255, baseAlpha * 3) * (1f - burst)));
            for (int s = 0; s < SHARDS; s++) {
                double a = s * 2 * Math.PI / SHARDS + 0.4;
                canvas.drawCircle((float) Math.cos(a) * reach, (float) Math.sin(a) * reach, r, shard);
            }
        }
        paint.setAlpha(Math.round(baseAlpha * alpha));
        canvas.save();
        canvas.rotate(odd ? 28f : -8f);
        canvas.scale(scale, scale);
        canvas.drawBitmap(b, -half, -half, paint);
        canvas.restore();
        paint.setAlpha(baseAlpha);
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (Backdrop.draw(this, canvas)) return;
        Bitmap b = banana();
        float step = BananaGrid.STEP_DP * density, row = BananaGrid.ROW_DP * density;
        float half = b.getWidth() / 2f;
        double[] drift = BackgroundFlow.drift(this, BananaGrid.GRID_DEG,
                BananaGrid.SPEED_X_DP, BananaGrid.SPEED_Y_DP);
        double wx = drift != null ? drift[0] : phase * BananaGrid.SPEED_X_DP * density;
        double wy = drift != null ? drift[1] : phase * BananaGrid.SPEED_Y_DP * density;
        int shiftC = (int) Math.floor(wx / step), shiftR = (int) Math.floor(wy / (2 * row));
        float cx = w / 2f, cy = h / 2f, reach = (float) Math.hypot(w, h) / 2f + step;
        int cols = (int) Math.ceil(reach / step) + 1;
        int rows = 2 * ((int) Math.ceil(reach / row / 2) + 1);
        long now = SystemClock.uptimeMillis();
        if (!popped.isEmpty()) {
            popped.values().removeIf(at -> now - at >= RESPAWN_MS + GROW_MS);
        }
        canvas.save();
        canvas.rotate(BananaGrid.GRID_DEG, cx, cy);
        for (int r = -rows; r <= rows; r++) {
            int rowId = r - 2 * shiftR - 1;
            for (int c = -cols; c <= cols; c++) {
                int colId = c - shiftC - 1;
                canvas.save();
                canvas.translate(cx + (float) BananaGrid.centreX(rowId, colId, step, wx),
                        cy + (float) BananaGrid.centreY(rowId, row, wy));
                drawBanana(canvas, b, half,
                        popped.isEmpty() ? null : popped.get(BananaGrid.key(rowId, colId)),
                        now, BananaGrid.odd(rowId));
                canvas.restore();
            }
        }
        canvas.restore();
    }
}
