package com.micheleyin.apricotnative;

/** Tracks a library Y press so its release is not reused by the page it opens. */
final class LibraryYPress {
    private long downTime = -1L;

    void startedInLibrary(long downTime) {
        this.downTime = downTime;
    }

    boolean consumeRelease(long downTime) {
        boolean matches = this.downTime >= 0L && this.downTime == downTime;
        this.downTime = -1L;
        return matches;
    }
}
