package com.micheleyin.apricotnative;

import android.content.Context;
import android.hardware.input.InputManager;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;

/**
 * Whether a gamepad is connected (Peanuts {@code Pads}): used for touch-controls Auto
 * and launcher hints. USB / Bluetooth HID only — no custom pairing stack.
 */
final class Pads {
    private static InputManager.InputDeviceListener listener;
    private static Runnable onChange;

    private Pads() {}

    static boolean connected(Context c) {
        InputManager im = c.getSystemService(InputManager.class);
        if (im == null) return false;
        for (int id : im.getInputDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d != null && !d.isVirtual()
                    && (d.supportsSource(InputDevice.SOURCE_GAMEPAD)
                    || d.supportsSource(InputDevice.SOURCE_JOYSTICK))) {
                return true;
            }
        }
        return false;
    }

    /** Once a process; {@code change} runs on the main thread when a device comes or goes. */
    static void watch(Context app, Runnable change) {
        onChange = change;
        if (listener != null) return;
        InputManager im = app.getSystemService(InputManager.class);
        if (im == null) return;
        listener = new InputManager.InputDeviceListener() {
            @Override public void onInputDeviceAdded(int id) { notifyChange(); }
            @Override public void onInputDeviceRemoved(int id) { notifyChange(); }
            @Override public void onInputDeviceChanged(int id) { notifyChange(); }
        };
        im.registerInputDeviceListener(listener, new Handler(Looper.getMainLooper()));
    }

    private static void notifyChange() {
        if (onChange != null) onChange.run();
    }
}
