package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Press-to-capture button mapping for 3DS buttons (Peanuts {@code PadMapUi} feel).
 * Saves through {@link GameSettingsBridge} as {@code button:A} … values.
 */
final class ButtonMapUi {
    private static final String[] TARGETS = {
            "A", "B", "X", "Y", "L", "R", "ZL", "ZR", "Start", "Select"
    };

    private ButtonMapUi() {}

    static String label(String folderPath, String internalPath) {
        int mapped = 0;
        String encoded = GameSettingsBridge.snapshot(folderPath, internalPath);
        if (encoded != null) {
            try {
                JSONArray rows = new JSONObject(encoded).getJSONArray("rows");
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject row = rows.getJSONObject(i);
                    if (row.optString("id").startsWith("button:")
                            && !row.optBoolean("followsDefault", true)) {
                        mapped++;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (mapped == 0) return "Default. Follows Settings.";
        return mapped == 1 ? "1 button mapped" : mapped + " buttons mapped";
    }

    static void forGame(Activity a, String folderPath, String internalPath, String gameName,
            Runnable done) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int inset = PocketUi.dp(a, PocketUi.SPACE_5);
        box.setPadding(inset, PocketUi.dp(a, PocketUi.SPACE_3), inset,
                PocketUi.dp(a, PocketUi.SPACE_3));
        TextView description = PocketUi.small(a,
                "For " + gameName + ". Tap a 3DS button, then press the controller button for it. "
                        + "Default follows Settings. Applies from the next start.");
        description.setPadding(0, PocketUi.dp(a, PocketUi.SPACE_2),
                0, PocketUi.dp(a, PocketUi.SPACE_2));
        box.addView(description);
        PocketUi.Setting[] rows = new PocketUi.Setting[TARGETS.length];
        String[] assigned = loadAssigned(folderPath, internalPath);
        Runnable refresh = () -> {
            for (int i = 0; i < TARGETS.length; i++) {
                rows[i].value("Default".equals(assigned[i])
                        ? "Default mapping"
                        : "Controller: " + assigned[i]);
            }
        };
        for (int i = 0; i < TARGETS.length; i++) {
            final int index = i;
            rows[i] = PocketUi.setting(a, "controller", "3DS " + TARGETS[i], v ->
                    capture(a, TARGETS[index], key -> {
                        assigned[index] = key;
                        refresh.run();
                    })).chevron(a);
            box.addView(rows[i].view, PocketUi.gapTop(a, PocketUi.SPACE_2));
        }
        refresh.run();
        ScrollView scroll = new ScrollView(a);
        scroll.addView(box, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        PocketUi.dialog(a)
                .setTitle("Button mapping")
                .setView(scroll)
                .setPositiveButton("Save", (d, w) -> {
                    boolean ok = true;
                    for (int i = 0; i < TARGETS.length; i++) {
                        String value = "Default".equals(assigned[i]) ? "default" : assigned[i];
                        if (!GameSettingsBridge.set(folderPath, internalPath,
                                "button:" + TARGETS[i], value)) {
                            ok = false;
                        }
                    }
                    if (ok) Popups.success(a, "Button mapping saved", "button-map");
                    else Popups.warning(a, "Could not save mapping", "button-map");
                    if (done != null) done.run();
                })
                .setNeutralButton("Reset to default", (d, w) -> {
                    boolean ok = true;
                    for (String target : TARGETS) {
                        if (!GameSettingsBridge.set(folderPath, internalPath,
                                "button:" + target, "default")) {
                            ok = false;
                        }
                    }
                    if (ok) Popups.success(a, "Mapping reset", "button-map");
                    else Popups.warning(a, "Could not reset mapping", "button-map");
                    if (done != null) done.run();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String[] loadAssigned(String folderPath, String internalPath) {
        String[] assigned = new String[TARGETS.length];
        for (int i = 0; i < TARGETS.length; i++) assigned[i] = "Default";
        String encoded = GameSettingsBridge.snapshot(folderPath, internalPath);
        if (encoded == null) return assigned;
        try {
            JSONArray rows = new JSONObject(encoded).getJSONArray("rows");
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String id = row.optString("id");
                if (!id.startsWith("button:")) continue;
                String target = id.substring("button:".length());
                for (int t = 0; t < TARGETS.length; t++) {
                    if (!TARGETS[t].equals(target)) continue;
                    if (row.optBoolean("followsDefault", true)) {
                        assigned[t] = "Default";
                    } else {
                        String value = row.optString("value", "Default");
                        assigned[t] = value.isEmpty() ? "Default" : value;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return assigned;
    }

    private static void capture(Activity a, String target, java.util.function.Consumer<String> picked) {
        FrameLayout f = new FrameLayout(a);
        int inset = PocketUi.dp(a, PocketUi.SPACE_5);
        f.setPadding(inset, inset, inset, inset);
        TextView t = PocketUi.small(a, "Press the controller button for 3DS " + target + ".");
        t.setTextSize(16);
        f.addView(t);
        f.setFocusable(true);
        f.setFocusableInTouchMode(true);
        AlertDialog d = PocketUi.dialog(a)
                .setTitle("3DS " + target)
                .setView(f)
                .setNegativeButton("Cancel", null)
                .create();
        boolean[] done = {false};
        java.util.function.Consumer<String> take = key -> {
            if (done[0] || key == null) return;
            done[0] = true;
            picked.accept(key);
            d.dismiss();
        };
        d.setOnKeyListener((x, code, e) -> {
            String key = keyName(code);
            if (key == null) return false;
            if (e.getAction() == KeyEvent.ACTION_UP) take.accept(key);
            return true;
        });
        f.setOnGenericMotionListener((v, e) -> {
            if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK
                    || e.getAction() != MotionEvent.ACTION_MOVE) {
                return false;
            }
            if (Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER),
                    e.getAxisValue(MotionEvent.AXIS_BRAKE)) > 0.5f) {
                take.accept("L2");
            } else if (Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER),
                    e.getAxisValue(MotionEvent.AXIS_GAS)) > 0.5f) {
                take.accept("R2");
            }
            return true;
        });
        PocketUi.onShow(d, ignored -> f.requestFocus());
        d.show();
    }

    /** Handheld Key name for GameSettingsBridge, or null if not a mappable pad key. */
    static String keyName(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A: return "A";
            case KeyEvent.KEYCODE_BUTTON_B: return "B";
            case KeyEvent.KEYCODE_BUTTON_X: return "X";
            case KeyEvent.KEYCODE_BUTTON_Y: return "Y";
            case KeyEvent.KEYCODE_BUTTON_L1: return "L";
            case KeyEvent.KEYCODE_BUTTON_R1: return "R";
            case KeyEvent.KEYCODE_BUTTON_L2: return "L2";
            case KeyEvent.KEYCODE_BUTTON_R2: return "R2";
            case KeyEvent.KEYCODE_BUTTON_SELECT: return "Select";
            case KeyEvent.KEYCODE_BUTTON_START: return "Start";
            default: return null;
        }
    }
}
