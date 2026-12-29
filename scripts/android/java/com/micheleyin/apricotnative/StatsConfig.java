package com.micheleyin.apricotnative;

import java.util.Locale;

final class StatsConfig {
    enum Preset { MINIMAL, NORMAL, FULL, CUSTOM }

    static final String MODE_ID = "hud_mode";
    static final String[] MODE_LABELS = {"Off", "Minimal", "Normal", "Full", "Custom"};
    static final String[] MODE_VALUES = {"off", "minimal", "normal", "full", "custom"};
    static final String[] ITEM_LABELS = {
        "Frame rate", "On pace", "Frame-time graph", "Frame time", "1% low",
        "SoC temperature", "Battery level", "Power draw", "Battery time left", "Clock"
    };
    static final String[] ITEM_KEYS = {
        "fps", "pace", "graph", "frame", "one_percent_low",
        "soc", "battery", "power", "time_left", "clock"
    };

    final boolean enabled;
    final boolean fps;
    final boolean pace;
    final boolean frame;
    final boolean onePercentLow;
    final boolean soc;
    final boolean battery;
    final boolean power;
    final boolean timeLeft;
    final boolean clock;
    final boolean graph;
    final Preset preset;
    final boolean followsGlobal;
    final int modeIndex;
    private final boolean[] items;

    private StatsConfig(String mode, String encodedItems, boolean followsGlobal) {
        int at = indexOf(mode);
        if (at < 0) throw new IllegalArgumentException("Invalid HUD mode: " + mode);
        String modeValue = MODE_VALUES[at];
        enabled = at != 0;
        preset = at == 0 ? Preset.FULL : presetForValue(modeValue);
        this.followsGlobal = followsGlobal;
        modeIndex = at;
        items = encodedItems == null ? presetItems(modeValue) : parseItems(encodedItems);
        fps = items[0];
        pace = items[1];
        graph = items[2];
        frame = items[3];
        onePercentLow = items[4];
        soc = items[5];
        battery = items[6];
        power = items[7];
        timeLeft = items[8];
        clock = items[9];
    }

    static StatsConfig fromNative(String mode, String encodedItems, boolean followsGlobal) {
        return new StatsConfig(mode, encodedItems, followsGlobal);
    }

    static String valueForIndex(int index) {
        if (index < 0 || index >= MODE_VALUES.length) {
            throw new IllegalArgumentException("Invalid HUD mode index: " + index);
        }
        return MODE_VALUES[index];
    }

    static String encodeItems(boolean[] selected) {
        if (selected.length != ITEM_KEYS.length) {
            throw new IllegalArgumentException("Unexpected custom HUD item count");
        }
        StringBuilder encoded = new StringBuilder();
        for (int i = 0; i < selected.length; i++) {
            if (!selected[i]) continue;
            if (encoded.length() > 0) encoded.append(',');
            encoded.append(ITEM_KEYS[i]);
        }
        return encoded.toString();
    }

    boolean[] itemSelection() {
        return items.clone();
    }

    boolean hasItems() {
        for (boolean item : items) {
            if (item) return true;
        }
        return false;
    }

    private static int indexOf(String value) {
        if (value == null) return -1;
        for (int i = 0; i < MODE_VALUES.length; i++) {
            if (MODE_VALUES[i].equals(value.toLowerCase(Locale.ROOT))) return i;
        }
        return -1;
    }

    private static Preset presetForValue(String value) {
        switch (value) {
            case "minimal": return Preset.MINIMAL;
            case "normal": return Preset.NORMAL;
            case "custom": return Preset.CUSTOM;
            case "full":
            default: return Preset.FULL;
        }
    }

    private static boolean[] presetItems(String mode) {
        boolean[] selected = new boolean[ITEM_KEYS.length];
        if ("off".equals(mode)) return selected;
        selected[0] = true;
        if ("minimal".equals(mode)) {
            selected[2] = true;
            return selected;
        }
        selected[1] = true;
        selected[2] = true;
        selected[4] = true;
        selected[5] = true;
        selected[6] = true;
        selected[7] = true;
        selected[8] = true;
        if ("full".equals(mode) || "custom".equals(mode)) {
            selected[3] = true;
            selected[9] = true;
        }
        return selected;
    }

    private static boolean[] parseItems(String encoded) {
        boolean[] selected = new boolean[ITEM_KEYS.length];
        if (encoded.isEmpty()) return selected;
        for (String item : encoded.split(",")) {
            boolean found = false;
            for (int i = 0; i < ITEM_KEYS.length; i++) {
                if (ITEM_KEYS[i].equals(item)) {
                    selected[i] = true;
                    found = true;
                    break;
                }
            }
            if (!found) throw new IllegalArgumentException("Unknown HUD item: " + item);
        }
        return selected;
    }
}
