package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Apricot Native library view. Filtering, launching, and navigation remain host-owned. */
final class LibraryPage {
    interface Callbacks {
        void onSearchChanged(String query);
        void onFilterChanged(int filter);
        void onGameSelected(String gameId);
        void onGameOptions(String gameId);
        void onPlay(String gameId);
        void onOpenDetails(String gameId);
        void onOpenBuildProgress(String gameId);
        void onLibraryFolderAction();
        /** First-run empty card: choose packs folder. */
        void onSetupChoosePacks();
        /** First-run empty card: choose originals folder. */
        void onSetupChooseOriginals();
        /** First-run empty card: add aes_keys.txt. */
        void onSetupAddKeys();
        /** Blank device screens while a long build runs (OLED burn-in guard). */
        void onScreensOff();
        /** Open launcher settings from the controller key bar. */
        void onSettingsShortcut();
    }

    static final class GameItem {
        final String id;
        final String title;
        final String status;
        final String iconPath;
        final boolean ready;
        /** True while this title is in the active Builder queue. */
        final boolean building;
        /** Waiting behind another game in the same queue. */
        final boolean queued;
        /** 0–100 when known; negative while indeterminate. */
        final int buildPercent;
        final String buildDetail;
        /** 1-based place in the build queue when {@link #queued}; else 0. */
        final int queuePlace;

        GameItem(String id, String title, String status, String iconPath, boolean ready) {
            this(id, title, status, iconPath, ready, false, false, -1, "", 0);
        }

        GameItem(String id, String title, String status, String iconPath, boolean ready,
                boolean building, boolean queued, int buildPercent, String buildDetail) {
            this(id, title, status, iconPath, ready, building, queued, buildPercent, buildDetail, 0);
        }

        GameItem(String id, String title, String status, String iconPath, boolean ready,
                boolean building, boolean queued, int buildPercent, String buildDetail,
                int queuePlace) {
            this.id = required(id);
            this.title = required(title);
            this.status = status == null ? "" : status;
            this.iconPath = iconPath;
            this.ready = ready;
            this.building = building;
            this.queued = queued;
            this.buildPercent = buildPercent;
            this.buildDetail = buildDetail == null ? "" : buildDetail;
            this.queuePlace = Math.max(0, queuePlace);
        }
    }

    /** Pinned peanuts-style build card shown under the Building filter (and on All). */
    static final class BuildProgress {
        final String title;
        final String status;
        final String body;
        final String percentLabel;
        final int percent;
        final boolean indeterminate;
        final String iconPath;

        BuildProgress(String title, String status, String body, String percentLabel,
                int percent, boolean indeterminate, String iconPath) {
            this.title = title == null ? "Building" : title;
            this.status = status == null ? "" : status;
            this.body = body == null ? "" : body;
            this.percentLabel = percentLabel == null ? "" : percentLabel;
            this.percent = Math.max(0, Math.min(100, percent));
            this.indeterminate = indeterminate;
            this.iconPath = iconPath;
        }
    }

    static final class Model {
        final String query;
        final int filter;
        final String count;
        final String emptyMessage;
        final String folderActionLabel;
        final boolean showBuildingFilter;
        final BuildProgress pinnedProgress;
        /** Peanuts first-run card when no packs folder is set. */
        final boolean setupEmpty;
        final List<GameItem> games;

        Model(String query, int filter, String count, String emptyMessage, List<GameItem> games) {
            this(query, filter, count, emptyMessage, "Choose folder", false, null, false, games);
        }

        Model(String query, int filter, String count, String emptyMessage,
                String folderActionLabel, List<GameItem> games) {
            this(query, filter, count, emptyMessage, folderActionLabel, false, null, false, games);
        }

        Model(String query, int filter, String count, String emptyMessage,
                String folderActionLabel, boolean showBuildingFilter,
                BuildProgress pinnedProgress, List<GameItem> games) {
            this(query, filter, count, emptyMessage, folderActionLabel, showBuildingFilter,
                    pinnedProgress, false, games);
        }

