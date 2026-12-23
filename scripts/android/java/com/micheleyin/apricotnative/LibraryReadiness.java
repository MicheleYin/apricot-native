package com.micheleyin.apricotnative;

import java.io.File;

final class LibraryReadiness {
    static final int FILTER_ALL = 0;
    static final int FILTER_READY = 1;
    static final int FILTER_BUILD_NEEDED = 2;
    /** Games currently building or queued behind an active build (peanuts Building). */
    static final int FILTER_BUILDING = 3;

    private LibraryReadiness() {
    }

    static boolean ready(File gameFolder, File codeFile) {
        if (gameFolder != null && "download-play".equals(gameFolder.getName())) {
            return gameFolder.isDirectory();
        }
        return gameFolder != null
                && codeFile != null
                && new File(gameFolder, "game.3ds").isFile()
                && codeFile.isFile();
    }

    static boolean matches(int filter, boolean ready) {
        return matches(filter, ready, false);
    }

    /**
     * Filter rules aligned with peanuts Home: Building games only appear under
     * All and Building; Ready / Build needed hide them so progress lives on
     * the Building chip and the cover/card.
     */
    static boolean matches(int filter, boolean ready, boolean building) {
        if (filter == FILTER_BUILDING) {
            return building;
        }
        if (building && (filter == FILTER_READY || filter == FILTER_BUILD_NEEDED)) {
            return false;
        }
        return filter == FILTER_ALL
                || (filter == FILTER_READY && ready)
                || (filter == FILTER_BUILD_NEEDED && !ready);
    }

    /**
     * Peanuts Builds pin: the live build card sits only under the Building
     * filter, never on All / Ready / Build needed.
     */
    static boolean showPinnedBuildCard(int filter, boolean hasPinned) {
        return hasPinned && filter == FILTER_BUILDING;
    }

    /** Show Home's tab row only when it distinguishes states or exposes active builds. */
    static boolean showFilterTabs(int building, int ready, int buildNeeded) {
        return building > 0 || ready > 0 && buildNeeded > 0;
    }
}
