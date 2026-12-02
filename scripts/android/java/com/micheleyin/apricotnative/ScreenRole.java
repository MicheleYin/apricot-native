package com.micheleyin.apricotnative;

/**
 * What a display is to Pocket: one of the device's own screens, a TV or monitor,
 * or one to leave alone. Mirrors peanuts-native {@code ScreenRole} (issue #358):
 * before, every non-default display counted as the second screen, so a mirrored
 * TV could steal the launcher overview or the 3DS bottom screen.
 * <p>
 * Plain Java so the rule is tested on the JVM without Android.
 */
final class ScreenRole {
    static final int DEVICE = 0;
    static final int TV = 1;
    static final int NONE = 2;

    /** android.view.Display.TYPE_* (hidden constants since Android 4.2); UNKNOWN when unread. */
    static final int UNKNOWN = 0;
    static final int INTERNAL = 1;
    static final int EXTERNAL = 2;
    static final int WIFI = 3;
    static final int OVERLAY = 4;
    static final int VIRTUAL = 5;

    /**
     * A screen on a cable up to this diagonal is a device's own (clip-on add-on);
     * larger is a TV or monitor. Handhelds stop near 7 inches; monitors start near 13.
     */
    static final double CLIP_ON_MAX_INCHES = 9.0;

    private ScreenRole() {}

    /**
     * @param type           display type, or {@link #UNKNOWN}
     * @param isPrivate      Display.FLAG_PRIVATE
     * @param productInfo    Display.getDeviceProductInfo() present (physical EDID maker)
     * @param inches         diagonal from size and dpi; ≤0 when unknown
     * @param clipOnSetup    player has a clip-on screen (treat cable screens as device)
     * @param emulatorScreen Android emulator's extra display, stand-in for Screen-2
     */
    static int of(int type, boolean isPrivate, boolean productInfo, double inches,
            boolean clipOnSetup, boolean emulatorScreen) {
        if (isPrivate) {
            return NONE;
        }
        switch (type) {
            case INTERNAL:
                return DEVICE;
            case EXTERNAL:
                return byCable(inches, clipOnSetup);
            case WIFI:
            case OVERLAY:
                return TV;
            case VIRTUAL:
                return emulatorScreen ? DEVICE : NONE;
            default:
                if (!productInfo) {
                    return emulatorScreen ? DEVICE : NONE;
                }
                return byCable(inches, clipOnSetup);
        }
    }

    private static int byCable(double inches, boolean clipOnSetup) {
        if (clipOnSetup) {
            return DEVICE;
        }
        return inches > 0 && inches <= CLIP_ON_MAX_INCHES ? DEVICE : TV;
    }

    /**
     * Whether Secondary Off (or a missing device companion) should own this
     * display with a black Presentation so Android cannot mirror the activity
     * onto it. Device companions count; so do public virtual / overlay sinks
     * (emulator extras, {@code overlay_display_devices}). Wi-Fi cast, large
     * TVs, and private displays stay untouched.
     *
     * @param role      display {@link #of} result
     * @param type      {@link #INTERNAL}…{@link #VIRTUAL}, or {@link #UNKNOWN}
     * @param isPrivate Display.FLAG_PRIVATE
     */
    static boolean blankToBlockMirror(int role, int type, boolean isPrivate) {
        if (isPrivate) {
            return false;
        }
        if (role == DEVICE) {
            return true;
        }
        if (role == TV) {
            // Overlay test displays are typed TV but are local sinks Android
            // mirrors onto — blank them. Real wireless cast stays alone.
            return type == OVERLAY;
        }
        // role NONE: public virtual / typeless sinks still receive a system mirror
        return type == VIRTUAL || type == UNKNOWN;
    }

    /** Diagonal inches; 0 when dpi are not real (below 20) or size is missing. */
    static double inches(int width, int height, float xdpi, float ydpi) {
        if (width <= 0 || height <= 0 || xdpi < 20 || ydpi < 20) {
            return 0;
        }
        return Math.hypot(width / (double) xdpi, height / (double) ydpi);
    }

    static String name(int role) {
        return role == DEVICE ? "device screen" : role == TV ? "TV or monitor" : "not used";
    }

    static String typeName(int type) {
        switch (type) {
            case INTERNAL:
                return "built-in";
            case EXTERNAL:
                return "cable";
            case WIFI:
                return "wireless";
            case OVERLAY:
                return "overlay";
            case VIRTUAL:
                return "virtual";
            default:
                return "unknown type";
        }
    }
}
