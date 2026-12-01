package com.micheleyin.apricotnative;

/**
 * Geometry for {@link BananaBackgroundView}: drifting tilted grid of apricot marks.
 * Plain Java so it can be unit-tested without Android.
 */
final class BananaGrid {
    private BananaGrid() {}

    static final float GRID_DEG = -14f;
    static final float TILE_DP = 76, STEP_DP = 124, ROW_DP = 96;
    static final float SPEED_X_DP = 9f, SPEED_Y_DP = 6f;
    static final float HIT_DP = 34;
    static final long NONE = Long.MIN_VALUE;

    static boolean odd(int row) {
        return (row & 1) == 0;
    }

    static long key(int row, int col) {
        return ((long) row << 32) | (col & 0xffffffffL);
    }

    static double centreX(int row, int col, float step, double wx) {
        return col * (double) step + (odd(row) ? step / 2.0 : 0) + wx;
    }

    static double centreY(int row, float rowPx, double wy) {
        return row * (double) rowPx + wy;
    }

    /** Banana under (x,y) in a w×h view, or {@link #NONE}. */
    static long hit(float x, float y, float w, float h, double wx, double wy, float density) {
        float step = STEP_DP * density, row = ROW_DP * density, reach = HIT_DP * density;
        double a = Math.toRadians(GRID_DEG), cos = Math.cos(a), sin = Math.sin(a);
        double dx = x - w / 2.0, dy = y - h / 2.0;
        double gx = dx * cos + dy * sin, gy = -dx * sin + dy * cos;
        int r0 = (int) Math.round((gy - wy) / row);
        long best = NONE;
        double bestD = reach * (double) reach;
        for (int r = r0 - 1; r <= r0 + 1; r++) {
            int c = (int) Math.round((gx - wx - (odd(r) ? step / 2.0 : 0)) / step);
            double ex = gx - centreX(r, c, step, wx), ey = gy - centreY(r, row, wy);
            double d = ex * ex + ey * ey;
            if (d <= bestD) {
                bestD = d;
                best = key(r, c);
            }
        }
        return best;
    }
}
