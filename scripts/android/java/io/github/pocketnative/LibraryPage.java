package io.github.pocketnative;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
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
    private final EditText search;
    private final LinearLayout filters;
    private final LinearLayout list;
    private final TextView count;
    private boolean bindingQuery;
    private Model model;

    LibraryPage(Context context, Model model, Callbacks callbacks) {
        this.context = context;
        this.callbacks = callbacks;
        root = PocketUi.page(context);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout heading = PocketUi.row(context);
        heading.addView(PocketUi.title(context, "Library"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        heading.addView(PocketUi.button(context, model.folderActionLabel, PocketUi.Kind.PRIMARY,
                view -> {
                    if (callbacks != null) callbacks.onLibraryFolderAction();
                }));
        root.addView(heading);
        TextView hint = PocketUi.small(context,
                "Games come from your base game folder. They are listed automatically; build one later when you want to play.");
        root.addView(hint, PocketUi.gapTop(context, PocketUi.SPACE_1));
        search = new EditText(context);
        search.setSingleLine(true);
        search.setTextColor(PocketUi.textColor(context));
        search.setHintTextColor(PocketUi.mutedColor(context));
        search.setHint("Search games by name or title ID");
        search.setContentDescription("Search games by name or title ID");
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        PocketUi.padField(search);
        search.setBackground(PocketUi.round(context, PocketUi.background(context),
                PocketUi.RADIUS_CONTROL, PocketUi.outlineColor(context), 1));
        search.setMinHeight(PocketUi.dp(context, PocketUi.CONTROL_MIN));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                if (!bindingQuery && LibraryPage.this.callbacks != null) {
                    LibraryPage.this.callbacks.onSearchChanged(value.toString());
                }
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        root.addView(search, PocketUi.gapTop(context, PocketUi.SPACE_3));

        filters = PocketUi.row(context);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        filters.setTag("library-filters");
        LinearLayout.LayoutParams filterParams = PocketUi.gapTop(context, PocketUi.SPACE_3);
        root.addView(filters, filterParams);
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
        if (!search.getText().toString().equals(next.query)) {
            bindingQuery = true;
            search.setText(next.query);
            search.setSelection(search.length());
            bindingQuery = false;
        }
        count.setText(next.count);
        if (root.getChildCount() > 0 && root.getChildAt(0) instanceof LinearLayout) {
            LinearLayout heading = (LinearLayout) root.getChildAt(0);
            for (int i = 0; i < heading.getChildCount(); i++) {
                View child = heading.getChildAt(i);
                if (child instanceof TextView && child.isClickable()) {
                    ((TextView) child).setText(next.folderActionLabel);
                    break;
                }
            }
        }
        filters.removeAllViews();
        addFilter("All", 0);
        addFilter("Ready", 1);
        addFilter("Build needed", 2);

        list.removeAllViews();
        if (next.games.isEmpty()) {
            TextView placeholder = PocketUi.body(context, next.emptyMessage);
            placeholder.setPadding(PocketUi.dp(context, PocketUi.SPACE_5),
                    PocketUi.dp(context, PocketUi.SPACE_6),
                    PocketUi.dp(context, PocketUi.SPACE_5),
                    PocketUi.dp(context, PocketUi.SPACE_6));
            placeholder.setBackground(PocketUi.round(context, PocketUi.surfaceColor(context),
                    PocketUi.RADIUS_CARD, PocketUi.outlineColor(context), 1));
            list.addView(placeholder, PocketUi.fill());
            return;
        }
        for (GameItem game : next.games) {
            list.addView(gameCard(game), cardParams());
        }
    }

    private void addFilter(String label, int filter) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        params.setMargins(PocketUi.dp(context, PocketUi.SPACE_1), 0,
                PocketUi.dp(context, PocketUi.SPACE_1), 0);
        filters.addView(PocketUi.chip(context, label, model != null && model.filter == filter,
                view -> {
                    if (callbacks != null) {
                        callbacks.onFilterChanged(filter);
                    }
                }), params);
    }

    private View gameCard(GameItem game) {
        LinearLayout card = PocketUi.listCard(context);
        card.setFocusable(true);
        card.setClickable(true);
        LinearLayout header = PocketUi.row(context);
        FrameLayout cover = new FrameLayout(context);
        LinearLayout.LayoutParams coverParams = new LinearLayout.LayoutParams(
                PocketUi.dp(context, 68), PocketUi.dp(context, 68));
        coverParams.rightMargin = PocketUi.dp(context, PocketUi.SPACE_3);
        ImageView icon = null;
        if (game.iconPath != null) {
            android.graphics.Bitmap bitmap = BitmapFactory.decodeFile(game.iconPath);
            if (bitmap != null) {
                icon = new ImageView(context);
                icon.setImageBitmap(bitmap);
                icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
                icon.setBackground(PocketUi.round(context, PocketUi.background(context),
                        PocketUi.RADIUS_LIST, 0, 0));
                icon.setClipToOutline(true);
                cover.addView(icon, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
        }
        if (icon == null) {
            TextView initial = PocketUi.title(context,
                    game.title.isEmpty() ? "?" : game.title.substring(0, 1).toUpperCase());
            initial.setGravity(Gravity.CENTER);
            initial.setBackground(PocketUi.round(context, PocketUi.tonalSurfaceColor(context),
                    PocketUi.RADIUS_LIST, PocketUi.outlineColor(context), 1));
            cover.addView(initial, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        header.addView(cover, coverParams);
        LinearLayout text = new LinearLayout(context);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(PocketUi.heading(context, game.title), PocketUi.fill());
        text.addView(PocketUi.caption(context, game.id), PocketUi.fill());
        header.addView(text, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        card.addView(header, PocketUi.fill());

        LinearLayout statusRow = PocketUi.row(context);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams statusRowParams = PocketUi.fill();
        statusRowParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        TextView chip = PocketUi.chip(context, game.ready ? "Ready" : "Build needed");
        chip.setContentDescription(game.ready ? "Ready to play" : "Build needed");
        statusRow.addView(chip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!game.status.isEmpty()) {
            TextView status = PocketUi.small(context, game.status);
            LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            statusParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
            statusRow.addView(status, statusParams);
        }
        card.addView(statusRow, statusRowParams);
        LinearLayout actions = PocketUi.row(context);
        LinearLayout.LayoutParams actionsParams = PocketUi.fill();
        actionsParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        actions.addView(PocketUi.button(context, game.ready ? "Play" : "Build",
                game.ready ? PocketUi.Kind.PRIMARY : PocketUi.Kind.TONAL,
                view -> {
                    if (callbacks == null) return;
                    callbacks.onGameSelected(game.id);
                    if (game.ready) callbacks.onPlay(game.id);
                    else callbacks.onOpenDetails(game.id);
                }), new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams optionsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        optionsParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        actions.addView(PocketUi.button(context, "Options", PocketUi.Kind.QUIET,
                view -> {
                    if (callbacks != null) {
                        callbacks.onGameSelected(game.id);
                        callbacks.onGameOptions(game.id);
                    }
                }), optionsParams);
        card.addView(actions, actionsParams);
        card.setContentDescription(game.title + ", " + game.status);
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

    private LinearLayout.LayoutParams cardParams() {
        return PocketUi.gapBottom(context, PocketUi.SPACE_3);
    }

    private static String required(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("game id and title are required");
        }
        return value;
    }
}
