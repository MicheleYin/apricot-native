package com.micheleyin.apricotnative;

import android.content.Context;
import android.hardware.input.InputManager;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Whether a gamepad is connected (Peanuts {@code Pads}): used for touch-controls
 * Auto, launcher key bars, and glyph style. USB / Bluetooth HID only — no custom
 * pairing stack. Prefer an external pad over a handheld's built-in one when
 * choosing {@link #style}.
 */
final class Pads {
    private static InputManager.InputDeviceListener listener;
    private static final List<Runnable> onChange = new CopyOnWriteArrayList<>();

    private Pads() {}

    static boolean connected(Context c) {
        return pad(c) != null;
    }

    /** Glyph family of the pad in use ({@link PadGlyphs}). */
    static int style(Context c) {
        InputDevice d = pad(c);
        return d == null ? PadGlyphs.LETTERS : PadGlyphs.styleOf(d.getVendorId());
    }

    /** External gamepad/joystick first; otherwise the handheld's built-in pad. */
    static InputDevice pad(Context c) {
        InputManager im = c.getSystemService(InputManager.class);
        if (im == null) return null;
        InputDevice built = null;
        for (int id : im.getInputDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (!isController(d)) continue;
            if (d.isExternal()) return d;
            if (built == null) built = d;
        }
        return built;
    }

    static boolean isController(InputDevice device) {
        return device != null && !device.isVirtual()
                && (device.supportsSource(InputDevice.SOURCE_GAMEPAD)
                || device.supportsSource(InputDevice.SOURCE_JOYSTICK));
    }

    /**
     * Once a process for the listener; every registered change runs on the main
     * thread when a device comes, goes, or changes.
     */
    static void watch(Context app, Runnable change) {
        if (change != null && !onChange.contains(change)) onChange.add(change);
        if (listener != null) return;
        InputManager im = app.getSystemService(InputManager.class);
        if (im == null) return;
        listener = new InputManager.InputDeviceListener() {
            @Override public void onInputDeviceAdded(int id) { changed(); }
            @Override public void onInputDeviceRemoved(int id) { changed(); }
            @Override public void onInputDeviceChanged(int id) { changed(); }
        };
        im.registerInputDeviceListener(listener, new Handler(Looper.getMainLooper()));
    }

    private static void changed() {
        for (Runnable r : onChange) r.run();
    }
}
