package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Display;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Focused subpage for on-screen controls and touch cursor behavior. */
public final class TouchControlsActivity extends Activity {
    static final int REQUEST = 89;

    private static final String[] MODE_VALUES = {"auto", "true", "false"};
    private static final String[] MODE_LABELS = {"Auto", "On", "Off"};
    private static final String[] SPEED_VALUES = {"Slow", "Normal", "Fast"};
    private static final String[] CURSOR_VALUES = {"Auto", "Shown", "Hidden"};

    private String mode;
    private String speed;
    private String cursor;
    private PocketUi.Setting modeRow;
    private PocketUi.Setting speedRow;
    private PocketUi.Setting cursorRow;

    static void open(Activity activity) {
        activity.startActivityForResult(new Intent(activity, TouchControlsActivity.class), REQUEST);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        mode = PageModels.touchControlsValue(setting("touch_controls", "\"auto\""));
        speed = valid(unquote(setting("touch_speed", "\"Normal\"")), SPEED_VALUES, "Normal");
        cursor = valid(unquote(setting("cursor", "\"Auto\"")), CURSOR_VALUES, "Auto");

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(PocketUi.background(this));
        LinearLayout page = PocketUi.page(this);
        page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                page.getPaddingRight(), 0);
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        PocketUi.padBottomForSystemBars(scroll, PocketUi.PAGE_BOTTOM);
        setContentView(scroll);
        SystemBars.watch(this);

        page.addView(PocketUi.header(this, PocketUi.back(this, view -> finish()),
                "Touch controls", "On-screen controls and touch cursor behavior.", null));

        LinearLayout controls = PocketUi.card(this);
        controls.addView(PocketUi.text(this, "On-screen controls",
                PocketUi.TEXT_HEADING, PocketUi.textColor(this), 600));
        controls.addView(PocketUi.small(this,
                "Auto shows touch controls when a gamepad is not being used."),
                top(PocketUi.SPACE_1));
        modeRow = choiceRow(controls, "Touch controls", "On-screen button visibility",
                this::chooseMode, MODE_LABELS[indexOf(mode, MODE_VALUES)]);
        PocketUi.Setting edit = PocketUi.setting(this, "controller", "Edit touch controls",
                view -> openEditor()).chevron(this);
        edit.value("Move, size, hide and map the on-screen pad");
        edit.view.setContentDescription("Edit touch controls. "
                + Copy.get("edit_controls"));
        controls.addView(edit.view, top(PocketUi.SPACE_2));
        page.addView(controls, top(PocketUi.SPACE_4));

