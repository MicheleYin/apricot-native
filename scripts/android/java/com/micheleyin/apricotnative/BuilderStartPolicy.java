package com.micheleyin.apricotnative;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Pure rules for {@code Builder.onStartCommand} after Android's FGS contract.
 * Handshake ({@code startForeground}) always runs first; native load and
 * {@code Launcher} class resolution must wait until after that, or the system
 * kills the UI process (exit reason 4).
 */
final class BuilderStartPolicy {
    enum Outcome {
        /** Another build is running; only the FGS handshake was needed. */
        BUSY_HANDSHAKE_ONLY,
        /** No roms / games path; tear the idle FGS down. */
        IDLE_EMPTY,
        /** Handshake done; load native and start the worker. */
        START_WORK
    }

    /**
     * Ordered phases that must not be reordered on a cold {@code :builder}
     * start. Documented for regression tests; the Service follows this order.
     */
    static final List<String> COLD_START_ORDER = Collections.unmodifiableList(Arrays.asList(
            "ensureForeground",
            "decideOutcome",
            "ensureNative",
            "attachLauncherContentIntent"
    ));

    private BuilderStartPolicy() {}

    /**
     * @param busy whether a worker is already compiling
     * @param romCount number of ROM URIs in the start Intent
     * @param gamesPath packs / games root from the Intent
     */
    static Outcome afterHandshake(boolean busy, int romCount, String gamesPath) {
        if (busy) {
            return Outcome.BUSY_HANDSHAKE_ONLY;
        }
        if (romCount <= 0 || gamesPath == null || gamesPath.isEmpty()) {
            return Outcome.IDLE_EMPTY;
        }
        return Outcome.START_WORK;
    }

    /** Content intent may resolve {@code Launcher} only after foreground. */
    static boolean mayResolveLauncherClass(boolean foregroundAnswered) {
        return foregroundAnswered;
    }

    /** Native library load only after foreground (and not when idle/busy-only). */
    static boolean mayLoadNative(Outcome outcome, boolean foregroundAnswered) {
        return foregroundAnswered && outcome == Outcome.START_WORK;
    }
}