        Model(String query, int filter, String count, String emptyMessage,
                String folderActionLabel, boolean showBuildingFilter,
                BuildProgress pinnedProgress, boolean setupEmpty, List<GameItem> games) {
            this.query = query == null ? "" : query;
            this.filter = filter < LibraryReadiness.FILTER_ALL
                    || filter > LibraryReadiness.FILTER_BUILDING
                    ? LibraryReadiness.FILTER_ALL : filter;
            this.count = count == null ? "" : count;
            this.emptyMessage = emptyMessage == null ? "No games found." : emptyMessage;
            this.folderActionLabel = folderActionLabel == null || folderActionLabel.isEmpty()
                    ? "Choose folder" : folderActionLabel;
            this.showBuildingFilter = showBuildingFilter;
            this.pinnedProgress = pinnedProgress;
            this.setupEmpty = setupEmpty;
            this.games = Collections.unmodifiableList(new ArrayList<>(games == null
                    ? Collections.emptyList() : games));
        }
    }

    private final Context context;
    private final Callbacks callbacks;
    private final LinearLayout root;
    private final Button folderButton;
    private final Button findButton;
    private final LinearLayout filters;
    private final LinearLayout list;
    private final TextView count;
    private final LinearLayout keyBar;
    private Model model;
    private String selectedId;
    private final Map<String, View> gameCards = new HashMap<>();
    private TextView pinnedStatus;
    private TextView pinnedBody;
    private TextView pinnedPercent;
    private ProgressBar pinnedBar;

    LibraryPage(Context context, Model model, Callbacks callbacks) {
        this.context = context;
        this.callbacks = callbacks;
        root = PocketUi.page(context);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // App title lives in the Launcher bar (peanuts Home: brand only, no "Library" page header).
        folderButton = PocketUi.button(context, model.folderActionLabel, PocketUi.Kind.PRIMARY,
                view -> {
                    if (callbacks != null) callbacks.onLibraryFolderAction();
                });

        TextView hint = PocketUi.small(context,
                "Covers appear from your packs folder. Tap Build needed to build one; progress stays on the cover.");
        root.addView(hint);

        LinearLayout tools = PocketUi.row(context);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.addView(folderButton, PocketUi.wrap());
        findButton = PocketUi.button(context, "Find", PocketUi.Kind.QUIET, view -> findDialog());
        findButton.setContentDescription("Find games");
        styleFindButton("");
        LinearLayout.LayoutParams findParams = PocketUi.wrap();
        findParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        tools.addView(findButton, findParams);
        filters = PocketUi.row(context);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        filters.setTag("library-filters");
        LinearLayout.LayoutParams filterParams = PocketUi.weight();
        filterParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        tools.addView(filters, filterParams);
        root.addView(tools, PocketUi.gapTop(context, PocketUi.GAP));

        count = PocketUi.small(context, "");
        count.setPadding(0, PocketUi.dp(context, PocketUi.SPACE_2), 0,
                PocketUi.dp(context, PocketUi.SPACE_2));
        root.addView(count);

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        // ScrollView is focusable by default and steals D-pad from the covers.
        scroll.setFocusable(false);
        scroll.setFocusableInTouchMode(false);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setFocusable(false);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // Console-style footer: face-button glyphs when a pad is connected on a wide screen.
        keyBar = new LinearLayout(context);
        keyBar.setOrientation(LinearLayout.HORIZONTAL);
        keyBar.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        keyBar.setMinimumHeight(PocketUi.dp(context, 40));
        keyBar.setBackground(PocketUi.keyBarLine(context));
        keyBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams keyParams = PocketUi.fill();
        keyParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        root.addView(keyBar, keyParams);

        render(model);
    }

    View view() {
        return root;
    }

