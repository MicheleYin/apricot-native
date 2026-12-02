package com.micheleyin.apricotnative;

/**
 * Which glyphs a controller's face buttons wear so launcher key hints (Home
 * key bar, Game page footer) show the button the player holds: letters for
 * Xbox-style pads and handheld built-ins, PlayStation shapes for Sony pads.
 * Android names buttons by place ({@code BUTTON_A} is the bottom one); on a
 * DualShock / DualSense that is Cross. Plain Java for JDK tests —
 * {@link Pads#style} reads the connected pad.
 */
final class PadGlyphs {
    private PadGlyphs() {}

    static final int LETTERS = 0;
    static final int PLAYSTATION = 1;

    /** Sony USB vendor ID (DualShock 4 / DualSense, wired and Bluetooth). */
    private static final int SONY = 0x054c;

    /** Glyph family for a pad by USB vendor ID (0 or unknown → letters). */
    static int styleOf(int vendorId) {
        return vendorId == SONY ? PLAYSTATION : LETTERS;
    }

    /**
     * What a key is drawn as in a style: {@code cross}/{@code circle}/
     * {@code square}/{@code triangle}, {@code L1}/{@code R1}, or the key's
     * own letters.
     */
    static String shape(int style, String key) {
        if (style != PLAYSTATION || key == null) return key;
        switch (key) {
            case "A": return "cross";
            case "B": return "circle";
            case "X": return "square";
            case "Y": return "triangle";
            case "L": return "L1";
            case "R": return "R1";
            default: return key;
        }
    }

    /** Spoken name for TalkBack beside a glyph. */
    static String spoken(int style, String key) {
        String s = shape(style, key);
        return s == null ? "" : s;
    }
}
