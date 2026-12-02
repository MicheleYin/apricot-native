package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class LibraryReadinessTest {
    public static void main(String[] args) throws Exception {
        File work = new File(".library-readiness-test");
        remove(work);
        if (!work.mkdirs()) {
            throw new IOException("could not create test workspace");
        }
        try {
            File gameFolder = new File(work, "game");
            File appFiles = new File(work, "app");
            check(gameFolder.mkdirs() && appFiles.mkdirs(), "create test folders");
            File codeFile = new File(appFiles, "compiled-code");

            check(!LibraryReadiness.ready(gameFolder, codeFile), "missing ROM is not ready");
            write(codeFile, "compiled code");
            check(!LibraryReadiness.ready(gameFolder, codeFile), "missing compiled code is not ready");

            write(new File(gameFolder, "game.3ds"), "game data");
            check(LibraryReadiness.ready(gameFolder, codeFile), "ROM and compiled code are ready");

            write(new File(appFiles, "build.metadata"), "stale build metadata");
            check(LibraryReadiness.ready(gameFolder, codeFile),
                    "stale build metadata does not override the required artifacts");

            check(LibraryReadiness.matches(LibraryReadiness.FILTER_ALL, true)
                            && LibraryReadiness.matches(LibraryReadiness.FILTER_ALL, false),
                    "All filter matches both readiness states");
            check(LibraryReadiness.matches(LibraryReadiness.FILTER_READY, true)
                            && !LibraryReadiness.matches(LibraryReadiness.FILTER_READY, false),
                    "Ready filter matches only ready libraries");
            check(!LibraryReadiness.matches(LibraryReadiness.FILTER_BUILD_NEEDED, true)
                            && LibraryReadiness.matches(LibraryReadiness.FILTER_BUILD_NEEDED, false),
                    "Build needed filter matches only unready libraries");
            check(!LibraryReadiness.matches(-1, true)
                            && !LibraryReadiness.matches(99, false),
                    "invalid filters do not match");

            check(LibraryReadiness.matches(LibraryReadiness.FILTER_BUILDING, false, true)
                            && !LibraryReadiness.matches(LibraryReadiness.FILTER_BUILDING, true, false),
                    "Building filter matches only games that are building");
            check(LibraryReadiness.matches(LibraryReadiness.FILTER_ALL, true, true),
                    "All filter still includes a building game");
            check(!LibraryReadiness.matches(LibraryReadiness.FILTER_READY, true, true)
                            && !LibraryReadiness.matches(LibraryReadiness.FILTER_BUILD_NEEDED, false, true),
                    "Ready and Build needed hide building games like peanuts");
            check(!LibraryReadiness.showFilterTabs(0, 3, 0)
                            && !LibraryReadiness.showFilterTabs(0, 0, 3)
                            && LibraryReadiness.showFilterTabs(1, 0, 0)
                            && LibraryReadiness.showFilterTabs(0, 3, 2),
                    "filter tabs appear only when they distinguish home states");
        } finally {
            remove(work);
        }
        System.out.println("LibraryReadinessTest passed");
    }

    private static void write(File file, String contents) throws IOException {
        Files.write(file.toPath(), contents.getBytes(StandardCharsets.UTF_8));
    }

    private static void remove(File file) throws IOException {
        if (!file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) {
                throw new IOException("could not list " + file);
            }
            for (File child : children) {
                remove(child);
            }
        }
        if (!file.delete()) {
            throw new IOException("could not remove " + file);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
