package com.micheleyin.apricotnative;

public final class DevicePowerTest {
    public static void main(String[] args) {
        close(DevicePower.watts(2_000_000, 4000), 8.0f, "microamps");
        close(DevicePower.watts(-1500, 4000), 6.0f, "milliamps");
        check(Float.isNaN(DevicePower.watts(0, 4000)), "no current");
        check(DevicePower.minutesLeft(4_000_000L, 2_000_000) == 120, "two hours from µA");
        check(DevicePower.minutesFromEnergy(8_000_000L, 4_000_000L) == 120, "two hours from energy");
        check("8.0 W".equals(DevicePower.wattsLabel(8f)), "watts label");
        check("2 h left".equals(DevicePower.timeLeftLabel(120)), "hours");
        check("45 min left".equals(DevicePower.timeLeftLabel(45)), "minutes");
        System.out.println("DevicePowerTest ok");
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
