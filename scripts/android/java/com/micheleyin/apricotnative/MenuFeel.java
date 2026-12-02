package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.util.Log;

/**
 * In-game menu feel (Peanuts {@code MenuFeel}): a fine haptic tick on focus
 * steps and a firmer click on a choice. Optional soft tones are off by default.
 * Main thread only.
 */
final class MenuFeel {
    private MenuFeel() {}

    private static boolean ready;
    private static boolean haptics = true;
    private static boolean tonesOn;
    private static long lastMove;
    private static long lastOther;
    private static long lastTone = Long.MIN_VALUE;
    private static ToneGenerator toneGenerator;
    private static boolean toneUnavailable;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("pocket_ui", Context.MODE_PRIVATE);
    }

    static boolean haptics(Context context) {
        return !prefs(context).getBoolean("menu_haptics_off", false);
    }

    static boolean tones(Context context) {
        return prefs(context).getBoolean("menu_tones", false);
    }

    static void tones(Context context, boolean on) {
        prefs(context).edit().putBoolean("menu_tones", on).apply();
        tonesOn = on;
    }

    static void haptics(Context context, boolean on) {
        prefs(context).edit().putBoolean("menu_haptics_off", !on).apply();
        haptics = on;
    }

    /** Re-read prefs and launcher haptics gate when a menu opens. */
    static void refresh(Context context) {
        Haptics.refresh(context);
        haptics = haptics(context);
        tonesOn = tones(context);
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
        tone(view, ToneGenerator.TONE_PROP_BEEP);
    }

    /** Focus cannot go further that way. */
    static void edge(View view) {
        ready(view);
        if (haptics) Haptics.play(view, Haptics.Word.EDGE);
        tone(view, ToneGenerator.TONE_PROP_NACK);
    }

    /** A row pressed or a choice taken. */
    static void select(View view) {
        ready(view);
        lastOther = SystemClock.uptimeMillis();
        if (haptics) Haptics.play(view, Haptics.Word.CLICK);
        tone(view, ToneGenerator.TONE_PROP_ACK);
    }

    /** A menu opens. */
    static void open(View view) {
        if (view != null) refresh(view.getContext());
        lastOther = SystemClock.uptimeMillis();
    }

    /** A menu closes, or Back goes one step. */
    static void back(View view) {
        ready(view);
        tone(view, ToneGenerator.TONE_PROP_NACK);
    }

    static void watch(Window window, View root) {
        if (window == null || root == null) return;
        PadFocus.watch(window);
        ViewTreeObserver observer = window.getDecorView().getViewTreeObserver();
        ViewTreeObserver.OnGlobalFocusChangeListener listener = (previous, focused) -> {
            if (focused != null && focused != previous && contains(root, focused)) move(focused);
        };
        observer.addOnGlobalFocusChangeListener(listener);
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {}
            @Override public void onViewDetachedFromWindow(View view) {
                if (observer.isAlive()) observer.removeOnGlobalFocusChangeListener(listener);
            }
        });
    }

    static void release() {
        if (toneGenerator != null) {
            try {
                toneGenerator.release();
            } catch (RuntimeException error) {
                Log.w("PocketNative", "could not release in-game menu tones", error);
            }
            toneGenerator = null;
        }
        ready = false;
        lastTone = Long.MIN_VALUE;
        toneUnavailable = false;
    }

    private static boolean contains(View root, View child) {
        View current = child;
        while (current != null) {
            if (current == root) return true;
            ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
        return false;
    }

    private static void tone(View view, int tone) {
        if (!tonesOn || toneUnavailable || view == null) return;
        long now = SystemClock.uptimeMillis();
        if (lastTone != Long.MIN_VALUE && now - lastTone < 55) return;
        AudioManager audio = (AudioManager) view.getContext()
                .getSystemService(Context.AUDIO_SERVICE);
        if (audio == null || audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) return;
        if (toneGenerator == null) {
            try {
                toneGenerator = new ToneGenerator(AudioManager.STREAM_MUSIC, 14);
            } catch (RuntimeException error) {
                Log.w("PocketNative", "could not start in-game menu tones", error);
                toneUnavailable = true;
                return;
            }
        }
        lastTone = now;
        try {
            if (!toneGenerator.startTone(tone, 24)) {
                Log.w("PocketNative", "in-game menu tone was rejected");
                toneUnavailable = true;
            }
        } catch (RuntimeException error) {
            Log.w("PocketNative", "could not play an in-game menu tone", error);
            toneUnavailable = true;
        }
    }
}
