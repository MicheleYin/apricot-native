package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.Dialog;
import android.app.Presentation;
import android.content.Context;
import android.graphics.Color;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Blank device-owned screens while a long build runs (Peanuts {@code ScreensOff}).
 * True black + minimum brightness so OLED pixels rest; the device stays awake
 * (sleep would slow the build). Tap any covered screen, Back, or a pad key to
 * restore. Never covers a TV / cast ({@link ScreenRole#DEVICE} only).
 */
final class ScreensOff {
    private static final String TAG = "ApricotNative";
    private static final List<Dialog> shown = new ArrayList<>();
    private static Runnable afterHide;

    private ScreensOff() {}

    static boolean on() {
        return !shown.isEmpty();
    }

    /** Called after a successful hide (tap / Back / build finished). */
    static void setAfterHide(Runnable r) {
        afterHide = r;
    }

    /** Cover the activity display and every other device-owned display. */
    static void show(Activity a) {
        if (a == null || on()) return;
        Dialog own = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        cover(own, true);
        shown.add(own);
        DisplayManager dm = a.getSystemService(DisplayManager.class);
        if (dm == null) return;
        int ownId;
        try {
            Display activityDisplay = a.getDisplay();
            ownId = activityDisplay != null ? activityDisplay.getDisplayId() : Display.DEFAULT_DISPLAY;
        } catch (RuntimeException e) {
            ownId = Display.DEFAULT_DISPLAY;
        }
        for (Display d : DisplayScreens.all(dm)) {
            if (!ScreensOffPolicy.coverableSecondary(DisplayScreens.role(a, d), d.isValid(),
                    d.getDisplayId(), ownId)) {
                continue;
            }
            try {
                Presentation p = new Presentation(a, d,
                        android.R.style.Theme_Black_NoTitleBar_Fullscreen);
                cover(p, false);
                shown.add(p);
            } catch (RuntimeException e) {
                Log.w(TAG, "screens off: display " + d.getDisplayId() + ": " + e);
            }
        }
    }

    static void hide() {
        if (shown.isEmpty()) return;
        List<Dialog> list = new ArrayList<>(shown);
        shown.clear();
        for (Dialog d : list) {
            try {
                d.dismiss();
            } catch (RuntimeException ignored) {
                // Activity already gone.
            }
        }
        if (afterHide != null) {
            try {
                afterHide.run();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static void cover(Dialog d, boolean hint) {
        Context c = d.getContext();
        FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(Color.BLACK);
        if (hint) {
            TextView t = new TextView(c);
            t.setText("The build goes on. Tap a screen to bring it back.");
            t.setTextColor(0xFF8A8A8A);
            t.setTextSize(16);
            t.setGravity(Gravity.CENTER);
            root.addView(t, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            new Handler(Looper.getMainLooper()).postDelayed(
                    () -> t.animate().alpha(0f).setDuration(600)
                            .withEndAction(() -> t.setVisibility(View.GONE)),
                    3000);
        }
        root.setOnClickListener(v -> hide());
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);
        root.setOnKeyListener((v, code, ev) -> {
            if (ev.getAction() == KeyEvent.ACTION_UP) {
                hide();
                return true;
            }
            return true;
        });
        d.setContentView(root);
        d.setCancelable(true);
        d.setOnCancelListener(x -> hide());
        Window w = d.getWindow();
        if (w != null) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF;
            lp.buttonBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_FULLSCREEN);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LOW_PROFILE);
        }
        try {
            d.show();
            root.requestFocus();
            SystemBars.hide(d.getWindow());
        } catch (RuntimeException e) {
            Log.w(TAG, "screens off: " + e);
        }
    }
}
