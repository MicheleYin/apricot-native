package com.micheleyin.apricotnative;

import java.util.ArrayList;
import java.util.List;

/** Adaptive-resolution downscale steps: 0% through 90%, in 5% steps. */
final class DownscaleScale {
    static final int STEP = 5;
    static final int MIN = 0;
    static final int MAX = 90;
    static final int DEFAULT = 50;

    private DownscaleScale() {}

    static List<Integer> steps() {
        List<Integer> percents = new ArrayList<>();
        for (int percent = MIN; percent <= MAX; percent += STEP) {
            percents.add(percent);
        }
        return percents;
    }

    static int parse(String raw) {
        if (raw == null) return DEFAULT;
        String text = raw.trim().replace("%", "");
        if (text.isEmpty() || "default".equals(text)) return DEFAULT;
        try {
            return snap(Integer.parseInt(text));
        } catch (NumberFormatException ignored) {
            return DEFAULT;
        }
    }

    static int snap(int percent) {
        int snapped = Math.round(percent / (float) STEP) * STEP;
        if (snapped < MIN) return MIN;
        if (snapped > MAX) return MAX;
        return snapped;
    }

    static int indexOf(int percent) {
        return snap(percent) / STEP;
    }

    static String value(int percent) {
        return Integer.toString(snap(percent));
    }

    static String label(int percent) {
        return snap(percent) + "%";
    }

    static boolean isDownscaleId(String id) {
        return "advanced:dynamic_downscale".equals(id)
                || "global:advanced:dynamic_downscale".equals(id);
    }
}
