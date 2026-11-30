package com.micheleyin.apricotnative;

import java.util.Arrays;
import java.util.Collections;

/** JDK-only checks for launcher companion display selection. */
public final class LauncherDisplayPolicyTest {
    public static void main(String[] args) {
        LauncherDisplayPolicy.Candidate tv = cable(2, 55, false);
        LauncherDisplayPolicy.Candidate wifi = typed(3, ScreenRole.WIFI, false, 0, false, false);
        LauncherDisplayPolicy.Candidate virtual = typed(4, ScreenRole.VIRTUAL, false, 0, false, false);
        LauncherDisplayPolicy.Candidate internal = typed(1, ScreenRole.INTERNAL, true, 4.5, false, false);
        check(LauncherDisplayPolicy.select(Arrays.asList(tv, wifi, virtual, internal)) == internal,
                "built-in display is preferred over TV, Wi-Fi, and virtual displays");
        check(LauncherDisplayPolicy.select(Arrays.asList(tv, wifi, virtual)) == null,
                "TV, Wi-Fi, and non-emulator virtual displays are excluded");
        check(LauncherDisplayPolicy.select(Collections.singletonList(
                typed(5, ScreenRole.INTERNAL, true, 4, false, false, false))) == null,
                "invalid built-in display is excluded");
        check(LauncherDisplayPolicy.select(Collections.singletonList(
                typed(6, ScreenRole.INTERNAL, true, 4, true, false, false))) == null,
                "private built-in display is excluded");

        LauncherDisplayPolicy.Candidate clipOn = cable(8, 3.9, false);
        check(LauncherDisplayPolicy.select(Collections.singletonList(clipOn)) == clipOn,
                "Retroid-sized clip-on cable screen is a device display");
        check(LauncherDisplayPolicy.select(Arrays.asList(clipOn, internal)) == internal,
                "built-in remains preferred over clip-on");

        LauncherDisplayPolicy.Candidate largeCable = cable(9, 0, true);
        check(LauncherDisplayPolicy.select(Collections.singletonList(largeCable)) == largeCable,
                "clip-on setup treats unknown-size cable screen as device");

        LauncherDisplayPolicy.Candidate emulator = typed(7, ScreenRole.VIRTUAL, false, 0, false, true);
        check(LauncherDisplayPolicy.select(Collections.singletonList(emulator)) == emulator,
                "emulator's extra virtual display is a development device display");
        check(LauncherDisplayPolicy.select(Arrays.asList(emulator, internal)) == internal,
                "built-in display remains preferred over emulator extra display");
        check(LauncherDisplayPolicy.role(ScreenRole.VIRTUAL, true, true, false, 0, false, true)
                        == LauncherDisplayPolicy.NONE,
                "private emulator display is still excluded");
        System.out.println("LauncherDisplayPolicyTest passed");
    }

    private static LauncherDisplayPolicy.Candidate cable(int id, double inches, boolean clipOn) {
        return typed(id, ScreenRole.EXTERNAL, true, inches, false, true, clipOn, false);
    }

    private static LauncherDisplayPolicy.Candidate typed(int id, int type, boolean productInfo,
            double inches, boolean isPrivate, boolean emulator) {
        return typed(id, type, productInfo, inches, isPrivate, true, false, emulator);
    }

    private static LauncherDisplayPolicy.Candidate typed(int id, int type, boolean productInfo,
            double inches, boolean isPrivate, boolean valid, boolean emulator) {
        return typed(id, type, productInfo, inches, isPrivate, valid, false, emulator);
    }

    private static LauncherDisplayPolicy.Candidate typed(int id, int type, boolean productInfo,
            double inches, boolean isPrivate, boolean valid, boolean clipOn, boolean emulator) {
        return new LauncherDisplayPolicy.Candidate(id, type, valid, isPrivate, productInfo,
                inches, clipOn, emulator);
    }

    private static void check(boolean result, String description) {
        if (!result) {
            throw new AssertionError(description);
        }
    }
}
