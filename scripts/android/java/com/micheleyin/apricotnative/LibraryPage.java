package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.BitmapFactory;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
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
        void onSortChanged(String sort);
        void onViewChanged(int view);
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
        final long lastPlayed;
        final long addedAt;
        final long playTime;

        GameItem(String id, String title, String status, String iconPath, boolean ready) {
            this(id, title, status, iconPath, ready, false, false, -1, "", 0, 0, 0, 0);
        }

        GameItem(String id, String title, String status, String iconPath, boolean ready,
                boolean building, boolean queued, int buildPercent, String buildDetail) {
            this(id, title, status, iconPath, ready, building, queued, buildPercent, buildDetail,
                    0, 0, 0, 0);
        }

        GameItem(String id, String title, String status, String iconPath, boolean ready,
                boolean building, boolean queued, int buildPercent, String buildDetail,
                int queuePlace) {
            this(id, title, status, iconPath, ready, building, queued, buildPercent, buildDetail,
                    queuePlace, 0, 0, 0);
        }

        GameItem(String id, String title, String status, String iconPath, boolean ready,
                boolean building, boolean queued, int buildPercent, String buildDetail,
                int queuePlace, long lastPlayed, long addedAt, long playTime) {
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
            this.lastPlayed = Math.max(0, lastPlayed);
            this.addedAt = Math.max(0, addedAt);
            this.playTime = Math.max(0, playTime);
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
        final boolean showFilterTabs;
        final int allCount;
        final int buildingCount;
        final int readyCount;
        final int buildNeededCount;
        final BuildProgress pinnedProgress;
        /** Peanuts first-run card when no packs folder is set. */
        final boolean setupEmpty;
        final int view;
        final String sort;
        final boolean dock;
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
            this(query, filter, count, emptyMessage, folderActionLabel, showBuildingFilter,
                    pinnedProgress, setupEmpty, HomeViews.GRID, LibrarySort.LAST, false,
                    0, 0, 0, 0, false, games);
        }

        Model(String query, int filter, String count, String emptyMessage,
                String folderActionLabel, boolean showBuildingFilter,
                BuildProgress pinnedProgress, boolean setupEmpty, int view, String sort,
                boolean dock, int allCount, int buildingCount, int readyCount,
                int buildNeededCount, boolean showFilterTabs, List<GameItem> games) {
            this.query = query == null ? "" : query;
            this.filter = filter < LibraryReadiness.FILTER_ALL
                    || filter > LibraryReadiness.FILTER_BUILDING
                    ? LibraryReadiness.FILTER_ALL : filter;
            this.count = count == null ? "" : count;
            this.emptyMessage = emptyMessage == null ? "No games found." : emptyMessage;
            this.folderActionLabel = folderActionLabel == null || folderActionLabel.isEmpty()
                    ? "Choose folder" : folderActionLabel;
            this.showBuildingFilter = showBuildingFilter;
            this.allCount = Math.max(0, allCount);
            this.buildingCount = Math.max(0, buildingCount);
            this.readyCount = Math.max(0, readyCount);
            this.buildNeededCount = Math.max(0, buildNeededCount);
            this.showFilterTabs = showFilterTabs;
            this.pinnedProgress = pinnedProgress;
            this.setupEmpty = setupEmpty;
            this.view = HomeViews.clamp(view);
            this.sort = LibrarySort.MODES[LibrarySort.index(sort)];
            this.dock = dock;
            this.games = Collections.unmodifiableList(new ArrayList<>(games == null
                    ? Collections.emptyList() : games));
        }
    }

    private final Context context;
    private final Callbacks callbacks;
    private final LinearLayout root;
    private final Button folderButton;
    private final Button continueButton;
    private final LinearLayout headerTools;
    private final HomeAction findAction;
    private final HomeAction sortAction;
    private final HomeAction viewAction;
    private final HomeAction dockViewAction;
    private final LinearLayout filters;
    private final LinearLayout list;
    private final TextView count;
    private final LinearLayout keyBar;
    private final LinearLayout dockBar;
    private final ScrollView scroll;
    private Model model;
    private String selectedId;
    private HomeShelf shelf;
    private GameItem continueItem;
    private final Map<String, View> gameCards = new HashMap<>();
    private TextView pinnedStatus;
    private TextView pinnedBody;
    private TextView pinnedPercent;
    private ProgressBar pinnedBar;
    private TextView selectedTitleView;

    private static final class HomeAction {
        final LinearLayout view;
        final ImageView icon;
        final TextView label;

        HomeAction(LinearLayout view, ImageView icon, TextView label) {
            this.view = view;
            this.icon = icon;
            this.label = label;
        }
    }

    LibraryPage(Context context, Model model, Callbacks callbacks) {
        this.context = context;
        this.callbacks = callbacks;
        root = PocketUi.page(context);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // App title lives in the Launcher bar (peanuts Home: brand only, no "Library" page header).
        folderButton = PocketUi.button(context, model.folderActionLabel, PocketUi.Kind.QUIET,
                view -> {
                    if (callbacks != null) callbacks.onLibraryFolderAction();
                });
        folderButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
                PocketUi.icon(context, "pi_folder", PocketUi.textColor(context)), null, null, null);
        folderButton.setCompoundDrawablePadding(PocketUi.dp(context, 6));

        LinearLayout tools = PocketUi.row(context);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView tabsScroll = new HorizontalScrollView(context);
        tabsScroll.setHorizontalScrollBarEnabled(false);
        tabsScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        tabsScroll.setClipToPadding(false);
        filters = PocketUi.row(context);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        filters.setTag("library-filters");
        tabsScroll.addView(filters, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tools.addView(tabsScroll, PocketUi.weight());
        continueButton = PocketUi.button(context, "Continue", PocketUi.Kind.QUIET,
                view -> continueGame());
        continueButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
                PocketUi.icon(context, "pi_play", PocketUi.accentColor(context)), null, null, null);
        continueButton.setCompoundDrawablePadding(PocketUi.dp(context, 4));
        tools.addView(continueButton, PocketUi.wrap());
        LinearLayout.LayoutParams folderParams = PocketUi.wrap();
        folderParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        tools.addView(folderButton, folderParams);
        root.addView(tools);

        headerTools = PocketUi.row(context);
        findAction = homeAction("Find", "ic_search", view -> findDialog());
        sortAction = homeAction("Sort", "ic_sort", view -> chooseSort());
        viewAction = homeAction("Grid", viewIcon(HomeViews.GRID), view -> cycleView());
        viewAction.icon.setOnLongClickListener(view -> {
            chooseView();
            return true;
        });
        for (HomeAction action : new HomeAction[] {findAction, sortAction, viewAction}) {
            LinearLayout.LayoutParams actionParams = PocketUi.wrap();
            actionParams.leftMargin = PocketUi.dp(context, 2);
            actionParams.rightMargin = PocketUi.dp(context, 2);
            headerTools.addView(action.view, actionParams);
        }

        count = PocketUi.small(context, "");
        count.setPadding(0, PocketUi.dp(context, PocketUi.SPACE_2), 0,
                PocketUi.dp(context, PocketUi.SPACE_2));
        root.addView(count);

        scroll = new ScrollView(context);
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

        dockBar = PocketUi.row(context);
        dockBar.setGravity(Gravity.CENTER);
        int dockPad = PocketUi.dp(context, 8);
        dockBar.setPadding(dockPad, dockPad, dockPad, dockPad);
        dockBar.setBackground(PocketUi.round(context, PocketUi.tonalSurfaceColor(context),
                26, PocketUi.mutedColor(context), 1));
        dockBar.setElevation(PocketUi.dp(context, 4));
        dockBar.setVisibility(View.GONE);
        addDockAction("Find", "ic_search", this::findDialog);
        addDockAction("Sort", "ic_sort", this::chooseSort);
        dockViewAction = addDockAction("Grid", viewIcon(HomeViews.GRID), this::cycleView);
        dockViewAction.icon.setOnLongClickListener(view -> {
            chooseView();
            return true;
        });
        root.addView(dockBar, PocketUi.gapTop(context, PocketUi.SPACE_2));
        dockBar.setOnApplyWindowInsetsListener((view, insets) -> {
            int bottom = insets.getSystemWindowInsetBottom();
            view.setPadding(dockPad, dockPad, dockPad, dockPad + bottom);
            return insets;
        });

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

        scroll.setOnScrollChangeListener((View view, int x, int y, int oldX, int oldY) -> {
            if (model == null || !model.dock || model.games.isEmpty()) return;
            boolean away = y > oldY + PocketUi.dp(context, 2);
            boolean show = y <= 0 || !away;
            dockBar.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
        });

        render(model);
    }

    View view() {
        return root;
    }

    View headerTools() {
        return headerTools;
    }

    private HomeAction homeAction(String label, String iconName, View.OnClickListener action) {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView icon = PocketUi.iconButton(context, iconName, label,
                PocketUi.Kind.QUIET, action);
        TextView caption = PocketUi.text(context, label, 10, PocketUi.accentColor(context), 700);
        caption.setGravity(Gravity.CENTER);
        caption.setSingleLine(true);
        column.addView(icon);
        column.addView(caption);
        return new HomeAction(column, icon, caption);
    }

    private HomeAction addDockAction(String label, String icon, Runnable action) {
        HomeAction homeAction = homeAction(label, icon, view -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        dockBar.addView(homeAction.view, params);
        return homeAction;
    }

    private void cycleView() {
        if (callbacks != null && model != null) {
            callbacks.onViewChanged(HomeViews.next(model.view));
        }
    }

    private void continueGame() {
        GameItem game = continueItem;
        if (game == null || callbacks == null) return;
        callbacks.onGameSelected(game.id);
        callbacks.onPlay(game.id);
    }

    private void chooseView() {
        Activity activity = PocketUi.activityOf(context);
        int selected = model == null ? HomeViews.GRID : model.view;
        PocketUi.choose(activity, "Home view", HomeViews.LABELS, selected,
                which -> { if (callbacks != null) callbacks.onViewChanged(which); });
    }

    private void chooseSort() {
        Activity activity = PocketUi.activityOf(context);
        String current = model == null ? LibrarySort.LAST : model.sort;
        PocketUi.choose(activity, "Sort games", LibrarySort.LABELS,
                LibrarySort.index(current), which -> {
                    if (callbacks != null) callbacks.onSortChanged(LibrarySort.MODES[which]);
                });
    }

    /** Rebuild the pad key bar after hotplug or selection changes. */
    void refreshKeyBar() {
        boolean wide = context.getResources().getConfiguration().screenWidthDp >= 600;
        boolean show = Pads.connected(context) && wide && model != null && !model.games.isEmpty();
        keyBar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        keyBar.setBackground(PocketUi.keyBarLine(context));
        keyBar.removeAllViews();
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
        shelf = null;
        String findLabel = next.query.isEmpty() ? "Find" : next.query;
        findAction.label.setText(findLabel);
        findAction.icon.setContentDescription(next.query.isEmpty()
                ? "Find games" : "Find games: " + next.query);
        viewAction.label.setText(HomeViews.label(next.view));
        viewAction.icon.setImageDrawable(PocketUi.icon(context, viewIcon(next.view),
                PocketUi.textColor(context)));
        viewAction.icon.setContentDescription("View: " + HomeViews.label(next.view)
                + ". Press for next view, hold to choose");
        dockViewAction.label.setText(HomeViews.label(next.view));
        dockViewAction.icon.setImageDrawable(PocketUi.icon(context, viewIcon(next.view),
                PocketUi.textColor(context)));
        headerTools.setVisibility(next.dock || next.games.size() < 2
                ? View.GONE : View.VISIBLE);
        dockBar.setVisibility(next.dock && next.games.size() >= 2
                ? View.VISIBLE : View.GONE);
        continueItem = null;
        if (next.filter == LibraryReadiness.FILTER_ALL && next.query.isEmpty() && !next.dock) {
            String latestId = RecentGames.latest(context);
            for (GameItem game : next.games) {
                if (!game.ready || game.building || game.lastPlayed <= 0) continue;
                if (continueItem == null || game.lastPlayed > continueItem.lastPlayed) {
                    continueItem = game;
                }
            }
            if (latestId != null) {
                for (GameItem game : next.games) {
                    if (game.id.equalsIgnoreCase(latestId) && game.ready && !game.building) {
                        continueItem = game;
                        break;
                    }
                }
            }
        }
        continueButton.setVisibility(continueItem == null ? View.GONE : View.VISIBLE);
        if (continueItem != null) {
            continueButton.setText(PocketUi.joined("Continue", continueItem.title));
            continueButton.setContentDescription("Continue playing " + continueItem.title);
        }
        count.setText(next.count);
        folderButton.setText(next.folderActionLabel);
        filters.removeAllViews();
        filters.setVisibility(next.showFilterTabs ? View.VISIBLE : View.GONE);
        if (next.showFilterTabs) {
            addFilter("All " + next.allCount, LibraryReadiness.FILTER_ALL);
            if (next.showBuildingFilter) {
                addFilter("Building " + next.buildingCount, LibraryReadiness.FILTER_BUILDING);
            }
            if (next.readyCount > 0) {
                addFilter("Ready " + next.readyCount, LibraryReadiness.FILTER_READY);
            }
            if (next.buildNeededCount > 0) {
                addFilter("Build needed " + next.buildNeededCount,
                        LibraryReadiness.FILTER_BUILD_NEEDED);
            }
        }

        gameCards.clear();
        pinnedStatus = null;
        pinnedBody = null;
        pinnedPercent = null;
        pinnedBar = null;
        selectedTitleView = null;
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
        int widthDp = context.getResources().getConfiguration().screenWidthDp;
        int heightDp = context.getResources().getConfiguration().screenHeightDp;
        if (next.view == HomeViews.COMPACT) {
            renderCompact(next);
        } else if (next.view == HomeViews.ROW || next.view == HomeViews.CAROUSEL) {
            renderShelf(next, widthDp, heightDp);
        } else {
            renderGrid(next, widthDp);
        }
        refreshKeyBar();
    }

    private void renderGrid(Model next, int widthDp) {
        int columns = HomeViews.columns(next.view, widthDp);
        int cellDp = LibraryCovers.cellDp(widthDp, columns);
        boolean showMeta = next.view != HomeViews.COVERS;
        LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setFocusable(false);
        LinearLayout row = null;
        int selected = selectedIndex(next.games);
        for (int index = 0; index < next.games.size(); index++) {
            if (index % columns == 0) {
                row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.TOP);
                row.setFocusable(false);
                grid.addView(row, PocketUi.gapBottom(context, PocketUi.GAP));
            }
            View tile = coverTile(next.games.get(index), cellDp, index == selected, showMeta);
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
                if (i < columns - 1) cell.rightMargin = PocketUi.dp(context, PocketUi.GAP);
                row.addView(spacer, cell);
            }
        }
        list.addView(grid, PocketUi.fill());
        if (next.view == HomeViews.COVERS) {
            selectedTitleView = PocketUi.label(context, next.games.get(selected).title);
            selectedTitleView.setGravity(Gravity.CENTER);
            selectedTitleView.setPadding(0, PocketUi.dp(context, PocketUi.SPACE_2), 0,
                    PocketUi.dp(context, PocketUi.SPACE_2));
            list.addView(selectedTitleView, 0);
        }
    }

    private void renderCompact(Model next) {
        int selected = selectedIndex(next.games);
        for (int i = 0; i < next.games.size(); i++) {
            View row = compactTile(next.games.get(i), i == selected);
            list.addView(row, PocketUi.gapBottom(context, PocketUi.SPACE_1));
            PocketUi.enter(row, i * 18L);
        }
    }

    private void renderShelf(Model next, int widthDp, int heightDp) {
        int selected = selectedIndex(next.games);
        boolean upright = heightDp > widthDp;
        int contentDp = Math.max(0, Math.min(widthDp, 900) - 40);
        int largeDp = Math.max(96, Math.min(256,
                HomeViews.bigCover(next.view, contentDp, heightDp, upright,
                        next.view == HomeViews.CAROUSEL ? 88 : 54)));
        int smallDp = HomeViews.smallCover(next.view, largeDp);
        List<View> tiles = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < next.games.size(); i++) {
            GameItem game = next.games.get(i);
            tiles.add(coverTile(game, largeDp, i == selected, true));
            ids.add(game.id);
        }
        boolean carousel = next.view == HomeViews.CAROUSEL;
        shelf = new HomeShelf(context, carousel, index -> {
            if (index < 0 || index >= next.games.size()) return;
            GameItem game = next.games.get(index);
            selectedId = game.id;
            refreshKeyBar();
            if (callbacks != null) callbacks.onGameSelected(game.id);
        });
        shelf.setItems(tiles, ids, selected, PocketUi.dp(context, largeDp),
                PocketUi.dp(context, smallDp), PocketUi.dp(context, carousel ? 16 : 14));
        list.addView(shelf, PocketUi.fill());
    }

    private boolean moveShelfFocus(GameItem game, int direction) {
        return shelf != null && shelf.focusAdjacent(game.id, direction);
    }

    private void selectGame(GameItem game) {
        selectedId = game.id;
        if (selectedTitleView != null) selectedTitleView.setText(game.title);
        if (shelf != null) shelf.selectById(game.id, true);
        refreshKeyBar();
        if (callbacks != null) callbacks.onGameSelected(game.id);
    }

    private static String viewIcon(int view) {
        return HomeViews.icon(view);
    }

    private void chooseView() {
        Activity activity = PocketUi.activityOf(context);
        int selected = model == null ? HomeViews.GRID : model.view;
        LinearLayout options = new LinearLayout(context);
        options.setOrientation(LinearLayout.VERTICAL);
        android.widget.RadioGroup group = new android.widget.RadioGroup(context);
        android.widget.RadioButton[] buttons = new android.widget.RadioButton[HomeViews.COUNT];
        for (int i = 0; i < HomeViews.COUNT; i++) {
            android.widget.RadioButton option = new android.widget.RadioButton(context);
            option.setId(View.generateViewId());
            option.setText(HomeViews.label(i));
            option.setTag(i);
            option.setMinHeight(PocketUi.dp(context, 48));
            android.graphics.drawable.Drawable icon = PocketUi.icon(context,
                    HomeViews.icon(i), PocketUi.textColor(context));
            if (icon != null) {
                option.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null);
                option.setCompoundDrawablePadding(PocketUi.dp(context, 12));
            }
            buttons[i] = option;
            group.addView(option, new android.widget.RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        buttons[selected].setChecked(true);
        options.addView(group, PocketUi.fill());
        AlertDialog dialog = PocketUi.sheet(activity, "Home view", options)
                .setNegativeButton("Cancel", null).create();
        group.setOnCheckedChangeListener((view, id) -> {
            View checked = group.findViewById(id);
            if (checked == null) return;
            int choice = (Integer) checked.getTag();
            if (choice == selected) return;
            if (callbacks != null) callbacks.onViewChanged(choice);
            checked.postDelayed(dialog::dismiss, 160);
        });
        dialog.show();
    }

    private View compactTile(GameItem game, boolean first) {
        LinearLayout row = PocketUi.row(context);
        row.setFocusable(true);
        row.setClickable(true);
        row.setPadding(PocketUi.dp(context, 8), PocketUi.dp(context, 8),
                PocketUi.dp(context, 12), PocketUi.dp(context, 8));
        row.setBackground(PocketUi.ripple(context,
                PocketUi.round(context, PocketUi.tonalSurfaceColor(context),
                        PocketUi.RADIUS_CARD, 0, 0)));
        FrameLayout artFrame = new FrameLayout(context);
        int artDp = 60;
        TextView art = PocketUi.tile(context, game.title, artDp);
        if (game.iconPath != null) {
            android.graphics.Bitmap bitmap = BitmapFactory.decodeFile(game.iconPath);
            if (bitmap != null) PocketUi.tileIcon(art, bitmap);
        }
        artFrame.addView(art, new FrameLayout.LayoutParams(
                PocketUi.dp(context, artDp), PocketUi.dp(context, artDp)));
        row.addView(artFrame);
        LinearLayout info = new LinearLayout(context);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoParams = PocketUi.weight();
        infoParams.leftMargin = PocketUi.dp(context, 12);
        row.addView(info, infoParams);
        TextView title = PocketUi.label(context, game.title);
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(title);
        TextView status = PocketUi.small(context, game.status);
        status.setTag("build-status");
        status.setMaxLines(2);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(status);
        if (game.playTime > 0) {
            TextView time = PocketUi.caption(context, PlayLedger.text(game.playTime));
            info.addView(time);
        }
        gameCards.put(game.id, row);
        wireGameActions(row, art, title, game, first);
        return row;
    }

    private int selectedIndex(List<GameItem> games) {
        if (games == null || games.isEmpty()) return 0;
        if (selectedId != null) {
            for (int i = 0; i < games.size(); i++) {
                if (selectedId.equals(games.get(i).id)) return i;
            }
        }
        return 0;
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

    private int stepFilter(int filter, int direction) {
        List<Integer> shown = new ArrayList<>();
        shown.add(LibraryReadiness.FILTER_ALL);
        if (model.showBuildingFilter) shown.add(LibraryReadiness.FILTER_BUILDING);
        if (model.readyCount > 0) shown.add(LibraryReadiness.FILTER_READY);
        if (model.buildNeededCount > 0) shown.add(LibraryReadiness.FILTER_BUILD_NEEDED);
        int index = shown.indexOf(filter);
        if (index < 0 || shown.size() < 2) return filter;
        return shown.get((index + direction + shown.size()) % shown.size());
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
        boolean selected = model != null && model.filter == filter;
        LinearLayout tab = new LinearLayout(context);
        tab.setOrientation(LinearLayout.VERTICAL);
        TextView text = PocketUi.text(context, label, 16,
                selected ? PocketUi.accentColor(context) : PocketUi.mutedColor(context),
                selected ? 700 : 600);
        text.setSingleLine(true);
        text.setPadding(PocketUi.dp(context, 6), PocketUi.dp(context, 10),
                PocketUi.dp(context, 6), PocketUi.dp(context, 6));
        tab.addView(text);
        View bar = new View(context);
        bar.setBackground(PocketUi.round(context, PocketUi.accentColor(context), 2, 0, 0));
        bar.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(context, 3));
        barParams.leftMargin = barParams.rightMargin = PocketUi.dp(context, 6);
        barParams.bottomMargin = PocketUi.dp(context, 6);
        tab.addView(bar, barParams);
        tab.setBackground(PocketUi.ripple(context,
                PocketUi.round(context, Color.TRANSPARENT, 12, 0, 0)));
        tab.setClickable(true);
        tab.setFocusable(true);
        tab.setSelected(selected);
        tab.setTag(filter);
        tab.setContentDescription(label + (selected ? ", tab, selected" : ", tab"));
        tab.setOnClickListener(view -> {
            if (callbacks != null && model.filter != filter) callbacks.onFilterChanged(filter);
        });
        tab.setOnKeyListener((view, keyCode, event) -> {
            Haptics.focusKey(view, event);
            if (event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() != 0
                    || (keyCode != KeyEvent.KEYCODE_BUTTON_L1
                    && keyCode != KeyEvent.KEYCODE_BUTTON_R1)) return false;
            int next = stepFilter(model.filter,
                    keyCode == KeyEvent.KEYCODE_BUTTON_R1 ? 1 : -1);
            if (next != model.filter && callbacks != null) callbacks.onFilterChanged(next);
            return true;
        });
        LinearLayout.LayoutParams params = PocketUi.wrap();
        if (filters.getChildCount() > 0) params.leftMargin = PocketUi.dp(context, 14);
        filters.addView(tab, params);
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
        return coverTile(game, cellDp, first, true);
    }

    private View coverTile(GameItem game, int cellDp, boolean first, boolean showMeta) {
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

        TextView title = null;
        if (showMeta) {
            title = PocketUi.label(context, game.title);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setGravity(Gravity.CENTER_HORIZONTAL);
            title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams titleParams = PocketUi.fill();
            titleParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_1);
            cell.addView(title, titleParams);
        }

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
        if (showMeta) cell.addView(readiness, PocketUi.gapTop(context, PocketUi.SPACE_1));
        String detail = !game.buildDetail.isEmpty() ? game.buildDetail : game.status;
        if (showMeta && !detail.isEmpty() && game.building) {
            TextView detailView = PocketUi.caption(context, detail);
            detailView.setTag("build-detail");
            detailView.setGravity(Gravity.CENTER_HORIZONTAL);
            detailView.setMaxLines(2);
            cell.addView(detailView, PocketUi.fill());
        }

        wireGameActions(cover, art, title, game, first, readinessLabel);
        return cell;
    }

    private void wireGameActions(View target, View art, TextView title, GameItem game,
            boolean first) {
        wireGameActions(target, art, title, game, first,
                game.building ? game.status : game.ready ? "Ready" : "Build needed");
    }

    private void wireGameActions(View target, View art, TextView title, GameItem game,
            boolean first, CharSequence readinessLabel) {
        target.setContentDescription(game.title + ", " + readinessLabel);
        if (first) target.setFocusedByDefault(true);
        target.setOnFocusChangeListener((view, focused) -> {
            if (title != null) {
                title.setTextColor(focused ? PocketUi.bananaColor() : PocketUi.textColor(context));
            }
            if (model == null || !HomeViews.shelf(model.view)) {
                Motion.focus(art, focused, false);
            }
            if (focused) {
                selectGame(game);
            }
        });
        target.setOnKeyListener((view, keyCode, event) -> {
            Haptics.focusKey(view, event);
            if (shelf != null && model != null && HomeViews.shelf(model.view)
                    && (keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                    || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    moveShelfFocus(game,
                            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                }
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_BUTTON_A) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    target.performClick();
                }
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_BUTTON_Y && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getRepeatCount() == 0 && callbacks != null) {
                selectGame(game);
                callbacks.onGameOptions(game.id);
                return true;
            }
            return false;
        });
        // Peanuts Home: Ready → Play; Build needed → Manage/Build sheet; Building → cover progress.
        View.OnClickListener open = Feel.launch(view -> {
            if (callbacks == null) return;
            selectGame(game);
            if (game.building) callbacks.onOpenBuildProgress(game.id);
            else if (game.ready) callbacks.onPlay(game.id);
            else callbacks.onGameOptions(game.id);
        });
        target.setOnClickListener(open);
        target.setOnLongClickListener(view -> {
            if (callbacks == null) return false;
            Haptics.play(view, Haptics.Word.HEAVY);
            selectGame(game);
            callbacks.onGameOptions(game.id);
            return true;
        });
    }

    private static String required(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("game id and title are required");
        }
        return value;
    }
}
