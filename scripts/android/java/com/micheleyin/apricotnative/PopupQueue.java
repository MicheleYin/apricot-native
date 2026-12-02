package com.micheleyin.apricotnative;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Queue rules for {@link Popups}: up to four on screen (Settings can lower that),
 * newest nearest the edge, up to 32 waiting. One comes in or one goes at a time.
 * Same key replaces text and restarts its timer. Plain Java for JDK tests.
 */
public final class PopupQueue {
    public static final int MOVE_MS = 330, ON_SCREEN = 4, WAITING = 32;

    /** Settings labels (also used by {@link PageModels}; keep Android-free). */
    public static final String[] PLACES = {
            "Top center", "Top left", "Top right",
            "Bottom left", "Bottom center", "Bottom right"
    };
    public static final String[] TIMES = {
            "2 seconds", "3 seconds", "5 seconds", "8 seconds"
    };
    public static final String[] SIZES = {"Small", "Normal", "Large"};
    public static final String[] AT_ONCE = {
            "Up to four", "Up to two", "One at a time"
    };

    public enum Kind { INFO, SUCCESS, WARNING }

    public static final class Item {
        public Kind kind;
        public String text;
        public final String key;
        long ms, until;
        boolean leaving;

        Item(Kind kind, String text, String key, long ms) {
            this.kind = kind;
            this.text = text;
            this.key = key;
            this.ms = ms;
        }

        public boolean leaving() {
            return leaving;
        }
    }

    public static final class Step {
        public final Item item;
        public final boolean in;

        Step(Item item, boolean in) {
            this.item = item;
            this.in = in;
        }
    }

    private final List<Item> shown = new ArrayList<>();
    private final ArrayDeque<Item> waiting = new ArrayDeque<>();
    private boolean moving;

    /**
     * Queue a popup. Returns the on-screen item whose text was replaced (same key),
     * or null when it waits / replaced a waiting item / was dropped.
     */
    public Item push(Kind kind, String text, String key, long ms, long now) {
        if (key != null) {
            for (Item i : shown) {
                if (!i.leaving && key.equals(i.key)) {
                    i.kind = kind;
                    i.text = text;
                    i.ms = ms;
                    i.until = now + ms + 2L * MOVE_MS;
                    return i;
                }
            }
            for (Item i : waiting) {
                if (key.equals(i.key)) {
                    i.kind = kind;
                    i.text = text;
                    i.ms = ms;
                    return null;
                }
            }
        }
        if (waiting.size() < WAITING) {
            waiting.add(new Item(kind, text, key, ms));
        }
        return null;
    }

    public Step next(long now, int max) {
        if (moving) return null;
        if (!waiting.isEmpty() && shown.size() < max) {
            Item i = waiting.poll();
            i.until = now + i.ms + 2L * MOVE_MS;
            shown.add(i);
            moving = true;
            return new Step(i, true);
        }
        for (Item i : shown) {
            if (!i.leaving && now >= i.until) {
                i.leaving = true;
                moving = true;
                return new Step(i, false);
            }
        }
        return null;
    }

    public void gone(Item i) {
        shown.remove(i);
    }

    public void still() {
        moving = false;
    }

    public boolean moving() {
        return moving;
    }

    public long wake() {
        long w = Long.MAX_VALUE;
        for (Item i : shown) {
            if (!i.leaving) w = Math.min(w, i.until);
        }
        return w;
    }

    public List<Item> shown() {
        return new ArrayList<>(shown);
    }

    public int waiting() {
        return waiting.size();
    }

    public boolean idle() {
        return shown.isEmpty() && waiting.isEmpty();
    }

    public float offset(Item it, ToDoubleFunction<Item> height, float gap) {
        float y = 0;
        for (int k = shown.size() - 1; k >= 0; k--) {
            Item i = shown.get(k);
            if (i == it) return y;
            if (!i.leaving) y += (float) height.applyAsDouble(i) + gap;
        }
        return y;
    }

    public static String wrap(String text, float room, ToDoubleFunction<String> width) {
        double all = width.applyAsDouble(text);
        if (all <= room) return text;
        double most = Math.min(room, all * 0.75);
        int at = -1;
        for (int s = text.indexOf(' '); s > 0; s = text.indexOf(' ', s + 1)) {
            if (at >= 0 && width.applyAsDouble(text.substring(0, s)) > most) break;
            at = s;
        }
        return at < 0 ? text : text.substring(0, at) + "\n" + text.substring(at + 1);
    }
}
