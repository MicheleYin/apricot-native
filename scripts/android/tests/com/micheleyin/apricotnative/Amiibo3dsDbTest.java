package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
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
        check(fitting.size() == 2 && "Dr. Mario".equals(fitting.get(0).name),
                "compatible Amiibo are returned in name order");
        check(fitting.get(0).toString().contains("0000000000000003"),
                "Amiibo IDs are included for list search");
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
