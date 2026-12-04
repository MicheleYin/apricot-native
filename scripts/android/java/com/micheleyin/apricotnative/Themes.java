package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.os.Bundle;
import android.util.TypedValue;

/**
 * Launcher themes (Settings › App › Theme). Classic is Orchard Mist.
 * Only the default process applies overlays — not {@code :game} / {@code :builder}.
 */
final class Themes {
    static final String CLASSIC = ThemeIds.CLASSIC;
    static final String[] ALL = ThemeIds.ALL;

    private static volatile String key;
    private static volatile Context app;

    private Themes() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("pocket_ui", Context.MODE_PRIVATE);
    }

    static Context appContext() {
        return app;
    }

    static String current(Context c) {
        String k = key;
        if (k == null) {
            k = ThemeIds.known(c == null ? null : prefs(c).getString("launcher_theme", CLASSIC));
            key = k;
        }
        return k;
    }

    /** Persist and apply for this process. Caller recreates visible UI. */
    static void choose(Context c, String next) {
        next = ThemeIds.known(next);
        if (c != null) {
            prefs(c).edit().putString("launcher_theme", next).apply();
        }
        key = next;
        if (c != null) {
            Context application = c.getApplicationContext();
            apply(application, application.getTheme());
        }
    }

    static String name(String k) { return ThemeIds.name(k); }
    static String line(String k) { return ThemeIds.line(k); }

    static String signature(Context c) {
        String k = current(c);
        if (!ThemeIds.CUSTOM.equals(k) || c == null) return k;
        return k + ":" + CustomTheme.ground(c) + ":" + CustomTheme.accent(c);
    }

    static boolean forcesLight(Context c) {
        String k = current(c);
        if (ThemeIds.CUSTOM.equals(k) && c != null) return CustomTheme.light(c);
        return ThemeIds.forcesLight(k);
    }

    /** Resolve a role from the context theme, else palette fallback. */
    static int colour(Context c, ThemeIds.Role role, boolean darkFallback) {
        String theme = current(c);
        if (role == null) {
            return ThemeIds.colour(ThemeIds.Role.TEXT, theme, darkFallback);
        }
        if (c == null) return ThemeIds.colour(role, theme, darkFallback);
        int resolved = resolveAttr(c, role.attr);
        return resolved != 0 ? resolved : ThemeIds.colour(role, theme, darkFallback);
    }

    static int colour(Context c, Resources.Theme t, ThemeIds.Role role, String key,
            boolean darkFallback) {
        if (role == null) role = ThemeIds.Role.TEXT;
        int resolved = resolveAttr(c, t, role.attr);
        return resolved != 0 ? resolved : ThemeIds.colour(role, key, darkFallback);
    }

    static void apply(Context c) {
        if (c != null) apply(c, c.getTheme());
    }

    static boolean apply(Context c, Resources.Theme t) {
        if (c == null || t == null) return false;
        return apply(c, t, current(c));
    }

    static boolean apply(Context c, Resources.Theme t, String k) {
        if (c == null || t == null) return false;
        k = ThemeIds.known(k);
        if (ThemeIds.CUSTOM.equals(k)) {
            int ground = id(c, "ApricotGround." + CustomTheme.style(CustomTheme.ground(c)), "style");
            String accentName = "ApricotAccent." + CustomTheme.style(CustomTheme.accent(c))
                    + (CustomTheme.light(c) ? "Light" : "Dark");
            int accent = id(c, accentName, "style");
            if (ground == 0 || accent == 0) {
                int fallback = id(c, "ApricotColors.Custom", "style");
                if (fallback == 0) return false;
                t.applyStyle(fallback, true);
                return true;
            }
            t.applyStyle(ground, true);
            t.applyStyle(accent, true);
            return true;
        }
        int colors = id(c, "ApricotColors." + ThemeIds.styleName(k), "style");
        if (colors == 0) return false;
        t.applyStyle(colors, true);
        return true;
    }

    /** ThemeStart: application theme + every launcher activity before onCreate. */
    static void start(Application application) {
        app = application;
        apply(application, application.getTheme());
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityPreCreated(Activity a, Bundle saved) {
                String name = a.getClass().getName();
                if (name.endsWith(".Game")) return;
                apply(a, a.getTheme());
            }
            @Override public void onActivityCreated(Activity a, Bundle s) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle o) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }

    private static int resolveAttr(Context c, String attrName) {
        return resolveAttr(c, c == null ? null : c.getTheme(), attrName);
    }

    private static int resolveAttr(Context c, Resources.Theme theme, String attrName) {
        if (c == null || theme == null) return 0;
        try {
            int attrId = id(c, attrName, "attr");
            if (attrId == 0) return 0;
            TypedValue value = new TypedValue();
            if (!theme.resolveAttribute(attrId, value, true)) return 0;
            if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return value.data;
            }
            if (value.resourceId != 0) {
                return c.getResources().getColor(value.resourceId, c.getTheme());
            }
        } catch (RuntimeException ignored) {
        }
        return 0;
    }

    static int id(Context c, String name, String type) {
        if (c == null) return 0;
        return c.getResources().getIdentifier(name, type, c.getPackageName());
    }

    /** Reset cached key (tests). */
    static void clearCacheForTests() {
        key = null;
    }
}
