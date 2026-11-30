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
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pocket Native library view. Filtering, launching, and navigation remain host-owned. */
final class LibraryPage {
    interface Callbacks {
        void onSearchChanged(String query);
        void onFilterChanged(int filter);
        void onGameSelected(String gameId);
        void onGameOptions(String gameId);
        void onPlay(String gameId);
        void onOpenDetails(String gameId);
        void onLibraryFolderAction();
    }

    static final class GameItem {
        final String id;
        final String title;
        final String status;
        final String iconPath;
        final boolean ready;

        GameItem(String id, String title, String status, String iconPath, boolean ready) {
            this.id = required(id);
            this.title = required(title);
            this.status = status == null ? "" : status;
            this.iconPath = iconPath;
            this.ready = ready;
        }
    }

    static final class Model {
        final String query;
        final int filter;
        final String count;
        final String emptyMessage;
        final String folderActionLabel;
        final List<GameItem> games;

        Model(String query, int filter, String count, String emptyMessage, List<GameItem> games) {
            this(query, filter, count, emptyMessage, "Choose folder", games);
        }

        Model(String query, int filter, String count, String emptyMessage,
                String folderActionLabel, List<GameItem> games) {
            this.query = query == null ? "" : query;
            this.filter = filter < 0 || filter > 2 ? 0 : filter;
            this.count = count == null ? "" : count;
            this.emptyMessage = emptyMessage == null ? "No games found." : emptyMessage;
            this.folderActionLabel = folderActionLabel == null || folderActionLabel.isEmpty()
                    ? "Choose folder" : folderActionLabel;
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
        addFilter("All", 0);
        addFilter("Ready", 1);
        addFilter("Build needed", 2);

        list.removeAllViews();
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
        filters.addView(PocketUi.filterButton(context, label,
                model != null && model.filter == filter,
                view -> {
                    if (callbacks != null) {
                        callbacks.onFilterChanged(filter);
                    }
                }));
    }

    private View gameCard(GameItem game) {
        LinearLayout card = PocketUi.card(context);
        card.setFocusable(true);
        card.setClickable(true);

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
        TextView readiness = PocketUi.status(context,
                game.ready ? "Ready" : "Build needed", game.ready);
        readiness.setContentDescription(game.ready ? "Ready to play" : "Build needed");
        text.addView(readiness, PocketUi.gapTop(context, PocketUi.SPACE_1));
        if (!game.status.isEmpty()) {
            text.addView(PocketUi.small(context, game.status), PocketUi.fill());
        }
        header.addView(text, PocketUi.weight());
        header.addView(PocketUi.more(context, "Options for " + game.title, view -> {
            if (callbacks != null) {
                callbacks.onGameSelected(game.id);
                callbacks.onGameOptions(game.id);
            }
        }));
        card.addView(header, PocketUi.fill());

        PocketUi.Action primary = PocketUi.action(context,
                game.ready ? "ic_play" : "ic_build",
                game.ready ? "Play" : "Build",
                game.ready ? PocketUi.Kind.PRIMARY : PocketUi.Kind.TONAL,
                view -> {
                    if (callbacks == null) return;
                    callbacks.onGameSelected(game.id);
                    if (game.ready) callbacks.onPlay(game.id);
                    else callbacks.onOpenDetails(game.id);
                });
        card.addView(primary, PocketUi.gapTop(context, PocketUi.GAP));

        card.setContentDescription(game.title + ", "
                + (game.ready ? "Ready" : "Build needed")
                + (game.status.isEmpty() ? "" : ", " + game.status));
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
            if (game.ready) callbacks.onPlay(game.id);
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
