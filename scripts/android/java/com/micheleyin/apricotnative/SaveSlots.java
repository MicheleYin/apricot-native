package com.micheleyin.apricotnative;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Save-state slots beside a pack's data folder, with a picture of that moment. */
final class SaveSlots {
    static final int COUNT = 3;

    private SaveSlots() {}

    static File dataDir(File gameFolder) {
        return gameFolder == null ? null : new File(gameFolder, "data");
    }

    static File stateFile(File data, int slot) {
        return new File(data, "state-" + slot + ".bin");
    }

    static File pictureFile(File data, int slot) {
        return new File(data, "state-" + slot + ".png");
    }

    static boolean saved(File data, int slot) {
        return data != null && slot >= 1 && slot <= COUNT && stateFile(data, slot).isFile();
    }

    static boolean pictured(File data, int slot) {
        return data != null && slot >= 1 && slot <= COUNT && pictureFile(data, slot).isFile();
    }

    static String whenLabel(long epochMs) {
        if (epochMs <= 0L) return "";
        return new SimpleDateFormat("d MMM, HH:mm", Locale.US).format(new Date(epochMs));
    }

    static String slotSummary(File data, int slot) {
        if (!saved(data, slot)) return "Empty";
        String when = whenLabel(stateFile(data, slot).lastModified());
        return when.isEmpty() ? "Saved" : when;
    }
}
