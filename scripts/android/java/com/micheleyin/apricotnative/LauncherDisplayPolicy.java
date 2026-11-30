package com.micheleyin.apricotnative;

import java.util.List;

/**
 * Selects only a device-owned display for the launcher's companion page.
 * Role rules live in {@link ScreenRole}; this class ranks candidates.
 */
final class LauncherDisplayPolicy {
    static final int NONE = ScreenRole.NONE;
    static final int DEVICE = ScreenRole.DEVICE;
    static final int TV = ScreenRole.TV;

    private LauncherDisplayPolicy() {}

    static int role(int type, boolean valid, boolean isPrivate, boolean productInfo,
            double inches, boolean clipOnSetup, boolean emulatorDisplay) {
        if (!valid) {
            return NONE;
        }
        return ScreenRole.of(type, isPrivate, productInfo, inches, clipOnSetup, emulatorDisplay);
    }

    /** Built-in (INTERNAL) wins over cable clip-ons and the emulator's extra display. */
    static Candidate select(List<Candidate> displays) {
        Candidate internal = null;
        Candidate cable = null;
        Candidate emulator = null;
        if (displays == null) {
            return null;
        }
        for (Candidate display : displays) {
            if (display == null || role(display.type, display.valid, display.isPrivate,
                    display.productInfo, display.inches, display.clipOnSetup,
                    display.emulatorDisplay) != DEVICE) {
                continue;
            }
            if (display.type == ScreenRole.INTERNAL) {
                if (internal == null) {
                    internal = display;
                }
            } else if (display.emulatorDisplay) {
                if (emulator == null) {
                    emulator = display;
                }
            } else if (cable == null) {
                cable = display;
            }
        }
        if (internal != null) {
            return internal;
        }
        if (cable != null) {
            return cable;
        }
        return emulator;
    }

    static final class Candidate {
        final int id;
        final int type;
        final boolean valid;
        final boolean isPrivate;
        final boolean productInfo;
        final double inches;
        final boolean clipOnSetup;
        final boolean emulatorDisplay;

        Candidate(int id, int type, boolean valid, boolean isPrivate, boolean productInfo,
                double inches, boolean clipOnSetup, boolean emulatorDisplay) {
            this.id = id;
            this.type = type;
            this.valid = valid;
            this.isPrivate = isPrivate;
            this.productInfo = productInfo;
            this.inches = inches;
            this.clipOnSetup = clipOnSetup;
            this.emulatorDisplay = emulatorDisplay;
        }
    }
}
