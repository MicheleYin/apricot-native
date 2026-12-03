package com.micheleyin.apricotnative;

import android.app.AlertDialog;
import android.view.View;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Pause-hosted Settings sheet for the running game: PocketUi cards matching
 * the launcher, instead of the Rust GPU overlay. Blocks the game thread until
 * dismissed; returns an action for the host ({@code resume}, {@code quit}, …).
 */
final class PauseMenu {
    static final String ACTION_RESUME = "resume";
    static final String ACTION_QUIT = "quit";
    static final String ACTION_RESET = "reset";
    static final String ACTION_EDIT_CONTROLS = "edit_controls";
    static final String ACTION_CHANGED = "changed";

    private static Game screen;
    private static final AtomicBoolean OPEN = new AtomicBoolean(false);
    private static AlertDialog openDialog;
    private static AlertDialog rootDialog;

    private PauseMenu() {}

    static void screen(Game activity) {
        screen = activity;
    }

    static void gone(Game activity) {
        if (screen == activity) {
            screen = null;
            MenuFeel.release();
        }
    }

    static boolean isOpen() {
        return OPEN.get();
    }

    /** Cancel the pause sheet (Back / B). True when it was open. */
    static boolean cancelOpen() {
        AlertDialog dialog = openDialog != null ? openDialog : rootDialog;
        if (dialog == null || !OPEN.get()) return false;
        dialog.dismiss();
        return true;
    }

    /**
     * Shows the pause Settings sheet. Called from the game thread; blocks until
     * dismissed. Returns the host action to apply.
     */
    static String present() {
        Game activity = screen;
        if (activity == null) return ACTION_RESUME;
        if (!OPEN.compareAndSet(false, true)) return ACTION_RESUME;

        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<String> action = new AtomicReference<>(ACTION_RESUME);
        AtomicBoolean changed = new AtomicBoolean(false);
        activity.runOnUiThread(() -> {
            try {
                show(activity, changed, action, done);
            } catch (RuntimeException error) {
                OPEN.set(false);
                openDialog = null;
                rootDialog = null;
                action.set(ACTION_RESUME);
                done.countDown();
            }
        });
        try {
            done.await();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            OPEN.set(false);
            openDialog = null;
            rootDialog = null;
        }
        String result = action.get();
        if (changed.get() && ACTION_RESUME.equals(result)) {
            return ACTION_CHANGED;
        }
        return result;
    }

