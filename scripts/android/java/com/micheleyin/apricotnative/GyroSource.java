package com.micheleyin.apricotnative;

/** Global preference and source selection for the phone/controller motion sensors. */
final class GyroSource {
    static final int CONTROLLER_FIRST = 0;
    static final int PHONE_FIRST = 1;
    static final int NONE = -1;

    private GyroSource() {}

    static int preference(int value) {
        return value == PHONE_FIRST ? PHONE_FIRST : CONTROLLER_FIRST;
    }

    static int activeSource(int preference, boolean controllerAvailable, boolean phoneAvailable) {
        if (preference(preference) == PHONE_FIRST) {
            if (phoneAvailable) return PHONE_FIRST;
            return controllerAvailable ? CONTROLLER_FIRST : NONE;
        }
        if (controllerAvailable) return CONTROLLER_FIRST;
        return phoneAvailable ? PHONE_FIRST : NONE;
    }

    static String label(int preference) {
        return preference(preference) == PHONE_FIRST
                ? "Phone first · controller fallback"
                : "Controller first · phone fallback";
    }

    static String sourceName(int source) {
        if (source == CONTROLLER_FIRST) return "Controller";
        if (source == PHONE_FIRST) return "Phone";
        return "No motion source";
    }
}