    /** Rebuild the pad key bar after hotplug or selection changes. */
    void refreshKeyBar() {
        boolean wide = context.getResources().getConfiguration().screenWidthDp >= 600;
        boolean show = Pads.connected(context) && wide && model != null;
        keyBar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        keyBar.setBackground(PocketUi.keyBarLine(context));
        keyBar.removeAllViews();
        if (model.games.isEmpty()) {
            keyBar.addView(PocketUi.keyHint(context, "X", "Settings", () -> {
                if (callbacks != null) callbacks.onSettingsShortcut();
            }, false), PocketUi.wrap());
            return;
        }
        GameItem game = findSelected();
        if (game == null) game = model.games.get(0);
        final GameItem g = game;
        String aLabel = g.building ? "Progress" : g.ready ? "Play" : "Build";
        keyBar.addView(PocketUi.keyHint(context, "A", aLabel, () -> {
            if (callbacks == null) return;
            callbacks.onGameSelected(g.id);
            if (g.building) callbacks.onOpenBuildProgress(g.id);
            else if (g.ready) callbacks.onPlay(g.id);
            else callbacks.onGameOptions(g.id);
        }, g.ready && !g.building), PocketUi.wrap());
        keyBar.addView(PocketUi.keyHint(context, "X", "Settings", () -> {
            if (callbacks != null) callbacks.onSettingsShortcut();
        }, false), PocketUi.wrap());
        keyBar.addView(PocketUi.keyHint(context, "Y", "Manage", () -> {
            if (callbacks == null) return;
            callbacks.onGameSelected(g.id);
            callbacks.onGameOptions(g.id);
        }, false), PocketUi.wrap());
    }

    private GameItem findSelected() {
        if (model == null || selectedId == null) return null;
        for (GameItem game : model.games) {
            if (selectedId.equals(game.id)) return game;
        }
        return null;
    }

