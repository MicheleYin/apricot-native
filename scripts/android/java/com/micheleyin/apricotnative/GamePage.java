package com.micheleyin.apricotnative;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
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
        /** Rebuild this title with the current Apricot Native (first build, retry, or Update). */
        void onRebuild(String gameId);
        /** Rebuild because this pack was built with an older Apricot Native. */
        void onUpdate(String gameId);
        /** Drop compiled code / build stamp so Build runs clean again (saves stay). */
        void onClearBuild(String gameId);
        /** Hide from the library, optionally deleting the pack folder. */
        void onRemoveFromLibrary(String gameId);
        void onGameSettings(String gameId);
        void onGameFolders(String gameId);
        void onManageSave(String gameId);
        void onMoveGame(String gameId);
        void onHelpAndReport(String gameId);
        void onPinShortcut(String gameId);
        void onClose();
        /** Open Builds while this title is compiling (live strip / status). */
        default void onOpenBuilds(String gameId) {}
    }

    static final class Model {
        final String id;
        final String title;
        final String fileSize;
        final String launchStatus;
        final String location;
        final String buildStatus;
        final String updateStatus;
        /** Base dump / pack ROM status line. */
        final String contentBase;
        /** Baked or pending title-update status line. */
        final String contentGameUpdate;
        /** DLC found/not-applied status line. */
        final String contentDlc;
        final String iconPath;
        final boolean ready;
        final boolean building;
        final boolean updateAvailable;
        final int buildPercent;
        final boolean buildIndeterminate;
        final String buildDetail;
        final boolean settingsEnabled;
        final boolean foldersEnabled;
        final boolean moveEnabled;

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, boolean ready, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled) {
            this(id, title, fileSize, launchStatus, location, buildStatus, buildStatus,
                    "Present", "None", "None · DLC is not applied yet",
                    ready, false, false, -1, false, "", settingsEnabled, foldersEnabled,
                    moveEnabled, null);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, boolean ready, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath) {
            this(id, title, fileSize, launchStatus, location, buildStatus, buildStatus,
                    "Present", "None", "None · DLC is not applied yet",
                    ready, false, false, -1, false, "", settingsEnabled, foldersEnabled,
                    moveEnabled, iconPath);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, String updateStatus, boolean ready, boolean building,
                boolean updateAvailable, int buildPercent, boolean buildIndeterminate,
                String buildDetail, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath) {
            this(id, title, fileSize, launchStatus, location, buildStatus, updateStatus,
                    "Present", "None", "None · DLC is not applied yet",
                    ready, building, updateAvailable, buildPercent, buildIndeterminate,
                    buildDetail, settingsEnabled, foldersEnabled, moveEnabled, iconPath);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, String updateStatus, String contentBase,
                String contentGameUpdate, String contentDlc, boolean ready, boolean building,
                boolean updateAvailable, int buildPercent, boolean buildIndeterminate,
                String buildDetail, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath) {
            this.id = required(id);
            this.title = required(title);
            this.fileSize = or(fileSize, "Unknown");
            this.launchStatus = or(launchStatus, ready ? "Ready to play" : "Build needed");
            this.location = or(location, "Unknown");
            this.buildStatus = or(buildStatus, "Build version not recorded");
            this.updateStatus = or(updateStatus, this.buildStatus);
            this.contentBase = or(contentBase, "Present");
            this.contentGameUpdate = or(contentGameUpdate, "None");
            this.contentDlc = or(contentDlc, "None · DLC is not applied yet");
            this.ready = ready;
            this.building = building;
            this.updateAvailable = updateAvailable;
            this.buildPercent = buildPercent;
            this.buildIndeterminate = buildIndeterminate;
            this.buildDetail = or(buildDetail, "");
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
        new Area(AREA_SAVES, "Saves",
                "Export, import, or clear this game's save, and choose its save folder.",
                "saves", false, false),
        new Area(AREA_FILES, "Files", "Game, save, and build data folders.", "storage", false, true),
        new Area(AREA_HELP, "Help", "Game logs, diagnostics, and report.", "info", false, false),
        new Area(AREA_ADVANCED, "Advanced",
                "Per-game advanced overrides. Without an override, Settings › Advanced applies.",
                "settings", true, false)
    };

    /** Tag on the primary Play / Build action for Y-to-Play (Peanuts GamePage.playKey). */
    static final Object PLAY_TAG = new Object();
    private static final Object BUILD_STATUS_TAG = new Object();
    private static final Object BUILD_STRIP_TAG = new Object();
    private static final Object BUILD_DETAIL_TAG = new Object();
    private static final Object BUILD_PERCENT_TAG = new Object();

    private GamePage() {
    }

    /**
     * Update in-progress build chrome without recreating the page (which would
     * re-decode {@code icon.png} and flash the cover).
     * @return false when the overview has no live-build views (caller should rebuild).
     */
    static boolean updateLiveBuild(View root, String status, String detail, int percent,
            boolean indeterminate) {
        if (root == null) return false;
        TextView readiness = findTagged(root, BUILD_STATUS_TAG);
        ProgressBar strip = findTaggedProgress(root, BUILD_STRIP_TAG);
        if (readiness == null || strip == null) return false;
        PocketUi.status(readiness, status, PocketUi.accentColor(root.getContext()));
        strip.setVisibility(View.VISIBLE);
        strip.setIndeterminate(indeterminate);
        if (!indeterminate) {
            strip.setMax(100);
            strip.setProgress(Math.max(0, Math.min(100, percent)));
        }
        TextView detailView = findTagged(root, BUILD_DETAIL_TAG);
        if (detailView != null) {
            String text = detail == null || detail.isEmpty() ? status : detail;
            detailView.setText(text);
            detailView.setVisibility(View.VISIBLE);
        }
        TextView percentView = findTagged(root, BUILD_PERCENT_TAG);
        if (percentView != null) {
            if (!indeterminate && percent >= 0) {
                percentView.setText(percent + " %");
                percentView.setVisibility(View.VISIBLE);
            } else {
                percentView.setVisibility(View.GONE);
            }
        }
        return true;
    }

    private static TextView findTagged(View root, Object tag) {
        if (root == null) return null;
        if (tag.equals(root.getTag()) && root instanceof TextView) return (TextView) root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTagged(group.getChildAt(i), tag);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static ProgressBar findTaggedProgress(View root, Object tag) {
        if (root == null) return null;
        if (tag.equals(root.getTag()) && root instanceof ProgressBar) return (ProgressBar) root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                ProgressBar found = findTaggedProgress(group.getChildAt(i), tag);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Area ids in hub order (for L1 / R1 stepping). */
    static String[] areaIds() {
        String[] ids = new String[AREAS.length];
        for (int i = 0; i < AREAS.length; i++) ids[i] = AREAS[i].id;
        return ids;
    }

    /**
     * Next area after {@code current} by {@code delta} (±1). Returns null when
     * {@code current} is unknown. Peanuts {@code GamePage.step}.
     */
    static String stepArea(String current, int delta) {
        if (current == null || delta == 0) return null;
        int index = -1;
        for (int i = 0; i < AREAS.length; i++) {
            if (AREAS[i].id.equals(current)) {
                index = i;
                break;
            }
        }
        if (index < 0) return null;
        int next = index + delta;
        if (next < 0 || next >= AREAS.length) return AREAS[index].id;
        return AREAS[next].id;
    }

    static String areaTitle(String areaId) {
        for (Area area : AREAS) {
            if (area.id.equals(areaId)) return area.title;
        }
        return areaId == null ? "" : areaId;
    }

    static String areaDescription(String areaId) {
        for (Area area : AREAS) {
            if (area.id.equals(areaId)) return area.description;
        }
        return "";
    }

    static View create(Context context, Model model, Callbacks callbacks) {
        LinearLayout shell = new LinearLayout(context);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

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

        page.addView(PocketUi.section(context, "Build settings"),
                PocketUi.gapTop(context, PocketUi.SECTION_GAP));
        page.addView(buildSettings(context, model, callbacks),
                PocketUi.gapTop(context, PocketUi.SPACE_2));

        page.addView(PocketUi.section(context, "Game actions"),
                PocketUi.gapTop(context, PocketUi.SECTION_GAP));
        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        View move = PocketUi.button(context, "Move game to another volume", PocketUi.Kind.TONAL,
                view -> callbacks.onMoveGame(model.id));
        move.setEnabled(model.moveEnabled && !model.building);
        actions.addView(move, actionParams(context, wide));
        page.addView(actions, PocketUi.gapTop(context, PocketUi.SPACE_2));

        page.addView(PocketUi.button(context, "Pin shortcut", PocketUi.Kind.QUIET,
                view -> callbacks.onPinShortcut(model.id)),
                PocketUi.gapTop(context, PocketUi.GAP));
        Button remove = PocketUi.button(context, "Remove from list", PocketUi.Kind.DANGER,
                view -> callbacks.onRemoveFromLibrary(model.id));
        remove.setEnabled(!model.building);
        page.addView(remove, PocketUi.gapTop(context, PocketUi.GAP));
        scroll.addView(page);
        shell.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        if (Pads.connected(context)) {
            LinearLayout keyBar = new LinearLayout(context);
            keyBar.setOrientation(LinearLayout.HORIZONTAL);
            keyBar.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            keyBar.setMinimumHeight(PocketUi.dp(context, 40));
            keyBar.setBackground(PocketUi.keyBarLine(context));
            String primaryLabel = model.building ? "Building…"
                    : model.ready ? "Play" : "Build";
            keyBar.addView(PocketUi.keyHint(context, "Y", primaryLabel, () -> {
                if (callbacks != null && !model.building) callbacks.onPrimaryAction(model.id);
            }, model.ready && !model.building), PocketUi.wrap());
            keyBar.addView(PocketUi.keyHint(context, "B", "Close", () -> {
                if (callbacks != null) callbacks.onClose();
            }, false), PocketUi.wrap());
            LinearLayout.LayoutParams keyParams = PocketUi.fill();
            keyParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
            shell.addView(keyBar, keyParams);
        }
        return shell;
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
        readiness.setTag(BUILD_STATUS_TAG);
        details.addView(readiness, PocketUi.gapTop(context, PocketUi.SPACE_2));
        if (model.building) {
            ProgressBar strip = Strip.card(context);
            strip.setTag(BUILD_STRIP_TAG);
            strip.setMax(100);
            strip.setIndeterminate(model.buildIndeterminate || model.buildPercent < 0);
            if (!strip.isIndeterminate()) {
                strip.setProgress(Math.max(0, Math.min(100, model.buildPercent)));
            }
            strip.setOnClickListener(v -> {
                if (callbacks != null) callbacks.onOpenBuilds(model.id);
            });
            details.addView(strip, PocketUi.gapTop(context, PocketUi.SPACE_2));
            TextView detail = PocketUi.small(context,
                    model.buildDetail.isEmpty() ? model.launchStatus : model.buildDetail);
            detail.setTag(BUILD_DETAIL_TAG);
            detail.setOnClickListener(v -> {
                if (callbacks != null) callbacks.onOpenBuilds(model.id);
            });
            details.addView(detail, PocketUi.gapTop(context, PocketUi.SPACE_1));
            TextView percent = PocketUi.small(context,
                    !model.buildIndeterminate && model.buildPercent >= 0
                            ? model.buildPercent + " %" : "");
            percent.setTag(BUILD_PERCENT_TAG);
            percent.setVisibility(!model.buildIndeterminate && model.buildPercent >= 0
                    ? View.VISIBLE : View.GONE);
            details.addView(percent, PocketUi.gapTop(context, PocketUi.SPACE_1));
            PocketUi.Action openBuilds = PocketUi.action(context, "ic_build", "Open Builds",
                    PocketUi.Kind.TONAL, v -> {
                        if (callbacks != null) callbacks.onOpenBuilds(model.id);
                    });
            details.addView(openBuilds, PocketUi.gapTop(context, PocketUi.SPACE_2));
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
        primary.setTag(PLAY_TAG);
        primary.setContentDescription(primaryLabel
                + (model.ready && !model.building ? ". Press Y on a controller to play." : ""));
        details.addView(primary, PocketUi.gapTop(context, PocketUi.GAP));
        return overview;
    }

    /**
     * Per-game Build settings: Base / Game update / DLC status, then App version
     * (rebuild when stamped with an older Apricot Native). Build / Rebuild stays
     * the primary compile action.
     */
    private static View buildSettings(Context context, Model model, Callbacks callbacks) {
        LinearLayout card = PocketUi.listCard(context);
        boolean canAct = !model.building;
        card.addView(PocketUi.setting(context, "cartridge", "Base", null)
                .value(model.contentBase).view);
        card.addView(PocketUi.setting(context, "download", "Game update", null)
                .value(model.contentGameUpdate).view,
                PocketUi.gapTop(context, PocketUi.SPACE_2));
        card.addView(PocketUi.setting(context, "package", "DLC", null)
                .value(model.contentDlc).view,
                PocketUi.gapTop(context, PocketUi.SPACE_2));

        PocketUi.Setting appVersion = PocketUi.setting(context, "update", "App version", view -> {
            if (canAct && model.updateAvailable && callbacks != null) {
                callbacks.onUpdate(model.id);
            }
        }).value(model.updateStatus);
        if (model.updateAvailable && canAct) {
            appVersion.chevron(context);
        }
        appVersion.view.setEnabled(canAct && model.updateAvailable);
        appVersion.view.setAlpha(canAct && model.updateAvailable ? 1f : 0.7f);
        appVersion.view.setContentDescription(model.updateAvailable
                ? "App version. " + model.updateStatus + ". Rebuild with this Apricot Native."
                : "App version. " + model.updateStatus);
        card.addView(appVersion.view, PocketUi.gapTop(context, PocketUi.SPACE_2));

        String buildLabel = model.building ? "Building…"
                : model.ready ? "Rebuild" : "Build";
        PocketUi.Action build = PocketUi.action(context, "ic_build", buildLabel,
                model.ready ? PocketUi.Kind.TONAL : PocketUi.Kind.PRIMARY,
                view -> {
                    if (callbacks != null) callbacks.onRebuild(model.id);
                });
        build.setEnabled(canAct);
        LinearLayout.LayoutParams buildParams = PocketUi.fill();
        buildParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        card.addView(build, buildParams);
        Button clear = PocketUi.button(context, "Clear build", PocketUi.Kind.QUIET, view -> {
            if (callbacks != null) callbacks.onClearBuild(model.id);
        });
        clear.setEnabled(canAct);
        LinearLayout.LayoutParams clearParams = PocketUi.fill();
        clearParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        card.addView(clear, clearParams);
        if (!model.building) {
            card.addView(PocketUi.small(context, model.ready
                    ? "Game update and DLC show what this pack baked or found. App version rebuilds the pack with the current Apricot Native. Clear build drops the compiled code; saves stay."
                    : "Build compiles this title on the device. Progress stays on the cover and in the notification."),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        return card;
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

    private static LinearLayout.LayoutParams actionParams(Context context, boolean wide) {
        LinearLayout.LayoutParams params = wide
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1)
                : PocketUi.fill();
        params.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        if (wide) params.rightMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        return params;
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
