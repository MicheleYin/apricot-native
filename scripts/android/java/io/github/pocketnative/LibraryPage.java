package io.github.pocketnative;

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
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pocket Native library view. Filtering, launching, and navigation remain host-owned. */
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

        GameItem(String id, String title, String status, String iconPath, boolean ready) {
            this(id, title, status, iconPath, ready, false, false, -1, "");
        }

        GameItem(String id, String title, String status, String iconPath, boolean ready,
                boolean building, boolean queued, int buildPercent, String buildDetail) {
            this.id = required(id);
            this.title = required(title);
            this.status = status == null ? "" : status;
            this.iconPath = iconPath;
            this.ready = ready;
            this.building = building;
            this.queued = queued;
            this.buildPercent = buildPercent;
            this.buildDetail = buildDetail == null ? "" : buildDetail;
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
        final List<GameItem> games;

        Model(String query, int filter, String count, String emptyMessage, List<GameItem> games) {
            this(query, filter, count, emptyMessage, "Choose folder", false, null, games);
        }

        Model(String query, int filter, String count, String emptyMessage,
                String folderActionLabel, List<GameItem> games) {
            this(query, filter, count, emptyMessage, folderActionLabel, false, null, games);
        }

        Model(String query, int filter, String count, String emptyMessage,
                String folderActionLabel, boolean showBuildingFilter,
                BuildProgress pinnedProgress, List<GameItem> games) {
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
    private Model model;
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
                "Games come from your base game folder. They are listed automatically; build one later when you want to play.");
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
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        render(model);
    }

    View view() {
        return root;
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
        if (next.pinnedProgress != null && (next.filter == LibraryReadiness.FILTER_BUILDING
                || next.filter == LibraryReadiness.FILTER_ALL)) {
            list.addView(pinnedBuildCard(next.pinnedProgress),
                    PocketUi.gapBottom(context, PocketUi.GAP));
        }
        if (next.games.isEmpty() && next.pinnedProgress == null) {
            LinearLayout empty = PocketUi.card(context);
            empty.addView(PocketUi.body(context, next.emptyMessage));
            list.addView(empty, PocketUi.fill());
            return;
        }
        if (next.games.isEmpty() && next.filter == LibraryReadiness.FILTER_BUILDING
                && next.pinnedProgress != null) {
            // Progress card alone is enough while a loose dump builds.
            return;
        }
        if (next.games.isEmpty()) {
            LinearLayout empty = PocketUi.card(context);
            empty.addView(PocketUi.body(context, next.emptyMessage));
            list.addView(empty, PocketUi.fill());
            return;
        }
        for (int index = 0; index < next.games.size(); index++) {
            View card = gameCard(next.games.get(index));
            list.addView(card, PocketUi.gapBottom(context, PocketUi.GAP));
            PocketUi.enter(card, index * 24L);
        }
    }

    /**
     * Live-update the pinned build card and matching game card without rebuilding
     * the whole list (peanuts {@code updateBuildCard}).
     */
    void updateLiveProgress(BuildProgress progress, String activeGameId, int percent,
            boolean indeterminate, String statusLabel, String detail) {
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
        ProgressBar strip = card.findViewWithTag("build-strip");
        if (strip != null) {
            strip.setVisibility(View.VISIBLE);
            strip.setIndeterminate(indeterminate);
            if (!indeterminate) {
                strip.setMax(100);
                strip.setProgress(Math.max(0, Math.min(100, percent)));
            }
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
        PocketUi.Action open = PocketUi.action(context, "ic_build", "Open progress",
                PocketUi.Kind.TONAL, view -> {
                    if (callbacks != null) callbacks.onOpenBuildProgress(null);
                });
        card.addView(open, PocketUi.gapTop(context, PocketUi.GAP));
        return card;
    }

    private View gameCard(GameItem game) {
        LinearLayout card = PocketUi.card(context);
        card.setFocusable(true);
        card.setClickable(true);
        card.setTag("game-card:" + game.id);
        gameCards.put(game.id, card);

        LinearLayout header = PocketUi.row(context);
        TextView cover = PocketUi.tile(context, game.title, 56);
        if (game.iconPath != null) {
            android.graphics.Bitmap bitmap = BitmapFactory.decodeFile(game.iconPath);
            if (bitmap != null) PocketUi.tileIcon(cover, bitmap);
        }
        LinearLayout.LayoutParams coverParams = new LinearLayout.LayoutParams(
                PocketUi.dp(context, 56), PocketUi.dp(context, 56));
        coverParams.rightMargin = PocketUi.dp(context, PocketUi.GAP);
        header.addView(cover, coverParams);

        LinearLayout text = new LinearLayout(context);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView title = PocketUi.label(context, game.title);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(title, PocketUi.fill());
        text.addView(PocketUi.caption(context, game.id), PocketUi.fill());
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
        text.addView(readiness, PocketUi.gapTop(context, PocketUi.SPACE_1));
        String detail = !game.buildDetail.isEmpty() ? game.buildDetail : game.status;
        if (!detail.isEmpty()) {
            TextView detailView = PocketUi.small(context, detail);
            detailView.setTag("build-detail");
            text.addView(detailView, PocketUi.fill());
        }
        header.addView(text, PocketUi.weight());
        header.addView(PocketUi.more(context, "Options for " + game.title, view -> {
            if (callbacks != null) {
                callbacks.onGameSelected(game.id);
                callbacks.onGameOptions(game.id);
            }
        }));
        card.addView(header, PocketUi.fill());

        if (game.building && !game.queued) {
            ProgressBar strip = Strip.card(context);
            strip.setTag("build-strip");
            strip.setMax(100);
            strip.setIndeterminate(game.buildPercent < 0);
            if (game.buildPercent >= 0) {
                strip.setProgress(Math.max(0, Math.min(100, game.buildPercent)));
            }
            LinearLayout.LayoutParams stripParams = PocketUi.gapTop(context, PocketUi.SPACE_2);
            stripParams.width = ViewGroup.LayoutParams.MATCH_PARENT;
            stripParams.height = PocketUi.dp(context, 6);
            card.addView(strip, stripParams);
        }

        String actionLabel;
        String actionIcon;
        PocketUi.Kind actionKind;
        if (game.building) {
            actionLabel = game.queued ? "Queued" : "Building";
            actionIcon = "ic_build";
            actionKind = PocketUi.Kind.TONAL;
        } else if (game.ready) {
            actionLabel = "Play";
            actionIcon = "ic_play";
            actionKind = PocketUi.Kind.PRIMARY;
        } else {
            actionLabel = "Build";
            actionIcon = "ic_build";
            actionKind = PocketUi.Kind.TONAL;
        }
        PocketUi.Action primary = PocketUi.action(context, actionIcon, actionLabel, actionKind,
                view -> {
                    if (callbacks == null) return;
                    callbacks.onGameSelected(game.id);
                    if (game.building) callbacks.onOpenBuildProgress(game.id);
                    else if (game.ready) callbacks.onPlay(game.id);
                    else callbacks.onOpenDetails(game.id);
                });
        primary.setEnabled(!game.queued);
        card.addView(primary, PocketUi.gapTop(context, PocketUi.GAP));

        String description = game.title + ", " + readinessLabel
                + (detail.isEmpty() ? "" : ", " + detail);
        card.setContentDescription(description);
        card.setOnFocusChangeListener((view, focused) -> {
            if (focused && callbacks != null) callbacks.onGameSelected(game.id);
        });
        card.setOnKeyListener((view, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BUTTON_Y && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getRepeatCount() == 0 && callbacks != null) {
                callbacks.onGameSelected(game.id);
                callbacks.onGameOptions(game.id);
                return true;
            }
            return false;
        });
        card.setOnClickListener(view -> {
            if (callbacks == null) return;
            callbacks.onGameSelected(game.id);
            if (game.building) callbacks.onOpenBuildProgress(game.id);
            else if (game.ready) callbacks.onPlay(game.id);
            else callbacks.onOpenDetails(game.id);
        });
        card.setOnLongClickListener(view -> {
            if (callbacks == null) return false;
            callbacks.onGameSelected(game.id);
            callbacks.onGameOptions(game.id);
            return true;
        });
        return card;
    }

    private static String required(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("game id and title are required");
        }
        return value;
    }
}
