package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/** Per-game Amiibo application-area files under a settled game pack. */
final class AmiiboGameData {
    private static final Pattern KEY = Pattern.compile("[0-9a-f]{16}-[0-9a-f]{14}");
    private static final Pattern AREA = Pattern.compile("area-[0-9a-fA-F]{8}\\.bin");

    static final class Saved {
        final String id;
        final String uid;
        final int areaCount;

        Saved(String id, String uid, int areaCount) {
            this.id = id;
            this.uid = uid;
            this.areaCount = areaCount;
        }

        String key() {
            return id + "-" + uid;
        }
    }

    private AmiiboGameData() {}

    static List<Saved> list(File gameFolder) throws IOException {
        File root = root(gameFolder);
        if (!root.exists()) return Collections.emptyList();
        if (!root.isDirectory()) throw new IOException("Amiibo data path is not a directory: " + root);

        File[] directories = root.listFiles();
        if (directories == null) throw new IOException("Could not list Amiibo data in " + root);
        Arrays.sort(directories, Comparator.comparing(File::getName));

        List<Saved> saved = new ArrayList<>();
        File canonicalRoot = root.getCanonicalFile();
        for (File directory : directories) {
            String key = directory.getName();
            if (!directory.isDirectory() || !KEY.matcher(key).matches()) continue;
            File canonicalDirectory = directory.getCanonicalFile();
            if (!canonicalRoot.equals(canonicalDirectory.getParentFile())) continue;

            File[] areas = directory.listFiles((parent, name) -> AREA.matcher(name).matches());
            if (areas == null) throw new IOException("Could not list Amiibo data in " + directory);
            int count = 0;
            for (File area : areas) if (area.isFile()) count++;
            if (count > 0) {
                saved.add(new Saved(key.substring(0, 16), key.substring(17), count));
            }
        }
        return saved;
    }

    static int reset(File gameFolder, Saved amiibo) throws IOException {
        if (amiibo == null || !validIdentity(amiibo.id, amiibo.uid)) {
            throw new IOException("Invalid Amiibo identity");
        }
        File root = root(gameFolder);
        if (!root.exists()) return 0;
        if (!root.isDirectory()) throw new IOException("Amiibo data path is not a directory: " + root);

        File directory = new File(root, amiibo.key());
        if (!directory.exists()) return 0;
        if (!directory.isDirectory()
                || !root.getCanonicalFile().equals(directory.getCanonicalFile().getParentFile())) {
            throw new IOException("Amiibo data folder is not a safe game-data child: " + directory);
        }
        File[] areas = directory.listFiles((parent, name) -> AREA.matcher(name).matches());
        if (areas == null) throw new IOException("Could not list Amiibo data in " + directory);

        int deleted = 0;
        for (File area : areas) {
            if (!area.isFile()) continue;
            if (!area.delete()) throw new IOException("Could not delete Amiibo game data: " + area);
            deleted++;
        }
        String[] remaining = directory.list();
        if (remaining == null) throw new IOException("Could not inspect Amiibo folder: " + directory);
        if (remaining.length == 0 && !directory.delete()) {
            throw new IOException("Could not remove empty Amiibo folder: " + directory);
        }
        return deleted;
    }

    private static File root(File gameFolder) throws IOException {
        if (gameFolder == null) throw new IOException("The game folder is unavailable");
        return new File(new File(gameFolder, "data"), "amiibo");
    }

    private static boolean validIdentity(String id, String uid) {
        return id != null && id.matches("[0-9a-f]{16}")
                && uid != null && uid.matches("[0-9a-f]{14}");
    }
}
