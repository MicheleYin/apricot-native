package io.github.pocketnative;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A responsive game overview and area hub; all routing and game policy remain host-owned. */
final class GamePage {
    static final String AREA_DISPLAY = "display";
    static final String AREA_PERFORMANCE = "performance";
    static final String AREA_PROFILE_OPTIONS = "profile-options";
    static final String AREA_CONTROLS = "controls";
    static final String AREA_SAVES = "saves";
    static final String AREA_FILES = "files";
    static final String AREA_HELP = "help";
    static final String AREA_ADVANCED = "advanced";

    interface Callbacks {
        void onPrimaryAction(String gameId);
        void onAreaSelected(String gameId, String areaId);
        void onRebuild(String gameId);
        void onGameSettings(String gameId);
        void onGameFolders(String gameId);
        void onManageSave(String gameId);
        void onMoveGame(String gameId);
        void onHelpAndReport(String gameId);
        void onPinShortcut(String gameId);
        void onClose();
    }

    static final class Model {
        final String id;
        final String title;
        final String fileSize;
        final String launchStatus;
        final String location;
        final String buildStatus;
        final String iconPath;
        final boolean ready;
        final boolean settingsEnabled;
        final boolean foldersEnabled;
        final boolean moveEnabled;

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, boolean ready, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled) {
            this(id, title, fileSize, launchStatus, location, buildStatus, ready, settingsEnabled,
                    foldersEnabled, moveEnabled, null);
        }

