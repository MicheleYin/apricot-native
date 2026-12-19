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
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Focused subpage for on-screen controls and touch cursor behavior. */
public final class TouchControlsActivity extends Activity {
    static final int REQUEST = 89;
    private static final String EXTRA_MODE = "touch_mode";
    private static final String EXTRA_SPEED = "touch_speed";
    private static final String EXTRA_CURSOR = "touch_cursor";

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

    static void open(Activity activity, String mode, String speed, String cursor) {
        Intent intent = new Intent(activity, TouchControlsActivity.class);
        intent.putExtra(EXTRA_MODE, PageModels.touchControlsValue(mode));
        intent.putExtra(EXTRA_SPEED, valid(speed, SPEED_VALUES, "Normal"));
        intent.putExtra(EXTRA_CURSOR, valid(cursor, CURSOR_VALUES, "Auto"));
        activity.startActivityForResult(intent, REQUEST);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        mode = PageModels.touchControlsValue(getIntent().getStringExtra(EXTRA_MODE));
        speed = valid(getIntent().getStringExtra(EXTRA_SPEED), SPEED_VALUES, "Normal");
        cursor = valid(getIntent().getStringExtra(EXTRA_CURSOR), CURSOR_VALUES, "Auto");

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(PocketUi.background(this));
        LinearLayout page = PocketUi.page(this);
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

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

        LinearLayout actions = PocketUi.row(this);
        actions.addView(PocketUi.button(this, "Cancel", PocketUi.Kind.SOFT,
                view -> finish()), new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        actions.addView(PocketUi.button(this, "Save", PocketUi.Kind.PRIMARY,
                view -> save()), new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        page.addView(actions, top(PocketUi.SPACE_4));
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
            mode = value;
            modeRow.value(MODE_LABELS[indexOf(mode, MODE_VALUES)]);
        });
    }

    private void chooseSpeed(View view) {
        choose("Cursor speed", SPEED_VALUES, SPEED_VALUES,
                indexOf(speed, SPEED_VALUES), value -> {
                    speed = value;
                    speedRow.value(speed);
                });
    }

    private void chooseCursor(View view) {
        choose("Cursor visibility", CURSOR_VALUES, CURSOR_VALUES,
                indexOf(cursor, CURSOR_VALUES), value -> {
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

    private void save() {
        Intent result = new Intent();
        result.putExtra(EXTRA_MODE, mode);
        result.putExtra(EXTRA_SPEED, speed);
        result.putExtra(EXTRA_CURSOR, cursor);
        setResult(RESULT_OK, result);
        finish();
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
