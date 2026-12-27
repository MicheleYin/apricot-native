package com.micheleyin.apricotnative;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Read-only, categorized storage report. Scanning is performed by the caller off the UI thread. */
final class StorageBreakdownDialog {
    private static final int[] METER_COLORS = {
        Color.rgb(95, 160, 111), Color.rgb(232, 177, 69),
        Color.rgb(121, 145, 210), Color.rgb(192, 119, 181)
    };

    private StorageBreakdownDialog() {}

    static AlertDialog show(Context context, StorageUsage.Report report) {
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 16));

        TextView total = text(context,
                (report.complete ? "Installed usage  ·  " : "Installed usage (partial)  ·  ")
                        + StorageUsage.format(report.totalBytes), true);
        content.addView(total);
        if (!report.complete) {
            content.addView(text(context,
                    "Some locations could not be read. Their values are shown as unavailable, not zero.",
                    false), top(context, 4));
        }
        for (String error : report.errors) {
            content.addView(text(context, "Unavailable · " + error, false), top(context, 5));
        }

        if (report.games.isEmpty()) {
            content.addView(text(context, "No installed games found.", false), top(context, 12));
        } else {
            for (StorageUsage.GameBreakdown game : report.games) {
                addGame(context, content, game);
            }
        }

        if (!report.originals.isEmpty()) {
            content.addView(text(context,
                    "Loose originals · reclaimable  ·  " + StorageUsage.format(report.reclaimableBytes),
                    true), top(context, 18));
            content.addView(text(context,
                    "Original dumps are separate from installed game usage and can be removed after a successful build.",
                    false), top(context, 3));
            for (StorageUsage.OriginalBreakdown original : report.originals) {
                String value = original.available()
                        ? StorageUsage.format(original.bytes)
                        : "Unavailable · " + original.error;
                content.addView(text(context, original.name + "  ·  " + value, false),
                        top(context, 6));
            }
        }

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.addView(content);
        return PocketUi.dialog(context).setTitle("Storage breakdown")
                .setView(scroll)
                .setPositiveButton("Close", null)
                .show();
    }

    private static void addGame(Context context, LinearLayout parent,
            StorageUsage.GameBreakdown game) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
        card.setBackground(PocketUi.round(context, PocketUi.background(context),
                PocketUi.RADIUS_CARD, PocketUi.outlineColor(context), 1));
        String title = game.displayName;
        card.addView(text(context,
                title + "  ·  " + (game.complete() ? "" : "at least ")
                        + StorageUsage.format(game.bytes), true));
        if (!game.complete()) {
            card.addView(text(context, "One or more categories are unavailable.", false),
                    top(context, 2));
        }

        card.addView(meter(context, game), top(context, 5));

        card.addView(legend(context, game), top(context, 5));
        parent.addView(card, top(context, 10));
    }

    static View legend(Context context, StorageUsage.GameBreakdown game) {
        LinearLayout legend = new LinearLayout(context);
        legend.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < game.categories.size(); i++) {
            StorageUsage.Category category = game.categories.get(i);
            String value = category.available()
                    ? StorageUsage.format(category.bytes)
                    : "Unavailable · " + category.error;
            TextView line = text(context, category.name + "  ·  " + value, false);
            line.setCompoundDrawablePadding(dp(context, 8));
            GradientDrawable swatch = new GradientDrawable();
            swatch.setColor(METER_COLORS[i % METER_COLORS.length]);
            swatch.setCornerRadius(dp(context, 3));
            swatch.setSize(dp(context, 10), dp(context, 10));
            line.setCompoundDrawablesWithIntrinsicBounds(swatch, null, null, null);
            legend.addView(line, top(context, 4));
        }
        return legend;
    }

    static View meter(Context context, StorageUsage.GameBreakdown game) {
        LinearLayout meter = new LinearLayout(context);
        meter.setOrientation(LinearLayout.HORIZONTAL);
        meter.setGravity(Gravity.CENTER_VERTICAL);
        meter.setContentDescription(game.displayName + " storage categories");
        long total = game.bytes;
        if (total > 0) {
            for (int i = 0; i < game.categories.size(); i++) {
                StorageUsage.Category category = game.categories.get(i);
                if (category.bytes <= 0) continue;
                View segmentView = new View(context);
                GradientDrawable drawable = new GradientDrawable();
                drawable.setColor(METER_COLORS[i % METER_COLORS.length]);
                drawable.setCornerRadius(dp(context, 4));
                segmentView.setBackground(drawable);
                segmentView.setContentDescription(category.name + ": "
                        + StorageUsage.format(category.bytes));
                meter.addView(segmentView, new LinearLayout.LayoutParams(
                        0, dp(context, 5), (float) category.bytes / (float) total));
            }
        }
        return meter;
    }

    private static TextView text(Context context, String value, boolean strong) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(strong ? PocketUi.textColor(context) : PocketUi.mutedColor(context));
        view.setTextSize(strong ? PocketUi.TEXT_BODY : PocketUi.TEXT_SMALL);
        if (strong) view.setTypeface(null, Typeface.BOLD);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setContentDescription(value);
        return view;
    }

    private static LinearLayout.LayoutParams top(Context context, int dp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(context, dp);
        return params;
    }

    private static int dp(Context context, int value) {
        return PocketUi.dp(context, value);
    }
}
