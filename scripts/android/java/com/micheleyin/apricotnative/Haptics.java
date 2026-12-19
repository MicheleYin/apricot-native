package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;
import android.util.Log;
import android.view.InputDevice;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;

/**
 * Peanuts-style launcher haptics (TICK / CLICK / HEAVY / EDGE / DONE / REJECT).
 * Prefs: {@code pocket_ui} → {@code haptics_off}.
 */
final class Haptics {
    enum Word { TICK, CLICK, HEAVY, EDGE, DONE, REJECT }

    private static final long[] GAP_MS = {120, 60, 60, 250, 0, 300};
    private static final long AFTER_STRONG_MS = 150;
    private static final long[] lastAt = new long[GAP_MS.length];
    private static long lastStrongAt, quietUntil;
    private static boolean off, systemOff, light;
    private static boolean edgeArmed = true;
    private static Vibrator vibrator;
    private static Boolean primitives;

    private Haptics() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("pocket_ui", Context.MODE_PRIVATE);
    }

    static boolean hapticsOff(Context c) {
        return prefs(c).getBoolean("haptics_off", false);
    }

    static void setHapticsOff(Context c, boolean value) {
        prefs(c).edit().putBoolean("haptics_off", value).apply();
        off = value;
    }

    @SuppressWarnings("deprecation")
    static void refresh(Context c) {
        off = hapticsOff(c);
        try {
            systemOff = Settings.System.getInt(c.getContentResolver(),
                    Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0;
        } catch (RuntimeException e) {
            systemOff = false;
        }
        light = strained(c);
        if (vibrator == null) {
            try {
                VibratorManager m = (VibratorManager) c.getApplicationContext()
                        .getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                vibrator = m == null ? null : m.getDefaultVibrator();
            } catch (RuntimeException e) {
                vibrator = null;
            }
        }
    }

    static boolean strained(Context c) {
        try {
            PowerManager pm = c.getSystemService(PowerManager.class);
            if (pm != null && (pm.isPowerSaveMode()
                    || pm.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_SEVERE)) {
                return true;
            }
            AccessibilityManager am = c.getSystemService(AccessibilityManager.class);
            return am != null && am.isTouchExplorationEnabled();
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean enabled() {
        return !off;
    }

    static void quiet(long ms) {
        quietUntil = Math.max(quietUntil, SystemClock.uptimeMillis() + ms);
    }

    static void play(View v, Word w) {
        play(v, w, constant(w));
    }

    static void toggle(View v, boolean on) {
        Word w = on ? Word.CLICK : Word.TICK;
        play(v, w, Build.VERSION.SDK_INT >= 34
                ? (on ? HapticFeedbackConstants.TOGGLE_ON : HapticFeedbackConstants.TOGGLE_OFF)
                : constant(w));
    }

    private static int constant(Word w) {
        switch (w) {
            case TICK:
                return Build.VERSION.SDK_INT >= 34
                        ? HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                        : HapticFeedbackConstants.CLOCK_TICK;
            case CLICK:
                return HapticFeedbackConstants.VIRTUAL_KEY;
            case HEAVY:
                return HapticFeedbackConstants.LONG_PRESS;
            case EDGE:
                return HapticFeedbackConstants.TEXT_HANDLE_MOVE;
            case DONE:
                return HapticFeedbackConstants.CONFIRM;
            default:
                return HapticFeedbackConstants.REJECT;
        }
    }

    private static void play(View v, Word w, int viewConstant) {
        play(v, w, viewConstant, -1);
    }

    private static void play(View v, Word w, int viewConstant, int controllerDeviceId) {
        if (off || systemOff || v == null || Looper.myLooper() != Looper.getMainLooper()) return;
        boolean lightWord = w == Word.TICK || w == Word.EDGE;
        long now = SystemClock.uptimeMillis();
        if (lightWord && (light || now < quietUntil || now - lastStrongAt < AFTER_STRONG_MS)) {
            return;
        }
        int i = w.ordinal();
        if (now - lastAt[i] < GAP_MS[i]) return;
        lastAt[i] = now;
        if (!lightWord) lastStrongAt = now;
        if (controllerHaptic(v, w, controllerDeviceId)) return;
        if (v.isHapticFeedbackEnabled() && v.performHapticFeedback(viewConstant)) return;
        fallback(w);
    }

    private static boolean controllerHaptic(View view, Word word, int deviceId) {
        if (deviceId < 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false;
        InputDevice device = InputDevice.getDevice(deviceId);
        if (!Pads.isController(device)) return false;

        ControllerSetup setup = ControllerPrefs.setup(view.getContext(), device);
        if (setup.rumble == 0) return true;

        try {
            VibratorManager manager = device.getVibratorManager();
            Vibrator actuator = manager != null && manager.getVibratorIds().length > 0
                    ? manager.getDefaultVibrator() : null;
            if (actuator == null || !actuator.hasVibrator()) return false;
            long duration = word == Word.EDGE ? 32 : 20;
            int amplitude = actuator.hasAmplitudeControl()
                    ? Math.min(255, setup.rumble * 70)
                    : VibrationEffect.DEFAULT_AMPLITUDE;
            actuator.vibrate(VibrationEffect.createOneShot(duration, amplitude));
            return true;
        } catch (RuntimeException error) {
            Log.w("ApricotNative", "Could not vibrate controller for UI feedback", error);
            return false;
        }
    }

    private static void fallback(Word w) {
        Vibrator vib = vibrator;
        if (vib == null || !vib.hasVibrator()) return;
        try {
            if (primitives == null) {
                primitives = vib.areAllPrimitivesSupported(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                        VibrationEffect.Composition.PRIMITIVE_QUICK_RISE);
            }
            VibrationEffect e;
            if (Boolean.TRUE.equals(primitives) && w == Word.TICK) {
                e = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.4f).compose();
            } else if (Boolean.TRUE.equals(primitives) && w == Word.CLICK) {
                e = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.7f).compose();
            } else if (Boolean.TRUE.equals(primitives) && w == Word.EDGE) {
                e = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.5f).compose();
            } else if (Boolean.TRUE.equals(primitives) && w == Word.DONE) {
                e = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.5f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.8f, 40)
                        .compose();
            } else {
                e = VibrationEffect.createPredefined(
                        w == Word.HEAVY ? VibrationEffect.EFFECT_HEAVY_CLICK
                                : w == Word.REJECT ? VibrationEffect.EFFECT_DOUBLE_CLICK
                                : w == Word.TICK || w == Word.EDGE
                                        ? VibrationEffect.EFFECT_TICK
                                        : VibrationEffect.EFFECT_CLICK);
            }
            if (Build.VERSION.SDK_INT >= 33) {
                vib.vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH));
            } else {
                vib.vibrate(e);
            }
        } catch (RuntimeException ignored) {
        }
    }

    static void focusKey(View v, KeyEvent e) {
        int dir;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT: dir = View.FOCUS_LEFT; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: dir = View.FOCUS_RIGHT; break;
            case KeyEvent.KEYCODE_DPAD_UP: dir = View.FOCUS_UP; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: dir = View.FOCUS_DOWN; break;
            default: return;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN) {
            Motion.held(false);
            return;
        }
        boolean repeat = e.getRepeatCount() > 0;
        Motion.held(repeat);
        View to = v.focusSearch(dir);
        if (to == null || to == v) {
            if (edgeArmed) {
                edgeArmed = false;
                play(v, Word.EDGE, constant(Word.EDGE), e.getDeviceId());
            }
            return;
        }
        edgeArmed = true;
        if (!repeat) play(v, Word.TICK, constant(Word.TICK), e.getDeviceId());
    }

    static final View.OnKeyListener KEYS = (v, code, e) -> {
        focusKey(v, e);
        return false;
    };

    static void watch(View root) {
        if (root.isFocusable()) root.setOnKeyListener(KEYS);
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) watch(g.getChildAt(i));
        }
    }

    static View.OnClickListener on(Word w, View.OnClickListener l) {
        return v -> {
            play(v, w);
            if (l != null) l.onClick(v);
        };
    }
}
