package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.InputDevice;

/** Launcher + game preferences for controller chords, profiles, and touch controls. */
final class ControllerPrefs {
    private static final String FILE = "apricot_controls";

    private ControllerPrefs() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    @SuppressWarnings("deprecation")
    private static SharedPreferences profilePrefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_MULTI_PROCESS);
    }

    static ControllerSetup setup(Context c, InputDevice device) {
        String key = "setup:" + ControllerSetup.modelKey(
                device.getVendorId(), device.getProductId(), device.getName());
        return ControllerSetup.decode(profilePrefs(c).getString(key, null), device.getName(),
                device.getVendorId());
    }

    static void setup(Context c, InputDevice device, ControllerSetup setup) {
        String key = "setup:" + ControllerSetup.modelKey(
                device.getVendorId(), device.getProductId(), device.getName());
        profilePrefs(c).edit().putString(key, setup.encode()).apply();
    }

    static int panelPad(Context c) {
        return PadPanel.open(prefs(c).getInt("panel_pad", PadPanel.OPEN_BOTH));
    }

    static void panelPad(Context c, int how) {
        prefs(c).edit().putInt("panel_pad", PadPanel.open(how)).apply();
    }

    static String panelPadLabel(Context c) {
        return PadPanel.OPEN_NAMES[panelPad(c)];
    }

    static int gyroSource(Context c) {
        return GyroSource.preference(profilePrefs(c).getInt("gyro_source",
                GyroSource.CONTROLLER_FIRST));
    }

    static void gyroSource(Context c, int source) {
        profilePrefs(c).edit().putInt("gyro_source", GyroSource.preference(source)).apply();
    }

    /** Android key code that taps FN / opens the pause menu; 0 = unset. */
    static int quickKey(Context c) {
        return prefs(c).getInt("quick_key", 0);
    }

    static void quickKey(Context c, int keyCode) {
        prefs(c).edit().putInt("quick_key", Math.max(0, keyCode)).apply();
    }

    /** Touch controls: 0 Auto, 1 On, 2 Off (Peanuts MODE_*). */
    static final int TOUCH_AUTO = 0, TOUCH_ON = 1, TOUCH_OFF = 2;
    static final String[] TOUCH_NAMES = {"Auto", "On", "Off"};

    static int touchMode(Context c) {
        int m = prefs(c).getInt("touch_mode", TOUCH_AUTO);
        return m >= 0 && m < TOUCH_NAMES.length ? m : TOUCH_AUTO;
    }

    static void touchMode(Context c, int mode) {
        if (mode < 0 || mode >= TOUCH_NAMES.length) mode = TOUCH_AUTO;
        prefs(c).edit().putInt("touch_mode", mode).apply();
    }

    static String touchModeName(int mode) {
        return TOUCH_NAMES[mode >= 0 && mode < TOUCH_NAMES.length ? mode : TOUCH_AUTO];
    }

    /** Value written into settings.toml {@code touch_controls} for the Rust host. */
    static String touchControlsToml(int mode) {
        if (mode == TOUCH_OFF) return "false";
        if (mode == TOUCH_ON) return "true";
        return "auto";
    }
}
