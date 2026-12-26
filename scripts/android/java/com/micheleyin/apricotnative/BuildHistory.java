package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Recent build outcomes for the Builds › History tab (Peanuts {@code BuildHistory}, thin).
 */
final class BuildHistory {
    static final int KEEP = 40;
    static final String OK = "ok";
    static final String FAIL = "fail";

    static final class Record {
        final String id;
        final String name;
        final String result;
        final String message;
        final int stage;
        final int percent;
        final long endedAt;
        final String log;

        Record(String id, String name, String result, String message, int stage, int percent,
                long endedAt) {
            this(id, name, result, message, stage, percent, endedAt, "");
        }

        Record(String id, String name, String result, String message, int stage, int percent,
                long endedAt, String log) {
            this.id = id == null ? "" : id;
            this.name = name == null || name.isEmpty() ? this.id : name;
            this.result = result == null ? FAIL : result;
            this.message = message == null ? "" : message;
            this.stage = stage;
            this.percent = percent;
            this.endedAt = endedAt;
            this.log = log == null ? "" : log;
        }
    }

    private BuildHistory() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("build_history", Context.MODE_PRIVATE);
    }

    static List<Record> list(Context c) {
        String raw = prefs(c).getString("entries", "[]");
        List<Record> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = arr.length() - 1; i >= 0; i--) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new Record(
                        o.optString("id"),
                        o.optString("name"),
                        o.optString("result", FAIL),
                        o.optString("message"),
                        o.optInt("stage", -1),
                        o.optInt("percent", -1),
                        o.optLong("ended", 0),
                        o.optString("log")));
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    static void add(Context c, Record record) {
        if (c == null || record == null || record.id.isEmpty()) return;
        List<Record> existing = list(c);
        // list() is newest-first; rebuild oldest-first for storage.
        List<Record> oldestFirst = new ArrayList<>(existing);
        Collections.reverse(oldestFirst);
        oldestFirst.add(record);
        while (oldestFirst.size() > KEEP) {
            oldestFirst.remove(0);
        }
        JSONArray arr = new JSONArray();
        for (Record r : oldestFirst) {
            JSONObject o = new JSONObject();
            try {
                o.put("id", r.id);
                o.put("name", r.name);
                o.put("result", r.result);
                o.put("message", r.message);
                o.put("stage", r.stage);
                o.put("percent", r.percent);
                o.put("ended", r.endedAt);
                o.put("log", r.log);
            } catch (JSONException ignored) {
            }
            arr.put(o);
        }
        prefs(c).edit().putString("entries", arr.toString()).apply();
    }
}
