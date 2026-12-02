package com.micheleyin.apricotnative;

/**
 * Theme keys, copy, and colour ints — JDK-safe.
 * Android wiring lives in {@link Themes} / {@link Backdrop}.
 */
final class ThemeIds {
    static final String CLASSIC = "classic";
    static final String BLACK = "black";
    static final String PAPER = "paper";
    static final String CONTOURS = "contours";
    static final String GAMEART = "gameart";
    static final String CUSTOM = "custom";

    /** Theme page order (Wave 3C). */
    static final String[] ALL = {CLASSIC, BLACK, PAPER, CONTOURS, GAMEART, CUSTOM};

    enum Role {
        BG("anBg"),
        CARD("anCard"),
        CARD_STROKE("anCardStroke"),
        TINT("anTint"),
        BANANA("anBanana"),
        BANANA_DEEP("anBananaDeep"),
        ON_BANANA("anOnBanana"),
        TEXT("anText"),
        TEXT_2("anText2"),
        ACCENT("anAccent"),
        LEAF("anLeaf"),
        ON_LEAF("anOnLeaf"),
        DANGER("anDanger"),
        DANGER_TINT("anDangerTint"),
        WARN_TINT("anWarnTint");

        final String attr;
        Role(String attr) { this.attr = attr; }
    }

    private ThemeIds() {}

    static String known(String k) {
        if (k != null) {
            for (String a : ALL) {
                if (a.equals(k)) return a;
            }
        }
        return CLASSIC;
    }

    static String name(String k) {
        switch (known(k)) {
            case BLACK: return "Black";
            case PAPER: return "Paper";
            case CONTOURS: return "Contours";
            case GAMEART: return "Game art";
            case CUSTOM: return "Custom";
            default: return "Classic";
        }
    }

    static String line(String k) {
        switch (known(k)) {
            case BLACK: return "True black, and nothing moves.";
            case PAPER: return "Light and calm, the same day and night.";
            case CONTOURS: return "The lines of a map, standing still.";
            case GAMEART: return "The game you are on fills both screens, softly blurred.";
            case CUSTOM: return "Your own colour, with your accent.";
            default:
                return "Orchard Mist — mist surfaces and apricot CTAs. Follows Android dark mode.";
        }
    }

    static String styleName(String k) {
        switch (known(k)) {
            case BLACK: return "Black";
            case PAPER: return "Paper";
            case CONTOURS: return "Contours";
            case GAMEART: return "GameArt";
            case CUSTOM: return "Custom";
            default: return "Classic";
        }
    }

    static boolean forcesLight(String k) {
        return PAPER.equals(known(k));
    }

    static boolean paintsBackdrop(String k) {
        k = known(k);
        return BLACK.equals(k) || PAPER.equals(k) || CONTOURS.equals(k)
                || GAMEART.equals(k) || CUSTOM.equals(k);
    }

    /** Themes that need Choreographer frames for Backdrop. */
    static boolean backdropMoves(String k) {
        return GAMEART.equals(known(k));
    }

    static int classic(Role role, boolean dark) {
        return colour(role, CLASSIC, dark);
    }

    static int colour(Role role, String themeKey, boolean dark) {
        if (role == null) return dark ? 0xFFF5F1EA : 0xFF14110F;
        String k = known(themeKey);
        if (BLACK.equals(k)) return black(role);
        if (PAPER.equals(k)) return paper(role);
        if (CONTOURS.equals(k)) return contours(role);
        if (GAMEART.equals(k) || CUSTOM.equals(k)) return gameart(role);
        return orchard(role, dark);
    }

    private static int orchard(Role role, boolean dark) {
        switch (role) {
            case BG: return dark ? 0xFF121614 : 0xFFEEF2F0;
            case CARD: return dark ? 0xFF1C221F : 0xFFF7F9F8;
            case CARD_STROKE: return dark ? 0xFF2A332E : 0xFFD5DDD8;
            case TINT: return dark ? 0xFF3A2A22 : 0xFFFFE0D0;
            case BANANA: return 0xFFFF6B35;
            case BANANA_DEEP: return 0xFFE04E1C;
            case ON_BANANA: return 0xFF1A100C;
            case TEXT: return dark ? 0xFFF5F1EA : 0xFF14110F;
            case TEXT_2: return dark ? 0xFFA89A8C : 0xFF5C6B63;
            case ACCENT: return dark ? 0xFFFF6B35 : 0xFFE04E1C;
            case LEAF: return dark ? 0xFF7FC79A : 0xFF2F6B4F;
            case ON_LEAF: return dark ? 0xFF10241A : 0xFFEEF2F0;
            case DANGER: return dark ? 0xFFFF9670 : 0xFFB83A12;
            case DANGER_TINT: return dark ? 0xFF3D2016 : 0xFFFDE3D8;
            case WARN_TINT: return dark ? 0xFF3F2A18 : 0xFFFFE8D6;
            default: return dark ? 0xFFF5F1EA : 0xFF14110F;
        }
    }

