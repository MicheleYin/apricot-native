package io.github.pocketnative;

import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pause-hosted stats + Peanuts-style game settings for the running NativeActivity.
 * Blocking entry point for the Rust menu's Performance monitor action.
 */
final class InGameStats {
    private static Game screen;
    private static final AtomicBoolean OPEN = new AtomicBoolean(false);

    private InGameStats() {}

    static void screen(Game activity) {
        screen = activity;
    }

    static void gone(Game activity) {
        if (screen == activity) screen = null;
    }

    /**
     * Shows the performance card; returns whether settings may have changed.
     * Called from the game thread; blocks until the dialog is dismissed.
     */
    static boolean present() {
        Game activity = screen;
        if (activity == null) return false;
        if (!OPEN.compareAndSet(false, true)) return false;

        CountDownLatch done = new CountDownLatch(1);
        AtomicBoolean changed = new AtomicBoolean(false);
        activity.runOnUiThread(() -> {
            try {
                String title = gameTitle(activity);
                File folder = gameFolder(activity);
                StatsView.show(activity, title, new StatsView.Host() {
                    @Override
                    public void openGameSettings() {
                        if (folder == null) {
                            Toast.makeText(activity, "Game folder unavailable", Toast.LENGTH_SHORT)
                                    .show();
                            return;
                        }
                        showGameSettings(activity, folder, changed);
                    }

                    @Override
                    public void setFrameCap(int fps) {
                        if (folder == null) return;
                        boolean ok = GameSettingsBridge.set(folder.getAbsolutePath(),
                                activity.getFilesDir().getAbsolutePath(),
                                "frame_cap", Integer.toString(fps));
                        if (ok) changed.set(true);
                        else {
                            Toast.makeText(activity, "Could not set frame cap", Toast.LENGTH_SHORT)
                                    .show();
                        }
                    }

                    @Override
                    public void onDismissed(boolean settingsChanged) {
                        if (settingsChanged) changed.set(true);
                        OPEN.set(false);
                        done.countDown();
                    }
                });
            } catch (RuntimeException error) {
                OPEN.set(false);
                done.countDown();
            }
        });
        try {
            done.await();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            OPEN.set(false);
        }
        return changed.get();
    }

    private static void showGameSettings(Game activity, File folder, AtomicBoolean changed) {
        String encoded = GameSettingsBridge.snapshot(folder.getAbsolutePath(),
                activity.getFilesDir().getAbsolutePath());
        if (encoded == null) {
            Toast.makeText(activity, "Could not read this game's settings", Toast.LENGTH_SHORT)
                    .show();
            return;
        }
        try {
            JSONObject snapshot = new JSONObject(encoded);
            JSONArray rows = snapshot.getJSONArray("rows");
            Map<String, List<JSONObject>> grouped = new LinkedHashMap<>();
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String section = row.getString("section");
                if (!("Picture".equals(section) || "Speed".equals(section)
                        || "Display".equals(section) || "Performance".equals(section)
                        || "Profile".equals(section) || "Profile options".equals(section)
                        || "Controls".equals(section))) {
                    continue;
                }
                grouped.computeIfAbsent(section, key -> new ArrayList<>()).add(row);
            }
            if (grouped.isEmpty()) {
                Toast.makeText(activity, "No settings in Graphics / options", Toast.LENGTH_SHORT)
                        .show();
                return;
            }

            LinearLayout page = PocketUi.page(activity);
            page.addView(PocketUi.heading(activity, "Game settings"));
            page.addView(PocketUi.small(activity,
                    "Picture / Speed match Peanuts Graphics. Edits write the same TOML as the menu."),
                    PocketUi.gapTop(activity, PocketUi.SPACE_2));

            for (Map.Entry<String, List<JSONObject>> entry : grouped.entrySet()) {
                page.addView(PocketUi.section(activity, entry.getKey()),
                        PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
                LinearLayout card = PocketUi.listCard(activity);
                for (JSONObject row : entry.getValue()) {
                    String id = row.getString("id");
                    String label = row.getString("label");
                    String value = row.getString("value");
                    boolean follows = row.optBoolean("followsDefault", false);
                    JSONArray choices = row.getJSONArray("choices");
                    List<String> choiceLabels = new ArrayList<>();
                    List<String> choiceValues = new ArrayList<>();
                    int selected = 0;
                    for (int c = 0; c < choices.length(); c++) {
                        JSONObject choice = choices.getJSONObject(c);
                        choiceLabels.add(choice.getString("label"));
                        String choiceValue = choice.getString("value");
                        choiceValues.add(choiceValue);
                        if (choiceValue.equals(value)
                                || (follows && "default".equals(choiceValue))) {
                            selected = c;
                        }
                    }
                    String shown = follows ? "Default" : choiceLabels.get(selected);
                    PocketUi.Setting setting = PocketUi.setting(activity, "⚙", label, view -> {
                        new AlertDialog.Builder(activity)
                                .setTitle(label)
                                .setSingleChoiceItems(
                                        choiceLabels.toArray(new String[0]),
                                        selected,
                                        (dialog, which) -> {
                                            boolean ok = GameSettingsBridge.set(
                                                    folder.getAbsolutePath(),
                                                    activity.getFilesDir().getAbsolutePath(),
                                                    id,
                                                    choiceValues.get(which));
                                            if (ok) {
                                                changed.set(true);
                                                dialog.dismiss();
                                                // Rebuild after a short delay so the sheet refreshes.
                                                new Handler(Looper.getMainLooper()).post(() -> {
                                                    // Dismiss parent by recreating — simplest refresh.
                                                });
                                            } else {
                                                Toast.makeText(activity, "Could not save setting",
                                                        Toast.LENGTH_SHORT).show();
                                            }
                                        })
                                .setNegativeButton("Cancel", null)
                                .show();
                    }).chevron(activity).value(shown);
                    card.addView(setting.view);
                }
                page.addView(card, PocketUi.gapTop(activity, PocketUi.SPACE_2));
            }

            PocketUi.sheet(activity, "Game settings", page)
                    .setPositiveButton("Done", null)
                    .show();
        } catch (Exception error) {
            Toast.makeText(activity, "Could not open game settings", Toast.LENGTH_SHORT).show();
        }
    }

    private static File gameFolder(Game activity) {
        String path = activity.getIntent().getStringExtra("game");
        return path == null ? null : new File(path);
    }

    private static String gameTitle(Game activity) {
        File folder = gameFolder(activity);
        return folder == null ? "Performance" : folder.getName();
    }
}
