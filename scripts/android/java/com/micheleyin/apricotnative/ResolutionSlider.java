package com.micheleyin.apricotnative;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.List;

/** Ticked resolution slider. Each tick is a 0.25 step. */
final class ResolutionSlider {
    interface Pick {
        void onPicked(String value);
    }

    private ResolutionSlider() {}

    static AlertDialog show(Context context, String title, String current,
            boolean followsDefault, boolean allowDefault, Pick pick) {
        // Game runs as Theme.NoTitleBar.Fullscreen and Themes.start skips it.
        // Build the slider with the Pocket dialog theme so the in-game control
        // matches Settings › Screen & display.
        Context themed = PocketUi.dialogContext(context);
        List<Float> steps = ResolutionScale.steps();
        float start = ResolutionScale.parse(current);
        final int[] index = {ResolutionScale.indexOf(start)};
        final boolean[] moved = {false};

        LinearLayout box = new LinearLayout(themed);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = PocketUi.dp(themed, PocketUi.SPACE_6);
        box.setPadding(pad, PocketUi.dp(themed, PocketUi.SPACE_2), pad, 0);

        TextView value = PocketUi.heading(themed, shown(steps.get(index[0]), followsDefault && !moved[0]));
        value.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(value, PocketUi.fill());

        SeekBar slider = new SeekBar(themed);
        slider.setMax(Math.max(0, steps.size() - 1));
        slider.setProgress(index[0]);
        slider.setFocusable(true);
        slider.setFocusableInTouchMode(true);
        slider.setContentDescription(title);
        style(themed, slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                index[0] = Math.max(0, Math.min(progress, steps.size() - 1));
                if (fromUser) moved[0] = true;
                value.setText(shown(steps.get(index[0]), followsDefault && !moved[0]));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        LinearLayout.LayoutParams sliderParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sliderParams.topMargin = PocketUi.dp(themed, PocketUi.SPACE_2);
        box.addView(slider, sliderParams);

        LinearLayout ends = PocketUi.row(themed);
        TextView low = PocketUi.small(themed, "Native");
        TextView high = PocketUi.small(themed, ResolutionScale.label(steps.get(steps.size() - 1)));
        high.setGravity(Gravity.END);
        ends.addView(low, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ends.addView(high, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(ends, PocketUi.gapTop(themed, PocketUi.SPACE_1));

        PocketUi.DialogBuilder builder = PocketUi.dialog(context);
        builder.setTitle(title)
                .setMessage(Copy.get("resolution"))
                .setView(box)
                .setPositiveButton("Set", (dialog, which) -> {
                    if (pick == null) return;
                    if (allowDefault && followsDefault && !moved[0]) {
                        pick.onPicked("default");
                    } else {
                        pick.onPicked(ResolutionScale.value(steps.get(index[0])));
                    }
                })
                .setNegativeButton("Cancel", null);
        if (allowDefault) {
            builder.setNeutralButton("Default", (dialog, which) -> {
                if (pick != null) pick.onPicked("default");
            });
        }
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(shownDialog -> {
            PocketUi.applyDialogChrome(dialog);
            slider.requestFocus();
        });
        dialog.show();
        return dialog;
    }

    /** Tint the track, thumb, and ticks with the launcher palette. */
    private static void style(Context context, SeekBar slider) {
        int accent = PocketUi.accentColor(context);
        int muted = PocketUi.mutedColor(context);
        int track = PocketUi.outlineColor(context);
        slider.setProgressTintList(ColorStateList.valueOf(accent));
        slider.setThumbTintList(ColorStateList.valueOf(accent));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(track));
        GradientDrawable tick = new GradientDrawable();
        tick.setShape(GradientDrawable.OVAL);
        tick.setColor(muted);
        int tickSize = PocketUi.dp(context, 4);
        tick.setSize(tickSize, tickSize);
        slider.setTickMark(tick);
        slider.setTickMarkTintList(ColorStateList.valueOf(muted));
    }

    private static String shown(float scale, boolean followingDefault) {
        String label = ResolutionScale.label(scale);
        return followingDefault ? "Default · " + label : label;
    }
}
