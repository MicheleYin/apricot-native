package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.text.DateFormat;
import java.util.Date;

/**
 * Pause-hosted performance card: FPS, frame graph, metric tiles, power,
 * battery time left, HUD modes, and a quick frame-cap.
 */
final class StatsView {
    interface Host {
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

    static void show(Activity activity, String title, String gameId, Host host) {
        StatsConfig config = HudModeSettings.load(activity, gameId);
        StatsConfig[] activeConfig = {config};
        final boolean[] changed = {false};
        DevicePower.Meter batteryMeter = new DevicePower.Meter();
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
        actions.addView(PocketUi.button(activity, "Frame cap", PocketUi.Kind.PRIMARY,
                view -> showFrameCapPicker(activity, host)));
        actions.addView(PocketUi.button(activity, "HUD mode", PocketUi.Kind.QUIET,
                view -> showHudModeSheet(activity, gameId,
                        activeConfig[0], chosen -> {
                            activeConfig[0] = chosen;
                            changed[0] = true;
                            refresh(activity, fpsLine, paceRow, pace, graph, tiles,
                                    chosen, batteryMeter);
                        })),
                PocketUi.gapTop(activity, PocketUi.SPACE_2));
        root.addView(actions, PocketUi.gapTop(activity, PocketUi.SECTION_GAP));

        Handler handler = new Handler(Looper.getMainLooper());
        Host live = new Host() {
            @Override
            public void setFrameCap(int fps) {
                if (host != null) host.setFrameCap(fps);
                changed[0] = true;
                refresh(activity, fpsLine, paceRow, pace, graph, tiles,
                        activeConfig[0], batteryMeter);
            }

            @Override
            public void onDismissed(boolean settingsChanged) {
                if (host != null) host.onDismissed(settingsChanged || changed[0]);
            }
        };
        ((View) actions.getChildAt(0)).setOnClickListener(view ->
                showFrameCapPicker(activity, live));

        Runnable tick = new Runnable() {
            @Override
            public void run() {
                refresh(activity, fpsLine, paceRow, pace, graph, tiles,
                        activeConfig[0], batteryMeter);
                handler.postDelayed(this, 500);
            }
        };
        handler.post(tick);

        AlertDialog dialog = PocketUi.sheet(activity, "Performance monitor", root)
                .setNegativeButton("Close", null)
                .setOnDismissListener(d -> {
                    if (openDialog == d) openDialog = null;
                    handler.removeCallbacksAndMessages(null);
                    live.onDismissed(changed[0]);
                })
                .create();
        openDialog = dialog;
        PocketUi.onShow(dialog, null);
        dialog.show();
        refresh(activity, fpsLine, paceRow, pace, graph, tiles, config, batteryMeter);
    }

