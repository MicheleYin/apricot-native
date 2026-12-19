package com.micheleyin.apricotnative;

public final class GyroSourceTest {
    public static void main(String[] args) {
        controllerIsPreferredByDefaultAndFallsBackToPhone();
        phonePreferenceFallsBackToController();
        missingSourcesAreReported();
        invalidPreferencesUseTheDefault();
        System.out.println("GyroSourceTest: ok");
    }

    private static void controllerIsPreferredByDefaultAndFallsBackToPhone() {
        equal(GyroSource.CONTROLLER_FIRST,
                GyroSource.activeSource(GyroSource.CONTROLLER_FIRST, true, true));
        equal(GyroSource.PHONE_FIRST,
                GyroSource.activeSource(GyroSource.CONTROLLER_FIRST, false, true));
    }

    private static void phonePreferenceFallsBackToController() {
        equal(GyroSource.PHONE_FIRST,
                GyroSource.activeSource(GyroSource.PHONE_FIRST, true, true));
        equal(GyroSource.CONTROLLER_FIRST,
                GyroSource.activeSource(GyroSource.PHONE_FIRST, true, false));
    }

    private static void missingSourcesAreReported() {
        equal(GyroSource.NONE,
                GyroSource.activeSource(GyroSource.CONTROLLER_FIRST, false, false));
    }

    private static void invalidPreferencesUseTheDefault() {
        equal(GyroSource.CONTROLLER_FIRST, GyroSource.preference(-1));
        equal("Controller first · phone fallback", GyroSource.label(99));
    }

    private static void equal(Object expected, Object actual) {
        if (expected == null ? actual == null : expected.equals(actual)) return;
        throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
