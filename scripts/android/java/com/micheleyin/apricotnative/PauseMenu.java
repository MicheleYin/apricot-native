package com.micheleyin.apricotnative;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.SystemClock;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Pause-hosted game menu and Settings for the running game, instead of the Rust
 * GPU overlay. Blocks the game thread until dismissed and returns a host action.
 */
final class PauseMenu {
    static final String ACTION_RESUME = "resume";
    static final String ACTION_QUIT = "quit";
    static final String ACTION_RESET = "reset";
    static final String ACTION_EDIT_CONTROLS = "edit_controls";
    static final String ACTION_RESET_TOUCH_LAYOUT = "reset_touch_layout";
    static final String ACTION_CHANGED = "changed";

    private static Game screen;
    private static final AtomicBoolean OPEN = new AtomicBoolean(false);
    private static AlertDialog openDialog;
    private static AlertDialog rootDialog;
    private static Amiibo3dsDb amiiboDatabase;
    private static TextView amiiboStatusValue;
    private static View amiiboRemoveRow;
    private static int controllerDirection;
    private static long lastControllerStep;

    private static final class AmiiboChoiceRow {
        final PocketUi.Setting setting;
        Amiibo3dsDb.Amiibo amiibo;

        AmiiboChoiceRow(PocketUi.Setting setting) {
            this.setting = setting;
        }
    }

    private PauseMenu() {}

    static void screen(Game activity) {
        screen = activity;
    }

    static void gone(Game activity) {
        if (screen == activity) {
            screen = null;
            amiiboStatusValue = null;
            amiiboRemoveRow = null;
            MenuFeel.release();
        }
    }

    static void amiiboStateChanged(Game activity) {
        if (screen != activity || amiiboStatusValue == null) return;
        String label = activity.activeAmiiboLabel();
        amiiboStatusValue.setText(label == null ? "None loaded" : label);
        if (amiiboRemoveRow != null) {
            amiiboRemoveRow.setVisibility(label == null ? View.GONE : View.VISIBLE);
        }
    }

    static boolean isOpen() {
        return OPEN.get();
    }

    /** Cancel the pause menu (Back / B). True when it was open. */
    static boolean cancelOpen() {
        AlertDialog dialog = openDialog != null ? openDialog : rootDialog;
        if (dialog == null || !OPEN.get()) return false;
        dialog.dismiss();
        return true;
    }

