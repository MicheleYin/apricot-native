package com.micheleyin.apricotnative;

/** Shared Play Coins count shown in the library and edited in Settings. */
final class PlayCoins {
    static final int FIRST = 42;
    static final int MAX = 300;

    private PlayCoins() {}

    /** Coins from a settings.toml value, or the unused-console count. */
    static int parse(String raw) {
        if (raw == null) return FIRST;
        String text = raw.trim().replace("\"", "");
        if (text.isEmpty()) return FIRST;
        try {
            return clamp(Integer.parseInt(text));
        } catch (NumberFormatException ignored) {
            return FIRST;
        }
    }

    static int clamp(int coins) {
        if (coins < 0) return 0;
        if (coins > MAX) return MAX;
        return coins;
    }

    /** Library and settings label, such as "42 Play Coins". */
    static String label(int coins) {
        return clamp(coins) + " Play Coins";
    }

    /** Settings row description. */
    static String description(int coins) {
        return "Current: " + label(coins) + ". Shared by every game, 0 to 300.";
    }
}
