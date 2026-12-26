package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.ref.WeakReference;

/**
 * Launcher companion on a device-owned second display (peanuts BottomScreen /
 * BottomPanel pattern): logo when idle, focused game card, settings explanation,
 * or build progress. Not the in-game 3DS bottom screen ({@link SecondScreen}).
 * Settings › Screen &amp; display › Bottom screen can leave the display to Android.
 */
final class LauncherSecondDisplay {
    /** SharedPreferences key (peanuts {@code bottom_screen}); default on. */
    static final String PREF_BOTTOM_SCREEN = "bottom_screen";
    enum Mode { LOGO, CARD, EXPLAIN, BUILD }

    interface Actions {
        void primary();
        void secondary();
        void screensOff();
        void openSettings();
    }

    static final class State {
        final Mode mode;
        final String title;
        final String subtitle;
        final String status;
        final String detail;
        final String body;
        final String value;
        final String deflt;
        final Bitmap icon;
        final boolean ready;
        final int progress;
        final boolean indeterminate;
        final String primaryLabel;
        final String primaryIcon;
        final String secondaryLabel;
        final String secondaryIcon;
        final boolean settingsHint;
        final boolean dimmed;
        final boolean gameControls;
        final long totalPlayTime;
        final long lastRun;
        final long lastPlayed;
        final String cardId;
        final int cardPosition;
        final int cardColumns;

        State(Mode mode, String title, String subtitle, String status, String detail,
                String body, String value, String deflt, Bitmap icon, boolean ready,
                int progress, boolean indeterminate, String primaryLabel, String primaryIcon,
                String secondaryLabel, String secondaryIcon, boolean settingsHint,
                boolean dimmed, boolean gameControls) {
            this(mode, title, subtitle, status, detail, body, value, deflt, icon, ready,
                    progress, indeterminate, primaryLabel, primaryIcon, secondaryLabel,
                    secondaryIcon, settingsHint, dimmed, gameControls, 0, 0, 0, "", -1, 1);
        }

        State(Mode mode, String title, String subtitle, String status, String detail,
                String body, String value, String deflt, Bitmap icon, boolean ready,
                int progress, boolean indeterminate, String primaryLabel, String primaryIcon,
                String secondaryLabel, String secondaryIcon, boolean settingsHint,
                boolean dimmed, boolean gameControls, long totalPlayTime, long lastRun,
                long lastPlayed) {
            this(mode, title, subtitle, status, detail, body, value, deflt, icon, ready,
                    progress, indeterminate, primaryLabel, primaryIcon, secondaryLabel,
                    secondaryIcon, settingsHint, dimmed, gameControls, totalPlayTime,
                    lastRun, lastPlayed, "", -1, 1);
        }

        State(Mode mode, String title, String subtitle, String status, String detail,
                String body, String value, String deflt, Bitmap icon, boolean ready,
                int progress, boolean indeterminate, String primaryLabel, String primaryIcon,
                String secondaryLabel, String secondaryIcon, boolean settingsHint,
                boolean dimmed, boolean gameControls, long totalPlayTime, long lastRun,
                long lastPlayed, String cardId, int cardPosition, int cardColumns) {
            this.mode = mode == null ? Mode.LOGO : mode;
            this.title = textOrEmpty(title);
            this.subtitle = textOrEmpty(subtitle);
            this.status = textOrEmpty(status);
            this.detail = textOrEmpty(detail);
            this.body = textOrEmpty(body);
            this.value = textOrEmpty(value);
            this.deflt = textOrEmpty(deflt);
            this.icon = icon;
            this.ready = ready;
            this.progress = progress;
            this.indeterminate = indeterminate;
            this.primaryLabel = primaryLabel;
            this.primaryIcon = primaryIcon;
            this.secondaryLabel = secondaryLabel;
            this.secondaryIcon = secondaryIcon;
            this.settingsHint = settingsHint;
            this.dimmed = dimmed;
            this.gameControls = gameControls;
            this.totalPlayTime = Math.max(0, totalPlayTime);
            this.lastRun = Math.max(0, lastRun);
            this.lastPlayed = Math.max(0, lastPlayed);
            this.cardId = textOrEmpty(cardId);
            this.cardPosition = Math.max(-1, cardPosition);
            this.cardColumns = Math.max(1, cardColumns);
        }

        static State logo(String version, boolean settingsHint, boolean dimmed) {
            return new State(Mode.LOGO, "Apricot Native", version, "", "", "", "", "",
                    null, false, -1, false, null, null, null, null, settingsHint, dimmed, false);
        }

        static State card(String title, String status, String detail, String body, Bitmap icon,
                boolean ready, String primaryLabel, String primaryIcon, String secondaryLabel,
                String secondaryIcon, boolean settingsHint, boolean dimmed) {
            return card(title, status, detail, body, icon, ready, primaryLabel, primaryIcon,
                    secondaryLabel, secondaryIcon, settingsHint, dimmed, false);
        }

        static State card(String title, String status, String detail, String body, Bitmap icon,
                boolean ready, String primaryLabel, String primaryIcon, String secondaryLabel,
                String secondaryIcon, boolean settingsHint, boolean dimmed, boolean gameControls) {
            return card(title, status, detail, body, icon, ready, primaryLabel, primaryIcon,
                    secondaryLabel, secondaryIcon, settingsHint, dimmed, gameControls, 0, 0, 0);
        }

        static State card(String title, String status, String detail, String body, Bitmap icon,
                boolean ready, String primaryLabel, String primaryIcon, String secondaryLabel,
                String secondaryIcon, boolean settingsHint, boolean dimmed, boolean gameControls,
                long totalPlayTime, long lastRun, long lastPlayed) {
            return card(title, status, detail, body, icon, ready, primaryLabel, primaryIcon,
                    secondaryLabel, secondaryIcon, settingsHint, dimmed, gameControls,
                    totalPlayTime, lastRun, lastPlayed, "", -1, 1);
        }

        static State card(String title, String status, String detail, String body, Bitmap icon,
                boolean ready, String primaryLabel, String primaryIcon, String secondaryLabel,
                String secondaryIcon, boolean settingsHint, boolean dimmed, boolean gameControls,
                long totalPlayTime, long lastRun, long lastPlayed, String cardId,
                int cardPosition, int cardColumns) {
            return new State(Mode.CARD, title, "", status, detail, body, "", "", icon, ready,
                    -1, false, primaryLabel, primaryIcon, secondaryLabel, secondaryIcon,
                    settingsHint, dimmed, gameControls, totalPlayTime, lastRun, lastPlayed,
                    cardId, cardPosition, cardColumns);
        }

        static State explain(String title, String place, String text, String value, String deflt,
                String primaryLabel, boolean dimmed) {
            return explain(title, place, text, value, deflt, primaryLabel, false, dimmed);
        }

        static State explain(String title, String place, String text, String value, String deflt,
                String primaryLabel, boolean gameControls, boolean dimmed) {
            return new State(Mode.EXPLAIN, title, place, "", "", text, value, deflt, null, false,
                    -1, false, primaryLabel, "ic_back", null, null, false, dimmed, gameControls);
        }

