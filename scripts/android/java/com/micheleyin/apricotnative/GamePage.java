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

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A responsive game overview and area hub; all routing and game policy remain host-owned. */
final class GamePage {
    /** Peanuts Graphics: Picture + Speed (layout and frame-cap) in one area. */
    static final String AREA_GRAPHICS = GameAreas3ds.GRAPHICS;
    /** @deprecated Prefer {@link #AREA_GRAPHICS}; kept for older route callers. */
    static final String AREA_DISPLAY = AREA_GRAPHICS;
    /** @deprecated Prefer {@link #AREA_GRAPHICS}; kept for older route callers. */
    static final String AREA_PERFORMANCE = AREA_GRAPHICS;
    static final String AREA_PROFILE_OPTIONS = GameAreas3ds.OPTIONS;
    static final String AREA_CONTROLS = GameAreas3ds.CONTROLS;
    static final String AREA_AMIIBO = GameAreas3ds.AMIIBO;
    static final String AREA_SAVES = GameAreas3ds.SAVES;
    static final String AREA_CONTENT = GameAreas3ds.CONTENT;
    static final String AREA_MULTIPLAYER = GameAreas3ds.MULTIPLAYER;
    static final String AREA_BUILD = GameAreas3ds.BUILD;
    static final String AREA_FILES = GameAreas3ds.FILES;
    static final String AREA_HELP = GameAreas3ds.HELP;
    static final String AREA_ADVANCED = GameAreas3ds.ADVANCED;
    /** The ScrollView this page scrolls, matching Settings {@code contentScroll}. */
    private static final String PAGE_SCROLL_TAG = "game-page-scroll";

