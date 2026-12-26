package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.BitmapFactory;
import android.graphics.Insets;
import android.graphics.Rect;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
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
    private static final int GRID_ENTER_ROWS = 3;

    interface Callbacks {
        void onSearchChanged(String query);
        void onFilterChanged(int filter);
        void onSortChanged(String sort);
        default void onGroupSortChanged(boolean grouped) {}
        void onViewChanged(int view);
        void onZoomChanged(int view, int zoom);
        void onBuildAll();
        void onGameSelected(String gameId);
        void onBuild(String gameId);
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
        final String storageLabel;
        final int storagePermille;
        final boolean storageAvailable;

        BuildProgress(String title, String status, String body, String percentLabel,
                int percent, boolean indeterminate, String iconPath,
                String storageLabel, int storagePermille, boolean storageAvailable) {
            this.title = title == null ? "Building" : title;
            this.status = status == null ? "" : status;
            this.body = body == null ? "" : body;
            this.percentLabel = percentLabel == null ? "" : percentLabel;
            this.percent = Math.max(0, Math.min(100, percent));
            this.indeterminate = indeterminate;
            this.iconPath = iconPath;
            this.storageLabel = storageLabel == null ? "" : storageLabel;
            this.storagePermille = Math.max(0, Math.min(1000, storagePermille));
            this.storageAvailable = storageAvailable;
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
        final boolean showBuildAll;
        final BuildProgress pinnedProgress;
        /** Peanuts first-run card when no packs folder is set. */
        final boolean setupEmpty;
        final int view;
        final String sort;
        final boolean dock;
        final boolean split;
        final int zoom;
        final boolean groupSort;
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
                    0, 0, 0, 0, false, false, false, 0, games);
        }

        Model(String query, int filter, String count, String emptyMessage,
                String folderActionLabel, boolean showBuildingFilter,
                BuildProgress pinnedProgress, boolean setupEmpty, int view, String sort,
                boolean dock, int allCount, int buildingCount, int readyCount,
                int buildNeededCount, boolean showFilterTabs, boolean showBuildAll,
                boolean split, int zoom, List<GameItem> games) {
            this(query, filter, count, emptyMessage, folderActionLabel, showBuildingFilter,
                    pinnedProgress, setupEmpty, view, sort, dock, allCount, buildingCount,
                    readyCount, buildNeededCount, showFilterTabs, showBuildAll, split, zoom,
                    true, games);
        }

        Model(String query, int filter, String count, String emptyMessage,
                String folderActionLabel, boolean showBuildingFilter,
                BuildProgress pinnedProgress, boolean setupEmpty, int view, String sort,
                boolean dock, int allCount, int buildingCount, int readyCount,
                int buildNeededCount, boolean showFilterTabs, boolean showBuildAll,
                boolean split, int zoom, boolean groupSort, List<GameItem> games) {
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
            this.showBuildAll = showBuildAll;
            this.showFilterTabs = showFilterTabs;
            this.pinnedProgress = pinnedProgress;
            this.setupEmpty = setupEmpty;
            this.view = HomeViews.clamp(view);
            this.sort = LibrarySort.MODES[LibrarySort.index(sort)];
            this.dock = dock;
            this.split = split;
            this.zoom = zoom;
            this.groupSort = groupSort;
            this.games = Collections.unmodifiableList(new ArrayList<>(games == null
                    ? Collections.emptyList() : games));
        }
    }

    private final Context context;
    private final Callbacks callbacks;
    private final HomeFrame root;
    private final FrameLayout pageContainer;
    private final LinearLayout page;
    private final int pageBottomPadding;
    private View scrollingHeader;
    private final LinearLayout contentArea;
    private final ScrollView detailsScroll;
    private final LinearLayout detailsPane;
    private final Button folderButton;
    private final LinearLayout tools;
    private final LinearLayout continuePill;
    private final TextView continuePillIcon;
    private final TextView continuePillTitle;
    private final LinearLayout headerTools;
    private final HomeAction findAction;
    private final HomeAction sortAction;
    private final HomeAction viewAction;
    private final HomeAction buildAllAction;
    private final HomeAction dockFindAction;
    private final HomeAction dockSortAction;
    private final HomeAction dockViewAction;
    private final HomeAction dockBuildAction;
    private final HorizontalScrollView tabsScroll;
    private final LinearLayout filters;
    private final FrameLayout pinnedFilterBar;
    private final HorizontalScrollView pinnedTabsScroll;
    private final LinearLayout pinnedFilters;
    private final LibraryLetterRail letterRail;
    private final LinearLayout list;
    private final TextView count;
    private final LinearLayout keyBar;
    private final LinearLayout dockBar;
    private final ScrollView scroll;
    private final LinearLayout dockSearchBar;
    private final EditText dockSearchField;
    private final Button dockSearchClose;
    private Model model;
    private String selectedId;
    private HomeShelf shelf;
    private GameItem continueItem;
    private final Map<String, View> gameCards = new HashMap<>();
    private final Map<String, View> gameFocusTargets = new HashMap<>();
    private LazyLibraryGrid lazyGrid;
    private TextView pinnedStatus;
    private TextView pinnedBody;
    private TextView pinnedPercent;
    private ProgressBar pinnedBar;
    private TextView pinnedStorageLabel;
    private ProgressBar pinnedStorageBar;
    private LinearLayout selectedShelfFacts;
    private LinearLayout selectedShelfActions;
    private TextView selectedShelfStatus;
    private TextView selectedShelfDetail;
    private boolean shelfFactsBeside;
    private boolean showShelfActions;
    private LinearLayout shelfStage;
    private boolean shelfScrollLocked;
    private boolean shelfFitFallback;
    private String shelfFitKey;
    private int shelfFitLargeDp = -1;
    private TextView splitStatus;
    private Button splitPrimary;
    private boolean dockAway;
    private boolean dockFinding;
    private int bottomInset;
    private String lastRenderSignature;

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
        root = new HomeFrame(context);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setClipChildren(false);
        root.setClipToPadding(false);
        page = PocketUi.page(context);
        page.setOrientation(LinearLayout.VERTICAL);
        // Slightly tighter than the shared page inset: 8→4 dp above, 24→20 dp below.
        page.setPadding(page.getPaddingLeft(), PocketUi.dp(context, PocketUi.SPACE_1),
                page.getPaddingRight(), PocketUi.dp(context, PocketUi.SPACE_5));
        pageBottomPadding = page.getPaddingBottom();
        pageContainer = new FrameLayout(context);
        pageContainer.setClipChildren(false);
        pageContainer.setClipToPadding(false);

        // The Launcher supplies its app header as the first row of this scrollable page.
        folderButton = PocketUi.button(context, model.folderActionLabel, PocketUi.Kind.QUIET,
                view -> {
                    if (callbacks != null) callbacks.onLibraryFolderAction();
                });
        folderButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
                PocketUi.icon(context, "pi_folder", PocketUi.textColor(context)), null, null, null);
        folderButton.setCompoundDrawablePadding(PocketUi.dp(context, 6));

        tools = PocketUi.row(context);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tabsScroll = new HorizontalScrollView(context);
        tabsScroll.setHorizontalScrollBarEnabled(false);
        tabsScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        tabsScroll.setClipToPadding(false);
        filters = PocketUi.row(context);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        filters.setTag("library-filters");
        tabsScroll.addView(filters, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tools.addView(tabsScroll, PocketUi.weight());
        continuePill = PocketUi.row(context);
        continuePill.setGravity(Gravity.CENTER_VERTICAL);
        int continuePad = PocketUi.dp(context, 6);
        continuePill.setPadding(continuePad, continuePad, PocketUi.dp(context, 14), continuePad);
        continuePill.setBackground(PocketUi.ripple(context,
                PocketUi.round(context, PocketUi.col(context, ThemeIds.Role.TINT), 21, 0, 0)));
        continuePillIcon = PocketUi.tile(context, "", 30);
        continuePill.addView(continuePillIcon, new LinearLayout.LayoutParams(
                PocketUi.dp(context, 30), PocketUi.dp(context, 30)));
        LinearLayout continueWords = PocketUi.column(context);
        continueWords.addView(PocketUi.text(context, "Continue", 11,
                PocketUi.accentColor(context), 800));
        continuePillTitle = PocketUi.text(context, "", 14, PocketUi.textColor(context), 700);
        continuePillTitle.setSingleLine(true);
        continuePillTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        continuePillTitle.setMaxWidth(PocketUi.dp(context, 220));
        continueWords.addView(continuePillTitle);
        LinearLayout.LayoutParams continueWordsParams = PocketUi.wrap();
        continueWordsParams.leftMargin = PocketUi.dp(context, 10);
        continuePill.addView(continueWords, continueWordsParams);
        continuePill.setFocusable(true);
        continuePill.setClickable(true);
        continuePill.setOnClickListener(view -> continueGame());
        continuePill.setOnKeyListener((view, keyCode, event) -> {
            Haptics.focusKey(view, event);
            if (keyCode != KeyEvent.KEYCODE_BUTTON_A) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                view.performClick();
            }
            return true;
        });
        continuePill.setVisibility(View.GONE);
        tools.addView(continuePill, PocketUi.wrap());
        LinearLayout.LayoutParams folderParams = PocketUi.wrap();
        folderParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        tools.addView(folderButton, folderParams);
        headerTools = PocketUi.row(context);
        findAction = homeAction("Find", "ic_search", view -> findDialog());
        sortAction = homeAction("Sort", "ic_sort", view -> chooseSort());
        viewAction = homeAction("Grid", viewIcon(HomeViews.GRID), view -> cycleView());
        buildAllAction = homeAction("Build all", "ic_build", view -> {
            if (callbacks != null) callbacks.onBuildAll();
        });
        viewAction.icon.setOnLongClickListener(view -> {
            chooseView();
            return true;
        });
        for (HomeAction action : new HomeAction[] {
                findAction, sortAction, viewAction, buildAllAction}) {
            LinearLayout.LayoutParams actionParams = PocketUi.wrap();
            actionParams.leftMargin = PocketUi.dp(context, 2);
            actionParams.rightMargin = PocketUi.dp(context, 2);
            headerTools.addView(action.view, actionParams);
        }

        count = PocketUi.small(context, "");
        count.setPadding(0, PocketUi.dp(context, PocketUi.SPACE_2), 0,
                PocketUi.dp(context, PocketUi.SPACE_2));
        count.setVisibility(View.GONE);
        scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        // ScrollView is focusable by default and steals D-pad from the covers.
        scroll.setFocusable(false);
        scroll.setFocusableInTouchMode(false);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        scroll.addView(pageContainer, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        pageContainer.addView(page, new FrameLayout.LayoutParams(
                PocketUi.dp(context, pageWidthDp()),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setFocusable(false);
        list.setClipToPadding(false);
        contentArea = new LinearLayout(context);
        contentArea.setOrientation(LinearLayout.HORIZONTAL);
        contentArea.setClipChildren(false);
        contentArea.addView(list, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        detailsScroll = new ScrollView(context);
        detailsScroll.setFillViewport(true);
        detailsScroll.setClipToPadding(false);
        detailsPane = new LinearLayout(context);
        detailsPane.setOrientation(LinearLayout.VERTICAL);
        detailsPane.setClipChildren(false);
        detailsScroll.addView(detailsPane, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        contentArea.addView(detailsScroll, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0));
        detailsScroll.setVisibility(View.GONE);
        page.addView(contentArea, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dockBar = PocketUi.row(context);
        dockBar.setGravity(Gravity.CENTER);
        dockBar.setPadding(PocketUi.dp(context, 18), PocketUi.dp(context, 8),
                PocketUi.dp(context, 18), PocketUi.dp(context, 6));
        dockBar.setBackground(PocketUi.round(context, PocketUi.surfaceColor(context),
                26, PocketUi.outlineColor(context), 1));
        dockBar.setElevation(PocketUi.dp(context, 6));
        dockBar.setVisibility(View.GONE);
        dockFindAction = addDockAction("Find", "ic_search", this::openDockFind);
        dockSortAction = addDockAction("Sort", "ic_sort", this::chooseSort);
        dockViewAction = addDockAction("Grid", viewIcon(HomeViews.GRID), this::cycleView);
        dockBuildAction = addDockAction("Build all", "ic_build", () -> {
            if (callbacks != null) callbacks.onBuildAll();
        });
        dockViewAction.icon.setOnLongClickListener(view -> {
            chooseView();
            return true;
        });
        FrameLayout.LayoutParams dockParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        dockParams.bottomMargin = PocketUi.dp(context, 14);
        root.addView(dockBar, dockParams);

        dockSearchBar = new LinearLayout(context);
        dockSearchBar.setOrientation(LinearLayout.HORIZONTAL);
        dockSearchBar.setGravity(Gravity.CENTER_VERTICAL);
        dockSearchBar.setPadding(PocketUi.dp(context, 12), PocketUi.dp(context, 4),
                PocketUi.dp(context, 6), PocketUi.dp(context, 4));
        dockSearchBar.setBackground(PocketUi.round(context, PocketUi.surfaceColor(context),
                28, PocketUi.accentColor(context), 2));
        dockSearchBar.setElevation(PocketUi.dp(context, 6));
        ImageView searchIcon = new ImageView(context);
        searchIcon.setImageDrawable(PocketUi.icon(context, "ic_search",
                PocketUi.accentColor(context)));
        dockSearchBar.addView(searchIcon, new LinearLayout.LayoutParams(
                PocketUi.dp(context, 24), PocketUi.dp(context, 24)));
        dockSearchField = new EditText(context);
        dockSearchField.setSingleLine(true);
        dockSearchField.setHint("Search games");
        dockSearchField.setTextColor(PocketUi.textColor(context));
        dockSearchField.setHintTextColor(PocketUi.mutedColor(context));
        dockSearchField.setTextSize(16);
        dockSearchField.setBackgroundColor(Color.TRANSPARENT);
        dockSearchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        PocketUi.halfScreenKeyboard(dockSearchField);
        dockSearchField.setPadding(PocketUi.dp(context, 10), 0,
                PocketUi.dp(context, 8), 0);
        dockSearchBar.addView(dockSearchField, new LinearLayout.LayoutParams(
                0, PocketUi.dp(context, 52), 1));
        dockSearchClose = PocketUi.button(context, "Done", PocketUi.Kind.QUIET,
                view -> {
                    if (dockSearchField.getText().length() > 0) dockSearchField.setText("");
                    else closeDockFind();
                });
        dockSearchBar.addView(dockSearchClose, PocketUi.wrap());
        dockSearchBar.setVisibility(View.GONE);
        FrameLayout.LayoutParams searchParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        searchParams.leftMargin = searchParams.rightMargin = PocketUi.dp(context, 16);
        searchParams.bottomMargin = PocketUi.dp(context, 14);
        root.addView(dockSearchBar, searchParams);
        pinnedFilterBar = new FrameLayout(context);
        pinnedFilterBar.setBackgroundColor(PocketUi.surfaceColor(context));
        pinnedFilterBar.setElevation(PocketUi.dp(context, 4));
        pinnedFilterBar.setVisibility(View.GONE);
        pinnedFilterBar.setContentDescription("Pinned library filters");
        pinnedTabsScroll = new HorizontalScrollView(context);
        pinnedTabsScroll.setHorizontalScrollBarEnabled(false);
        pinnedTabsScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        pinnedTabsScroll.setClipToPadding(false);
        pinnedFilters = PocketUi.row(context);
        pinnedFilters.setGravity(Gravity.CENTER_VERTICAL);
        pinnedFilters.setPadding(PocketUi.dp(context, 18), 0,
                PocketUi.dp(context, 18), 0);
        pinnedTabsScroll.addView(pinnedFilters, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        pinnedFilterBar.addView(pinnedTabsScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(pinnedFilterBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP));
        letterRail = new LibraryLetterRail(context, this::jumpToLetter);
        letterRail.setVisibility(View.GONE);
        root.addView(letterRail);
        dockSearchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable value) {
                dockSearchClose.setText(value.length() == 0 ? "Done" : "Clear");
                if (dockFinding && model != null
                        && !value.toString().trim().equals(model.query)
                        && callbacks != null) {
                    callbacks.onSearchChanged(value.toString().trim());
                }
            }
        });
        dockSearchField.setOnEditorActionListener((view, actionId, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId != EditorInfo.IME_ACTION_SEARCH && !enter) return false;
            closeDockFind();
            return true;
        });
        dockSearchField.setOnKeyListener((view, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP
                    && dockFinding) {
                closeDockFind();
                return true;
            }
            return false;
        });
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsets.Type.ime());
            bottomInset = Math.max(bars.bottom, ime.bottom);
            updateDockInsets();
            updateBottomSpace();
            return insets;
        });
        root.requestApplyInsets();

        // Console-style footer: face-button glyphs when a pad is connected on a wide screen.
        keyBar = new LinearLayout(context);
        keyBar.setOrientation(LinearLayout.HORIZONTAL);
        keyBar.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        keyBar.setMinimumHeight(PocketUi.dp(context, 40));
        keyBar.setBackground(PocketUi.keyBarLine(context));
        keyBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams keyParams = PocketUi.fill();
        keyParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        page.addView(keyBar, keyParams);

        scroll.setOnScrollChangeListener((View view, int x, int y, int oldX, int oldY) -> {
            if (shelfScrollLocked && y != 0) {
                scroll.scrollTo(0, 0);
                return;
            }
            updatePinnedFilterVisibility();
            positionLetterRail();
            updateSplitPanePosition();
            if (model == null || !model.dock || model.allCount == 0 || dockFinding) return;
            boolean nextAway = dockAway;
            if (y <= 0 || y < oldY - PocketUi.dp(context, 2)) nextAway = false;
            else if (y > oldY + PocketUi.dp(context, 2)) nextAway = true;
            if (nextAway != dockAway) {
                dockAway = nextAway;
                updateDockVisibility(true);
            }
        });

        render(model);
    }

    View view() {
        return root;
    }

    void setScrollingHeader(View header) {
        if (scrollingHeader == header
                && (header == null || header.getParent() == page)) return;
        if (scrollingHeader != null && scrollingHeader.getParent() == page) {
            page.removeView(scrollingHeader);
        }
        scrollingHeader = header;
        if (header != null) {
            if (header.getParent() instanceof ViewGroup) {
                ((ViewGroup) header.getParent()).removeView(header);
            }
            page.addView(header, 0, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private int pageWidthDp() {
        return Math.max(1, Math.min(900,
                context.getResources().getConfiguration().screenWidthDp));
    }

    private void updatePageWidth() {
        int width = PocketUi.dp(context, pageWidthDp());
        FrameLayout.LayoutParams params =
                (FrameLayout.LayoutParams) page.getLayoutParams();
        if (params.width == width) return;
        params.width = width;
        page.setLayoutParams(params);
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
        caption.setPadding(0, PocketUi.dp(context, 2), 0, 0);
        caption.setMinHeight(PocketUi.dp(context, 16));
        column.setClickable(true);
        column.setOnClickListener(action);
        column.addView(icon);
        column.addView(caption);
        return new HomeAction(column, icon, caption);
    }

    private HomeAction addDockAction(String label, String icon, Runnable action) {
        HomeAction homeAction = homeAction(label, icon, view -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                PocketUi.dp(context, 64), ViewGroup.LayoutParams.WRAP_CONTENT);
        dockBar.addView(homeAction.view, params);
        return homeAction;
    }

    private void openDockFind() {
        if (model == null || !model.dock || dockFinding) return;
        dockSearchField.setText(model.query);
        dockSearchField.setSelection(dockSearchField.getText().length());
        dockFinding = true;
        dockAway = false;
        updateDockVisibility(true);
        dockSearchField.requestFocus();
        InputMethodManager manager = (InputMethodManager) context.getSystemService(
                Context.INPUT_METHOD_SERVICE);
        if (manager != null) {
            dockSearchField.post(() -> manager.showSoftInput(
                    dockSearchField, InputMethodManager.SHOW_IMPLICIT));
        }
    }

    private void closeDockFind() {
        if (!dockFinding) return;
        InputMethodManager manager = (InputMethodManager) context.getSystemService(
                Context.INPUT_METHOD_SERVICE);
        if (manager != null) {
            manager.hideSoftInputFromWindow(dockSearchField.getWindowToken(), 0);
        }
        dockFinding = false;
        dockSearchField.clearFocus();
        dockSearchBar.setVisibility(View.GONE);
        updateDockVisibility(true);
    }

    private float dockExitTranslation() {
        int bottomMargin = 0;
        if (dockBar.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            bottomMargin = ((FrameLayout.LayoutParams) dockBar.getLayoutParams()).bottomMargin;
        }
        return dockBar.getHeight() + bottomMargin + PocketUi.dp(context, 8);
    }

    private void updateDockVisibility(boolean animate) {
        boolean available = model != null && model.dock && model.allCount > 0;
        if (!available) {
            dockAway = false;
            dockBar.animate().cancel();
            dockBar.setAlpha(1f);
            dockBar.setTranslationY(0);
            dockBar.setVisibility(View.GONE);
            dockSearchBar.setVisibility(View.GONE);
            return;
        }
        if (dockFinding) {
            dockBar.animate().cancel();
            dockBar.setVisibility(View.GONE);
            boolean wasVisible = dockSearchBar.getVisibility() == View.VISIBLE;
            dockSearchBar.setVisibility(View.VISIBLE);
            if (animate && Motion.on() && !wasVisible) {
                dockSearchBar.setAlpha(0f);
                dockSearchBar.setTranslationY(PocketUi.dp(context, 16));
                dockSearchBar.animate().alpha(1f).translationY(0)
                        .setDuration(180).start();
            }
            return;
        }
        dockSearchBar.setVisibility(View.GONE);
        dockBar.animate().cancel();
        boolean show = !dockAway || scroll.getScrollY() <= 0;
        if (show) {
            dockBar.setVisibility(View.VISIBLE);
            if (animate && Motion.on()) {
                dockBar.setAlpha(1f);
                dockBar.animate().translationY(0)
                        .setDuration(240).setInterpolator(Motion.OUT).start();
            } else if (animate) {
                dockBar.setTranslationY(0);
                dockBar.animate().alpha(1f)
                        .setDuration(Motion.ENTER).setInterpolator(Motion.OUT).start();
            } else {
                dockBar.setAlpha(1f);
                dockBar.setTranslationY(0);
            }
        } else if (animate && dockBar.getVisibility() == View.VISIBLE) {
            android.view.ViewPropertyAnimator animation = dockBar.animate().alpha(0f);
            if (Motion.on()) {
                animation.translationY(dockExitTranslation())
                        .setDuration(200).setInterpolator(Motion.IN);
            } else {
                dockBar.setTranslationY(0);
                animation.setDuration(160).setInterpolator(Motion.OUT);
            }
            animation.withEndAction(() -> {
                if (dockAway && !dockFinding) dockBar.setVisibility(View.INVISIBLE);
            }).start();
        } else {
            dockBar.setAlpha(0f);
            dockBar.setTranslationY(Motion.on() ? dockExitTranslation() : 0);
            dockBar.setVisibility(View.INVISIBLE);
        }
    }

    private void updateDockInsets() {
        if (dockBar.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams barParams =
                    (FrameLayout.LayoutParams) dockBar.getLayoutParams();
            barParams.bottomMargin = PocketUi.dp(context, 14) + bottomInset;
            dockBar.setLayoutParams(barParams);
        }
        if (dockSearchBar.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams searchParams =
                    (FrameLayout.LayoutParams) dockSearchBar.getLayoutParams();
            searchParams.bottomMargin = PocketUi.dp(context, 14) + bottomInset;
            dockSearchBar.setLayoutParams(searchParams);
        }
    }

    private void updateBottomSpace() {
        boolean dockShown = model != null && model.dock && model.allCount > 0;
        list.setPadding(list.getPaddingLeft(), list.getPaddingTop(), list.getPaddingRight(),
                dockShown ? PocketUi.dp(context, 96) + bottomInset : 0);
        scroll.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(),
                scroll.getPaddingRight(), pageBottomPadding + (dockShown ? 0 : bottomInset));
        page.setPadding(page.getPaddingLeft(), page.getPaddingTop(), page.getPaddingRight(), 0);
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

    private void setGameIcon(TextView icon, GameItem game) {
        String title = game.title.trim();
        icon.setText(title.isEmpty() ? "?" : title.substring(0,
                title.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT));
        android.graphics.Bitmap bitmap = null;
        if (game.iconPath != null) {
            bitmap = BitmapFactory.decodeFile(game.iconPath);
        }
        PocketUi.tileIcon(icon, bitmap);
    }

    private TextView gameIcon(GameItem game, int sizeDp) {
        TextView icon = PocketUi.tile(context, "", sizeDp);
        setGameIcon(icon, game);
        return icon;
    }

    private View continueCard(GameItem game) {
        LinearLayout card = PocketUi.row(context);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int pad = PocketUi.dp(context, 12);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(PocketUi.round(context,
                PocketUi.col(context, ThemeIds.Role.TINT), 20, 0, 0));
        TextView icon = gameIcon(game, 64);
        card.addView(icon, new LinearLayout.LayoutParams(
                PocketUi.dp(context, 64), PocketUi.dp(context, 64)));

        LinearLayout words = PocketUi.column(context);
        words.addView(PocketUi.text(context, "Continue", 12,
                PocketUi.accentColor(context), 800));
        TextView title = PocketUi.text(context, game.title, 17,
                PocketUi.textColor(context), 800);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(title);
        if (game.playTime > 0) {
            words.addView(PocketUi.text(context,
                    PlayLedger.text(game.playTime) + " played", 13,
                    PocketUi.mutedColor(context), 500));
        }
        LinearLayout.LayoutParams wordsParams = PocketUi.weight();
        wordsParams.leftMargin = PocketUi.dp(context, 12);
        wordsParams.rightMargin = PocketUi.dp(context, 8);
        card.addView(words, wordsParams);

        Button play = PocketUi.button(context, "Play", PocketUi.Kind.PRIMARY,
                view -> continueGame());
        play.setContentDescription("Play " + game.title);
        play.setCompoundDrawablesRelativeWithIntrinsicBounds(
                PocketUi.icon(context, "ic_play", PocketUi.onBananaColor(context)), null, null, null);
        play.setCompoundDrawablePadding(PocketUi.dp(context, 6));
        card.addView(play, PocketUi.wrap());
        return card;
    }

    private void chooseSort() {
        Activity activity = PocketUi.activityOf(context);
        String current = model == null ? LibrarySort.LAST : model.sort;
        int selected = LibrarySort.index(current);
        LinearLayout options = PocketUi.column(activity);
        android.widget.RadioGroup group = new android.widget.RadioGroup(activity);
        android.widget.RadioButton[] buttons =
                new android.widget.RadioButton[LibrarySort.LABELS.length];
        for (int i = 0; i < LibrarySort.LABELS.length; i++) {
            android.widget.RadioButton option = new android.widget.RadioButton(activity);
            option.setId(View.generateViewId());
            option.setText(LibrarySort.LABELS[i]);
            option.setTag(i);
            option.setMinHeight(PocketUi.dp(activity, 48));
            buttons[i] = option;
            group.addView(option, new android.widget.RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        buttons[selected].setChecked(true);
        options.addView(group, PocketUi.fill());
        android.widget.CheckBox groupByState = new android.widget.CheckBox(activity);
        groupByState.setText("Group by state");
        groupByState.setMinHeight(PocketUi.dp(activity, 48));
        groupByState.setChecked(model != null && model.groupSort);
        options.addView(groupByState, PocketUi.fill());
        AlertDialog dialog = PocketUi.sheet(activity, "Sort games", options)
                .setNegativeButton("Cancel", null).create();
        group.setOnCheckedChangeListener((view, id) -> {
            View checked = group.findViewById(id);
            if (checked == null) return;
            int choice = (Integer) checked.getTag();
            if (choice == selected) return;
            if (callbacks != null) callbacks.onSortChanged(LibrarySort.MODES[choice]);
            dialog.dismiss();
        });
        groupByState.setOnCheckedChangeListener((button, checked) -> {
            if (model != null && model.groupSort != checked && callbacks != null) {
                callbacks.onGroupSortChanged(checked);
            }
        });
        dialog.show();
    }

    /** Rebuild the pad key bar after hotplug or selection changes. */
    void refreshKeyBar() {
        boolean wide = context.getResources().getConfiguration().screenWidthDp >= 600;
        boolean show = Pads.connected(context) && wide && model != null
                && HomeViews.controllerKeyBar(model.view) && !model.games.isEmpty();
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
            else callbacks.onBuild(g.id);
        }, g.ready && !g.building), PocketUi.wrap());
        if (!g.id.startsWith("dump:")) {
            keyBar.addView(PocketUi.keyHint(context, "Y", "Game page", () -> {
            if (callbacks == null) return;
            callbacks.onGameSelected(g.id);
            callbacks.onOpenDetails(g.id);
            }, false), PocketUi.wrap());
        }
    }

    private GameItem findSelected() {
        if (model == null || selectedId == null) return null;
        for (GameItem game : model.games) {
            if (selectedId.equals(game.id)) return game;
        }
        return null;
    }

    void render(Model next) {
        int previousScrollY = scroll.getScrollY();
        String focusedGameId = focusedGameId();
        Integer focusedFilter = focusedFilter();
        boolean folderWasFocused = folderButton.isFocused();
        boolean continueWasFocused = continuePill.isFocused();
        updatePageWidth();
        model = next;
        syncShelfFitKey(next);
        String signature = renderSignature(next);
        if (signature.equals(lastRenderSignature) && list.getChildCount() > 0) return;
        lastRenderSignature = signature;
        shelf = null;
        updateSplitLayout(next);
        renderSplitPane(next);
        String findLabel = next.query.isEmpty() ? "Find" : next.query;
        findAction.label.setText(findLabel);
        dockFindAction.label.setText(findLabel);
        findAction.icon.setContentDescription(next.query.isEmpty()
                ? "Find games" : "Find games: " + next.query);
        dockFindAction.icon.setContentDescription(next.query.isEmpty()
                ? "Find games" : "Find games: " + next.query);
        viewAction.label.setText(HomeViews.label(next.view));
        viewAction.icon.setImageDrawable(PocketUi.icon(context, viewIcon(next.view),
                PocketUi.textColor(context)));
        viewAction.icon.setContentDescription("View: " + HomeViews.label(next.view)
                + ". Press for next view, hold to choose");
        dockViewAction.label.setText(HomeViews.label(next.view));
        dockViewAction.icon.setImageDrawable(PocketUi.icon(context, viewIcon(next.view),
                PocketUi.textColor(context)));
        boolean severalGames = next.allCount >= 2;
        boolean hasGames = next.allCount > 0;
        findAction.view.setVisibility(severalGames || !next.query.isEmpty()
                ? View.VISIBLE : View.GONE);
        sortAction.view.setVisibility(severalGames ? View.VISIBLE : View.GONE);
        viewAction.view.setVisibility(hasGames ? View.VISIBLE : View.GONE);
        dockFindAction.view.setVisibility(severalGames || !next.query.isEmpty()
                ? View.VISIBLE : View.GONE);
        dockSortAction.view.setVisibility(severalGames ? View.VISIBLE : View.GONE);
        dockViewAction.view.setVisibility(hasGames ? View.VISIBLE : View.GONE);
        buildAllAction.view.setVisibility(next.showBuildAll ? View.VISIBLE : View.GONE);
        dockBuildAction.view.setVisibility(next.showBuildAll ? View.VISIBLE : View.GONE);
        headerTools.setVisibility(next.dock || (!hasGames && !next.showBuildAll)
                ? View.GONE : View.VISIBLE);
        updateBottomSpace();
        if ((!next.dock || next.allCount == 0) && dockFinding) closeDockFind();
        updateDockVisibility(false);
        continueItem = null;
        if (next.filter == LibraryReadiness.FILTER_ALL && next.query.isEmpty()) {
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
        continuePill.setVisibility(continueItem == null || next.dock
                ? View.GONE : View.VISIBLE);
        if (continueItem != null) {
            setGameIcon(continuePillIcon, continueItem);
            continuePillTitle.setText(continueItem.title);
            continuePill.setContentDescription("Continue " + continueItem.title);
        }
        count.setText(next.count);
        folderButton.setText(next.folderActionLabel);
        filters.setVisibility(next.showFilterTabs ? View.VISIBLE : View.GONE);
        populateFilterTabs(filters);
        populateFilterTabs(pinnedFilters);
        pinnedTabsScroll.scrollTo(tabsScroll.getScrollX(), 0);
        pinnedFilterBar.setVisibility(View.GONE);
        if (lazyGrid != null) {
            lazyGrid.stop();
            lazyGrid = null;
        }
        gameCards.clear();
        gameFocusTargets.clear();
        pinnedStatus = null;
        pinnedBody = null;
        pinnedPercent = null;
        pinnedBar = null;
        pinnedStorageLabel = null;
        pinnedStorageBar = null;
        selectedShelfFacts = null;
        selectedShelfActions = null;
        selectedShelfStatus = null;
        selectedShelfDetail = null;
        list.removeAllViews();
        shelfStage = null;
        shelfFitFallback = false;
        configureShelfViewport(HomeViews.locksShelfScroll(next.view, next.dock)
                && !next.games.isEmpty());
        list.addView(tools);
        list.addView(count);
        // Peanuts: pinned build card only on the Building filter (not All).
        if (LibraryReadiness.showPinnedBuildCard(next.filter, next.pinnedProgress != null)) {
            list.addView(pinnedBuildCard(next.pinnedProgress),
                    PocketUi.gapBottom(context, PocketUi.GAP));
        }
        if (next.games.isEmpty() && next.pinnedProgress == null) {
            View empty = !next.query.isEmpty()
                    ? noResults(next.query)
                    : next.setupEmpty ? setupCard() : plainEmpty(next.emptyMessage);
            list.addView(empty, PocketUi.fill());
            refreshKeyBar();
            updateLetterRail();
            schedulePinnedFilterUpdate();
            restoreAfterRender(next, previousScrollY, focusedGameId, focusedFilter,
                    folderWasFocused, continueWasFocused);
            return;
        }
        if (next.games.isEmpty() && next.filter == LibraryReadiness.FILTER_BUILDING
                && next.pinnedProgress != null) {
            // Progress card alone is enough while a loose dump builds.
            refreshKeyBar();
            updateLetterRail();
            schedulePinnedFilterUpdate();
            restoreAfterRender(next, previousScrollY, focusedGameId, focusedFilter,
                    folderWasFocused, continueWasFocused);
            return;
        }
        if (next.games.isEmpty()) {
            list.addView(plainEmpty(next.emptyMessage), PocketUi.fill());
            refreshKeyBar();
            updateLetterRail();
            schedulePinnedFilterUpdate();
            restoreAfterRender(next, previousScrollY, focusedGameId, focusedFilter,
                    folderWasFocused, continueWasFocused);
            return;
        }
        if (next.dock && continueItem != null && !HomeViews.shelf(next.view)
                && next.filter != LibraryReadiness.FILTER_BUILDING) {
            list.addView(continueCard(continueItem),
                    PocketUi.gapBottom(context, PocketUi.SPACE_2));
        }
        int widthDp = context.getResources().getConfiguration().screenWidthDp;
        int heightDp = context.getResources().getConfiguration().screenHeightDp;
        if (next.view == HomeViews.COMPACT) {
            renderCompact(next);
        } else if (next.view == HomeViews.ROW || next.view == HomeViews.CAROUSEL) {
            renderShelf(next, widthDp, heightDp);
        } else {
            int gridWidthDp = pageWidthDp();
            renderGrid(next, next.split ? HomeViews.splitGridWidth(gridWidthDp) : gridWidthDp);
        }
        refreshKeyBar();
        updateLetterRail();
        schedulePinnedFilterUpdate();
        restoreAfterRender(next, previousScrollY, focusedGameId, focusedFilter,
                folderWasFocused, continueWasFocused);
    }

    private String renderSignature(Model next) {
        StringBuilder signature = new StringBuilder(128 + next.games.size() * 64);
        appendSignature(signature, next.query);
        appendSignature(signature, next.filter);
        appendSignature(signature, next.count);
        appendSignature(signature, next.emptyMessage);
        appendSignature(signature, next.folderActionLabel);
        appendSignature(signature, next.showBuildingFilter);
        appendSignature(signature, next.allCount);
        appendSignature(signature, next.buildingCount);
        appendSignature(signature, next.readyCount);
        appendSignature(signature, next.buildNeededCount);
        appendSignature(signature, next.showFilterTabs);
        appendSignature(signature, next.showBuildAll);
        appendSignature(signature, next.setupEmpty);
        appendSignature(signature, next.view);
        appendSignature(signature, shelfFitKey);
        appendSignature(signature, shelfFitLargeDp);
        appendSignature(signature, next.sort);
        appendSignature(signature, next.dock);
        appendSignature(signature, next.split);
        appendSignature(signature, next.zoom);
        appendSignature(signature, next.groupSort);
        android.content.res.Configuration configuration =
                context.getResources().getConfiguration();
        appendSignature(signature, configuration.screenWidthDp);
        appendSignature(signature, configuration.screenHeightDp);
        appendSignature(signature, configuration.smallestScreenWidthDp);
        appendSignature(signature, configuration.densityDpi);
        appendSignature(signature, configuration.fontScale);
        appendSignature(signature, pageWidthDp());
        appendSignature(signature, scroll.getHeight());
        appendSignature(signature, scroll.getWidth());
        appendSignature(signature, bottomInset);
        appendSignature(signature, Pads.connected(context));
        appendSignature(signature, Pads.style(context));
        appendSignature(signature, selectedId);
        appendSignature(signature, PocketUi.surfaceColor(context));
        appendSignature(signature, PocketUi.outlineColor(context));
        appendSignature(signature, PocketUi.accentColor(context));
        appendSignature(signature, PocketUi.bananaColor(context));
        appendSignature(signature, PocketUi.leafColor(context));
        appendSignature(signature, PocketUi.textColor(context));
        appendSignature(signature, PocketUi.mutedColor(context));
        java.util.Calendar today = java.util.Calendar.getInstance();
        appendSignature(signature, today.get(java.util.Calendar.YEAR));
        appendSignature(signature, today.get(java.util.Calendar.DAY_OF_YEAR));
        BuildProgress progress = next.pinnedProgress;
        if (progress == null) {
            appendSignature(signature, null);
        } else {
            appendSignature(signature, progress.title);
            appendSignature(signature, progress.status);
            appendSignature(signature, progress.body);
            appendSignature(signature, progress.percentLabel);
            appendSignature(signature, progress.percent);
            appendSignature(signature, progress.indeterminate);
            appendSignature(signature, progress.iconPath);
            appendSignature(signature, fileModified(progress.iconPath));
        }
        for (GameItem game : next.games) {
            appendSignature(signature, game.id);
            appendSignature(signature, game.title);
            appendSignature(signature, game.status);
            appendSignature(signature, game.iconPath);
            appendSignature(signature, fileModified(game.iconPath));
            appendSignature(signature, game.ready);
            appendSignature(signature, game.building);
            appendSignature(signature, game.queued);
            appendSignature(signature, game.buildPercent);
            appendSignature(signature, game.buildDetail);
            appendSignature(signature, game.queuePlace);
            appendSignature(signature, game.lastPlayed);
            appendSignature(signature, game.addedAt);
            appendSignature(signature, game.playTime);
        }
        return signature.toString();
    }

    private static long fileModified(String path) {
        return path == null ? 0 : new java.io.File(path).lastModified();
    }

    private static void appendSignature(StringBuilder signature, Object value) {
        String text = String.valueOf(value);
        signature.append(text.length()).append(':').append(text).append('|');
    }

    private String focusedGameId() {
        View focused = root.findFocus();
        if (focused == null) return null;
        for (Map.Entry<String, View> entry : gameFocusTargets.entrySet()) {
            if (isWithin(focused, entry.getValue())) return entry.getKey();
        }
        return null;
    }

    private Integer focusedFilter() {
        View focused = root.findFocus();
        if (focused == null) return null;
        Object tag = focused.getTag();
        if (!(tag instanceof Integer)
                || (!isWithin(focused, filters) && !isWithin(focused, pinnedFilters))) {
            return null;
        }
        return (Integer) tag;
    }

    private static boolean isWithin(View child, View parent) {
        View current = child;
        while (current != null) {
            if (current == parent) return true;
            android.view.ViewParent next = current.getParent();
            current = next instanceof View ? (View) next : null;
        }
        return false;
    }

    private void restoreAfterRender(Model rendered, int scrollY, String gameId,
            Integer filter, boolean folderFocus, boolean continueFocus) {
        android.view.ViewTreeObserver observer = scroll.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                if (observer.isAlive()) observer.removeOnGlobalLayoutListener(this);
                if (model != rendered) return;
                scroll.scrollTo(0, scrollY);
                if (!root.isInTouchMode()) {
                    if (gameId != null) {
                        for (int i = 0; i < rendered.games.size(); i++) {
                            if (gameId.equals(rendered.games.get(i).id)) {
                                if (lazyGrid != null) lazyGrid.showCell(i);
                                View target = gameFocusTargets.get(gameId);
                                if (target != null) {
                                    target.requestFocus();
                                    updateSplitPanePosition();
                                    return;
                                }
                                break;
                            }
                        }
                    }
                    View target = filter == null ? null : findFilter(filters, filter);
                    if (target == null && filter != null) {
                        target = findFilter(pinnedFilters, filter);
                    }
                    if (target != null) target.requestFocus();
                    else if (folderFocus && folderButton.isShown()) folderButton.requestFocus();
                    else if (continueFocus && continuePill.isShown()) continuePill.requestFocus();
                }
                updateSplitPanePosition();
            }
        });
    }

    private static View findFilter(LinearLayout row, int filter) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child.getTag() instanceof Integer && (Integer) child.getTag() == filter) {
                return child;
            }
        }
        return null;
    }

    private void renderGrid(Model next, int widthDp) {
        int columns = HomeViews.columns(next.view, widthDp, next.zoom);
        int cellGap = next.view == HomeViews.COVERS ? 10 : PocketUi.GAP;
        int cellDp = LibraryCovers.cellDp(widthDp, columns, cellGap);
        boolean showMeta = next.view != HomeViews.COVERS;
        LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setFocusable(false);
        int selected = selectedIndex(next.games);
        int artDp = LibraryCovers.artDp(cellDp);
        int estimatedHeight = PocketUi.dp(context, artDp + 44 + (showMeta ? 48 : 0));
        lazyGrid = new LazyLibraryGrid(context, scroll, grid, next.games.size(), columns,
                PocketUi.dp(context, cellGap), PocketUi.dp(context, PocketUi.GAP),
                estimatedHeight, selected, index -> {
                    View tile = coverTile(next.games.get(index), cellDp,
                            index == selected, showMeta);
                    enterGridTile(tile, index, columns);
                    return tile;
                });
        list.addView(grid, PocketUi.fill());
    }

    private void renderCompact(Model next) {
        int widthDp = pageWidthDp();
        int gridWidthDp = next.split ? HomeViews.splitGridWidth(widthDp) : widthDp;
        int columns = HomeViews.columns(HomeViews.COMPACT, gridWidthDp);
        int selected = selectedIndex(next.games);
        LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setFocusable(false);
        int estimatedHeight = PocketUi.dp(context, (next.dock ? 70 : 64) + 18);
        lazyGrid = new LazyLibraryGrid(context, scroll, grid, next.games.size(), columns,
                PocketUi.dp(context, PocketUi.GAP), PocketUi.dp(context, 10),
                estimatedHeight, selected, index -> {
                    View tile = compactTile(next.games.get(index), index == selected, next.dock);
                    enterGridTile(tile, index, columns);
                    return tile;
                });
        list.addView(grid, PocketUi.fill());
    }

    private static void enterGridTile(View tile, int index, int columns) {
        int row = index / Math.max(1, columns);
        if (row < GRID_ENTER_ROWS) PocketUi.enter(tile, (long) row * Motion.STAGGER);
    }

    private void renderShelf(Model next, int widthDp, int heightDp) {
        int selected = selectedIndex(next.games);
        boolean upright = heightDp > widthDp;
        boolean carousel = next.view == HomeViews.CAROUSEL;
        boolean beside = !upright && !carousel;
        int contentDp = Math.max(0, Math.min(widthDp, 900) - 40);
        int belowDp = next.view == HomeViews.CAROUSEL ? 88 : 54;
        float density = context.getResources().getDisplayMetrics().density;
        int viewportDp = Math.round(scroll.getHeight() / density);
        int largeDp = shelfFitLargeDp > 0 ? shelfFitLargeDp
                : HomeViews.shelfCoverSize(next.view, contentDp, heightDp, upright,
                        belowDp, viewportDp);
        int smallDp = shelfSmallCover(next.view, largeDp, beside);
        List<View> tiles = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < next.games.size(); i++) {
            GameItem game = next.games.get(i);
            tiles.add(coverTile(game, largeDp, i == selected, false));
            ids.add(game.id);
        }
        LinearLayout shelfDetails = PocketUi.column(context);
        shelfDetails.setGravity(beside ? Gravity.CENTER_VERTICAL | Gravity.START
                : carousel ? Gravity.CENTER_HORIZONTAL : Gravity.START);
        LinearLayout shelfActions = PocketUi.row(context);
        shelfActions.setGravity(Gravity.CENTER_VERTICAL);
        shelfFactsBeside = beside;
        showShelfActions = !(widthDp >= 600 && Pads.connected(context));
        selectedShelfFacts = shelfDetails;
        selectedShelfActions = shelfActions;
        updateShelfDetails(next.games.get(selected));

        shelf = new HomeShelf(context, carousel, index -> {
            if (index < 0 || index >= next.games.size()) return;
            GameItem game = next.games.get(index);
            selectedId = game.id;
            updateShelfDetails(game);
            refreshKeyBar();
            if (callbacks != null) callbacks.onGameSelected(game.id);
        });
        shelf.setItems(tiles, ids, selected, PocketUi.dp(context, largeDp),
                PocketUi.dp(context, smallDp), PocketUi.dp(context, carousel ? 16 : 14));

        LinearLayout stage = PocketUi.column(context);
        stage.setGravity(Gravity.CENTER_VERTICAL);
        stage.setClipChildren(false);
        FrameLayout sideStage = null;
        if (beside) {
            sideStage = new FrameLayout(context);
            sideStage.setClipChildren(false);
            sideStage.setClipToPadding(false);
            sideStage.addView(shelf, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            FrameLayout.LayoutParams factsParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Math.max(PocketUi.dp(context, 48),
                            PocketUi.dp(context, largeDp - smallDp - 10)));
            factsParams.leftMargin = PocketUi.dp(context, largeDp + 18);
            sideStage.addView(shelfDetails, factsParams);
            stage.addView(sideStage, PocketUi.fill());
        } else {
            stage.addView(shelf, PocketUi.fill());
            stage.addView(shelfDetails, PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        if (showShelfActions) {
            stage.addView(shelfActions, PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        shelfStage = stage;
        list.addView(stage, shelfScrollLocked
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1)
                : PocketUi.fill());

        HomeShelf renderedShelf = shelf;
        list.getViewTreeObserver().addOnGlobalLayoutListener(
                new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                if (list.getViewTreeObserver().isAlive()) {
                    list.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                }
                if (model != next || shelf != renderedShelf
                        || !renderedShelf.isAttachedToWindow()) return;
                if (shelfScrollLocked) {
                    int under = showShelfActions
                            ? shelfActions.getHeight() + PocketUi.dp(context, PocketUi.SPACE_2) : 0;
                    if (!beside) {
                        under += shelfDetails.getHeight()
                                + PocketUi.dp(context, PocketUi.SPACE_2);
                    }
                    int roomPx = stage.getHeight() - under - PocketUi.dp(context, 12);
                    int leastPx = PocketUi.dp(context, 80);
                    if (roomPx < leastPx) {
                        shelfFitFallback = true;
                        configureShelfViewport(HomeViews.locksShelfScrollAfterFitFailure(
                                next.view, next.dock, widthDp, heightDp));
                        return;
                    }
                    int widestDp = upright
                            ? Math.round(contentDp * (carousel ? 0.80f : 0.77f))
                            : Math.round(contentDp * (carousel ? 0.30f : 0.31f));
                    int largePx = Math.min(PocketUi.dp(context, widestDp), roomPx);
                    int fittedDp = Math.max(80, Math.round(largePx / density));
                    if (Math.abs(fittedDp - largeDp) > 2) {
                        syncShelfFitKey(next);
                        shelfFitLargeDp = fittedDp;
                        render(next);
                    }
                    return;
                }
                int measuredViewportDp = Math.round(scroll.getHeight() / density);
                if (!shelfFitFallback
                        && HomeViews.shelfCoverSize(next.view, contentDp, heightDp, upright,
                        belowDp, measuredViewportDp) < largeDp - 2) {
                    render(next);
                }
            }
        });
    }

    private void syncShelfFitKey(Model next) {
        android.content.res.Configuration configuration =
                context.getResources().getConfiguration();
        float density = context.getResources().getDisplayMetrics().density;
        int viewportDp = Math.round(scroll.getHeight() / density);
        String key = next.view + ":" + next.dock + ":" + configuration.screenWidthDp + ":"
                + configuration.screenHeightDp + ":" + configuration.smallestScreenWidthDp + ":"
                + viewportDp + ":" + pageWidthDp();
        if (!key.equals(shelfFitKey)) {
            shelfFitKey = key;
            shelfFitLargeDp = -1;
            shelfFitFallback = false;
        }
    }

    private static int shelfSmallCover(int view, int largeDp, boolean beside) {
        int smallDp = HomeViews.smallCover(view, largeDp);
        if (beside) {
            smallDp = Math.max(Math.round(largeDp * 0.45f),
                    Math.min(smallDp, largeDp - 70));
        }
        return smallDp;
    }

    private void configureShelfViewport(boolean locked) {
        shelfScrollLocked = locked;
        int pageHeight = locked
                ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT;
        ViewGroup.LayoutParams containerParams = pageContainer.getLayoutParams();
        containerParams.height = pageHeight;
        pageContainer.setLayoutParams(containerParams);
        ViewGroup.LayoutParams pageParams = page.getLayoutParams();
        pageParams.height = pageHeight;
        page.setLayoutParams(pageParams);

        LinearLayout.LayoutParams contentParams =
                (LinearLayout.LayoutParams) contentArea.getLayoutParams();
        contentParams.height = locked ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT;
        contentParams.weight = locked ? 1 : 0;
        contentArea.setLayoutParams(contentParams);
        LinearLayout.LayoutParams listParams = (LinearLayout.LayoutParams) list.getLayoutParams();
        listParams.height = locked
                ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT;
        list.setLayoutParams(listParams);
        if (shelfStage != null) {
            LinearLayout.LayoutParams stageParams =
                    (LinearLayout.LayoutParams) shelfStage.getLayoutParams();
            stageParams.height = locked ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT;
            stageParams.weight = locked ? 1 : 0;
            shelfStage.setLayoutParams(stageParams);
        }
        if (locked) scroll.scrollTo(0, 0);
    }

    private void updateShelfDetails(GameItem game) {
        if (selectedShelfFacts == null || selectedShelfActions == null) return;
        selectedShelfFacts.removeAllViews();
        selectedShelfStatus = null;
        selectedShelfDetail = null;
        TextView title = PocketUi.text(context, game.title, shelfFactsBeside ? 20 : 22,
                PocketUi.textColor(context), 800);
        title.setMaxLines(shelfFactsBeside ? 1 : 2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setGravity(shelfFactsBeside || model == null
                || model.view != HomeViews.CAROUSEL ? Gravity.START : Gravity.CENTER);
        selectedShelfFacts.addView(title);

        String state = game.status.isEmpty()
                ? game.ready ? "Ready to play" : game.building ? "Building" : "Build needed"
                : game.status;
        int stateColor = game.ready ? PocketUi.leafColor(context)
                : game.building ? PocketUi.accentColor(context) : PocketUi.bananaColor(context);
        TextView status = PocketUi.status(context, state, stateColor);
        status.setSingleLine(true);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        selectedShelfStatus = status;
        LinearLayout statusRow = PocketUi.row(context);
        boolean carousel = model != null && model.view == HomeViews.CAROUSEL;
        int detailGravity = carousel ? Gravity.CENTER_HORIZONTAL : Gravity.START;
        statusRow.setGravity(Gravity.CENTER_VERTICAL | detailGravity);
        statusRow.addView(status, PocketUi.wrap());
        if (game.ready && !game.building) {
            TextView played = PocketUi.caption(context,
                    HomeViews.played(game.lastPlayed, System.currentTimeMillis()));
            played.setSingleLine(true);
            played.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams playedParams = PocketUi.wrap();
            playedParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
            statusRow.addView(played, playedParams);
            if (game.playTime > 0) {
                TextView time = PocketUi.caption(context,
                        PlayLedger.text(game.playTime) + " played");
                time.setSingleLine(true);
                time.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams timeParams = PocketUi.wrap();
                timeParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
                statusRow.addView(time, timeParams);
            }
        }
        LinearLayout.LayoutParams statusRowParams = PocketUi.wrap();
        statusRowParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_1);
        selectedShelfFacts.addView(statusRow, statusRowParams);
        if (game.building) {
            TextView detail = PocketUi.caption(context,
                    game.buildDetail.isEmpty() ? state : game.buildDetail);
            detail.setMaxLines(1);
            detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
            detail.setGravity(detailGravity);
            selectedShelfFacts.addView(detail, PocketUi.gapTop(context, PocketUi.SPACE_1));
            selectedShelfDetail = detail;
        }

        selectedShelfActions.removeAllViews();
        selectedShelfActions.setVisibility(showShelfActions ? View.VISIBLE : View.GONE);
        if (!showShelfActions) return;
        String primaryLabel = game.building ? "Progress" : game.ready ? "Play" : "Build";
        PocketUi.Kind primaryKind = game.ready && !game.building
                ? PocketUi.Kind.PRIMARY : PocketUi.Kind.TONAL;
        Button primary = PocketUi.button(context, primaryLabel, primaryKind,
                view -> activateShelfGame(game));
        selectedShelfActions.addView(primary, PocketUi.weight());
        Button details = PocketUi.button(context,
                game.id.startsWith("dump:") ? "Build options" : "Details",
                PocketUi.Kind.QUIET, view -> openShelfDetails(game));
        LinearLayout.LayoutParams detailsParams = PocketUi.weight();
        detailsParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        selectedShelfActions.addView(details, detailsParams);
    }

    private void activateShelfGame(GameItem game) {
        if (callbacks == null) return;
        selectGame(game);
        if (game.building) callbacks.onOpenBuildProgress(game.id);
        else if (game.ready) callbacks.onPlay(game.id);
        else callbacks.onBuild(game.id);
    }

    private void openShelfDetails(GameItem game) {
        if (callbacks == null) return;
        selectGame(game);
        callbacks.onOpenDetails(game.id);
    }

    private boolean moveShelfFocus(GameItem game, int direction) {
        return shelf != null && shelf.focusAdjacent(game.id, direction);
    }

    private void selectGame(GameItem game) {
        selectedId = game.id;
        updateShelfDetails(game);
        if (shelf != null) shelf.selectById(game.id, true);
        renderSplitPane(model);
        refreshKeyBar();
        if (callbacks != null) callbacks.onGameSelected(game.id);
    }

    private List<String> letterTitles() {
        List<String> titles = new ArrayList<>();
        if (model != null) {
            for (GameItem game : model.games) titles.add(game.title);
        }
        return titles;
    }

    private boolean canShowLetterRail() {
        if (model == null || !model.query.isEmpty() || HomeViews.shelf(model.view)
                || !LibrarySort.AZ.equals(model.sort)
                || model.filter == LibraryReadiness.FILTER_BUILDING
                || (model.filter == LibraryReadiness.FILTER_ALL && model.groupSort)) {
            return false;
        }
        return HomeLibraryPolicy.firstIndexes(letterTitles()).size() >= 3;
    }

    private void updateLetterRail() {
        if (!canShowLetterRail()) {
            letterRail.setVisibility(View.GONE);
            return;
        }
        letterRail.setLetters(new ArrayList<>(
                HomeLibraryPolicy.firstIndexes(letterTitles()).keySet()));
        letterRail.setVisibility(View.VISIBLE);
        positionLetterRail();
        root.post(this::positionLetterRail);
    }

    private void positionLetterRail() {
        if (letterRail.getVisibility() != View.VISIBLE || scroll.getHeight() == 0) return;
        int[] scrollLocation = new int[2];
        int[] rootLocation = new int[2];
        scroll.getLocationOnScreen(scrollLocation);
        root.getLocationOnScreen(rootLocation);
        int width = PocketUi.dp(context, 26);
        int topInset = PocketUi.dp(context, 16);
        int bottomInsetDp = model != null && model.dock
                ? PocketUi.dp(context, 108) + bottomInset : PocketUi.dp(context, 12);
        int available = scroll.getHeight() - topInset - bottomInsetDp;
        if (available <= 0) {
            letterRail.setVisibility(View.GONE);
            return;
        }
        int letterCount = HomeLibraryPolicy.firstIndexes(letterTitles()).size();
        int desired = PocketUi.dp(context, Math.max(72, letterCount * 18));
        int height = Math.min(available, desired);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, height,
                Gravity.TOP | Gravity.START);
        params.leftMargin = scrollLocation[0] - rootLocation[0] + scroll.getWidth() - width;
        params.topMargin = scrollLocation[1] - rootLocation[1] + topInset
                + (available - height) / 2;
        letterRail.setLayoutParams(params);
    }

    private void jumpToLetter(String letter) {
        Map<String, Integer> indexes = HomeLibraryPolicy.firstIndexes(letterTitles());
        Integer index = indexes.get(letter);
        if (index != null) jumpToIndex(index);
    }

    private void jumpToIndex(int index) {
        if (model == null || index < 0 || index >= model.games.size()) return;
        GameItem game = model.games.get(index);
        selectGame(game);
        if (lazyGrid != null) lazyGrid.showCell(index);
        View target = gameFocusTargets.get(game.id);
        if (target == null) return;
        target.post(() -> {
            if (target.getParent() == null) return;
            Rect bounds = new Rect();
            scroll.offsetDescendantRectToMyCoords(target, bounds);
            scroll.smoothScrollTo(0, bounds.top);
            target.requestFocus();
        });
    }

    private void updateSplitLayout(Model next) {
        boolean show = next.split && next.filter != LibraryReadiness.FILTER_BUILDING
                && !next.games.isEmpty();
        LinearLayout.LayoutParams scrollParams =
                (LinearLayout.LayoutParams) list.getLayoutParams();
        scrollParams.width = show ? 0 : ViewGroup.LayoutParams.MATCH_PARENT;
        scrollParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        scrollParams.weight = show ? 1f : 0f;
        list.setLayoutParams(scrollParams);
        LinearLayout.LayoutParams detailParams =
                (LinearLayout.LayoutParams) detailsScroll.getLayoutParams();
        detailParams.width = show ? PocketUi.dp(context, 300) : 0;
        detailParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        detailParams.weight = 0f;
        detailParams.leftMargin = show ? PocketUi.dp(context, 16) : 0;
        detailsScroll.setLayoutParams(detailParams);
        detailsScroll.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) detailsScroll.setTranslationY(0);
        scroll.setVerticalScrollBarEnabled(true);
    }

    private void updateSplitPanePosition() {
        if (detailsScroll.getVisibility() != View.VISIBLE || contentArea.getHeight() == 0
                || scroll.getHeight() == 0) {
            detailsScroll.setTranslationY(0);
            return;
        }
        Rect bounds = new Rect();
        contentArea.getDrawingRect(bounds);
        scroll.offsetDescendantRectToMyCoords(contentArea, bounds);
        int contentTop = bounds.top + scroll.getScrollY();
        int room = contentArea.getHeight() - detailsScroll.getHeight()
                - PocketUi.dp(context, 10);
        int offset = scroll.getScrollY() - contentTop + PocketUi.dp(context, 12);
        detailsScroll.setTranslationY(Math.max(0,
                Math.min(Math.max(0, room), offset)));
    }

    private void renderSplitPane(Model source) {
        detailsPane.removeAllViews();
        splitStatus = null;
        splitPrimary = null;
        if (source == null || !source.split || source.games.isEmpty()
                || source.filter == LibraryReadiness.FILTER_BUILDING) return;
        GameItem game = source.games.get(selectedIndex(source.games));
        LinearLayout card = PocketUi.card(context);
        card.setPadding(PocketUi.dp(context, 16), PocketUi.dp(context, 18),
                PocketUi.dp(context, 16), PocketUi.dp(context, 16));
        TextView art = PocketUi.tile(context, game.title, 176);
        if (game.iconPath != null) {
            android.graphics.Bitmap bitmap = BitmapFactory.decodeFile(game.iconPath);
            if (bitmap != null) PocketUi.tileIcon(art, bitmap);
        }
        LinearLayout.LayoutParams artParams = new LinearLayout.LayoutParams(
                PocketUi.dp(context, 176), PocketUi.dp(context, 176));
        artParams.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(art, artParams);
        TextView title = PocketUi.heading(context, game.title);
        title.setMaxLines(3);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(title, PocketUi.gapTop(context, PocketUi.SPACE_3));
        TextView status = PocketUi.body(context, game.building && !game.buildDetail.isEmpty()
                ? game.buildDetail : game.status);
        status.setTextColor(game.ready ? PocketUi.leafColor(context)
                : PocketUi.accentColor(context));
        splitStatus = status;
        card.addView(status, PocketUi.gapTop(context, PocketUi.SPACE_1));
        TextView titleId = PocketUi.caption(context, game.id.startsWith("dump:")
                ? "Original dump" : "Title ID  " + game.id);
        card.addView(titleId, PocketUi.gapTop(context, PocketUi.SPACE_1));

        LinearLayout actions = PocketUi.row(context);
        String primaryLabel = game.building ? "Progress" : game.ready ? "Play" : "Build";
        PocketUi.Kind primaryKind = game.ready && !game.building
                ? PocketUi.Kind.PRIMARY : PocketUi.Kind.TONAL;
        Button primary = PocketUi.button(context, primaryLabel, primaryKind, view -> {
            if (callbacks == null) return;
            if (game.building) callbacks.onOpenBuildProgress(game.id);
            else if (game.ready) callbacks.onPlay(game.id);
            else callbacks.onBuild(game.id);
        });
        splitPrimary = primary;
        primary.setFocusable(false);
        actions.addView(primary, PocketUi.weight());
        String detailsLabel = game.id.startsWith("dump:") ? "Build options" : "Details";
        Button details = PocketUi.button(context, detailsLabel, PocketUi.Kind.QUIET, view -> {
            if (callbacks != null) callbacks.onOpenDetails(game.id);
        });
        details.setFocusable(false);
        LinearLayout.LayoutParams detailsParams = PocketUi.weight();
        detailsParams.leftMargin = PocketUi.dp(context, 8);
        actions.addView(details, detailsParams);
        card.addView(actions, PocketUi.gapTop(context, PocketUi.SPACE_3));
        detailsPane.addView(card, PocketUi.fill());
        detailsScroll.post(this::updateSplitPanePosition);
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

    private View compactTile(GameItem game, boolean first, boolean phone) {
        LinearLayout row = PocketUi.row(context);
        row.setFocusable(true);
        row.setClickable(true);
        row.setMinimumHeight(PocketUi.dp(context, phone ? 70 : 64));
        row.setPadding(PocketUi.dp(context, 9), PocketUi.dp(context, 8),
                PocketUi.dp(context, 16), PocketUi.dp(context, 8));
        row.setBackground(PocketUi.ripple(context,
                PocketUi.round(context, PocketUi.tonalSurfaceColor(context),
                        PocketUi.RADIUS_CARD, 0, 0)));
        FrameLayout artFrame = new FrameLayout(context);
        int artDp = phone ? 52 : 48;
        TextView art = PocketUi.tile(context, game.title, artDp);
        boolean hasIcon = false;
        if (game.iconPath != null) {
            android.graphics.Bitmap bitmap = BitmapFactory.decodeFile(game.iconPath);
            if (bitmap != null) {
                PocketUi.tileIcon(art, bitmap);
                hasIcon = true;
            }
        }
        artFrame.addView(art, new FrameLayout.LayoutParams(
                PocketUi.dp(context, artDp), PocketUi.dp(context, artDp)));
        addCoverStateMark(artFrame, game, artDp, !hasIcon);
        addCoverNewMark(artFrame, game, artDp);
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
        if (game.building) {
            String detail = game.buildDetail.isEmpty() ? game.status : game.buildDetail;
            if (!detail.isEmpty()) {
                TextView status = PocketUi.small(context, detail);
                status.setTag("build-detail");
                status.setMaxLines(1);
                status.setEllipsize(android.text.TextUtils.TruncateAt.END);
                info.addView(status);
            }
        }
        if (game.playTime > 0) {
            TextView time = PocketUi.caption(context, PlayLedger.text(game.playTime));
            time.setSingleLine(true);
            time.setEllipsize(android.text.TextUtils.TruncateAt.END);
            time.setMaxWidth(PocketUi.dp(context, 64));
            time.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            row.addView(time, PocketUi.wrap());
        }
        gameCards.put(game.id, row);
        gameFocusTargets.put(game.id, row);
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

    int gamePosition(String gameId) {
        if (model == null || gameId == null) return -1;
        for (int i = 0; i < model.games.size(); i++) {
            if (gameId.equals(model.games.get(i).id)) return i;
        }
        return -1;
    }

    int gameColumns() {
        if (model == null) return 1;
        if (HomeViews.shelf(model.view)) return Math.max(1, model.games.size());
        int width = pageWidthDp();
        if (model.split) width = HomeViews.splitGridWidth(width);
        return Math.max(1, HomeViews.columns(model.view, width, model.zoom));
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
            if (pinnedStorageLabel != null) {
                pinnedStorageLabel.setText(progress.storageLabel);
                pinnedStorageLabel.setVisibility(progress.storageLabel.isEmpty()
                        ? View.GONE : View.VISIBLE);
            }
            if (pinnedStorageBar != null) {
                pinnedStorageBar.setVisibility(progress.storageAvailable
                        ? View.VISIBLE : View.GONE);
                if (progress.storageAvailable) {
                    pinnedStorageBar.setMax(1000);
                    pinnedStorageBar.setProgress(progress.storagePermille);
                }
            }
        }
        if (splitStatus != null && activeGameId != null
                && activeGameId.equalsIgnoreCase(selectedId)) {
            PocketUi.status(splitStatus, statusLabel, PocketUi.accentColor(context));
            if (splitPrimary != null) splitPrimary.setText("Progress");
        }
        if (activeGameId != null && activeGameId.equalsIgnoreCase(selectedId)) {
            if (selectedShelfStatus != null) {
                PocketUi.status(selectedShelfStatus, statusLabel,
                        PocketUi.accentColor(context));
            }
            if (selectedShelfDetail != null) {
                selectedShelfDetail.setText(detail == null || detail.isEmpty()
                        ? statusLabel : detail);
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

    private View noResults(String query) {
        LinearLayout empty = PocketUi.card(context);
        empty.setOrientation(LinearLayout.VERTICAL);
        empty.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView message = PocketUi.body(context, "No games match \"" + query + "\".");
        message.setGravity(Gravity.CENTER);
        empty.addView(message, PocketUi.fill());
        Button clear = PocketUi.button(context, "Clear", PocketUi.Kind.TONAL,
                view -> {
                    if (callbacks != null) callbacks.onSearchChanged("");
                });
        empty.addView(clear, PocketUi.gapTop(context, PocketUi.SPACE_2));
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

    private void populateFilterTabs(LinearLayout target) {
        target.removeAllViews();
        if (model == null || !model.showFilterTabs) return;
        addFilter(target, "All " + model.allCount, LibraryReadiness.FILTER_ALL);
        if (model.showBuildingFilter) {
            addFilter(target, "Building " + model.buildingCount,
                    LibraryReadiness.FILTER_BUILDING);
        }
        if (model.readyCount > 0) {
            addFilter(target, "Ready " + model.readyCount, LibraryReadiness.FILTER_READY);
        }
        if (model.buildNeededCount > 0) {
            addFilter(target, "Build needed " + model.buildNeededCount,
                    LibraryReadiness.FILTER_BUILD_NEEDED);
        }
    }

    private void addFilter(LinearLayout target, String label, int filter) {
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
        if (target.getChildCount() > 0) params.leftMargin = PocketUi.dp(context, 14);
        target.addView(tab, params);
    }

    private void schedulePinnedFilterUpdate() {
        root.post(this::updatePinnedFilterVisibility);
    }

    private void updatePinnedFilterVisibility() {
        positionPinnedFilterBar();
        boolean show = model != null && model.showFilterTabs
                && filters.getChildCount() > 0 && filters.getHeight() > 0;
        if (show) {
            int[] filterLocation = new int[2];
            int[] scrollLocation = new int[2];
            filters.getLocationOnScreen(filterLocation);
            scroll.getLocationOnScreen(scrollLocation);
            show = filterLocation[1] < scrollLocation[1] + scroll.getPaddingTop()
                    + PocketUi.dp(context, 2);
        }
        pinnedFilterBar.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void positionPinnedFilterBar() {
        if (scroll.getHeight() == 0) return;
        int[] scrollLocation = new int[2];
        int[] rootLocation = new int[2];
        scroll.getLocationOnScreen(scrollLocation);
        root.getLocationOnScreen(rootLocation);
        FrameLayout.LayoutParams params =
                (FrameLayout.LayoutParams) pinnedFilterBar.getLayoutParams();
        int left = scrollLocation[0] - rootLocation[0];
        int top = scrollLocation[1] - rootLocation[1];
        if (params.width == scroll.getWidth() && params.leftMargin == left
                && params.topMargin == top) return;
        params.width = scroll.getWidth();
        params.leftMargin = left;
        params.topMargin = top;
        pinnedFilterBar.setLayoutParams(params);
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
        pinnedStorageLabel = PocketUi.small(context, progress.storageLabel);
        pinnedStorageLabel.setVisibility(progress.storageLabel.isEmpty()
                ? View.GONE : View.VISIBLE);
        card.addView(pinnedStorageLabel, PocketUi.gapTop(context, PocketUi.SPACE_2));
        pinnedStorageBar = Strip.card(context);
        pinnedStorageBar.setMax(1000);
        pinnedStorageBar.setProgress(progress.storagePermille);
        pinnedStorageBar.setVisibility(progress.storageAvailable ? View.VISIBLE : View.GONE);
        card.addView(pinnedStorageBar, PocketUi.gapTop(context, PocketUi.SPACE_1));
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
     * Peanuts-style cover cell: square art and a state mark in a focusable
     * FrameLayout (the D-pad target). The cell itself is not focusable so focus
     * cannot stick on a wrapper around the covers.
     */
    private View coverTile(GameItem game, int cellDp, boolean first) {
        return coverTile(game, cellDp, first, true);
    }

    private View coverTile(GameItem game, int cellDp, boolean first, boolean showMeta) {
        LinearLayout cell = new LinearLayout(context);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setFocusable(false);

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
        boolean hasIcon = false;
        if (game.iconPath != null) {
            android.graphics.Bitmap bitmap = BitmapFactory.decodeFile(game.iconPath);
            if (bitmap != null) {
                PocketUi.tileIcon(art, bitmap);
                hasIcon = true;
            }
        }
        art.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(context, artDp)));
        cover.addView(art);
        addCoverStateMark(cover, game, artDp, !hasIcon);
        addCoverNewMark(cover, game, artDp);
        cell.addView(cover, PocketUi.fill());
        gameCards.put(game.id, cell);
        gameFocusTargets.put(game.id, cover);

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
        if (game.building) {
            if (game.queued) {
                readinessLabel = game.status.isEmpty() ? "Queued" : game.status;
            } else if (game.buildPercent >= 0) {
                readinessLabel = PocketUi.joined("Building", game.buildPercent + " %");
            } else {
                readinessLabel = "Building";
            }
        } else if (game.ready) {
            readinessLabel = "Ready";
        } else {
            readinessLabel = "Build needed";
        }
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

    private void addCoverStateMark(FrameLayout cover, GameItem game, int artDp,
            boolean letterTile) {
        int markDp = CoverMarks.size(artDp);
        View mark;
        if (game.building && game.queued) {
            mark = CoverMarks.queued(context, markDp, game.queuePlace);
        } else if (game.building) {
            CoverMarks.BuildPill pill = new CoverMarks.BuildPill(context, markDp,
                    game.buildPercent, false);
            pill.setTag("build-pill");
            pill.grow();
            mark = pill;
        } else if (game.ready) {
            mark = CoverMarks.round(context, markDp, PocketUi.leafColor(context), 0,
                    "check", android.graphics.Color.WHITE);
        } else {
            mark = CoverMarks.round(context, markDp, PocketUi.bananaColor(context),
                    letterTile ? PocketUi.onBananaColor(context) : 0,
                    "build", PocketUi.onBananaColor(context));
        }
        FrameLayout.LayoutParams markParams = CoverMarks.place(context, markDp);
        if (mark instanceof ImageView) {
            markParams.width = PocketUi.dp(context, markDp);
        }
        cover.addView(mark, markParams);
    }

    private void addCoverNewMark(FrameLayout cover, GameItem game, int artDp) {
        if (game.building || !HomeLibraryPolicy.isNew(game.addedAt, game.lastPlayed,
                System.currentTimeMillis())) return;
        cover.addView(CoverMarks.newPill(context, artDp));
    }

    private void wireGameActions(View target, View art, TextView title, GameItem game,
            boolean first) {
        wireGameActions(target, art, title, game, first,
                game.building ? game.status : game.ready ? "Ready" : "Build needed");
    }

    private void wireGameActions(View target, View art, TextView title, GameItem game,
            boolean first, CharSequence readinessLabel) {
        target.setContentDescription(game.title + ", " + readinessLabel
                + ". Tap to play or build. Hold or press Y for "
                + (game.id.startsWith("dump:") ? "build options." : "details."));
        if (first) target.setFocusedByDefault(true);
        target.setOnFocusChangeListener((view, focused) -> {
            if (title != null) {
                title.setTextColor(focused ? PocketUi.bananaColor(context)
                        : PocketUi.textColor(context));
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
            if (canShowLetterRail()
                    && (keyCode == KeyEvent.KEYCODE_BUTTON_L2
                    || keyCode == KeyEvent.KEYCODE_BUTTON_R2)) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    int current = -1;
                    for (int i = 0; i < model.games.size(); i++) {
                        if (game.id.equals(model.games.get(i).id)) {
                            current = i;
                            break;
                        }
                    }
                    int next = HomeLibraryPolicy.jump(letterTitles(), current,
                            keyCode == KeyEvent.KEYCODE_BUTTON_R2 ? 1 : -1);
                    if (next >= 0) jumpToIndex(next);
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
                callbacks.onOpenDetails(game.id);
                return true;
            }
            return false;
        });
        // Build-needed packs build directly; game details remain available via Y/long-press.
        View.OnClickListener open = Feel.launch(view -> {
            if (callbacks == null) return;
            selectGame(game);
            if (game.building) callbacks.onOpenBuildProgress(game.id);
            else if (game.ready) callbacks.onPlay(game.id);
            else callbacks.onBuild(game.id);
        });
        target.setOnClickListener(open);
        target.setOnLongClickListener(view -> {
            if (callbacks == null) return false;
            Haptics.play(view, Haptics.Word.HEAVY);
            selectGame(game);
            callbacks.onOpenDetails(game.id);
            return true;
        });
    }

    private final class HomeFrame extends FrameLayout {
        private final ScaleGestureDetector scaleDetector;
        private final int[] scrollLocation = new int[2];
        private final int[] rootLocation = new int[2];
        private float scale = 1f;
        private boolean zooming;
        private boolean consuming;

        HomeFrame(Context context) {
            super(context);
            scaleDetector = new ScaleGestureDetector(context,
                    new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScaleBegin(ScaleGestureDetector detector) {
                    if (model == null || !HomeViews.zooms(model.view)
                            || model.filter == LibraryReadiness.FILTER_BUILDING
                            || model.setupEmpty || model.games.isEmpty() || dockFinding
                            || scroll.getVisibility() != View.VISIBLE) return false;
                    scroll.getLocationOnScreen(scrollLocation);
                    getLocationOnScreen(rootLocation);
                    Rect area = new Rect(
                            scrollLocation[0] - rootLocation[0],
                            scrollLocation[1] - rootLocation[1],
                            scrollLocation[0] - rootLocation[0] + scroll.getWidth(),
                            scrollLocation[1] - rootLocation[1] + scroll.getHeight());
                    if (!area.contains(Math.round(detector.getFocusX()),
                            Math.round(detector.getFocusY()))) return false;
                    if (model.dock && detector.getFocusY()
                            >= getHeight() - PocketUi.dp(context, 110)) return false;
                    scale = 1f;
                    zooming = true;
                    return true;
                }

                @Override public boolean onScale(ScaleGestureDetector detector) {
                    if (!zooming) return false;
                    scale *= detector.getScaleFactor();
                    if (scale > 1.25f || scale < 0.8f) {
                        int direction = scale > 1f ? -1 : 1;
                        scale = 1f;
                        consuming = true;
                        zoomOneStep(direction);
                    }
                    return true;
                }

                @Override public void onScaleEnd(ScaleGestureDetector detector) {
                    scale = 1f;
                    zooming = false;
                }
            });
            scaleDetector.setQuickScaleEnabled(false);
        }

        private void zoomOneStep(int direction) {
            if (model == null || callbacks == null) return;
            int width = context.getResources().getConfiguration().screenWidthDp;
            if (model.split) width = HomeViews.splitGridWidth(width);
            int next = HomeViews.zoomStep(model.view, width, model.zoom, direction);
            if (next != model.zoom) callbacks.onZoomChanged(model.view, next);
        }

        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            if (consuming) {
                scaleDetector.onTouchEvent(event);
                boolean ended = event.getActionMasked() == MotionEvent.ACTION_UP
                        || event.getActionMasked() == MotionEvent.ACTION_CANCEL;
                if (ended) consuming = false;
                return true;
            }
            boolean handled = super.dispatchTouchEvent(event);
            scaleDetector.onTouchEvent(event);
            if (consuming) {
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                return true;
            }
            return handled;
        }
    }

    private static String required(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("game id and title are required");
        }
        return value;
    }
}
