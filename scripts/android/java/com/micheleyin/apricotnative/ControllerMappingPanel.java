package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.LinkedHashMap;
import java.util.Map;

/** Inline mapping rows grouped by controller-button type. */
final class ControllerMappingPanel {
    private static final TypeGroup[] TYPES = {
        new TypeGroup("Face buttons", "A", "B", "X", "Y"),
        new TypeGroup("Shoulder buttons", "L", "R", "ZL", "ZR"),
        new TypeGroup("D-pad", "Up", "Down", "Left", "Right"),
        new TypeGroup("Stick clicks", "L3", "R3"),
        new TypeGroup("System buttons", "Start", "Select"),
        new TypeGroup("Microphone", "Blow")
    };

    interface Listener {
        void onTargetSelected(ControllerMappingPanel panel, String target);
    }

    private static final class TypeGroup {
        final String title;
        final String[] targets;

        TypeGroup(String title, String... targets) {
            this.title = title;
            this.targets = targets;
        }
    }

    private final LinearLayout root;
    private final Map<String, PocketUi.Setting> rows = new LinkedHashMap<>();

    ControllerMappingPanel(Activity activity, String description, String[] targets,
            Listener listener) {
        root = PocketUi.column(activity);
        PocketUi.padDialog(root);
        root.addView(PocketUi.heading(activity, "3DS buttons"));
        if (description != null && !description.trim().isEmpty()) {
            root.addView(PocketUi.caption(activity, description),
                    PocketUi.gapTop(activity, PocketUi.SPACE_1));
        }

        int availableWidth = dialogContentWidthDp(activity);
        int columns = HomeViews.columnsForWidth(availableWidth, 240, PocketUi.GAP, 4);
        LinearLayout grid = PocketUi.column(activity);
        LinearLayout row = null;
        int index = 0;
        for (TypeGroup type : TYPES) {
            LinearLayout group = group(activity, type, targets, listener);
            if (group == null) continue;
            if (index % columns == 0) {
                row = PocketUi.row(activity);
                row.setGravity(android.view.Gravity.TOP);
                row.setBaselineAligned(false);
                grid.addView(row, PocketUi.gapBottom(activity, PocketUi.GAP));
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (index % columns > 0) {
                params.setMarginStart(PocketUi.dp(activity, PocketUi.GAP));
            }
            row.addView(group, params);
            index++;
        }
        LinearLayout other = otherGroup(activity, targets, listener);
        if (other != null) {
            if (index % columns == 0) {
                row = PocketUi.row(activity);
                row.setGravity(android.view.Gravity.TOP);
                row.setBaselineAligned(false);
                grid.addView(row, PocketUi.gapBottom(activity, PocketUi.GAP));
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (index % columns > 0) {
                params.setMarginStart(PocketUi.dp(activity, PocketUi.GAP));
            }
            row.addView(other, params);
            index++;
        }
        int trailing = index % columns;
        if (trailing != 0 && row != null) {
            for (int i = trailing; i < columns; i++) {
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                params.setMarginStart(PocketUi.dp(activity, PocketUi.GAP));
                row.addView(new View(activity), params);
            }
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(grid, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int screenHeightDp = activity.getResources().getConfiguration().screenHeightDp;
        if (screenHeightDp <= 0) {
            android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
            screenHeightDp = Math.round(metrics.heightPixels / metrics.density);
        }
        int listHeight = Math.max(180, Math.min(760, screenHeightDp - 260));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(activity, listHeight)));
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

    static void sizeDialog(Activity activity, AlertDialog dialog) {
        android.view.Window window = dialog.getWindow();
        if (window == null) return;
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        int width = dialogWidthPx(activity);
        int height = Math.min(PocketUi.dp(activity, 900),
                metrics.heightPixels - PocketUi.dp(activity, 48));
        window.setLayout(Math.max(1, width), Math.max(1, height));
    }

    private static int dialogContentWidthDp(Activity activity) {
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        int dialogWidthDp = Math.round(dialogWidthPx(activity) / metrics.density);
        return Math.max(1, dialogWidthDp - PocketUi.SPACE_5 * 2);
    }

    private static int dialogWidthPx(Activity activity) {
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        return Math.min(PocketUi.dp(activity, 1120),
                metrics.widthPixels - PocketUi.dp(activity, 32));
    }

    private LinearLayout group(Activity activity, TypeGroup type, String[] targets,
            Listener listener) {
        LinearLayout group = PocketUi.listCard(activity);
        boolean hasTargets = false;
        for (String target : type.targets) {
            if (!contains(targets, target)) continue;
            addTarget(activity, group, type.title, target, listener, hasTargets);
            hasTargets = true;
        }
        return hasTargets ? group : null;
    }

    private LinearLayout otherGroup(Activity activity, String[] targets, Listener listener) {
        LinearLayout group = PocketUi.listCard(activity);
        boolean hasTargets = false;
        for (String target : targets) {
            if (containsType(target)) continue;
            addTarget(activity, group, "Other", target, listener, hasTargets);
            hasTargets = true;
        }
        return hasTargets ? group : null;
    }

    private void addTarget(Activity activity, LinearLayout group, String title, String target,
            Listener listener, boolean hasTargets) {
        if (!hasTargets) group.addView(PocketUi.section(activity, title));
        else group.addView(PocketUi.divider(activity));
        PocketUi.Setting row = PocketUi.setting(activity, "controller",
                "3DS " + target, view -> listener.onTargetSelected(this, target))
                .chevron(activity);
        rows.put(target, row);
        group.addView(row.view);
    }

    private static boolean containsType(String target) {
        for (TypeGroup type : TYPES) {
            if (contains(type.targets, target)) return true;
        }
        return false;
    }

    private static boolean contains(String[] targets, String target) {
        for (String candidate : targets) {
            if (candidate.equals(target)) return true;
        }
        return false;
    }
}
