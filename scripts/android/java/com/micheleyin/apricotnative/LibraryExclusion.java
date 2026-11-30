package com.micheleyin.apricotnative;

import android.content.SharedPreferences;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;

/**
 * Title IDs hidden from the library without deleting pack files. The packs
 * root is scanned; without this set, Rescan would re-add every folder that
 * still has {@code game.3ds}.
 */
final class LibraryExclusion {
    static final String PREF = "library_hidden";

    private LibraryExclusion() {}

    static Set<String> hidden(SharedPreferences prefs) {
        return LibraryExclusionIds.normalize(prefs.getStringSet(PREF, Collections.emptySet()));
    }

    static boolean isHidden(SharedPreferences prefs, String id) {
        if (id == null || id.isEmpty()) return false;
        return hidden(prefs).contains(id.toUpperCase(Locale.ROOT));
    }

    static void hide(SharedPreferences prefs, String id) {
        Set<String> next = LibraryExclusionIds.withHidden(
                prefs.getStringSet(PREF, Collections.emptySet()), id);
        prefs.edit().putStringSet(PREF, next).apply();
    }

    static void unhide(SharedPreferences prefs, String id) {
        Set<String> next = LibraryExclusionIds.withoutHidden(
                prefs.getStringSet(PREF, Collections.emptySet()), id);
        SharedPreferences.Editor edit = prefs.edit();
        if (next.isEmpty()) {
            edit.remove(PREF);
        } else {
            edit.putStringSet(PREF, next);
        }
        edit.apply();
    }

    static int clearAll(SharedPreferences prefs) {
        int count = hidden(prefs).size();
        prefs.edit().remove(PREF).apply();
        return count;
    }
}
