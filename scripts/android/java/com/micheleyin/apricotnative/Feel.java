package com.micheleyin.apricotnative;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ScrollView;

/**
 * Wraps launcher clicks with Peanuts-style haptics + press motion.
 */
final class Feel {
    private Feel() {}

    private static int state; // 0 unknown, 1 launcher, -1 other process

    private static boolean ready(Context c) {
        if (state == 0) {
            String p = ApplicationName.processName();
            state = p != null && p.indexOf(':') >= 0 ? -1 : 1;
            if (state > 0) {
                Haptics.refresh(c);
                Motion.refresh(c);
            }
        }
        return state > 0;
    }

    /** Best-effort process name without depending on Application.getProcessName API level. */
    private static final class ApplicationName {
        static String processName() {
            try {
                return android.app.Application.getProcessName();
            } catch (Throwable t) {
                return "";
            }
        }
    }

    private static Activity activity(Context c) {
        for (; c instanceof ContextWrapper; c = ((ContextWrapper) c).getBaseContext()) {
            if (c instanceof Activity) return (Activity) c;
        }
        return null;
    }

    private static final class Click implements View.OnClickListener {
        final Haptics.Word word;
        final View.OnClickListener l;
        final boolean launch;

        Click(Haptics.Word word, View.OnClickListener l, boolean launch) {
            this.word = word;
            this.l = l;
            this.launch = launch;
        }

        @Override
        public void onClick(View v) {
            boolean on = ready(v.getContext());
            if (on) {
                Haptics.play(v, word);
                Motion.pressed(v);
            }
            l.onClick(v);
        }
    }

    private static View.OnClickListener click(Haptics.Word w, View.OnClickListener l,
            boolean launch) {
        return l == null || l instanceof Click ? l : new Click(w, l, launch);
    }

    static View.OnClickListener row(View.OnClickListener l) {
        return click(Haptics.Word.TICK, l, false);
    }

    static View.OnClickListener button(View.OnClickListener l) {
        return click(Haptics.Word.CLICK, l, false);
    }

    static View.OnClickListener heavy(View.OnClickListener l) {
        return click(Haptics.Word.HEAVY, l, false);
    }

    static View.OnClickListener launch(View.OnClickListener l) {
        return click(Haptics.Word.HEAVY, l, true);
    }

    static void toggled(CompoundButton b, boolean on) {
        if (b.isAttachedToWindow() && b.isShown() && b.hasWindowFocus() && ready(b.getContext())) {
            Haptics.toggle(b, on);
        }
    }

    static void picked(View v) {
        if (ready(v.getContext())) Haptics.play(v, Haptics.Word.CLICK);
    }

    private static ViewGroup column(View root) {
        if (!(root instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) root;
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            if (v instanceof ScrollView && ((ScrollView) v).getChildCount() > 0
                    && ((ScrollView) v).getChildAt(0) instanceof ViewGroup) {
                return (ViewGroup) ((ScrollView) v).getChildAt(0);
            }
        }
        return null;
    }

    static void page(View root, int first) {
        if (!ready(root.getContext())) return;
        ViewGroup c = column(root);
        if (c != null) Motion.enterPage(c, first);
    }

    static void tab(View root, int first, Runnable build) {
        boolean on = ready(root.getContext());
        if (on) Haptics.play(root, Haptics.Word.CLICK);
        build.run();
        if (on) page(root, first);
    }

    static void refused(Context c) {
        Activity a = activity(c);
        if (a == null || a.getWindow() == null) return;
        View v = a.getWindow().getDecorView();
        if (ready(c)) Haptics.play(v, Haptics.Word.REJECT);
    }

    static void done(Context c) {
        Activity a = activity(c);
        if (a == null || a.getWindow() == null) return;
        View v = a.getWindow().getDecorView();
        if (ready(c)) Haptics.play(v, Haptics.Word.DONE);
    }
}
