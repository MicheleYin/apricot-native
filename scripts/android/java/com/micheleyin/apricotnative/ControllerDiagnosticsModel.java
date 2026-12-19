package com.micheleyin.apricotnative;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Android input names and small rules shared by the diagnostics page and its JVM tests. */
final class ControllerDiagnosticsModel {
    static final int SOURCE_GAMEPAD = 0x00000401;
    static final int SOURCE_JOYSTICK = 0x01000010;
    static final float AXIS_THRESHOLD = 0.5f;
    /** AYN vendor ID. The Thor's own "Odin Controller" uses this and reports as external. */
    static final int AYN = 0x2020;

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

    /**
     * AYN's own controls. On the Thor that pad is named "Odin Controller", vendor
     * 0x2020, and Android marks it external. AYN's mapping service re-sends other
     * pads with the same vendor ID and the original name, so the name is required.
     */
    static boolean aynOwn(String deviceName) {
        return deviceName != null
                && deviceName.trim().toLowerCase(Locale.ROOT).startsWith("odin");
    }

    /** Handheld controls: a built-in pad, or the Thor's Odin Controller. */
    static boolean handheldPad(String deviceName, int vendorId, boolean external) {
        return !external || (vendorId == AYN && aynOwn(deviceName));
    }

    static String controllerArtKind(String deviceName, int vendorId) {
        return controllerArtKind(deviceName, vendorId, true, false);
    }

    static String controllerArtKind(String deviceName, int vendorId, boolean external,
            boolean thorDevice) {
        if (handheldPad(deviceName, vendorId, external)) {
            return thorDevice ? "thor" : "generic";
        }
        String name = deviceName == null ? "" : deviceName.toLowerCase(Locale.ROOT);
        if (name.contains("joy-con") || name.contains("joycon")) return "joycon";
        if (name.contains("playstation") || name.contains("dualshock")
                || name.contains("dualsense") || vendorId == 0x054c) return "ps";
        if (name.contains("xbox") || vendorId == 0x045e) return "xbox";
        if (name.contains("switch pro") || name.contains("pro controller")
                || name.contains("wii u") || vendorId == 0x057e) return "pro";
        if (name.contains("thor")) return "thor";
        return "generic";
    }

    static String controllerArtLabels(String kind) {
        switch (kind) {
            case "ps": return "ps";
            case "xbox":
            case "generic": return "xbox";
            case "thor": return "thor";
            default: return "nintendo";
        }
    }

    static String controllerArtPart(String name, String kind) {
        if (name == null) return null;
        boolean nintendo = kind.equals("pro") || kind.equals("joycon") || kind.equals("thor");
        switch (name) {
            case "A": return nintendo ? "east" : "south";
            case "B": return nintendo ? "south" : "east";
            case "X": return nintendo ? "north" : "west";
            case "Y": return nintendo ? "west" : "north";
            case "L": return "l";
            case "R": return "r";
            case "ZL": return "zl";
            case "ZR": return "zr";
            case "L3": return "ls";
            case "R3": return "rs";
            case "Up": return "dup";
            case "Down": return "ddown";
            case "Left": return "dleft";
            case "Right": return "dright";
            case "Start": return "plus";
            case "Select": return "minus";
            case "Mode": return "home";
            default: return null;
        }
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
