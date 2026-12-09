package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/** JDK-only checks for the bundled 3DS compatibility table. */
public final class Amiibo3dsDbTest {
    private static int checks;

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        String title = "00040000000EDF00";
        Amiibo3dsDb fixture = Amiibo3dsDb.parse(new StringReader(
                "# AmiiboAPI (MIT)\n"
                        + "A\t0000000000000002\tMario\tSuper Mario Bros.\tMario\tFigure\n"
                        + "A\t0000000000000003\tDr. Mario\tSuper Smash Bros.\tMario\tFigure\n"
                        + "G\t" + title + "\tSuper Smash Bros. for Nintendo 3DS\n"
                        + "M\t" + title + "\t0000000000000002,0000000000000003\n"));
        List<Amiibo3dsDb.Amiibo> fitting = fixture.fitting(title.toLowerCase());
        check(fixture.amiiboCount() == 2 && fixture.gameCount() == 1, "catalog and title counts");
        check(fixture.usedBy(title) && "Super Smash Bros. for Nintendo 3DS".equals(
                fixture.gameName(title)), "game lookup is case-insensitive");
        check("Mario".equals(fixture.byId("0000000000000002").name)
                        && fixture.byId("ffffffffffffffff") == null,
                "Amiibo identity lookup is case-insensitive and handles unknown IDs");
        check(fitting.size() == 2 && "Dr. Mario".equals(fitting.get(0).name),
                "compatible Amiibo are returned in name order");
        check(fitting.get(0).toString().contains("0000000000000003"),
                "Amiibo IDs are included for list search");
        byte[] virtualTag = AmiiboVirtualTag.forCatalogEntry(fitting.get(0));
        check(virtualTag.length == 540 && virtualTag[0] == 0x04
                        && virtualTag[0x5B] == 0x03,
                "catalog entries produce a supported virtual tag identity");
        check(Arrays.equals(Arrays.copyOfRange(virtualTag, 0x54, 0x5C),
                        new byte[] {0, 0, 0, 0, 0, 0, 0, 3}),
                "virtual tag carries the catalog Amiibo ID");
        check((byte) (virtualTag[0] ^ virtualTag[1] ^ virtualTag[2] ^ virtualTag[3]) == (byte) 0x88
                        && (byte) (virtualTag[4] ^ virtualTag[5] ^ virtualTag[6]
                                ^ virtualTag[7] ^ virtualTag[8]) == 0,
                "virtual tag has valid UID check bytes");
        check(Arrays.equals(virtualTag, AmiiboVirtualTag.forCatalogEntry(fitting.get(0))),
                "virtual tag UID is stable for per-Amiibo application data");
        check(fixture.fitting("0004000000000000").isEmpty(), "unknown title has no matches");

        File bundled = new File("scripts/android/res/raw/amiibo_3ds_db.tsv");
        Amiibo3dsDb db;
        try (FileReader reader = new FileReader(bundled, StandardCharsets.UTF_8)) {
            db = Amiibo3dsDb.parse(reader);
        }
        check(db.amiiboCount() > 0 && db.gameCount() > 0, "bundled table is populated");
        check(db.source().contains("AmiiboAPI") && db.source().contains("MIT"),
                "bundled table identifies its source and license");
        check(db.usedBy(title) && !db.fitting(title).isEmpty(),
                "bundled table contains the 3DS Smash title");
        System.out.println("ok");
        System.err.println(checks + " checks");
    }
}
