package io.github.pocketnative;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

/** A responsive game overview and area hub; all routing and game policy remain host-owned. */
final class GamePage {
    /** Peanuts Graphics: Picture + Speed (layout and frame-cap) in one area. */
    static final String AREA_GRAPHICS = "graphics";
    /** @deprecated Prefer {@link #AREA_GRAPHICS}; kept for older route callers. */
    static final String AREA_DISPLAY = AREA_GRAPHICS;
    /** @deprecated Prefer {@link #AREA_GRAPHICS}; kept for older route callers. */
    static final String AREA_PERFORMANCE = AREA_GRAPHICS;
    static final String AREA_PROFILE_OPTIONS = "profile-options";
    static final String AREA_CONTROLS = "controls";
    static final String AREA_SAVES = "saves";
    static final String AREA_FILES = "files";
    static final String AREA_HELP = "help";
    static final String AREA_ADVANCED = "advanced";

    interface Callbacks {
        void onPrimaryAction(String gameId);
        void onAreaSelected(String gameId, String areaId);
        /** Rebuild / retry this pack (same as Build when not ready). */
        void onRebuild(String gameId);
        /**
         * Update this pack with the running Pocket Native version (outdated builds).
         * Host may no-op when already up to date.
         */
        void onUpdateGame(String gameId);
        void onGameSettings(String gameId);
        void onGameFolders(String gameId);
        void onManageSave(String gameId);
        void onMoveGame(String gameId);
        void onHelpAndReport(String gameId);
        void onPinShortcut(String gameId);
        void onClose();
    }

