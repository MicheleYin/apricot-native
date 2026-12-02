package com.micheleyin.apricotnative;

/**
 * Maps kit / Builder log lines about title-update and DLC bake gaps into
 * short player-facing warnings. JDK-only so CI can lock the soft-skip copy.
 */
final class BuildAddonWarnings {
    private BuildAddonWarnings() {}

    /**
     * Soft-skip line from the kit when an encrypted update cannot be baked
     * ({@code == skipping title update …}).
     *
     * @return toast text, or null when the line is not a skip warning
     */
    static String fromBuildLine(String line) {
        if (line == null || !line.contains("skipping title update")) {
            return null;
        }
        int colon = line.indexOf(':');
        String detail = colon >= 0 && colon + 1 < line.length()
                ? line.substring(colon + 1).trim()
                : "could not decrypt";
        if (detail.isEmpty()) {
            detail = "could not decrypt";
        }
        return "Game update could not be baked (" + detail + "). Built base game only.";
    }

    /** Toast when DLC dumps sit beside a base but DLC bake is not supported yet. */
    static String dlcNotBaked(String names) {
        if (names == null || names.isEmpty()) {
            return null;
        }
        return "DLC " + names + " was found but is not applied yet.";
    }
}
