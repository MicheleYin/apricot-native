package com.micheleyin.apricotnative;

/** JVM checks for pad face-button glyph families (Peanuts PadGlyphsJvmTest). */
public final class PadGlyphsTest {
    public static void main(String[] args) {
        int ps = PadGlyphs.PLAYSTATION;
        int letters = PadGlyphs.LETTERS;
        check(PadGlyphs.styleOf(0x054c) == ps, "Sony: PlayStation shapes");
        check(PadGlyphs.styleOf(0x045e) == letters, "Microsoft: letters");
        check(PadGlyphs.styleOf(0x057e) == letters, "Nintendo: letters");
        check(PadGlyphs.styleOf(0) == letters, "no vendor: letters");
        check(PadGlyphs.shape(ps, "A").equals("cross"), "A on PlayStation → cross");
        check(PadGlyphs.shape(ps, "B").equals("circle"), "B → circle");
        check(PadGlyphs.shape(ps, "X").equals("square"), "X → square");
        check(PadGlyphs.shape(ps, "Y").equals("triangle"), "Y → triangle");
        check(PadGlyphs.shape(ps, "L").equals("L1"), "L → L1");
        check(PadGlyphs.shape(ps, "R").equals("R1"), "R → R1");
        check(PadGlyphs.shape(ps, "ZL").equals("ZL"), "unknown key stays");
        check(PadGlyphs.shape(letters, "A").equals("A"), "letters stay letters");
        check(PadGlyphs.shape(letters, "Y").equals("Y"), "letters: Y");
        check(PadGlyphs.shape(ps, null) == null, "no key");
        check(PadGlyphs.spoken(ps, "A").equals("cross"), "spoken: shape name");
        check(PadGlyphs.spoken(letters, "A").equals("A"), "spoken: letter");
        System.out.println("PadGlyphsTest passed");
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
