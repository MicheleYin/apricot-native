package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;

/**
 * In-game menu feel (Peanuts {@code MenuFeel}): a fine haptic tick on focus
 * steps and a firmer click on a choice. Optional soft tones are off by default.
 * Main thread only.
 */
final class MenuFeel {
    private MenuFeel() {}

    private static boolean ready;
    private static boolean haptics = true;
    private static long lastMove;
    private static long lastOther;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("pocket_ui", Context.MODE_PRIVATE);
    }

    static boolean haptics(Context context) {
        return !prefs(context).getBoolean("menu_haptics_off", false);
    }

    static void haptics(Context context, boolean on) {
        prefs(context).edit().putBoolean("menu_haptics_off", !on).apply();
        haptics = on;
    }

    /** Re-read prefs and launcher haptics gate when a menu opens. */
    static void refresh(Context context) {
        Haptics.refresh(context);
        haptics = haptics(context);
        ready = true;
    }

    private static void ready(View view) {
        if (!ready && view != null) refresh(view.getContext());
    }

    /** Focus moved one step. */
    static void move(View view) {
        ready(view);
        long now = SystemClock.uptimeMillis();
        boolean held = now - lastMove < 90;
        lastMove = now;
        if (held || now - lastOther < 150) return;
        if (haptics) Haptics.play(view, Haptics.Word.TICK);
    }

    /** Focus cannot go further that way. */
    static void edge(View view) {
        ready(view);
        if (haptics) Haptics.play(view, Haptics.Word.EDGE);
    }

    /** A row pressed or a choice taken. */
    static void select(View view) {
        ready(view);
        lastOther = SystemClock.uptimeMillis();
        if (haptics) Haptics.play(view, Haptics.Word.CLICK);
    }

    /** A menu opens. */
    static void open(View view) {
        if (view != null) refresh(view.getContext());
        lastOther = SystemClock.uptimeMillis();
    }

    /** A menu closes, or Back goes one step. */
    static void back(View view) {
        ready(view);
    }
}
