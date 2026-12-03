package com.micheleyin.apricotnative;

public final class LibraryYPressTest {
    public static void main(String[] args) {
        LibraryYPress press = new LibraryYPress();
        press.startedInLibrary(100L);
        check(press.consumeRelease(100L), "consume release belonging to library press");
        check(!press.consumeRelease(100L), "do not consume another release");

        press.startedInLibrary(200L);
        check(!press.consumeRelease(201L), "do not consume a different press release");
        check(!press.consumeRelease(200L), "mismatched release clears stale press");
        System.out.println("LibraryYPressTest passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
