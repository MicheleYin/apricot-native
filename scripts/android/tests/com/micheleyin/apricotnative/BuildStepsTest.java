package com.micheleyin.apricotnative;

/** JDK-only checks for Builds stage mapping, ETA words, and Building pin policy. */
public final class BuildStepsTest {
    public static void main(String[] args) {
        check(BuildSteps.COUNT == 5, "five 3DS stages");
        check(BuildSteps.NAMES.length == BuildSteps.COUNT, "NAMES matches COUNT");
        check(BuildSteps.stageFromNote("") == BuildSteps.PREPARING, "empty → preparing");
        check(BuildSteps.stageFromNote("Unpacking the C compiler") == BuildSteps.COMPILER,
                "llvm/compiler unpack");
        check(BuildSteps.stageFromNote("Compiling, 3 of 12 files") == BuildSteps.RECOMPILING,
                "compiling files");
        check(BuildSteps.stageFromNote("Baking shaders") == BuildSteps.SHADERS, "shaders");
        check(BuildSteps.stageFromNote("Writing pack") == BuildSteps.INSTALLING, "install pack");
        check(BuildSteps.stageFromNote("Settling into packs") == BuildSteps.INSTALLING,
                "settling install");
        check(BuildSteps.stageFromNote("Title update bake") == BuildSteps.PREPARING,
                "title update prep");
        check(BuildSteps.name(BuildSteps.RECOMPILING).equals("Recompiling"), "stage name");
        check(BuildSteps.name(-1).isEmpty() && BuildSteps.name(99).isEmpty(),
                "out of range stage name empty");

        check(BuildSteps.placeText(1, 3).equals("1 of 3"), "queue place");
        check(BuildSteps.placeText(0, 3).equals("Queued"), "invalid place");
        check(BuildSteps.placeText(2, 0).equals("Queued"), "invalid of");

        BuildSteps.Waiting w = new BuildSteps.Waiting("id", "", 2, 4);
        check(w.name.equals("id"), "waiting falls back to id");
        check(BuildSteps.placeText(w.place, w.of).equals("2 of 4"), "waiting place text");

        check(BuildTime.leftWords(-1).isEmpty(), "unknown ETA empty");
        check(BuildTime.leftWords(30_000).equals("Less than a minute left"), "sub-minute");
        check(BuildTime.leftWords(60_000).equals("About 1 min left"), "one minute");
        check(BuildTime.leftWords(150_000).equals("About 3 min left"), "rounded minutes");

        long start = 1_000_000L;
        check(BuildTime.leftMs(0, 50, start + 60_000) < 0, "no start → unknown");
        check(BuildTime.leftMs(start, 2, start + 60_000) < 0, "percent under 3 → unknown");
        check(BuildTime.leftMs(start, 50, start + 2_000) < 0, "too early → unknown");
        long left = BuildTime.leftMs(start, 25, start + 60_000);
        check(left > 0, "ETA positive mid-build");
        // 25% in 60s → ~180s remaining
        check(left >= 170_000 && left <= 190_000, "ETA roughly 3× elapsed remaining");

        check(!LibraryReadiness.showPinnedBuildCard(LibraryReadiness.FILTER_ALL, true),
                "pin omitted on All");
        check(!LibraryReadiness.showPinnedBuildCard(LibraryReadiness.FILTER_READY, true),
                "pin omitted on Ready");
        check(!LibraryReadiness.showPinnedBuildCard(LibraryReadiness.FILTER_BUILD_NEEDED, true),
                "pin omitted on Build needed");
        check(!LibraryReadiness.showPinnedBuildCard(LibraryReadiness.FILTER_BUILDING, false),
                "no pin without progress");
        check(LibraryReadiness.showPinnedBuildCard(LibraryReadiness.FILTER_BUILDING, true),
                "pin only on Building");

        System.out.println("BuildStepsTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
