package com.micheleyin.apricotnative;

import java.util.Locale;

/** Battery draw and time left, from the numbers a phone or sysfs can report. */
final class DevicePower {
    private static final long MIN_DRAIN_SAMPLE_MS = 5 * 60_000L;
    private static final int MIN_DRAIN_DROP_PERCENT = 2;

    private DevicePower() {}

    static final class Reading {
        final float watts;
        final Integer minutesLeft;
        final boolean charging;
        final boolean full;

        Reading(float watts, Integer minutesLeft, boolean charging, boolean full) {
            this.watts = watts;
            this.minutesLeft = minutesLeft;
            this.charging = charging;
            this.full = full;
        }

        String timeLeftLabel() {
            if (charging) return full ? "Full" : "Charging";
            return DevicePower.timeLeftLabel(minutesLeft);
        }
    }

    static final class Meter {
        private float averageAmps = Float.NaN;
        private boolean hasChargingState;
        private boolean charging;
        private int baselineLevel = -1;
        private long baselineAtMs;

        Reading update(long current, int voltageMv, long chargeUah, int level,
                boolean charging, boolean full, long nowMs) {
            charging |= full;
            if (!hasChargingState || this.charging != charging) {
                averageAmps = Float.NaN;
                baselineLevel = validLevel(level) ? level : -1;
                baselineAtMs = nowMs;
                this.charging = charging;
                hasChargingState = true;
            } else if (validLevel(level)
                    && (baselineLevel < 0 || level > baselineLevel)) {
                baselineLevel = level;
                baselineAtMs = nowMs;
            }

            float sampleAmps = amps(current);
            if (!Float.isNaN(sampleAmps)) {
                averageAmps = Float.isNaN(averageAmps)
                        ? sampleAmps : averageAmps + (sampleAmps - averageAmps) * 0.3f;
            }

            Integer minutes = charging ? null : minutesLeft(chargeUah, averageAmps);
            if (!charging && minutes == null) {
                minutes = minutesLeftFromLevel(level, baselineLevel, baselineAtMs, nowMs);
            }
            return new Reading(watts(averageAmps, voltageMv), minutes, charging, full);
        }
    }

    /**
     * Watts drawn now. {@code current} may be microamps or milliamps; phones
     * disagree. {@code voltageMv} is millivolts. NaN when either reading is missing.
     */
    static float watts(int current, int voltageMv) {
        return watts(amps(current), voltageMv);
    }

    static float watts(float amps, int voltageMv) {
        if (!(amps > 0f) || voltageMv <= 0) return Float.NaN;
        return amps * (voltageMv / 1000f);
    }

    static float amps(long current) {
        if (current == 0L || current == Integer.MIN_VALUE || current == Long.MIN_VALUE) {
            return Float.NaN;
        }
        long magnitude = Math.abs(current);
        return magnitude < 20_000L ? magnitude / 1_000f : magnitude / 1_000_000f;
    }

    /** Minutes left from remaining charge (µAh) and draw (µA or mA). */
    static Integer minutesLeft(long chargeUah, int current) {
        return minutesLeft(chargeUah, amps(current));
    }

    static Integer minutesLeft(long chargeUah, float amps) {
        if (chargeUah <= 0L || !(amps > 0.02f)) return null;
        int minutes = Math.round(chargeUah / 1_000_000f / amps * 60f);
        return minutes > 0 ? minutes : null;
    }

    private static Integer minutesLeftFromLevel(int level, int fromLevel,
            long fromMs, long nowMs) {
        long elapsedMs = nowMs - fromMs;
        int drop = fromLevel - level;
        if (!validLevel(level) || !validLevel(fromLevel)
                || elapsedMs < MIN_DRAIN_SAMPLE_MS || drop < MIN_DRAIN_DROP_PERCENT) {
            return null;
        }
        float percentPerHour = drop * 3_600_000f / elapsedMs;
        int minutes = Math.round(level / percentPerHour * 60f);
        return minutes > 0 ? minutes : null;
    }

    private static boolean validLevel(int level) {
        return level >= 0 && level <= 100;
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
