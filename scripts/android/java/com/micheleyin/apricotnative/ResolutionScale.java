package com.micheleyin.apricotnative;

import java.util.ArrayList;
import java.util.List;

/** Render resolution steps: 0.25 from 0.5× up to this device's cap. */
final class ResolutionScale {
    static final float STEP = 0.25f;
    static final float MIN = 0.5f;
    static final float NATIVE = 1.0f;

    private ResolutionScale() {}

    static List<Float> steps() {
        return steps(PageModels.resolutionMax());
    }

    static List<Float> steps(float max) {
        List<Float> scales = new ArrayList<>();
        int last = Math.round(max / STEP);
        for (int step = Math.round(MIN / STEP); step <= last; step++) {
            scales.add(step * STEP);
        }
        return scales;
    }

    static float parse(String raw) {
        if (raw == null) return NATIVE;
        String text = raw.trim().replace("\"", "");
        if (text.isEmpty() || "default".equals(text) || "Native".equalsIgnoreCase(text)) {
            return NATIVE;
        }
        if (text.endsWith("x") || text.endsWith("X")) {
            text = text.substring(0, text.length() - 1);
        }
        try {
            return snap(Float.parseFloat(text));
        } catch (NumberFormatException ignored) {
            return MIN;
        }
    }

    static float snap(float scale) {
        float max = PageModels.resolutionMax();
        float snapped = Math.round(scale / STEP) * STEP;
        if (snapped < MIN) return MIN;
        if (snapped > max) return max;
        return snapped;
    }

    static int indexOf(float scale) {
        List<Float> scales = steps();
        float snapped = snap(scale);
        for (int i = 0; i < scales.size(); i++) {
            if (Math.abs(scales.get(i) - snapped) < 0.01f) return i;
        }
        return 0;
    }

    static String value(float scale) {
        float snapped = snap(scale);
        if (Math.abs(snapped - 1.0f) < 0.01f) return "1.0";
        if (Math.abs(snapped - Math.round(snapped)) < 0.01f) {
            return Math.round(snapped) + ".0";
        }
        return Float.toString(snapped);
    }

    static String label(float scale) {
        float snapped = snap(scale);
        if (Math.abs(snapped - 1.0f) < 0.01f) return "Native";
        if (Math.abs(snapped - Math.round(snapped)) < 0.01f) {
            return Math.round(snapped) + "x";
        }
        return snapped + "x";
    }

    static boolean isResolutionId(String id) {
        return "resolution".equals(id) || "global:resolution".equals(id);
    }
}
