package com.micheleyin.apricotnative;

import android.app.AlertDialog;
import android.view.View;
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

    private PauseMenu() {}

    static void screen(Game activity) {
        screen = activity;
    }

    static void gone(Game activity) {
        if (screen == activity) screen = null;
    }

    static boolean isOpen() {
        return OPEN.get();
    }

    /** Cancel the pause sheet (Back / B). True when it was open. */
    static boolean cancelOpen() {
        AlertDialog dialog = openDialog;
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
        page.addView(PocketUi.small(activity, pictureHint(secondAvailable, dualActive)),
                PocketUi.gapTop(activity, PocketUi.SPACE_2));

        Runnable requestRestart = () -> confirmDanger(activity,
                Copy.get("pause.restart_apply.title"),
                Copy.get("pause.restart_apply.body"), "Restart",
                () -> finish(ACTION_RESET, action, done));

        if (folder != null) {
            addSettingSections(activity, page, folder, changed, requestRestart, action, done,
                    secondAvailable, dualActive);
        }

        page.addView(PocketUi.section(activity, "Game"),
                PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
        LinearLayout actions = PocketUi.listCard(activity);
        actions.addView(actionRow(activity, "play", "Resume",
                Copy.get("pause.resume"), view -> {
                    MenuFeel.select(view);
                    finish(ACTION_RESUME, action, done);
                }).view);
        actions.addView(actionRow(activity, "controller", "Edit touch controls",
                Copy.get("pause.edit_controls"), view -> {
                    MenuFeel.select(view);
                    finish(ACTION_EDIT_CONTROLS, action, done);
                }).view);
        if (folder != null) {
            actions.addView(actionRow(activity, "settings", "Advanced…",
                    Copy.get("pause.advanced"), view -> {
                        MenuFeel.select(view);
                        showAdvanced(activity, folder, changed, requestRestart);
                    }).view);
        }
        actions.addView(actionRow(activity, "refresh", "Restart",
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
        page.addView(actions, PocketUi.gapTop(activity, PocketUi.SPACE_2));

        AlertDialog dialog = PocketUi.sheet(activity, "Settings", page)
                .setPositiveButton("Resume", (ignored, which) -> {
                    action.set(changed.get() ? ACTION_CHANGED : ACTION_RESUME);
                })
                .setOnDismissListener(ignored -> {
                    openDialog = null;
                    OPEN.set(false);
                    MenuFeel.back(page);
                    done.countDown();
                })
                .create();
        openDialog = dialog;
        PocketUi.onShow(dialog, ignored -> {
            MenuFeel.open(page);
            View positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (positive != null) positive.requestFocus();
        });
        dialog.show();
    }

    private static String pictureHint(boolean secondAvailable, boolean dualActive) {
        if (dualActive) {
            return "Secondary on: Stretch panels letterboxes or fills each display. "
                    + "Aspect Stretch to fill also fills both. Screen layout applies after "
                    + "Secondary → Off (docked / both on main).";
        }
        if (secondAvailable) {
            return "Secondary Off: Screen layout and Aspect ratio shape this panel. "
                    + "Any unused second display stays black so Android does not mirror. "
                    + "Stretch panels is ready for when you enable the companion. "
                    + "Render resolution needs a restart.";
        }
        return "Aspect and Screen layout shape the picture; Stretch to fill fills the panel. "
                + "Smooth filtering softens scaled pixels; Render resolution needs a restart.";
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
            for (Map.Entry<String, List<JSONObject>> entry : grouped.entrySet()) {
                page.addView(PocketUi.section(activity, entry.getKey()),
                        PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
                LinearLayout card = PocketUi.listCard(activity);
                for (JSONObject row : entry.getValue()) {
                    card.addView(settingRow(activity, folder, row, changed, requestRestart,
                            action, done).view);
                }
                page.addView(card, PocketUi.gapTop(activity, PocketUi.SPACE_2));
            }
        } catch (Exception error) {
            page.addView(PocketUi.small(activity, "Could not build the settings list."),
                    PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }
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
            Toast.makeText(activity, "Could not read advanced settings", Toast.LENGTH_SHORT)
                    .show();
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
                            Toast.makeText(activity, "Advanced settings reset",
                                    Toast.LENGTH_SHORT).show();
                            if (requestRestart != null) requestRestart.run();
                        } else {
                            Toast.makeText(activity, "Could not reset advanced settings",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }), PocketUi.gapTop(activity, PocketUi.SPACE_4));
            AlertDialog sheet = PocketUi.sheet(activity, "Advanced", page)
                    .setPositiveButton("Done", null)
                    .create();
            PocketUi.onShow(sheet, ignored -> MenuFeel.open(page));
            sheet.show();
        } catch (Exception error) {
            Toast.makeText(activity, "Could not open advanced settings", Toast.LENGTH_SHORT)
                    .show();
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
            PocketUi.choose(activity, label, help.isEmpty() ? null : help,
                    choiceLabels.toArray(new String[0]), selected[0],
                    which -> {
                        boolean ok = GameSettingsBridge.set(
                                folder.getAbsolutePath(),
                                activity.getFilesDir().getAbsolutePath(),
                                id,
                                choiceValues.get(which));
                        if (ok) {
                            String screensApplied = null;
                            if ("global:screens".equals(id)) {
                                screensApplied = applyScreensLive(activity, choiceValues.get(which));
                            }
                            changed.set(true);
                            selected[0] = which;
                            MenuFeel.select(view);
                            hold[0].value(displayValue(false, choiceLabels, choiceValues, which,
                                    needsRestart));
                            if (needsRestart && requestRestart != null) {
                                requestRestart.run();
                            } else if ("global:screens".equals(id) && action != null && done != null) {
                                Toast.makeText(activity,
                                        screensToast(choiceValues.get(which), screensApplied),
                                        Toast.LENGTH_SHORT).show();
                                // Close so layout::shown reloads with/without second_window.
                                finish(ACTION_CHANGED, action, done);
                            }
                        } else {
                            Toast.makeText(activity, "Could not save setting",
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
        }).chevron(activity).value(shown);
        if (!help.isEmpty()) {
            hold[0].view.setContentDescription(label + ". " + help + " Current: " + shown);
        }
        return hold[0];
    }

    /**
     * Azahar secondary via {@link SecondScreen#applySecondary}: content on a
     * device companion when Bottom/Top and one exists; otherwise blank any
     * mirror sink (device or virtual/overlay) so Android cannot mirror main.
     *
     * @return {@code content}, {@code blank}, or {@code none}
     */
    private static String applyScreensLive(Game activity, String value) {
        boolean wantContent = !"off".equals(value) && !"both".equals(value);
        return SecondScreen.applySecondary(activity, wantContent);
    }

    /** Toast that matches what {@link #applyScreensLive} actually did. */
    private static String screensToast(String mode, String applied) {
        if ("off".equals(mode) || "both".equals(mode)) {
            return "blank".equals(applied)
                    ? "Secondary off — both on main; unused second display black"
                    : "Secondary off — both screens on main";
        }
        if ("content".equals(applied)) {
            return "top".equals(mode)
                    ? "Top screen on the secondary display"
                    : "Bottom screen on the secondary display";
        }
        if ("blank".equals(applied)) {
            return "No device companion — second display blank (not mirrored)";
        }
        return "No second display — both screens on main";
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
        row.view.setContentDescription(title + ". " + description);
        return row;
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
        PocketUi.confirmDanger(activity, title, message, yes, () -> {
            MenuFeel.select(activity.getWindow().getDecorView());
            action.run();
        });
    }

    private static void finish(String result, AtomicReference<String> action, CountDownLatch done) {
        action.set(result);
        AlertDialog dialog = openDialog;
        if (dialog != null) dialog.dismiss();
        else {
            OPEN.set(false);
            done.countDown();
        }
    }

    private static File gameFolder(Game activity) {
        String path = activity.getIntent().getStringExtra("game");
        return path == null ? null : new File(path);
    }
}
