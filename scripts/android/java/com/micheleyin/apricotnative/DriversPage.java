package com.micheleyin.apricotnative;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * GPU drivers on the phone, plus public release lists the player can download.
 * Nothing is fetched until a source is opened.
 */
final class DriversPage {
    interface Host {
        List<String> drivers();
        String label(String name);
        String chosen();
        boolean forGame();
        String gpu();
        File cacheDir();
        File driversDir();
        void pick(String name);
        void remove(String name);
        void pickZip();
        void installed(String name);
        void failed(String message);
        void onClose();
    }

    private static final int SHOWN = 8;
    private static final long CACHE_MS = 10 * 60_000L;
    private static final Map<String, Cached> READ = new HashMap<>();

    private static final class Cached {
        final long at = System.currentTimeMillis();
        List<DriverCatalog.Release> releases;
        String error;
    }

    private final Context context;
    private final Host host;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LinearLayout root;
    private final LinearLayout body;
    private String sourceRepo;
    private String sourceLabel;
    private int shown = SHOWN;
    private boolean busy;
    private String status;
    private String jobUrl;
    private long jobDone;
    private long jobTotal;
    private ProgressBar jobBar;
    private TextView jobText;

    DriversPage(Context context, Host host) {
        this.context = context;
        this.host = host;
        root = PocketUi.page(context);
        root.setPadding(root.getPaddingLeft(), root.getPaddingTop(), root.getPaddingRight(), 0);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setFocusable(false);
        PocketUi.padBottomForSystemBars(scroll, PocketUi.PAGE_BOTTOM);
        body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        render();
    }

    View view() {
        return root;
    }

    /** Back closes a source first. Returns false when the page itself should close. */
    boolean consumeBack() {
        if (sourceRepo == null) return false;
        sourceRepo = null;
        sourceLabel = null;
        render();
        return true;
    }

    void render() {
        body.removeAllViews();
        jobBar = null;
        jobText = null;
        if (sourceRepo == null) paintMain();
        else paintSource();
    }

