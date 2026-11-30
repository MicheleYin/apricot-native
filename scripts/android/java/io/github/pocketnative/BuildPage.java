package io.github.pocketnative;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Build progress presentation only. Selecting games and Update live on each
 * game's Manage sheet / Game settings — not a checkbox queue page.
 */
final class BuildPage {
    interface Callbacks {
        void onBack();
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
        final boolean building;
        final boolean backgroundBuild;
        final String currentStatus;
        final String totalStatus;
        final String progressNote;
        final String failures;
        final int currentProgress;
        final int totalProgress;
        final List<GameItem> games;

        Model(boolean building, boolean backgroundBuild,
                String currentStatus, int currentProgress, String totalStatus, int totalProgress,
                String progressNote, String failures, List<GameItem> games) {
            this.building = building;
            this.backgroundBuild = backgroundBuild;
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

        page.addView(PocketUi.small(context,
                "Build and Update are per-game settings on Manage / the game page. "
                        + "Progress also stays on the library cover."),
                rowParams(context));

        page.addView(PocketUi.section(context, "Progress"),
                PocketUi.gapTop(context, PocketUi.SECTION_GAP));
        LinearLayout progress = PocketUi.card(context);
        if (!model.currentStatus.isEmpty()) {
            progress.addView(PocketUi.status(context, model.currentStatus,
                    PocketUi.accentColor(context)));
            ProgressBar current = Strip.card(context);
            current.setMax(1000);
            current.setProgress(clamp(model.currentProgress));
            progress.addView(current, PocketUi.gapTop(context, PocketUi.SPACE_2));
            if (!model.building || model.currentProgress > 0) {
                progress.addView(PocketUi.small(context,
                                percentLabel(model.currentProgress)),
                        PocketUi.gapTop(context, PocketUi.SPACE_1));
            }
        } else {
            progress.addView(PocketUi.body(context,
                    model.backgroundBuild
                            ? "Games are building in the background."
                            : "No build in progress."));
        }
        if (!model.totalStatus.isEmpty()) {
            progress.addView(PocketUi.body(context, model.totalStatus),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
            ProgressBar total = Strip.card(context);
            total.setMax(1000);
            total.setProgress(clamp(model.totalProgress));
            progress.addView(total, PocketUi.gapTop(context, PocketUi.SPACE_2));
            progress.addView(PocketUi.small(context, percentLabel(model.totalProgress)),
                    PocketUi.gapTop(context, PocketUi.SPACE_1));
        }
        if (model.backgroundBuild) {
            progress.addView(PocketUi.small(context,
                    "Live progress is also on the library Building card and notification."),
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
        if (!model.games.isEmpty()) {
            progress.addView(PocketUi.caption(context, "In this run"),
                    PocketUi.gapTop(context, PocketUi.SPACE_3));
            for (GameItem game : model.games) {
                progress.addView(PocketUi.small(context,
                                game.label + (game.detail.isEmpty() ? "" : " · " + game.detail)),
                        PocketUi.gapTop(context, PocketUi.SPACE_1));
            }
        }
        page.addView(progress, rowParams(context));

        page.addView(PocketUi.button(context, "Back to library", PocketUi.Kind.QUIET,
                view -> callbacks.onBack()),
                PocketUi.gapTop(context, PocketUi.GAP));
        scroll.addView(page);
        return scroll;
    }

    private static LinearLayout.LayoutParams rowParams(Context context) {
        return PocketUi.gapTop(context, PocketUi.GAP);
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(1000, value));
    }

    private static String percentLabel(int progressThousandths) {
        return (clamp(progressThousandths) / 10) + " %";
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
