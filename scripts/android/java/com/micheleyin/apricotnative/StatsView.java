package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

/**
 * Peanuts-style pause-hosted performance card: FPS, frame graph, metric tiles,
 * layout gear, quick frame-cap, and CTA into Peanuts-style game settings.
 */
final class StatsView {
    interface Host {
        void openGameSettings();
        void setFrameCap(int fps);
        void onDismissed(boolean settingsChanged);
    }

    private static AlertDialog openDialog;

    private StatsView() {}

    static boolean isOpen() {
        return openDialog != null && openDialog.isShowing();
    }

    /** Cancel the performance sheet (Back / B). True when one was showing. */
    static boolean cancelOpen() {
        AlertDialog dialog = openDialog;
        if (dialog == null || !dialog.isShowing()) return false;
        dialog.cancel();
        return true;
    }

    static void show(Activity activity, String title, Host host) {
        StatsConfig config = StatsConfig.load(activity);
        LinearLayout root = PocketUi.page(activity);
        TextView heading = PocketUi.heading(activity, title == null || title.isEmpty()
                ? "Performance" : title);
        root.addView(heading);

        TextView fpsLine = PocketUi.title(activity, "—");
        fpsLine.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(fpsLine, PocketUi.gapTop(activity, PocketUi.SPACE_2));

        TextView pace = PocketUi.chip(activity, "…");
        pace.setGravity(Gravity.CENTER);
        LinearLayout paceRow = PocketUi.row(activity);
        paceRow.setGravity(Gravity.CENTER_HORIZONTAL);
        paceRow.addView(pace);
        root.addView(paceRow, PocketUi.gapTop(activity, PocketUi.SPACE_2));

        FrameGraphView graph = new FrameGraphView(activity);
        LinearLayout.LayoutParams graphParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, PocketUi.dp(activity, 72));
        graphParams.topMargin = PocketUi.dp(activity, PocketUi.SPACE_3);
        root.addView(graph, graphParams);