    static final class Model {
        final String id;
        final String title;
        final String fileSize;
        final String launchStatus;
        final String location;
        final String buildStatus;
        final String iconPath;
        final boolean ready;
        final boolean building;
        final int buildPercent;
        final boolean buildIndeterminate;
        final String buildDetail;
        /** True when built with an older Pocket Native and an Update setting should run. */
        final boolean updateAvailable;
        final String updateStatus;
        final boolean settingsEnabled;
        final boolean foldersEnabled;
        final boolean moveEnabled;

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, boolean ready, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled) {
            this(id, title, fileSize, launchStatus, location, buildStatus, ready, false, -1, false,
                    "", false, buildStatus, settingsEnabled, foldersEnabled, moveEnabled, null);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, boolean ready, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath) {
            this(id, title, fileSize, launchStatus, location, buildStatus, ready, false, -1, false,
                    "", false, buildStatus, settingsEnabled, foldersEnabled, moveEnabled, iconPath);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, boolean ready, boolean building, int buildPercent,
                boolean buildIndeterminate, String buildDetail, boolean settingsEnabled,
                boolean foldersEnabled, boolean moveEnabled, String iconPath) {
            this(id, title, fileSize, launchStatus, location, buildStatus, ready, building,
                    buildPercent, buildIndeterminate, buildDetail, false, buildStatus,
                    settingsEnabled, foldersEnabled, moveEnabled, iconPath);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, boolean ready, boolean building, int buildPercent,
                boolean buildIndeterminate, String buildDetail, boolean updateAvailable,
                String updateStatus, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath) {
            this.id = required(id);
            this.title = required(title);
            this.fileSize = or(fileSize, "Unknown");
            this.launchStatus = or(launchStatus, ready ? "Ready to play" : "Build needed");
            this.location = or(location, "Unknown");
            this.buildStatus = or(buildStatus, "Build version not recorded");
            this.ready = ready;
            this.building = building;
            this.buildPercent = buildPercent;
            this.buildIndeterminate = buildIndeterminate;
            this.buildDetail = or(buildDetail, "");
            this.updateAvailable = updateAvailable;
            this.updateStatus = or(updateStatus, this.buildStatus);
            this.settingsEnabled = settingsEnabled;
            this.foldersEnabled = foldersEnabled;
            this.moveEnabled = moveEnabled;
            this.iconPath = iconPath;
        }
    }

    private static final class Area {
        final String id;
        final String title;
        final String description;
        final String emoji;
        final boolean settings;
        final boolean needsFiles;

        Area(String id, String title, String description, String emoji, boolean settings,
                boolean needsFiles) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.emoji = emoji;
            this.settings = settings;
            this.needsFiles = needsFiles;
        }
    }

    private static final Area[] AREAS = {
        new Area(AREA_GRAPHICS, "Graphics", "Picture and speed for this game.", "picture", true,
                false),
        new Area(AREA_PROFILE_OPTIONS, "Game options", "This game's profile and overrides.",
                "game", true, false),
        new Area(AREA_CONTROLS, "Controls", "Touch controls and game input options.", "controller",
                true, false),
        new Area(AREA_SAVES, "Saves", "Manage this game's saved data.", "saves", false, false),
        new Area(AREA_FILES, "Files", "Game, save, and build data folders.", "storage", false, true),
        new Area(AREA_HELP, "Help", "Game logs, diagnostics, and report.", "info", false, false),
        new Area(AREA_ADVANCED, "Advanced", "Advanced per-game settings.", "settings", true, false)
    };

    private GamePage() {
    }

    static View create(Context context, Model model, Callbacks callbacks) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout page = PocketUi.page(context);
        page.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean wide = context.getResources().getConfiguration().screenWidthDp >= 600;
        // Back + title live in the Launcher bar; overview keeps the cover/name (no second header/Close).
        page.addView(overview(context, model, callbacks, wide));
        page.addView(PocketUi.section(context, "Game areas"),
                PocketUi.gapTop(context, PocketUi.SECTION_GAP));
        page.addView(areaHub(context, model, callbacks, wide),
                PocketUi.gapTop(context, PocketUi.SPACE_2));

        // Peanuts GameSheet-style setting rows: Build / Update live here, not a checkbox queue.
        page.addView(PocketUi.section(context, "Game settings"),
                PocketUi.gapTop(context, PocketUi.SECTION_GAP));
        page.addView(buildSettings(context, model, callbacks),
                PocketUi.gapTop(context, PocketUi.SPACE_2));

        page.addView(PocketUi.button(context, "Pin shortcut", PocketUi.Kind.QUIET,
                view -> callbacks.onPinShortcut(model.id)),
                PocketUi.gapTop(context, PocketUi.GAP));
        scroll.addView(page);
        return scroll;
    }

    /** Build, Update, and Move as Setting rows (not a separate Build page or action card). */
    private static View buildSettings(Context context, Model model, Callbacks callbacks) {
        LinearLayout card = PocketUi.listCard(context);
        boolean idle = !model.building;
        String buildValue = model.building
                ? (model.buildDetail.isEmpty() ? "Building… progress is on the cover."
                        : model.buildDetail)
                : model.ready ? "Rebuild with this Pocket Native version"
                : "Compile this pack on the device";
        PocketUi.Setting build = PocketUi.setting(context, "build",
                model.building ? "Building" : model.ready ? "Rebuild" : "Build",
                view -> {
                    if (callbacks == null || !idle) return;
                    if (model.ready) callbacks.onRebuild(model.id);
                    else callbacks.onPrimaryAction(model.id);
                }).value(buildValue);
        if (idle) build.chevron(context);
        build.view.setEnabled(idle);
        build.view.setAlpha(idle ? 1f : 0.55f);
        card.addView(build.view);

        String updateValue = model.building
                ? "Wait for the current build to finish"
                : model.updateStatus;
        boolean canUpdate = idle && model.ready && model.updateAvailable;
        PocketUi.Setting update = PocketUi.setting(context, "download", "Update game",
                view -> {
                    if (callbacks != null && canUpdate) callbacks.onUpdateGame(model.id);
                }).value(updateValue);
        if (canUpdate) update.chevron(context);
        update.view.setEnabled(canUpdate);
        update.view.setAlpha(canUpdate || !idle ? (canUpdate ? 1f : 0.55f)
                : (model.ready ? 0.75f : 0.55f));
        card.addView(update.view);

        PocketUi.Setting move = PocketUi.setting(context, "external", "Move game",
                view -> {
                    if (callbacks != null && model.moveEnabled && idle) {
                        callbacks.onMoveGame(model.id);
                    }
                }).value("Copy this pack to another volume").chevron(context);
        move.view.setEnabled(model.moveEnabled && idle);
        move.view.setAlpha(model.moveEnabled && idle ? 1f : 0.55f);
        card.addView(move.view);
        return card;
    }

    private static View overview(Context context, Model model, Callbacks callbacks, boolean wide) {
        LinearLayout overview = PocketUi.card(context);
        if (wide) {
            overview.setOrientation(LinearLayout.HORIZONTAL);
            overview.setGravity(Gravity.CENTER_VERTICAL);
        }
        TextView cover = PocketUi.tile(context, model.title, wide ? 112 : 120);
        Bitmap bitmap = model.iconPath == null ? null : BitmapFactory.decodeFile(model.iconPath);
        if (bitmap != null) PocketUi.tileIcon(cover, bitmap);
        if (wide) {
            LinearLayout.LayoutParams coverParams = new LinearLayout.LayoutParams(
                    PocketUi.dp(context, 112), PocketUi.dp(context, 112));
            coverParams.rightMargin = PocketUi.dp(context, PocketUi.SPACE_5);
            overview.addView(cover, coverParams);
        } else {
            LinearLayout coverRow = PocketUi.row(context);
            coverRow.setGravity(Gravity.CENTER);
            coverRow.addView(cover);
            overview.addView(coverRow, PocketUi.fill());
        }

        LinearLayout details = new LinearLayout(context);
        details.setOrientation(LinearLayout.VERTICAL);
        // Game title is the Launcher bar heading; overview shows id + status only.
        details.addView(PocketUi.small(context, "Title ID  ·  " + model.id));
        int readinessColor = model.building
                ? PocketUi.accentColor(context)
                : (model.ready ? PocketUi.leafColor(context) : PocketUi.accentColor(context));
        TextView readiness = PocketUi.status(context, model.launchStatus, readinessColor);
        details.addView(readiness, PocketUi.gapTop(context, PocketUi.SPACE_2));
        if (model.building) {
            ProgressBar strip = Strip.card(context);
            strip.setMax(100);
            strip.setIndeterminate(model.buildIndeterminate || model.buildPercent < 0);
            if (!strip.isIndeterminate()) {
                strip.setProgress(Math.max(0, Math.min(100, model.buildPercent)));
            }
            details.addView(strip, PocketUi.gapTop(context, PocketUi.SPACE_2));
            if (!model.buildDetail.isEmpty()) {
                details.addView(PocketUi.small(context, model.buildDetail),
                        PocketUi.gapTop(context, PocketUi.SPACE_1));
            }
            if (!model.buildIndeterminate && model.buildPercent >= 0) {
                details.addView(PocketUi.small(context, model.buildPercent + " %"),
                        PocketUi.gapTop(context, PocketUi.SPACE_1));
            }
        }
        details.addView(PocketUi.chip(context, "Build · " + model.buildStatus),
                PocketUi.gapTop(context, PocketUi.SPACE_2));
        details.addView(PocketUi.chip(context, "Storage · " + model.location),
                PocketUi.gapTop(context, PocketUi.SPACE_1));
        details.addView(PocketUi.chip(context, "Game file · " + model.fileSize),
                PocketUi.gapTop(context, PocketUi.SPACE_1));
        LinearLayout.LayoutParams detailsParams = wide
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1)
                : PocketUi.fill();
        if (!wide) detailsParams.topMargin = PocketUi.dp(context, PocketUi.GAP);
        overview.addView(details, detailsParams);

        String primaryLabel = model.building ? "Building…"
                : model.ready ? "Play" : "Build";
        String primaryIcon = model.ready && !model.building ? "ic_play" : "ic_build";
        PocketUi.Action primary = PocketUi.action(context, primaryIcon, primaryLabel,
                PocketUi.Kind.PRIMARY, view -> callbacks.onPrimaryAction(model.id));
        primary.setEnabled(!model.building);
        details.addView(primary, PocketUi.gapTop(context, PocketUi.GAP));
        return overview;
    }

    private static View areaHub(Context context, Model model, Callbacks callbacks, boolean wide) {
        LinearLayout hub = new LinearLayout(context);
        hub.setOrientation(LinearLayout.VERTICAL);
        if (!wide) {
            LinearLayout card = PocketUi.listCard(context);
            for (Area area : AREAS) {
                card.addView(areaRow(context, model, callbacks, area));
            }
            hub.addView(card, PocketUi.fill());
            return hub;
        }
        for (int i = 0; i < AREAS.length; i += 2) {
            LinearLayout row = PocketUi.row(context);
            row.setGravity(Gravity.TOP);
            LinearLayout left = PocketUi.listCard(context);
            left.addView(areaRow(context, model, callbacks, AREAS[i]));
            LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            leftParams.rightMargin = PocketUi.dp(context, PocketUi.SPACE_2);
            row.addView(left, leftParams);
            if (i + 1 < AREAS.length) {
                LinearLayout right = PocketUi.listCard(context);
                right.addView(areaRow(context, model, callbacks, AREAS[i + 1]));
                row.addView(right, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            } else {
                row.addView(new View(context), new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            }
            hub.addView(row, PocketUi.gapBottom(context, PocketUi.SPACE_2));
        }
        return hub;
    }

    private static View areaRow(Context context, Model model, Callbacks callbacks, Area area) {
        boolean enabled = areaEnabled(model, area);
        PocketUi.Setting row = PocketUi.setting(context, area.emoji, area.title, view -> {
            if (callbacks != null && enabled) callbacks.onAreaSelected(model.id, area.id);
        }).chevron(context).value(area.description);
        row.view.setEnabled(enabled);
        row.view.setAlpha(enabled ? 1f : 0.55f);
        row.view.setContentDescription(area.title + ". " + area.description
                + (enabled ? "" : " Unavailable while the game is running."));
        row.view.setOnKeyListener((view, keyCode, event) -> {
            if ((keyCode == KeyEvent.KEYCODE_BUTTON_A || keyCode == KeyEvent.KEYCODE_ENTER
                    || keyCode == KeyEvent.KEYCODE_DPAD_CENTER)
                    && event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                return view.performClick();
            }
            return false;
        });
        return row.view;
    }

    private static boolean areaEnabled(Model model, Area area) {
        if (area.settings) return model.settingsEnabled;
        if (area.needsFiles) return model.foldersEnabled;
        if (AREA_SAVES.equals(area.id)) return model.settingsEnabled;
        return true;
    }

    private static String required(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("game id and title are required");
        }
        return value;
    }

    private static String or(String value, String fallback) {
        return value == null || value.isEmpty() ? fallback : value;
    }
}
