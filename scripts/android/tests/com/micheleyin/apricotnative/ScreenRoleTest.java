package com.micheleyin.apricotnative;

/** JDK-only checks for which displays count as the device's second screen. */
public final class ScreenRoleTest {
    public static void main(String[] args) {
        final int D = ScreenRole.DEVICE;
        final int T = ScreenRole.TV;
        final int N = ScreenRole.NONE;

        check(ScreenRole.of(ScreenRole.INTERNAL, false, true, 4.5, false, false), D,
                "Thor Screen-2");
        check(ScreenRole.of(ScreenRole.INTERNAL, false, false, 0, false, false), D,
                "built-in without maker or size");
        check(ScreenRole.of(ScreenRole.EXTERNAL, false, true, 55, false, false), T,
                "55 inch TV");
        check(ScreenRole.of(ScreenRole.EXTERNAL, false, true, 13.8, false, false), T,
                "monitor with fallback density");
        check(ScreenRole.of(ScreenRole.EXTERNAL, false, true, 0, false, false), T,
                "cable screen with no size");
        check(ScreenRole.of(ScreenRole.EXTERNAL, false, true, 3.9, false, false), D,
                "Retroid clip-on");
        check(ScreenRole.of(ScreenRole.EXTERNAL, false, true, 9.0, false, false), D,
                "up to 9 inches");
        check(ScreenRole.of(ScreenRole.EXTERNAL, false, true, 9.2, false, false), T,
                "above 9 inches");
        check(ScreenRole.of(ScreenRole.EXTERNAL, false, true, 0, true, false), D,
                "clip-on setup: unknown size cable screen");
        check(ScreenRole.of(ScreenRole.EXTERNAL, false, true, 10.3, true, false), D,
                "clip-on setup: large-looking cable screen");
        check(ScreenRole.of(ScreenRole.WIFI, false, false, 6, false, false), T,
                "Miracast / Smart View");
        check(ScreenRole.of(ScreenRole.OVERLAY, false, false, 6, false, false), T,
                "simulated overlay display");
        check(ScreenRole.of(ScreenRole.VIRTUAL, false, false, 0, false, false), N,
                "another app's virtual display");
        check(ScreenRole.of(ScreenRole.VIRTUAL, false, false, 0, false, true), D,
                "emulator extra display");
        check(ScreenRole.of(ScreenRole.VIRTUAL, true, false, 0, false, true), N,
                "private comes first");
        check(ScreenRole.of(ScreenRole.INTERNAL, true, true, 4, false, false), N,
                "private built-in");
        check(ScreenRole.of(ScreenRole.UNKNOWN, false, false, 6, false, false), N,
                "no maker: left alone");
        check(ScreenRole.of(ScreenRole.UNKNOWN, false, false, 0, false, true), D,
                "emulator without type");
        check(ScreenRole.of(ScreenRole.UNKNOWN, false, true, 4.5, false, false), D,
                "maker and small size");
        check(ScreenRole.of(ScreenRole.UNKNOWN, false, true, 27, false, false), T,
                "maker and large size");

        // Blanking to block Android mirroring (Secondary Off / no device companion)
        checkBlank(D, ScreenRole.INTERNAL, false, true, "Thor Screen-2");
        checkBlank(N, ScreenRole.VIRTUAL, false, true, "public virtual sink");
        checkBlank(D, ScreenRole.VIRTUAL, false, true, "emulator virtual as DEVICE");
        checkBlank(N, ScreenRole.VIRTUAL, true, false, "private virtual left alone");
        checkBlank(T, ScreenRole.OVERLAY, false, true, "overlay_display_devices sink");
        checkBlank(T, ScreenRole.WIFI, false, false, "Miracast not blanked");
        checkBlank(T, ScreenRole.EXTERNAL, false, false, "large TV not blanked");
        checkBlank(N, ScreenRole.UNKNOWN, false, true, "typeless public sink");

        near(ScreenRole.inches(1920, 1080, 40, 40), 55.07, "1080p at 40 dpi");
        near(ScreenRole.inches(1240, 1080, 369, 369), 4.46, "Thor Screen-2 size");
        near(ScreenRole.inches(1920, 1080, 0, 0), 0, "no dpi");
        near(ScreenRole.inches(0, 1080, 400, 400), 0, "no width");

        System.out.println("ScreenRoleTest passed");
    }

    private static void check(int got, int want, String what) {
        if (got != want) {
            throw new AssertionError(what + ": got " + ScreenRole.name(got)
                    + ", want " + ScreenRole.name(want));
        }
    }

    private static void checkBlank(int role, int type, boolean isPrivate, boolean want,
            String what) {
        boolean got = ScreenRole.blankToBlockMirror(role, type, isPrivate);
        if (got != want) {
            throw new AssertionError(what + ": blankToBlockMirror=" + got + ", want " + want);
        }
    }

    private static void near(double got, double want, String what) {
        if (Math.abs(got - want) > 0.05) {
            throw new AssertionError(what + ": got " + got + ", want " + want);
        }
    }
}
