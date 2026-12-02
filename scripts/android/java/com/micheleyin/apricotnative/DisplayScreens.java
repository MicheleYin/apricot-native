package com.micheleyin.apricotnative;

import android.app.Activity;
import android.content.Context;
import android.hardware.display.DeviceProductInfo;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which display is which for Pocket's second screen: the launcher overview and the
 * in-game 3DS bottom panel. Presentation displays are listed first (AYN Thor Screen-2
 * often appears only there), then the plain list. Game content
 * ({@link SecondScreen#show}) uses only {@link ScreenRole#DEVICE} screens.
 * {@link #blankFor} also covers public virtual / overlay sinks so
 * {@link SecondScreen#applySecondary} can block Android mirroring when content
 * is not using a companion.
 */
final class DisplayScreens {
    private static final String TAG = "PocketNative";

    private static Method getType;
    private static boolean typeLooked;

    private DisplayScreens() {}

    /** Presentation displays first, then every display Android lists. */
    static List<Display> all(DisplayManager manager) {
        Map<Integer, Display> displays = new LinkedHashMap<>();
        if (manager == null) {
            return new ArrayList<>();
        }
        try {
            for (Display display : manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
                if (display != null) {
                    displays.put(display.getDisplayId(), display);
                }
            }
        } catch (RuntimeException ignored) {
        }
        try {
            for (Display display : manager.getDisplays()) {
                if (display != null) {
                    displays.put(display.getDisplayId(), display);
                }
            }
        } catch (RuntimeException ignored) {
        }
        return new ArrayList<>(displays.values());
    }

    /**
     * First valid device-owned screen besides {@code not} (and besides the default
     * when {@code not} is already another id). Null when none.
     */
    static Display deviceScreen(Context context, DisplayManager manager, int not) {
        for (Display display : all(manager)) {
            int id = display.getDisplayId();
            if (id == Display.DEFAULT_DISPLAY || id == not || !display.isValid()) {
                continue;
            }
            if (role(context, display) == ScreenRole.DEVICE) {
                return display;
            }
        }
        return null;
    }

    /** Device second screen for an activity, or null. */
    static Display secondFor(Activity activity) {
        return pick(activity, false);
    }

    /**
     * Display to cover with a black Presentation when game content is not using
     * a companion: device Screen-2, or a public virtual / overlay sink Android
     * would otherwise mirror the activity onto.
     */
    static Display blankFor(Activity activity) {
        return pick(activity, true);
    }

    /** Whether any device-owned second display is available beside this activity. */
    static boolean available(Activity activity) {
        return secondFor(activity) != null;
    }

    private static Display pick(Activity activity, boolean forBlank) {
        if (activity == null) {
            return null;
        }
        DisplayManager manager = activity.getSystemService(DisplayManager.class);
        if (manager == null) {
            return null;
        }
        Display current;
        try {
            current = activity.getDisplay();
        } catch (RuntimeException ignored) {
            current = null;
        }
        int own = current == null ? Display.DEFAULT_DISPLAY : current.getDisplayId();
        if (!forBlank) {
            return deviceScreen(activity, manager, own);
        }
        for (Display display : all(manager)) {
            int id = display.getDisplayId();
            if (id == Display.DEFAULT_DISPLAY || id == own || !display.isValid()) {
                continue;
            }
            int type = type(display);
            boolean isPrivate = (display.getFlags() & Display.FLAG_PRIVATE) != 0;
            int role = role(activity, display);
            if (ScreenRole.blankToBlockMirror(role, type, isPrivate)) {
                return display;
            }
        }
        return null;
    }

    static int role(Context context, Display display) {
        if (display == null) {
            return ScreenRole.NONE;
        }
        if (display.getDisplayId() == Display.DEFAULT_DISPLAY) {
            return ScreenRole.DEVICE;
        }
        int type = type(display);
        boolean clipOn = context != null && clipOnSetup(context);
        return ScreenRole.of(type, (display.getFlags() & Display.FLAG_PRIVATE) != 0,
                productInfo(display) != null, inches(display), clipOn,
                type == ScreenRole.VIRTUAL || type == ScreenRole.UNKNOWN
                        ? emulatorScreen(display) : false);
    }

    static int type(Display display) {
        try {
            if (!typeLooked) {
                typeLooked = true;
                getType = Display.class.getMethod("getType");
            }
            if (getType != null) {
                int value = (Integer) getType.invoke(display);
                return value >= ScreenRole.INTERNAL && value <= ScreenRole.VIRTUAL
                        ? value : ScreenRole.UNKNOWN;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            if (getType != null) {
                Log.w(TAG, "display type not readable: " + error);
            }
            getType = null;
        }
        return ScreenRole.UNKNOWN;
    }

    private static DeviceProductInfo productInfo(Display display) {
        try {
            return display.getDeviceProductInfo();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static double inches(Display display) {
        DisplayMetrics metrics = new DisplayMetrics();
        display.getRealMetrics(metrics);
        return ScreenRole.inches(metrics.widthPixels, metrics.heightPixels,
                metrics.xdpi, metrics.ydpi);
    }

    private static boolean emulatorScreen(Display display) {
        String name = display.getName();
        if (name == null || !name.startsWith("Emulator")) {
            return false;
        }
        String hardware = Build.HARDWARE;
        String fingerprint = Build.FINGERPRINT;
        return "ranchu".equals(hardware) || "goldfish".equals(hardware)
                || (fingerprint != null && fingerprint.contains("generic"));
    }

    /**
     * Peanuts {@code PeanutsPrefs.swapScreens}: when on, every cable screen counts as the
     * device's clip-on add-on (Retroid Dual Screen), whatever size EDID reports. Default
     * off — then only ≤ {@link ScreenRole#CLIP_ON_MAX_INCHES} cables are DEVICE; larger
     * are TVs (#358).
     * <p>
     * Not {@code config/one-screen}: that Apricot flag only gates in-game
     * {@link SecondScreen} (both 3DS panels on the main display). Peanuts keeps those
     * concerns separate ({@code swap_screens} vs companion / game display choice).
     */
    private static boolean clipOnSetup(Context context) {
        try {
            return context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
                    .getBoolean("swap_screens", false);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    static String describe(Context context, Display display) {
        if (display == null) {
            return "none";
        }
        DisplayMetrics metrics = new DisplayMetrics();
        display.getRealMetrics(metrics);
        DeviceProductInfo product = productInfo(display);
        Display.Mode mode = display.getMode();
        return "display " + display.getDisplayId() + " \"" + display.getName() + "\" "
                + ScreenRole.typeName(type(display)) + ", "
                + metrics.widthPixels + "x" + metrics.heightPixels
                + " at " + Math.round(mode.getRefreshRate()) + " Hz, "
                + String.format(java.util.Locale.ROOT, "%.1f in", inches(display))
                + (product != null
                        ? ", maker " + product.getManufacturerPnpId() + " \"" + product.getName() + "\""
                        : ", no maker")
                + ((display.getFlags() & Display.FLAG_PRESENTATION) != 0 ? ", presentation" : "")
                + ((display.getFlags() & Display.FLAG_PRIVATE) != 0 ? ", private" : "")
                + ": " + ScreenRole.name(role(context, display));
    }
}
