package com.micheleyin.apricotnative;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.EditText;
import android.widget.ListView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Controller focus ring + dialog B→cancel (peanuts PadFocus).
 */
final class PadFocus {
    // Multiple dialog helpers can request the same window's focus styling.
    private static final Map<Window, WeakReference<FocusWatcher>> WATCHERS = new WeakHashMap<>();

    private PadFocus() {}

    static Drawable frame(Context c) {
        GradientDrawable outer = new GradientDrawable();
        outer.setColor((PocketUi.accentColor(c) & 0x00FFFFFF) | 0x26000000);
        outer.setStroke(PocketUi.dp(c, 3), 0xFFFFFFFF);
        outer.setCornerRadius(PocketUi.dp(c, 14));
        GradientDrawable inner = new GradientDrawable();
        inner.setStroke(PocketUi.dp(c, 2), 0xFF1B1208);
        inner.setCornerRadius(PocketUi.dp(c, 12));
        LayerDrawable d = new LayerDrawable(new Drawable[] {outer, inner});
        d.setLayerInset(1, PocketUi.dp(c, 3), PocketUi.dp(c, 3),
                PocketUi.dp(c, 3), PocketUi.dp(c, 3));
        return d;
    }

    static boolean isBack(int keyCode) {
        return PocketUi.isBack(keyCode);
    }

    static int tabStep(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_BUTTON_L1 ? -1
                : keyCode == KeyEvent.KEYCODE_BUTTON_R1 ? 1 : 0;
    }

    static void watch(Window w) {
        if (w == null) return;
        View decor = w.getDecorView();
        synchronized (WATCHERS) {
            WeakReference<FocusWatcher> reference = WATCHERS.get(w);
            FocusWatcher current = reference == null ? null : reference.get();
            if (current != null && current.decor == decor) return;
            FocusWatcher watcher = new FocusWatcher(decor);
            WATCHERS.put(w, new WeakReference<>(watcher));
            decor.addOnAttachStateChangeListener(watcher);
            watcher.attach();
        }
    }

    private static final class FocusWatcher implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnGlobalFocusChangeListener {
        final View decor;
        private ViewTreeObserver observer;
        private View lit;
        private Drawable previousForeground;

        FocusWatcher(View decor) { this.decor = decor; }

        void attach() {
            if (observer != null || !decor.getViewTreeObserver().isAlive()) return;
            observer = decor.getViewTreeObserver();
            observer.addOnGlobalFocusChangeListener(this);
        }

        private void detach() {
            clear();
            if (observer != null && observer.isAlive()) {
                observer.removeOnGlobalFocusChangeListener(this);
            }
            observer = null;
        }

        private void clear() {
            View previous = lit;
            if (previous != null) {
                if (previous != decor) previous.removeOnAttachStateChangeListener(this);
                if (previous.getForeground() instanceof FocusFrame) {
                    previous.setForeground(previousForeground);
                }
            }
            lit = null;
            previousForeground = null;
        }

        @Override public void onGlobalFocusChanged(View previous, View focused) {
            clear();
            if (focused == null || focused.isInTouchMode() || focused instanceof EditText
                    || focused instanceof ListView) return;
            lit = focused;
            previousForeground = focused.getForeground();
            focused.setForeground(FocusFrame.at(focused, frame(focused.getContext())));
            focused.addOnAttachStateChangeListener(this);
        }

        @Override public void onViewAttachedToWindow(View view) { attach(); }

        @Override public void onViewDetachedFromWindow(View view) {
            if (view == decor) detach();
            else if (view == lit) clear(); // A rebuilt list can detach a focused row first.
        }
    }

    static ArrayList<View> focusables(View root) {
        return root.getFocusables(View.FOCUS_FORWARD);
    }

    static View first(ArrayList<View> l) {
        for (View v : l) if (v.isSelected()) return v;
        return l.isEmpty() ? null : l.get(0);
    }

    /** Prefer {@link PocketUi#dialog}; this mirrors peanuts Builder for list dialogs. */
    static final class Builder extends AlertDialog.Builder {
        Builder(Context c) {
            super(c);
        }

        @Override
        public AlertDialog create() {
            AlertDialog d = super.create();
            PocketUi.bindControllerBack(d);
            return d;
        }

        @Override
        public AlertDialog show() {
            AlertDialog d = super.show();
            PocketUi.bindControllerBack(d);
            Window w = d.getWindow();
            if (w != null) watch(w);
            ListView l = d.getListView();
            if (l != null) l.setSelector(frame(d.getContext()));
            return d;
        }
    }
}
