package com.micheleyin.apricotnative;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Offline AmiiboAPI compatibility data for 3DS title IDs only. */
final class Amiibo3dsDb {
    static final class Amiibo {
        final String id;
        final String name;
        final String amiiboSeries;
        final String gameSeries;
        final String type;

        Amiibo(String id, String name, String amiiboSeries, String gameSeries, String type) {
            this.id = id;
            this.name = name;
            this.amiiboSeries = amiiboSeries;
            this.gameSeries = gameSeries;
            this.type = type;
        }

        @Override public String toString() {
            return name + " · " + id;
        }
    }

    private final Map<String, Amiibo> amiiboById = new LinkedHashMap<>();
    private final Map<String, String> gameNames = new LinkedHashMap<>();
    private final Map<String, Set<String>> amiiboByGame = new LinkedHashMap<>();
    private String source = "";

    static Amiibo3dsDb parse(Reader reader) throws IOException {
        Amiibo3dsDb db = new Amiibo3dsDb();
        BufferedReader lines = new BufferedReader(reader);
        for (String line; (line = lines.readLine()) != null; ) {
            if (line.startsWith("# AmiiboAPI")) db.source = line.substring(2);
            if (line.isEmpty() || line.charAt(0) == '#') continue;
            String[] fields = line.split("\t", -1);
            switch (fields[0]) {
                case "A":
                    if (fields.length != 6 || !validId(fields[1])) {
                        throw new IOException("invalid Amiibo catalog row");
                    }
                    db.amiiboById.put(fields[1].toLowerCase(Locale.ROOT),
                            new Amiibo(fields[1].toLowerCase(Locale.ROOT), fields[2],
                                    fields[3], fields[4], fields[5]));
                    break;
                case "G":
                    if (fields.length != 3 || !validId(fields[1])) {
                        throw new IOException("invalid 3DS title row");
                    }
                    db.gameNames.put(fields[1].toUpperCase(Locale.ROOT), fields[2]);
                    break;
                case "M":
                    if (fields.length != 3 || !validId(fields[1])) {
                        throw new IOException("invalid Amiibo compatibility row");
                    }
                    Set<String> ids = db.amiiboByGame.computeIfAbsent(
                            fields[1].toUpperCase(Locale.ROOT), ignored -> new LinkedHashSet<>());
                    if (!fields[2].isEmpty()) {
                        for (String rawId : fields[2].split(",")) {
                            if (!validId(rawId)) throw new IOException("invalid Amiibo ID in compatibility row");
                            String id = rawId.toLowerCase(Locale.ROOT);
                            if (!db.amiiboById.containsKey(id)) {
                                throw new IOException("compatibility row refers to an unknown Amiibo");
                            }
                            ids.add(id);
                        }
                    }
                    break;
                default:
                    throw new IOException("unknown Amiibo database row: " + fields[0]);
            }
        }
        for (String title : db.amiiboByGame.keySet()) {
            if (!db.gameNames.containsKey(title)) {
                throw new IOException("compatibility row has no 3DS title name");
            }
        }
        return db;
    }

    String source() {
        return source;
    }

    int amiiboCount() {
        return amiiboById.size();
    }

    int gameCount() {
        return gameNames.size();
    }

    boolean usedBy(String titleId) {
        return titleId != null && amiiboByGame.containsKey(titleId.toUpperCase(Locale.ROOT));
    }

    String gameName(String titleId) {
        return titleId == null ? null : gameNames.get(titleId.toUpperCase(Locale.ROOT));
    }

    Amiibo byId(String id) {
        return id == null ? null : amiiboById.get(id.toLowerCase(Locale.ROOT));
    }

    List<Amiibo> fitting(String titleId) {
        Set<String> ids = titleId == null ? null : amiiboByGame.get(titleId.toUpperCase(Locale.ROOT));
        if (ids == null) return Collections.emptyList();
        List<Amiibo> result = new ArrayList<>();
        for (String id : ids) result.add(amiiboById.get(id));
        result.sort(Comparator.comparing((Amiibo item) -> item.name.toLowerCase(Locale.ROOT))
                .thenComparing(item -> item.id));
        return result;
    }

    private static boolean validId(String value) {
        if (value == null || value.length() != 16) return false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')
                    || (c >= 'A' && c <= 'F'))) return false;
        }
        return true;
    }
}
