package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.widget.Toast;

/**
 * Player-picked controller key that opens the in-game pause menu (Peanuts QuickButton).
 * Useful on the AYN Thor where Home belongs to Android.
 */
final class QuickButton {
    private QuickButton() {}

    static int key(Context c) {
        return ControllerPrefs.quickKey(c);
    }

    static String label(Context c) {
        int k = key(c);
        return k == 0
                ? "Not set: use Home / Back, or hold Select and Start"
                : "Opens the pause menu in a game: " + name(k);
    }

    static String name(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_BUTTON_A: return "A";
            case KeyEvent.KEYCODE_BUTTON_B: return "B";
            case KeyEvent.KEYCODE_BUTTON_X: return "X";
            case KeyEvent.KEYCODE_BUTTON_Y: return "Y";
            case KeyEvent.KEYCODE_BUTTON_L1: return "L";
            case KeyEvent.KEYCODE_BUTTON_R1: return "R";
            case KeyEvent.KEYCODE_BUTTON_L2: return "ZL";
            case KeyEvent.KEYCODE_BUTTON_R2: return "ZR";
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return "Left stick press";
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return "Right stick press";
            case KeyEvent.KEYCODE_BUTTON_START: return "Start";
            case KeyEvent.KEYCODE_BUTTON_SELECT: return "Select";
            case KeyEvent.KEYCODE_DPAD_UP: return "D-pad up";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "D-pad down";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "D-pad left";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "D-pad right";
            case KeyEvent.KEYCODE_DPAD_CENTER: return "D-pad centre";
            default:
                if (k >= KeyEvent.KEYCODE_BUTTON_1 && k <= KeyEvent.KEYCODE_BUTTON_16) {
                    return "Button " + (k - KeyEvent.KEYCODE_BUTTON_1 + 1);
                }
                String s = KeyEvent.keyCodeToString(k)
                        .replace("KEYCODE_", "").replace("BUTTON_", "").replace('_', ' ');
                if (s.isEmpty()) return "Button " + k;
                return s.substring(0, 1).toUpperCase(java.util.Locale.ROOT)
                        + s.substring(1).toLowerCase(java.util.Locale.ROOT);
        }
    }

    static boolean games(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BUTTON_X: case KeyEvent.KEYCODE_BUTTON_Y:
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_BUTTON_R1:
            case KeyEvent.KEYCODE_BUTTON_L2: case KeyEvent.KEYCODE_BUTTON_R2:
            case KeyEvent.KEYCODE_BUTTON_THUMBL: case KeyEvent.KEYCODE_BUTTON_THUMBR:
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_BUTTON_SELECT:
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_CENTER:
                return true;
            default:
                return false;
        }
    }

    /** Peanuts {@code QuickButton.moves}: while the pause menu is open these keep navigating it. */
    static boolean moves(int k) {
        return games(k)
                && k != KeyEvent.KEYCODE_BUTTON_L2
                && k != KeyEvent.KEYCODE_BUTTON_R2
                && k != KeyEvent.KEYCODE_BUTTON_THUMBL
                && k != KeyEvent.KEYCODE_BUTTON_THUMBR;
    }

    static String refused(int k) {
        if (k == KeyEvent.KEYCODE_BUTTON_MODE) {
            return "Home / Mode already opens the pause menu.";
        }
        if (k == KeyEvent.KEYCODE_HOME || k == KeyEvent.KEYCODE_APP_SWITCH
                || k == KeyEvent.KEYCODE_POWER) {
            return "Android keeps that button for itself.";
        }
        if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN
                || k == KeyEvent.KEYCODE_VOLUME_MUTE) {
            return "That button sets the volume.";
        }
        return null;
    }

    static boolean fromController(KeyEvent e) {
        if ((e.getSource() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) return true;
        InputDevice d = e.getDevice();
        return d != null && !d.isVirtual()
                && (d.supportsSource(InputDevice.SOURCE_GAMEPAD)
                || d.supportsSource(InputDevice.SOURCE_JOYSTICK));
    }

    static void row(Activity a, Runnable done) {
        int k = key(a);
        if (k == 0) {
            setUp(a, done);
            return;
        }
        new AlertDialog.Builder(a)
                .setTitle("Quick menu button: " + name(k))
                .setItems(new CharSequence[] {"Change the button", "Remove it"}, (d, w) -> {
                    if (w == 0) setUp(a, done);
                    else {
                        ControllerPrefs.quickKey(a, 0);
                        if (done != null) done.run();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    static void setUp(Activity a, Runnable done) {
        AlertDialog d = new AlertDialog.Builder(a)
                .setTitle("Press a button")
                .setMessage("Press the controller button that should open the pause menu. Back cancels.")
                .setNegativeButton("Cancel", null)
                .create();
        d.setOnKeyListener((dlg, k, e) -> {
            if (k == KeyEvent.KEYCODE_BACK || !fromController(e)) return false;
            if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() > 0) return true;
            String no = refused(k);
            if (no != null) {
                d.setMessage(no + " Press another button, or Back to cancel.");
                return true;
            }
            d.dismiss();
            if (games(k)) warn(a, k, done);
            else take(a, k, done);
            return true;
        });
        d.show();
    }

    private static void warn(Activity a, int k, Runnable done) {
        new AlertDialog.Builder(a)
                .setTitle(name(k) + " is a button games use")
                .setMessage("While it opens the pause menu, the game no longer gets this button.")
                .setPositiveButton("Use it anyway", (x, w) -> take(a, k, done))
                .setNegativeButton("Pick another", (x, w) -> setUp(a, done))
                .show();
    }

    private static void take(Activity a, int k, Runnable done) {
        ControllerPrefs.quickKey(a, k);
        Toast.makeText(a, name(k) + " now opens the pause menu in a game", Toast.LENGTH_SHORT).show();
        if (done != null) done.run();
    }
}
