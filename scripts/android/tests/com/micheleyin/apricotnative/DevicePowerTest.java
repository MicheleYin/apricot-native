package com.micheleyin.apricotnative;

public final class DevicePowerTest {
    public static void main(String[] args) {
        close(DevicePower.watts(2_000_000, 4000), 8.0f, "microamps");
        close(DevicePower.watts(-1500, 4000), 6.0f, "milliamps");
        close(DevicePower.watts(15_000, 4000), 60.0f, "milliamp range");
        check(Float.isNaN(DevicePower.watts(0, 4000)), "no current");
        check(DevicePower.minutesLeft(4_000_000L, 2_000_000) == 120, "two hours from µA");
        check(DevicePower.minutesFromEnergy(8_000_000L, 4_000_000L) == 120, "two hours from energy");
        check("8.0 W".equals(DevicePower.wattsLabel(8f)), "watts label");
        check("2 h left".equals(DevicePower.timeLeftLabel(120)), "hours");
        check("45 min left".equals(DevicePower.timeLeftLabel(45)), "minutes");
        meterSmoothsPowerAndEstimatesFromCharge();
        meterFallsBackToBatteryLevelTrend();
        System.out.println("DevicePowerTest ok");
    }

    private static void meterSmoothsPowerAndEstimatesFromCharge() {
        DevicePower.Meter meter = new DevicePower.Meter();
        DevicePower.Reading first = meter.update(
                2_000_000L, 4000, 4_000_000L, 80, false, false, 0L);
        close(first.watts, 8.0f, "initial battery power");
        check(first.minutesLeft == 120, "charge counter estimate");

        DevicePower.Reading smoothed = meter.update(
                4_000_000L, 4000, 4_000_000L, 80, false, false, 1000L);
        close(smoothed.watts, 10.4f, "smoothed battery power");

        DevicePower.Reading charging = meter.update(
                4_000_000L, 4000, 4_000_000L, 80, true, false, 1500L);
        close(charging.watts, 16.0f, "reset average when charging starts");
        check("Charging".equals(charging.timeLeftLabel()), "charging has no drain estimate");
    }

    private static void meterFallsBackToBatteryLevelTrend() {
        DevicePower.Meter meter = new DevicePower.Meter();
        meter.update(0L, 0, -1L, 80, false, false, 0L);
        DevicePower.Reading tooSoon = meter.update(
                0L, 0, -1L, 78, false, false, 299_999L);
        check(tooSoon.minutesLeft == null, "wait for a stable battery-level trend");

        DevicePower.Reading estimated = meter.update(
                0L, 0, -1L, 78, false, false, 300_000L);
        check(estimated.minutesLeft == 195, "estimate from 2% drain over 5 minutes");
    }

    private static void close(float actual, float expected, String message) {
        if (Float.isNaN(actual) || Math.abs(actual - expected) > 0.05f) {
            throw new AssertionError(message + ": " + actual);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
