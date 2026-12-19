package com.micheleyin.apricotnative;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Persistent, model-specific controller mappings and calibration. */
final class ControllerSetup {
    static final int UNKNOWN = 0;
    static final int XBOX = 1;
    static final int NINTENDO = 2;
    static final int PLAYSTATION = 3;

    static final String[] TARGETS = {
            "A", "B", "X", "Y", "L", "R", "ZL", "ZR", "L3", "R3",
            "Start", "Select", "Up", "Down", "Left", "Right"
    };

    int layout = UNKNOWN;
    float leftDeadzone = -1f;
    float rightDeadzone = -1f;
    float leftRange = 1f;
    float rightRange = 1f;
    int rumble = 2;
    boolean setUp;
    final Map<String, Integer> buttonMap = new LinkedHashMap<>();

    static ControllerSetup forDevice(String name) {
        return forDevice(name, 0);
    }

    static ControllerSetup forDevice(String name, int vendor) {
        ControllerSetup setup = new ControllerSetup();
        String normalized = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (normalized.contains("dualshock") || normalized.contains("dualsense")
                || normalized.contains("playstation") || normalized.contains("ps4")
                || normalized.contains("ps5") || vendor == 0x054c) {
            setup.layout = PLAYSTATION;
        } else if (normalized.contains("switch") || normalized.contains("joy-con")
                || normalized.contains("joycon") || normalized.contains("wii u")
                || vendor == 0x057e) {
            setup.layout = NINTENDO;
        } else {
            setup.layout = XBOX;
        }
        return setup;
    }

    static String modelKey(int vendor, int product, String name) {
        String ids = String.format(Locale.ROOT, "%04x:%04x", vendor & 0xffff, product & 0xffff);
        String model = name == null ? "" : name.trim();
        return model.isEmpty() ? ids : ids + ":" + model;
    }

    ControllerSetup copy() {
        ControllerSetup copy = new ControllerSetup();
        copy.layout = layout;
        copy.leftDeadzone = leftDeadzone;
        copy.rightDeadzone = rightDeadzone;
        copy.leftRange = leftRange;
        copy.rightRange = rightRange;
        copy.rumble = rumble;
        copy.setUp = setUp;
        copy.buttonMap.putAll(buttonMap);
        return copy;
    }

    void mapButton(String target, int keyCode) {
        if (padCode(target) != 0 && keyCode > 0) buttonMap.put(target, keyCode);
    }

    void assignButton(String target, int keyCode) {
        if (padCode(target) == 0 || keyCode <= 0) return;
        String displacedTarget = null;
        for (String candidate : TARGETS) {
            if (!candidate.equals(target) && sourceFor(candidate) == keyCode) {
                displacedTarget = candidate;
                break;
            }
        }
        int previousKey = sourceFor(target);
        if (displacedTarget != null) setSource(displacedTarget, previousKey);
        setSource(target, keyCode);
        setUp = true;
    }

    void clearButton(String target) {
        int defaultSource = defaultKeyCode(target);
        if (defaultSource > 0) assignButton(target, defaultSource);
        else buttonMap.remove(target);
    }

    void applyCaptured(Map<String, Integer> captured) {
        for (String target : TARGETS) {
            Integer keyCode = captured.get(target);
            if (keyCode != null) assignButton(target, keyCode);
        }
        setUp = true;
    }

    private int sourceFor(String target) {
        Integer custom = buttonMap.get(target);
        return custom == null ? defaultKeyCode(target) : custom;
    }

    private void setSource(String target, int keyCode) {
        if (keyCode == defaultKeyCode(target)) buttonMap.remove(target);
        else buttonMap.put(target, keyCode);
    }

    static int defaultKeyCode(String target) {
        switch (target) {
            case "A": return 96;
            case "B": return 97;
            case "X": return 99;
            case "Y": return 100;
            case "L": return 102;
            case "R": return 103;
            case "ZL": return 104;
            case "ZR": return 105;
            case "L3": return 106;
            case "R3": return 107;
            case "Start": return 108;
            case "Select": return 109;
            case "Up": return 19;
            case "Down": return 20;
            case "Left": return 21;
            case "Right": return 22;
            default: return 0;
        }
    }

    String nativeMapping() {
        StringBuilder result = new StringBuilder();
        for (String target : TARGETS) {
            Integer keyCode = buttonMap.get(target);
            int code = padCode(target);
            if (keyCode == null || code == 0) continue;
            if (result.length() > 0) result.append(',');
            result.append(keyCode).append(':').append(code);
        }
        return result.toString();
    }

    String encode() {
        StringBuilder mappings = new StringBuilder();
        for (String target : TARGETS) {
            Integer keyCode = buttonMap.get(target);
            if (keyCode == null) continue;
            if (mappings.length() > 0) mappings.append(',');
            mappings.append(target).append('=').append(keyCode);
        }
        return String.format(Locale.ROOT, "v1;%d;%.3f;%.3f;%.3f;%.3f;%d;%d;%s",
                layout, leftDeadzone, rightDeadzone, leftRange, rightRange,
                rumble, setUp ? 1 : 0, mappings);
    }

    static ControllerSetup decode(String value, String deviceName) {
        return decode(value, deviceName, 0);
    }

    static ControllerSetup decode(String value, String deviceName, int vendor) {
        ControllerSetup setup = forDevice(deviceName, vendor);
        if (value == null || !value.startsWith("v1;")) return setup;
        String[] parts = value.split(";", 9);
        if (parts.length != 9) return setup;
        try {
            int layout = Integer.parseInt(parts[1]);
            setup.layout = layout >= UNKNOWN && layout <= PLAYSTATION ? layout : setup.layout;
            setup.leftDeadzone = clampDeadzone(Float.parseFloat(parts[2]));
            setup.rightDeadzone = clampDeadzone(Float.parseFloat(parts[3]));
            setup.leftRange = clampRange(Float.parseFloat(parts[4]));
            setup.rightRange = clampRange(Float.parseFloat(parts[5]));
            setup.rumble = Math.max(0, Math.min(3, Integer.parseInt(parts[6])));
            setup.setUp = "1".equals(parts[7]);
            for (String mapping : parts[8].split(",")) {
                int separator = mapping.indexOf('=');
                if (separator <= 0) continue;
                String target = mapping.substring(0, separator);
                int keyCode = Integer.parseInt(mapping.substring(separator + 1));
                setup.mapButton(target, keyCode);
            }
        } catch (NumberFormatException ignored) {
            return forDevice(deviceName, vendor);
        }
        return setup;
    }

    static float clampDeadzone(float value) {
        if (!Float.isFinite(value)) return -1f;
        return value < 0f ? -1f : Math.min(0.9f, value);
    }

    static float clampRange(float value) {
        if (!Float.isFinite(value)) return 1f;
        return Math.max(0.5f, Math.min(1.5f, value));
    }

    static int padCode(String target) {
        switch (target) {
            case "A": return 305;
            case "B": return 304;
            case "X": return 307;
            case "Y": return 308;
            case "L": return 310;
            case "R": return 311;
            case "ZL": return 312;
            case "ZR": return 313;
            case "L3": return 706;
            case "R3": return 707;
            case "Select": return 704;
            case "Start": return 705;
            case "Up": return 544;
            case "Down": return 545;
            case "Left": return 546;
            case "Right": return 547;
            default: return 0;
        }
    }

    static String layoutName(int layout) {
        switch (layout) {
            case XBOX: return "Xbox";
            case NINTENDO: return "Nintendo";
            case PLAYSTATION: return "PlayStation";
            default: return "Unknown";
        }
    }
}
