package com.micheleyin.apricotnative;

/** JDK-only checks for title-update / DLC bake warning copy. */
public final class BuildAddonWarningsTest {
    public static void main(String[] args) {
        check(BuildAddonWarnings.fromBuildLine(null) == null, "null line");
        check(BuildAddonWarnings.fromBuildLine("== baking title update") == null,
                "bake progress is not a skip warning");
        String skip = BuildAddonWarnings.fromBuildLine(
                "== skipping title update Mario Kart 7 Update.cia: missing title key");
        check(skip != null && skip.contains("Built base game only."),
                "skip warning keeps playing base: " + skip);
        check(skip.contains("missing title key"), "skip warning keeps kit detail");

        String noDetail = BuildAddonWarnings.fromBuildLine("== skipping title update foo.cia");
        check(noDetail != null && noDetail.contains("could not decrypt"),
                "missing colon uses fallback detail: " + noDetail);

        String emptyDetail = BuildAddonWarnings.fromBuildLine("== skipping title update x:");
        check(emptyDetail != null && emptyDetail.contains("could not decrypt"),
                "empty detail after colon falls back");

        check(BuildAddonWarnings.dlcNotBaked(null) == null, "null DLC names");
        check(BuildAddonWarnings.dlcNotBaked("") == null, "empty DLC names");
        String dlc = BuildAddonWarnings.dlcNotBaked("DLC.cia");
        check(dlc != null && dlc.contains("DLC.cia") && dlc.contains("not applied"),
                "DLC toast names the dump: " + dlc);

        System.out.println("BuildAddonWarningsTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
