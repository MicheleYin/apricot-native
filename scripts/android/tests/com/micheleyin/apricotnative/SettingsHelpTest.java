package com.micheleyin.apricotnative;

import java.util.Arrays;
import java.util.Collections;

public final class SettingsHelpTest {
    public static void main(String[] args) {
        check(SettingsHelp.defaultValue("launcher_theme").equals("Classic"),
                "theme default");
        check(SettingsHelp.defaultValue("frame_cap", true).equals("60 fps")
                        && SettingsHelp.defaultValue("frame_cap", false).equals("30 fps"),
                "frame-cap default follows device tier");
        check(SettingsHelp.defaultValue("resolution", false).equals("Native"),
                "resolution default follows device tier");
        check(SettingsHelp.defaultValue("advanced:new3ds").equals("On")
                        && SettingsHelp.defaultValue("advanced:gpu_thread").equals("Off"),
                "advanced defaults match the host defaults");
        PageModels.Setting backend = new PageModels.Setting("gpu_backend", "GPU backend",
                "", "", "auto", PageModels.choices("Auto", "auto"), true, true);
        check(SettingsDefaults.forItem(backend).equals("Auto"),
                "SettingsPage and per-game explanations share app defaults");
        check(SettingsHelp.defaultValue("unknown").isEmpty(),
                "unknown default is not guessed");
        PageModels.Section section = new PageModels.Section("app", "App", "settings",
                "Look and feel", Arrays.asList(
                        new PageModels.Info("theme", "Theme", "", ""),
                        new PageModels.Action("haptics", "Haptics", "", "", true)));
        check(SettingsHelp.sectionRoster(section).equals("Theme · Haptics"),
                "section roster names rows");
        check(SettingsHelp.sectionRoster(new PageModels.Section("empty", "Empty", "info",
                "", Collections.emptyList())).isEmpty(), "empty section has no roster");
        System.out.println("SettingsHelpTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