        Model(String id, String title, String fileSize, String launchStatus, String location,
                String buildStatus, boolean ready, boolean settingsEnabled, boolean foldersEnabled,
                boolean moveEnabled, String iconPath) {
            this.id = required(id);
            this.title = required(title);
            this.fileSize = or(fileSize, "Unknown");
            this.launchStatus = or(launchStatus, ready ? "Ready to play" : "Build needed");
            this.location = or(location, "Unknown");
            this.buildStatus = or(buildStatus, "Build version not recorded");
            this.ready = ready;
            this.settingsEnabled = settingsEnabled;
            this.foldersEnabled = foldersEnabled;
            this.moveEnabled = moveEnabled;
            this.iconPath = iconPath;
        }
    }

    private static final class Area {
        final String id;
        final String title;
        final String description;
        final boolean settings;
        final boolean needsFiles;

        Area(String id, String title, String description, boolean settings, boolean needsFiles) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.settings = settings;
            this.needsFiles = needsFiles;
        }
    }

    private static final Area[] AREAS = {
        new Area(AREA_DISPLAY, "Display", "Screen layout for this game.", true, false),
        new Area(AREA_PERFORMANCE, "Performance", "Frame-rate cap override for this game.", true, false),
        new Area(AREA_PROFILE_OPTIONS, "Profile / options", "This game's profile and overrides.", true, false),
        new Area(AREA_CONTROLS, "Controls", "Touch controls and game input options.", true, false),
        new Area(AREA_SAVES, "Saves", "Manage this game's saved data.", false, false),
        new Area(AREA_FILES, "Files", "Game, save, and build data folders.", false, true),
        new Area(AREA_HELP, "Help", "Game logs, diagnostics, and report.", false, false),
        new Area(AREA_ADVANCED, "Advanced", "Advanced per-game settings.", true, false)
    };

    private GamePage() {
    }

    static View create(Context context, Model model, Callbacks callbacks) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout page = PocketUi.page(context);
        page.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean wide = context.getResources().getConfiguration().screenWidthDp >= 600;
        page.addView(overview(context, model, callbacks, wide), cardParams(context));
        page.addView(PocketUi.heading(context, "Game areas"), sectionHeadingParams(context));
        page.addView(areaHub(context, model, callbacks, wide),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));

        page.addView(PocketUi.heading(context, "Game actions"), sectionHeadingParams(context));
        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        actions.addView(PocketUi.button(context, "Rebuild / retry", PocketUi.Kind.TONAL,
                view -> callbacks.onRebuild(model.id)), actionParams(context, wide));
        View move = PocketUi.button(context, "Move game to another volume", PocketUi.Kind.TONAL,
                view -> callbacks.onMoveGame(model.id));
        move.setEnabled(model.moveEnabled);
        actions.addView(move, actionParams(context, wide));
        page.addView(actions, PocketUi.fill());

        LinearLayout secondary = PocketUi.row(context);
        secondary.addView(PocketUi.button(context, "Pin shortcut", PocketUi.Kind.QUIET,
                view -> callbacks.onPinShortcut(model.id)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        closeParams.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        secondary.addView(PocketUi.button(context, "Close", PocketUi.Kind.QUIET,
                view -> callbacks.onClose()), closeParams);
        page.addView(secondary, buttonParams(context));
        scroll.addView(page);
        return scroll;
    }

    private static View overview(Context context, Model model, Callbacks callbacks, boolean wide) {
        LinearLayout overview = PocketUi.card(context);
        if (wide) {
            overview.setOrientation(LinearLayout.HORIZONTAL);
            overview.setGravity(Gravity.CENTER_VERTICAL);
        }
        View cover = cover(context, model, wide);
        if (wide) {
            LinearLayout.LayoutParams coverParams = new LinearLayout.LayoutParams(
                    PocketUi.dp(context, 148), PocketUi.dp(context, 148));
            coverParams.rightMargin = PocketUi.dp(context, PocketUi.SPACE_5);
            overview.addView(cover, coverParams);
        } else {
            LinearLayout coverRow = PocketUi.row(context);
            coverRow.setGravity(Gravity.CENTER);
            coverRow.addView(cover, new LinearLayout.LayoutParams(
                    PocketUi.dp(context, 120), PocketUi.dp(context, 120)));
            overview.addView(coverRow, PocketUi.fill());
        }

        LinearLayout details = new LinearLayout(context);
        details.setOrientation(LinearLayout.VERTICAL);
        details.addView(PocketUi.title(context, model.title));
        details.addView(PocketUi.small(context, "Title ID  ·  " + model.id));
        TextView readiness = PocketUi.chip(context, model.launchStatus);
        readiness.setGravity(Gravity.CENTER_VERTICAL);
        readiness.setMaxLines(2);
        LinearLayout.LayoutParams readinessParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        readinessParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        details.addView(readiness, readinessParams);
        addFact(context, details, "Build", model.buildStatus);
        addFact(context, details, "Storage", model.location);
        addFact(context, details, "Game file", model.fileSize);
        LinearLayout.LayoutParams detailsParams = wide
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1)
                : PocketUi.fill();
        if (!wide) detailsParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_3);
        overview.addView(details, detailsParams);

        View primary = PocketUi.button(context, model.ready ? "Play" : "Build",
                PocketUi.Kind.PRIMARY, view -> callbacks.onPrimaryAction(model.id));
        LinearLayout.LayoutParams primaryParams = PocketUi.fill();
        primaryParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_3);
        details.addView(primary, primaryParams);
        return overview;
    }

    private static View cover(Context context, Model model, boolean wide) {
        FrameLayout frame = new FrameLayout(context);
        Bitmap bitmap = model.iconPath == null ? null : BitmapFactory.decodeFile(model.iconPath);
        if (bitmap != null) {
            ImageView image = new ImageView(context);
            image.setImageBitmap(bitmap);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(PocketUi.round(context, PocketUi.surfaceColor(context), 16, 0, 0));
            image.setClipToOutline(true);
            frame.addView(image, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            TextView initial = PocketUi.title(context,
                    model.title.isEmpty() ? "?" : model.title.substring(0, 1).toUpperCase());
            initial.setTextSize(wide ? 54 : 44);
            initial.setGravity(Gravity.CENTER);
            initial.setBackground(PocketUi.round(context, PocketUi.tonalSurfaceColor(context),
                    16, PocketUi.outlineColor(context), 1));
            frame.addView(initial, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        frame.setContentDescription(model.title + " cover art");
        return frame;
    }

    private static View areaHub(Context context, Model model, Callbacks callbacks, boolean wide) {
        LinearLayout hub = new LinearLayout(context);
        hub.setOrientation(LinearLayout.VERTICAL);
        if (!wide) {
            for (Area area : AREAS) {
                hub.addView(areaCard(context, model, callbacks, area), areaParams(context, false));
            }
            return hub;
        }
        for (int i = 0; i < AREAS.length; i += 2) {
            LinearLayout row = PocketUi.row(context);
            row.setGravity(Gravity.TOP);
            row.addView(areaCard(context, model, callbacks, AREAS[i]), areaParams(context, true));
            row.addView(areaCard(context, model, callbacks, AREAS[i + 1]), areaParams(context, true));
            hub.addView(row, PocketUi.fill());
        }
        return hub;
    }

    private static View areaCard(Context context, Model model, Callbacks callbacks, Area area) {
        LinearLayout card = PocketUi.listCard(context);
        card.setFocusable(true);
        card.setClickable(true);
        card.setMinimumHeight(PocketUi.dp(context, 82));
        card.setBackground(PocketUi.ripple(context, areaBackground(context, false)));
        card.setEnabled(areaEnabled(model, area));
        card.setAlpha(card.isEnabled() ? 1f : 0.55f);
        card.addView(PocketUi.label(context, area.title));
        TextView description = PocketUi.small(context, area.description);
        description.setPadding(0, PocketUi.dp(context, 3), 0, 0);
        card.addView(description);
        card.setContentDescription(area.title + ". " + area.description
                + (card.isEnabled() ? "" : " Unavailable while the game is running."));
        card.setOnFocusChangeListener((view, focused) -> {
            if (focused) view.setBackground(PocketUi.ripple(context, areaBackground(context, true)));
            else view.setBackground(PocketUi.ripple(context, areaBackground(context, false)));
        });
        card.setOnKeyListener((view, keyCode, event) -> {
            if ((keyCode == KeyEvent.KEYCODE_BUTTON_A || keyCode == KeyEvent.KEYCODE_ENTER
                    || keyCode == KeyEvent.KEYCODE_DPAD_CENTER)
                    && event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                return view.performClick();
            }
            return false;
        });
        card.setOnClickListener(view -> {
            if (callbacks != null && areaEnabled(model, area)) {
                callbacks.onAreaSelected(model.id, area.id);
            }
        });
        return card;
    }

    private static StateListDrawable areaBackground(Context context, boolean focused) {
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[] {android.R.attr.state_focused},
                PocketUi.round(context, PocketUi.tonalSurfaceColor(context), 16,
                        PocketUi.focusColor(context), 2));
        background.addState(new int[0], PocketUi.round(context, PocketUi.surfaceColor(context),
                16, focused ? PocketUi.focusColor(context) : PocketUi.outlineColor(context),
                focused ? 2 : 1));
        return background;
    }

    private static boolean areaEnabled(Model model, Area area) {
        if (area.settings) return model.settingsEnabled;
        if (area.needsFiles) return model.foldersEnabled;
        if (AREA_SAVES.equals(area.id)) return model.settingsEnabled;
        return true;
    }

    private static void addFact(Context context, LinearLayout parent, String label, String value) {
        TextView fact = PocketUi.small(context, label + "  ·  " + value);
        fact.setMaxLines(2);
        parent.addView(fact, PocketUi.fill());
    }

    private static LinearLayout.LayoutParams areaParams(Context context, boolean wide) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                wide ? 0 : ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, wide ? 1 : 0);
        params.setMargins(0, 0, wide ? PocketUi.dp(context, PocketUi.SPACE_2) : 0,
                PocketUi.dp(context, PocketUi.SPACE_2));
        return params;
    }

    private static LinearLayout.LayoutParams cardParams(Context context) {
        LinearLayout.LayoutParams params = PocketUi.fill();
        params.topMargin = PocketUi.dp(context, PocketUi.SPACE_4);
        params.bottomMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        return params;
    }

    private static LinearLayout.LayoutParams sectionHeadingParams(Context context) {
        LinearLayout.LayoutParams params = PocketUi.fill();
        params.topMargin = PocketUi.dp(context, PocketUi.SPACE_5);
        params.bottomMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        return params;
    }

    private static LinearLayout.LayoutParams actionParams(Context context, boolean wide) {
        LinearLayout.LayoutParams params = wide
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1)
                : PocketUi.fill();
        params.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        if (wide) params.rightMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        return params;
    }

    private static LinearLayout.LayoutParams buttonParams(Context context) {
        LinearLayout.LayoutParams params = PocketUi.fill();
        params.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
        return params;
    }

    private static String required(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("game id and title are required");
        }
        return value;
    }

    private static String or(String value, String fallback) {
        return value == null || value.isEmpty() ? fallback : value;
    }
}
