package com.micheleyin.apricotnative;

/**
 * Controller chords that open the in-game pause menu (Peanuts {@code PadPanel.Combo}),
 * pure Java for JVM tests. Home / guide ({@code KEYCODE_BUTTON_MODE}) and/or Select+Start
 * held for {@link #HOLD_MS}. Back is handled separately on Android (Thor) as FN.
 */
final class PadPanel {
    private PadPanel() {}

    static final int KEY_START = 108, KEY_SELECT = 109, KEY_MODE = 110;

    /** Settings › Controller: in-game panel */
    static final int OPEN_BOTH = 0, OPEN_HOME = 1, OPEN_MINUS_PLUS = 2, OPEN_OFF = 3;
    static final String[] OPEN_NAMES = {
            "Home / Back, or hold Select and Start (half a second)",
            "Home / Back only",
            "Hold Select and Start only (half a second)",
            "Off"
    };
    static final long HOLD_MS = 500;

    static final int PASS = 0, EAT = 1, TOGGLE = 2;

    static int open(int v) {
        return v >= 0 && v < OPEN_NAMES.length ? v : OPEN_BOTH;
    }

    static final class Combo {
        private final int how;
        private boolean select, start, eatSelect, eatStart;
        private long since = -1;

        Combo(int how) {
            this.how = open(how);
        }

        private boolean home() {
            return how == OPEN_BOTH || how == OPEN_HOME;
        }

        private boolean pair() {
            return how == OPEN_BOTH || how == OPEN_MINUS_PLUS;
        }

        /** Whether Home / Back / Mode should open the menu on release. */
        boolean homeOpens() {
            return home();
        }

        int key(int code, boolean down, int repeat, long t) {
            if (code == KEY_MODE) {
                return !home() ? PASS : (down ? EAT : TOGGLE);
            }
            if ((code != KEY_SELECT && code != KEY_START) || !pair()) return PASS;
            boolean sel = code == KEY_SELECT;
            if (!down) {
                boolean eat = sel ? eatSelect : eatStart;
                if (sel) {
                    select = false;
                    eatSelect = false;
                } else {
                    start = false;
                    eatStart = false;
                }
                since = -1;
                return eat ? EAT : PASS;
            }
            if (sel ? eatSelect : eatStart) return EAT;
            if (repeat > 0) return PASS;
            if (sel) select = true;
            else start = true;
            if (select && start && since < 0) since = t;
            return PASS;
        }

        long due() {
            return since < 0 ? -1 : since + HOLD_MS;
        }

        boolean fire(long t) {
            if (since < 0 || !select || !start || t < since + HOLD_MS) return false;
            since = -1;
            eatSelect = eatStart = true;
            return true;
        }

        void reset() {
            select = start = eatSelect = eatStart = false;
            since = -1;
        }
    }
}
