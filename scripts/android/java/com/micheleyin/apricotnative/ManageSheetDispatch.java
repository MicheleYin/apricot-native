package com.micheleyin.apricotnative;

/**
 * Where to run work after dismissing the Manage sheet.
 * Posting on the sheet's own content after dismiss never runs (detached
 * RunQueue) — that caused Build to no-op. Prefer an attached host.
 */
final class ManageSheetDispatch {
    enum Host {
        /** Launcher toolbar stays attached across sheet dismiss. */
        TOOLBAR,
        /** Window decor when the toolbar host is unavailable. */
        DECOR,
        /** Last resort: run synchronously (no looper host). */
        INLINE
    }

    private ManageSheetDispatch() {}

    /**
     * @param toolbarAttached whether {@code toolbarHost} exists
     * @param decorAttached whether the activity window decor exists
     */
    static Host hostAfterDismiss(boolean toolbarAttached, boolean decorAttached) {
        if (toolbarAttached) {
            return Host.TOOLBAR;
        }
        if (decorAttached) {
            return Host.DECOR;
        }
        return Host.INLINE;
    }

    /** Sheet content must not be used as the post target after dismiss. */
    static boolean sheetContentSafeAfterDismiss() {
        return false;
    }

    /** True when the action should be {@code View.post}'d instead of run now. */
    static boolean shouldPost(Host host) {
        return host == Host.TOOLBAR || host == Host.DECOR;
    }
}
