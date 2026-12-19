package com.micheleyin.apricotnative;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The ordered, Switch-free areas shown on an Apricot 3DS game page. */
final class GameAreas3ds {
    static final String GRAPHICS = "graphics";
    static final String OPTIONS = "profile-options";
    static final String CONTROLS = "controls";
    static final String AMIIBO = "amiibo";
    static final String SAVES = "saves";
    static final String MODS = "mods";
    static final String CHEATS = "cheats";
    static final String TEXTURES = "textures";
    static final String MULTIPLAYER = "multiplayer";
    static final String BUILD = "build";
    static final String FILES = "files";
    static final String HELP = "help";
    static final String ADVANCED = "advanced";

    static final class Area {
        final String id;
        final String title;
        final String icon;
        final String line;
        final boolean quiet;

        Area(String id, String title, String icon, String line, boolean quiet) {
            this.id = id;
            this.title = title;
            this.icon = icon;
            this.line = line;
            this.quiet = quiet;
        }
    }

    private static final List<Area> SHOWN;

    static {
        List<Area> areas = new ArrayList<>();
        areas.add(new Area(GRAPHICS, "Graphics", "picture",
                "How the game is drawn and how fast it runs.", false));
        areas.add(new Area(OPTIONS, "Game options", "game",
                "The game's profile and per-game overrides.", false));
        areas.add(new Area(CONTROLS, "Controls", "controller",
                "Button mapping, touch controls, and input for this game.", false));
        areas.add(new Area(AMIIBO, "NFC & Amiibo", "game",
                "Amiibo support and per-game NFC access.", false));
        areas.add(new Area(SAVES, "Saves", "saves",
                "Back up, import, restore, or clear this game's save.", false));
        areas.add(new Area(MODS, "Mods", "build",
                "RomFS, code, and Luma mods kept in this game's pack.", false));
        areas.add(new Area(CHEATS, "Cheats", "game",
                "Citra or Azahar Gateway cheats for this game.", false));
        areas.add(new Area(TEXTURES, "Textures", "picture",
                "A Citra or Azahar PNG texture pack for this game.", false));
        areas.add(new Area(MULTIPLAYER, "Multiplayer", "game",
                "Local wireless and Azahar rooms. Off until you turn it on.", false));
        areas.add(new Area(BUILD, "Build", "build",
                "Build, update, inspect, or clear the compiled pack.", false));
        areas.add(new Area(FILES, "Files", "storage",
                "Game, pack, save, and build folders and file actions.", false));
        areas.add(new Area(HELP, "Help", "info",
                "Logs, diagnostics, and game details.", false));
        areas.add(new Area(ADVANCED, "Advanced", "settings",
                "Per-game overrides for testing and troubleshooting.", true));
        SHOWN = Collections.unmodifiableList(areas);
    }

    private GameAreas3ds() {}

    static List<Area> shown() {
        return SHOWN;
    }

    static Area area(String id) {
        if (id == null) return null;
        for (Area area : SHOWN) {
            if (area.id.equals(id)) return area;
        }
        return null;
    }

    static String[] ids() {
        String[] result = new String[SHOWN.size()];
        for (int i = 0; i < SHOWN.size(); i++) result[i] = SHOWN.get(i).id;
        return result;
    }

    static String step(String current, int delta) {
        if (current == null || delta == 0) return null;
        int index = -1;
        for (int i = 0; i < SHOWN.size(); i++) {
            if (SHOWN.get(i).id.equals(current)) {
                index = i;
                break;
            }
        }
        if (index < 0) return null;
        return SHOWN.get(Math.floorMod(index + delta, SHOWN.size())).id;
    }
}