    private static int black(Role role) {
        switch (role) {
            case BG: return 0xFF000000;
            case CARD: return 0xFF141210;
            case CARD_STROKE: return 0xFF2A2622;
            case TINT: return 0xFF221F1B;
            case BANANA: return 0xFFFFD43B;
            case BANANA_DEEP: return 0xFFF2B705;
            case ON_BANANA: return 0xFF3B2611;
            case TEXT: return 0xFFF7F2EA;
            case TEXT_2: return 0xFFADA497;
            case ACCENT: return 0xFFFFD43B;
            case LEAF: return 0xFF7FC79A;
            case ON_LEAF: return 0xFF0E2117;
            case DANGER: return 0xFFFF8A65;
            case DANGER_TINT: return 0xFF2B1510;
            case WARN_TINT: return 0xFF2B2311;
            default: return 0xFFF7F2EA;
        }
    }

    private static int paper(Role role) {
        switch (role) {
            case BG: return 0xFFF5F2EA;
            case CARD: return 0xFFFFFDF8;
            case CARD_STROKE: return 0xFFE3DDD0;
            case TINT: return 0xFFECE6DA;
            case BANANA: return 0xFF2D5BA8;
            case BANANA_DEEP: return 0xFF24498A;
            case ON_BANANA: return 0xFFFFFFFF;
            case TEXT: return 0xFF1E2226;
            case TEXT_2: return 0xFF5A616B;
            case ACCENT: return 0xFF2D5BA8;
            case LEAF: return 0xFF2E7A4E;
            case ON_LEAF: return 0xFFFFFFFF;
            case DANGER: return 0xFFB3261E;
            case DANGER_TINT: return 0xFFF8DEDB;
            case WARN_TINT: return 0xFFF4E6C2;
            default: return 0xFF1E2226;
        }
    }

    private static int contours(Role role) {
        switch (role) {
            case BG: return 0xFF12171A;
            case CARD: return 0xFF1A2125;
            case CARD_STROKE: return 0xFF2A3338;
            case TINT: return 0xFF232C31;
            case BANANA: return 0xFFFF9F5A;
            case BANANA_DEEP: return 0xFFF07F33;
            case ON_BANANA: return 0xFF2E1404;
            case TEXT: return 0xFFECEFEA;
            case TEXT_2: return 0xFFA3AEAA;
            case ACCENT: return 0xFFFF9F5A;
            case LEAF: return 0xFF8BD3A4;
            case ON_LEAF: return 0xFF0F2418;
            case DANGER: return 0xFFFF8C82;
            case DANGER_TINT: return 0xFF3A1D1B;
            case WARN_TINT: return 0xFF352A18;
            default: return 0xFFECEFEA;
        }
    }

    private static int gameart(Role role) {
        switch (role) {
            case BG: return 0xFF0E0D0C;
            case CARD: return 0xFF1A1816;
            case CARD_STROKE: return 0xFF2E2A26;
            case TINT: return 0xFF24201C;
            case BANANA: return 0xFFFFD43B;
            case BANANA_DEEP: return 0xFFF2B705;
            case ON_BANANA: return 0xFF3B2611;
            case TEXT: return 0xFFF7F2EA;
            case TEXT_2: return 0xFFB8AFA3;
            case ACCENT: return 0xFFFFD43B;
            case LEAF: return 0xFF7FC79A;
            case ON_LEAF: return 0xFF0E2117;
            case DANGER: return 0xFFFF8A65;
            case DANGER_TINT: return 0xFF2B1510;
            case WARN_TINT: return 0xFF2B2311;
            default: return 0xFFF7F2EA;
        }
    }
}