        LinearLayout cursorCard = PocketUi.card(this);
        cursorCard.addView(PocketUi.text(this, "Touch cursor",
                PocketUi.TEXT_HEADING, PocketUi.textColor(this), 600));
        speedRow = choiceRow(cursorCard, "Cursor speed", "How quickly touch moves the cursor",
                this::chooseSpeed, speed);
        cursorRow = choiceRow(cursorCard, "Cursor visibility", "Show or hide the touch cursor",
                this::chooseCursor, cursor);
        page.addView(cursorCard, top(PocketUi.SPACE_4));
    }

    private PocketUi.Setting choiceRow(LinearLayout card, String title, String description,
            View.OnClickListener action, String value) {
        PocketUi.Setting row = PocketUi.setting(this, "", title, action)
                .chevron(this).value(value);
        row.view.setContentDescription(title + ": " + value + ". " + description);
        card.addView(row.view, top(PocketUi.SPACE_2));
        return row;
    }

    private void chooseMode(View view) {
        choose("Touch controls", MODE_LABELS, MODE_VALUES, indexOf(mode, MODE_VALUES), value -> {
            String written = "auto".equals(value) ? "\"auto\"" : value;
            if (!putSetting("touch_controls", written)) return;
            mode = value;
            modeRow.value(MODE_LABELS[indexOf(mode, MODE_VALUES)]);
            ControllerPrefs.touchMode(this,
                    "false".equals(mode) ? ControllerPrefs.TOUCH_OFF
                            : "true".equals(mode) ? ControllerPrefs.TOUCH_ON
                            : ControllerPrefs.TOUCH_AUTO);
        });
    }

    private void chooseSpeed(View view) {
        choose("Cursor speed", SPEED_VALUES, SPEED_VALUES,
                indexOf(speed, SPEED_VALUES), value -> {
                    if (!putSetting("touch_speed", "\"" + value + "\"")) return;
                    speed = value;
                    speedRow.value(speed);
                });
    }

    private void chooseCursor(View view) {
        choose("Cursor visibility", CURSOR_VALUES, CURSOR_VALUES,
                indexOf(cursor, CURSOR_VALUES), value -> {
                    if (!putSetting("cursor", "\"" + value + "\"")) return;
                    cursor = value;
                    cursorRow.value(cursor);
                });
    }

    private void choose(String title, String[] labels, String[] values,
            int selected, ValueSelected callback) {
        AlertDialog dialog = new AlertDialog.Builder(PocketUi.dialogContext(this))
                .setTitle(title)
                .setSingleChoiceItems(labels, selected, (shown, which) -> {
                    callback.selected(values[which]);
                    shown.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(ignored -> PocketUi.applyDialogChrome(dialog));
        dialog.show();
    }

    private void openEditor() {
        if (gameProcess() != 0) {
            Popups.warning(this, "Close the running game before editing touch controls",
                    "close-game-touch-editor");
            return;
        }
        Intent intent = new Intent(this, Game.class);
        intent.putExtra("edit_touch", "true");
        intent.putExtra("orientation",
                getSharedPreferences("launcher", MODE_PRIVATE).getString("orientation", "auto"));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        android.app.ActivityOptions options = android.app.ActivityOptions.makeBasic();
        options.setLaunchDisplayId(Display.DEFAULT_DISPLAY);
        startActivity(intent, options.toBundle());
    }

    private int gameProcess() {
        String process = getPackageName() + ":game";
        ActivityManager manager = getSystemService(ActivityManager.class);
        if (manager == null) return 0;
        for (ActivityManager.RunningAppProcessInfo info : manager.getRunningAppProcesses()) {
            if (process.equals(info.processName)) return info.pid;
        }
        return 0;
    }

    private File settingsFile() {
        return new File(new File(getFilesDir(), "config"), "settings.toml");
    }

    private String setting(String key, String fallback) {
        try {
            for (String line : new String(readAll(settingsFile()), StandardCharsets.UTF_8).split("\n")) {
                String[] parts = line.split("=", 2);
                if (parts.length == 2 && parts[0].trim().equals(key)) {
                    return parts[1].trim();
                }
            }
        } catch (IOException ignored) {
        }
        return fallback;
    }

    private boolean putSetting(String key, String value) {
        File file = settingsFile();
        List<String> lines = new ArrayList<>();
        try {
            for (String line : new String(readAll(file), StandardCharsets.UTF_8).split("\n")) {
                String[] parts = line.split("=", 2);
                if (!line.isEmpty() && !(parts.length == 2 && parts[0].trim().equals(key))) {
                    lines.add(line);
                }
            }
        } catch (IOException ignored) {
            // none yet, the games' defaults hold
        }
        lines.add(0, key + " = " + value);
        file.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write((String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException error) {
            Popups.warning(this, "Could not save the setting: " + error.getMessage(), null);
            return false;
        }
    }

    private static byte[] readAll(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] bytes = new byte[(int) file.length()];
            int at = 0;
            while (at < bytes.length) {
                int read = in.read(bytes, at, bytes.length - at);
                if (read < 0) break;
                at += read;
            }
            return bytes;
        }
    }

    private static String unquote(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String valid(String value, String[] choices, String fallback) {
        for (String choice : choices) if (choice.equals(value)) return value;
        return fallback;
    }

    private static int indexOf(String value, String[] choices) {
        for (int i = 0; i < choices.length; i++) {
            if (choices[i].equals(value)) return i;
        }
        return 0;
    }

    private LinearLayout.LayoutParams top(int marginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = PocketUi.dp(this, marginDp);
        return params;
    }

    private interface ValueSelected {
        void selected(String value);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (PocketUi.isBack(event.getKeyCode())) {
            if (event.getAction() == KeyEvent.ACTION_UP && event.getRepeatCount() == 0) {
                finish();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
}
