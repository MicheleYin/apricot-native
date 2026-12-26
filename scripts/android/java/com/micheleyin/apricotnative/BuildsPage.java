package com.micheleyin.apricotnative;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Peanuts-style Builds surface: Now (running + Up next) and History.
 * Host owns queue / rebuild; this class only paints snapshots.
 */
final class BuildsPage {
    interface Host {
        BuildSteps.Now now();
        List<BuildSteps.Waiting> waiting();
        List<BuildHistory.Record> history();
        void onRetry(String gameId);
        void onOpenGame(String gameId);
        void onRemoveWaiting(String gameId);
        void onBuildNext(String gameId);
        void onMoveWaiting(String gameId, int delta);
        void onPause();
        void onResume();
        void onStop();
        boolean paused();
        void onShareLog(BuildHistory.Record record);
        void onClose();
    }

    static final int TAB_NOW = 0;
    static final int TAB_HISTORY = 1;

    private final Context context;
    private final Host host;
    private final LinearLayout root;
    private final LinearLayout tabs;
    private final ScrollView scroll;
    private final LinearLayout body;
    private int tab = TAB_NOW;
    private TextView livePercent;
    private TextView liveDetail;
    private TextView liveEta;
    private ProgressBar liveBar;
    private final List<TextView> stepLabels = new ArrayList<>();
    private final List<TextView> stepPercents = new ArrayList<>();

    BuildsPage(Context context, Host host) {
        this.context = context;
        this.host = host;
        root = PocketUi.page(context);
        root.setPadding(root.getPaddingLeft(), root.getPaddingTop(),
                root.getPaddingRight(), 0);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tabs = PocketUi.row(context);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setFocusable(false);
        PocketUi.padBottomForSystemBars(scroll, PocketUi.PAGE_BOTTOM);
        body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(PocketUi.header(context,
                PocketUi.back(context, view -> {
                    if (host != null) host.onClose();
                }), "Builds", null));
        LinearLayout.LayoutParams tabsParams = PocketUi.wrap();
        tabsParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        tabsParams.bottomMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        body.addView(tabs, tabsParams);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        render();
    }

    View view() {
        return root;
    }

    int tab() {
        return tab;
    }

    void setTab(int next) {
        tab = next == TAB_HISTORY ? TAB_HISTORY : TAB_NOW;
        render();
    }

    /** Full rebuild of tabs + body. */
    void render() {
        paintTabs();
        if (body.getChildCount() > 2) {
            body.removeViews(2, body.getChildCount() - 2);
        }
        livePercent = null;
        liveDetail = null;
        liveEta = null;
        liveBar = null;
        stepLabels.clear();
        stepPercents.clear();
        if (tab == TAB_HISTORY) {
            paintHistory();
        } else {
            paintNow();
        }
    }

    /**
     * In-place Now updates (percent / steps / detail) without rebuilding Up next.
     * @return false when structure changed (caller should {@link #render()}).
     */
    boolean live() {
        if (tab != TAB_NOW || host == null) return false;
        BuildSteps.Now now = host.now();
        if (now == null) return liveBar != null; // was showing a run → need full render
        if (liveBar == null) return true;
        if (livePercent != null) {
            livePercent.setText(now.percent >= 0 ? now.percent + " %" : "…");
        }
        if (liveDetail != null) {
            liveDetail.setText(now.detail == null || now.detail.isEmpty()
                    ? BuildSteps.name(now.stage) : now.detail);
        }
        if (liveEta != null) {
            String eta = BuildTime.leftWords(now.leftMs);
            liveEta.setText(eta);
            liveEta.setVisibility(eta.isEmpty() ? View.GONE : View.VISIBLE);
        }
        liveBar.setIndeterminate(now.percent < 0);
        if (now.percent >= 0) {
            liveBar.setMax(100);
            liveBar.setProgress(Math.max(0, Math.min(100, now.percent)));
        }
        for (int i = 0; i < stepLabels.size(); i++) {
            boolean current = now.stage == i;
            boolean done = now.stage > i;
            String label = BuildSteps.NAMES[i];
            if (done) label = "✓  " + label;
            else if (current) label = "→  " + label;
            else label = "    " + label;
            stepLabels.get(i).setText(label);
            stepLabels.get(i).setTextColor(current || done
                    ? PocketUi.textColor(context) : PocketUi.mutedColor(context));
            if (i < stepPercents.size()) {
                TextView p = stepPercents.get(i);
                if (current && now.stagePercent >= 0) {
                    p.setText(now.stagePercent + " %");
                    p.setVisibility(View.VISIBLE);
                } else {
                    p.setVisibility(View.GONE);
                }
            }
        }
        return false;
    }

