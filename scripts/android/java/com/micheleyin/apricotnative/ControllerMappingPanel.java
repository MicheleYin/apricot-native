package com.micheleyin.apricotnative;

import android.app.Activity;
import android.view.InputDevice;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Shared controller illustration and inline mapping rows for controller setup dialogs. */
final class ControllerMappingPanel {
    interface Listener {
        void onTargetSelected(ControllerMappingPanel panel, String target);
    }

    private final LinearLayout root;
    private final ControllerPadView illustration;
    private final Map<String, PocketUi.Setting> rows = new LinkedHashMap<>();

    ControllerMappingPanel(Activity activity, InputDevice device, String description,
            String[] targets, Listener listener) {
        int width = activity.getResources().getConfiguration().screenWidthDp;
        int height = activity.getResources().getConfiguration().screenHeightDp;
        boolean sideBySide = width >= 680;

        root = new LinearLayout(activity);
        root.setOrientation(sideBySide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.setGravity(android.view.Gravity.TOP);
        PocketUi.padDialog(root);

        LinearLayout preview = PocketUi.card(activity);
        preview.addView(PocketUi.heading(activity, "Controller"));
        illustration = new ControllerPadView(activity);
        illustration.setDevice(device);
        int artworkHeight = sideBySide
                ? Math.max(140, Math.min(250, height - 220)) : 160;
        preview.addView(illustration, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(activity, artworkHeight)));
        TextView hint = PocketUi.caption(activity, description);
        preview.addView(hint, PocketUi.gapTop(activity, PocketUi.SPACE_2));

        LinearLayout mappings = PocketUi.column(activity);
        mappings.addView(PocketUi.heading(activity, "3DS buttons"));
        int leftCount = (targets.length + 1) / 2;
        LinearLayout leftColumn = PocketUi.column(activity);
        LinearLayout rightColumn = PocketUi.column(activity);
        for (int i = 0; i < targets.length; i++) {
            String target = targets[i];
            PocketUi.Setting row = PocketUi.setting(activity, "controller",
                    "3DS " + target, view -> listener.onTargetSelected(this, target))
                    .chevron(activity);
            rows.put(target, row);
            LinearLayout column = i < leftCount ? leftColumn : rightColumn;
            if (column.getChildCount() > 0) column.addView(PocketUi.divider(activity));
            column.addView(row.view);
        }
        LinearLayout columns = PocketUi.row(activity);
        columns.addView(leftColumn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rightParams.leftMargin = PocketUi.dp(activity, PocketUi.SPACE_2);
        columns.addView(rightColumn, rightParams);
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(columns, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int listHeight = sideBySide
                ? Math.max(180, Math.min(520, height - 260))
                : Math.max(180, Math.min(340, height - artworkHeight - 260));
        mappings.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(activity, listHeight)));

        if (sideBySide) {
            LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f);
            previewParams.rightMargin = PocketUi.dp(activity, PocketUi.SPACE_3);
            root.addView(preview, previewParams);
            root.addView(mappings, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f));
        } else {
            root.addView(preview, PocketUi.fill());
            root.addView(mappings, PocketUi.gapTop(activity, PocketUi.SPACE_3));
        }
    }

    View view() {
        return root;
    }

    void setValue(String target, String value, boolean waiting) {
        PocketUi.Setting row = rows.get(target);
        if (row == null) return;
        row.value(value);
        row.view.setContentDescription("3DS " + target + ", " + value
                + (waiting ? ". Press a controller button to assign." : ". Change mapping."));
    }

    void highlight(String buttonName) {
        Set<String> pressed = buttonName == null
                ? Collections.emptySet() : Collections.singleton(buttonName);
        illustration.setState(pressed, 0f, 0f, 0f, 0f, 0f, 0f);
    }
}
