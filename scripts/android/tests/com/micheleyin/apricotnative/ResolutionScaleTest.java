package com.micheleyin.apricotnative;

import java.util.List;

public final class ResolutionScaleTest {
    public static void main(String[] args) {
        List<Float> steps = ResolutionScale.steps(4.0f);
        check(steps.size() == 15, "0.50 through 4.00 is fifteen quarter steps");
        check(Math.abs(steps.get(0) - 0.5f) < 0.01f
                        && Math.abs(steps.get(1) - 0.75f) < 0.01f
                        && Math.abs(steps.get(2) - 1.0f) < 0.01f
                        && Math.abs(steps.get(steps.size() - 1) - 4.0f) < 0.01f,
                "steps start at 0.5x and rise by 0.25");
        check(ResolutionScale.steps(6.0f).contains(4.25f)
                        && ResolutionScale.steps(6.0f).contains(5.75f),
                "quarter steps continue past 4x up to the device cap");
        check("0.5x".equals(ResolutionScale.label(0.5f))
                        && "0.75x".equals(ResolutionScale.label(0.75f))
                        && "Native".equals(ResolutionScale.label(1.0f))
                        && "1.25x".equals(ResolutionScale.label(1.25f))
                        && "2x".equals(ResolutionScale.label(2.0f)),
                "labels keep Native and whole-number names");
        check("1.0".equals(ResolutionScale.value(1.0f))
                        && "2.0".equals(ResolutionScale.value(2.0f))
                        && "2.25".equals(ResolutionScale.value(2.25f)),
                "saved values stay in the existing resolution format");
        check(Math.abs(ResolutionScale.parse("2") - 2.0f) < 0.01f
                        && Math.abs(ResolutionScale.parse("2.25") - 2.25f) < 0.01f
                        && Math.abs(ResolutionScale.parse("Native") - 1.0f) < 0.01f,
                "saved and displayed values parse back to a step");
        check(ResolutionScale.isResolutionId("resolution")
                        && ResolutionScale.isResolutionId("global:resolution")
                        && !ResolutionScale.isResolutionId("smooth"),
                "only the resolution rows use the slider");
        System.out.println("ResolutionScaleTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
