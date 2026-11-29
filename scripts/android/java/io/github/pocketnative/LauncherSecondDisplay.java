package io.github.pocketnative;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Presents a read-only overview of the launcher's current page on a second device display while
 * the launcher is resumed. This is not a game-specific companion and does not own the 3DS
 * second-screen rendering or touch path.
 */
final class LauncherSecondDisplay {
    interface Actions {
        void primary();
        void secondary();
    }

    static final class State {
        final String page;
        final String title;
        final String subtitle;
        final Bitmap icon;
        final List<String> details;
        final String primaryLabel;
        final String secondaryLabel;

        State(String page, String title, String subtitle, Bitmap icon, List<String> details,
                String primaryLabel, String secondaryLabel) {
            this.page = page;
            this.title = title;
            this.subtitle = subtitle;
            this.icon = icon;
            this.details = details == null
                    ? Collections.<String>emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(details));
            this.primaryLabel = primaryLabel;
            this.secondaryLabel = secondaryLabel;
        }
    }

    private final WeakReference<Activity> activityReference;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int displayId) { reconcile(); }
        @Override public void onDisplayRemoved(int displayId) { reconcile(); }
        @Override public void onDisplayChanged(int displayId) { reconcile(); }
    };

    private Actions actions;
    private State state;
    private Activity activeActivity;
    private DisplayManager displayManager;
    private Presentation presentation;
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
        DisplayManager manager = displayManager;
        displayManager = null;
        if (manager != null) {
            try {
                manager.unregisterDisplayListener(displayListener);
            } catch (RuntimeException ignored) {
            }
        }
        dismissPresentation();
        activeActivity = null;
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
    }

    private void reconcile() {
        if (!resumed || destroyed || activeActivity == null || state == null || displayManager == null) {
            dismissPresentation();
            return;
        }

        Activity activity = activeActivity;
        Display current;
        try {
            current = activity.getDisplay();
        } catch (RuntimeException ignored) {
            dismissPresentation();
            return;
        }
        int currentId = current == null ? Display.DEFAULT_DISPLAY : current.getDisplayId();
        List<LauncherDisplayPolicy.Candidate> candidates = new ArrayList<>();
        Display[] available;
        try {
            available = displayManager.getDisplays();
        } catch (RuntimeException ignored) {
            dismissPresentation();
            return;
        }
        if (available == null) {
            dismissPresentation();
            return;
        }
        for (Display display : available) {
            if (display == null || display.getDisplayId() == currentId) {
                continue;
            }
            boolean emulator = emulatorDisplay(display);
            candidates.add(new LauncherDisplayPolicy.Candidate(display.getDisplayId(), internalDisplay(display),
                    display.isValid(), (display.getFlags() & Display.FLAG_PRIVATE) != 0,
                    emulator));
        }

        LauncherDisplayPolicy.Candidate selected = LauncherDisplayPolicy.select(candidates);
        if (selected == null) {
            dismissPresentation();
            return;
        }

        try {
            Display target = displayManager.getDisplay(selected.id);
            if (target == null || !target.isValid()
                    || LauncherDisplayPolicy.role(internalDisplay(target), target.isValid(),
                    (target.getFlags() & Display.FLAG_PRIVATE) != 0,
                    emulatorDisplay(target)) != LauncherDisplayPolicy.DEVICE) {
                dismissPresentation();
                return;
            }
            if (presentation == null || presentationDisplayId != target.getDisplayId()) {
                dismissPresentation();
                show(activity, target);
            } else {
                presentation.setContentView(content(presentation.getContext(), state));
            }
        } catch (WindowManager.InvalidDisplayException | IllegalArgumentException ignored) {
            dismissPresentation();
        } catch (RuntimeException ignored) {
            dismissPresentation();
        }
    }

    private void show(Activity activity, Display target) {
        Presentation next = null;
        try {
            next = new Presentation(activity, target);
            next.setCancelable(false);
            next.setContentView(content(next.getContext(), state));
            Window window = next.getWindow();
            if (window != null) {
                window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
            }
            next.show();
            presentation = next;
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

    private void dismissPresentation() {
        Presentation old = presentation;
        presentation = null;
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

    private View content(Context context, State page) {
        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(PocketUi.background(context));
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        int gutter = PocketUi.dp(context, 28);
        scroll.setPadding(gutter, gutter, gutter, gutter);
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(column, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout masthead = PocketUi.row(context);
        LinearLayout.LayoutParams mastheadParams = PocketUi.fill();
        mastheadParams.bottomMargin = PocketUi.dp(context, 16);
        column.addView(masthead, mastheadParams);
        LinearLayout brand = new LinearLayout(context);
        brand.setOrientation(LinearLayout.VERTICAL);
        masthead.addView(brand, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView appName = PocketUi.label(context, "POCKET NATIVE");
        appName.setTextSize(13);
        brand.addView(appName, PocketUi.fill());
        TextView descriptor = PocketUi.caption(context, "Launcher overview");
        brand.addView(descriptor, PocketUi.fill());
        TextView displayTag = PocketUi.chip(context, "SECOND DISPLAY");
        masthead.addView(displayTag, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout card = PocketUi.card(context);
        column.addView(card, PocketUi.fill());
        if (page.icon != null) {
            ImageView icon = new ImageView(context);
            icon.setImageBitmap(page.icon);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(
                    PocketUi.dp(context, 80), PocketUi.dp(context, 80));
            iconParams.bottomMargin = PocketUi.dp(context, 18);
            card.addView(icon, iconParams);
        }
        if (notEmpty(page.page)) {
            TextView label = PocketUi.chip(context, page.page);
            LinearLayout.LayoutParams params = PocketUi.fill();
            params.bottomMargin = PocketUi.dp(context, 8);
            card.addView(label, params);
        }
        TextView title = PocketUi.title(context, textOrEmpty(page.title));
        card.addView(title, PocketUi.fill());
        if (notEmpty(page.subtitle)) {
            TextView subtitle = PocketUi.body(context, page.subtitle);
            subtitle.setTextColor(PocketUi.mutedColor(context));
            LinearLayout.LayoutParams params = PocketUi.fill();
            params.topMargin = PocketUi.dp(context, 8);
            card.addView(subtitle, params);
        }
        addDetails(context, column, page.details);
        addActions(context, column, page);
        TextView footer = PocketUi.caption(context, "Follows the launcher on this device");
        LinearLayout.LayoutParams footerParams = PocketUi.fill();
        footerParams.topMargin = PocketUi.dp(context, 16);
        footer.setGravity(android.view.Gravity.CENTER);
        column.addView(footer, footerParams);
        PocketUi.enter(root);
        return root;
    }

    private void addDetails(Context context, LinearLayout column, List<String> details) {
        if (details == null || details.isEmpty()) {
            return;
        }
        LinearLayout card = PocketUi.listCard(context);
        LinearLayout.LayoutParams params = PocketUi.fill();
        params.topMargin = PocketUi.dp(context, 16);
        column.addView(card, params);
        for (String line : details) {
            if (notEmpty(line)) {
                TextView text = PocketUi.small(context, line);
                text.setTextColor(PocketUi.mutedColor(context));
                LinearLayout.LayoutParams lineParams = PocketUi.fill();
                lineParams.topMargin = card.getChildCount() == 0 ? 0 : PocketUi.dp(context, 8);
                card.addView(text, lineParams);
            }
        }
    }

    private void addActions(Context context, LinearLayout column, State page) {
        if (page.primaryLabel == null && page.secondaryLabel == null) {
            return;
        }
        LinearLayout actionsRow = PocketUi.row(context);
        LinearLayout.LayoutParams rowParams = PocketUi.fill();
        rowParams.topMargin = PocketUi.dp(context, 16);
        column.addView(actionsRow, rowParams);
        if (page.primaryLabel != null) {
            Button primary = PocketUi.button(context, page.primaryLabel, PocketUi.Kind.PRIMARY,
                    view -> invokePrimary());
            actionsRow.addView(primary, page.secondaryLabel == null ? PocketUi.fill() : PocketUi.weight());
        }
        if (page.secondaryLabel != null) {
            Button secondary = PocketUi.button(context, page.secondaryLabel, PocketUi.Kind.TONAL,
                    view -> invokeSecondary());
            LinearLayout.LayoutParams params = page.primaryLabel == null ? PocketUi.fill() : PocketUi.weight();
            if (page.primaryLabel != null) {
                params.leftMargin = PocketUi.dp(context, 10);
            }
            actionsRow.addView(secondary, params);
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

    private static boolean internalDisplay(Display display) {
        // The API 34 SDK has no public display-type accessor; fail closed on its public system display names.
        String name = display.getName();
        if (name == null) {
            return false;
        }
        String normalized = name.trim().toLowerCase(java.util.Locale.ROOT);
        return normalized.equals("built-in screen")
                || normalized.startsWith("built-in screen ")
                || normalized.equals("built-in display")
                || normalized.startsWith("built-in display ")
                || normalized.equals("internal screen")
                || normalized.startsWith("internal screen ")
                || normalized.equals("internal display")
                || normalized.startsWith("internal display ");
    }

    private static boolean emulatorDisplay(Display display) {
        if (internalDisplay(display)) {
            return false;
        }
        String name = display.getName();
        if (name == null || !name.startsWith("Emulator")) {
            return false;
        }
        String hardware = Build.HARDWARE;
        String fingerprint = Build.FINGERPRINT;
        return "ranchu".equals(hardware) || "goldfish".equals(hardware)
                || (fingerprint != null && fingerprint.contains("generic"));
    }

    private static boolean notEmpty(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static String textOrEmpty(String value) {
        return value == null ? "" : value;
    }
}
