package io.github.pocketnative;

import java.util.Arrays;
import java.util.Collections;

/** JDK-only checks for launcher companion display selection. */
public final class LauncherDisplayPolicyTest {
    public static void main(String[] args) {
        LauncherDisplayPolicy.Candidate tv = candidate(2, false, false, false, false);
        LauncherDisplayPolicy.Candidate wifi = candidate(3, false, false, false, false);
        LauncherDisplayPolicy.Candidate virtual = candidate(4, false, false, false, false);
        LauncherDisplayPolicy.Candidate internal = candidate(1, true, false, false, false);
        check(LauncherDisplayPolicy.select(Arrays.asList(tv, wifi, virtual, internal)) == internal,
                "built-in display is preferred over TV, Wi-Fi, and virtual displays");
        check(LauncherDisplayPolicy.select(Arrays.asList(tv, wifi, virtual)) == null,
                "TV, Wi-Fi, and non-emulator virtual displays are excluded");
        check(LauncherDisplayPolicy.select(Collections.singletonList(
                candidate(5, true, true, false, false))) == null,
                "invalid built-in display is excluded");
        check(LauncherDisplayPolicy.select(Collections.singletonList(
                candidate(6, true, false, true, false))) == null,
                "private built-in display is excluded");

        LauncherDisplayPolicy.Candidate emulator = candidate(7, false, false, false, true);
        check(LauncherDisplayPolicy.select(Collections.singletonList(emulator)) == emulator,
                "emulator's extra virtual display is a development device display");
        check(LauncherDisplayPolicy.select(Arrays.asList(emulator, internal)) == internal,
                "built-in display remains preferred over emulator extra display");
        check(LauncherDisplayPolicy.role(false, true, true, true)
                        == LauncherDisplayPolicy.NONE,
                "private emulator display is still excluded");
        System.out.println("LauncherDisplayPolicyTest passed");
    }

    private static LauncherDisplayPolicy.Candidate candidate(int id, boolean internal, boolean invalid,
            boolean isPrivate, boolean emulator) {
        return new LauncherDisplayPolicy.Candidate(id, internal, !invalid, isPrivate, emulator);
    }

    private static void check(boolean result, String description) {
        if (!result) {
            throw new AssertionError(description);
        }
    }
}
