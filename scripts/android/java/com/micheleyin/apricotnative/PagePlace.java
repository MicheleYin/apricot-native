package com.micheleyin.apricotnative;

import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a settings page is: its scroll position and the row a controller is on.
 * {@link Launcher} rebuilds Settings / game settings for every change (new views
 * in a new ScrollView), so without this the page jumped back to the top. A place
 * is taken before the rebuild and put back once the new page is laid out
 * (Peanuts {@code PagePlace}).
 */
final class PagePlace {
    private static final long SETTLE_MS = 1000;

    final int y;
    final String word;
    final int nth, index;

    private PagePlace(int y, String word, int nth, int index) {
        this.y = y;
        this.word = word;
        this.nth = nth;
        this.index = index;
    }

    /** Where the page in this ScrollView is now; null without one. */
    static PagePlace of(ScrollView s) {
        if (s == null) return null;
        View f = s.findFocus();
        if (f == null || f.isInTouchMode()) return new PagePlace(s.getScrollY(), null, -1, -1);
        List<View> rows = rows(s);
        int i = rows.indexOf(f);
        return new PagePlace(s.getScrollY(), i < 0 ? null : word(f),
                i < 0 ? -1 : PlacePick.nth(words(rows), i), i);
    }

    /**
     * The page built again in this ScrollView: back to the same scroll position,
     * and with a controller to the same row, once it is laid out.
     */
    void restore(ScrollView s) {
        if (s == null) return;
        long until = SystemClock.uptimeMillis() + SETTLE_MS;
        s.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            int left = -1;

            @Override public void onGlobalLayout() {
                View content = s.getChildCount() > 0 ? s.getChildAt(0) : null;
                if (content == null || content.getHeight() == 0) return;
                boolean first = left < 0;
                if (!first && (s.getScrollY() != left || SystemClock.uptimeMillis() > until
                        || !s.isAttachedToWindow())) {
                    done();
                    return;
                }
                s.scrollTo(0, y);
                left = s.getScrollY();
                if (first && index >= 0) {
                    if (!s.isInTouchMode()) {
                        focus(s);
                        left = s.getScrollY();
                    } else {
                        focusOnKey(s, left);
                    }
                }
                if (left == y) done();
            }

            private void done() {
                s.getViewTreeObserver().removeOnGlobalLayoutListener(this);
            }
        });
    }

    private View row(ScrollView s) {
        List<View> rows = rows(s);
        int k = PlacePick.pick(words(rows), word, nth, index);
        return k >= 0 ? rows.get(k) : null;
    }

    private void focus(ScrollView s) {
        View r = row(s);
        if (r != null) r.requestFocus();
    }

    private void focusOnKey(ScrollView s, int at) {
        View r = row(s);
        if (r == null) return;
        r.setFocusedByDefault(true);
        s.getViewTreeObserver().addOnTouchModeChangeListener(
                new ViewTreeObserver.OnTouchModeChangeListener() {
                    @Override public void onTouchModeChanged(boolean touch) {
                        if (touch) return;
                        s.getViewTreeObserver().removeOnTouchModeChangeListener(this);
                        if (s.isAttachedToWindow()
                                && (s.getScrollY() == at || s.getScrollY() == y)) {
                            s.post(() -> r.setFocusedByDefault(false));
                        } else {
                            r.setFocusedByDefault(false);
                        }
                    }
                });
    }

    private static List<View> rows(ScrollView s) {
        ArrayList<View> out = new ArrayList<>();
        s.addFocusables(out, View.FOCUS_FORWARD, View.FOCUSABLES_ALL);
        return out;
    }

    private static List<String> words(List<View> rows) {
        List<String> out = new ArrayList<>(rows.size());
        for (View v : rows) out.add(word(v));
        return out;
    }

    static String word(View v) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) return t.toString();
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                String w = word(g.getChildAt(i));
                if (!w.isEmpty()) return w;
            }
        }
        CharSequence d = v.getContentDescription();
        return d != null ? d.toString() : "";
    }
}
