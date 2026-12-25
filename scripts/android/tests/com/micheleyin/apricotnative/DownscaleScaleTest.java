package com.micheleyin.apricotnative;

import java.util.List;

public final class DownscaleScaleTest {
    public static void main(String[] args) {
        List<Integer> steps = DownscaleScale.steps();
        check(steps.size() == 19, "0 through 90 is nineteen 5% steps");
        check(steps.get(0) == 0 && steps.get(10) == 50 && steps.get(steps.size() - 1) == 90,
                "steps start at 0% and rise by 5");
        check("50%".equals(DownscaleScale.label(50)) && "0%".equals(DownscaleScale.label(0)),
                "labels keep the percent sign");
        check("50".equals(DownscaleScale.value(50)) && "90".equals(DownscaleScale.value(200)),
                "saved values stay on the slider");
        check(DownscaleScale.parse("50%") == 50 && DownscaleScale.parse("default") == 50,
                "saved and displayed values parse back to a step");
        check(DownscaleScale.isDownscaleId("advanced:dynamic_downscale")
                        && DownscaleScale.isDownscaleId("global:advanced:dynamic_downscale")
                        && !DownscaleScale.isDownscaleId("advanced:dynamic_resolution"),
                "only the downscale rows use the slider");
        System.out.println("DownscaleScaleTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
