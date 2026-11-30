package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Peanuts-style stats layout presets for the pause-hosted performance card.
 * GPU/CPU tiles stay hidden until Zakuro exposes those signals.
 */
final class StatsConfig {
    enum Preset { SIMPLE, NORMAL, FULL }

    static final String PREFS = "pocket_stats_config";
    static final String KEY_PRESET = "preset";

    final boolean frame;
    final boolean onePercentLow;
    final boolean soc;
    final boolean battery;
    final boolean ram;
    final boolean runClock;
    final boolean graph;
    final Preset preset;

    StatsConfig(Preset preset) {
        this.preset = preset;
        switch (preset) {
            case SIMPLE:
                frame = true;
                onePercentLow = false;
                soc = false;
                battery = true;
                ram = false;
                runClock = true;
                graph = true;
                break;
            case FULL:
                frame = true;
                onePercentLow = true;
                soc = true;
                battery = true;
                ram = true;
                runClock = true;
                graph = true;
                break;
            case NORMAL:
            default:
                frame = true;
                onePercentLow = true;
                soc = true;
                battery = true;
                ram = false;
                runClock = true;
                graph = true;
                break;
        }
    }

    static StatsConfig load(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_PRESET, Preset.NORMAL.name());
        Preset preset = Preset.NORMAL;
        try {
            preset = Preset.valueOf(raw);
        } catch (IllegalArgumentException ignored) {
        }
        return new StatsConfig(preset);
    }

    static void save(Context context, Preset preset) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PRESET, preset.name())
                .apply();
    }

    static String label(Preset preset) {
        switch (preset) {
            case SIMPLE: return "Simple";
            case FULL: return "Full";
            case NORMAL:
            default: return "Normal";
        }
    }
}