    private static void show(Game activity, AtomicBoolean changed,
            AtomicReference<String> action, CountDownLatch done) {
        File folder = gameFolder(activity);
        String title = folder == null ? "Settings" : folder.getName();
        boolean secondAvailable = DisplayScreens.available(activity);
        boolean dualActive = SecondScreen.isShowing();
        LinearLayout page = PocketUi.page(activity);
        // Dialog title is already "Settings"; keep only the paused subtitle here.
        page.addView(PocketUi.small(activity, PocketUi.joined("Paused", title)));

        Runnable requestRestart = () -> confirmDanger(activity,
                Copy.get("pause.restart_apply.title"),
                Copy.get("pause.restart_apply.body"), "Restart",
                () -> finish(ACTION_RESET, action, done));

        page.addView(PocketUi.section(activity, "Game"),
                PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
        LinearLayout actions = PocketUi.listCard(activity);
        actions.addView(actionRow(activity, "update", "Restart",
                Copy.get("pause.restart"), view -> {
                    MenuFeel.select(view);
                    confirmDanger(activity, "Restart?",
                            "Unsaved progress is lost.", "Restart",
                            () -> finish(ACTION_RESET, action, done));
                }).view);
        actions.addView(actionRow(activity, "close", "Quit",
                Copy.get("pause.quit"), view -> {
                    MenuFeel.select(view);
                    confirmDanger(activity, "Quit?",
                            "Unsaved progress is lost.", "Quit",
                            () -> finish(ACTION_QUIT, action, done));
                }).view);
        actions.addView(actionRow(activity, "controller", "Edit touch controls",
                Copy.get("pause.edit_controls"), view -> {
                    MenuFeel.select(view);
                    finish(ACTION_EDIT_CONTROLS, action, done);
                }).view);
        page.addView(actions, PocketUi.gapTop(activity, PocketUi.SPACE_2));

        if (folder != null) {
            addSettingSections(activity, page, folder, changed, requestRestart, action, done,
                    secondAvailable, dualActive);
        }

        AlertDialog dialog = PocketUi.sheet(activity, "Settings", page)
                .setPositiveButton("Resume", (ignored, which) -> {
                    action.set(changed.get() ? ACTION_CHANGED : ACTION_RESUME);
                })
                .setOnDismissListener(ignored -> {
                    openDialog = null;
                    rootDialog = null;
                    OPEN.set(false);
                    MenuFeel.back(page);
                    done.countDown();
                })
                .create();
        openDialog = dialog;
        rootDialog = dialog;
        PocketUi.onShow(dialog, ignored -> {
            MenuFeel.open(page);
            MenuFeel.watch(dialog.getWindow(), page);
            View positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (positive != null) positive.requestFocus();
        });
        dialog.show();
    }

    private static void addSettingSections(Game activity, LinearLayout page, File folder,
            AtomicBoolean changed, Runnable requestRestart,
            AtomicReference<String> action, CountDownLatch done,
            boolean secondAvailable, boolean dualActive) {
        String encoded = GameSettingsBridge.snapshot(folder.getAbsolutePath(),
                activity.getFilesDir().getAbsolutePath(), GpuDriver.selectedId(activity));
        if (encoded == null) {
            page.addView(PocketUi.small(activity, "Could not read settings for this game."),
                    PocketUi.gapTop(activity, PocketUi.SPACE_2));
            return;
        }
        try {
            JSONObject snapshot = new JSONObject(encoded);
            JSONArray rows = snapshot.getJSONArray("rows");
            adaptPictureRows(rows, secondAvailable, dualActive);
            Map<String, List<JSONObject>> grouped = new LinkedHashMap<>();
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                if (row.optBoolean("hide", false)) continue;
                String section = row.getString("section");
                if (!("Picture".equals(section) || "Speed".equals(section)
                        || "Profile options".equals(section)
                        || "Controls".equals(section))) {
                    continue;
                }
                String id = row.getString("id");
                // Button remaps stay on Advanced / Buttons; keep the pause sheet light.
                if (id.startsWith("button:")) continue;
                grouped.computeIfAbsent(section, key -> new ArrayList<>()).add(row);
            }
            page.addView(PocketUi.section(activity, "Settings"),
                    PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
            LinearLayout categories = PocketUi.listCard(activity);
            for (Map.Entry<String, List<JSONObject>> entry : grouped.entrySet()) {
                String section = entry.getKey();
                String title = categoryTitle(section);
                categories.addView(actionRow(activity, categoryIcon(section), title,
                        categorySummary(section), view -> {
                            MenuFeel.select(view);
                            showSettingsCategory(activity, folder, title, entry.getValue(),
                                    changed, requestRestart, action, done);
                        }).view);
            }
            categories.addView(actionRow(activity, "settings", "Advanced…",
                    Copy.get("pause.advanced"), view -> {
                        MenuFeel.select(view);
                        showAdvanced(activity, folder, changed, requestRestart);
                    }).view);
            page.addView(categories, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        } catch (Exception error) {
            page.addView(PocketUi.small(activity, "Could not build the settings list."),
                    PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }
    }

    private static String categoryTitle(String section) {
        if ("Picture".equals(section)) return "Graphics";
        if ("Profile options".equals(section)) return "Game options";
        return section;
    }

    private static String categoryIcon(String section) {
        if ("Picture".equals(section)) return "display";
        if ("Speed".equals(section)) return "gauge";
        if ("Controls".equals(section)) return "controller";
        return "game";
    }

    private static String categorySummary(String section) {
        if ("Picture".equals(section)) return "Display and rendering";
        if ("Speed".equals(section)) return "Performance settings";
        if ("Profile options".equals(section)) return "Per-game options";
        if ("Controls".equals(section)) return "Controller and touch";
        return "";
    }

    private static void showSettingsCategory(Game activity, File folder, String title,
            List<JSONObject> rows, AtomicBoolean changed, Runnable requestRestart,
            AtomicReference<String> action, CountDownLatch done) {
        AlertDialog parent = openDialog;
        LinearLayout page = PocketUi.page(activity);
        LinearLayout card = PocketUi.listCard(activity);
        try {
            for (JSONObject row : rows) {
                card.addView(settingRow(activity, folder, row, changed, requestRestart,
                        action, done).view);
            }
        } catch (Exception error) {
            Popups.warning(activity, "Could not build " + title + " settings", "open-game-settings");
            return;
        }
        page.addView(card);
        AlertDialog sheet = PocketUi.sheet(activity, title, page)
                .setPositiveButton("Done", null)
                .create();
        sheet.setOnDismissListener(ignored -> {
            if (openDialog == sheet) openDialog = parent;
            MenuFeel.back(page);
        });
        openDialog = sheet;
        PocketUi.onShow(sheet, ignored -> {
            MenuFeel.open(page);
            MenuFeel.watch(sheet.getWindow(), page);
        });
        sheet.show();
    }

    /**
     * Azahar-shaped Picture rows: Secondary / Stretch panels when a companion
     * exists; full Screen layout always (noted when secondary is live). Dual
     * aspect collapses to keep-shape vs stretch-to-fill — other ratios idle.
     */
    private static void adaptPictureRows(JSONArray rows, boolean secondAvailable,
            boolean dualActive) throws Exception {
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String id = row.getString("id");
            if ("global:screens".equals(id)) {
                row.put("hide", !secondAvailable);
                continue;
            }
            if ("global:stretched".equals(id)) {
                // Show whenever a companion can be used (pre-set before enabling).
                row.put("hide", !secondAvailable);
                continue;
            }
            if ("layout".equals(id) && dualActive) {
                String label = row.optString("label", "Screen layout");
                if (!label.contains("when Off")) {
                    row.put("label", "Screen layout (when Off)");
                }
                continue;
            }
            if ("global:aspect".equals(id) && dualActive) {
                // Dual path only honours letterbox vs Aspect Stretch (and Stretch panels).
                String current = row.optString("value", "Original");
                boolean stretch = "Stretch".equals(current);
                row.put("value", stretch ? "Stretch" : "Original");
                row.put("label", "Aspect ratio (dual)");
                JSONArray choices = new JSONArray();
                choices.put(choiceJson("Keep shape", "Original"));
                choices.put(choiceJson("Stretch to fill", "Stretch"));
                row.put("choices", choices);
            }
        }
    }

    private static JSONObject choiceJson(String label, String value) throws Exception {
        JSONObject choice = new JSONObject();
        choice.put("label", label);
        choice.put("value", value);
        return choice;
    }

    private static void showAdvanced(Game activity, File folder, AtomicBoolean changed,
            Runnable requestRestart) {
        String encoded = GameSettingsBridge.snapshot(folder.getAbsolutePath(),
                activity.getFilesDir().getAbsolutePath(), GpuDriver.selectedId(activity));
        if (encoded == null) {
            Popups.warning(activity, "Could not read advanced settings", "read-advanced");
            return;
        }
        try {
            JSONObject snapshot = new JSONObject(encoded);
            JSONArray rows = snapshot.getJSONArray("rows");
            LinearLayout page = PocketUi.page(activity);
            // Dialog title is already "Advanced".
            page.addView(PocketUi.small(activity, Copy.get("pause.advanced.intro")));
            Map<String, List<JSONObject>> grouped = new LinkedHashMap<>();
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String section = row.getString("section");
                if (!("Advanced".equals(section) || "Profile".equals(section)
                        || "Controls".equals(section))) {
                    continue;
                }
                if ("Controls".equals(section) && !row.getString("id").startsWith("button:")) {
                    continue;
                }
                grouped.computeIfAbsent(section, key -> new ArrayList<>()).add(row);
            }
            for (Map.Entry<String, List<JSONObject>> entry : grouped.entrySet()) {
                page.addView(PocketUi.section(activity, entry.getKey()),
                        PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
                LinearLayout sectionCard = PocketUi.listCard(activity);
                for (JSONObject row : entry.getValue()) {
                    sectionCard.addView(
                            settingRow(activity, folder, row, changed, requestRestart,
                                    null, null).view);
                }
                page.addView(sectionCard, PocketUi.gapTop(activity, PocketUi.SPACE_2));
            }
            page.addView(PocketUi.button(activity, "Reset advanced settings only",
                    PocketUi.Kind.DANGER, view -> {
                        MenuFeel.select(view);
                        boolean ok = GameSettingsBridge.set(folder.getAbsolutePath(),
                                activity.getFilesDir().getAbsolutePath(),
                                "advanced-reset", "default");
                        if (ok) {
                            changed.set(true);
                            Popups.success(activity, "Advanced settings reset", "reset-advanced-ok");
                            if (requestRestart != null) requestRestart.run();
                        } else {
                            Popups.warning(activity, "Could not reset advanced settings", "reset-advanced-fail");
                        }
                    }), PocketUi.gapTop(activity, PocketUi.SPACE_4));
            AlertDialog parent = openDialog;
            AlertDialog sheet = PocketUi.sheet(activity, "Advanced", page)
                    .setPositiveButton("Done", null)
                    .create();
            sheet.setOnDismissListener(ignored -> {
                if (openDialog == sheet) openDialog = parent;
                MenuFeel.back(page);
            });
            openDialog = sheet;
            PocketUi.onShow(sheet, ignored -> {
                MenuFeel.open(page);
                MenuFeel.watch(sheet.getWindow(), page);
            });
            sheet.show();
        } catch (Exception error) {
            Popups.warning(activity, "Could not open advanced settings", "open-advanced");
        }
    }

    private static PocketUi.Setting settingRow(Game activity, File folder, JSONObject row,
            AtomicBoolean changed, Runnable requestRestart,
            AtomicReference<String> action, CountDownLatch done) throws Exception {
        String id = row.getString("id");
        String label = row.getString("label");
        String value = row.getString("value");
        boolean follows = row.optBoolean("followsDefault", false);
        boolean needsRestart = row.optBoolean("requiresRestart", false);
        JSONArray choices = row.getJSONArray("choices");
        List<String> choiceLabels = new ArrayList<>();
        List<String> choiceValues = new ArrayList<>();
        int selectedIndex = 0;
        for (int c = 0; c < choices.length(); c++) {
            JSONObject choice = choices.getJSONObject(c);
            choiceLabels.add(choice.getString("label"));
            String choiceValue = choice.getString("value");
            choiceValues.add(choiceValue);
            if (choiceValue.equals(value) || (follows && "default".equals(choiceValue))) {
                selectedIndex = c;
            }
        }
        final int[] selected = { selectedIndex };
        String shown = displayValue(follows, choiceLabels, choiceValues, selected[0], false);
        String help = row.optString("help", "").trim();
        String icon = iconFor(id, row.getString("section"));
        PocketUi.Setting[] hold = new PocketUi.Setting[1];
        hold[0] = PocketUi.setting(activity, icon, label, view -> {
            MenuFeel.select(view);
            AlertDialog parent = openDialog;
            AlertDialog picker = PocketUi.choose(activity, label, help.isEmpty() ? null : help,
                    choiceLabels.toArray(new String[0]), selected[0],
                    which -> {
                        boolean ok = GameSettingsBridge.set(
                                folder.getAbsolutePath(),
                                activity.getFilesDir().getAbsolutePath(),
                                id,
                                choiceValues.get(which));
                        if (ok) {
                            if ("global:screens".equals(id)) {
                                applyScreensLive(activity, choiceValues.get(which));
                            }
                            changed.set(true);
                            selected[0] = which;
                            MenuFeel.select(view);
                            hold[0].value(displayValue(false, choiceLabels, choiceValues, which,
                                    needsRestart));
                            if (needsRestart && requestRestart != null) {
                                requestRestart.run();
                            } else if ("global:screens".equals(id) && action != null && done != null) {
                                String mode = choiceValues.get(which);
                                String toast = "off".equals(mode) || "both".equals(mode)
                                        ? "Secondary off — both screens on main"
                                        : "top".equals(mode)
                                                ? "Top screen on the secondary display"
                                                : "Bottom screen on the secondary display";
                                Popups.info(activity, toast, null);
                                // Close so layout::shown reloads with/without second_window.
                                finish(ACTION_CHANGED, action, done);
                            }
                        } else {
                            Popups.warning(activity, "Could not save setting", "save-setting");
                        }
                    });
            trackChildDialog(picker, parent);
        }).chevron(activity).value(shown);
        neutralizeIcon(activity, hold[0]);
        if (!help.isEmpty()) {
            hold[0].view.setContentDescription(label + ". " + help + " Current: " + shown);
        }
        return hold[0];
    }

    /** Match Azahar secondary: Off dismisses companion; Bottom/Top show it. */
    private static void applyScreensLive(Game activity, String value) {
        if ("off".equals(value) || "both".equals(value)) {
            SecondScreen.hide();
        } else if (DisplayScreens.available(activity)) {
            SecondScreen.show(activity);
        }
    }

    private static String displayValue(boolean follows, List<String> choiceLabels,
            List<String> choiceValues, int selected, boolean pendingRestart) {
        String base;
        if (follows && selected >= 0 && selected < choiceValues.size()
                && "default".equals(choiceValues.get(selected))) {
            base = "Default · " + (selected + 1 < choiceLabels.size()
                    ? choiceLabels.get(selected + 1) : choiceLabels.get(selected));
        } else if (selected >= 0 && selected < choiceLabels.size()) {
            base = choiceLabels.get(selected);
        } else {
            base = "";
        }
        return pendingRestart ? PocketUi.joined(base, "Restart to apply") : base;
    }

    private static PocketUi.Setting actionRow(Game activity, String icon, String title,
            String description, View.OnClickListener listener) {
        PocketUi.Setting row = PocketUi.setting(activity, icon, title, listener)
                .chevron(activity);
        neutralizeIcon(activity, row);
        row.view.setContentDescription(title + ". " + description);
        return row;
    }

    private static void neutralizeIcon(Game activity, PocketUi.Setting row) {
        android.graphics.drawable.Drawable foreground = row.tile.getForeground();
        if (foreground == null) return;
        foreground = foreground.mutate();
        foreground.setTint(PocketUi.textColor(activity));
        row.tile.setForeground(foreground);
    }

    private static void trackChildDialog(AlertDialog dialog, AlertDialog parent) {
        dialog.setOnDismissListener(ignored -> {
            if (openDialog == dialog) openDialog = parent;
        });
        openDialog = dialog;
    }

    private static String iconFor(String id, String section) {
        if (id.contains("gpu") || id.contains("layout") || id.contains("aspect")
                || id.contains("resolution") || id.contains("smooth")
                || id.contains("screens") || id.contains("stretched")
                || "Picture".equals(section)) {
            return id.contains("gpu") ? "gauge" : "display";
        }
        if (id.contains("frame") || id.contains("power") || "Speed".equals(section)) {
            return "gauge";
        }
        if (id.contains("stick") || id.contains("button") || id.contains("cursor")
                || id.contains("touch") || "Controls".equals(section)) {
            return "controller";
        }
        if ("Advanced".equals(section)) return "settings";
        return "settings";
    }

    private static void confirmDanger(Game activity, String title, String message, String yes,
            Runnable action) {
        AlertDialog parent = openDialog;
        AlertDialog dialog = PocketUi.confirmDanger(activity, title, message, yes, () -> {
            MenuFeel.select(activity.getWindow().getDecorView());
            action.run();
        });
        trackChildDialog(dialog, parent);
    }

    private static void finish(String result, AtomicReference<String> action, CountDownLatch done) {
        action.set(result);
        while (openDialog != null && openDialog != rootDialog) {
            AlertDialog child = openDialog;
            child.dismiss();
            if (openDialog == child) openDialog = rootDialog;
        }
        if (rootDialog != null) {
            rootDialog.dismiss();
        } else {
            OPEN.set(false);
            done.countDown();
        }
    }

    private static File gameFolder(Game activity) {
        String path = activity.getIntent().getStringExtra("game");
        return path == null ? null : new File(path);
    }
}
