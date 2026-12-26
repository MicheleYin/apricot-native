package com.micheleyin.apricotnative;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Settings copy, defaults, and row rosters used by the second-display explanation. */
final class SettingsHelp {
    private static final Map<String, String> DEFAULTS;

    static {
        Map<String, String> defaults = new HashMap<>();
        defaults.put("launcher_theme", "Classic");
        defaults.put("haptics", "On");
        defaults.put("motion", "On");
        defaults.put("menu_tones", "Off");
        defaults.put("kits_download", "Off");
        defaults.put("popups_on", "On");
        defaults.put("popups_place", PopupQueue.PLACES[0]);
        defaults.put("popups_time", PopupQueue.TIMES[1]);
        defaults.put("popups_size", PopupQueue.SIZES[1]);
        defaults.put("popups_at_once", PopupQueue.AT_ONCE[0]);
        defaults.put("smooth_experience", "Off");
        defaults.put("smooth_start_log", "On");
        defaults.put("smooth_warm", "On");
        defaults.put("smooth_skip", "On");
        defaults.put("bottom-screen", "On");
        defaults.put("orientation", "Auto");
        defaults.put("aspect", "Original");
        defaults.put("layout", "Big top");
        defaults.put("widescreen", "Auto");
        defaults.put("filter", "Off");
        defaults.put("fast_forward", "2×");
        defaults.put("smooth", "On");
        defaults.put("screens", "Off (both on main)");
        defaults.put("paused-menu-screen", "Main screen");
        defaults.put("power", "Performance");
        defaults.put("interpolate_to", "Off");
        defaults.put("show_performance", "Off");
        defaults.put("show_building", "On");
        defaults.put("show_saving", "On");
        defaults.put("build_precache", "On");
        defaults.put("touch-controls", "Auto");
        defaults.put("buttons", "Nintendo");
        defaults.put("touch_speed", "Normal");
        defaults.put("cursor", "Auto");
        defaults.put("left_stick", "Circle pad");
        defaults.put("dpad", "D-pad");
        defaults.put("right_stick", "C-stick + ZL/ZR");
        defaults.put("reverse_tilt_x", "Off");
        defaults.put("reverse_tilt_y", "Off");
        defaults.put("panel-pad", "Home / Back, or hold Select and Start");
        DEFAULTS = Collections.unmodifiableMap(defaults);
    }

    private SettingsHelp() {}

    static String get(String id) {
        return Copy.get(id);
    }

    static String advanced(String key) {
        return Copy.advanced(key);
    }

    static String getOr(String key, String fallback) {
        return Copy.getOr(key, fallback);
    }

    static String defaultValue(String key) {
        if (key == null) return "";
        if (key.startsWith("advanced:")) {
            String advanced = key.substring("advanced:".length());
            if ("frame_skip".equals(advanced)) return "Up to 3";
            if ("dynamic_downscale".equals(advanced)) return "50%";
            if ("new3ds".equals(advanced) || "third_core".equals(advanced)
                    || "dynamic_resolution".equals(advanced)) return "On";
            return "Off";
        }
        return DEFAULTS.getOrDefault(key, "");
    }

    static String defaultValue(String key, boolean strongDevice) {
        if ("resolution".equals(key)) return strongDevice ? "2x" : "Native";
        if ("frame_cap".equals(key)) return strongDevice ? "60 fps" : "30 fps";
        return defaultValue(key);
    }

    static String sectionRoster(PageModels.Section section) {
        if (section == null || section.items.isEmpty()) return "";
        List<String> titles = new java.util.ArrayList<>();
        for (PageModels.Item item : section.items) titles.add(item.title);
        return sectionRoster(titles);
    }

    static String sectionRoster(List<String> titles) {
        if (titles == null || titles.isEmpty()) return "";
        int shown = Math.min(6, titles.size());
        String roster = String.join(" · ", titles.subList(0, shown));
        if (titles.size() > shown) roster += " · +" + (titles.size() - shown) + " more";
        return roster;
    }
}
