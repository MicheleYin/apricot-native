package com.micheleyin.apricotnative;

/**
 * Maps kit / Builder log lines about title-update and DLC bake gaps into
 * short player-facing warnings. JDK-only so CI can lock the soft-skip copy.
 */
final class BuildAddonWarnings {
    private BuildAddonWarnings() {}

    /** Soft-skip line from the kit when an encrypted update or DLC cannot be baked. */
    static String fromBuildLine(String line) {
        if (line == null) {
            return null;
        }
        boolean update = line.contains("skipping title update");
        boolean dlc = line.contains("skipping DLC ");
        if (!update && !dlc) {
            return null;
        }
        int colon = line.indexOf(':');
        String detail = colon >= 0 && colon + 1 < line.length()
                ? line.substring(colon + 1).trim()
                : "could not decrypt";
        if (detail.isEmpty()) {
            detail = "could not decrypt";
        }
        return update
                ? "Game update could not be baked (" + detail + "). Built base game only."
                : "DLC could not be baked (" + detail + "). Rebuild after checking aes_keys.txt.";
    }
}
