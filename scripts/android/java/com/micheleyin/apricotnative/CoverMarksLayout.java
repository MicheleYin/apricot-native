package com.micheleyin.apricotnative;

/**
 * Pure layout math for {@link CoverMarks} (mark diameter from cover dp). JDK-testable.
 */
final class CoverMarksLayout {
    private CoverMarksLayout() {}

    /** Mark diameter for a cover of this size (dp): 24 at 150+, never under 18. */
    static int size(float coverDp) {
        return Math.round(Math.max(18f, Math.min(24f, coverDp * 0.16f)));
    }
}
