package com.micheleyin.apricotnative;

/**
 * Rules for reusing a view across chrome rebuilds (settings button on the
 * library toolbar). {@code removeAllViews()} on the host does not clear the
 * child's parent pointer on the old trailing row — re-adding without detach
 * threw "The specified child already has a parent" and crashed Build → library.
 */
final class ViewReparent {
    private ViewReparent() {}

    /** Whether {@code removeView} is required before {@code addView}. */
    static boolean needsDetach(boolean childHasParent) {
        return childHasParent;
    }

    /**
     * Safe to add when the child has no parent, or after an explicit detach.
     *
     * @param childHasParent current parent association
     * @param detachCalled whether detachFromParent already ran
     */
    static boolean canAdd(boolean childHasParent, boolean detachCalled) {
        return !childHasParent || detachCalled;
    }
}
