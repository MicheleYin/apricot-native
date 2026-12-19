package com.micheleyin.apricotnative;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.view.InputDevice;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Streams motion samples from connected controller sensors while gameplay is active. */
final class PadMotion {
    private static final int PERIOD_US = 5000;
    private static final int NINTENDO_VENDOR = 0x057e;

    private final Map<Integer, Pad> pads = new HashMap<>();
    private HandlerThread thread;
    private Handler handler;
    private boolean running;

    void sync() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        Set<Integer> connected = new HashSet<>();
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (device == null || device.isVirtual()
                    || !ControllerDiagnosticsModel.isControllerSource(device.getSources())) {
                continue;
            }
            connected.add(id);
            if (!pads.containsKey(id)) attach(device);
        }
        for (int id : new HashSet<>(pads.keySet())) {
            if (!connected.contains(id)) detach(id);
        }
    }

    void refresh(int deviceId) {
        detach(deviceId);
        sync();
    }

    void resume() {
        running = true;
        sync();
        for (Pad pad : pads.values()) register(pad);
    }

    void pause() {
        running = false;
        for (Pad pad : pads.values()) unregister(pad);
        Game.nativeClearControllerMotion(-1);
    }

    void release() {
        pause();
        for (int id : new HashSet<>(pads.keySet())) detach(id);
        if (thread != null) {
            thread.quitSafely();
            thread = null;
            handler = null;
        }
    }

    private void attach(InputDevice device) {
        SensorManager manager = device.getSensorManager();
        Sensor acceleration = manager == null ? null
                : manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        Sensor gyroscope = manager == null ? null
                : manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if (acceleration == null || gyroscope == null) {
            Log.i("ApricotNative", "Controller motion unavailable for " + device.getName()
                    + ": " + (gyroscope == null ? "no gyroscope" : "no accelerometer"));
            return;
        }
        Pad pad = new Pad(device.getId(), device.getVendorId(), device.getName(),
                manager, acceleration, gyroscope);
        pads.put(device.getId(), pad);
        if (running) register(pad);
    }

    private void detach(int deviceId) {
        Pad pad = pads.remove(deviceId);
        if (pad != null) unregister(pad);
        Game.nativeClearControllerMotion(deviceId);
    }

    private void register(Pad pad) {
        if (pad.registered) return;
        if (thread == null) {
            thread = new HandlerThread("controller motion");
            thread.start();
            handler = new Handler(thread.getLooper());
        }
        boolean acceleration = pad.manager.registerListener(
                pad, pad.acceleration, PERIOD_US, 0, handler);
        boolean gyroscope = pad.manager.registerListener(
                pad, pad.gyroscope, PERIOD_US, 0, handler);
        pad.registered = acceleration && gyroscope;
        if (!pad.registered) {
            pad.manager.unregisterListener(pad);
            pad.haveAcceleration = false;
            Log.w("ApricotNative", "Could not register both motion sensors for " + pad.name);
        }
    }

    private static void unregister(Pad pad) {
        if (!pad.registered) return;
        pad.registered = false;
        pad.manager.unregisterListener(pad);
        pad.haveAcceleration = false;
    }

    private static final class Pad implements SensorEventListener {
        final int deviceId;
        final int vendorId;
        final String name;
        final SensorManager manager;
        final Sensor acceleration;
        final Sensor gyroscope;
        final float[] accelerationValues = new float[3];
        boolean haveAcceleration;
        boolean registered;

        Pad(int deviceId, int vendorId, String name, SensorManager manager,
                Sensor acceleration, Sensor gyroscope) {
            this.deviceId = deviceId;
            this.vendorId = vendorId;
            this.name = name;
            this.manager = manager;
            this.acceleration = acceleration;
            this.gyroscope = gyroscope;
        }

        @Override
        public void onSensorChanged(SensorEvent event) {
            if (!registered) return;
            float direction = vendorId == NINTENDO_VENDOR ? -1f : 1f;
            if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
                accelerationValues[0] = direction * event.values[0] / -9.80665f;
                accelerationValues[1] = direction * event.values[1] / -9.80665f;
                accelerationValues[2] = event.values[2] / -9.80665f;
                haveAcceleration = true;
            } else if (event.sensor.getType() == Sensor.TYPE_GYROSCOPE
                    && haveAcceleration) {
                Game.nativeControllerMotion(deviceId,
                        accelerationValues[0], accelerationValues[1], accelerationValues[2],
                        (float) Math.toDegrees(direction * event.values[0]),
                        (float) Math.toDegrees(direction * event.values[1]),
                        (float) Math.toDegrees(event.values[2]));
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    }
}