    enum FolderTarget { GAME, SAVE, BUILD }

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
        void onSelectFolder(String gameId, FolderTarget target);
        void onResetFolders(String gameId);
        void onManageSave(String gameId);
        void onMoveGame(String gameId);
        void onDeleteOriginalDump(String gameId);
        void onHelpAndReport(String gameId);
        void onPinShortcut(String gameId);
        void onClose();
        /** Open Builds while this title is compiling (live strip / status). */
        default void onOpenBuilds(String gameId) {}
        default void onAreaFocused(String gameId, String areaId) {}
        default void onPlayFocused(String gameId) {}
        default void onActionFocused(String gameId, String actionId) {}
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
        final Map<String, String> areaSummaries;
        final boolean originalDumpAvailable;
        final long lastPlayed;
        final long playTime;

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, boolean ready, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled) {
            this(id, title, fileSize, launchStatus, location, buildStatus, buildStatus,
                    "Present", "None", "None found",
                    ready, false, false, -1, false, "", settingsEnabled, foldersEnabled,
                    moveEnabled, null);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, boolean ready, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath) {
            this(id, title, fileSize, launchStatus, location, buildStatus, buildStatus,
                    "Present", "None", "None found",
                    ready, false, false, -1, false, "", settingsEnabled, foldersEnabled,
                    moveEnabled, iconPath);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, String updateStatus, boolean ready, boolean building,
                boolean updateAvailable, int buildPercent, boolean buildIndeterminate,
                String buildDetail, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath) {
            this(id, title, fileSize, launchStatus, location, buildStatus, updateStatus,
                    "Present", "None", "None found",
                    ready, building, updateAvailable, buildPercent, buildIndeterminate,
                    buildDetail, settingsEnabled, foldersEnabled, moveEnabled, iconPath);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, String updateStatus, String contentBase,
                String contentGameUpdate, String contentDlc, boolean ready, boolean building,
                boolean updateAvailable, int buildPercent, boolean buildIndeterminate,
                String buildDetail, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath) {
            this(id, title, fileSize, launchStatus, location, buildStatus, updateStatus,
                    contentBase, contentGameUpdate, contentDlc, ready, building,
                    updateAvailable, buildPercent, buildIndeterminate, buildDetail,
                    settingsEnabled, foldersEnabled, moveEnabled, iconPath,
                    Collections.emptyMap());
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, String updateStatus, String contentBase,
                String contentGameUpdate, String contentDlc, boolean ready, boolean building,
                boolean updateAvailable, int buildPercent, boolean buildIndeterminate,
                String buildDetail, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath, Map<String, String> areaSummaries) {
            this(id, title, fileSize, launchStatus, location, buildStatus, updateStatus,
                    contentBase, contentGameUpdate, contentDlc, ready, building,
                    updateAvailable, buildPercent, buildIndeterminate, buildDetail,
                    settingsEnabled, foldersEnabled, moveEnabled, iconPath, areaSummaries,
                    false);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, String updateStatus, String contentBase,
                String contentGameUpdate, String contentDlc, boolean ready, boolean building,
                boolean updateAvailable, int buildPercent, boolean buildIndeterminate,
                String buildDetail, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath, Map<String, String> areaSummaries,
                boolean originalDumpAvailable) {
            this(id, title, fileSize, launchStatus, location, buildStatus, updateStatus,
                    contentBase, contentGameUpdate, contentDlc, ready, building,
                    updateAvailable, buildPercent, buildIndeterminate, buildDetail,
                    settingsEnabled, foldersEnabled, moveEnabled, iconPath, areaSummaries,
                    originalDumpAvailable, 0, 0);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, String updateStatus, String contentBase,
                String contentGameUpdate, String contentDlc, boolean ready, boolean building,
                boolean updateAvailable, int buildPercent, boolean buildIndeterminate,
                String buildDetail, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath, Map<String, String> areaSummaries,
                boolean originalDumpAvailable, long lastPlayed, long playTime) {
            this.id = required(id);
            this.title = required(title);
            this.fileSize = or(fileSize, "Unknown");
            this.launchStatus = or(launchStatus, ready ? "Ready to play" : "Build needed");
            this.location = or(location, "Unknown");
            this.buildStatus = or(buildStatus, "Build version not recorded");
            this.updateStatus = or(updateStatus, this.buildStatus);
            this.contentBase = or(contentBase, "Present");
            this.contentGameUpdate = or(contentGameUpdate, "None");
            this.contentDlc = or(contentDlc, "None found");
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
            this.areaSummaries = Collections.unmodifiableMap(new HashMap<>(
                    areaSummaries == null ? Collections.emptyMap() : areaSummaries));
            this.originalDumpAvailable = originalDumpAvailable;
            this.lastPlayed = Math.max(0, lastPlayed);
            this.playTime = Math.max(0, playTime);
        }
    }

    /** Tag on the primary Play / Build action for Y-to-Play (Peanuts GamePage.playKey). */
    static final Object PLAY_TAG = new Object();
    private static final Object AREA_CONTENT_TAG = new Object();
    private static final Object AREA_HEADER_TAG = new Object();
    private static final Object BUILD_STATUS_TAG = new Object();
    private static final Object BUILD_STRIP_TAG = new Object();
    private static final Object BUILD_DETAIL_TAG = new Object();
    private static final Object BUILD_PERCENT_TAG = new Object();
    private static final Object BUILD_AREA_SUMMARY_TAG = new Object();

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
        TextView areaSummary = findTagged(root, BUILD_AREA_SUMMARY_TAG);
        if (areaSummary != null) {
            areaSummary.setText(detail == null || detail.isEmpty() ? status : detail);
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
        return GameAreas3ds.ids();
    }

    /**
     * Next area after {@code current} by {@code delta} (±1). Returns null when
     * {@code current} is unknown. Peanuts {@code GamePage.step}.
     */
    static String stepArea(String current, int delta) {
        return GameAreas3ds.step(current, delta);
    }

    static String areaTitle(String areaId) {
        GameAreas3ds.Area area = GameAreas3ds.area(areaId);
        return area == null ? (areaId == null ? "" : areaId) : area.title;
    }

    static String areaDescription(String areaId) {
        GameAreas3ds.Area area = GameAreas3ds.area(areaId);
        return area == null ? "" : area.line;
    }

    static View create(Context context, Model model, Callbacks callbacks) {
        LinearLayout shell = new LinearLayout(context);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        shell.setTag(overviewTag(model.id));

        boolean wide = context.getResources().getConfiguration().screenWidthDp >= 600;
        Runnable onClose = callbacks == null ? null : callbacks::onClose;
        if (wide) {
            LinearLayout contentRow = new LinearLayout(context);
            contentRow.setOrientation(LinearLayout.HORIZONTAL);
            shell.addView(contentRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
            contentRow.addView(overviewPanel(context, model, callbacks, onClose),
                    new LinearLayout.LayoutParams(PocketUi.dp(context, 210),
                            ViewGroup.LayoutParams.MATCH_PARENT));
            ScrollView scroll = pageScrollView(context);
            LinearLayout pane = PocketUi.page(context);
            pane.setPadding(pane.getPaddingLeft(), pane.getPaddingTop(),
                    pane.getPaddingRight(), 0);
            pane.addView(PocketUi.section(context, "Game areas"));
            pane.addView(areaHub(context, model, callbacks, true),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
            scroll.addView(pane);
            PocketUi.padBottomForSystemBars(scroll, PocketUi.PAGE_BOTTOM);
            contentRow.addView(scroll, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1));
        } else {
            ScrollView scroll = pageScrollView(context);
            LinearLayout page = PocketUi.page(context);
            page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                    page.getPaddingRight(), 0);
            page.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout backRow = PocketUi.row(context);
            backRow.setMinimumHeight(PocketUi.dp(context, 48));
            if (onClose != null) {
                backRow.addView(PocketUi.back(context, view -> onClose.run()),
                        new LinearLayout.LayoutParams(PocketUi.dp(context, 44),
                                PocketUi.dp(context, 44)));
            }
            page.addView(backRow);
            page.addView(overview(context, model, callbacks, false));
            page.addView(PocketUi.section(context, "Game areas"),
                    PocketUi.gapTop(context, PocketUi.SECTION_GAP));
            page.addView(areaHub(context, model, callbacks, false),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
            scroll.addView(page);
            PocketUi.padBottomForSystemBars(scroll, PocketUi.PAGE_BOTTOM);
            shell.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }

        return shell;
    }

    static String overviewTag(String gameId) {
        return "game-overview:" + (gameId == null ? "" : gameId);
    }

    /** The page's ScrollView, so a rebuild can put the scroll and focus back. */
    static ScrollView pageScroll(View root) {
        ScrollView tagged = findPageScroll(root);
        if (tagged != null) return tagged;
        if (root instanceof ScrollView) return (ScrollView) root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView found = pageScroll(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static ScrollView pageScrollView(Context context) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setTag(PAGE_SCROLL_TAG);
        return scroll;
    }

    private static ScrollView findPageScroll(View root) {
        if (root instanceof ScrollView && PAGE_SCROLL_TAG.equals(root.getTag())) {
            return (ScrollView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView found = findPageScroll(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    static View buildArea(Context context, Model model, Callbacks callbacks) {
        LinearLayout page = PocketUi.page(context);
        if (model.building) {
            TextView status = PocketUi.status(context, model.launchStatus,
                    PocketUi.accentColor(context));
            status.setTag(BUILD_STATUS_TAG);
            page.addView(status);
            ProgressBar strip = Strip.card(context);
            strip.setTag(BUILD_STRIP_TAG);
            strip.setMax(100);
            strip.setIndeterminate(model.buildIndeterminate || model.buildPercent < 0);
            if (!strip.isIndeterminate()) {
                strip.setProgress(Math.max(0, Math.min(100, model.buildPercent)));
            }
            page.addView(strip, PocketUi.gapTop(context, PocketUi.SPACE_2));
            TextView detail = PocketUi.small(context,
                    model.buildDetail.isEmpty() ? model.launchStatus : model.buildDetail);
            detail.setTag(BUILD_DETAIL_TAG);
            page.addView(detail, PocketUi.gapTop(context, PocketUi.SPACE_1));
            TextView percent = PocketUi.small(context,
                    model.buildPercent >= 0 ? model.buildPercent + " %" : "");
            percent.setTag(BUILD_PERCENT_TAG);
            percent.setVisibility(model.buildPercent >= 0 ? View.VISIBLE : View.GONE);
            page.addView(percent, PocketUi.gapTop(context, PocketUi.SPACE_1));
            strip.setOnClickListener(v -> {
                if (callbacks != null) callbacks.onOpenBuilds(model.id);
            });
            detail.setOnClickListener(v -> {
                if (callbacks != null) callbacks.onOpenBuilds(model.id);
            });
            PocketUi.Action openBuilds = PocketUi.action(context, "ic_build", "Open Builds",
                    PocketUi.Kind.TONAL, v -> {
                        if (callbacks != null) callbacks.onOpenBuilds(model.id);
                    });
            watchAction(openBuilds, model.id, "open-builds", callbacks);
            page.addView(openBuilds, PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        page.addView(buildSettings(context, model, callbacks),
                model.building ? PocketUi.gapTop(context, PocketUi.SECTION_GAP) : PocketUi.fill());
        return page;
    }

    static View filesArea(Context context, Model model, Callbacks callbacks,
            String gameFolderLocation, String saveFolderLocation,
            String buildFolderLocation) {
        LinearLayout page = PocketUi.page(context);
        LinearLayout locations = PocketUi.listCard(context);
        PocketUi.Setting gameFolder = PocketUi.setting(context, "game",
                "Game and pack folder",
                view -> callbacks.onSelectFolder(model.id, FolderTarget.GAME))
                .chevron(context).value(gameFolderLocation);
        watchAction(gameFolder.view, model.id, "folders", callbacks);
        locations.addView(gameFolder.view);
        PocketUi.Setting saveFolder = PocketUi.setting(context, "saves", "Save folder",
                view -> callbacks.onSelectFolder(model.id, FolderTarget.SAVE))
                .chevron(context).value(saveFolderLocation);
        watchAction(saveFolder.view, model.id, "folders", callbacks);
        locations.addView(saveFolder.view);
        PocketUi.Setting buildFolder = PocketUi.setting(context, "build",
                "Build and shader data",
                view -> callbacks.onSelectFolder(model.id, FolderTarget.BUILD))
                .chevron(context).value(buildFolderLocation);
        watchAction(buildFolder.view, model.id, "folders", callbacks);
        locations.addView(buildFolder.view);
        page.addView(locations);
        Button resetFolders = PocketUi.button(context, "Use default save/build folders",
                PocketUi.Kind.QUIET, view -> callbacks.onResetFolders(model.id));
        watchAction(resetFolders, model.id, "reset-folders", callbacks);
        page.addView(resetFolders, PocketUi.gapTop(context, PocketUi.SPACE_2));
        LinearLayout pack = PocketUi.listCard(context);
        PocketUi.Setting move = PocketUi.setting(context, "pack_out", "Move game to another volume",
                view -> callbacks.onMoveGame(model.id)).chevron(context)
                .value("Move the pack and keep its save data");
        watchAction(move.view, model.id, "move", callbacks);
        move.view.setEnabled(model.moveEnabled && model.settingsEnabled);
        pack.addView(move.view);
        PocketUi.Setting pin = PocketUi.setting(context, "add", "Pin shortcut",
                view -> callbacks.onPinShortcut(model.id)).chevron(context)
                .value("Add this game to the home screen");
        watchAction(pin.view, model.id, "pin", callbacks);
        pack.addView(pin.view);
        if (model.originalDumpAvailable) {
        }
        Button remove = PocketUi.button(context, "Remove from list", PocketUi.Kind.DANGER,
                view -> callbacks.onRemoveFromLibrary(model.id));
        watchAction(remove, model.id, "remove", callbacks);
        remove.setEnabled(!model.building && model.settingsEnabled);
        pack.addView(remove, PocketUi.gapTop(context, PocketUi.SPACE_2));
        page.addView(pack, PocketUi.gapTop(context, PocketUi.SPACE_2));
        if (model.originalDumpAvailable) {
            Button deleteDump = PocketUi.button(context, "Delete original dump",
                    PocketUi.Kind.DANGER, view -> callbacks.onDeleteOriginalDump(model.id));
            watchAction(deleteDump, model.id, "delete-original-dump", callbacks);
            deleteDump.setEnabled(!model.building && model.settingsEnabled);
            page.addView(deleteDump, PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        return page;
    }

    static View areaPage(Context context, Model model, Callbacks callbacks, String areaId,
            View content, ViewGroup scrollContent, Runnable onBack) {
        boolean wide = context.getResources().getConfiguration().screenWidthDp >= 600;
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout shell = new LinearLayout(context);
        shell.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.addView(shell, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        if (wide) {
            shell.addView(overviewPanel(context, model, callbacks, onBack),
                    new LinearLayout.LayoutParams(PocketUi.dp(context, 210),
                            ViewGroup.LayoutParams.MATCH_PARENT));
        }
        LinearLayout pane = new LinearLayout(context);
        pane.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = PocketUi.row(context);
        header.setTag(AREA_HEADER_TAG);
        header.setGravity(Gravity.CENTER_VERTICAL);
        if (!wide && onBack != null) {
            View back = PocketUi.back(context, view -> onBack.run());
            back.setFocusable(false);
            header.addView(back,
                    new LinearLayout.LayoutParams(PocketUi.dp(context, 44),
                            PocketUi.dp(context, 44)));
        }
        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        if (!wide) titles.setPadding(PocketUi.dp(context, 14), 0,
                PocketUi.dp(context, 8), 0);
        TextView title = PocketUi.heading(context, areaTitle(areaId));
        if (wide) title.setTextSize(20);
        title.setAccessibilityHeading(true);
        titles.addView(title);
        if (!wide) {
            TextView subtitle = PocketUi.small(context, model.title);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            subtitle.setPadding(PocketUi.dp(context, PocketUi.SPACE_2), 0, 0, 0);
            titles.addView(subtitle);
        }
        header.addView(titles, PocketUi.weight());
        header.setMinimumHeight(PocketUi.dp(context, wide ? 48 : 56));
        content.setTag(AREA_CONTENT_TAG);
        if (content.getParent() instanceof ViewGroup) {
            ((ViewGroup) content.getParent()).removeView(content);
        }
        content.setPadding(content.getPaddingLeft(), content.getPaddingTop(),
                content.getPaddingRight(), 0);
        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headerParams.bottomMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        if (scrollContent != null) {
            for (int i = scrollContent.getChildCount() - 1; i >= 0; i--) {
                if (scrollContent.getChildAt(i).getTag() == AREA_HEADER_TAG) {
                    scrollContent.removeViewAt(i);
                }
            }
            scrollContent.addView(header, 0, headerParams);
            pane.addView(content, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        } else {
            // The outer page owns the gutters; area builders return padded pages themselves.
            content.setPadding(0, 0, 0, 0);
            ScrollView scroll = pageScrollView(context);
            scroll.setFocusable(false);
            LinearLayout body = PocketUi.page(context);
            body.setPadding(body.getPaddingLeft(), body.getPaddingTop(),
                    body.getPaddingRight(), 0);
            body.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            body.addView(header, headerParams);
            body.addView(content, PocketUi.fill());
            scroll.addView(body);
            PocketUi.padBottomForSystemBars(scroll, PocketUi.PAGE_BOTTOM);
            pane.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }
        shell.addView(pane, wide
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return root;
    }

    static View firstAreaTile(View root) {
        if (root == null) return null;
        Object tag = root.getTag();
        if (root.isEnabled() && tag instanceof String
                && ((String) tag).startsWith("game-area:")) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = firstAreaTile(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    static View areaContent(View root) {
        return findAreaTagged(root, AREA_CONTENT_TAG);
    }

    static View areaHeader(View root) {
        return findAreaTagged(root, AREA_HEADER_TAG);
    }

    private static View findAreaTagged(View root, Object tag) {
        if (root == null) return null;
        if (root.getTag() == tag) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findAreaTagged(group.getChildAt(i), tag);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View overviewPanel(Context context, Model model, Callbacks callbacks,
            Runnable onBack) {
        OverviewPanel panel = new OverviewPanel(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(PocketUi.dp(context, PocketUi.SPACE_5),
                PocketUi.dp(context, PocketUi.SPACE_5),
                PocketUi.dp(context, PocketUi.SPACE_5),
                PocketUi.dp(context, PocketUi.SPACE_5));
        PocketUi.padBottomForSystemBars(panel, PocketUi.SPACE_5);
        if (onBack != null) {
            LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(
                    PocketUi.dp(context, 40), PocketUi.dp(context, 40));
            backParams.bottomMargin = PocketUi.dp(context, PocketUi.SPACE_2);
            panel.addView(PocketUi.back(context, view -> onBack.run()),
                    backParams);
        }
        TextView cover = PocketUi.tile(context, model.title, 132);
        Bitmap bitmap = model.iconPath == null ? null : BitmapFactory.decodeFile(model.iconPath);
        if (bitmap != null) PocketUi.tileIcon(cover, bitmap);
        LinearLayout.LayoutParams coverParams = new LinearLayout.LayoutParams(
                PocketUi.dp(context, 132), PocketUi.dp(context, 132));
        coverParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        coverParams.gravity = Gravity.CENTER_HORIZONTAL;
        panel.addView(cover, coverParams);
        panel.setCover(cover);
        TextView title = PocketUi.heading(context, model.title);
        title.setMaxLines(2);
        panel.addView(title, PocketUi.gapTop(context, PocketUi.SPACE_2));
        panel.addView(PocketUi.small(context, "Title ID · " + model.id),
                PocketUi.gapTop(context, PocketUi.SPACE_1));
        TextView readiness = PocketUi.status(context, model.launchStatus,
                model.ready ? PocketUi.leafColor(context) : PocketUi.accentColor(context));
        if (!model.ready || model.building) {
            readiness.setTag(BUILD_STATUS_TAG);
            panel.addView(readiness, PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        if (model.building) {
            ProgressBar strip = Strip.card(context);
            strip.setTag(BUILD_STRIP_TAG);
            strip.setMax(100);
            strip.setIndeterminate(model.buildIndeterminate || model.buildPercent < 0);
            if (!strip.isIndeterminate()) {
                strip.setProgress(Math.max(0, Math.min(100, model.buildPercent)));
            }
            panel.addView(strip, PocketUi.gapTop(context, PocketUi.SPACE_2));
            TextView detail = PocketUi.small(context,
                    model.buildDetail.isEmpty() ? model.launchStatus : model.buildDetail);
            detail.setTag(BUILD_DETAIL_TAG);
            panel.addView(detail, PocketUi.gapTop(context, PocketUi.SPACE_1));
            TextView percent = PocketUi.small(context,
                    model.buildPercent >= 0 ? model.buildPercent + " %" : "");
            percent.setTag(BUILD_PERCENT_TAG);
            percent.setVisibility(model.buildPercent >= 0 ? View.VISIBLE : View.GONE);
            panel.addView(percent, PocketUi.gapTop(context, PocketUi.SPACE_1));
        }
        addPlayedLine(panel, context, model);
        panel.addView(new View(context), new LinearLayout.LayoutParams(1, 0, 1));
        if (callbacks != null) {
            String label = model.building ? "Building…" : model.ready ? "Play" : "Build";
            PocketUi.Action primary = PocketUi.action(context,
                    model.ready && !model.building ? "ic_play" : "ic_build", label,
                    PocketUi.Kind.PRIMARY, view -> {
                        if (!model.building) callbacks.onPrimaryAction(model.id);
                    });
            primary.setEnabled(!model.building);
            primary.setTag(PLAY_TAG);
            primary.setOnFocusChangeListener((view, focused) -> {
                if (focused && callbacks != null) callbacks.onPlayFocused(model.id);
            });
            panel.addView(primary, PocketUi.fill());
        }
        return panel;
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
        if (!wide) {
            TextView title = PocketUi.heading(context, model.title);
            title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setAccessibilityHeading(true);
            details.addView(title);
        }
        details.addView(PocketUi.small(context, "Title ID  ·  " + model.id));
        int readinessColor = model.building
                ? PocketUi.accentColor(context)
                : (model.ready ? PocketUi.leafColor(context) : PocketUi.accentColor(context));
        if (!model.ready || model.building) {
            TextView readiness = PocketUi.status(context, model.launchStatus, readinessColor);
            readiness.setTag(BUILD_STATUS_TAG);
            details.addView(readiness, PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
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
        addPlayedLine(details, context, model);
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
        primary.setOnFocusChangeListener((view, focused) -> {
            if (focused && callbacks != null) callbacks.onPlayFocused(model.id);
        });
        details.addView(primary, PocketUi.gapTop(context, PocketUi.GAP));
        return overview;
    }

    private static final class OverviewPanel extends LinearLayout {
        private View cover;

        OverviewPanel(Context context) {
            super(context);
        }

        void setCover(View cover) {
            this.cover = cover;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            if (cover == null || MeasureSpec.getMode(heightMeasureSpec)
                    == MeasureSpec.UNSPECIFIED) return;

            int others = getPaddingTop() + getPaddingBottom();
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child == cover || child.getVisibility() == GONE) continue;
                LinearLayout.LayoutParams params =
                        (LinearLayout.LayoutParams) child.getLayoutParams();
                if (params.weight == 0) {
                    others += child.getMeasuredHeight() + params.topMargin
                            + params.bottomMargin;
                }
            }
            LinearLayout.LayoutParams coverParams =
                    (LinearLayout.LayoutParams) cover.getLayoutParams();
            others += coverParams.topMargin + coverParams.bottomMargin;
            int width = MeasureSpec.getSize(widthMeasureSpec)
                    - getPaddingLeft() - getPaddingRight();
            int height = MeasureSpec.getSize(heightMeasureSpec) - others;
            int side = Math.max(PocketUi.dp(getContext(), 56), Math.min(width, height));
            if (coverParams.width != side || coverParams.height != side) {
                coverParams.width = side;
                coverParams.height = side;
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        }
    }

    private static void addPlayedLine(LinearLayout parent, Context context, Model model) {
        if (model.playTime <= 0) return;
        String played = PlayLedger.text(model.playTime);
        if (model.lastPlayed > 0) {
            String date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                    .format(new java.util.Date(model.lastPlayed));
            played += " · last " + date;
        }
        TextView line = PocketUi.small(context, played);
        line.setMaxLines(2);
        line.setEllipsize(android.text.TextUtils.TruncateAt.END);
        parent.addView(line, PocketUi.gapTop(context, PocketUi.SPACE_1));
    }

    /**
     * Per-game Build settings: Base / Game update / DLC status, then App version
     * (rebuild when stamped with an older Apricot Native). Build / Rebuild stays
     * the primary compile action.
     */
    private static View buildSettings(Context context, Model model, Callbacks callbacks) {
        boolean canAct = !model.building && model.settingsEnabled;
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);

        String buildLabel = model.building ? "Building…"
                : model.updateAvailable ? "Update and rebuild"
                        : model.ready ? "Rebuild" : "Build";
        PocketUi.Action build = PocketUi.action(context, "ic_build", buildLabel,
                model.ready && !model.updateAvailable
                        ? PocketUi.Kind.TONAL : PocketUi.Kind.PRIMARY,
                view -> {
                    if (canAct && callbacks != null) {
                        if (model.updateAvailable) callbacks.onUpdate(model.id);
                        else callbacks.onRebuild(model.id);
                    }
                });
        build.setEnabled(canAct);
        watchAction(build, model.id, model.updateAvailable ? "update"
                : model.ready ? "rebuild" : "build", callbacks);
        page.addView(build, PocketUi.fill());

        PocketUi.Setting appVersion = PocketUi.setting(context, "update", "App version", null)
                .value(model.updateStatus);
        appVersion.view.setClickable(false);
        appVersion.view.setFocusable(false);
        page.addView(appVersion.view, PocketUi.gapTop(context, PocketUi.SPACE_2));

        LinearLayout content = PocketUi.listCard(context);
        content.addView(PocketUi.setting(context, "cartridge", "Base", null)
                .value(model.contentBase).view);
        content.addView(PocketUi.setting(context, "download", "Game update", null)
                .value(model.contentGameUpdate).view);
        content.addView(PocketUi.setting(context, "dlc", "DLC", null)
                .value(model.contentDlc).view);
        page.addView(content, PocketUi.gapTop(context, PocketUi.SPACE_2));
        Button clear = PocketUi.button(context, "Clear build", PocketUi.Kind.DANGER,
                view -> {
            if (callbacks != null) callbacks.onClearBuild(model.id);
        });
        watchAction(clear, model.id, "clear-build", callbacks);
        clear.setEnabled(canAct);
        page.addView(clear, PocketUi.gapTop(context, PocketUi.SPACE_2));
        if (!model.building) {
            page.addView(PocketUi.small(context, model.ready
                    ? "Game update and DLC show what this pack baked or found. Clear build drops the compiled code; saves stay."
                    : "Build compiles this title on the device. Progress stays on the cover and in the notification."),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        return page;
    }

    private static View areaHub(Context context, Model model, Callbacks callbacks, boolean wide) {
        LinearLayout hub = new LinearLayout(context);
        hub.setOrientation(LinearLayout.VERTICAL);
        List<GameAreas3ds.Area> areas = GameAreas3ds.shown();
        int availableWidth = LibraryCovers.contentWidthDp(
                context.getResources().getConfiguration().screenWidthDp);
        int cols = wide
                ? HomeViews.columnsForWidth(availableWidth, 240, PocketUi.GAP, 3)
                : 2;
        LinearLayout row = null;
        int index = 0;
        for (GameAreas3ds.Area area : areas) {
            if (area.quiet) continue;
            if (index % cols == 0) {
                row = PocketUi.row(context);
                row.setGravity(Gravity.TOP);
                // Narrow overview cards share a row height, same as Settings phone overview.
                if (!wide) row.setBaselineAligned(false);
                hub.addView(row, PocketUi.gapBottom(context, wide ? PocketUi.GAP : 10));
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, wide ? ViewGroup.LayoutParams.WRAP_CONTENT
                            : ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (index % cols > 0) {
                params.leftMargin = PocketUi.dp(context, wide ? PocketUi.GAP : 10);
            }
            row.addView(areaTile(context, model, callbacks, area, wide), params);
            index++;
        }
        GameAreas3ds.Area advanced = GameAreas3ds.area(AREA_ADVANCED);
        if (advanced != null) {
            hub.addView(areaTile(context, model, callbacks, advanced, wide),
                    PocketUi.gapTop(context, wide ? PocketUi.GAP : 10));
        }
        return hub;
    }

    private static View areaTile(Context context, Model model, Callbacks callbacks,
            GameAreas3ds.Area area, boolean wide) {
        boolean enabled = AREA_BUILD.equals(area.id) || (!model.building
                && ((!AREA_FILES.equals(area.id) || model.foldersEnabled)
                        && (!AREA_SAVES.equals(area.id) || model.settingsEnabled)
                        && (!AREA_CONTENT.equals(area.id) || model.settingsEnabled)
                        && (!AREA_MULTIPLAYER.equals(area.id) || model.settingsEnabled)
                        && (!(AREA_GRAPHICS.equals(area.id)
                                || AREA_PROFILE_OPTIONS.equals(area.id)
                                || AREA_CONTROLS.equals(area.id)
                                || AREA_AMIIBO.equals(area.id)
                                || AREA_ADVANCED.equals(area.id)) || model.settingsEnabled)));
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        int pad = PocketUi.dp(context, wide ? PocketUi.SPACE_4 : 14);
        tile.setPadding(pad, pad, pad, pad);
        tile.setMinimumHeight(PocketUi.dp(context, wide ? 76 : 112));
        tile.setBackground(PocketUi.ripple(context,
                PocketUi.round(context, area.quiet ? 0
                        : PocketUi.surfaceColor(context), PocketUi.RADIUS_CARD,
                        area.quiet ? 0 : PocketUi.outlineColor(context), area.quiet ? 0 : 1)));
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setEnabled(enabled);
        tile.setTag("game-area:" + area.id);
        tile.setAlpha(enabled ? 1f : 0.55f);
        TextView icon = PocketUi.text(context, "", 18, PocketUi.textColor(context), 500);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(PocketUi.round(context, PocketUi.tonalSurfaceColor(context),
                PocketUi.RADIUS_CONTROL, 0, 0));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Icons.tile(icon, area.icon);
        tile.addView(icon, new LinearLayout.LayoutParams(PocketUi.dp(context, 36),
                PocketUi.dp(context, 36)));
        LinearLayout words = new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        if (wide) words.setPadding(PocketUi.dp(context, PocketUi.SPACE_2), 0, 0, 0);
        else words.setPadding(PocketUi.dp(context, PocketUi.SPACE_1),
                PocketUi.dp(context, PocketUi.SPACE_2), 0, 0);
        TextView title = PocketUi.text(context, area.title, PocketUi.TEXT_BODY,
                PocketUi.textColor(context), 700);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(title);
        String summary = areaSummary(model, area.id);
        TextView line = PocketUi.small(context, summary);
        if (AREA_BUILD.equals(area.id)) line.setTag(BUILD_AREA_SUMMARY_TAG);
        line.setMaxLines(wide ? 1 : 2);
        line.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(line, PocketUi.gapTop(context, PocketUi.SPACE_1));
        tile.addView(words, wide ? PocketUi.weight() : PocketUi.fill());
        tile.setContentDescription(area.title + ". " + summary
                + (enabled ? "" : ". Unavailable while the game is building or running."));
        tile.setOnClickListener(view -> {
            if (callbacks != null && enabled) callbacks.onAreaSelected(model.id, area.id);
        });
        tile.setOnFocusChangeListener((view, focused) -> {
            if (focused && callbacks != null) callbacks.onAreaFocused(model.id, area.id);
        });
        tile.setOnKeyListener((view, keyCode, event) -> {
            if ((keyCode == KeyEvent.KEYCODE_BUTTON_A || keyCode == KeyEvent.KEYCODE_ENTER
                    || keyCode == KeyEvent.KEYCODE_DPAD_CENTER)
                    && event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                return view.performClick();
            }
            return false;
        });
        return tile;
    }

    static String areaSummary(Model model, String areaId) {
        GameAreas3ds.Area area = GameAreas3ds.area(areaId);
        if (area == null) return "";
        String live = model.areaSummaries.get(areaId);
        if (live != null && !live.isEmpty()) return live;
        if (AREA_BUILD.equals(area.id)) {
            if (model.building) return model.buildDetail.isEmpty() ? "Building…" : model.buildDetail;
            return model.ready ? "Ready · " + model.buildStatus : "Build needed · " + model.contentBase;
        }
        if (AREA_FILES.equals(area.id)) return model.location;
        if (AREA_SAVES.equals(area.id)) return model.settingsEnabled
                ? "Back up, restore, or clear" : "Unavailable while the game is running";
        if (AREA_CONTENT.equals(area.id) || AREA_MULTIPLAYER.equals(area.id)) {
            return model.settingsEnabled ? area.line : "Unavailable while the game is running";
        }
        return area.line;
    }

    static void watchAction(View view, String gameId, String actionId, Callbacks callbacks) {
        view.setOnFocusChangeListener((focusedView, focused) -> {
            if (focused && callbacks != null) callbacks.onActionFocused(gameId, actionId);
        });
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
