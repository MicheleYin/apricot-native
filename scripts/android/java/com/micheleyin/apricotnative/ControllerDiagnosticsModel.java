package com.micheleyin.apricotnative;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Android input names and small rules shared by the diagnostics page and its JVM tests. */
final class ControllerDiagnosticsModel {
    static final int SOURCE_GAMEPAD = 0x00000401;
    static final int SOURCE_JOYSTICK = 0x01000010;
    static final float AXIS_THRESHOLD = 0.5f;

    static final String[] MAPPED_BUTTONS = {
            "A", "B", "X", "Y", "L", "R", "ZL", "ZR", "Start", "Select"
    };
    static final String[] MAPPING_VALUES = {
            "default", "A", "B", "X", "Y", "L", "R", "L2", "R2", "Select", "Start", "Off"
    };
    static final List<String> CHECK_INPUTS = Collections.unmodifiableList(Arrays.asList(
            "A", "B", "X", "Y", "L", "R", "ZL", "ZR", "Start", "Select",
            "Up", "Down", "Left", "Right", "Left stick", "Right stick"));

    private ControllerDiagnosticsModel() {}

    static boolean isControllerSource(int sources) {
        return (sources & SOURCE_GAMEPAD) == SOURCE_GAMEPAD
                || (sources & SOURCE_JOYSTICK) == SOURCE_JOYSTICK;
    }

    /** Canonical Android key name, or null when the key is not a 3DS-style controller input. */
    static String buttonName(int keyCode) {
        switch (keyCode) {
            case 19: return "Up";
            case 20: return "Down";
            case 21: return "Left";
            case 22: return "Right";
            case 96: return "A";
            case 97: return "B";
            case 98: return "C";
            case 99: return "X";
            case 100: return "Y";
            case 101: return "Z";
            case 102: return "L";
            case 103: return "R";
            case 104: return "ZL";
            case 105: return "ZR";
            case 106: return "L3";
            case 107: return "R3";
            case 108: return "Start";
            case 109: return "Select";
            default: return null;
        }
    }

    static float clampAxis(float value) {
        if (Float.isNaN(value)) return 0f;
        if (value > 1f) return 1f;
        if (value < -1f) return -1f;
        return value;
    }

    static boolean triggerPressed(float primary, float alternate) {
        return Math.max(clampAxis(primary), clampAxis(alternate)) > AXIS_THRESHOLD;
    }

    static int checkInputsSeen(Iterable<String> seen) {
        int count = 0;
        for (String expected : CHECK_INPUTS) {
            for (String actual : seen) {
                if (expected.equals(actual)) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }
}
