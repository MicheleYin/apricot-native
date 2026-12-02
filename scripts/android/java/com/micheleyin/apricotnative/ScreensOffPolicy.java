package com.micheleyin.apricotnative;

/**
 * Pure rules for {@link ScreensOff}: which secondary displays may be blanked.
 * Kept free of {@code android.*} so JDK tests cover cable-vs-TV eligibility.
 */
final class ScreensOffPolicy {
    private ScreensOffPolicy() {}

    /**
     * @param role               {@link ScreenRole#DEVICE} / {@link ScreenRole#TV} / …
     * @param valid              display still valid
     * @param displayId          candidate display id
     * @param activityDisplayId  activity's own display (already covered by the Dialog)
     */
    static boolean coverableSecondary(int role, boolean valid, int displayId,
            int activityDisplayId) {
        return valid && displayId != activityDisplayId && role == ScreenRole.DEVICE;
    }
}
