package com.micheleyin.apricotnative;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure library rules shared by cover badges and alphabet navigation. */
final class HomeLibraryPolicy {
    private static final long NEW_WINDOW_MILLIS = 14L * 24 * 60 * 60 * 1000;

    private HomeLibraryPolicy() {}

    static boolean isNew(long addedAt, long lastPlayed, long now) {
        long age = now - addedAt;
        return addedAt > 0 && lastPlayed <= 0 && age >= 0 && age < NEW_WINDOW_MILLIS;
    }

    static String letter(String title) {
        String normalized = Normalizer.normalize(title == null ? "" : title.trim(),
                Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        if (normalized.isEmpty()) return "#";
        int first = Character.toUpperCase(normalized.codePointAt(0));
        return first >= 'A' && first <= 'Z' ? String.valueOf((char) first) : "#";
    }

    static LinkedHashMap<String, Integer> firstIndexes(List<String> titles) {
        LinkedHashMap<String, Integer> indexes = new LinkedHashMap<>();
        if (titles == null) return indexes;
        for (int i = 0; i < titles.size(); i++) {
            String letter = letter(titles.get(i));
            if (!indexes.containsKey(letter)) indexes.put(letter, i);
        }
        return indexes;
    }

    static int jump(List<String> titles, int currentIndex, int direction) {
        Map<String, Integer> indexes = firstIndexes(titles);
        if (indexes.size() < 2 || direction == 0) return -1;
        String currentLetter = currentIndex >= 0 && currentIndex < titles.size()
                ? letter(titles.get(currentIndex)) : null;
        List<String> letters = new java.util.ArrayList<>(indexes.keySet());
        int position = letters.indexOf(currentLetter);
        if (position < 0) position = direction > 0 ? -1 : 0;
        int next = Math.floorMod(position + (direction > 0 ? 1 : -1), letters.size());
        return indexes.get(letters.get(next));
    }
}
