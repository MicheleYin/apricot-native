package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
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
    private static final String[] LEFT_TARGETS = {
            "L", "ZL", "L3", "Up", "Down", "Left", "Right", "Select"
    };
    private static final String[] RIGHT_TARGETS = {
            "R", "ZR", "R3", "A", "B", "X", "Y", "Start"
    };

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
        boolean sideBySide = width >= 760;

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
        LinearLayout mappingContent = PocketUi.column(activity);
        mappingContent.addView(PocketUi.heading(activity, "3DS buttons"));
        LinearLayout left = group(activity, "Left side", targets, LEFT_TARGETS, listener);
        LinearLayout right = group(activity, "Right side", targets, RIGHT_TARGETS, listener);
        LinearLayout other = otherGroup(activity, targets, listener);
        LinearLayout groups = sideBySide ? PocketUi.row(activity) : PocketUi.column(activity);
        if (sideBySide) {
            if (left != null) {
                groups.addView(left, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            if (right != null) {
                LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (left != null) rightParams.leftMargin = PocketUi.dp(activity, PocketUi.SPACE_2);
                groups.addView(right, rightParams);
            }
        } else {
            if (left != null) groups.addView(left, PocketUi.fill());
            if (right != null) groups.addView(right, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }
        mappingContent.addView(groups);
        if (other != null) {
            mappingContent.addView(other, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(mappingContent, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int listHeight = sideBySide
                ? Math.max(180, Math.min(580, height - 240))
                : Math.max(180, Math.min(520, height - artworkHeight - 240));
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

    static void sizeDialog(Activity activity, AlertDialog dialog) {
        android.view.Window window = dialog.getWindow();
        if (window == null) return;
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        int width = Math.min(PocketUi.dp(activity, 1120),
                metrics.widthPixels - PocketUi.dp(activity, 32));
        int height = Math.min(PocketUi.dp(activity, 900),
                metrics.heightPixels - PocketUi.dp(activity, 48));
        window.setLayout(Math.max(1, width), Math.max(1, height));
    }

    private LinearLayout group(Activity activity, String title, String[] targets,
            String[] orderedTargets, Listener listener) {
        LinearLayout group = PocketUi.column(activity);
        boolean hasTargets = false;
        for (String target : orderedTargets) {
            if (!contains(targets, target)) continue;
            if (!hasTargets) group.addView(PocketUi.section(activity, title));
            addTarget(activity, group, target, listener);
            hasTargets = true;
        }
        return hasTargets ? group : null;
    }

    private LinearLayout otherGroup(Activity activity, String[] targets, Listener listener) {
        LinearLayout group = PocketUi.column(activity);
        boolean hasTargets = false;
        for (String target : targets) {
            if (contains(LEFT_TARGETS, target) || contains(RIGHT_TARGETS, target)) continue;
            if (!hasTargets) group.addView(PocketUi.section(activity, "Other"));
            addTarget(activity, group, target, listener);
            hasTargets = true;
        }
        return hasTargets ? group : null;
    }

    private void addTarget(Activity activity, LinearLayout group, String target, Listener listener) {
        PocketUi.Setting row = PocketUi.setting(activity, "controller",
                "3DS " + target, view -> listener.onTargetSelected(this, target))
                .chevron(activity);
        rows.put(target, row);
        if (group.getChildCount() > 1) group.addView(PocketUi.divider(activity));
        group.addView(row.view);
    }

    private static boolean contains(String[] targets, String target) {
        for (String candidate : targets) {
            if (candidate.equals(target)) return true;
        }
        return false;
    }
}
