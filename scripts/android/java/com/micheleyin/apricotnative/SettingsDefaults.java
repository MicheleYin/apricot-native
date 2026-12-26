package com.micheleyin.apricotnative;

/** App defaults shown with the focused device-setting explanation. */
final class SettingsDefaults {
    private SettingsDefaults() {}

    static String forItem(PageModels.Item item) {
        String id = item.id;
        if (id.startsWith("advanced:")) return advanced(id.substring("advanced:".length()));
        if (id.startsWith("button:")) return "A/B layout";
        if (id.startsWith("option:")) return "General profile default";
        if (id.startsWith("profile_option:")) return "Title profile default";
        switch (id) {
            case "theme": return "Classic";
            case "library_view": return "Grid";
            case "edit-console-name": return "Player";
            case "quick-menu-button": return "Not set";
            case "build_precache": return "On";
            case "orientation": return "Auto";
            case "aspect": return "Original";
            case "layout": return "Big top";
            case "widescreen": return "Auto";
            case "filter": return "Off";
            case "small_corner": return "Bottom right";
            case "small_size": return "35%";
            case "small_solid": return "75%";
            case "resolution": return "1x on standard devices; 2x on strong devices";
            case "smooth": return "On";
            case "renderer": return "Vulkan on Adreno 6xx–8xx phones; OpenGL ES otherwise";
            case "gpu_driver": return "Turnip on Adreno 6xx–8xx phones; System otherwise";
            case "bottom-screen": return "On when a second screen is available";
            case "screens": return "Bottom screen";
            case "paused-menu-screen": return "Main screen";
            case "frame_cap": return "30 fps on standard devices; 60 fps on strong devices";
            case "fast_forward": return "2×";
            case "save_states": return "Off";
            case "fast_forward_shortcut": return "Off";
            case "shortcut_menu": return "L3+R2";
            case "shortcut_quit": return "FN+Start";
            case "shortcut_swap": return "FN+L1";
            case "shortcut_one_screen": return "FN+R1";
            case "shortcut_dpad": return "FN+Select";
            case "shortcut_right_stick": return "R3";
            case "power": return "Performance";
            case "interpolate_to": return "Off";
            case "show_performance": return "Off";
            case "show_building": return "On";
            case "show_saving": return "On";
            case "touch_speed": return "Normal";
            case "cursor": return "Auto";
            case "buttons": return "Nintendo";
            case "left_stick": return "Circle pad";
            case "dpad": return "D-pad";
            case "right_stick": return "C-stick + ZL/ZR";
            case "language": return "English, unless changed in General settings";
            case "region": return "Automatic, unless changed in General settings";
            case "local_wireless": return "Off";
            case "room": return "Off";
            case "reverse_tilt_x":
            case "reverse_tilt_y": return "Off";
            case "camera_enabled":
            case "microphone_enabled":
            case "motion_enabled": return "On";
            case "amiibo_enabled": return "On";
            case "gyro_sensitivity": return "1.0x (100%)";
            case "touch-controls": return "Auto";
            case "panel-pad": return "Home / Back, or hold Select and Start";
            case "haptics": return "On";
            case "motion": return "On";
            case "menu_tones": return "Off";
            case "kits_download": return "Off";
            case "popups_on": return "On";
            case "popups_place": return PopupQueue.PLACES[0];
            case "popups_time": return PopupQueue.TIMES[1];
            case "popups_size": return PopupQueue.SIZES[1];
            case "popups_at_once": return PopupQueue.AT_ONCE[0];
            case "smooth_experience": return "Off";
            case "smooth_start_log":
            case "smooth_warm":
            case "smooth_skip": return "On";
            default: return "";
        }
    }

    private static String advanced(String key) {
        if ("frame_skip".equals(key)) return "Up to 3";
        switch (key) {
            case "skip_bottom":
            case "quick_checks":
            case "half_precision":
            case "plain_math":
            case "trust_meshes":
            case "trust_textures":
            case "small_cache":
                return "On on standard devices; Off on strong devices";
            case "stand_ins":
                return "Off on standard devices; On on strong devices";
            case "skip_right_eye":
            case "fast":
            case "tile_copies":
            case "gpu_clears":
            case "gpu_arrays":
            case "cull":
            case "gpu_drawing":
            case "gpu_vertices":
            case "gpu_transfers":
            case "gpu_texture_copies":
            case "in_place":
            case "past_drawing":
            case "etc1":
            case "etc1a4":
            case "draw_ranges":
            case "gpu_thread":
            case "recompiled":
            case "prewarm":
            case "read_ahead":
            case "background_shaders":
            case "new3ds":
            case "third_core":
            case "second_core":
                return "On";
            case "unlock_frame_rate":
                return "Off";
            case "shown_only":
            case "generic_shaders":
            case "generic_lighting":
            case "realtime_gpu":
            case "exact_events":
            case "shared_shaders":
            case "separable_shaders":
            case "aa_cap":
                return "Off";
            case "dynamic_resolution":
                return "On";
            case "dynamic_downscale":
                return "50%";
            default:
                return "";
        }
    }
}