    void render(Model next) {
        model = next;
        styleFindButton(next.query);
        count.setText(next.count);
        folderButton.setText(next.folderActionLabel);
        filters.removeAllViews();
        addFilter("All", LibraryReadiness.FILTER_ALL);
        if (next.showBuildingFilter) {
            addFilter("Building", LibraryReadiness.FILTER_BUILDING);
        }
        addFilter("Ready", LibraryReadiness.FILTER_READY);
        addFilter("Build needed", LibraryReadiness.FILTER_BUILD_NEEDED);

        gameCards.clear();
        pinnedStatus = null;
        pinnedBody = null;
        pinnedPercent = null;
        pinnedBar = null;
        list.removeAllViews();
        // Peanuts: pinned build card only on the Building filter (not All).
        if (LibraryReadiness.showPinnedBuildCard(next.filter, next.pinnedProgress != null)) {
            list.addView(pinnedBuildCard(next.pinnedProgress),
                    PocketUi.gapBottom(context, PocketUi.GAP));
        }
        if (next.games.isEmpty() && next.pinnedProgress == null) {
            list.addView(next.setupEmpty ? setupCard() : plainEmpty(next.emptyMessage),
                    PocketUi.fill());
            refreshKeyBar();
            return;
        }
        if (next.games.isEmpty() && next.filter == LibraryReadiness.FILTER_BUILDING
                && next.pinnedProgress != null) {
            // Progress card alone is enough while a loose dump builds.
            refreshKeyBar();
            return;
        }
        if (next.games.isEmpty()) {
            list.addView(plainEmpty(next.emptyMessage), PocketUi.fill());
            refreshKeyBar();
            return;
        }
        // Peanuts Home: square cover grid; focus lands on each cover, not the scroll wrap.
        int widthDp = context.getResources().getConfiguration().screenWidthDp;
        int columns = LibraryCovers.columns(widthDp);
        int cellDp = LibraryCovers.cellDp(widthDp, columns);
        LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setFocusable(false);
        LinearLayout row = null;
        for (int index = 0; index < next.games.size(); index++) {
            if (index % columns == 0) {
                row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.TOP);
                row.setFocusable(false);
                grid.addView(row, PocketUi.gapBottom(context, PocketUi.GAP));
            }
            View tile = coverTile(next.games.get(index), cellDp, index == 0);
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (index % columns < columns - 1) {
                cell.rightMargin = PocketUi.dp(context, PocketUi.GAP);
            }
            row.addView(tile, cell);
            PocketUi.enter(tile, index * 24L);
        }
        int trailing = next.games.size() % columns;
        if (trailing != 0 && row != null) {
            for (int i = trailing; i < columns; i++) {
                View spacer = new View(context);
                spacer.setFocusable(false);
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i < columns - 1) {
                    cell.rightMargin = PocketUi.dp(context, PocketUi.GAP);
                }
                row.addView(spacer, cell);
            }
        }
        list.addView(grid, PocketUi.fill());
        refreshKeyBar();
    }

    /**
     * Live-update the pinned build card and matching game card without rebuilding
     * the whole list (peanuts {@code updateBuildCard}). Rebuilding would re-run
     * {@link PocketUi#enter} and flash every cover icon.
     */
    void updateLiveProgress(BuildProgress progress, String activeGameId, int percent,
            boolean indeterminate, String statusLabel, String detail) {
        updateLiveProgress(progress, activeGameId, percent, indeterminate, statusLabel, detail,
                null);
    }

    void updateLiveProgress(BuildProgress progress, String activeGameId, int percent,
            boolean indeterminate, String statusLabel, String detail, String countLabel) {
        if (countLabel != null && count != null) {
            count.setText(countLabel);
        }
        if (progress != null) {
            if (pinnedStatus != null) {
                PocketUi.status(pinnedStatus, progress.status, PocketUi.accentColor(context));
            }
            if (pinnedBody != null) {
                pinnedBody.setText(progress.body);
            }
            if (pinnedBar != null) {
                pinnedBar.setIndeterminate(progress.indeterminate);
                if (!progress.indeterminate) {
                    pinnedBar.setMax(100);
                    pinnedBar.setProgress(progress.percent);
                }
                pinnedBar.setVisibility(View.VISIBLE);
            }
            if (pinnedPercent != null) {
                pinnedPercent.setText(progress.percentLabel);
                pinnedPercent.setVisibility(progress.percentLabel.isEmpty()
                        ? View.GONE : View.VISIBLE);
            }
        }
        View card = activeGameId == null ? null : gameCards.get(activeGameId);
        if (card == null) return;
        TextView readiness = card.findViewWithTag("build-status");
        if (readiness != null) {
            PocketUi.status(readiness, statusLabel, PocketUi.accentColor(context));
        }
        TextView detailView = card.findViewWithTag("build-detail");
        if (detailView != null) {
            detailView.setText(detail == null || detail.isEmpty() ? statusLabel : detail);
        }
        View pillView = card.findViewWithTag("build-pill");
        if (pillView instanceof CoverMarks.BuildPill) {
            ((CoverMarks.BuildPill) pillView).percent(indeterminate ? -1 : percent);
        }
    }

    private void styleFindButton(String query) {
        String text = query == null || query.isEmpty() ? "Find" : PocketUi.joined("Find", query);
        findButton.setText(text);
        Drawable icon = PocketUi.icon(context, "ic_search", PocketUi.accentColor(context));
        findButton.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null);
        findButton.setCompoundDrawablePadding(PocketUi.dp(context, 6));
    }

    private void findDialog() {
        Activity activity = PocketUi.activityOf(context);
        String current = model == null || model.query == null ? "" : model.query;
        LinearLayout wrap = new LinearLayout(context);
        wrap.setOrientation(LinearLayout.VERTICAL);
        EditText field = PocketUi.searchField(context, "Search games by name or title ID", current);
        wrap.addView(field, PocketUi.fill());
        AlertDialog.Builder builder = PocketUi.sheet(activity, "Find", wrap)
                .setPositiveButton("Find", (dialog, which) -> applyFind(field.getText().toString()))
                .setNegativeButton("Cancel", null);
        if (!current.isEmpty()) {
            builder.setNeutralButton("Clear", (dialog, which) -> applyFind(""));
        }
        AlertDialog dialog = builder.create();
        field.setOnEditorActionListener((view, actionId, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId != EditorInfo.IME_ACTION_SEARCH && !enter) return false;
            applyFind(field.getText().toString());
            dialog.dismiss();
            return true;
        });
        PocketUi.prepareSearchSheet(dialog, field);
        dialog.show();
    }

    private void applyFind(String raw) {
        String query = raw == null ? "" : raw.trim();
        if (callbacks != null) callbacks.onSearchChanged(query);
    }

    private View plainEmpty(String message) {
        LinearLayout empty = PocketUi.card(context);
        empty.addView(PocketUi.body(context, message));
        return empty;
    }

    /** First-run card: apricot mark + setup rows. */
    private View setupCard() {
        LinearLayout card = PocketUi.card(context);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(PocketUi.dp(context, 20), PocketUi.dp(context, 28),
                PocketUi.dp(context, 20), PocketUi.dp(context, 20));
        android.widget.ImageView badge = new android.widget.ImageView(context);
        int happy = context.getResources().getIdentifier(
                "ic_apricot_happy", "drawable", context.getPackageName());
        if (happy == 0) {
            happy = context.getResources().getIdentifier(
                    "ic_banana_happy", "drawable", context.getPackageName());
        }
        if (happy != 0) {
            badge.setImageResource(happy);
            badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            card.addView(badge, new LinearLayout.LayoutParams(
                    PocketUi.dp(context, 80), PocketUi.dp(context, 80)));
        }
        TextView heading = PocketUi.heading(context, "Set up your games");
        heading.setGravity(Gravity.CENTER);
        card.addView(heading, PocketUi.gapTop(context, PocketUi.SPACE_3));
        TextView blurb = PocketUi.small(context,
                "Keys and game folders stay on this device. Nothing is uploaded.");
        blurb.setGravity(Gravity.CENTER);
        card.addView(blurb, PocketUi.gapTop(context, PocketUi.SPACE_2));
        LinearLayout steps = PocketUi.row(context);
        steps.setGravity(Gravity.CENTER);
        String[] chips = {"1  Keys", "2  Packs", "3  Originals"};
        for (int i = 0; i < chips.length; i++) {
            LinearLayout.LayoutParams lp = PocketUi.wrap();
            if (i > 0) lp.leftMargin = PocketUi.dp(context, 6);
            steps.addView(PocketUi.chip(context, chips[i]), lp);
        }
        card.addView(steps, PocketUi.gapTop(context, PocketUi.GAP));
        PocketUi.Setting keys = PocketUi.setting(context, "key", "Console keys",
                Feel.button(v -> {
                    if (callbacks != null) callbacks.onSetupAddKeys();
                })).chevron(context)
                .value("Needed for .cia and encrypted games. Import aes_keys.txt.");
        card.addView(keys.view, PocketUi.gapTop(context, PocketUi.GAP));
        PocketUi.Setting packs = PocketUi.setting(context, "folder", "Packs folder",
                Feel.button(v -> {
                    if (callbacks != null) callbacks.onSetupChoosePacks();
                })).chevron(context)
                .value("Required. Title folders with game.3ds appear as covers here.");
        card.addView(packs.view);
        PocketUi.Setting originals = PocketUi.setting(context, "cartridge", "Originals folder",
                Feel.button(v -> {
                    if (callbacks != null) callbacks.onSetupChooseOriginals();
                })).chevron(context)
                .value("Optional. Loose dumps stay here until you settle a pack. Can be the same as packs.");
        card.addView(originals.view);
        return card;
    }

    private void addFilter(String label, int filter) {
        Button button = PocketUi.filterButton(context, label,
                model != null && model.filter == filter,
                view -> {
                    if (callbacks != null) {
                        callbacks.onFilterChanged(filter);
                    }
                });
        button.setTag(filter);
        filters.addView(button);
    }

    private View pinnedBuildCard(BuildProgress progress) {
        LinearLayout card = PocketUi.card(context);
        LinearLayout top = PocketUi.row(context);
        TextView cover = PocketUi.tile(context, progress.title, 52);
        if (progress.iconPath != null) {
            android.graphics.Bitmap bitmap = BitmapFactory.decodeFile(progress.iconPath);
            if (bitmap != null) PocketUi.tileIcon(cover, bitmap);
        }
        LinearLayout.LayoutParams coverParams = new LinearLayout.LayoutParams(
                PocketUi.dp(context, 52), PocketUi.dp(context, 52));
        coverParams.rightMargin = PocketUi.dp(context, 14);
        top.addView(cover, coverParams);
        LinearLayout info = new LinearLayout(context);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView title = PocketUi.label(context, progress.title);
        title.setMaxLines(2);
        info.addView(title);
        pinnedStatus = PocketUi.status(context, progress.status, PocketUi.accentColor(context));
        info.addView(pinnedStatus, PocketUi.gapTop(context, PocketUi.SPACE_1));
        top.addView(info, PocketUi.weight());
        card.addView(top);
        pinnedBody = PocketUi.body(context, progress.body);
        card.addView(pinnedBody, PocketUi.gapTop(context, PocketUi.SPACE_2));
        pinnedBar = Strip.card(context);
        pinnedBar.setMax(100);
        pinnedBar.setIndeterminate(progress.indeterminate);
        if (!progress.indeterminate) {
            pinnedBar.setProgress(progress.percent);
        }
        card.addView(pinnedBar, PocketUi.gapTop(context, PocketUi.SPACE_2));
        pinnedPercent = PocketUi.small(context, progress.percentLabel);
        pinnedPercent.setVisibility(progress.percentLabel.isEmpty() ? View.GONE : View.VISIBLE);
        card.addView(pinnedPercent, PocketUi.gapTop(context, PocketUi.SPACE_1));
        LinearLayout actions = PocketUi.row(context);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        PocketUi.Action open = PocketUi.action(context, "ic_build", "Open Builds",
                PocketUi.Kind.TONAL, view -> {
                    if (callbacks != null) callbacks.onOpenBuildProgress(null);
                });
        actions.addView(open, PocketUi.weight());
        Button screensOff = PocketUi.button(context, "Screens off", PocketUi.Kind.QUIET, view -> {
            if (callbacks != null) callbacks.onScreensOff();
        });
        screensOff.setContentDescription("Screens off while a build runs");
        LinearLayout.LayoutParams offParams = PocketUi.wrap();
        offParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        actions.addView(screensOff, offParams);
        card.addView(actions, PocketUi.gapTop(context, PocketUi.GAP));
        return card;
    }

    /**
     * Peanuts-style cover cell: square art in a focusable FrameLayout (the
     * D-pad target), name and status under it. The cell itself is not focusable
     * so focus cannot stick on a wrapper around the covers.
     */
    private View coverTile(GameItem game, int cellDp, boolean first) {
        LinearLayout cell = new LinearLayout(context);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setFocusable(false);
        gameCards.put(game.id, cell);

        FrameLayout cover = new FrameLayout(context);
        int ring = PocketUi.dp(context, 4);
        cover.setPadding(ring, ring, ring, ring);
        cover.setClipToPadding(false);
        cover.setClickable(true);
        cover.setFocusable(true);
        cover.setTag(LibraryCovers.cardTag(game.id));
        if (first) cover.setFocusedByDefault(true);

        int artDp = LibraryCovers.artDp(cellDp);
        TextView art = PocketUi.tile(context, game.title, artDp);
        if (game.iconPath != null) {
            android.graphics.Bitmap bitmap = BitmapFactory.decodeFile(game.iconPath);
            if (bitmap != null) PocketUi.tileIcon(art, bitmap);
        }
        art.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(context, artDp)));
        cover.addView(art);

        if (game.building) {
            int markDp = CoverMarks.size(artDp);
            if (game.queued) {
                View queued = CoverMarks.queued(context, markDp, game.queuePlace);
                cover.addView(queued, CoverMarks.place(context, markDp));
            } else {
                CoverMarks.BuildPill pill = new CoverMarks.BuildPill(context, markDp,
                        game.buildPercent, false);
                pill.setTag("build-pill");
                cover.addView(pill, CoverMarks.place(context, markDp));
                pill.grow();
            }
        }
        cell.addView(cover, PocketUi.fill());

        TextView title = PocketUi.label(context, game.title);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams titleParams = PocketUi.fill();
        titleParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_1);
        cell.addView(title, titleParams);

        CharSequence readinessLabel;
        int readinessColor;
        if (game.building) {
            if (game.queued) {
                readinessLabel = game.status.isEmpty() ? "Queued" : game.status;
            } else if (game.buildPercent >= 0) {
                readinessLabel = PocketUi.joined("Building", game.buildPercent + " %");
            } else {
                readinessLabel = "Building";
            }
            readinessColor = PocketUi.accentColor(context);
        } else if (game.ready) {
            readinessLabel = "Ready";
            readinessColor = PocketUi.leafColor(context);
        } else {
            readinessLabel = "Build needed";
            readinessColor = PocketUi.accentColor(context);
        }
        TextView readiness = PocketUi.status(context, readinessLabel, readinessColor);
        readiness.setTag("build-status");
        readiness.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.addView(readiness, PocketUi.gapTop(context, PocketUi.SPACE_1));
        String detail = !game.buildDetail.isEmpty() ? game.buildDetail : game.status;
        if (!detail.isEmpty() && game.building) {
            TextView detailView = PocketUi.caption(context, detail);
            detailView.setTag("build-detail");
            detailView.setGravity(Gravity.CENTER_HORIZONTAL);
            detailView.setMaxLines(2);
            cell.addView(detailView, PocketUi.fill());
        }

        cover.setContentDescription(game.title + ", " + readinessLabel);
        cover.setOnFocusChangeListener((view, focused) -> {
            title.setTextColor(focused ? PocketUi.bananaColor() : PocketUi.textColor(context));
            Motion.focus(art, focused, false);
            if (focused) {
                selectedId = game.id;
                refreshKeyBar();
                if (callbacks != null) callbacks.onGameSelected(game.id);
            }
        });
        cover.setOnKeyListener((view, keyCode, event) -> {
            Haptics.focusKey(view, event);
            if (keyCode == KeyEvent.KEYCODE_BUTTON_Y && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getRepeatCount() == 0 && callbacks != null) {
                callbacks.onGameSelected(game.id);
                callbacks.onGameOptions(game.id);
                return true;
            }
            return false;
        });
        // Peanuts Home: Ready → Play; Build needed → Manage/Build sheet; Building → cover progress.
        View.OnClickListener open = Feel.launch(view -> {
            if (callbacks == null) return;
            callbacks.onGameSelected(game.id);
            if (game.building) callbacks.onOpenBuildProgress(game.id);
            else if (game.ready) callbacks.onPlay(game.id);
            else callbacks.onGameOptions(game.id);
        });
        cover.setOnClickListener(open);
        cover.setOnLongClickListener(view -> {
            if (callbacks == null) return false;
            Haptics.play(view, Haptics.Word.HEAVY);
            callbacks.onGameSelected(game.id);
            callbacks.onGameOptions(game.id);
            return true;
        });
        return cell;
    }

    private static String required(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("game id and title are required");
        }
        return value;
    }
}
