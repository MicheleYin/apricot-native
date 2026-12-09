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

        String dlc = BuildAddonWarnings.fromBuildLine(
                "== skipping DLC 0004008C00164800: missing title key");
        check(dlc != null && dlc.contains("DLC could not be baked")
                        && dlc.contains("missing title key"),
                "DLC skip toast keeps the reason: " + dlc);

        System.out.println("BuildAddonWarningsTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
