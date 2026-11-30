package io.github.pocketnative;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Build/update page presentation; folder scanning and compilation stay with the host. */
final class BuildPage {
    interface Callbacks {
        void onBack();
        void onModeChanged(boolean updateExistingGames);
        void onChooseFolder();
        void onPrecacheChanged(boolean enabled);
        void onAddConsoleKeys();
        void onSelectAll(boolean selected);
        void onGameSelectionChanged(String gameId, boolean selected);
        void onStartBuild();
    }

    static final class GameItem {
        final String id;
        final String label;
        final String detail;
        final boolean selected;

        GameItem(String id, String label, String detail, boolean selected) {
            this.id = required(id);
            this.label = required(label);
            this.detail = detail == null ? "" : detail;
            this.selected = selected;
        }
    }

    static final class Model {
        final boolean updating;
        final boolean building;
        final boolean backgroundBuild;
        final boolean precache;
        final boolean consoleKeysAvailable;
        final boolean sourceChosen;
        final boolean scanning;
        final boolean canStart;
        final String folderLabel;
        final String folderStatus;
        final String consoleKeysStatus;
        final String listHelp;
        final String currentStatus;
        final String totalStatus;
        final String progressNote;
        final String failures;
        final int currentProgress;
        final int totalProgress;
        final List<GameItem> games;

        Model(boolean updating, boolean building, boolean backgroundBuild, boolean precache,
                boolean consoleKeysAvailable, boolean sourceChosen, boolean scanning, boolean canStart,
                String folderLabel, String folderStatus, String consoleKeysStatus, String listHelp,
                String currentStatus, int currentProgress, String totalStatus, int totalProgress,
                String progressNote, String failures, List<GameItem> games) {
            this.updating = updating;
            this.building = building;
            this.backgroundBuild = backgroundBuild;
            this.precache = precache;
            this.consoleKeysAvailable = consoleKeysAvailable;
            this.sourceChosen = sourceChosen;
            this.scanning = scanning;
            this.canStart = canStart;
            this.folderLabel = or(folderLabel,
                    sourceChosen ? "Selected build folder" : "No folder chosen yet");
            this.folderStatus = or(folderStatus, "");
            this.consoleKeysStatus = or(consoleKeysStatus, consoleKeysAvailable
                    ? "Console keys: added"
                    : "Console keys: none, needed for .cia files and encrypted games");
            this.listHelp = or(listHelp, "");
            this.currentStatus = or(currentStatus, "");
            this.totalStatus = or(totalStatus, "");
            this.progressNote = or(progressNote, "");
            this.failures = or(failures, "");
            this.currentProgress = clamp(currentProgress);
            this.totalProgress = clamp(totalProgress);
            this.games = Collections.unmodifiableList(new ArrayList<>(games == null
                    ? Collections.emptyList() : games));
        }
    }

    private BuildPage() {
    }

    static View create(Context context, Model model, Callbacks callbacks) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout page = PocketUi.page(context);

