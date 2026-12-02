package com.micheleyin.apricotnative;

/**
 * Theme keys, copy, and Classic (Orchard Mist) colour ints — JDK-safe.
 * Android wiring lives in {@link Themes}.
 */
final class ThemeIds {
    static final String CLASSIC = "classic";
    /** Theme page order; B/C append more keys. */
    static final String[] ALL = {CLASSIC};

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
            default: return "Classic";
        }
    }

    static String line(String k) {
        switch (known(k)) {
            default:
                return "Orchard Mist — mist surfaces and apricot CTAs. Follows Android dark mode.";
        }
    }

    static String styleName(String k) {
        switch (known(k)) {
            default: return "Classic";
        }
    }

    /** Classic Orchard Mist ints; {@code dark} = system night. */
    static int classic(Role role, boolean dark) {
        if (role == null) return dark ? 0xFFF5F1EA : 0xFF14110F;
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
}
