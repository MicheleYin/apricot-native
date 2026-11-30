package com.micheleyin.apricotnative;

/**
 * JDK-only checks for controller Back helpers (no Android runtime).
 * Mirrors peanuts PadFocus.isBack key codes.
 */
public final class ControllerBackTest {
    // Keep in sync with PocketUi.isBack / KeyEvent constants.
    private static final int KEYCODE_BACK = 4;
    private static final int KEYCODE_BUTTON_B = 97;
    private static final int KEYCODE_BUTTON_A = 96;

    public static void main(String[] args) {
        check(isBack(KEYCODE_BUTTON_B), "BUTTON_B is Back");
        check(isBack(KEYCODE_BACK), "KEYCODE_BACK is Back");
        check(!isBack(KEYCODE_BUTTON_A), "BUTTON_A is not Back");
        check(!isBack(0), "unknown key is not Back");
        System.out.println("ControllerBackTest: ok");
    }

    /** Same rule as {@code PocketUi.isBack} without linking android.jar. */
    private static boolean isBack(int keyCode) {
        return keyCode == KEYCODE_BUTTON_B || keyCode == KEYCODE_BACK;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
