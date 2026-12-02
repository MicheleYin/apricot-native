package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.Locale;

/**
 * Custom theme (colour background v1): ground + accent + fill colour + dim.
 * Picture/import arrive later; paint fills the field for {@link Backdrop}.
 */
final class CustomTheme {
    static final String[] GROUNDS = {"charcoal", "midnight", "forest", "light"};
    static final int[] GROUND_BG = {0xFF0E0D0C, 0xFF0B1020, 0xFF0C1511, 0xFFF4F1EC};
    static final int[] GROUND_QUIET = {0xFFB8AFA3, 0xFFA9B4C8, 0xFFA6B8AD, 0xFF59606A};
    static final String[] ACCENTS = {
            "yellow", "orange", "coral", "pink", "violet", "blue", "cyan", "green", "lime", "silver"
    };
    static final int[] ACCENT_COLOURS = {
            0xFFFFD43B, 0xFFFF9F5A, 0xFFFF8A7A, 0xFFFF8FC8, 0xFFB9A4FF,
            0xFF8DB8FF, 0xFF6FD8E8, 0xFF8EDDB0, 0xFFCBE36A, 0xFFE4E0D8
    };
    static final int[] COLOURS = {
            0xFF2B3A55, 0xFF1F4E5F, 0xFF2F5D3A, 0xFF5C4A1E, 0xFF6B2E2E, 0xFF5A2D5E,
            0xFF3B3355, 0xFF3A3A3A, 0xFFC9D6E8, 0xFFE8D9C4, 0xFFD5E8D4, 0xFFF0D3DC
    };

    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);

    private CustomTheme() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("apricot_custom", Context.MODE_PRIVATE);
    }

    static String ground(Context c) {
        return known(prefs(c).getString("ground", GROUNDS[0]), GROUNDS);
    }

    static String accent(Context c) {
        return known(prefs(c).getString("accent", "cyan"), ACCENTS);
    }

    static int colour(Context c) {
        return prefs(c).getInt("colour", COLOURS[0]) | 0xFF000000;
    }

    static boolean light(Context c) {
        return "light".equals(ground(c));
    }

    static void ground(Context c, String g) {
        prefs(c).edit().putString("ground", known(g, GROUNDS)).apply();
        changed();
    }

    static void accent(Context c, String a) {
        prefs(c).edit().putString("accent", known(a, ACCENTS)).apply();
        changed();
    }

    static void colour(Context c, int colour) {
        prefs(c).edit().putInt("colour", colour).apply();
        changed();
    }

    static String style(String key) {
        return key.substring(0, 1).toUpperCase(Locale.ROOT) + key.substring(1);
    }

    static String known(String k, String[] all) {
        if (k != null) {
            for (String a : all) {
                if (a.equals(k)) return a;
            }
        }
        return all[0];
    }

    private static int groundIndex(Context c) {
        String g = ground(c);
        for (int i = 0; i < GROUNDS.length; i++) {
            if (GROUNDS[i].equals(g)) return i;
        }
        return 0;
    }

    static float dim(Context c) {
        return Math.max(least(c), prefs(c).getFloat("dim", 0.35f));
    }

    static float least(Context c) {
        int g = groundIndex(c);
        return Shade.least(colour(c), GROUND_BG[g], GROUND_QUIET[g]);
    }

    static void dim(Context c, float value) {
        prefs(c).edit().putFloat("dim", Math.max(0f, Math.min(0.95f, value))).apply();
        changed();
    }

    static void paint(Canvas c, Context ctx, float ox, float oy, float fw, float fh,
            float vw, float vh) {
        int g = groundIndex(ctx);
        int ground = GROUND_BG[g];
        FILL.setColor(ground);
        c.drawRect(ox, oy, ox + vw, oy + vh, FILL);
        float a = dim(ctx);
        int fill = Shade.blend(colour(ctx), ground, a);
        FILL.setColor(fill);
        c.drawRect(ox, oy, ox + vw, oy + vh, FILL);
    }

    private static void changed() {
        Backdrop.redraw();
    }
}
