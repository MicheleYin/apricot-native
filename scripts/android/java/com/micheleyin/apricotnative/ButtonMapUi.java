package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Press-to-capture button mapping for 3DS buttons (Peanuts {@code PadMapUi} feel).
 * Saves through {@link GameSettingsBridge} as {@code button:A} … values.
 */
final class ButtonMapUi {
    private static final String[] TARGETS = {
            "A", "B", "X", "Y", "L", "R", "ZL", "ZR", "Start", "Select", "Blow"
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
        String[] assigned = loadAssigned(folderPath, internalPath);
        InputDevice device = Pads.pad(a);
        int[] waiting = {-1};
        ControllerMappingPanel panel = new ControllerMappingPanel(a, device,
                "For " + gameName + ". Select a 3DS button, then press the controller button "
                        + "for it. Default follows Settings.",
                TARGETS, (selectedPanel, target) -> {
                    waiting[0] = indexOf(target);
                    refresh(selectedPanel, assigned, waiting[0]);
                });
        refresh(panel, assigned, -1);

        AlertDialog dialog = PocketUi.dialog(a)
                .setTitle("Button mapping")
                .setView(panel.view())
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
                .create();
        dialog.setOnKeyListener((shown, code, event) -> {
            if (waiting[0] < 0) return false;
            if (PocketUi.isBack(code)) {
                PocketUi.markBackConsumed(event);
                if (event.getAction() == KeyEvent.ACTION_UP) {
                    waiting[0] = -1;
                    refresh(panel, assigned, -1);
                }
                return true;
            }
            String key = keyName(code);
            if (key == null) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                panel.highlight(previewName(key));
            } else if (event.getAction() == KeyEvent.ACTION_UP) {
                assigned[waiting[0]] = key;
                waiting[0] = -1;
                refresh(panel, assigned, -1);
                panel.highlight(null);
            }
            return true;
        });
        panel.view().setOnGenericMotionListener((view, event) -> {
            if (waiting[0] < 0 || event.getAction() != MotionEvent.ACTION_MOVE
                    || (event.getSource() & InputDevice.SOURCE_JOYSTICK)
                            != InputDevice.SOURCE_JOYSTICK) {
                return false;
            }
            String key = triggerName(event);
            if (key != null) {
                assigned[waiting[0]] = key;
                waiting[0] = -1;
                refresh(panel, assigned, -1);
                panel.highlight(null);
                return true;
            }
            return false;
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            int width = Math.min(PocketUi.dp(a, 900),
                    a.getResources().getDisplayMetrics().widthPixels - PocketUi.dp(a, 40));
            int height = Math.min(a.getResources().getDisplayMetrics().heightPixels
                            - PocketUi.dp(a, 72),
                    PocketUi.dp(a, 760));
            dialog.getWindow().setLayout(Math.max(1, width), Math.max(1, height));
        }
    }

    private static int indexOf(String target) {
        for (int i = 0; i < TARGETS.length; i++) {
            if (TARGETS[i].equals(target)) return i;
        }
        return -1;
    }

    private static void refresh(ControllerMappingPanel panel, String[] assigned, int waiting) {
        for (int i = 0; i < TARGETS.length; i++) {
            String value;
            if (i == waiting) value = "Press…";
            else if ("Default".equals(assigned[i])) value = "Default";
            else if ("Off".equals(assigned[i])) value = "Off";
            else value = assigned[i];
            panel.setValue(TARGETS[i], value, i == waiting);
        }
    }

    private static String triggerName(MotionEvent event) {
        if (Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
                event.getAxisValue(MotionEvent.AXIS_BRAKE)) > 0.5f) return "L2";
        if (Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
                event.getAxisValue(MotionEvent.AXIS_GAS)) > 0.5f) return "R2";
        return null;
    }

    private static String previewName(String key) {
        if ("L2".equals(key)) return "ZL";
        if ("R2".equals(key)) return "ZR";
        return key;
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