    private void paintMain() {
        body.addView(PocketUi.header(context,
                PocketUi.back(context, view -> host.onClose()), "GPU drivers", null));
        String gpu = host.gpu();
        String intro = "System is this device's own driver. A downloaded driver is used from the next game start, when Graphics API is Vulkan.";
        if (gpu != null && !gpu.isEmpty()) intro += " This GPU is " + gpu + ".";
        if (host.forGame()) intro += " A pick here is for this game.";
        body.addView(PocketUi.body(context, intro), PocketUi.gapTop(context, PocketUi.SPACE_2));

        body.addView(PocketUi.section(context, "On this phone"),
                PocketUi.gapTop(context, PocketUi.SECTION_GAP));
        LinearLayout list = PocketUi.listCard(context);
        String chosen = host.chosen();
        if (host.forGame()) {
            list.addView(choice("Default", "Follow the app's GPU driver",
                    chosen == null || chosen.isEmpty() || "default".equals(chosen), "default", false));
        }
        for (String name : host.drivers()) {
            boolean added = !"system".equals(name) && !GpuDrivers.BUILT_IN.equals(name);
            list.addView(choice(GpuDrivers.title(host.driversDir(), name),
                    GpuDrivers.detail(host.driversDir(), name),
                    name.equals(chosen), name, added));
        }
        body.addView(list, PocketUi.gapTop(context, PocketUi.SPACE_2));

        body.addView(PocketUi.section(context, "Download"),
                PocketUi.gapTop(context, PocketUi.SECTION_GAP));
        String family = DriverCatalog.family(gpu);
        if (family != null) {
            String hint = "mali".equals(family)
                    ? "Look for a PanVK build made for this Mali GPU."
                    : "Look for a driver made for Adreno " + family + ".";
            body.addView(PocketUi.small(context, hint), PocketUi.gapTop(context, PocketUi.SPACE_1));
        }
        LinearLayout sources = PocketUi.listCard(context);
        for (String[] source : DriverCatalog.sourcesFor(
                "mali".equals(family) ? "mali" : family == null ? null : "adreno")) {
            sources.addView(sourceRow(source));
        }
        body.addView(sources, PocketUi.gapTop(context, PocketUi.SPACE_2));

        body.addView(PocketUi.section(context, "From a file"),
                PocketUi.gapTop(context, PocketUi.SECTION_GAP));
        LinearLayout files = PocketUi.listCard(context);
        files.addView(actionRow("Pick a zip or library",
                "A driver zip with meta.json, or a 64-bit ARM library.",
                view -> {
                    if (!busy) host.pickZip();
                }));
        body.addView(files, PocketUi.gapTop(context, PocketUi.SPACE_2));
        if (status != null) {
            TextView line = PocketUi.small(context, status);
            body.addView(line, PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
    }

    private void paintSource() {
        body.addView(PocketUi.header(context,
                PocketUi.back(context, view -> consumeBack()),
                sourceLabel, "github.com/" + sourceRepo, null));
        String about = DriverCatalog.about(sourceRepo);
        if (!about.isEmpty()) {
            body.addView(PocketUi.body(context, about), PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        Cached cached = READ.get(sourceRepo);
        if (cached == null || System.currentTimeMillis() - cached.at > CACHE_MS) {
            load(sourceRepo);
            body.addView(waiting(), PocketUi.gapTop(context, PocketUi.SPACE_2));
            return;
        }
        if (cached.error != null) {
            body.addView(PocketUi.body(context,
                    "The releases did not load: " + cached.error + "."),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
            Button again = PocketUi.button(context, "Try again", PocketUi.Kind.TONAL, view -> {
                READ.remove(sourceRepo);
                render();
            });
            body.addView(again, PocketUi.gapTop(context, PocketUi.SPACE_2));
            return;
        }
        if (cached.releases.isEmpty()) {
            body.addView(PocketUi.body(context, "This source has no driver zips in its releases."),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
            return;
        }
        String phone = DriverCatalog.family(host.gpu());
        for (int i = 0; i < cached.releases.size() && i < shown; i++) {
            body.addView(releaseCard(cached.releases.get(i), phone),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        if (cached.releases.size() > shown) {
            body.addView(PocketUi.button(context, "Show older releases", PocketUi.Kind.TONAL,
                    view -> {
                        shown += SHOWN;
                        render();
                    }), PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
    }

    private View releaseCard(DriverCatalog.Release release, String phone) {
        LinearLayout card = PocketUi.card(context);
        String when = day(release.date);
        card.addView(PocketUi.label(context, release.title));
        card.addView(PocketUi.small(context, (release.prerelease ? "Pre-release, " : "") + when));
        TextView notes = null;
        Button toggle = null;
        if (!release.notes.trim().isEmpty()) {
            notes = PocketUi.small(context, shortNotes(release.notes));
            notes.setVisibility(View.GONE);
            toggle = PocketUi.button(context, "Notes", PocketUi.Kind.QUIET, null);
            TextView body = notes;
            Button notesButton = toggle;
            toggle.setOnClickListener(view -> {
                boolean open = body.getVisibility() != View.VISIBLE;
                body.setVisibility(open ? View.VISIBLE : View.GONE);
                notesButton.setText(open ? "Hide notes" : "Notes");
            });
        }
        for (int i = 0; i < release.assets.size(); i++) {
            // Notes sits beside the first Install so the release does not spend a row on it.
            card.addView(fileRow(release.assets.get(i), phone, i == 0 ? toggle : null),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
            if (i == 0 && notes != null) {
                card.addView(notes, PocketUi.gapTop(context, PocketUi.SPACE_1));
            }
        }
        if (release.assets.isEmpty() && toggle != null) {
            card.addView(toggle, PocketUi.gapTop(context, PocketUi.SPACE_1));
            card.addView(notes, PocketUi.gapTop(context, PocketUi.SPACE_1));
        }
        return card;
    }

    private View fileRow(DriverCatalog.Asset asset, String phone, Button notes) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = PocketUi.row(context);
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(PocketUi.label(context, asset.name));
        String gpus = DriverCatalog.words(asset.gpus);
        col.addView(PocketUi.small(context, size(asset.size)
                + (gpus.isEmpty() ? "" : ", for " + gpus)));
        boolean other = DriverCatalog.otherGpu(asset.gpus, phone);
        if (other) {
            col.addView(PocketUi.small(context, "Not made for this GPU."));
        }
        top.addView(col, PocketUi.weight());
        if (notes != null) {
            LinearLayout.LayoutParams notesParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            notesParams.rightMargin = PocketUi.dp(context, PocketUi.SPACE_1);
            top.addView(notes, notesParams);
        }
        if (GpuDrivers.hasAsset(host.driversDir(), asset.url, asset.name)) {
            top.addView(PocketUi.small(context, "Installed"));
        } else {
            Button install = PocketUi.button(context, "Install",
                    other ? PocketUi.Kind.TONAL : PocketUi.Kind.PRIMARY, view -> {
                        if (busy) return;
                        if (!other) {
                            download(asset);
                            return;
                        }
                        PocketUi.dialog(context)
                                .setTitle("Install " + asset.name + "?")
                                .setMessage("This file is made for " + gpus
                                        + ". This device's GPU is " + host.gpu()
                                        + ". You can pick System again at any time.")
                                .setPositiveButton("Install", (dialog, which) -> download(asset))
                                .setNegativeButton("Cancel", null)
                                .show();
                    });
            install.setEnabled(!busy);
            top.addView(install);
        }
        box.addView(top);
        if (asset.url.equals(jobUrl)) {
            jobBar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
            jobText = PocketUi.small(context, "");
            box.addView(jobBar, PocketUi.gapTop(context, PocketUi.SPACE_2));
            box.addView(jobText, PocketUi.gapTop(context, PocketUi.SPACE_1));
            paintProgress();
        }
        return box;
    }

    private void download(DriverCatalog.Asset asset) {
        if (busy) return;
        busy = true;
        status = null;
        jobUrl = asset.url;
        jobDone = 0;
        jobTotal = asset.size;
        render();
        File cache = host.cacheDir();
        new Thread(() -> {
            File zip = new File(cache, "driver-download.zip");
            String message;
            String installed = null;
            try {
                DriverFetch.download(asset.url, zip, asset.size, (done, total) -> ui.post(() -> {
                    jobDone = done;
                    jobTotal = total;
                    paintProgress();
                }));
                try (FileInputStream in = new FileInputStream(zip)) {
                    installed = GpuDrivers.install(host.driversDir(), in, asset.name);
                }
                GpuDrivers.rememberOrigin(host.driversDir(), installed, asset.url, asset.name);
                message = "Installed " + host.label(installed) + ". It applies from the next game start.";
            } catch (IOException | RuntimeException error) {
                message = "Not installed: " + reason(error) + ".";
            } finally {
                zip.delete();
            }
            String doneMessage = message;
            String name = installed;
            ui.post(() -> {
                busy = false;
                jobUrl = null;
                status = doneMessage;
                if (name != null) host.installed(name);
                else host.failed(doneMessage);
                render();
            });
        }, "apricot-driver-download").start();
    }

    private void load(String repo) {
        new Thread(() -> {
            Cached cached = new Cached();
            try {
                cached.releases = DriverFetch.releases(repo);
            } catch (IOException | RuntimeException error) {
                cached.error = reason(error);
                cached.releases = new ArrayList<>();
            }
            ui.post(() -> {
                READ.put(repo, cached);
                if (repo.equals(sourceRepo)) render();
            });
        }, "apricot-driver-releases").start();
    }

    private View choice(String title, String line, boolean on, String name, boolean removable) {
        LinearLayout row = PocketUi.row(context);
        row.setPadding(PocketUi.dp(context, 10), PocketUi.dp(context, 7),
                PocketUi.dp(context, 10), PocketUi.dp(context, 7));
        row.setMinimumHeight(PocketUi.dp(context, 52));
        row.setFocusable(true);
        row.setClickable(true);
        row.setSelected(on);
        android.widget.RadioButton mark = new android.widget.RadioButton(context);
        mark.setChecked(on);
        mark.setClickable(false);
        mark.setFocusable(false);
        mark.setFocusableInTouchMode(false);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        mark.setMinWidth(0);
        mark.setMinHeight(0);
        mark.setPadding(0, 0, PocketUi.dp(context, 8), 0);
        mark.setButtonTintList(new android.content.res.ColorStateList(
                new int[][] {
                    new int[] { android.R.attr.state_checked },
                    new int[] { -android.R.attr.state_checked }
                },
                new int[] {
                    PocketUi.bananaColor(context),
                    PocketUi.mutedColor(context)
                }));
        row.addView(mark);
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView heading = PocketUi.label(context, title);
        heading.setMaxLines(2);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(heading);
        String detail = line == null ? "" : line;
        if (on) detail = detail.isEmpty() ? "In use" : "In use · " + detail;
        if (!detail.isEmpty()) {
            TextView sub = PocketUi.small(context, detail);
            sub.setMaxLines(2);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(sub, PocketUi.gapTop(context, PocketUi.SPACE_1));
        }
        row.addView(col, PocketUi.weight());
        row.setContentDescription(title + (detail.isEmpty() ? "" : ". " + detail));
        row.setOnClickListener(view -> {
            if (!busy) host.pick(name);
        });
        if (removable) {
            row.addView(PocketUi.button(context, "Remove", PocketUi.Kind.QUIET, view -> {
                if (!busy) host.remove(name);
            }));
        }
        return row;
    }

    private View sourceRow(String[] source) {
        String about = DriverCatalog.about(source[0]);
        return actionRow(source[1], about.isEmpty() ? "github.com/" + source[0]
                : about + " github.com/" + source[0], view -> {
                    sourceRepo = source[0];
                    sourceLabel = source[1];
                    shown = SHOWN;
                    status = null;
                    render();
                });
    }

    private View actionRow(String title, String line, View.OnClickListener click) {
        LinearLayout row = PocketUi.row(context);
        row.setPadding(PocketUi.dp(context, 10), PocketUi.dp(context, 7),
                PocketUi.dp(context, 10), PocketUi.dp(context, 7));
        row.setMinimumHeight(PocketUi.dp(context, 52));
        row.setFocusable(true);
        row.setClickable(true);
        row.setOnClickListener(click);
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(PocketUi.label(context, title));
        if (line != null && !line.isEmpty()) col.addView(PocketUi.small(context, line));
        row.addView(col, PocketUi.weight());
        ImageView chevron = new ImageView(context);
        android.graphics.drawable.Drawable drawable =
                PocketUi.icon(context, "ic_chevron", PocketUi.mutedColor(context));
        if (drawable != null) chevron.setImageDrawable(drawable);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(chevron, new LinearLayout.LayoutParams(
                PocketUi.dp(context, 20), PocketUi.dp(context, 20)));
        return row;
    }

    private ProgressBar waiting() {
        ProgressBar bar = new ProgressBar(context);
        bar.setIndeterminate(true);
        return bar;
    }

    private void paintProgress() {
        if (jobBar == null || jobText == null) return;
        jobBar.setIndeterminate(jobTotal <= 0);
        if (jobTotal > 0) {
            jobBar.setMax(1000);
            jobBar.setProgress((int) Math.min(1000, jobDone * 1000 / jobTotal));
        }
        jobText.setText(jobDone >= jobTotal && jobTotal > 0
                ? "Installing" : size(jobDone) + " of " + size(jobTotal));
    }

    void showStatus(String message, boolean failed) {
        status = message;
        render();
    }

    private static String reason(Throwable error) {
        String message = error.getMessage();
        if (message == null || message.isEmpty()) return error.getClass().getSimpleName();
        return message;
    }

    private static String size(long bytes) {
        if (bytes >= 1 << 20) return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
        if (bytes <= 0) return "0 KB";
        return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
    }

    private static String day(String date) {
        if (date == null || date.length() < 10) return "";
        return date.substring(0, 10);
    }

    private static String shortNotes(String notes) {
        String text = notes.replace('\r', ' ').trim();
        if (text.length() > 600) text = text.substring(0, 600) + "…";
        return text;
    }
}
