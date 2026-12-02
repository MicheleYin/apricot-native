package com.micheleyin.apricotnative;

/**
 * JVM checks for pause-menu open chords (Peanuts PadPanel) and related
 * key/area helpers kept in sync with GamePage / ButtonMapUi / QuickButton
 * without linking android.jar (see ControllerBackTest).
 */
public final class PadPanelTest {
    // KeyEvent constants used by ButtonMapUi.keyName / QuickButton.moves.
    private static final int KEYCODE_DPAD_UP = 19;
    private static final int KEYCODE_BUTTON_A = 96;
    private static final int KEYCODE_BUTTON_B = 97;
    private static final int KEYCODE_BUTTON_L2 = 104;
    private static final int KEYCODE_BUTTON_R2 = 105;
    private static final int KEYCODE_BUTTON_THUMBL = 106;
    private static final int KEYCODE_BUTTON_THUMBR = 107;

    /** Keep in sync with {@code GamePage.AREAS} hub order. */
    private static final String[] AREA_IDS = {
            "graphics", "profile-options", "controls", "saves", "files", "help", "advanced"
    };

    public static void main(String[] args) {
        PadPanel.Combo both = new PadPanel.Combo(PadPanel.OPEN_BOTH);
        check(both.homeOpens(), "OPEN_BOTH opens on Home");
        check(both.key(PadPanel.KEY_MODE, true, 0, 0) == PadPanel.EAT, "Home down is eaten");
        check(both.key(PadPanel.KEY_MODE, false, 0, 0) == PadPanel.TOGGLE, "Home up toggles");

        PadPanel.Combo pair = new PadPanel.Combo(PadPanel.OPEN_MINUS_PLUS);
        check(!pair.homeOpens(), "OPEN_MINUS_PLUS does not open on Home");
        check(pair.key(PadPanel.KEY_MODE, false, 0, 0) == PadPanel.PASS, "Home passes when pair-only");
        check(pair.key(PadPanel.KEY_SELECT, true, 0, 1000) == PadPanel.PASS, "Select down passes");
        check(pair.key(PadPanel.KEY_START, true, 0, 1000) == PadPanel.PASS, "Start down passes");
        check(pair.due() == 1000 + PadPanel.HOLD_MS, "hold due is 500 ms after both down");
        check(!pair.fire(1000 + 400), "hold not fired early");
        check(pair.fire(1000 + PadPanel.HOLD_MS), "hold fires at 500 ms");
        check(pair.key(PadPanel.KEY_SELECT, false, 0, 2000) == PadPanel.EAT, "Select up eaten after fire");

        PadPanel.Combo off = new PadPanel.Combo(PadPanel.OPEN_OFF);
        check(!off.homeOpens(), "OPEN_OFF does not open on Home");
        check(off.key(PadPanel.KEY_SELECT, true, 0, 0) == PadPanel.PASS, "Select ignored when off");

        check(stepArea("graphics", 1).equals("profile-options"),
                "L1/R1 steps graphics → game options");
        check(stepArea("advanced", 1).equals("advanced"), "step past last area stays");
        check(stepArea("graphics", -1).equals("graphics"), "step before first area stays");
        check(keyName(KEYCODE_BUTTON_A).equals("A"), "capture maps BUTTON_A (96) to A");
        check(keyName(KEYCODE_BUTTON_B).equals("B"), "capture maps BUTTON_B (97) to B");
        check(moves(KEYCODE_DPAD_UP), "D-pad up (19) moves the menu");
        check(moves(KEYCODE_BUTTON_A), "A (96) moves the menu");
        check(!moves(KEYCODE_BUTTON_L2), "L2 (104) does not move the menu");
        check(PageModels.touchControlsValue("true").equals("true"), "touch true");
        check(PageModels.touchControlsValue("\"auto\"").equals("auto"), "touch auto");
        check(PageModels.touchControlsValue("false").equals("false"), "touch false");
        System.out.println("PadPanelTest OK");
    }

    /** Same rule as {@code GamePage.stepArea} without linking android.jar. */
    private static String stepArea(String current, int delta) {
        if (current == null || delta == 0) return null;
        int index = -1;
        for (int i = 0; i < AREA_IDS.length; i++) {
            if (AREA_IDS[i].equals(current)) {
                index = i;
                break;
            }
        }
        if (index < 0) return null;
        int next = index + delta;
        if (next < 0 || next >= AREA_IDS.length) return AREA_IDS[index];
        return AREA_IDS[next];
    }

    /** Same map as {@code ButtonMapUi.keyName}. */
    private static String keyName(int code) {
        if (code == KEYCODE_BUTTON_A) return "A";
        if (code == KEYCODE_BUTTON_B) return "B";
        return null;
    }

    /** Same rule as {@code QuickButton.moves} for the codes this suite checks. */
    private static boolean moves(int k) {
        if (k == KEYCODE_BUTTON_L2 || k == KEYCODE_BUTTON_R2
                || k == KEYCODE_BUTTON_THUMBL || k == KEYCODE_BUTTON_THUMBR) {
            return false;
        }
        return k == KEYCODE_DPAD_UP || k == KEYCODE_BUTTON_A || k == KEYCODE_BUTTON_B;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
