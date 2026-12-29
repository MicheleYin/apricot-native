package com.micheleyin.apricotnative;

import android.app.Activity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class HudModeSettings {
    private HudModeSettings() {}

    static StatsConfig load(Activity activity, String gameId) {
        String internal = activity.getFilesDir().getAbsolutePath();
        try {
            JSONObject global = object(GameSettingsBridge.globalSettingsSnapshot(internal),
                    "global settings");
            String mode = global.optString("hud_mode", "off");
            String items = global.has("hud_items") ? global.optString("hud_items") : null;
            boolean followsGlobal = false;
            if (gameId != null && !gameId.isEmpty()) {
                JSONObject game = object(GameSettingsBridge.snapshot(gameId, internal),
                        "game settings");
                JSONArray rows = game.getJSONArray("rows");
                JSONObject modeRow = null;
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject row = rows.getJSONObject(i);
                    if (StatsConfig.MODE_ID.equals(row.optString("id"))) {
                        modeRow = row;
                        break;
                    }
                }
                if (modeRow == null) {
                    throw new IllegalStateException("Game settings did not contain the HUD mode.");
                }
                followsGlobal = modeRow.optBoolean("followsDefault", false);
                if (!followsGlobal) mode = modeRow.getString("value");
                if (game.has("hudItems")) items = game.getString("hudItems");
            }
            return StatsConfig.fromNative(mode, items, followsGlobal);
        } catch (JSONException error) {
            throw new IllegalStateException("Could not read performance HUD settings.", error);
        }
    }

    static int pickerIndex(StatsConfig config, String gameId) {
        if (gameId == null || gameId.isEmpty()) return config.modeIndex;
        return config.followsGlobal ? 0 : config.modeIndex + 1;
    }

    static boolean setMode(Activity activity, String gameId, String value) {
        String internal = activity.getFilesDir().getAbsolutePath();
        return GameSettingsBridge.set(
                gameId == null || gameId.isEmpty() ? internal : gameId,
                internal,
                gameId == null || gameId.isEmpty() ? "global:hud_mode" : "hud_mode",
                value);
    }

    static boolean saveItems(Activity activity, String gameId, boolean[] items) {
        String internal = activity.getFilesDir().getAbsolutePath();
        return GameSettingsBridge.set(
                gameId == null || gameId.isEmpty() ? internal : gameId,
                internal,
                gameId == null || gameId.isEmpty() ? "global:hud_items" : "hud_items",
                StatsConfig.encodeItems(items));
    }

    private static JSONObject object(String encoded, String label) throws JSONException {
        if (encoded == null || encoded.isEmpty()) {
            throw new IllegalStateException("Native " + label + " were unavailable.");
        }
        return new JSONObject(encoded);
    }
}
