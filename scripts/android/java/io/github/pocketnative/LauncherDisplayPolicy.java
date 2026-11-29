package io.github.pocketnative;

import java.util.List;

/** Selects only a device-owned display for the launcher's companion page. */
final class LauncherDisplayPolicy {
    static final int NONE = 0;
    static final int DEVICE = 1;

    private LauncherDisplayPolicy() {}

    static int role(boolean internal, boolean valid, boolean isPrivate, boolean emulatorDisplay) {
        if (!valid || isPrivate) {
            return NONE;
        }
        if (internal) {
            return DEVICE;
        }
        if (emulatorDisplay) {
            return DEVICE;
        }
        return NONE;
    }

    /** A built-in display always wins over an emulator's extra virtual display. */
    static Candidate select(List<Candidate> displays) {
        Candidate emulator = null;
        if (displays == null) {
            return null;
        }
        for (Candidate display : displays) {
            if (display == null || role(display.internal, display.valid, display.isPrivate, display.emulatorDisplay) != DEVICE) {
                continue;
            }
            if (display.internal) {
                return display;
            }
            if (emulator == null) {
                emulator = display;
            }
        }
        return emulator;
    }

    static final class Candidate {
        final int id;
        final boolean internal;
        final boolean valid;
        final boolean isPrivate;
        final boolean emulatorDisplay;

        Candidate(int id, boolean internal, boolean valid, boolean isPrivate, boolean emulatorDisplay) {
            this.id = id;
            this.internal = internal;
            this.valid = valid;
            this.isPrivate = isPrivate;
            this.emulatorDisplay = emulatorDisplay;
        }
    }
}
