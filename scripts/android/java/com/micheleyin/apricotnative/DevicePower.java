package com.micheleyin.apricotnative;

import java.util.Locale;

/** Battery draw and time left, from the numbers a phone or sysfs can report. */
final class DevicePower {
    private DevicePower() {}

    /**
     * Watts drawn now. {@code current} may be microamps or milliamps; phones
     * disagree. {@code voltageMv} is millivolts. NaN when either reading is missing.
     */
    static float watts(int current, int voltageMv) {
        if (current == 0 || voltageMv <= 0) return Float.NaN;
        float amps = Math.abs(current) > 10_000 ? Math.abs(current) / 1_000_000f
                : Math.abs(current) / 1_000f;
        return amps * (voltageMv / 1000f);
    }

    /** Minutes left from remaining charge (µAh) and draw (µA or mA). */
    static Integer minutesLeft(long chargeUah, int current) {
        if (chargeUah <= 0L || current == 0) return null;
        float microamps = Math.abs(current) > 10_000 ? Math.abs(current) : Math.abs(current) * 1000f;
        if (microamps < 1f) return null;
        int minutes = Math.round(chargeUah * 60f / microamps);
        return minutes > 0 ? minutes : null;
    }

    /** Minutes left from energy (µWh) and power (µW). */
    static Integer minutesFromEnergy(long energyUwh, long powerUw) {
        if (energyUwh <= 0L || powerUw <= 0L) return null;
        int minutes = (int) Math.round(energyUwh * 60.0 / powerUw);
        return minutes > 0 ? minutes : null;
    }

    static String wattsLabel(float watts) {
        if (Float.isNaN(watts) || watts <= 0f) return null;
        return String.format(Locale.US, "%.1f W", watts);
    }

    static String timeLeftLabel(Integer minutes) {
        if (minutes == null || minutes <= 0) return null;
        if (minutes < 60) return minutes + " min left";
        int hours = minutes / 60;
        int rest = minutes % 60;
        return rest == 0 ? hours + " h left" : hours + " h " + rest + " min left";
    }
}
