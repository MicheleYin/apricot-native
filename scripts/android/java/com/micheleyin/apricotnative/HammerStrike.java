package com.micheleyin.apricotnative;

/**
 * Pure strike timing for {@link Hammer} (lift / hold / fall / settle). Kept free of
 * {@code android.*} so JDK tests cover angle and give without android.jar.
 */
final class HammerStrike {
    private HammerStrike() {}

    /** Head turn about the handle end at strike phase {@code t} (0..1), degrees. */
    static float angle(float t) {
        if (t < 0.24f) return 0;
        if (t < 0.58f) return -36f * ease(0.45f, 0f, 0.55f, 1f, (t - 0.24f) / 0.34f);
        if (t < 0.66f) return -36f - 3f * ease(0f, 0f, 0.58f, 1f, (t - 0.58f) / 0.08f);
        if (t < 0.75f) return -39f + 39f * ease(0.75f, 0f, 1f, 0.45f, (t - 0.66f) / 0.09f);
        return 0;
    }

    /** Anvil / hammer give at the blow, in 24-grid units. */
    static float give(float t) {
        if (t < 0.745f || t >= 0.82f) return 0;
        if (t < 0.76f) return 0.7f * (t - 0.745f) / 0.015f;
        return 0.7f * (1f - ease(0.25f, 0.1f, 0.25f, 1f, (t - 0.76f) / 0.06f));
    }

    /**
     * Cubic PathInterpolator approximation (unit x→y) matching Android's
     * {@code PathInterpolator(x1,y1,x2,y2)} for monotone control points.
     */
    static float ease(float x1, float y1, float x2, float y2, float t) {
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        float u = t;
        for (int i = 0; i < 6; i++) {
            float x = bezier(u, x1, x2) - t;
            float dx = bezierDeriv(u, x1, x2);
            if (Math.abs(dx) < 1e-6f) break;
            u -= x / dx;
            if (u < 0f) u = 0f;
            else if (u > 1f) u = 1f;
        }
        return bezier(u, y1, y2);
    }

    private static float bezier(float t, float c1, float c2) {
        float o = 1f - t;
        return 3f * o * o * t * c1 + 3f * o * t * t * c2 + t * t * t;
    }

    private static float bezierDeriv(float t, float c1, float c2) {
        float o = 1f - t;
        return 3f * o * o * c1 + 6f * o * t * (c2 - c1) + 3f * t * t * (1f - c2);
    }
}