        // Title + back live in the Launcher bar; mode toggle stays on-page.
        View mode = PocketUi.button(context,
                model.updating ? "New games" : "Update games", PocketUi.Kind.TONAL,
                view -> callbacks.onModeChanged(!model.updating));
        mode.setSelected(model.updating);
        LinearLayout tools = PocketUi.row(context);
        tools.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.END);
        tools.addView(mode, PocketUi.wrap());
        page.addView(tools);

        if (!model.listHelp.isEmpty()) {
            page.addView(PocketUi.small(context, model.listHelp), rowParams(context));
        }

        if (!model.updating) {
            page.addView(PocketUi.section(context, "Base game folder"),
                    PocketUi.gapTop(context, PocketUi.SECTION_GAP));
            LinearLayout folderCard = PocketUi.listCard(context);
            PocketUi.Action choose = PocketUi.action(context, "ic_add",
                    model.scanning ? "Looking for games..." : "Choose base game folder",
                    PocketUi.Kind.PRIMARY, view -> callbacks.onChooseFolder());
            choose.setEnabled(!model.scanning && !model.building);
            folderCard.addView(choose);
            folderCard.addView(PocketUi.body(context, model.folderLabel),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
            if (!model.folderStatus.isEmpty()) {
                folderCard.addView(PocketUi.small(context, model.folderStatus));
            }
            CheckBox precache = new CheckBox(context);
            precache.setText("Precache shaders");
            precache.setTextColor(PocketUi.textColor(context));
            precache.setTextSize(PocketUi.TEXT_BODY);
            precache.setChecked(model.precache);
            precache.setEnabled(!model.building);
            precache.setOnCheckedChangeListener((button, checked) ->
                    callbacks.onPrecacheChanged(checked));
            folderCard.addView(precache, PocketUi.gapTop(context, PocketUi.SPACE_2));
            folderCard.addView(PocketUi.small(context,
                    "Works out the shaders a game's 3D models need, for it to build them the first time it starts instead of while you play. That first start takes longer."));
            page.addView(folderCard, rowParams(context));
        }

        page.addView(PocketUi.section(context, "Console keys"),
                PocketUi.gapTop(context, PocketUi.SECTION_GAP));
        LinearLayout keyCard = PocketUi.listCard(context);
        PocketUi.Setting keys = PocketUi.setting(context, "🔑", "aes_keys.txt", null)
                .value(model.consoleKeysStatus);
        keys.view.setClickable(false);
        keys.view.setFocusable(false);
        keyCard.addView(keys.view);
        View addKeys = PocketUi.button(context, "Add console keys (aes_keys.txt)",
                PocketUi.Kind.TONAL, view -> callbacks.onAddConsoleKeys());
        addKeys.setEnabled(!model.building);
        keyCard.addView(addKeys, PocketUi.gapTop(context, PocketUi.SPACE_2));
        page.addView(keyCard, rowParams(context));

        page.addView(PocketUi.section(context, "Games"),
                PocketUi.gapTop(context, PocketUi.SECTION_GAP));
        TextView formats = PocketUi.caption(context,
                model.updating
                        ? "Rebuild games already in your library with this Pocket Native version."
                        : "Supported dumps: " + String.join(", ", PageModels.ROM_EXTENSIONS)
                                + ". Settled game folders appear as Build needed in the library; "
                                + "loose dumps under the base folder join this queue without building until you Start.");
        page.addView(formats, rowParams(context));

        if (model.games.size() > 1) {
            page.addView(PocketUi.button(context, "Select all", PocketUi.Kind.QUIET,
                    view -> callbacks.onSelectAll(model.games.stream().anyMatch(game -> !game.selected))),
                    rowParams(context));
        }
        LinearLayout games = PocketUi.listCard(context);
        for (GameItem game : model.games) {
            LinearLayout row = PocketUi.row(context);
            row.setPadding(PocketUi.dp(context, 10), PocketUi.dp(context, 7),
                    PocketUi.dp(context, 10), PocketUi.dp(context, 7));
            row.setMinimumHeight(PocketUi.dp(context, 52));
            TextView tile = PocketUi.tile(context, game.label, 36);
            LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(
                    PocketUi.dp(context, 36), PocketUi.dp(context, 36));
            tileParams.rightMargin = PocketUi.dp(context, 14);
            row.addView(tile, tileParams);
            LinearLayout text = new LinearLayout(context);
            text.setOrientation(LinearLayout.VERTICAL);
            CheckBox check = new CheckBox(context);
            check.setText(game.label);
            check.setTextColor(PocketUi.textColor(context));
            check.setTextSize(PocketUi.TEXT_BODY);
            check.setTypeface(PocketUi.face(600));
            check.setChecked(game.selected);
            check.setEnabled(!model.building);
            check.setOnCheckedChangeListener((button, checked) ->
                    callbacks.onGameSelectionChanged(game.id, checked));
            text.addView(check);
            if (!game.detail.isEmpty()) text.addView(PocketUi.small(context, game.detail));
            row.addView(text, PocketUi.weight());
            games.addView(row);
        }
        if (model.games.isEmpty()) {
            games.addView(PocketUi.small(context, "No games in the queue yet."));
        }
        page.addView(games, rowParams(context));

        long selected = model.games.stream().filter(game -> game.selected).count();
        String startText = selected > 1 ? "Start, " + selected + " games" : "Start";
        PocketUi.Action start = PocketUi.action(context, "ic_build", startText,
                PocketUi.Kind.PRIMARY, view -> callbacks.onStartBuild());
        start.setEnabled(model.canStart && !model.building && selected > 0);
        page.addView(start, PocketUi.gapTop(context, PocketUi.GAP));

        if (model.building || model.backgroundBuild || !model.currentStatus.isEmpty()
                || !model.totalStatus.isEmpty() || !model.failures.isEmpty()) {
            page.addView(PocketUi.section(context, "Progress"),
                    PocketUi.gapTop(context, PocketUi.SECTION_GAP));
            LinearLayout progress = PocketUi.card(context);
            if (!model.currentStatus.isEmpty()) {
                progress.addView(PocketUi.body(context, model.currentStatus));
                ProgressBar current = Strip.card(context);
                current.setMax(1000);
                current.setProgress(clamp(model.currentProgress));
                progress.addView(current, PocketUi.gapTop(context, PocketUi.SPACE_2));
            }
            if (!model.totalStatus.isEmpty()) {
                progress.addView(PocketUi.body(context, model.totalStatus),
                        PocketUi.gapTop(context, PocketUi.SPACE_2));
                ProgressBar total = Strip.card(context);
                total.setMax(1000);
                total.setProgress(clamp(model.totalProgress));
                progress.addView(total, PocketUi.gapTop(context, PocketUi.SPACE_2));
            }
            if (model.backgroundBuild) {
                progress.addView(PocketUi.small(context,
                        "Games are building in the background. Progress is in the notification."),
                        PocketUi.gapTop(context, PocketUi.SPACE_2));
            }
            if (!model.progressNote.isEmpty()) {
                progress.addView(PocketUi.small(context, model.progressNote),
                        PocketUi.gapTop(context, PocketUi.SPACE_2));
            }
            if (!model.failures.isEmpty()) {
                TextView failures = PocketUi.small(context, model.failures);
                failures.setTextColor(PocketUi.dangerColor(context));
                progress.addView(failures, PocketUi.gapTop(context, PocketUi.SPACE_2));
            }
            page.addView(progress, rowParams(context));
        }
        // Back is only the header leading control (no second "Back to games" button).
        scroll.addView(page);
        return scroll;
    }

    private static LinearLayout.LayoutParams rowParams(Context context) {
        return PocketUi.gapTop(context, PocketUi.GAP);
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(1000, value));
    }

    private static String required(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("game id and label are required");
        }
        return value;
    }

    private static String or(String value, String fallback) {
        return value == null ? fallback : value;
    }
}