    private void paintTabs() {
        tabs.removeAllViews();
        tabs.addView(tabButton("Now", TAB_NOW), PocketUi.wrap());
        LinearLayout.LayoutParams hist = PocketUi.wrap();
        hist.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        tabs.addView(tabButton("History", TAB_HISTORY), hist);
    }

    private Button tabButton(String label, int which) {
        Button b = PocketUi.filterButton(context, label, tab == which, v -> setTab(which));
        return b;
    }

    private void paintNow() {
        BuildSteps.Now now = host == null ? null : host.now();
        List<BuildSteps.Waiting> waiting = host == null ? null : host.waiting();
        if (now != null) {
            body.addView(runningCard(now), PocketUi.fill());
            LinearLayout controls = PocketUi.row(context);
            boolean paused = host != null && host.paused();
            Button pause = PocketUi.button(context, paused ? "Resume" : "Pause",
                    PocketUi.Kind.TONAL, v -> {
                        if (host == null) return;
                        if (paused) host.onResume();
                        else host.onPause();
                    });
            Button stop = PocketUi.button(context, "Stop", PocketUi.Kind.DANGER, v -> {
                if (host != null) host.onStop();
            });
            controls.addView(pause, PocketUi.weight());
            LinearLayout.LayoutParams stopParams = PocketUi.weight();
            stopParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
            controls.addView(stop, stopParams);
            body.addView(controls, PocketUi.gapTop(context, PocketUi.SPACE_2));
            if (paused) {
                body.addView(PocketUi.small(context,
                        "Paused. The current step finishes, then the build waits."),
                        PocketUi.gapTop(context, PocketUi.SPACE_1));
            }
        } else {
            LinearLayout empty = PocketUi.card(context);
            empty.addView(PocketUi.heading(context, "Nothing builds now"));
            empty.addView(PocketUi.small(context,
                    "Start a build from a cover or Manage. Progress stays on the cover and here."),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
            body.addView(empty, PocketUi.fill());
        }
        body.addView(PocketUi.section(context, "Up next"),
                PocketUi.gapTop(context, PocketUi.SECTION_GAP));
        if (waiting == null || waiting.isEmpty()) {
            body.addView(PocketUi.small(context, "No games waiting behind the current build."),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
        } else {
            LinearLayout card = PocketUi.listCard(context);
            for (int i = 0; i < waiting.size(); i++) {
                BuildSteps.Waiting w = waiting.get(i);
                PocketUi.Setting row = PocketUi.setting(context, "ic_build", w.name, v -> {
                    if (host != null) showWaitingMenu(w);
                }).value(BuildSteps.placeText(w.place, w.of)).chevron(context);
                LinearLayout item = PocketUi.row(context);
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.addView(row.view, PocketUi.weight());
                if (i > 0) {
                    card.addView(item, PocketUi.gapTop(context, PocketUi.SPACE_2));
                } else {
                    card.addView(item);
                }
            }
            body.addView(card, PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
    }

    private View runningCard(BuildSteps.Now now) {
        LinearLayout card = PocketUi.card(context);
        card.addView(PocketUi.heading(context, now.name.isEmpty() ? "Building" : now.name));
        livePercent = PocketUi.status(context,
                now.percent >= 0 ? now.percent + " %" : "Starting…",
                PocketUi.accentColor(context));
        card.addView(livePercent, PocketUi.gapTop(context, PocketUi.SPACE_2));
        liveBar = Strip.card(context);
        liveBar.setMax(100);
        liveBar.setIndeterminate(now.percent < 0);
        if (now.percent >= 0) liveBar.setProgress(now.percent);
        card.addView(liveBar, PocketUi.gapTop(context, PocketUi.SPACE_2));
        liveDetail = PocketUi.small(context,
                now.detail == null || now.detail.isEmpty()
                        ? BuildSteps.name(now.stage) : now.detail);
        card.addView(liveDetail, PocketUi.gapTop(context, PocketUi.SPACE_1));
        liveEta = PocketUi.caption(context, BuildTime.leftWords(now.leftMs));
        liveEta.setVisibility(liveEta.getText().length() == 0 ? View.GONE : View.VISIBLE);
        card.addView(liveEta, PocketUi.gapTop(context, PocketUi.SPACE_1));

        card.addView(PocketUi.section(context, "Steps"),
                PocketUi.gapTop(context, PocketUi.GAP));
        for (int i = 0; i < BuildSteps.COUNT; i++) {
            LinearLayout row = PocketUi.row(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            boolean current = now.stage == i;
            boolean done = now.stage > i;
            String label = BuildSteps.NAMES[i];
            if (done) label = "✓  " + label;
            else if (current) label = "→  " + label;
            else label = "    " + label;
            TextView name = PocketUi.text(context, label, PocketUi.TEXT_BODY,
                    current || done ? PocketUi.textColor(context) : PocketUi.mutedColor(context),
                    current ? 700 : 500);
            stepLabels.add(name);
            row.addView(name, PocketUi.weight());
            TextView pct = PocketUi.small(context,
                    current && now.stagePercent >= 0 ? now.stagePercent + " %" : "");
            pct.setVisibility(current && now.stagePercent >= 0 ? View.VISIBLE : View.GONE);
            stepPercents.add(pct);
            row.addView(pct, PocketUi.wrap());
            card.addView(row, PocketUi.gapTop(context, PocketUi.SPACE_1));
        }
        return card;
    }

    private void paintHistory() {
        List<BuildHistory.Record> records = host == null ? null : host.history();
        if (records == null || records.isEmpty()) {
            LinearLayout empty = PocketUi.card(context);
            empty.addView(PocketUi.heading(context, "No builds yet"));
            empty.addView(PocketUi.small(context,
                    "Finished builds appear here. Retry opens the same rebuild path as Manage."),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
            body.addView(empty, PocketUi.fill());
            return;
        }
        DateFormat fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
        LinearLayout card = PocketUi.listCard(context);
        for (int i = 0; i < records.size(); i++) {
            BuildHistory.Record r = records.get(i);
            boolean ok = BuildHistory.OK.equals(r.result);
            String when = r.endedAt > 0 ? fmt.format(new Date(r.endedAt)) : "";
            String value = (ok ? "Built" : "Stopped")
                    + (when.isEmpty() ? "" : " · " + when)
                    + (r.message.isEmpty() ? "" : " · " + firstLine(r.message));
            PocketUi.Setting row = PocketUi.setting(context,
                    ok ? "check" : "ic_build", r.name, v -> {
                        if (host == null) return;
                        showHistoryMenu(r, ok);
                    }).value(value).chevron(context);
            row.view.setContentDescription(ok
                    ? r.name + ", built. Open game."
                    : r.name + ", stopped. Retry build.");
            if (i > 0) {
                card.addView(row.view, PocketUi.gapTop(context, PocketUi.SPACE_2));
            } else {
                card.addView(row.view);
            }
        }
        body.addView(card, PocketUi.fill());
    }

    private void showWaitingMenu(BuildSteps.Waiting waiting) {
        Activity activity = PocketUi.activityOf(context);
        if (activity == null || host == null) return;
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(PocketUi.action(context, "ic_build", "Build next", PocketUi.Kind.TONAL, v -> {
            host.onBuildNext(waiting.id);
        }), PocketUi.fill());
        box.addView(PocketUi.button(context, "Move up", PocketUi.Kind.QUIET, v -> {
            host.onMoveWaiting(waiting.id, -1);
        }), PocketUi.gapTop(context, PocketUi.SPACE_2));
        box.addView(PocketUi.button(context, "Move down", PocketUi.Kind.QUIET, v -> {
            host.onMoveWaiting(waiting.id, 1);
        }), PocketUi.gapTop(context, PocketUi.SPACE_2));
        box.addView(PocketUi.button(context, "Remove from queue", PocketUi.Kind.QUIET, v -> {
            host.onRemoveWaiting(waiting.id);
        }), PocketUi.gapTop(context, PocketUi.SPACE_2));
        box.addView(PocketUi.button(context, "Open game", PocketUi.Kind.QUIET, v -> {
            host.onOpenGame(waiting.id);
        }), PocketUi.gapTop(context, PocketUi.SPACE_2));
        PocketUi.sheet(activity, waiting.name, box).setNegativeButton("Close", null).show();
    }

    private void showHistoryMenu(BuildHistory.Record record, boolean ok) {
        Activity activity = PocketUi.activityOf(context);
        if (activity == null || host == null) return;
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        if (ok) {
            box.addView(PocketUi.action(context, "ic_play", "Open game", PocketUi.Kind.PRIMARY, v -> {
                host.onOpenGame(record.id);
            }), PocketUi.fill());
        } else {
            box.addView(PocketUi.action(context, "ic_build", "Retry", PocketUi.Kind.PRIMARY, v -> {
                host.onRetry(record.id);
            }), PocketUi.fill());
        }
        box.addView(PocketUi.button(context, "Share build log", PocketUi.Kind.TONAL, v -> {
            host.onShareLog(record);
        }), PocketUi.gapTop(context, PocketUi.SPACE_2));
        PocketUi.sheet(activity, record.name, box).setNegativeButton("Close", null).show();
    }

    private static String firstLine(String message) {
        int n = message.indexOf('\n');
        String line = n < 0 ? message : message.substring(0, n);
        return line.length() > 80 ? line.substring(0, 77) + "…" : line;
    }
}