        static State section(String title, String place, String summary, String options,
                boolean dimmed) {
            return new State(Mode.EXPLAIN, title, place, "", options, summary, "", "", null,
                    false, -1, false, null, null, null, null, false, dimmed, false);
        }

        static State build(String title, String status, String body, Bitmap icon, int progress,
                boolean indeterminate, String primaryLabel, String primaryIcon,
                String secondaryLabel, boolean dimmed, String cardId, int cardPosition,
                int cardColumns) {
            return new State(Mode.BUILD, title, status, "", "", body, "", "", icon, false,
                    progress, indeterminate, primaryLabel, primaryIcon, secondaryLabel, null,
                    true, dimmed, false, 0, 0, 0, cardId, cardPosition, cardColumns);
        }
    }

    private final WeakReference<Activity> activityReference;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    /** OEM dual-screen devices can spam onDisplayChanged; coalesce before rebuild. */
    private static final long DISPLAY_CHANGE_DEBOUNCE_MS = 400;
    private final Runnable reconcileSoon = this::reconcile;
    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int displayId) {
            mainHandler.removeCallbacks(reconcileSoon);
            reconcile();
        }
        @Override public void onDisplayRemoved(int displayId) {
            mainHandler.removeCallbacks(reconcileSoon);
            reconcile();
        }
        @Override public void onDisplayChanged(int displayId) {
            mainHandler.removeCallbacks(reconcileSoon);
            mainHandler.postDelayed(reconcileSoon, DISPLAY_CHANGE_DEBOUNCE_MS);
        }
    };

    private Actions actions;
    private State state;
    private Activity activeActivity;
    private DisplayManager displayManager;
    private Panel panel;
    private int presentationDisplayId = Display.INVALID_DISPLAY;
    private boolean resumed;
    private boolean destroyed;

    LauncherSecondDisplay(Activity activity, Actions actions) {
        if (activity == null || actions == null) {
            throw new IllegalArgumentException("activity and actions are required");
        }
        activityReference = new WeakReference<>(activity);
        this.actions = actions;
    }

    void update(State state) {
        if (destroyed) {
            return;
        }
        this.state = state;
        if (resumed) {
            reconcile();
        }
    }

    void refreshPadGlyphs() {
        if (destroyed || panel == null || state == null) {
            return;
        }
        panel.refreshPadGlyphs();
    }

    /** Re-apply after Settings › Bottom screen changes (show or dismiss). */
    void settingChanged() {
        if (destroyed || !resumed) {
            return;
        }
        reconcile();
    }

    static boolean bottomScreenEnabled(Context context) {
        if (context == null) {
            return true;
        }
        SharedPreferences prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        return prefs.getBoolean(PREF_BOTTOM_SCREEN, true);
    }

    void resume() {
        if (destroyed || resumed) {
            return;
        }
        Activity activity = activityReference.get();
        if (activity == null) {
            return;
        }
        activeActivity = activity;
        displayManager = activity.getSystemService(DisplayManager.class);
        resumed = true;
        if (displayManager != null) {
            try {
                displayManager.registerDisplayListener(displayListener, mainHandler);
            } catch (RuntimeException ignored) {
                displayManager = null;
            }
        }
        reconcile();
    }

    void pause() {
        resumed = false;
        mainHandler.removeCallbacks(reconcileSoon);
        DisplayManager manager = displayManager;
        displayManager = null;
        if (manager != null) {
            try {
                manager.unregisterDisplayListener(displayListener);
            } catch (RuntimeException ignored) {
            }
        }
        // Peanuts BottomScreen.pause / leave: hide() only — "a new window flashes
        // black" if dismissed. Dialogs and focus blips stay on that path.
        hidePanel();
        activeActivity = null;
    }

    /**
     * Free Screen-2 for the game process's {@link SecondScreen} Presentation.
     * <p>
     * Peanuts keeps the launcher panel with {@code hide()} and only lets go after
     * {@code Companion.tell} (handOff → hide once the game companion covers the
     * display). Apricot has no that IPC: the 3DS bottom needs its own SurfaceView
     * → ANativeWindow, and a still-attached launcher Presentation makes
     * {@code SecondScreen.show} throw {@code InvalidDisplayException}. Dismiss
     * before {@code startActivity} is the Apricot-shaped equivalent of Peanuts
     * handing the display to the game.
     */
    void releaseForGame() {
        dismissPanel();
    }

    void destroy() {
        if (destroyed) {
            return;
        }
        pause();
        destroyed = true;
        activityReference.clear();
        actions = null;
        state = null;
        dismissPanel();
    }

    private void reconcile() {
        if (!resumed || destroyed || activeActivity == null || state == null || displayManager == null) {
            hidePanel();
            return;
        }

        Activity activity = activeActivity;
        // Screens Off owns both DEVICE panels; do not stack Presentations under it.
        if (ScreensOff.on()) {
            hidePanel();
            return;
        }
        // Peanuts BottomScreen.show: leave the second display to Android when off.
        if (!bottomScreenEnabled(activity)) {
            dismissPanel();
            return;
        }

        Display target = DisplayScreens.secondFor(activity);
        if (target == null || !target.isValid()
                || DisplayScreens.role(activity, target) != ScreenRole.DEVICE) {
            hidePanel();
            return;
        }

        try {
            if (panel == null || presentationDisplayId != target.getDisplayId() || !panel.fits()) {
                dismissPanel();
                show(activity, target);
            } else if (panel.isShowing()) {
                panel.bind(state);
            } else {
                panel.show();
                panel.bind(state);
            }
        } catch (WindowManager.InvalidDisplayException | IllegalArgumentException ignored) {
            dismissPanel();
        } catch (RuntimeException ignored) {
            dismissPanel();
        }
    }

    private void show(Activity activity, Display target) {
        Panel next = null;
        try {
            next = new Panel(activity, target, new Actions() {
                @Override public void primary() { invokePrimary(); }
                @Override public void secondary() { invokeSecondary(); }
                @Override public void screensOff() { invokeScreensOff(); }
                @Override public void openSettings() { invokeSettings(); }
            });
            next.setCancelable(false);
            next.show();
            next.bind(state);
            panel = next;
            presentationDisplayId = target.getDisplayId();
        } catch (WindowManager.InvalidDisplayException | IllegalArgumentException ignored) {
            if (next != null) {
                dismiss(next);
            }
        } catch (RuntimeException ignored) {
            if (next != null) {
                dismiss(next);
            }
        }
    }

    /** Hide without destroying: avoids a black flash when a game takes the display. */
    private void hidePanel() {
        if (panel != null && panel.isShowing()) {
            try {
                panel.hide();
            } catch (RuntimeException ignored) {
            }
        }
    }

    /** Yield Screen-2 before {@link ScreensOff} covers it (prefer hide over dismiss). */
    void suspendForScreensOff() {
        hidePanel();
    }

    private void dismissPanel() {
        Panel old = panel;
        panel = null;
        presentationDisplayId = Display.INVALID_DISPLAY;
        if (old != null) {
            dismiss(old);
        }
    }

    private static void dismiss(Presentation old) {
        try {
            old.dismiss();
        } catch (RuntimeException ignored) {
        }
    }

    private void invokePrimary() {
        Actions current = actions;
        if (resumed && !destroyed && current != null) {
            current.primary();
        }
    }

    private void invokeSecondary() {
        Actions current = actions;
        if (resumed && !destroyed && current != null) {
            current.secondary();
        }
    }

    private void invokeScreensOff() {
        Actions current = actions;
        if (resumed && !destroyed && current != null) {
            current.screensOff();
        }
    }

    private void invokeSettings() {
        Actions current = actions;
        if (resumed && !destroyed && current != null) {
            current.openSettings();
        }
    }

    private static String textOrEmpty(String value) {
        return value == null ? "" : value;
    }

    /** Presentation built once; pages switch and bind in place like peanuts BottomPanel. */
    private static final class Panel extends Presentation {
        private static final float DIM = 0.5f;

        private final Actions actions;
        private final int madeW;
        private final int madeH;
        private final int madeDpi;
        private final boolean wide;
        private final int coverDp;

        private FrameLayout root;
        private FrameLayout stage;
        private View scrim;
        private View hint;
        private Button settingsButton;
        private View[] pages;
        private Mode page = null;
        private State currentState;
        private boolean slidingCard;
        private State pendingCardState;
        private String shownCardId;
        private int shownCardPosition = -1;
        private boolean slidingBuild;
        private State pendingBuildState;
        private String shownBuildId;
        private int shownBuildPosition = -1;
        private boolean transitioningExplain;
        private int explainTransitionGeneration;

        private TextView logoTitle;
        private TextView logoVersion;

        private LinearLayout cardBox;
        private TextView cardTile;
        private TextView cardName;
        private TextView cardStatus;
        private TextView cardDetail;
        private TextView cardBody;
        private LinearLayout cardStats;
        private final TextView[] cardStatValues = new TextView[3];
        private PocketUi.Action cardPrimary;
        private PocketUi.Action cardSecond;

        private TextView exTitle;
        private TextView exPlace;
        private TextView exText;
        private LinearLayout exCard;
        private LinearLayout exSectionOptionsBox;
        private TextView exSectionOptions;
        private LinearLayout exNowBox;
        private TextView exNow;
        private TextView exDefault;
        private LinearLayout exControls;
        private PocketUi.Action exPrimary;

        private TextView buildTile;
        private TextView buildName;
        private TextView buildStatus;
        private TextView buildBody;
        private ProgressBar buildBar;
        private TextView buildPct;
        private PocketUi.Action buildPrimary;
        private PocketUi.Action buildSecond;
        private PocketUi.Action buildOff;

        @SuppressWarnings("deprecation")
        Panel(Activity owner, Display display, Actions actions) {
            super(owner, display, R.style.Theme_Pocket);
            setOwnerActivity(owner);
            this.actions = actions;
            DisplayMetrics metrics = new DisplayMetrics();
            display.getRealMetrics(metrics);
            madeW = metrics.widthPixels;
            madeH = metrics.heightPixels;
            madeDpi = metrics.densityDpi;
            Configuration configuration = getContext().getResources().getConfiguration();
            int w = configuration.screenWidthDp;
            int h = configuration.screenHeightDp;
            wide = w >= 600 && w >= h * 1.25f;
            coverDp = wide
                    ? clamp(Math.round(h * 0.42f), 120, 280)
                    : clamp(Math.round(h * 0.25f), 72, 120);
        }

        @Override
        protected void onCreate(android.os.Bundle saved) {
            super.onCreate(saved);
            Themes.apply(getContext());
            Window window = getWindow();
            if (window != null) {
                // Focusable so this display's bars can hide. Android ignores a
                // hide request from a FLAG_NOT_FOCUSABLE window. Keys go to the
                // launcher, so the pad stays with the library.
                window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
                window.setDecorFitsSystemWindows(false);
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT);
                window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(
                        PocketUi.background(getContext())));
            }
            Context context = getContext();
            root = new FrameLayout(context);
            root.setBackgroundColor(PocketUi.background(context));
            BananaBackgroundView wallpaper = new BananaBackgroundView(context);
            wallpaper.setRunning(true);
            root.addView(wallpaper, fill());
            stage = new FrameLayout(context);
            root.addView(stage, fill());
            scrim = new View(context);
            scrim.setBackgroundColor(0xFF000000);
            scrim.setClickable(true);
            scrim.setAlpha(0f);
            scrim.setVisibility(View.GONE);
            root.addView(scrim, fill());
            setContentView(root);
            SystemBars.watch(window);
            build();
            Display ownerDisplay = null;
            try {
                if (getOwnerActivity() != null) {
                    ownerDisplay = getOwnerActivity().getDisplay();
                }
            } catch (RuntimeException ignored) {
            }
            Display self = getDisplay();
            if (ownerDisplay != null && self != null) {
                BackgroundFlow.field(ownerDisplay, self);
            }
        }

        @Override
        protected void onStart() {
            super.onStart();
            SystemBars.watch(getWindow());
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            Activity owner = getOwnerActivity();
            if (owner != null && !owner.isFinishing()) return owner.dispatchKeyEvent(event);
            return super.dispatchKeyEvent(event);
        }

        @Override
        public boolean dispatchGenericMotionEvent(MotionEvent event) {
            Activity owner = getOwnerActivity();
            if (owner != null && !owner.isFinishing()) {
                return owner.dispatchGenericMotionEvent(event);
            }
            return super.dispatchGenericMotionEvent(event);
        }

        @Override
        public void dismiss() {
            BackgroundFlow.clear();
            super.dismiss();
        }

        @SuppressWarnings("deprecation")
        boolean fits() {
            Display display = getDisplay();
            if (display == null || !display.isValid()) {
                return false;
            }
            DisplayMetrics metrics = new DisplayMetrics();
            display.getRealMetrics(metrics);
            // Exact equality was recreating the Presentation on Thor metric jitter
            // (themed wallpaper + onDisplayChanged), which fed Launcher config churn.
            return Math.abs(metrics.widthPixels - madeW) <= 2
                    && Math.abs(metrics.heightPixels - madeH) <= 2
                    && Math.abs(metrics.densityDpi - madeDpi) <= 1;
        }

        void bind(State state) {
            if (state == null || stage == null) {
                return;
            }
            State previousState = currentState;
            currentState = state;
            dim(state.dimmed);
            Window window = getWindow();
            if (window != null) {
                // Match the launcher: keep the bottom panel awake while a build runs.
                if (state.mode == Mode.BUILD) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
            }
            setHint(state.settingsHint
                    && (state.mode == Mode.LOGO || state.mode == Mode.CARD
                    || state.mode == Mode.BUILD));
            switch (state.mode) {
                case CARD:
                    if (slidingCard) {
                        pendingCardState = state;
                    } else if (page == Mode.CARD && previousState != null
                            && !cardKey(previousState).equals(cardKey(state))
                            && Motion.on() && stage.isShown()) {
                        slideCard(state);
                    } else {
                        bindCard(state);
                    }
                    switchTo(Mode.CARD);
                    break;
                case EXPLAIN:
                    if (transitioningExplain) {
                        // The running crossfade binds the latest state at its end.
                    } else if (page == Mode.EXPLAIN && previousState != null
                            && (!previousState.title.equals(state.title)
                            || !previousState.subtitle.equals(state.subtitle))
                            && Motion.on() && stage.isShown()) {
                        transitionExplain();
                    } else {
                        bindExplain(state);
                    }
                    switchTo(Mode.EXPLAIN);
                    break;
                case BUILD:
                    if (slidingBuild) {
                        pendingBuildState = state;
                    } else if (page == Mode.BUILD && previousState != null
                            && !cardKey(previousState).equals(cardKey(state))
                            && Motion.on() && stage.isShown()) {
                        slideBuild(state);
                    } else {
                        bindBuild(state);
                    }
                    switchTo(Mode.BUILD);
                    break;
                case LOGO:
                default:
                    bindLogo(state);
                    switchTo(Mode.LOGO);
                    break;
            }
            applyPadGlyphs();
        }

        private void transitionExplain() {
            if (transitioningExplain) return;
            transitioningExplain = true;
            int generation = ++explainTransitionGeneration;
            exCard.animate().cancel();
            exCard.animate().alpha(0f).setDuration(Motion.SNAP).withEndAction(() -> {
                if (generation != explainTransitionGeneration) return;
                if (page != Mode.EXPLAIN || currentState == null
                        || currentState.mode != Mode.EXPLAIN) {
                    transitioningExplain = false;
                    exCard.setAlpha(1f);
                    return;
                }
                bindExplain(currentState);
                exCard.setAlpha(0f);
                exCard.animate().alpha(1f).setDuration(Motion.FOCUS)
                        .setInterpolator(Motion.OUT).withEndAction(() -> {
                            if (generation != explainTransitionGeneration) return;
                            if (page == Mode.EXPLAIN && currentState != null
                                    && currentState.mode == Mode.EXPLAIN) {
                                bindExplain(currentState);
                            }
                            transitioningExplain = false;
                            exCard.setAlpha(1f);
                        }).start();
            }).start();
        }

        private void slideCard(State target) {
            if (slidingCard) {
                pendingCardState = target;
                return;
            }
            slidingCard = true;
            pendingCardState = target;
            float[] offset = positionOffset(shownCardPosition, target.cardPosition,
                    target.cardColumns);
            float offsetX = offset[0];
            float offsetY = offset[1];
            cardBox.animate().cancel();
            cardBox.animate().alpha(0f).translationX(-offsetX).translationY(-offsetY)
                    .setDuration(Motion.SNAP).setInterpolator(Motion.IN).withLayer()
                    .withEndAction(() -> {
                        State next = pendingCardState;
                        pendingCardState = null;
                        if (next == null || page != Mode.CARD || currentState == null
                                || currentState.mode != Mode.CARD) {
                            finishCardSlide();
                            return;
                        }
                        bindCard(next);
                        cardBox.setTranslationX(offsetX);
                        cardBox.setTranslationY(offsetY);
                        cardBox.animate().alpha(1f).translationX(0f).translationY(0f)
                                .setDuration(Motion.ENTER).setInterpolator(Motion.OUT).withLayer()
                                .withEndAction(this::finishCardSlide).start();
                    }).start();
        }

        private void slideBuild(State target) {
            if (slidingBuild) {
                pendingBuildState = target;
                return;
            }
            slidingBuild = true;
            pendingBuildState = target;
            float[] offset = positionOffset(shownBuildPosition, target.cardPosition,
                    target.cardColumns);
            View buildPage = pages[indexOf(Mode.BUILD)];
            buildPage.animate().cancel();
            buildPage.animate().alpha(0f).translationX(-offset[0]).translationY(-offset[1])
                    .setDuration(Motion.SNAP).setInterpolator(Motion.IN).withLayer()
                    .withEndAction(() -> {
                        State next = pendingBuildState;
                        pendingBuildState = null;
                        if (next == null || page != Mode.BUILD || currentState == null
                                || currentState.mode != Mode.BUILD) {
                            finishBuildSlide();
                            return;
                        }
                        bindBuild(next);
                        buildPage.setAlpha(0f);
                        buildPage.setTranslationX(offset[0]);
                        buildPage.setTranslationY(offset[1]);
                        buildPage.animate().alpha(1f).translationX(0f).translationY(0f)
                                .setDuration(Motion.ENTER).setInterpolator(Motion.OUT)
                                .withLayer().withEndAction(this::finishBuildSlide).start();
                    }).start();
        }

        private void finishBuildSlide() {
            slidingBuild = false;
            View buildPage = pages[indexOf(Mode.BUILD)];
            buildPage.setAlpha(1f);
            buildPage.setTranslationX(0f);
            buildPage.setTranslationY(0f);
            State next = pendingBuildState;
            pendingBuildState = null;
            if (next == null || page != Mode.BUILD) return;
            if (cardKey(next).equals(shownBuildId)) {
                bindBuild(next);
            } else {
                slideBuild(next);
            }
        }

        private float[] positionOffset(int fromPosition, int toPosition, int columns) {
            int dx = 0;
            int dy = 1;
            if (fromPosition >= 0 && toPosition >= 0 && fromPosition != toPosition) {
                int safeColumns = Math.max(1, columns);
                if (fromPosition / safeColumns != toPosition / safeColumns) {
                    dy = toPosition > fromPosition ? 1 : -1;
                } else {
                    dy = 0;
                    dx = toPosition > fromPosition ? 1 : -1;
                }
            }
            float distance = PocketUi.dp(getContext(), 18);
            return new float[] {dx * distance, dy * distance};
        }

        private void finishCardSlide() {
            slidingCard = false;
            cardBox.setAlpha(1f);
            cardBox.setTranslationX(0f);
            cardBox.setTranslationY(0f);
            State next = pendingCardState;
            pendingCardState = null;
            if (next == null || page != Mode.CARD) return;
            if (cardKey(next).equals(shownCardId)) {
                bindCard(next);
            } else {
                slideCard(next);
            }
        }

        private static String cardKey(State state) {
            return state.cardId.isEmpty() ? state.title : state.cardId;
        }

        private void build() {
            Context context = getContext();
            stage.removeAllViews();
            pages = new View[] {
                    page(logoPage()),
                    page(cardPage()),
                    page(explainPage()),
                    page(buildPage())
            };
            for (View view : pages) {
                view.setVisibility(View.GONE);
                stage.addView(view);
            }
            if (hint != null) {
                root.removeView(hint);
            }
            hint = settingsBar(context);
            hint.setVisibility(View.GONE);
            root.addView(hint, root.indexOfChild(stage) + 1,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        }

        private View page(View column) {
            Context context = getContext();
            ScrollView scroll = new ScrollView(context);
            scroll.setFillViewport(true);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            FrameLayout frame = new FrameLayout(context);
            int side = PocketUi.dp(context,
                    context.getResources().getConfiguration().screenWidthDp < 360
                            ? PocketUi.SPACE_4 : PocketUi.SPACE_5);
            frame.setPadding(side, PocketUi.dp(context, PocketUi.PAGE_TOP),
                    side, PocketUi.dp(context, PocketUi.PAGE_BOTTOM) + PocketUi.dp(context, 56));
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER);
            LinearLayout capped = new LinearLayout(context);
            capped.setOrientation(LinearLayout.VERTICAL);
            capped.setGravity(Gravity.CENTER_HORIZONTAL);
            int max = PocketUi.dp(context, wide ? 880 : 560);
            capped.setLayoutParams(new FrameLayout.LayoutParams(max,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            capped.addView(column, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            frame.addView(capped, params);
            scroll.addView(frame, fill());
            return scroll;
        }

        private View settingsBar(Context context) {
            FrameLayout bar = new FrameLayout(context);
            int pad = PocketUi.dp(context, wide ? 24 : 16);
            bar.setPadding(pad, 0, pad, PocketUi.dp(context, 12));
            settingsButton = PocketUi.button(context, "Settings", PocketUi.Kind.QUIET,
                    view -> actions.openSettings());
            settingsButton.setCompoundDrawablePadding(PocketUi.dp(context, 10));
            setSettingsGlyph(false);
            LinearLayout row = PocketUi.row(context);
            row.addView(settingsButton, PocketUi.wrap());
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER_HORIZONTAL);
            LinearLayout capped = new LinearLayout(context);
            capped.setOrientation(LinearLayout.VERTICAL);
            capped.addView(row);
            bar.addView(capped, params);
            return bar;
        }

        private View logoPage() {
            Context context = getContext();
            LinearLayout column = column(context);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView badge = new ImageView(context);
            badge.setImageResource(android.R.drawable.sym_def_app_icon);
            try {
                badge.setImageResource(context.getApplicationInfo().icon);
            } catch (RuntimeException ignored) {
            }
            int size = PocketUi.dp(context, wide ? 128 : 96);
            badge.setScaleType(ImageView.ScaleType.FIT_CENTER);
            column.addView(badge, new LinearLayout.LayoutParams(size, size));
            logoTitle = PocketUi.title(context, "Apricot Native");
            logoTitle.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams titleParams = PocketUi.wrap();
            titleParams.topMargin = PocketUi.dp(context, 16);
            column.addView(logoTitle, titleParams);
            logoVersion = PocketUi.small(context, "");
            logoVersion.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams versionParams = PocketUi.wrap();
            versionParams.topMargin = PocketUi.dp(context, 4);
            column.addView(logoVersion, versionParams);
            return column;
        }

        private LinearLayout stats(Context context) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            String[] labels = {"TOTAL", "LAST RUN", "LAST PLAYED"};
            for (int i = 0; i < labels.length; i++) {
                LinearLayout tile = new LinearLayout(context);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER);
                int horizontal = PocketUi.dp(context, 5);
                tile.setPadding(horizontal, PocketUi.dp(context, 8), horizontal,
                        PocketUi.dp(context, 7));
                tile.setBackground(PocketUi.round(context, PocketUi.background(context),
                        PocketUi.dp(context, 10), 0, 0));
                TextView value = PocketUi.text(context, "", 16,
                        i == 0 ? PocketUi.accentColor(context) : PocketUi.textColor(context),
                        700);
                value.setTypeface(android.graphics.Typeface.create(
                        android.graphics.Typeface.MONOSPACE,
                        android.graphics.Typeface.BOLD));
                value.setSingleLine(true);
                value.setGravity(Gravity.CENTER);
                cardStatValues[i] = value;
                tile.addView(value);
                TextView label = PocketUi.text(context, labels[i], 9,
                        PocketUi.mutedColor(context), 600);
                label.setLetterSpacing(0.06f);
                label.setSingleLine(true);
                label.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams labelParams = PocketUi.wrap();
                labelParams.topMargin = PocketUi.dp(context, 2);
                tile.addView(label, labelParams);
                LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                if (i > 0) tileParams.leftMargin = PocketUi.dp(context, 6);
                row.addView(tile, tileParams);
            }
            return row;
        }

        private static String playedShort(long at) {
            java.util.Calendar now = java.util.Calendar.getInstance();
            java.util.Calendar then = java.util.Calendar.getInstance();
            then.setTimeInMillis(at);
            now.set(java.util.Calendar.HOUR_OF_DAY, 12);
            now.set(java.util.Calendar.MINUTE, 0);
            now.set(java.util.Calendar.SECOND, 0);
            now.set(java.util.Calendar.MILLISECOND, 0);
            then.set(java.util.Calendar.HOUR_OF_DAY, 12);
            then.set(java.util.Calendar.MINUTE, 0);
            then.set(java.util.Calendar.SECOND, 0);
            then.set(java.util.Calendar.MILLISECOND, 0);
            int days = (int) Math.round((now.getTimeInMillis() - then.getTimeInMillis())
                    / 86_400_000d);
            if (days <= 0) return "TODAY";
            if (days == 1) return "YESTERDAY";
            if (days < 7) return days + "D AGO";
            return new java.text.SimpleDateFormat("MMM d", java.util.Locale.US)
                    .format(new java.util.Date(at)).toUpperCase(java.util.Locale.US);
        }

        private View cardPage() {
            Context context = getContext();
            LinearLayout column = column(context);
            cardBox = PocketUi.card(context);
            LinearLayout top = PocketUi.row(context);
            top.setGravity(wide ? Gravity.CENTER_VERTICAL : Gravity.TOP);
            cardTile = PocketUi.tile(context, "?", coverDp);
            top.addView(cardTile);
            LinearLayout info = column(context);
            info.setPadding(PocketUi.dp(context, 16), 0, 0, 0);
            cardName = PocketUi.text(context, "", wide ? 26 : 22, PocketUi.textColor(context), 800);
            cardName.setMaxLines(wide ? 3 : 2);
            cardName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            info.addView(cardName);
            cardStatus = PocketUi.status(context, "", true);
            LinearLayout.LayoutParams statusParams = PocketUi.fill();
            statusParams.topMargin = PocketUi.dp(context, 8);
            info.addView(cardStatus, statusParams);
            cardDetail = PocketUi.small(context, "");
            LinearLayout.LayoutParams detailParams = PocketUi.fill();
            detailParams.topMargin = PocketUi.dp(context, 8);
            info.addView(cardDetail, detailParams);
            cardBody = PocketUi.small(context, "");
            LinearLayout.LayoutParams bodyParams = PocketUi.fill();
            bodyParams.topMargin = PocketUi.dp(context, 4);
            info.addView(cardBody, bodyParams);
            cardStats = stats(context);
            LinearLayout.LayoutParams statsParams = PocketUi.fill();
            statsParams.topMargin = PocketUi.dp(context, 12);
            info.addView(cardStats, statsParams);
            top.addView(info, PocketUi.weight());
            cardBox.addView(top);
            cardPrimary = PocketUi.action(context, "ic_play", "Play", PocketUi.Kind.PRIMARY,
                    view -> actions.primary());
            cardSecond = PocketUi.action(context, null, "Details", PocketUi.Kind.TONAL,
                    view -> actions.secondary());
            if (wide) {
                LinearLayout.LayoutParams pairParams = PocketUi.fill();
                pairParams.topMargin = PocketUi.dp(context, 16);
                info.addView(PocketUi.pair(context, cardPrimary, cardSecond), pairParams);
            } else {
                LinearLayout.LayoutParams primaryParams = PocketUi.fill();
                primaryParams.topMargin = PocketUi.dp(context, 16);
                cardBox.addView(cardPrimary, primaryParams);
                LinearLayout.LayoutParams secondParams = PocketUi.fill();
                secondParams.topMargin = PocketUi.dp(context, 10);
                cardBox.addView(cardSecond, secondParams);
            }
            column.addView(cardBox);
            return column;
        }

        private View explainPage() {
            Context context = getContext();
            LinearLayout column = column(context);
            exCard = PocketUi.card(context);
            int pad = PocketUi.dp(context, 16);
            exCard.setPadding(pad, pad, pad, pad);
            exTitle = PocketUi.text(context, "", wide ? 24 : 22,
                    PocketUi.textColor(context), 800);
            exTitle.setMaxLines(2);
            exTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            exCard.addView(exTitle);
            exPlace = PocketUi.text(context, "", wide ? 16 : 15,
                    PocketUi.accentColor(context), 600);
            LinearLayout.LayoutParams placeParams = PocketUi.fill();
            placeParams.topMargin = PocketUi.dp(context, 4);
            exCard.addView(exPlace, placeParams);
            exText = PocketUi.text(context, "", wide ? 18 : 17,
                    PocketUi.textColor(context), 400);
            exText.setLineSpacing(PocketUi.dp(context, 1), 1.3f);
            LinearLayout.LayoutParams textParams = PocketUi.fill();
            textParams.topMargin = PocketUi.dp(context, 12);
            exCard.addView(exText, textParams);
            exSectionOptionsBox = PocketUi.inner(context);
            exSectionOptionsBox.addView(PocketUi.section(context, "In this section"));
            exSectionOptions = PocketUi.text(context, "", wide ? 17 : 16,
                    PocketUi.textColor(context), 600);
            exSectionOptions.setLineSpacing(PocketUi.dp(context, 1), 1.3f);
            LinearLayout.LayoutParams optionsTextParams = PocketUi.fill();
            optionsTextParams.topMargin = PocketUi.dp(context, 6);
            exSectionOptionsBox.addView(exSectionOptions, optionsTextParams);
            LinearLayout.LayoutParams optionsBoxParams = PocketUi.fill();
            optionsBoxParams.topMargin = PocketUi.dp(context, 12);
            exCard.addView(exSectionOptionsBox, optionsBoxParams);
            exNowBox = PocketUi.inner(context);
            int innerPad = PocketUi.dp(context, 12);
            exNowBox.setPadding(innerPad, PocketUi.dp(context, 10), innerPad,
                    PocketUi.dp(context, 10));
            TextView nowLabel = PocketUi.text(context, "Now", 13,
                    PocketUi.mutedColor(context), 700);
            exNowBox.addView(nowLabel);
            exNow = PocketUi.text(context, "", wide ? 18 : 17,
                    PocketUi.textColor(context), 700);
            exNow.setMaxLines(4);
            exNow.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nowParams = PocketUi.fill();
            nowParams.topMargin = PocketUi.dp(context, 2);
            exNowBox.addView(exNow, nowParams);
            LinearLayout.LayoutParams nowBoxParams = PocketUi.fill();
            nowBoxParams.topMargin = PocketUi.dp(context, 12);
            exCard.addView(exNowBox, nowBoxParams);
            exDefault = PocketUi.chip(context, "");
            LinearLayout.LayoutParams chipParams = PocketUi.wrap();
            chipParams.topMargin = PocketUi.dp(context, 12);
            exCard.addView(exDefault, chipParams);
            exControls = new LinearLayout(context);
            exControls.setOrientation(LinearLayout.VERTICAL);
            LinearLayout firstControlRow = PocketUi.row(context);
            LinearLayout secondControlRow = PocketUi.row(context);
            firstControlRow.addView(PocketUi.keyHint(context, "A", "Change", null, false),
                    PocketUi.wrap());
            firstControlRow.addView(PocketUi.keyHint(context, "Y", "Play", null, false),
                    PocketUi.wrap());
            firstControlRow.addView(PocketUi.keyHint(context, "B", "Back", null, false),
                    PocketUi.wrap());
            secondControlRow.addView(PocketUi.keyHint(context, "L", "Previous area", null, false),
                    PocketUi.wrap());
            secondControlRow.addView(PocketUi.keyHint(context, "R", "Next area", null, false),
                    PocketUi.wrap());
            exControls.addView(firstControlRow);
            exControls.addView(secondControlRow);
            LinearLayout.LayoutParams controlParams = PocketUi.fill();
            controlParams.topMargin = PocketUi.dp(context, 12);
            exCard.addView(exControls, controlParams);
            exPrimary = PocketUi.action(context, "ic_back", "Back to library", PocketUi.Kind.TONAL,
                    view -> actions.primary());
            LinearLayout.LayoutParams actionParams = PocketUi.fill();
            actionParams.topMargin = PocketUi.dp(context, 16);
            exCard.addView(exPrimary, actionParams);
            column.addView(exCard);
            return column;
        }

        private View buildPage() {
            Context context = getContext();
            LinearLayout column = column(context);
            LinearLayout card = PocketUi.card(context);
            LinearLayout top = PocketUi.row(context);
            buildTile = PocketUi.tile(context, "?", 52);
            top.addView(buildTile);
            LinearLayout info = column(context);
            info.setPadding(PocketUi.dp(context, 14), 0, 0, 0);
            buildName = PocketUi.text(context, "", 17, PocketUi.textColor(context), 700);
            buildName.setMaxLines(2);
            buildName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            info.addView(buildName);
            buildStatus = PocketUi.text(context, "", 13, PocketUi.accentColor(context), 600);
            LinearLayout.LayoutParams statusParams = PocketUi.fill();
            statusParams.topMargin = PocketUi.dp(context, 2);
            info.addView(buildStatus, statusParams);
            top.addView(info, PocketUi.weight());
            card.addView(top);
            buildBody = PocketUi.body(context, "");
            LinearLayout.LayoutParams bodyParams = PocketUi.fill();
            bodyParams.topMargin = PocketUi.dp(context, 12);
            card.addView(buildBody, bodyParams);
            buildBar = PocketUi.progress(context);
            buildBar.setMax(100);
            LinearLayout.LayoutParams barParams = PocketUi.fill();
            barParams.topMargin = PocketUi.dp(context, 10);
            card.addView(buildBar, barParams);
            buildPct = PocketUi.small(context, "");
            LinearLayout.LayoutParams pctParams = PocketUi.fill();
            pctParams.topMargin = PocketUi.dp(context, 6);
            card.addView(buildPct, pctParams);
            buildPrimary = PocketUi.action(context, "ic_build", "Start", PocketUi.Kind.PRIMARY,
                    view -> actions.primary());
            buildSecond = PocketUi.action(context, "ic_back", "Back", PocketUi.Kind.TONAL,
                    view -> actions.secondary());
            LinearLayout.LayoutParams pairParams = PocketUi.fill();
            pairParams.topMargin = PocketUi.dp(context, 14);
            card.addView(PocketUi.pair(context, buildPrimary, buildSecond), pairParams);
            buildOff = PocketUi.action(context, null,
                    SecondDisplayChrome.buildTouchActionLabel(), PocketUi.Kind.QUIET,
                    view -> actions.screensOff());
            LinearLayout.LayoutParams offParams = PocketUi.fill();
            offParams.topMargin = PocketUi.dp(context, 10);
            card.addView(buildOff, offParams);
            column.addView(card);
            return column;
        }

        private void bindLogo(State state) {
            logoTitle.setText(state.title.isEmpty() ? "Apricot Native" : state.title);
            logoVersion.setText(state.subtitle);
            logoVersion.setVisibility(state.subtitle.isEmpty() ? View.GONE : View.VISIBLE);
        }

        private void bindCard(State state) {
            cardName.setText(state.title);
            PocketUi.tileIcon(cardTile, state.icon);
            if (state.icon == null) {
                cardTile.setText(letter(state.title));
            }
            if (state.status.isEmpty()) {
                cardStatus.setVisibility(View.GONE);
            } else {
                cardStatus.setVisibility(View.VISIBLE);
                PocketUi.status(cardStatus, state.status,
                        state.ready ? PocketUi.leafColor(cardStatus.getContext())
                                : PocketUi.accentColor(cardStatus.getContext()));
            }
            setLine(cardDetail, state.detail);
            setLine(cardBody, state.body);
            boolean showStats = state.ready && state.lastPlayed > 0;
            cardStats.setVisibility(showStats ? View.VISIBLE : View.GONE);
            if (showStats) {
                cardStatValues[0].setText(PlayLedger.compact(state.totalPlayTime));
                cardStatValues[1].setText(state.lastRun > 0
                        ? PlayLedger.compact(state.lastRun) : "—");
                cardStatValues[2].setText(playedShort(state.lastPlayed));
            }
            boolean hasPrimary = state.primaryLabel != null;
            boolean hasSecond = state.secondaryLabel != null;
            cardPrimary.setVisibility(hasPrimary ? View.VISIBLE : View.GONE);
            if (hasPrimary) {
                cardPrimary.setText(state.primaryLabel);
                cardPrimary.setIcon(state.primaryIcon);
            }
            cardSecond.setVisibility(hasSecond ? View.VISIBLE : View.GONE);
            if (hasSecond) {
                cardSecond.setText(state.secondaryLabel);
                cardSecond.setIcon(state.secondaryIcon);
            }
            shownCardId = cardKey(state);
            shownCardPosition = state.cardPosition;
            applyPadGlyphs();
        }

        private void bindExplain(State state) {
            exTitle.setText(state.title);
            exPlace.setText(state.subtitle);
            exPlace.setVisibility(state.subtitle.isEmpty() ? View.GONE : View.VISIBLE);
            exText.setText(state.body);
            exText.setVisibility(state.body.isEmpty() ? View.GONE : View.VISIBLE);
            exSectionOptionsBox.setVisibility(
                    state.detail.isEmpty() ? View.GONE : View.VISIBLE);
            exSectionOptions.setText(state.detail);
            boolean hasValue = !state.value.isEmpty();
            exNowBox.setVisibility(hasValue ? View.VISIBLE : View.GONE);
            if (hasValue) {
                exNow.setText(state.value);
            }
            boolean hasDefault = !state.deflt.isEmpty();
            exDefault.setVisibility(hasDefault ? View.VISIBLE : View.GONE);
            if (hasDefault) {
                exDefault.setText("App default: " + state.deflt);
            }
            exControls.setVisibility(state.gameControls ? View.VISIBLE : View.GONE);
            if (state.primaryLabel != null) {
                exPrimary.setText(state.primaryLabel);
                exPrimary.setVisibility(View.VISIBLE);
            } else {
                exPrimary.setVisibility(View.GONE);
            }
        }

        private void bindBuild(State state) {
            buildName.setText(state.title);
            // Keep the same Bitmap instance on the tile; re-applying every
            // progress tick flashes the cover on some devices.
            if (buildTile.getTag() != state.icon) {
                PocketUi.tileIcon(buildTile, state.icon);
                buildTile.setTag(state.icon);
            }
            if (state.icon == null) {
                buildTile.setText(letter(state.title));
            }
            buildStatus.setText(state.subtitle);
            buildStatus.setVisibility(state.subtitle.isEmpty() ? View.GONE : View.VISIBLE);
            buildBody.setText(state.body);
            buildBody.setVisibility(state.body.isEmpty() ? View.GONE : View.VISIBLE);
            if (state.progress < 0 && !state.indeterminate) {
                buildBar.setVisibility(View.GONE);
                buildPct.setVisibility(View.GONE);
            } else {
                buildBar.setVisibility(View.VISIBLE);
                buildBar.setIndeterminate(state.indeterminate);
                if (!state.indeterminate) {
                    buildBar.setProgress(Math.max(0, Math.min(100, state.progress)));
                    buildPct.setVisibility(View.VISIBLE);
                    buildPct.setText(state.progress + " %");
                } else {
                    buildPct.setVisibility(View.GONE);
                }
            }
            if (state.primaryLabel != null) {
                buildPrimary.setText(state.primaryLabel);
                buildPrimary.setIcon(state.primaryIcon);
                buildPrimary.setVisibility(View.VISIBLE);
            } else {
                buildPrimary.setVisibility(View.GONE);
            }
            if (state.secondaryLabel != null) {
                buildSecond.setText(state.secondaryLabel);
                buildSecond.setVisibility(View.VISIBLE);
            } else {
                buildSecond.setVisibility(View.GONE);
            }
            shownBuildId = cardKey(state);
            shownBuildPosition = state.cardPosition;
            applyPadGlyphs();
        }

        void refreshPadGlyphs() {
            applyPadGlyphs();
        }

        private void applyPadGlyphs() {
            if (currentState == null) return;
            boolean pad = Pads.connected(getContext());
            setSettingsGlyph(pad);
            if (currentState.mode == Mode.CARD) {
                setActionGlyph(cardPrimary, pad
                        ? currentState.gameControls ? "Y" : "A" : null, currentState.primaryIcon);
                setActionGlyph(cardSecond, pad
                        ? currentState.gameControls ? "B" : "Y" : null, currentState.secondaryIcon);
            } else if (currentState.mode == Mode.BUILD) {
                setActionGlyph(buildPrimary, pad ? "A" : null, currentState.primaryIcon);
                setActionGlyph(buildSecond,
                        pad ? SecondDisplayChrome.buildSecondaryKey() : null,
                        currentState.secondaryIcon);
            }
        }

        private void setActionGlyph(PocketUi.Action action, String key, String fallbackIcon) {
            if (action == null) return;
            if (key == null) {
                action.setIcon(fallbackIcon);
                return;
            }
            android.graphics.drawable.Drawable glyph = PocketUi.keyGlyph(getContext(), key, 22);
            action.icon.setImageDrawable(glyph);
            action.icon.setVisibility(glyph == null ? View.GONE : View.VISIBLE);
        }

        private void setSettingsGlyph(boolean pad) {
            if (settingsButton == null) return;
            android.graphics.drawable.Drawable glyph = pad
                    ? PocketUi.keyGlyph(getContext(), "X", 22)
                    : PocketUi.icon(getContext(), "ic_settings", PocketUi.accentColor(getContext()));
            if (glyph == null) return;
            int size = PocketUi.dp(getContext(), 22);
            glyph.setBounds(0, 0, size, size);
            settingsButton.setCompoundDrawablesRelative(glyph, null, null, null);
        }

        private void switchTo(Mode mode) {
            if (page == mode) {
                return;
            }
            int index = indexOf(mode);
            Mode previous = page;
            View incoming = pages[index];
            View outgoing = previous == null ? null : pages[indexOf(previous)];
            boolean animate = Motion.on() && stage.isShown();

            if (previous == Mode.CARD && slidingCard) {
                cardBox.animate().cancel();
                cardBox.setAlpha(1f);
                cardBox.setTranslationX(0f);
                cardBox.setTranslationY(0f);
                slidingCard = false;
                pendingCardState = null;
            }
            if (previous == Mode.BUILD && slidingBuild) {
                View buildPage = pages[indexOf(Mode.BUILD)];
                buildPage.animate().cancel();
                buildPage.setAlpha(1f);
                buildPage.setTranslationX(0f);
                buildPage.setTranslationY(0f);
                slidingBuild = false;
                pendingBuildState = null;
            }
            if (previous == Mode.EXPLAIN && transitioningExplain) {
                explainTransitionGeneration++;
                exCard.animate().cancel();
                exCard.setAlpha(1f);
                transitioningExplain = false;
            }
            incoming.animate().cancel();
            incoming.setVisibility(View.VISIBLE);
            if (outgoing != null) {
                outgoing.animate().cancel();
                outgoing.setAlpha(1f);
                outgoing.setTranslationX(0f);
                outgoing.setTranslationY(0f);
            }
            page = mode;

            if (animate && (previous == Mode.CARD || previous == Mode.BUILD)
                    && (mode == Mode.CARD || mode == Mode.BUILD)) {
                int fromPosition = previous == Mode.CARD
                        ? shownCardPosition : shownBuildPosition;
                float[] offset = positionOffset(fromPosition, currentState.cardPosition,
                        currentState.cardColumns);
                incoming.setAlpha(0f);
                incoming.setTranslationX(offset[0]);
                incoming.setTranslationY(offset[1]);
                outgoing.animate().alpha(0f).translationX(-offset[0])
                        .translationY(-offset[1]).setDuration(Motion.SNAP)
                        .setInterpolator(Motion.IN).withLayer().withEndAction(() -> {
                            if (page == mode) {
                                outgoing.setVisibility(View.GONE);
                                outgoing.setAlpha(1f);
                                outgoing.setTranslationX(0f);
                                outgoing.setTranslationY(0f);
                            }
                        }).start();
                incoming.animate().alpha(1f).translationX(0f).translationY(0f)
                        .setDuration(Motion.ENTER).setInterpolator(Motion.OUT)
                        .withLayer().start();
                return;
            }

            if (outgoing != null) {
                if (animate) {
                    outgoing.animate().alpha(0f).setDuration(Motion.EXIT)
                            .withLayer().withEndAction(() -> {
                                if (page != previous) {
                                    outgoing.setVisibility(View.GONE);
                                    outgoing.setAlpha(1f);
                                    outgoing.setTranslationX(0f);
                                    outgoing.setTranslationY(0f);
                                }
                            }).start();
                } else {
                    outgoing.setAlpha(1f);
                    outgoing.setTranslationX(0f);
                    outgoing.setTranslationY(0f);
                    outgoing.setVisibility(View.GONE);
                }
            }

            if (animate) {
                incoming.setAlpha(0f);
                incoming.setTranslationX(0f);
                incoming.setTranslationY(PocketUi.dp(getContext(), 10));
                incoming.animate().alpha(1f).translationY(0f).setDuration(Motion.ENTER)
                        .setInterpolator(Motion.OUT).withLayer().start();
            } else {
                incoming.setAlpha(1f);
                incoming.setTranslationX(0f);
                incoming.setTranslationY(0f);
            }
        }

        private void setHint(boolean on) {
            if (hint == null) {
                return;
            }
            hint.setVisibility(on ? View.VISIBLE : View.GONE);
        }

        private void dim(boolean on) {
            if (scrim == null) {
                return;
            }
            if (on) {
                scrim.setVisibility(View.VISIBLE);
                scrim.setAlpha(DIM);
            } else {
                scrim.setAlpha(0f);
                scrim.setVisibility(View.GONE);
            }
        }

        private static int indexOf(Mode mode) {
            switch (mode) {
                case CARD:
                    return 1;
                case EXPLAIN:
                    return 2;
                case BUILD:
                    return 3;
                case LOGO:
                default:
                    return 0;
            }
        }

        private static LinearLayout column(Context context) {
            LinearLayout column = new LinearLayout(context);
            column.setOrientation(LinearLayout.VERTICAL);
            return column;
        }

        private static FrameLayout.LayoutParams fill() {
            return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
        }

        private static void setLine(TextView view, String text) {
            if (text == null || text.isEmpty()) {
                view.setVisibility(View.GONE);
            } else {
                view.setVisibility(View.VISIBLE);
                view.setText(text);
            }
        }

        private static String letter(String name) {
            String trimmed = name == null ? "" : name.trim();
            return trimmed.isEmpty() ? "?"
                    : trimmed.substring(0, trimmed.offsetByCodePoints(0, 1))
                            .toUpperCase(java.util.Locale.ROOT);
        }

        private static int clamp(int value, int min, int max) {
            return Math.max(min, Math.min(max, value));
        }
    }
}
