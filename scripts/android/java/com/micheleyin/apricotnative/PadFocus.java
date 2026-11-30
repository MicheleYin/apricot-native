package com.micheleyin.apricotnative;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.ListView;

import java.util.ArrayList;

/**
 * Controller focus ring + dialog B→cancel (peanuts PadFocus).
 */
final class PadFocus {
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
        final View[] lit = new View[1];
        final Drawable[] old = new Drawable[1];
        w.getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> {
            if (lit[0] != null) {
                lit[0].setForeground(old[0]);
                lit[0] = null;
                old[0] = null;
            }
            if (now == null || now.isInTouchMode() || now instanceof EditText
                    || now instanceof ListView) {
                return;
            }
            lit[0] = now;
            old[0] = now.getForeground();
            now.setForeground(FocusFrame.at(now, frame(now.getContext())));
        });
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
