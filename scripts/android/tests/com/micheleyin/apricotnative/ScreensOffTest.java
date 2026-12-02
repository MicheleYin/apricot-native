package com.micheleyin.apricotnative;

/** JVM checks for which displays Screens Off may blank. */
public final class ScreensOffTest {
    public static void main(String[] args) {
        check(ScreensOffPolicy.coverableSecondary(ScreenRole.DEVICE, true, 1, 0),
                "device secondary is coverable");
        check(!ScreensOffPolicy.coverableSecondary(ScreenRole.DEVICE, true, 0, 0),
                "activity's own display is not a secondary cover");
        check(!ScreensOffPolicy.coverableSecondary(ScreenRole.TV, true, 2, 0),
                "TV is not coverable");
        check(!ScreensOffPolicy.coverableSecondary(ScreenRole.NONE, true, 3, 0),
                "NONE is not coverable");
        check(!ScreensOffPolicy.coverableSecondary(ScreenRole.DEVICE, false, 4, 0),
                "invalid display is not coverable");
        // Cable clip-on vs TV via ScreenRole (Screens Off trusts DEVICE only).
        check(ScreenRole.of(ScreenRole.EXTERNAL, false, true, 7.0, false, false)
                        == ScreenRole.DEVICE,
                "small cable is DEVICE");
        check(ScreenRole.of(ScreenRole.EXTERNAL, false, true, 15.0, false, false)
                        == ScreenRole.TV,
                "large cable is TV");
        check(ScreenRole.of(ScreenRole.WIFI, false, true, 7.0, false, false)
                        == ScreenRole.TV,
                "wireless cast is TV");
        System.out.println("ScreensOffTest passed");
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
