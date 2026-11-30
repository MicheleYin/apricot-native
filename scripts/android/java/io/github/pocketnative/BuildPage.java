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
        LinearLayout heading = PocketUi.row(context);
        heading.addView(PocketUi.button(context, "Back", PocketUi.Kind.QUIET,
                view -> callbacks.onBack()));
        TextView title = PocketUi.title(context, "Build games");
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        titleParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        heading.addView(title, titleParams);
        TextView modeLabel = PocketUi.button(context,
                model.updating ? "New games" : "Update games", PocketUi.Kind.TONAL,
                view -> callbacks.onModeChanged(!model.updating));
        modeLabel.setSelected(model.updating);
        heading.addView(modeLabel);
        page.addView(heading, PocketUi.fill());

        TextView help = PocketUi.small(context, model.listHelp);
        page.addView(help, rowParams(context));
        if (!model.updating) {
            page.addView(PocketUi.button(context,
                    model.scanning ? "Looking for games..." : "Choose base game folder",
                    PocketUi.Kind.PRIMARY, view -> callbacks.onChooseFolder()), rowParams(context));
            View choose = page.getChildAt(page.getChildCount() - 1);
            choose.setEnabled(!model.scanning && !model.building);
            TextView folder = PocketUi.body(context, model.folderLabel);
            TextView status = PocketUi.small(context, model.folderStatus);
            page.addView(folder, PocketUi.fill());
            if (!model.folderStatus.isEmpty()) page.addView(status, PocketUi.fill());
            CheckBox precache = new CheckBox(context);
            precache.setText("Precache shaders");
            precache.setTextColor(PocketUi.textColor(context));
            precache.setTextSize(PocketUi.TEXT_BODY);
            precache.setChecked(model.precache);
            precache.setEnabled(!model.building);
            precache.setOnCheckedChangeListener((button, checked) ->
                    callbacks.onPrecacheChanged(checked));
            page.addView(precache, rowParams(context));
            page.addView(PocketUi.small(context,
                    "Works out the shaders a game's 3D models need, for it to build them the first time it starts instead of while you play. That first start takes longer."),
                    rowParams(context));
        }

        LinearLayout keyCard = PocketUi.listCard(context);
        TextView keys = PocketUi.body(context, model.consoleKeysStatus);
        keyCard.addView(keys);
        LinearLayout.LayoutParams keysParams = rowParams(context);
        page.addView(keyCard, keysParams);
        page.addView(PocketUi.button(context, "Add console keys (aes_keys.txt)",
                PocketUi.Kind.TONAL, view -> callbacks.onAddConsoleKeys()), rowParams(context));
        page.getChildAt(page.getChildCount() - 1).setEnabled(!model.building);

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
        LinearLayout games = new LinearLayout(context);
        games.setOrientation(LinearLayout.VERTICAL);
        for (GameItem game : model.games) {
            LinearLayout card = PocketUi.listCard(context);
            CheckBox check = new CheckBox(context);
            check.setText(game.label);
            check.setTextColor(PocketUi.textColor(context));
            check.setTextSize(PocketUi.TEXT_SMALL);
            check.setChecked(game.selected);
            check.setEnabled(!model.building);
            check.setOnCheckedChangeListener((button, checked) ->
                    callbacks.onGameSelectionChanged(game.id, checked));
            card.addView(check);
            if (!game.detail.isEmpty()) card.addView(PocketUi.small(context, game.detail));
            games.addView(card, rowParams(context));
        }
        page.addView(games, PocketUi.fill());

        long selected = model.games.stream().filter(game -> game.selected).count();
        String startText = selected > 1 ? "Start, " + selected + " games" : "Start";
        page.addView(PocketUi.button(context, startText, PocketUi.Kind.PRIMARY,
                view -> callbacks.onStartBuild()), rowParams(context));
        page.getChildAt(page.getChildCount() - 1).setEnabled(
                model.canStart && !model.building && selected > 0);

        if (model.building || model.backgroundBuild || !model.currentStatus.isEmpty()
                || !model.totalStatus.isEmpty() || !model.failures.isEmpty()) {
            LinearLayout progress = PocketUi.card(context);
            progress.addView(PocketUi.heading(context, "Build progress"));
            if (!model.currentStatus.isEmpty()) {
                progress.addView(PocketUi.body(context, model.currentStatus));
                progress.addView(progressBar(context, model.currentProgress));
            }
            if (!model.totalStatus.isEmpty()) {
                progress.addView(PocketUi.body(context, model.totalStatus));
                progress.addView(progressBar(context, model.totalProgress));
            }
            if (model.backgroundBuild) {
                progress.addView(PocketUi.small(context,
                        "Games are building in the background. Progress is in the notification."));
            }
            if (!model.progressNote.isEmpty()) progress.addView(PocketUi.small(context, model.progressNote));
            if (!model.failures.isEmpty()) {
                TextView failures = PocketUi.small(context, model.failures);
                failures.setTextColor(PocketUi.dangerColor(context));
                progress.addView(failures);
            }
            page.addView(progress, rowParams(context));
        }
        page.addView(PocketUi.button(context, "Back to games", PocketUi.Kind.QUIET,
                view -> callbacks.onBack()), rowParams(context));
        scroll.addView(page);
        return scroll;
    }

    private static ProgressBar progressBar(Context context, int value) {
        ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgress(clamp(value));
        return bar;
    }

    private static LinearLayout.LayoutParams rowParams(Context context) {
        return PocketUi.gapTop(context, PocketUi.SPACE_2);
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