    private static void refresh(Context context, TextView fpsLine, View paceRow, TextView pace,
            FrameGraphView graph, LinearLayout tiles, StatsConfig config,
            DevicePower.Meter batteryMeter) {
        GameStats stats = GameStats.poll();
        String measuredFps = stats.fps == stats.presentedFps
                ? String.valueOf(stats.fps)
                : stats.fps + "→" + stats.presentedFps;
        fpsLine.setVisibility(config.enabled && config.fps ? View.VISIBLE : View.GONE);
        paceRow.setVisibility(config.enabled && config.pace ? View.VISIBLE : View.GONE);
        graph.setVisibility(config.enabled && config.graph ? View.VISIBLE : View.GONE);
        tiles.setVisibility(config.enabled && config.hasItems() ? View.VISIBLE : View.GONE);
        fpsLine.setText(stats.targetFps > 0
                ? measuredFps + " / " + stats.targetFps + " FPS"
                : measuredFps + " FPS");
        pace.setText(stats.onPace ? "ON PACE" : "BEHIND");
        graph.setSamples(stats.frameTimes, FrameStats.aimMs(stats.targetFps));

        tiles.removeAllViews();
        if (config.enabled && config.frame) {
            tiles.addView(tile(context, "Frame",
                    stats.medianMs == null ? "—" : String.format("%.1f ms", stats.medianMs)));
        }
        if (config.enabled && config.onePercentLow) {
            tiles.addView(tile(context, "1% low",
                    stats.onePercentLowFps == null
                            ? "—"
                            : String.format("%.1f FPS", stats.onePercentLowFps)),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        if (config.enabled && config.soc) {
            String temp = readSocTemp();
            if (temp != null) {
                tiles.addView(tile(context, "SoC", temp),
                        PocketUi.gapTop(context, PocketUi.SPACE_2));
            }
        }
        if (config.enabled && config.battery) {
            String battery = readBattery(context);
            if (battery != null) {
                tiles.addView(tile(context, "Battery", battery),
                        PocketUi.gapTop(context, PocketUi.SPACE_2));
            }
        }
        if (config.enabled && (config.power || config.timeLeft)) {
            DevicePower.Reading batteryMetrics = readBatteryMetrics(context, batteryMeter);
            if (config.power) {
                String power = DevicePower.wattsLabel(batteryMetrics.watts);
                if (power == null) power = sysfsPower();
                if (power != null) {
                    tiles.addView(tile(context, "Power", power),
                            PocketUi.gapTop(context, PocketUi.SPACE_2));
                }
            }
            if (config.enabled && config.clock) {
                tiles.addView(tile(context, "Clock",
                        DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date())),
                        PocketUi.gapTop(context, PocketUi.SPACE_2));
            }
            if (config.timeLeft) {
                String left = batteryMetrics.timeLeftLabel();
                if (left == null) left = sysfsTimeLeft();
                if (left != null) {
                    String label = left.startsWith("Charg") || "Full".equals(left)
                            ? "Charge" : "Time left";
                    tiles.addView(tile(context, label, left),
                            PocketUi.gapTop(context, PocketUi.SPACE_2));
                }
            }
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

    private interface ConfigPick {
        void onChosen(StatsConfig config);
    }

    static void editHudItems(Activity activity, String gameId, Runnable onUpdated) {
        showCustomItems(activity, HudModeSettings.load(activity, gameId), gameId,
                config -> {
                    if (onUpdated != null) onUpdated.run();
                });
    }

    private static void showHudModeSheet(Activity activity, String gameId,
            StatsConfig current, ConfigPick pick) {
        String[] modes;
        if (gameId == null || gameId.isEmpty()) {
            modes = StatsConfig.MODE_LABELS;
        } else {
            modes = new String[StatsConfig.MODE_LABELS.length + 1];
            modes[0] = "Use general setting";
            System.arraycopy(StatsConfig.MODE_LABELS, 0, modes, 1,
                    StatsConfig.MODE_LABELS.length);
        }
        PocketUi.choose(activity, "Performance HUD", modes,
                HudModeSettings.pickerIndex(current, gameId), which -> {
            String value = gameId != null && !gameId.isEmpty() && which == 0
                    ? "default"
                    : StatsConfig.valueForIndex(which
                            - (gameId == null || gameId.isEmpty() ? 0 : 1));
            if (!HudModeSettings.setMode(activity, gameId, value)) {
                Popups.warning(activity, "Could not save performance HUD mode.",
                        "save-hud-mode");
                return;
            }
            StatsConfig chosen = HudModeSettings.load(activity, gameId);
            if ("custom".equals(value)) {
                showCustomItems(activity, chosen, gameId, pick);
            } else if (pick != null) {
                pick.onChosen(chosen);
            }
        });
    }

    private static void showCustomItems(Activity activity, StatsConfig current,
            String gameId, ConfigPick pick) {
        boolean[] selected = current.itemSelection();
        AlertDialog.Builder builder = PocketUi.dialog(activity);
        builder.setTitle("Custom HUD items");
        builder.setMessage("Choose the metrics shown in the performance HUD.");
        builder.setMultiChoiceItems(StatsConfig.ITEM_LABELS, selected,
                (choiceDialog, which, checked) -> selected[which] = checked);
        builder.setNegativeButton("Cancel", (choiceDialog, which) -> {
            if (pick != null) pick.onChosen(HudModeSettings.load(activity, gameId));
        });
        builder.setPositiveButton("Done", (choiceDialog, which) -> {
            if (!HudModeSettings.saveItems(activity, gameId, selected)) {
                Popups.warning(activity, "Could not save custom HUD items.",
                        "save-hud-items");
                return;
            }
            if (pick != null) pick.onChosen(HudModeSettings.load(activity, gameId));
        });
        AlertDialog dialog = builder.show();
        MenuFeel.open(dialog.getWindow() == null ? null : dialog.getWindow().getDecorView());
        if (dialog.getWindow() != null) {
            MenuFeel.watch(dialog.getWindow(), dialog.getWindow().getDecorView());
        }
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

    private static String readBattery(Context context) {
        BatteryManager manager = context.getSystemService(BatteryManager.class);
        if (manager != null) {
            int percent = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if (percent >= 0 && percent <= 100) return percent + "%";
        }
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

    private static DevicePower.Reading readBatteryMetrics(Context context,
            DevicePower.Meter meter) {
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level = -1;
        int voltage = -1;
        int status = -1;
        int plugged = 0;
        if (battery != null) {
            int rawLevel = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (rawLevel >= 0 && scale > 0) level = rawLevel * 100 / scale;
            voltage = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
            status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        }
        BatteryManager manager = context.getSystemService(BatteryManager.class);
        long current = manager == null ? 0L
                : manager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        long charge = manager == null ? -1L
                : manager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        boolean full = status == BatteryManager.BATTERY_STATUS_FULL;
        boolean charging = full || status == BatteryManager.BATTERY_STATUS_CHARGING || plugged != 0;
        return meter.update(current, voltage, charge, level, charging, full,
                SystemClock.elapsedRealtime());
    }

    private static String sysfsPower() {
        File battery = batterySupply();
        if (battery == null) return null;
        Long power = parseLong(readFirstLine(new File(battery, "power_now")));
        if (power != null && power != 0L) {
            return DevicePower.wattsLabel(Math.abs(power) / 1_000_000f);
        }
        Long current = parseLong(readFirstLine(new File(battery, "current_now")));
        Long voltage = parseLong(readFirstLine(new File(battery, "voltage_now")));
        if (current == null || voltage == null) return null;
        int voltageMv = (int) (Math.abs(voltage) > 100_000 ? Math.abs(voltage) / 1000L : Math.abs(voltage));
        return DevicePower.wattsLabel(DevicePower.watts(current.intValue(), voltageMv));
    }

    private static String sysfsTimeLeft() {
        File battery = batterySupply();
        if (battery == null) return null;
        String status = readFirstLine(new File(battery, "status"));
        if (status != null) {
            status = status.trim();
            if ("Charging".equalsIgnoreCase(status) || "Full".equalsIgnoreCase(status)) {
                return "Full".equalsIgnoreCase(status) ? "Full" : "Charging";
            }
        }
        Long energy = parseLong(readFirstLine(new File(battery, "energy_now")));
        Long power = parseLong(readFirstLine(new File(battery, "power_now")));
        if (energy != null && power != null) {
            return DevicePower.timeLeftLabel(DevicePower.minutesFromEnergy(Math.abs(energy), Math.abs(power)));
        }
        Long charge = parseLong(readFirstLine(new File(battery, "charge_now")));
        Long current = parseLong(readFirstLine(new File(battery, "current_now")));
        if (charge == null || current == null) return null;
        return DevicePower.timeLeftLabel(DevicePower.minutesLeft(Math.abs(charge), current.intValue()));
    }

    private static File batterySupply() {
        File[] entries = new File("/sys/class/power_supply").listFiles();
        if (entries == null) return null;
        for (File entry : entries) {
            String type = readFirstLine(new File(entry, "type"));
            if (type != null && type.trim().equalsIgnoreCase("Battery")) return entry;
        }
        return null;
    }

    private static Long parseLong(String raw) {
        if (raw == null) return null;
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException error) {
            return null;
        }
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