    /**
     * Shows the pause menu. Called from the game thread; blocks until dismissed
     * and returns the host action to apply.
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
        String title = activity.getIntent().getStringExtra("name");
        if (title == null || title.trim().isEmpty()) {
            title = folder == null ? "Game" : folder.getName();
        }
        boolean secondAvailable = DisplayScreens.available(activity);
        boolean dualActive = SecondScreen.isShowing();
        Runnable requestRestart = () -> confirmDanger(activity,
                Copy.get("pause.restart_apply.title"),
                Copy.get("pause.restart_apply.body"), "Restart",
                () -> finish(ACTION_RESET, action, done));

        FrameLayout overlay = new FrameLayout(activity);
        View scrim = new View(activity);
        scrim.setBackgroundColor(0x99000000);
        overlay.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int widthDp = activity.getResources().getConfiguration().screenWidthDp;
        if (widthDp <= 0) {
            widthDp = Math.round(activity.getResources().getDisplayMetrics().widthPixels
                    / activity.getResources().getDisplayMetrics().density);
        }
        int panelWidth = PocketUi.dp(activity, Math.max(1,
                Math.min(420, Math.round(widthDp * (widthDp < 600 ? 0.88f : 0.48f)))));
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(PocketUi.background(activity));
        panel.setElevation(PocketUi.dp(activity, 16));
        panel.setClickable(true);
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                panelWidth, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START);
        overlay.addView(panel, panelParams);

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(PocketUi.dp(activity, PocketUi.SPACE_5),
                PocketUi.dp(activity, PocketUi.SPACE_4),
                PocketUi.dp(activity, PocketUi.SPACE_5),
                PocketUi.dp(activity, PocketUi.SPACE_4));
        FrameLayout coverFrame = new FrameLayout(activity);
        int coverSize = PocketUi.dp(activity, 56);
        coverFrame.setBackgroundColor(PocketUi.tonalSurfaceColor(activity));
        TextView coverLabel = PocketUi.text(activity, "3DS", 13,
                PocketUi.textColor(activity), 800);
        coverLabel.setGravity(Gravity.CENTER);
        coverFrame.addView(coverLabel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ImageView cover = new ImageView(activity);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverFrame.addView(cover, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        header.addView(coverFrame, new LinearLayout.LayoutParams(coverSize, coverSize));

        LinearLayout gameInfo = PocketUi.column(activity);
        gameInfo.setPadding(PocketUi.dp(activity, 12), 0, 0, 0);
        TextView gameName = PocketUi.text(activity, title, 17,
                PocketUi.textColor(activity), 700);
        gameName.setMaxLines(2);
        gameInfo.addView(gameName);
        gameInfo.addView(PocketUi.small(activity, "Paused"));
        header.addView(gameInfo, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        panel.addView(header);

        View divider = new View(activity);
        divider.setBackgroundColor(PocketUi.outlineColor(activity));
        panel.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, PocketUi.dp(activity, 1))));

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(false);
        scroll.setFocusable(false);
        LinearLayout menuRows = PocketUi.column(activity);
        menuRows.setPadding(PocketUi.dp(activity, 10),
                PocketUi.dp(activity, PocketUi.SPACE_2),
                PocketUi.dp(activity, 10),
                PocketUi.dp(activity, PocketUi.SPACE_2));
        scroll.addView(menuRows);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        View resumeRow = menuRow(activity, "play", "Back to the game", false, view -> {
            MenuFeel.select(view);
            finish(changed.get() ? ACTION_CHANGED : ACTION_RESUME, action, done);
        }).view;
        menuRows.addView(resumeRow);
        String note = playSnapshot(activity).optString("note", "");
        if (!note.isEmpty()) {
            menuRows.addView(PocketUi.small(activity, note),
                    PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }
        menuRows.addView(menuRow(activity, "game", "Amiibo", true, view -> {
            MenuFeel.select(view);
            showAmiiboOptions(activity, folder, changed, requestRestart, action, done,
                    secondAvailable, dualActive);
        }).view);
        if (folder != null) {
            menuRows.addView(menuRow(activity, "build", "Mods", true, view -> {
                MenuFeel.select(view);
                showPauseMods(activity, folder, requestRestart);
            }).view);
            menuRows.addView(menuRow(activity, "game", "Cheats", true, view -> {
                MenuFeel.select(view);
                showPauseCheats(activity, folder, requestRestart);
            }).view);
            menuRows.addView(menuRow(activity, "game", "Multiplayer", true, view -> {
                MenuFeel.select(view);
                showPauseMultiplayer(activity, folder, changed, action, done);
            }).view);
            if (playFlag(activity, "saveStates")) {
                menuRows.addView(menuRow(activity, "saves", "Save state", true, view -> {
                    MenuFeel.select(view);
                    showPauseStates(activity, action, done);
                }).view);
            }
        }
        if (folder != null) {
            menuRows.addView(menuRow(activity, "settings", "Game settings", true, view -> {
                MenuFeel.select(view);
                showSettingsSections(activity, folder, changed, requestRestart, action,
                        done, secondAvailable, dualActive);
            }).view);
        }
        String touchEditorTitle = folder == null
                ? "Edit touch controls" : "Edit touch controls for this game";
        menuRows.addView(menuRow(activity, "controller", touchEditorTitle, false, view -> {
            MenuFeel.select(view);
            finish(ACTION_EDIT_CONTROLS, action, done);
        }).view);
        menuRows.addView(menuRow(activity, "update", "Restart game", false, view -> {
            MenuFeel.select(view);
            confirmDanger(activity, "Restart?",
                    "Unsaved progress is lost.", "Restart",
                    () -> finish(ACTION_RESET, action, done));
        }).view);

        LinearLayout stopArea = PocketUi.column(activity);
        stopArea.setPadding(PocketUi.dp(activity, 10),
                PocketUi.dp(activity, PocketUi.SPACE_2),
                PocketUi.dp(activity, 10),
                PocketUi.dp(activity, PocketUi.SPACE_2));
        showStopRow(activity, stopArea, action, done);
        panel.addView(stopArea);

        AlertDialog dialog = PocketUi.dialog(activity).setView(overlay).create();
        scrim.setOnClickListener(view -> dialog.dismiss());
        overlay.setOnClickListener(view -> dialog.dismiss());
        panel.setOnClickListener(view -> {});
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(ignored -> {
            openDialog = null;
            rootDialog = null;
            OPEN.set(false);
            controllerDirection = 0;
            lastControllerStep = 0;
            MenuFeel.back(panel);
            done.countDown();
        });
        openDialog = dialog;
        rootDialog = dialog;
        dialog.setOnShowListener(ignored -> {
            controllerDirection = 0;
            lastControllerStep = 0;
            Window window = dialog.getWindow();
            if (window != null) {
                panel.setTranslationX(-panelWidth);
                panel.animate().translationX(0).setDuration(180).start();
            }
            configureDialogWindow(dialog, panel, resumeRow, true);
            MenuFeel.open(panel);
        });
        dialog.show();
        if (folder != null) {
            new Thread(() -> {
                android.graphics.Bitmap bitmap = GameShortcuts.cover(folder);
                if (bitmap != null) {
                    activity.runOnUiThread(() -> {
                        coverLabel.setVisibility(View.GONE);
                        cover.setImageBitmap(bitmap);
                    });
                }
            }, "apricot-pause-cover").start();
        }
    }

    private static void showPauseMods(Game activity, File folder, Runnable requestRestart) {
        LinearLayout page = PocketUi.page(activity);
        page.addView(PocketUi.small(activity,
                "A mod change applies after Restart. Code mods also need a rebuild from the Game page."));
        List<ContentFiles.Mod> mods = ContentFiles.mods(folder);
        if (mods.isEmpty()) {
            page.addView(PocketUi.small(activity, "No mods yet. Import them from the Game page."),
                    PocketUi.gapTop(activity, PocketUi.SPACE_2));
        } else {
            LinearLayout list = PocketUi.listCard(activity);
            for (ContentFiles.Mod mod : mods) {
                list.addView(menuRow(activity, "build", mod.name, true, view -> {
                    MenuFeel.select(view);
                    AlertDialog parent = openDialog;
                    AlertDialog picker = PocketUi.choose(activity, mod.name,
                            new String[] {"Off", "On"}, mod.on ? 1 : 0, which -> {
                                boolean on = which == 1;
                                if (on == mod.on) return;
                                try {
                                    ContentFiles.setModOn(mod, on);
                                    if (requestRestart != null) requestRestart.run();
                                    Popups.warning(activity, mod.name + (on ? " on" : " off")
                                            + ". Restart to apply.", "mod-restart");
                                    refreshPauseChild(() -> showPauseMods(activity, folder, requestRestart));
                                } catch (IOException error) {
                                    Popups.warning(activity, "Could not switch " + mod.name, "mod-switch");
                                }
                            });
                    trackChildDialog(picker, parent);
                }).value(mod.on ? "On" : "Off").view);
            }
            page.addView(list, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }
        showPauseSheet(activity, "Mods", page);
    }

    private static void showPauseCheats(Game activity, File folder, Runnable requestRestart) {
        LinearLayout page = PocketUi.page(activity);
        page.addView(PocketUi.small(activity,
                "Memory cheats apply now. A code cheat needs Restart, and a rebuild if this pack was built without it."));
        try {
            List<ContentFiles.Cheat> cheats = ContentFiles.cheats(folder);
            if (cheats.isEmpty()) {
                page.addView(PocketUi.small(activity, "No cheats yet. Import them from the Game page."),
                        PocketUi.gapTop(activity, PocketUi.SPACE_2));
            } else {
                LinearLayout list = PocketUi.listCard(activity);
                for (int i = 0; i < cheats.size(); i++) {
                    final int index = i;
                    ContentFiles.Cheat cheat = cheats.get(i);
                    list.addView(menuRow(activity, "game", cheat.name, true, view -> {
                        MenuFeel.select(view);
                        AlertDialog parent = openDialog;
                        AlertDialog picker = PocketUi.choose(activity, cheat.name,
                                new String[] {"Off", "On"}, cheat.on ? 1 : 0, which -> {
                                    boolean on = which == 1;
                                    if (on == cheat.on) return;
                                    try {
                                        ContentFiles.setCheatOn(folder, index, on);
                                        activity.reloadCheats();
                                        if (ContentFiles.writesCode(cheat) && requestRestart != null) {
                                            requestRestart.run();
                                        }
                                        refreshPauseChild(() -> showPauseCheats(activity, folder, requestRestart));
                                    } catch (IOException error) {
                                        Popups.warning(activity, "Could not switch " + cheat.name, "cheat-switch");
                                    }
                                });
                        trackChildDialog(picker, parent);
                    }).value(cheat.on ? "On" : "Off").view);
                }
                page.addView(list, PocketUi.gapTop(activity, PocketUi.SPACE_2));
            }
        } catch (IOException error) {
            page.addView(PocketUi.small(activity, "Could not read cheats."),
                    PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }
        showPauseSheet(activity, "Cheats", page);
    }

    private static JSONObject playSnapshot(Game activity) {
        try {
            return new JSONObject(activity.playSnapshot());
        } catch (Exception error) {
            return new JSONObject();
        }
    }

    private static boolean playFlag(Game activity, String key) {
        return playSnapshot(activity).optBoolean(key, false);
    }

    private static void showPauseStates(Game activity, AtomicReference<String> action, CountDownLatch done) {
        JSONObject play = playSnapshot(activity);
        LinearLayout page = PocketUi.page(activity);
        page.addView(PocketUi.small(activity,
                "Same game and this app version. Wireless play or a keyboard blocks a state. Loading does not roll back the in-game save."));
        String note = play.optString("note", "");
        if (!note.isEmpty()) {
            page.addView(PocketUi.small(activity, note), PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }
        JSONArray slots = play.optJSONArray("slots");
        LinearLayout list = PocketUi.listCard(activity);
        for (int slot = 1; slot <= 3; slot++) {
            final int chosen = slot;
            boolean saved = slots != null && slots.optBoolean(slot - 1, false);
            list.addView(menuRow(activity, "saves", "Save slot " + slot, false, view -> {
                MenuFeel.select(view);
                finish("save:" + chosen, action, done);
            }).view);
            list.addView(menuRow(activity, "history", "Load slot " + slot, false, view -> {
                MenuFeel.select(view);
                if (!saved) {
                    Popups.warning(activity, "Slot " + chosen + " is empty", "state-empty");
                    return;
                }
                finish("load:" + chosen, action, done);
            }).value(saved ? "Saved" : "Empty").view);
        }
        page.addView(list, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        showPauseSheet(activity, "Save state", page);
    }

    private static void showPauseMultiplayer(Game activity, File folder, AtomicBoolean changed,
            AtomicReference<String> action, CountDownLatch done) {
        JSONObject play = playSnapshot(activity);
        LinearLayout page = PocketUi.page(activity);
        page.addView(PocketUi.small(activity,
                "Nearby play works with Apricot Native and Pocket Native 0.7.5 on the same processor. Azahar rooms are experimental."));
        String note = play.optString("note", "");
        if (!note.isEmpty()) page.addView(PocketUi.small(activity, note));
        page.addView(PocketUi.small(activity, play.optString("status", "Off")),
                PocketUi.gapTop(activity, PocketUi.SPACE_2));
        int localPort = play.optInt("localPort", 0);
        page.addView(PocketUi.section(activity, "This console"),
                PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
        page.addView(PocketUi.small(activity, "Address: " + activity.localWirelessAddresses(localPort)),
                PocketUi.gapTop(activity, PocketUi.SPACE_1));
        String consoleId = play.optString("consoleId", "");
        if (!consoleId.isEmpty()) {
            page.addView(PocketUi.small(activity, "Console ID: " + consoleId),
                    PocketUi.gapTop(activity, PocketUi.SPACE_1));
        }
        boolean on = play.optBoolean("on", false);
        LinearLayout list = PocketUi.listCard(activity);
        list.addView(menuRow(activity, "game", "Local wireless", true, view -> {
            MenuFeel.select(view);
            AlertDialog parent = openDialog;
            AlertDialog picker = PocketUi.choose(activity, "Local wireless",
                    new String[] {"Off", "On"}, on ? 1 : 0, which -> {
                        boolean want = which == 1;
                        if (want == on) return;
                        boolean ok = GameSettingsBridge.set(folder.getAbsolutePath(),
                                activity.getFilesDir().getAbsolutePath(), "global:local_wireless",
                                want ? "true" : "false");
                        if (ok) {
                            finish("apply", action, done);
                        } else {
                            Popups.warning(activity, "Could not change local wireless", "wireless-switch");
                        }
                    });
            trackChildDialog(picker, parent);
        }).value(on ? "On" : "Off").view);
        String roomMode = play.optString("roomMode", "off");
        list.addView(menuRow(activity, "game", "Online room", true, view -> {
            MenuFeel.select(view);
            AlertDialog parent = openDialog;
            AlertDialog picker = PocketUi.choose(activity, "Online room",
                    new String[] {"Off", "Join", "Host"},
                    "host".equals(roomMode) ? 2 : "join".equals(roomMode) ? 1 : 0, which -> {
                        String value = which == 2 ? "host" : which == 1 ? "join" : "off";
                        applyMultiplayerSetting(activity, folder, "room", value, action, done);
                    });
            trackChildDialog(picker, parent);
        }).value("host".equals(roomMode) ? "Host" : "join".equals(roomMode) ? "Join" : "Off").view,
                PocketUi.gapTop(activity, PocketUi.SPACE_1));
        list.addView(menuRow(activity, "settings", "Room address", true, view -> {
            MenuFeel.select(view);
            editMultiplayerText(activity, folder, "Room address", "room_address",
                    play.optString("roomAddress", ""), "Host name or IP:port", action, done);
        }).value(play.optString("roomAddress", "").isEmpty() ? "Not set" : play.optString("roomAddress")).view,
                PocketUi.gapTop(activity, PocketUi.SPACE_1));
        list.addView(menuRow(activity, "settings", "Room password", true, view -> {
            MenuFeel.select(view);
            editMultiplayerText(activity, folder, "Room password", "room_password", "",
                    "Leave blank for no password", action, done);
        }).value(play.optBoolean("roomPassword", false) ? "Set (edit or clear)" : "None").view,
                PocketUi.gapTop(activity, PocketUi.SPACE_1));
        page.addView(list, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        JSONArray nearby = play.optJSONArray("nearby");
        if (nearby == null || nearby.length() == 0) {
            page.addView(PocketUi.small(activity, on ? "No nearby players yet." : "Turn local wireless on to look for players."),
                    PocketUi.gapTop(activity, PocketUi.SPACE_2));
        } else {
            page.addView(PocketUi.section(activity, "Nearby players"),
                    PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
            LinearLayout found = PocketUi.listCard(activity);
            for (int i = 0; i < nearby.length(); i++) {
                JSONObject player = nearby.optJSONObject(i);
                if (player == null) continue;
                String id = player.optString("id");
                String name = player.optString("name", id);
                String line = name + (player.optString("game").isEmpty() ? "" : " · " + player.optString("game"));
                found.addView(menuRow(activity, "game", line, false, view -> {
                    MenuFeel.select(view);
                    finish("invite:" + id, action, done);
                }).value("Invite").view);
                String address = player.optString("address", "");
                if (!address.isEmpty()) {
                    found.addView(PocketUi.small(activity, "Address: " + address),
                            PocketUi.gapTop(activity, PocketUi.SPACE_1));
                }
                found.addView(menuRow(activity, "game", "Favorite " + name, false, view -> {
                    MenuFeel.select(view);
                    if (GameSettingsBridge.set(folder.getAbsolutePath(), activity.getFilesDir().getAbsolutePath(),
                            "global:player_favorite", id + "\t" + name + "\t" + player.optString("address"))) {
                        finish("apply", action, done);
                    }
                }).view);
                found.addView(menuRow(activity, "close", "Block " + name, false, view -> {
                    MenuFeel.select(view);
                    if (GameSettingsBridge.set(folder.getAbsolutePath(), activity.getFilesDir().getAbsolutePath(),
                            "global:player_block", id + "\t" + name + "\t" + player.optString("address"))) {
                        finish("apply", action, done);
                    }
                }).view);
            }
            page.addView(found, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }
        JSONArray room = play.optJSONArray("room");
        if (room != null && room.length() > 0) {
            page.addView(PocketUi.section(activity, "Room members"),
                    PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
            for (int i = 0; i < room.length(); i++) {
                String id = room.optString(i);
                String memberName = id;
                if (nearby != null) {
                    for (int j = 0; j < nearby.length(); j++) {
                        JSONObject player = nearby.optJSONObject(j);
                        if (player != null && id.equals(player.optString("id"))) {
                            memberName = player.optString("name", id);
                            break;
                        }
                    }
                }
                if (play.optBoolean("hosting", false)) {
                    String kickedId = id;
                    page.addView(menuRow(activity, "close", "Kick " + memberName, false, view -> {
                        MenuFeel.select(view);
                        finish("kick:" + kickedId, action, done);
                    }).value(id).view, PocketUi.gapTop(activity, PocketUi.SPACE_1));
                } else {
                    page.addView(PocketUi.small(activity, memberName + " · " + id),
                            PocketUi.gapTop(activity, PocketUi.SPACE_1));
                }
            }
        }
        String roomStatus = play.optString("roomStatus", "");
        if (!roomStatus.isEmpty()) {
            page.addView(PocketUi.small(activity, roomStatus), PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }
        showPauseSheet(activity, "Multiplayer", page);
    }

    private static void applyMultiplayerSetting(Game activity, File folder, String key, String value,
            AtomicReference<String> action, CountDownLatch done) {
        boolean ok = GameSettingsBridge.set(folder.getAbsolutePath(),
                activity.getFilesDir().getAbsolutePath(), "global:" + key, value);
        if (ok) {
            finish("apply", action, done);
        } else {
            Popups.warning(activity, "Could not change " + key.replace('_', ' '), "wireless-setting");
        }
    }

    private static void editMultiplayerText(Game activity, File folder, String title, String key,
            String current, String hint, AtomicReference<String> action, CountDownLatch done) {
        EditText field = new EditText(activity);
        field.setSingleLine(true);
        field.setHint(hint);
        field.setText(current);
        field.setSelection(field.length());
        AlertDialog parent = openDialog;
        AlertDialog editor = PocketUi.dialog(activity).setTitle(title)
                .setView(PocketUi.dialogFieldBox(activity, field))
                .setPositiveButton("Save", (dialog, which) -> applyMultiplayerSetting(activity,
                        folder, key, field.getText().toString(), action, done))
                .setNegativeButton("Cancel", null)
                .create();
        trackChildDialog(editor, parent);
        editor.show();
    }

    private static void showPauseSheet(Game activity, String title, LinearLayout page) {
        AlertDialog parent = openDialog;
        AlertDialog sheet = PocketUi.sheet(activity, title, page)
                .setPositiveButton("Close", null)
                .create();
        trackChildDialog(sheet, parent);
        sheet.setOnDismissListener(ignored -> {
            if (openDialog == sheet) openDialog = parent;
            MenuFeel.back(page);
        });
        PocketUi.onShow(sheet, ignored -> {
            configureDialogWindow(sheet, page, firstFocusable(page), false);
            MenuFeel.open(page);
        });
        sheet.show();
    }

    private static void refreshPauseChild(Runnable again) {
        AlertDialog child = openDialog;
        if (child != null && child != rootDialog) {
            child.setOnDismissListener(null);
            child.dismiss();
            openDialog = rootDialog;
        }
        again.run();
    }

    private static void showAmiiboOptions(Game activity, File folder,
            AtomicBoolean changed, Runnable requestRestart,
            AtomicReference<String> action, CountDownLatch done,
            boolean secondAvailable, boolean dualActive) {
        LinearLayout page = PocketUi.page(activity);
        TextView statusValue = null;
        View removeAction = null;
        boolean hasCatalogEntries = false;
        String catalogNotice = null;
        if (folder == null) {
            catalogNotice = "Could not identify this game's title ID, so compatible Amiibo "
                    + "cannot be listed.";
        } else {
            try {
                Amiibo3dsDb database = amiiboDatabase(activity);
                hasCatalogEntries = !database.fitting(folder.getName()).isEmpty();
                if (!hasCatalogEntries) {
                    String status = database.usedBy(folder.getName())
                            ? "No compatible Amiibo are listed for this game."
                            : "This game is not listed as Amiibo-compatible.";
                    catalogNotice = status + " There is nothing to select from the library. "
                            + "You can still load a dump or try physical NFC if this game "
                            + "supports it.";
                }
            } catch (IOException | RuntimeException error) {
                android.util.Log.e("ApricotNative", "Could not check Amiibo compatibility", error);
                catalogNotice = "Could not check this game's Amiibo compatibility. Library "
                        + "selection is unavailable; you can still load a dump or try physical "
                        + "NFC.";
            }
        }
        if (!activity.amiiboEnabled()) {
            page.addView(PocketUi.small(activity,
                    "Amiibo support is off. Enable it in Game settings and restart this title."));
            if (catalogNotice != null) {
                page.addView(PocketUi.small(activity, catalogNotice),
                        PocketUi.gapTop(activity, PocketUi.SPACE_2));
            }
            if (folder != null) {
                page.addView(menuRow(activity, "settings", "Game settings", true, view -> {
                    MenuFeel.select(view);
                    showSettingsSections(activity, folder, changed, requestRestart, action, done,
                            secondAvailable, dualActive);
                }).view, PocketUi.gapTop(activity, PocketUi.SPACE_2));
            }
            showUsedAmiiboRows(activity, page, folder, action, done);
        } else {
            page.addView(PocketUi.small(activity,
                    "Load a .bin dump or use physical NFC. Your active Amiibo appears below."));
            if (catalogNotice != null) {
                page.addView(PocketUi.small(activity, catalogNotice),
                        PocketUi.gapTop(activity, PocketUi.SPACE_2));
            }
            LinearLayout statusCard = PocketUi.listCard(activity);
            PocketUi.Setting status = menuRow(activity, "game", "Currently loaded", false, null);
            status.value("None loaded");
            status.view.setClickable(false);
            status.view.setFocusable(false);
            statusCard.addView(status.view);
            page.addView(statusCard, PocketUi.gapTop(activity, PocketUi.SPACE_2));
            statusValue = status.value;

            showUsedAmiiboRows(activity, page, folder, action, done);

            page.addView(PocketUi.small(activity, "Amiibo options"),
                    PocketUi.gapTop(activity, PocketUi.SPACE_3));
            LinearLayout options = PocketUi.listCard(activity);
            if (hasCatalogEntries) {
                options.addView(menuRow(activity, "game", "Choose from Amiibo library", false, view -> {
                    MenuFeel.select(view);
                    showAmiiboCatalog(activity, folder);
                }).view);
            }
            options.addView(menuRow(activity, "settings", "Load Amiibo dump (.bin)", false, view -> {
                MenuFeel.select(view);
                activity.pickAmiiboFile();
            }).view);
            if (activity.hasPhysicalNfc()) {
                options.addView(menuRow(activity, "display", "Use physical NFC", false, view -> {
                    MenuFeel.select(view);
                    activity.usePhysicalNfc();
                }).view);
            }
            PocketUi.Setting remove = menuRow(activity, "close", "Remove Amiibo", false, view -> {
                MenuFeel.select(view);
                activity.stopAmiibo();
            });
            remove.view.setVisibility(View.GONE);
            removeAction = remove.view;
            options.addView(remove.view);
            page.addView(options, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }

        final TextView displayedStatus = statusValue;
        final View displayedRemoveAction = removeAction;
        amiiboStatusValue = displayedStatus;
        amiiboRemoveRow = displayedRemoveAction;
        amiiboStateChanged(activity);

        AlertDialog parent = openDialog;
        AlertDialog sheet = PocketUi.sheet(activity, "Amiibo", page)
                .setPositiveButton("Close", null)
                .create();
        sheet.setOnDismissListener(ignored -> {
            if (openDialog == sheet) openDialog = parent;
            if (amiiboStatusValue == displayedStatus) amiiboStatusValue = null;
            if (amiiboRemoveRow == displayedRemoveAction) amiiboRemoveRow = null;
            MenuFeel.back(page);
        });
        openDialog = sheet;
        PocketUi.onShow(sheet, ignored -> {
            configureDialogWindow(sheet, page, firstFocusable(page), false);
            MenuFeel.open(page);
        });
        sheet.show();
    }

    private static void showUsedAmiiboRows(Game activity, LinearLayout page, File folder,
            AtomicReference<String> action, CountDownLatch done) {
        if (folder == null) return;
        page.addView(PocketUi.small(activity, "Used in this game"),
                PocketUi.gapTop(activity, PocketUi.SPACE_3));
        try {
            List<AmiiboGameData.Saved> saved = AmiiboGameData.list(folder);
            if (saved.isEmpty()) {
                page.addView(PocketUi.small(activity,
                        "Amiibo game data saved by this title will appear here."));
                return;
            }
            Amiibo3dsDb database = null;
            try {
                database = amiiboDatabase(activity);
            } catch (IOException | RuntimeException error) {
                android.util.Log.e("ApricotNative",
                        "Could not load Amiibo names for saved game data", error);
            }
            LinearLayout used = PocketUi.listCard(activity);
            for (AmiiboGameData.Saved entry : saved) {
                Amiibo3dsDb.Amiibo amiibo = database == null
                        ? null : database.byId(entry.id);
                String title = amiibo == null ? "Amiibo " + entry.id : amiibo.name;
                String areaLabel = entry.areaCount == 1
                        ? "1 saved game area" : entry.areaCount + " saved game areas";
                PocketUi.Setting row = menuRow(activity, "game", title, true, view -> {
                    MenuFeel.select(view);
                    showUsedAmiiboDetails(activity, entry, amiibo);
                });
                row.value(areaLabel + " - UID " + entry.uid);
                row.view.setContentDescription(title + ", " + areaLabel + ", UID " + entry.uid);
                used.addView(row.view);
            }
            page.addView(used, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        } catch (IOException | SecurityException error) {
            android.util.Log.e("ApricotNative",
                    "Could not list Amiibo data saved for this game", error);
            page.addView(PocketUi.small(activity,
                    "Could not read the Amiibo data saved for this game."));
        }
    }

    private static void showUsedAmiiboDetails(Game activity,
            AmiiboGameData.Saved saved, Amiibo3dsDb.Amiibo amiibo) {
        String title = amiibo == null ? "Amiibo " + saved.id : amiibo.name;
        String areas = saved.areaCount == 1
                ? "1 saved game area" : saved.areaCount + " saved game areas";
        LinearLayout page = PocketUi.page(activity);
        page.addView(PocketUi.small(activity, areas + " for this game. Data is stored in this "
                + "game pack and does not change the Amiibo or its source dump."));
        page.addView(PocketUi.small(activity,
                "To reset this data, close the game and use Game Settings › NFC / Amiibo."),
                PocketUi.gapTop(activity, PocketUi.SPACE_2));

        final AlertDialog[] sheetRef = new AlertDialog[1];
        if (amiibo != null) {
            LinearLayout actions = PocketUi.listCard(activity);
            actions.addView(menuRow(activity, "game", "Use this Amiibo", false, view -> {
                MenuFeel.select(view);
                selectAmiibo(activity, amiibo, sheetRef[0]);
            }).view);
            page.addView(actions, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        }

        AlertDialog parent = openDialog;
        AlertDialog sheet = PocketUi.sheet(activity, title, page)
                .setPositiveButton("Close", null)
                .create();
        sheetRef[0] = sheet;
        trackChildDialog(sheet, parent);
        sheet.setOnDismissListener(ignored -> {
            if (openDialog == sheet) openDialog = parent;
            MenuFeel.back(page);
        });
        PocketUi.onShow(sheet, ignored -> {
            configureDialogWindow(sheet, page, firstFocusable(page), false);
            MenuFeel.open(page);
        });
        sheet.show();
    }

    private static void showAmiiboCatalog(Game activity, File folder) {
        if (folder == null) {
            Popups.warning(activity, "Could not identify this game's 3DS title ID.",
                    "amiibo-catalog-game");
            return;
        }

        final Amiibo3dsDb database;
        final List<Amiibo3dsDb.Amiibo> compatible;
        final List<Amiibo3dsDb.Amiibo> allCompatible;
        try {
            database = amiiboDatabase(activity);
            List<AmiiboGameData.Saved> saved = AmiiboGameData.list(folder);
            Set<String> usedIds = new HashSet<>();
            for (AmiiboGameData.Saved entry : saved) usedIds.add(entry.id);
            allCompatible = database.fitting(folder.getName());
            compatible = new ArrayList<>();
            for (Amiibo3dsDb.Amiibo item : allCompatible) {
                if (!usedIds.contains(item.id)) compatible.add(item);
            }
        } catch (IOException | RuntimeException error) {
            android.util.Log.e("ApricotNative", "Could not load the offline Amiibo catalog", error);
            Popups.warning(activity, "Could not load the Amiibo catalog or saved Amiibo data.",
                    "amiibo-catalog-read");
            return;
        }
        if (compatible.isEmpty()) {
            if (!allCompatible.isEmpty()) {
                Popups.info(activity,
                        "All listed compatible Amiibo have already been used. Choose one from the Used in this game section.",
                        null);
            } else {
                Popups.info(activity,
                        "The catalog has no listed 3DS-compatible Amiibo for this title. You can still load a .bin file or use physical NFC.",
                        null);
            }
            return;
        }

        LinearLayout page = PocketUi.page(activity);
        String gameName = database.gameName(folder.getName());
        TextView resultCount = PocketUi.small(activity, compatible.size()
                + " compatible Amiibo listed for "
                + (gameName == null ? folder.getName() : gameName) + ".");
        page.addView(resultCount);
        EditText search = PocketUi.searchField(activity, "Search by name or Amiibo ID", "");
        page.addView(search, PocketUi.gapTop(activity, PocketUi.SPACE_2));

        final AlertDialog[] sheetRef = new AlertDialog[1];
        ArrayAdapter<Amiibo3dsDb.Amiibo> adapter =
                new ArrayAdapter<Amiibo3dsDb.Amiibo>(activity,
                        android.R.layout.simple_list_item_1, new ArrayList<>(compatible)) {
                    @Override public View getView(int position, View convertView, ViewGroup parent) {
                        AmiiboChoiceRow holder;
                        if (convertView != null
                                && convertView.getTag() instanceof AmiiboChoiceRow) {
                            holder = (AmiiboChoiceRow) convertView.getTag();
                        } else {
                            PocketUi.Setting row = menuRow(activity, "game", "", false, view -> {
                                MenuFeel.select(view);
                                AmiiboChoiceRow choice = (AmiiboChoiceRow) view.getTag();
                                selectAmiibo(activity, choice.amiibo, sheetRef[0]);
                            });
                            holder = new AmiiboChoiceRow(row);
                            row.view.setTag(holder);
                        }
                        holder.amiibo = getItem(position);
                        holder.setting.title.setText(holder.amiibo.name);
                        holder.setting.value(PocketUi.joined(
                                holder.amiibo.amiiboSeries, holder.amiibo.id));
                        holder.setting.view.setContentDescription(
                                holder.amiibo.name + ", " + holder.amiibo.id);
                        return holder.setting.view;
                    }
                };
        ListView list = new ListView(activity);
        list.setAdapter(adapter);
        list.setItemsCanFocus(false);
        list.setDivider(new ColorDrawable(PocketUi.outlineColor(activity)));
        list.setDividerHeight(Math.max(1, PocketUi.dp(activity, 1)));
        list.setSelector(PadFocus.frame(activity));
        list.setSelection(0);
        list.setOnKeyListener((view, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                    || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) return true;
            if (keyCode == KeyEvent.KEYCODE_BUTTON_A
                    || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                    || keyCode == KeyEvent.KEYCODE_ENTER
                    || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                if (event.getRepeatCount() > 0) return true;
                int position = list.getSelectedItemPosition();
                if (position >= 0 && position < adapter.getCount()) {
                    MenuFeel.select(list);
                    selectAmiibo(activity, adapter.getItem(position), sheetRef[0]);
                }
                return true;
            }
            return false;
        });
        int screenHeight = activity.getResources().getConfiguration().screenHeightDp;
        int listHeight = Math.max(120, Math.min(420, screenHeight - 220));
        LinearLayout results = PocketUi.listCard(activity);
        results.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(activity, listHeight)));
        TextView empty = PocketUi.small(activity, "No Amiibo match your search.");
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, PocketUi.dp(activity, PocketUi.SPACE_4), 0,
                PocketUi.dp(activity, PocketUi.SPACE_4));
        results.addView(empty);
        list.setEmptyView(empty);
        page.addView(results, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count,
                    int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before,
                    int charCount) {
                adapter.getFilter().filter(value, matched -> {
                    resultCount.setText(matched + " of " + compatible.size() + " Amiibo "
                            + (matched == 1 ? "match." : "matches."));
                    if (matched > 0) list.setSelection(0);
                });
            }
            @Override public void afterTextChanged(android.text.Editable value) {}
        });
        PocketUi.hideImeOnSearch(search);

        AlertDialog parent = openDialog;
        AlertDialog sheet = PocketUi.sheet(activity, "Choose compatible Amiibo", page)
                .setNegativeButton("Cancel", null)
                .create();
        sheetRef[0] = sheet;
        sheet.setOnDismissListener(ignored -> {
            if (openDialog == sheet) openDialog = parent;
            MenuFeel.back(page);
        });
        openDialog = sheet;
        PocketUi.onShow(sheet, ignored -> {
            configureDialogWindow(sheet, page, list, false);
            Window window = sheet.getWindow();
            if (window != null) {
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
            }
            MenuFeel.open(page);
            list.requestFocus();
        });
        sheet.show();
    }

    static synchronized Amiibo3dsDb amiiboDatabase(Game activity) throws IOException {
        if (amiiboDatabase != null) return amiiboDatabase;
        try (InputStream input = activity.getResources().openRawResource(R.raw.amiibo_3ds_db);
             InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            amiiboDatabase = Amiibo3dsDb.parse(reader);
        }
        return amiiboDatabase;
    }

    private static void configureDialogWindow(AlertDialog dialog, View focusRoot,
            View initialFocus, boolean fullscreen) {
        Window window = dialog.getWindow();
        if (window == null) return;
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        window.setDecorFitsSystemWindows(false);
        View decor = window.getDecorView();
        decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        WindowInsetsController insets = window.getInsetsController();
        if (insets != null) {
            insets.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            insets.hide(WindowInsets.Type.systemBars());
        }
        if (fullscreen) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            window.setGravity(Gravity.TOP | Gravity.START);
        }
        installControllerListener(dialog, decor);
        if (focusRoot != null) MenuFeel.watch(window, focusRoot);
        if (initialFocus != null) {
            decor.post(() -> {
                if (dialog.isShowing() && initialFocus.isShown()
                        && !initialFocus.requestFocusFromTouch()) {
                    initialFocus.requestFocus();
                }
            });
        }
    }

    private static boolean handleControllerMotion(AlertDialog dialog, MotionEvent event) {
        if (!OPEN.get() || (event.getSource() & InputDevice.SOURCE_JOYSTICK)
                != InputDevice.SOURCE_JOYSTICK) {
            return false;
        }
        if (event.getActionMasked() != MotionEvent.ACTION_MOVE) return false;

        int direction = stickDirection(event.getAxisValue(MotionEvent.AXIS_HAT_X),
                event.getAxisValue(MotionEvent.AXIS_HAT_Y), controllerDirection);
        if (direction == 0) {
            direction = stickDirection(event.getAxisValue(MotionEvent.AXIS_X),
                    event.getAxisValue(MotionEvent.AXIS_Y), controllerDirection);
        }
        if (direction == 0) {
            controllerDirection = 0;
            return true;
        }

        long now = SystemClock.uptimeMillis();
        if (direction != controllerDirection || now - lastControllerStep >= 260) {
            controllerDirection = direction;
            lastControllerStep = now;
            moveFocus(dialog, direction);
        }
        return true;
    }

    private static int stickDirection(float x, float y, int held) {
        float absX = Math.abs(x);
        float absY = Math.abs(y);
        float magnitude = Math.max(absX, absY);
        if (held != 0) {
            float heldAxis = held == View.FOCUS_UP ? -y
                    : held == View.FOCUS_DOWN ? y
                    : held == View.FOCUS_LEFT ? -x : x;
            if (heldAxis > 0.35f) return held;
        }
        int direction = absX >= absY
                ? (x < 0 ? View.FOCUS_LEFT : View.FOCUS_RIGHT)
                : (y < 0 ? View.FOCUS_UP : View.FOCUS_DOWN);
        return magnitude >= 0.6f ? direction : 0;
    }

    private static void installControllerListener(AlertDialog dialog, View root) {
        root.setOnGenericMotionListener((view, event) ->
                handleControllerMotion(dialog, event));
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                installControllerListener(dialog, group.getChildAt(i));
            }
        }
    }

    private static void moveFocus(AlertDialog dialog, int direction) {
        Window window = dialog.getWindow();
        if (window == null) return;
        View decor = window.getDecorView();
        View focused = decor.findFocus();
        if (focused == null) focused = firstFocusable(decor);
        if (focused == null) return;
        if (focused instanceof ListView) {
            moveListFocus((ListView) focused, direction);
            return;
        }
        View next = focused.focusSearch(direction);
        if (next != null && next != focused && next.isEnabled() && next.isShown()) {
            if (!next.requestFocusFromTouch()) next.requestFocus();
            MenuFeel.move(next);
            return;
        }
        if (direction == View.FOCUS_UP || direction == View.FOCUS_DOWN) {
            ScrollView scroll = findScrollView(decor);
            if (scroll != null) {
                int sign = direction == View.FOCUS_UP ? -1 : 1;
                if (scroll.canScrollVertically(sign)) {
                    scroll.smoothScrollBy(0, sign * Math.max(
                            PocketUi.dp(scroll.getContext(), 96), scroll.getHeight() / 2));
                    return;
                }
            }
        }
        MenuFeel.edge(focused);
    }

    private static void moveListFocus(ListView list, int direction) {
        if (direction != View.FOCUS_UP && direction != View.FOCUS_DOWN) {
            MenuFeel.edge(list);
            return;
        }
        int count = list.getCount();
        int selected = list.getSelectedItemPosition();
        int next = selected < 0
                ? (direction == View.FOCUS_DOWN ? 0 : count - 1)
                : selected + (direction == View.FOCUS_DOWN ? 1 : -1);
        if (next < 0 || next >= count) {
            MenuFeel.edge(list);
            return;
        }
        list.setSelection(next);
        list.requestFocus();
        MenuFeel.move(list);
    }

    private static void selectAmiibo(Game activity, Amiibo3dsDb.Amiibo amiibo,
            AlertDialog sheet) {
        if (amiibo != null && activity.placeVirtualAmiibo(amiibo) && sheet != null) {
            sheet.dismiss();
        }
    }

    private static View firstFocusable(View root) {
        if (root == null || root.getVisibility() != View.VISIBLE || !root.isEnabled()) return null;
        if (root.isFocusable()) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = firstFocusable(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static ScrollView findScrollView(View root) {
        if (root instanceof ScrollView) return (ScrollView) root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView found = findScrollView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void showSettingsSections(Game activity, File folder,
            AtomicBoolean changed, Runnable requestRestart,
            AtomicReference<String> action, CountDownLatch done,
            boolean secondAvailable, boolean dualActive) {
        String encoded = GameSettingsBridge.snapshot(
                folder.getAbsolutePath(), activity.getFilesDir().getAbsolutePath());
        if (encoded == null) {
            Popups.warning(activity, "Could not read settings for this game.", "read-game-settings");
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
                if ("Speed".equals(section)) continue;
                String category = "Profile".equals(section) || "Profile options".equals(section)
                        ? "Game options" : section;
                grouped.computeIfAbsent(category, key -> new ArrayList<>()).add(row);
            }
            int widthDp = activity.getResources().getConfiguration().screenWidthDp;
            boolean wide = widthDp >= SettingsShell.WIDE_DP;
            LinearLayout page = PocketUi.page(activity);
            LinearLayout categories = PocketUi.listCard(activity);
            LinearLayout overview = PocketUi.column(activity);
            overview.addView(PocketUi.small(activity,
                    "Choose a category to adjust this game."));
            overview.addView(PocketUi.section(activity, "Settings"),
                    PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
            String[] preferredOrder = {
                    "Picture", "Game options", "Controls", "NFC / Amiibo", "Advanced"
            };
            String[] initialSection = {null};
            LinearLayout detail = PocketUi.column(activity);
            for (String section : preferredOrder) {
                List<JSONObject> sectionRows = grouped.get(section);
                if (sectionRows == null) continue;
                if (initialSection[0] == null) initialSection[0] = section;
                addCategoryRow(activity, categories, section, () -> {
                    if (wide) {
                        renderSettingsCategory(activity, detail, folder, section,
                                sectionRows, changed, requestRestart, action, done);
                    } else {
                        showNarrowSettingsCategory(activity, page, overview, folder,
                                section, sectionRows, changed, requestRestart, action, done);
                    }
                });
            }
            for (Map.Entry<String, List<JSONObject>> entry : grouped.entrySet()) {
                boolean preferred = false;
                for (String section : preferredOrder) {
                    if (section.equals(entry.getKey())) {
                        preferred = true;
                        break;
                    }
                }
                if (!preferred) {
                    String section = entry.getKey();
                    List<JSONObject> sectionRows = entry.getValue();
                    if (initialSection[0] == null) initialSection[0] = section;
                    addCategoryRow(activity, categories, section, () -> {
                        if (wide) {
                            renderSettingsCategory(activity, detail, folder, section,
                                    sectionRows, changed, requestRestart, action, done);
                        } else {
                            showNarrowSettingsCategory(activity, page, overview, folder,
                                    section, sectionRows, changed, requestRestart, action, done);
                        }
                    });
                }
            }

            if (wide) {
                page.addView(PocketUi.small(activity, "Choose a category to adjust this game."));
                LinearLayout panes = PocketUi.row(activity);
                int paneHeight = Math.max(300, Math.min(760,
                        activity.getResources().getConfiguration().screenHeightDp - 180));
                ScrollView navigation = new ScrollView(activity);
                navigation.setFillViewport(true);
                navigation.addView(categories);
                LinearLayout.LayoutParams navigationParams = new LinearLayout.LayoutParams(
                        PocketUi.dp(activity, 224), PocketUi.dp(activity, paneHeight));
                navigationParams.rightMargin = PocketUi.dp(activity, PocketUi.SPACE_3);
                panes.addView(navigation, navigationParams);
                ScrollView detailScroll = new ScrollView(activity);
                detailScroll.setFillViewport(true);
                detailScroll.addView(detail);
                panes.addView(detailScroll, new LinearLayout.LayoutParams(
                        0, PocketUi.dp(activity, paneHeight), 1f));
                page.addView(panes, PocketUi.gapTop(activity, PocketUi.SPACE_2));
                if (initialSection[0] != null) {
                    List<JSONObject> initialRows = grouped.get(initialSection[0]);
                    renderSettingsCategory(activity, detail, folder, initialSection[0],
                            initialRows, changed, requestRestart, action, done);
                }
            } else {
                overview.addView(categories, PocketUi.gapTop(activity, PocketUi.SPACE_2));
                page.addView(overview);
            }

            AlertDialog parent = openDialog;
            AlertDialog sheet = PocketUi.sheet(activity, "Game settings", page)
                    .setPositiveButton("Close", null)
                    .create();
            sheet.setOnDismissListener(ignored -> {
                if (openDialog == sheet) openDialog = parent;
                MenuFeel.back(page);
            });
            openDialog = sheet;
            PocketUi.onShow(sheet, ignored -> {
                View initialFocus = wide
                        ? firstFocusable(categories) : firstFocusable(page);
                configureDialogWindow(sheet, page, initialFocus, false);
                if (wide && sheet.getWindow() != null) {
                    int width = Math.min(PocketUi.dp(activity, 1120),
                            activity.getResources().getDisplayMetrics().widthPixels
                                    - PocketUi.dp(activity, 48));
                    int height = Math.min(PocketUi.dp(activity, 900),
                            activity.getResources().getDisplayMetrics().heightPixels
                                    - PocketUi.dp(activity, 72));
                    sheet.getWindow().setLayout(Math.max(1, width), Math.max(1, height));
                }
                MenuFeel.open(page);
            });
            sheet.show();
        } catch (Exception error) {
            Popups.warning(activity, "Could not build the game settings menu.", "build-game-settings");
        }
    }

    private static String categoryTitle(String section) {
        if ("Picture".equals(section)) return "Graphics";
        return section;
    }

    private static String categoryIcon(String section) {
        if ("Picture".equals(section)) return "display";
        if ("Controls".equals(section)) return "controller";
        if ("NFC / Amiibo".equals(section)) return "game";
        if ("Advanced".equals(section)) return "settings";
        return "game";
    }

    private static String categorySummary(String section) {
        if ("Picture".equals(section)) return "Display and rendering";
        if ("Game options".equals(section)) return "Language, region, and title options";
        if ("Controls".equals(section)) {
            return "Button mapping, touch controls, sticks, and input";
        }
        if ("NFC / Amiibo".equals(section)) return "Amiibo support for this game";
        if ("Advanced".equals(section)) return "Compatibility and emulator options";
        return "";
    }

    private static void showNarrowSettingsCategory(Game activity, LinearLayout host,
            LinearLayout overview, File folder, String section, List<JSONObject> rows,
            AtomicBoolean changed, Runnable requestRestart,
            AtomicReference<String> action, CountDownLatch done) {
        String title = categoryTitle(section);
        LinearLayout detail = PocketUi.column(activity);
        View back = PocketUi.button(activity, "Back", PocketUi.Kind.SOFT, view -> {
            MenuFeel.select(view);
            host.removeAllViews();
            host.addView(overview);
        });
        back.setContentDescription("Back to game settings categories");
        detail.addView(back, PocketUi.gapBottom(activity, PocketUi.SPACE_2));
        detail.addView(PocketUi.section(activity, title));
        try {
            populateSettingsCategory(activity, detail, folder, title, rows, changed,
                    requestRestart, action, done);
        } catch (Exception error) {
            Popups.warning(activity, "Could not build " + title + " settings",
                    "open-game-settings");
            return;
        }
        host.removeAllViews();
        host.addView(detail);
        MenuFeel.open(detail);
    }

    private static void renderSettingsCategory(Game activity, LinearLayout detail,
            File folder, String section, List<JSONObject> rows, AtomicBoolean changed,
            Runnable requestRestart, AtomicReference<String> action, CountDownLatch done) {
        String title = categoryTitle(section);
        detail.removeAllViews();
        detail.addView(PocketUi.section(activity, title));
        try {
            populateSettingsCategory(activity, detail, folder, title, rows, changed,
                    requestRestart, action, done);
        } catch (Exception error) {
            Popups.warning(activity, "Could not build " + title + " settings",
                    "open-game-settings");
        }
    }

    private static void populateSettingsCategory(Game activity, LinearLayout page,
            File folder, String title, List<JSONObject> rows, AtomicBoolean changed,
            Runnable requestRestart, AtomicReference<String> action, CountDownLatch done)
            throws Exception {
        if ("Controls".equals(title)) {
            addPauseControls(activity, page, folder, rows, changed, requestRestart,
                    action, done);
        } else {
            String group = "";
            LinearLayout card = null;
            for (JSONObject row : rows) {
                String next = row.optString("group", "").trim();
                if (card == null || (!next.isEmpty() && !next.equals(group))) {
                    if (!next.isEmpty()) {
                        group = next;
                        page.addView(PocketUi.section(activity, group),
                                PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
                    }
                    card = PocketUi.listCard(activity);
                    page.addView(card, PocketUi.gapTop(activity, PocketUi.SPACE_2));
                }
                card.addView(settingRow(activity, folder, row, changed, requestRestart,
                        action, done).view);
            }
        }
        if ("Advanced".equals(title)) {
            page.addView(PocketUi.button(activity, "Reset advanced settings only",
                    PocketUi.Kind.DANGER, view -> {
                        MenuFeel.select(view);
                        boolean ok = GameSettingsBridge.set(folder.getAbsolutePath(),
                                activity.getFilesDir().getAbsolutePath(),
                                "advanced-reset", "default");
                        if (ok) {
                            changed.set(true);
                            Popups.success(activity, "Advanced settings reset",
                                    "reset-advanced-ok");
                            if (requestRestart != null) requestRestart.run();
                        } else {
                            Popups.warning(activity, "Could not reset advanced settings",
                                    "reset-advanced-fail");
                        }
                    }), PocketUi.gapTop(activity, PocketUi.SPACE_4));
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

    private static void addPauseControls(Game activity, LinearLayout page, File folder,
            List<JSONObject> rows, AtomicBoolean changed, Runnable requestRestart,
            AtomicReference<String> action, CountDownLatch done) throws Exception {
        Map<String, JSONObject> byId = new LinkedHashMap<>();
        for (JSONObject row : rows) byId.put(row.getString("id"), row);
        String folderPath = folder.getAbsolutePath();
        String internalPath = activity.getFilesDir().getAbsolutePath();
        String mapping = ButtonMapUi.label(folderPath, internalPath);
        PocketUi.Setting[] mappingRow = new PocketUi.Setting[1];
        mappingRow[0] = actionRow(activity, "controller", "Button mapping",
                mapping, view -> {
                    MenuFeel.select(view);
                    ButtonMapUi.forGame(activity, folderPath, internalPath, folder.getName(),
                            () -> {
                                changed.set(true);
                                mappingRow[0].value(ButtonMapUi.label(folderPath, internalPath));
                            });
                });
        mappingRow[0].value(mapping);
        LinearLayout mappingCard = PocketUi.listCard(activity);
        mappingCard.addView(mappingRow[0].view);
        page.addView(mappingCard);

        addPauseControlGroup(activity, page, folder, byId, changed, requestRestart, action, done,
                "Touch controls", "touch_speed", "cursor");
        boolean hasTouchOverride = new File(new File(folder, "data"), "touch.toml").isFile();
        LinearLayout touchLayoutCard = PocketUi.listCard(activity);
        touchLayoutCard.addView(actionRow(activity, "controller",
                "Edit touch controls for this game",
                hasTouchOverride
                        ? "Custom layout saved for this game"
                        : "Starts from the global layout; changes stay with this game",
                view -> {
                    MenuFeel.select(view);
                    finish(ACTION_EDIT_CONTROLS, action, done);
                }).view);
        touchLayoutCard.addView(actionRow(activity, "settings",
                "Use global touch layout",
                "Discard this game's layout override and follow Settings",
                view -> {
                    MenuFeel.select(view);
                    confirmDanger(activity, "Use global touch layout?",
                            "This removes the custom layout for this game.",
                            "Use global", () -> finish(ACTION_RESET_TOUCH_LAYOUT, action, done));
                }).view);
        page.addView(PocketUi.section(activity, "Touch layout"),
                PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
        page.addView(touchLayoutCard, PocketUi.gapTop(activity, PocketUi.SPACE_2));
        addPauseControlGroup(activity, page, folder, byId, changed, requestRestart, action, done,
                "Controller mapping", "buttons_layout", "left_stick", "dpad", "right_stick");
        addPauseControlGroup(activity, page, folder, byId, changed, requestRestart, action, done,
                "Input", "camera_enabled", "microphone_enabled", "motion_enabled",
                "gyro_sensitivity");
    }

    private static void addPauseControlGroup(Game activity, LinearLayout page, File folder,
            Map<String, JSONObject> byId, AtomicBoolean changed, Runnable requestRestart,
            AtomicReference<String> action, CountDownLatch done, String heading, String... ids)
            throws Exception {
        LinearLayout card = PocketUi.listCard(activity);
        int added = 0;
        for (String id : ids) {
            JSONObject row = byId.get(id);
            if (row == null) continue;
            card.addView(settingRow(activity, folder, row, changed, requestRestart,
                    action, done).view);
            added++;
        }
        if (added == 0) return;
        page.addView(PocketUi.section(activity, heading),
                PocketUi.gapTop(activity, PocketUi.SECTION_GAP));
        page.addView(card, PocketUi.gapTop(activity, PocketUi.SPACE_2));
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
        int defaultIndex = -1;
        int valueIndex = -1;
        for (int c = 0; c < choices.length(); c++) {
            JSONObject choice = choices.getJSONObject(c);
            choiceLabels.add(choice.getString("label"));
            String choiceValue = choice.getString("value");
            choiceValues.add(choiceValue);
            if ("default".equals(choiceValue)) defaultIndex = c;
            if (choiceValue.equals(value)) valueIndex = c;
        }
        int selectedIndex = follows && defaultIndex >= 0
                ? defaultIndex : valueIndex >= 0 ? valueIndex : 0;
        final int[] selected = { selectedIndex };
        String shown = displayValue(choiceLabels, selected[0], false);
        String help = row.optString("help", "").trim();
        String icon = iconFor(id, row.getString("section"));
        PocketUi.Setting[] hold = new PocketUi.Setting[1];
        hold[0] = PocketUi.setting(activity, icon, label, view -> {
            MenuFeel.select(view);
            AlertDialog parent = openDialog;
            if (DownscaleScale.isDownscaleId(id)) {
                AlertDialog picker = DownscaleSlider.show(activity, label, value, follows,
                        choiceValues.contains("default"), chosen -> {
                            boolean ok = GameSettingsBridge.set(
                                    folder.getAbsolutePath(),
                                    activity.getFilesDir().getAbsolutePath(),
                                    id,
                                    chosen);
                            if (ok) {
                                changed.set(true);
                                MenuFeel.select(view);
                                String shownNow = "default".equals(chosen)
                                        ? "Default · " + DownscaleScale.label(DownscaleScale.parse(value))
                                        : DownscaleScale.label(DownscaleScale.parse(chosen));
                                hold[0].value(needsRestart
                                        ? PocketUi.joined(shownNow, "Restart to apply")
                                        : shownNow);
                                if (needsRestart && requestRestart != null) requestRestart.run();
                            } else {
                                Popups.warning(activity, "Could not save setting", "save-setting");
                            }
                        });
                trackChildDialog(picker, parent);
                return;
            }
            if (ResolutionScale.isResolutionId(id)) {
                AlertDialog picker = ResolutionSlider.show(activity, label, value, follows,
                        choiceValues.contains("default"), chosen -> {
                            boolean ok = GameSettingsBridge.set(
                                    folder.getAbsolutePath(),
                                    activity.getFilesDir().getAbsolutePath(),
                                    id,
                                    chosen);
                            if (ok) {
                                changed.set(true);
                                MenuFeel.select(view);
                                String shownNow = "default".equals(chosen)
                                        ? "Default · " + ResolutionScale.label(ResolutionScale.parse(value))
                                        : ResolutionScale.label(ResolutionScale.parse(chosen));
                                hold[0].value(needsRestart
                                        ? PocketUi.joined(shownNow, "Restart to apply")
                                        : shownNow);
                                if (needsRestart && requestRestart != null) requestRestart.run();
                            } else {
                                Popups.warning(activity, "Could not save setting", "save-setting");
                            }
                        });
                trackChildDialog(picker, parent);
                return;
            }
            AlertDialog picker = PocketUi.choose(activity, label,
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
                            hold[0].value(displayValue(choiceLabels, which, needsRestart));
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

    private static String displayValue(List<String> choiceLabels, int selected,
            boolean pendingRestart) {
        String base = selected >= 0 && selected < choiceLabels.size()
                ? choiceLabels.get(selected) : "";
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
        ListView choices = dialog.getListView();
        configureDialogWindow(dialog, dialog.getWindow() == null
                ? null : dialog.getWindow().getDecorView(), choices, false);
        dialog.setOnDismissListener(ignored -> {
            if (openDialog == dialog) openDialog = parent;
        });
        openDialog = dialog;
    }

    private static void addCategoryRow(Game activity, LinearLayout categories, String section,
            Runnable onSelected) {
        String title = categoryTitle(section);
        String summary = categorySummary(section);
        PocketUi.Setting category = actionRow(activity, categoryIcon(section), title,
                summary, view -> {
                    MenuFeel.select(view);
                    onSelected.run();
                });
        categories.addView(category.value(summary).view);
    }

    private static void showStopRow(Game activity, LinearLayout area,
            AtomicReference<String> action, CountDownLatch done) {
        area.removeAllViews();
        View divider = new View(activity);
        divider.setBackgroundColor(PocketUi.outlineColor(activity));
        area.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, PocketUi.dp(activity, 1))));
        PocketUi.Setting stop = menuRow(activity, "close", "Stop the game", false, view -> {
            MenuFeel.select(view);
            showStopConfirmation(activity, area, action, done);
        });
        stop.view.setContentDescription("Stop the game. Return to your library.");
        area.addView(stop.view);
        stop.view.requestFocus();
    }

    private static void showStopConfirmation(Game activity, LinearLayout area,
            AtomicReference<String> action, CountDownLatch done) {
        area.removeAllViews();
        TextView prompt = PocketUi.small(activity, "Stop this game and return to your library?");
        prompt.setPadding(PocketUi.dp(activity, 10),
                PocketUi.dp(activity, PocketUi.SPACE_2),
                PocketUi.dp(activity, 10),
                PocketUi.dp(activity, PocketUi.SPACE_2));
        area.addView(prompt);
        LinearLayout choices = PocketUi.row(activity);
        View keepPlaying = PocketUi.button(activity, "Keep playing", PocketUi.Kind.SOFT,
                view -> showStopRow(activity, area, action, done));
        View stopGame = PocketUi.button(activity, "Stop game", PocketUi.Kind.DANGER, view -> {
            MenuFeel.select(view);
            finish(ACTION_QUIT, action, done);
        });
        choices.addView(keepPlaying,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams stopParams =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        stopParams.leftMargin = PocketUi.dp(activity, PocketUi.SPACE_2);
        choices.addView(stopGame, stopParams);
        area.addView(choices);
        keepPlaying.requestFocus();
    }

    private static PocketUi.Setting menuRow(Game activity, String icon, String title,
            boolean chevron, View.OnClickListener listener) {
        PocketUi.Setting row = PocketUi.setting(activity, icon, title, listener);
        if (chevron) row.chevron(activity);
        neutralizeIcon(activity, row);
        row.view.setContentDescription(title);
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