        LinearLayout tiles = new LinearLayout(activity);
        tiles.setOrientation(LinearLayout.VERTICAL);
        root.addView(tiles, PocketUi.gapTop(activity, PocketUi.SPACE_3));

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.addView(PocketUi.button(activity, "Game settings", PocketUi.Kind.PRIMARY,
                view -> {
                    if (host != null) host.openGameSettings();
                }));
        actions.addView(PocketUi.button(activity, "Frame cap", PocketUi.Kind.TONAL,
                view -> showFrameCapPicker(activity, host)),
                PocketUi.gapTop(activity, PocketUi.SPACE_2));
        actions.addView(PocketUi.button(activity, "Stats layout", PocketUi.Kind.QUIET,
                view -> showLayoutSheet(activity, config.preset, chosen -> {
                    StatsConfig.save(activity, chosen);
                    refresh(activity, fpsLine, pace, graph, tiles, new StatsConfig(chosen));
                })),
                PocketUi.gapTop(activity, PocketUi.SPACE_2));
        root.addView(actions, PocketUi.gapTop(activity, PocketUi.SECTION_GAP));

        Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] changed = {false};
        Host live = new Host() {
            @Override
            public void openGameSettings() {
                if (host != null) host.openGameSettings();
                changed[0] = true;
            }

            @Override
            public void setFrameCap(int fps) {
                if (host != null) host.setFrameCap(fps);
                changed[0] = true;
                refresh(activity, fpsLine, pace, graph, tiles, StatsConfig.load(activity));
            }

            @Override
            public void onDismissed(boolean settingsChanged) {
                if (host != null) host.onDismissed(settingsChanged || changed[0]);
            }
        };
        ((View) actions.getChildAt(0)).setOnClickListener(view -> live.openGameSettings());
        ((View) actions.getChildAt(1)).setOnClickListener(view ->
                showFrameCapPicker(activity, live));

        Runnable tick = new Runnable() {
            @Override
            public void run() {
                refresh(activity, fpsLine, pace, graph, tiles, StatsConfig.load(activity));
                handler.postDelayed(this, 500);
            }
        };
        handler.post(tick);

        AlertDialog dialog = PocketUi.sheet(activity, "Performance monitor", root)
                .setPositiveButton("Close", (d, which) -> {})
                .setOnDismissListener(d -> {
                    if (openDialog == d) openDialog = null;
                    handler.removeCallbacksAndMessages(null);
                    live.onDismissed(changed[0]);
                })
                .create();
        openDialog = dialog;
        PocketUi.onShow(dialog, null);
        dialog.show();
        refresh(activity, fpsLine, pace, graph, tiles, config);
    }

    private static void refresh(Context context, TextView fpsLine, TextView pace,
            FrameGraphView graph, LinearLayout tiles, StatsConfig config) {
        GameStats stats = GameStats.poll();
        String measuredFps = stats.fps == stats.presentedFps
                ? String.valueOf(stats.fps)
                : stats.fps + "→" + stats.presentedFps;
        fpsLine.setText(stats.targetFps > 0
                ? measuredFps + " / " + stats.targetFps + " FPS"
                : measuredFps + " FPS");
        pace.setText(stats.onPace ? "ON PACE" : "BEHIND");
        graph.setSamples(stats.frameTimes, FrameStats.aimMs(stats.targetFps));

        tiles.removeAllViews();
        if (config.frame) {
            tiles.addView(tile(context, "Frame",
                    stats.medianMs == null ? "—" : String.format("%.1f ms", stats.medianMs)));
        }
        if (config.onePercentLow) {
            tiles.addView(tile(context, "1% low",
                    stats.onePercentLowFps == null
                            ? "—"
                            : String.format("%.1f FPS", stats.onePercentLowFps)),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        if (config.soc) {
            String temp = readSocTemp();
            if (temp != null) {
                tiles.addView(tile(context, "SoC", temp),
                        PocketUi.gapTop(context, PocketUi.SPACE_2));
            }
        }
        if (config.battery) {
            String battery = readBattery();
            if (battery != null) {
                tiles.addView(tile(context, "Battery", battery),
                        PocketUi.gapTop(context, PocketUi.SPACE_2));
            }
        }
        if (config.ram) {
            String ram = readRam();
            if (ram != null) {
                tiles.addView(tile(context, "RAM", ram),
                        PocketUi.gapTop(context, PocketUi.SPACE_2));
            }
        }
        if (config.runClock) {
            tiles.addView(tile(context, "Run", GameStats.formatRunClock(stats.runElapsedMs)),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
    }

    private static View tile(Context context, String label, String value) {
        PocketUi.Setting row = PocketUi.setting(context, "•", label, null).value(value);
        return row.view;
    }

    private static void showFrameCapPicker(Activity activity, Host host) {
        final String[] labels = {
                "15 FPS", "20 FPS", "30 FPS", "40 FPS", "45 FPS", "60 FPS"
            };
        final int[] values = {15, 20, 30, 40, 45, 60};
        PocketUi.choose(activity, "Frame cap", labels, -1, which -> {
            if (host != null && which >= 0 && which < values.length) {
                host.setFrameCap(values[which]);
            }
        });
    }

    private interface PresetPick {
        void onChosen(StatsConfig.Preset preset);
    }

    private static void showLayoutSheet(Activity activity, StatsConfig.Preset current,
            PresetPick pick) {
        StatsConfig.Preset[] presets = StatsConfig.Preset.values();
        String[] labels = new String[presets.length];
        int selected = 0;
        for (int i = 0; i < presets.length; i++) {
            labels[i] = StatsConfig.label(presets[i]);
            if (presets[i] == current) selected = i;
        }
        PocketUi.choose(activity, "Stats layout", labels, selected, which -> {
            if (pick != null && which >= 0 && which < presets.length) {
                pick.onChosen(presets[which]);
            }
        });
    }

    private static String readSocTemp() {
        File zone = new File("/sys/class/thermal/thermal_zone0/temp");
        String raw = readFirstLine(zone);
        if (raw == null) return null;
        try {
            long milli = Long.parseLong(raw.trim());
            return (milli / 1000L) + "°C";
        } catch (NumberFormatException error) {
            return null;
        }
    }

    private static String readBattery() {
        File supply = new File("/sys/class/power_supply");
        File[] entries = supply.listFiles();
        if (entries == null) return null;
        for (File entry : entries) {
            String type = readFirstLine(new File(entry, "type"));
            if (type == null || !type.trim().equalsIgnoreCase("Battery")) continue;
            String capacity = readFirstLine(new File(entry, "capacity"));
            if (capacity == null) continue;
            return capacity.trim() + "%";
        }
        return null;
    }

    private static String readRam() {
        String total = null;
        String available = null;
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("MemTotal:")) total = line;
                else if (line.startsWith("MemAvailable:")) available = line;
            }
        } catch (Exception ignored) {
            return null;
        }
        Long totalKb = parseMemKb(total);
        Long availKb = parseMemKb(available);
        if (totalKb == null || availKb == null || totalKb <= 0) return null;
        long usedMb = Math.max(0L, (totalKb - availKb) / 1024L);
        long totalMb = totalKb / 1024L;
        return usedMb + " / " + totalMb + " MB";
    }

    private static Long parseMemKb(String line) {
        if (line == null) return null;
        String[] parts = line.split("\\s+");
        if (parts.length < 2) return null;
        try {
            return Long.parseLong(parts[1]);
        } catch (NumberFormatException error) {
            return null;
        }
    }

    private static String readFirstLine(File file) {
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            return reader.readLine();
        } catch (Exception error) {
            return null;
        }
    }

    private static final class FrameGraphView extends View {
        private float[] samples = new float[0];
        private Float aimMs;
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint aim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        FrameGraphView(Context context) {
            super(context);
            // Peanuts StatsView / HistogramSpan: dark well, level-coloured bars.
            aim.setColor(0xFF4CAF50);
            back.setColor(0xFF1C1610);
        }

        void setSamples(float[] samples, Float aimMs) {
            this.samples = samples == null ? new float[0] : samples;
            this.aimMs = aimMs;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float height = getHeight();
            rect.set(0, 0, width, height);
            canvas.drawRoundRect(rect, PocketUi.dp(getContext(), 12),
                    PocketUi.dp(getContext(), 12), back);
            if (samples.length == 0) return;
            int start = Math.max(0, samples.length - 60);
            int count = samples.length - start;
            float target = aimMs == null ? 0f : aimMs;
            if (!(target > 0f)) {
                Float median = FrameStats.medianMs(samples);
                if (median != null) target = median;
            }
            float gap = count > 1 ? 1f : 0f;
            float barWidth = (width - 16f - gap * (count - 1)) / count;
            float left = 8f;
            float bottom = height - 8f;
            float chartHeight = height - 16f;
            for (int i = 0; i < count; i++) {
                float ms = samples[start + i];
                int lv = FrameStats.level(ms, target);
                int bk = FrameStats.bucket(ms, target);
                float barHeight = chartHeight * (bk + 1) / (float) FrameStats.BUCKETS;
                bar.setColor(FrameStats.barColor(lv));
                float x = left + i * (barWidth + gap);
                canvas.drawRect(x, bottom - barHeight, x + barWidth, bottom, bar);
            }
            // Target sits at half height: bars scale to 2× target (Peanuts bucket).
            if (target > 0f) {
                float y = bottom - 0.5f * chartHeight;
                canvas.drawRect(left, y, width - 8f, y + 2f, aim);
            }
        }
    }
}
