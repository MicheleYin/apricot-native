package com.micheleyin.apricotnative;

import java.util.List;

/** JDK-only checks for Builder FGS handshake ordering (#28–#31). */
public final class BuilderStartPolicyTest {
    public static void main(String[] args) {
        check(BuilderStartPolicy.afterHandshake(true, 2, "/games")
                        == BuilderStartPolicy.Outcome.BUSY_HANDSHAKE_ONLY,
                "busy builder only answers the handshake");
        check(BuilderStartPolicy.afterHandshake(false, 0, "/games")
                        == BuilderStartPolicy.Outcome.IDLE_EMPTY,
                "empty roms idle-fail");
        check(BuilderStartPolicy.afterHandshake(false, 1, null)
                        == BuilderStartPolicy.Outcome.IDLE_EMPTY,
                "null games path idle-fail");
        check(BuilderStartPolicy.afterHandshake(false, 1, "")
                        == BuilderStartPolicy.Outcome.IDLE_EMPTY,
                "empty games path idle-fail");
        check(BuilderStartPolicy.afterHandshake(false, 1, "/games")
                        == BuilderStartPolicy.Outcome.START_WORK,
                "valid request starts work after handshake");

        check(!BuilderStartPolicy.mayResolveLauncherClass(false),
                "Launcher class must not resolve before foreground");
        check(BuilderStartPolicy.mayResolveLauncherClass(true),
                "Launcher class ok after foreground");

        check(!BuilderStartPolicy.mayLoadNative(
                        BuilderStartPolicy.Outcome.START_WORK, false),
                "native load blocked before foreground");
        check(!BuilderStartPolicy.mayLoadNative(
                        BuilderStartPolicy.Outcome.BUSY_HANDSHAKE_ONLY, true),
                "native load skipped when only handshake");
        check(!BuilderStartPolicy.mayLoadNative(
                        BuilderStartPolicy.Outcome.IDLE_EMPTY, true),
                "native load skipped on idle empty");
        check(BuilderStartPolicy.mayLoadNative(
                        BuilderStartPolicy.Outcome.START_WORK, true),
                "native load after handshake for real work");

        List<String> order = BuilderStartPolicy.COLD_START_ORDER;
        check(order.indexOf("ensureForeground") == 0, "foreground is first");
        check(order.indexOf("ensureNative") > order.indexOf("ensureForeground"),
                "native after foreground");
        check(order.indexOf("attachLauncherContentIntent") > order.indexOf("ensureForeground"),
                "Launcher intent after foreground");
        check(order.indexOf("ensureNative") > order.indexOf("decideOutcome"),
                "outcome before native load");

        System.out.println("BuilderStartPolicyTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
