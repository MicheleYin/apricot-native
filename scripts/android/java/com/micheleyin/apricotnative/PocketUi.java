package com.micheleyin.apricotnative;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.view.ContextThemeWrapper;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Pocket launcher design system, aligned with peanuts-native {@code PUi}:
 * apricot primary, mist surfaces, hairline cards, pill chips, section labels,
 * Setting rows, and icon buttons. Colors stay as constants so JDK unit tests
 * compile without generated {@code R}; drawables load by name at runtime.
 */
final class PocketUi {
    enum Kind { PRIMARY, TONAL, SOFT, DANGER, QUIET }

    static final int SPACE_1 = 4;
    static final int SPACE_2 = 8;
    static final int SPACE_3 = 12;
    static final int SPACE_4 = 16;
    static final int SPACE_5 = 20;
    static final int SPACE_6 = 24;
    static final int SPACE_8 = 32;
    static final int GAP = SPACE_3;
    static final int SECTION_GAP = SPACE_6;

    static final float TEXT_TITLE = 24f;
    static final float TEXT_HEADING = 18f;
    static final float TEXT_BODY = 15f;
    static final float TEXT_SMALL = 13f;
    static final float TEXT_CAPTION = 11f;
    static final float TEXT_BUTTON = 15f;
    static final float TEXT_SECTION = 12f;

    static final int CONTROL_MIN = 48;
    static final int RADIUS_CARD = 20;
    static final int RADIUS_LIST = 20;
    static final int RADIUS_CONTROL = 14;
    static final int RADIUS_ACTION = 16;
    static final int RADIUS_CHIP = 999;
    static final int RADIUS_TILE = 16;

    // Orchard Mist light (bn_* XML mirror) — mist surfaces, apricot CTA
    private static final int BG = 0xFFEEF2F0;
    private static final int CARD = 0xFFF7F9F8;
    private static final int CARD_STROKE = 0xFFD5DDD8;
    private static final int TINT = 0xFFFFE0D0;
    private static final int BANANA = 0xFFFF6B35;       // apricot primary
    private static final int BANANA_DEEP = 0xFFE04E1C;
    private static final int ON_BANANA = 0xFF1A100C;
    private static final int TEXT = 0xFF14110F;
    private static final int TEXT_2 = 0xFF5C6B63;
    private static final int ACCENT = 0xFFE04E1C;
    private static final int LEAF = 0xFF2F6B4F;
    private static final int DANGER = 0xFFB83A12;
    private static final int DANGER_TINT = 0xFFFDE3D8;
    private static final int WARN_TINT = 0xFFFFE8D6;

    // Orchard Mist night (system UI_MODE_NIGHT)
    private static final int DARK_BG = 0xFF121614;
    private static final int DARK_CARD = 0xFF1C221F;
    private static final int DARK_STROKE = 0xFF2A332E;
    private static final int DARK_TINT = 0xFF3A2A22;
    private static final int DARK_TEXT = 0xFFF5F1EA;
    private static final int DARK_TEXT_2 = 0xFFA89A8C;
    private static final int DARK_ACCENT = 0xFFFF6B35;
    private static final int DARK_LEAF = 0xFF7FC79A;
    private static final int DARK_DANGER = 0xFFFF9670;
    private static final int DARK_DANGER_TINT = 0xFF3D2016;
    private static final int DARK_WARN_TINT = 0xFF3F2A18;

    private PocketUi() {
    }

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static Typeface face(int weight) {
        return Typeface.create(Typeface.SANS_SERIF, weight, false);
    }

    static LinearLayout page(Context context) {
        LinearLayout view = column(context);
        padPage(view);
        return view;
    }

    static void padPage(View view) {
        Context context = view.getContext();
        int side = context.getResources().getConfiguration().screenWidthDp < 360
                ? SPACE_4 : SPACE_5;
        view.setPadding(dp(context, side), dp(context, SPACE_2),
                dp(context, side), dp(context, SPACE_6));
    }

    static void padToolbar(View view) {
        Context context = view.getContext();
        int side = context.getResources().getConfiguration().screenWidthDp < 360
                ? SPACE_4 : SPACE_5;
        view.setPadding(dp(context, side), dp(context, SPACE_2),
                dp(context, side), dp(context, SPACE_2));
        view.setMinimumHeight(dp(context, 56));
    }

    static void padField(EditText field) {
        Context context = field.getContext();
        field.setPadding(dp(context, SPACE_4), 0, dp(context, SPACE_4), 0);
    }

    static void padDialog(View view) {
        Context context = view.getContext();
        view.setPadding(dp(context, SPACE_5), dp(context, SPACE_1),
                dp(context, SPACE_5), dp(context, SPACE_2));
    }

    static LinearLayout card(Context context) {
        LinearLayout view = column(context);
        view.setBackground(round(context, surface(context), RADIUS_CARD, outline(context), 1));
        int pad = dp(context, 18);
        view.setPadding(pad, pad, pad, pad);
        return view;
    }

    static LinearLayout listCard(Context context) {
        LinearLayout view = card(context);
        int pad = dp(context, 6);
        view.setPadding(pad, pad, pad, pad);
        // Rows inside take D-pad focus; the card itself must not eat it.
        view.setFocusable(false);
        view.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        return view;
    }

    static LinearLayout inner(Context context) {
        LinearLayout view = column(context);
        view.setBackground(round(context, tonalSurface(context), RADIUS_ACTION, 0, 0));
        int pad = dp(context, 14);
        view.setPadding(pad, pad, pad, pad);
        return view;
    }

    static LinearLayout row(Context context) {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    static LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    }

    static LinearLayout.LayoutParams gapTop(Context context, int spaceDp) {
        LinearLayout.LayoutParams params = fill();
        params.topMargin = dp(context, spaceDp);
        return params;
    }

    static LinearLayout.LayoutParams gapBottom(Context context, int spaceDp) {
        LinearLayout.LayoutParams params = fill();
        params.bottomMargin = dp(context, spaceDp);
        return params;
    }

    static <V extends View> V add(LinearLayout parent, V child, int gapDp) {
        return add(parent, child, gapDp, fill());
    }

    static <V extends View> V add(LinearLayout parent, V child, int gapDp,
            LinearLayout.LayoutParams params) {
        if (parent.getChildCount() > 0) {
            params.topMargin = dp(parent.getContext(), gapDp);
        }
        parent.addView(child, params);
        return child;
    }

    static View divider(Context context) {
        View view = new View(context);
        view.setBackgroundColor(outline(context));
        view.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1)));
        return view;
    }

    /** Face-button glyph for key bars (Peanuts {@code BottomScreen.keyGlyph}). */
    static Drawable keyGlyph(Context context, String key, int diameterDp) {
        return new KeyGlyph(context, key, accentColor(context), background(context), diameterDp);
    }

    /** Hairline along the top of a console-style key bar. */
    static Drawable keyBarLine(Context context) {
        int c = (mutedColor(context) & 0x00FFFFFF) | 0x40000000;
        GradientDrawable line = new GradientDrawable();
        line.setColor(c);
        LayerDrawable d = new LayerDrawable(new Drawable[] {line});
        d.setLayerGravity(0, Gravity.TOP | Gravity.FILL_HORIZONTAL);
        d.setLayerHeight(0, Math.max(1, dp(context, 1)));
        return d;
    }

    /**
     * One key-bar chip: glyph + word. Tap runs {@code action}; focus stays on
     * covers / primary controls (not focusable).
     */
    static LinearLayout keyHint(Context context, String key, String word, Runnable action,
            boolean heavy) {
        LinearLayout row = PocketUi.row(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6));
        ImageView glyph = new ImageView(context);
        glyph.setImageDrawable(keyGlyph(context, key, 22));
        row.addView(glyph, new LinearLayout.LayoutParams(dp(context, 22), dp(context, 22)));
        TextView label = text(context, word, TEXT_BODY, textColor(context), 600);
        label.setSingleLine(true);
        LinearLayout.LayoutParams labelParams = wrap();
        labelParams.leftMargin = dp(context, SPACE_2);
        row.addView(label, labelParams);
        if (action != null) {
            row.setOnClickListener(v -> {
                Haptics.play(v, heavy ? Haptics.Word.HEAVY : Haptics.Word.CLICK);
                action.run();
            });
        }
        row.setFocusable(false);
        String spoken = PadGlyphs.spoken(Pads.style(context), key);
        row.setContentDescription(spoken.isEmpty() ? word : spoken + " · " + word);
        return row;
    }

    static TextView title(Context context, CharSequence text) {
        TextView view = text(context, text, TEXT_TITLE, textColor(context), 800);
        view.setLetterSpacing(-0.01f);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    static TextView heading(Context context, CharSequence text) {
        return text(context, text, TEXT_HEADING, textColor(context), 700);
    }

    static TextView body(Context context, CharSequence text) {
        return text(context, text, TEXT_BODY, textColor(context), 400);
    }

    static TextView small(Context context, CharSequence text) {
        return text(context, text, TEXT_SMALL, mutedColor(context), 400);
    }

    static TextView label(Context context, CharSequence text) {
        return text(context, text, TEXT_BODY, textColor(context), 600);
    }

    static TextView caption(Context context, CharSequence text) {
        return text(context, text, TEXT_CAPTION, mutedColor(context), 400);
    }

    static TextView section(Context context, CharSequence text) {
        TextView view = text(context, text, TEXT_SECTION, mutedColor(context), 700);
        view.setAllCaps(true);
        view.setLetterSpacing(0.08f);
        view.setPadding(dp(context, SPACE_1), 0, 0, 0);
        view.setAccessibilityHeading(true);
        return view;
    }

    static TextView chip(Context context, CharSequence text) {
        TextView view = text(context, text, TEXT_SECTION, mutedColor(context), 600);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5));
        view.setBackground(round(context, tonalSurface(context), RADIUS_CHIP, 0, 0));
        return view;
    }

    /** Selectable filter chip — prefer {@link #filterButton} for peanuts parity. */
    static TextView chip(Context context, CharSequence text, boolean selected,
            View.OnClickListener listener) {
        return filterButton(context, text, selected, listener);
    }

    /** Library filter control: wrap-content PRIMARY when selected, TONAL otherwise. */
    static Button filterButton(Context context, CharSequence text, boolean selected,
            View.OnClickListener listener) {
        Button view = button(context, text, selected ? Kind.PRIMARY : Kind.TONAL, listener);
        view.setSelected(selected);
        LinearLayout.LayoutParams params = wrap();
        params.rightMargin = dp(context, SPACE_2);
        view.setLayoutParams(params);
        return view;
    }

    static TextView status(Context context, CharSequence text, boolean ready) {
        return status(context, text, ready ? leafColor(context) : accentColor(context));
    }

    static TextView status(Context context, CharSequence text, int color) {
        TextView view = text(context, "", TEXT_SMALL, color, 600);
        status(view, text, color);
        return view;
    }

    static void status(TextView view, CharSequence text, int color) {
        view.setText(TextUtils.concat("●  ", text));
        view.setContentDescription(text);
        view.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        view.setTextColor(color);
    }

    static TextView tile(Context context, String name, int sizeDp) {
        String trimmed = name == null ? "" : name.trim();
        String letter = trimmed.isEmpty() ? "?"
                : trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).toUpperCase(
                        java.util.Locale.ROOT);
        TextView view = text(context, letter, sizeDp * 0.4f, ON_BANANA, 800);
        view.setGravity(Gravity.CENTER);
        view.setIncludeFontPadding(false);
        view.setBackground(round(context, BANANA, RADIUS_TILE, 0, 0));
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(context, sizeDp), dp(context, sizeDp)));
        return view;
    }

    static void tileIcon(TextView tile, Bitmap bitmap) {
        Context context = tile.getContext();
        if (bitmap == null) {
            tile.setTextColor(ON_BANANA);
            tile.setBackground(round(context, BANANA, RADIUS_TILE, 0, 0));
            return;
        }
        tile.setBackground(new BitmapDrawable(context.getResources(), bitmap));
        tile.setTextColor(Color.TRANSPARENT);
        tile.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                        dp(context, RADIUS_TILE));
            }
        });
        tile.setClipToOutline(true);
    }

    static LinearLayout header(Context context, View leading, CharSequence titleText,
            View trailing) {
        return header(context, leading, titleText, null, trailing);
    }

    static LinearLayout header(Context context, View leading, CharSequence titleText,
            CharSequence subtitle, View trailing) {
        LinearLayout header = row(context);
        header.setMinimumHeight(dp(context, 56));
        if (leading != null) header.addView(leading);
        TextView titleView = title(context, titleText);
        titleView.setAccessibilityHeading(true);
        int pad = dp(context, leading != null ? 14 : 4);
        if (subtitle == null || subtitle.length() == 0) {
            titleView.setPadding(pad, 0, dp(context, SPACE_2), 0);
            header.addView(titleView, weight());
        } else {
            LinearLayout column = column(context);
            column.setPadding(pad, 0, dp(context, SPACE_2), 0);
            column.addView(titleView);
            TextView sub = text(context, subtitle, TEXT_CAPTION, accentColor(context), 600);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            column.addView(sub);
            header.addView(column, weight());
        }
        if (trailing != null) header.addView(trailing);
        return header;
    }

    static Button button(Context context, CharSequence text, Kind kind,
            View.OnClickListener listener) {
        Button view = new Button(context) {
            @Override
            public void setEnabled(boolean enabled) {
                super.setEnabled(enabled);
                setAlpha(enabled ? 1f : 0.42f);
            }
        };
        view.setText(text);
        view.setAllCaps(false);
        view.setTextSize(TEXT_BUTTON);
        view.setTypeface(face(kind == Kind.PRIMARY ? 700 : 600));
        view.setStateListAnimator(null);
        view.setMinWidth(dp(context, 64));
        view.setMinimumWidth(dp(context, 64));
        view.setMinHeight(dp(context, CONTROL_MIN));
        view.setMinimumHeight(dp(context, CONTROL_MIN));
        int horizontal = dp(context, kind == Kind.QUIET ? 12 : 18);
        view.setPadding(horizontal, 0, horizontal, 0);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setGravity(Gravity.CENTER);
        view.setIncludeFontPadding(false);
        view.setTextColor(buttonText(context, kind));
        styleButton(context, view, kind, RADIUS_CONTROL);
        view.setFocusable(true);
        view.setClickable(true);
        view.setOnClickListener(kind == Kind.PRIMARY || kind == Kind.DANGER
                ? Feel.heavy(listener) : Feel.button(listener));
        pressed(view);
        view.setOnKeyListener(Haptics.KEYS);
        return view;
    }

    static final class Action extends LinearLayout {
        final ImageView icon;
        final TextView label;
        final Kind kind;

        Action(Context context, String drawableName, CharSequence text, Kind kind,
                View.OnClickListener listener) {
            super(context);
            this.kind = kind;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER);
            setMinimumHeight(dp(context, 56));
            setPadding(dp(context, SPACE_5), 0, dp(context, SPACE_5), 0);
            styleButton(context, this, kind, RADIUS_ACTION);
            setClickable(true);
            setFocusable(true);
            icon = new ImageView(context);
            icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(icon, new LinearLayout.LayoutParams(dp(context, 22), dp(context, 22)));
            label = text(context, text, 17, buttonText(context, kind), 700);
            label.setSingleLine(true);
            label.setIncludeFontPadding(false);
            LinearLayout.LayoutParams labelParams = wrap();
            labelParams.leftMargin = dp(context, 10);
            addView(label, labelParams);
            setIcon(drawableName);
            setContentDescription(text);
            setOnClickListener(kind == Kind.PRIMARY || kind == Kind.DANGER
                    ? Feel.heavy(listener) : Feel.button(listener));
            pressed(this);
            setOnKeyListener(Haptics.KEYS);
        }

        void setText(CharSequence text) {
            label.setText(text);
            setContentDescription(text);
        }

        void setIcon(String drawableName) {
            Drawable drawable = drawableName == null || drawableName.isEmpty()
                    ? null : icon(getContext(), drawableName, buttonText(getContext(), kind));
            icon.setImageDrawable(drawable);
            icon.setVisibility(drawable == null ? GONE : VISIBLE);
        }

        @Override
        public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            setAlpha(enabled ? 1f : 0.42f);
        }

        @Override
        public CharSequence getAccessibilityClassName() {
            return Button.class.getName();
        }
    }

    static Action action(Context context, String drawableName, CharSequence text, Kind kind,
            View.OnClickListener listener) {
        return new Action(context, drawableName, text, kind, listener);
    }

    static ImageView iconButton(Context context, String drawableName, String description,
            Kind kind, View.OnClickListener listener) {
        ImageView view = new ImageView(context);
        view.setImageDrawable(icon(context, drawableName, textColor(context)));
        view.setScaleType(ImageView.ScaleType.CENTER);
        styleButton(context, view, kind, RADIUS_CONTROL);
        view.setContentDescription(description);
        view.setClickable(true);
        view.setFocusable(true);
        view.setOnClickListener(listener);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 44), dp(context, 44)));
        pressed(view);
        return view;
    }

    static ImageView back(Context context, View.OnClickListener listener) {
        return iconButton(context, "ic_back", "Back", Kind.TONAL, listener);
    }

    static ImageView more(Context context, String description, View.OnClickListener listener) {
        return iconButton(context, "ic_more", description, Kind.QUIET, listener);
    }

    static LinearLayout pair(Context context, View first, View second) {
        LinearLayout row = row(context);
        row.addView(first, weight());
        if (second != null) {
            LinearLayout.LayoutParams params = weight();
            params.leftMargin = dp(context, 10);
            row.addView(second, params);
        }
        return row;
    }

    static ProgressBar progress(Context context) {
        ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgressTintList(ColorStateList.valueOf(BANANA_DEEP));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(outline(context)));
        bar.setScaleY(1.6f);
        return bar;
    }

    /**
     * One settings / sheet row: Peanuts {@code pi_*} tile (or emoji fallback),
     * title, optional value, chevron or switch.
     */
    static final class Setting {
        final LinearLayout view;
        final TextView value;
        final TextView tile;
        Switch toggle;

        Setting(Context context, String iconOrEmoji, String title, View.OnClickListener listener) {
            view = row(context);
            view.setPadding(dp(context, 10), dp(context, 7), dp(context, 10), dp(context, 7));
            view.setMinimumHeight(dp(context, 52));
            view.setBackground(ripple(context, round(context, Color.TRANSPARENT, RADIUS_CONTROL, 0, 0)));
            view.setOnClickListener(Feel.row(listener));
            view.setClickable(true);
            view.setFocusable(true);
            view.setOnKeyListener(Haptics.KEYS);
            tile = text(context, iconOrEmoji == null ? "•" : iconOrEmoji, 18, textColor(context), 400);
            tile.setGravity(Gravity.CENTER);
            tile.setIncludeFontPadding(false);
            tile.setBackground(round(context, tonalSurface(context), 11, 0, 0));
            tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            view.addView(tile, new LinearLayout.LayoutParams(dp(context, 36), dp(context, 36)));
            Icons.tile(tile, iconOrEmoji);
            LinearLayout column = column(context);
            column.setPadding(dp(context, 14), 0, dp(context, SPACE_2), 0);
            TextView titleView = text(context, title, TEXT_BODY, textColor(context), 600);
            titleView.setSingleLine(true);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            column.addView(titleView);
            value = small(context, "");
            value.setMaxLines(2);
            value.setEllipsize(TextUtils.TruncateAt.END);
            value.setVisibility(View.GONE);
            column.addView(value);
            view.addView(column, weight());
        }

        Setting chevron(Context context) {
            ImageView chevron = new ImageView(context);
            Drawable drawable = icon(context, "ic_chevron", mutedColor(context));
            if (drawable != null) {
                chevron.setImageDrawable(drawable);
            }
            chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            view.addView(chevron, new LinearLayout.LayoutParams(dp(context, 20), dp(context, 20)));
            return this;
        }

        Setting toggle(Context context, boolean on,
                android.widget.CompoundButton.OnCheckedChangeListener listener) {
            toggle = new Switch(context);
            toggle.setChecked(on);
            toggle.setOnCheckedChangeListener((button, checked) -> {
                Feel.toggled(button, checked);
                if (listener != null) listener.onCheckedChanged(button, checked);
            });
            view.addView(toggle);
            return this;
        }

        Setting value(CharSequence text) {
            value.setText(text);
            value.setVisibility(text == null || text.length() == 0 ? View.GONE : View.VISIBLE);
            return this;
        }
    }

    static Setting setting(Context context, String emoji, String title,
            View.OnClickListener listener) {
        return new Setting(context, emoji, title, listener);
    }

    static final class Segmented extends LinearLayout {
        private final TextView[] items;
        private int selected;

        Segmented(Context context, String[] labels, int selectedIndex,
                java.util.function.IntConsumer pick) {
            super(context);
            setOrientation(HORIZONTAL);
            setBackground(round(context, tonalSurface(context), RADIUS_CONTROL, outline(context), 1));
            int pad = dp(context, 3);
            setPadding(pad, pad, pad, pad);
            items = new TextView[labels.length];
            for (int index = 0; index < labels.length; index++) {
                final int choice = index;
                TextView item = text(context, labels[index], 14, textColor(context), 700);
                item.setGravity(Gravity.CENTER);
                item.setSingleLine(true);
                item.setEllipsize(TextUtils.TruncateAt.END);
                item.setMinHeight(dp(context, 40));
                item.setPadding(dp(context, 10), 0, dp(context, 10), 0);
                item.setClickable(true);
                item.setFocusable(true);
                item.setOnClickListener(view -> {
                    if (choice != selected) {
                        select(choice);
                        pick.accept(choice);
                    }
                });
                items[index] = item;
                addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            }
            select(selectedIndex);
        }

        void select(int index) {
            selected = index;
            Context context = getContext();
            for (int i = 0; i < items.length; i++) {
                boolean on = i == index;
                items[i].setBackground(on
                        ? round(context, BANANA, 11, 0, 0)
                        : ripple(context, round(context, Color.TRANSPARENT, 11, 0, 0)));
                items[i].setTextColor(on ? ON_BANANA : mutedColor(context));
                items[i].setSelected(on);
            }
        }
    }

    static Segmented segmented(Context context, String[] labels, int selected,
            java.util.function.IntConsumer pick) {
        return new Segmented(context, labels, selected, pick);
    }

    /** Controller / system Back (Peanuts {@code PadFocus.isBack}). */
    static boolean isBack(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_BUTTON_B || keyCode == KeyEvent.KEYCODE_BACK;
    }

    /**
     * Down-time of a B/Back key press a dialog already consumed. Gamepad B can
     * also reach {@code Activity.dispatchKeyEvent}; the launcher skips
     * {@code navigateUp} for the same press so the page behind the dialog stays.
     */
    private static long consumedBackDownTime = -1L;

    /** True when a dialog already handled this Back/B key press. */
    static boolean backConsumedByDialog(KeyEvent event) {
        return event != null && event.getDownTime() == consumedBackDownTime;
    }

    static void markBackConsumed(KeyEvent event) {
        if (event != null) consumedBackDownTime = event.getDownTime();
    }

    /**
     * B / Back cancel a dialog on release, like peanuts {@code PadFocus.Builder}.
     * Safe to call more than once; replaces any prior {@code OnKeyListener}.
     */
    static void bindControllerBack(AlertDialog dialog) {
        if (dialog == null) return;
        dialog.setOnKeyListener((d, keyCode, event) -> {
            if (!isBack(keyCode)) return false;
            markBackConsumed(event);
            if (event.getAction() == KeyEvent.ACTION_UP) d.cancel();
            return true;
        });
    }

    /**
     * Theme for dialogs even when the host activity is not {@code Theme.Pocket}
     * (NativeActivity {@code Game} uses fullscreen system chrome). Ensures
     * Orchard Mist {@code Theme.Pocket.Dialog} wraps the sheet, not the old
     * Material/system alert look around PocketUi cards.
     */
    static Context dialogContext(Context context) {
        if (context == null) return null;
        int theme = context.getResources().getIdentifier(
                "Theme.Pocket", "style", context.getPackageName());
        if (theme == 0) return context;
        return new ContextThemeWrapper(context, theme);
    }

    /**
     * AlertDialog builder that always installs B / Back → cancel (peanuts PadFocus).
     * Prefer this over {@code new AlertDialog.Builder} in the launcher and game UI.
     */
    static final class DialogBuilder extends AlertDialog.Builder {
        DialogBuilder(Context context) {
            super(dialogContext(context));
        }

        @Override public AlertDialog create() {
            AlertDialog dialog = super.create();
            bindControllerBack(dialog);
            return dialog;
        }

        @Override public AlertDialog show() {
            AlertDialog dialog = create();
            // Apply mist chrome after buttons exist; callers using create() +
            // setOnShowListener should call applyDialogChrome themselves.
            dialog.setOnShowListener(ignored -> applyDialogChrome(dialog));
            dialog.show();
            return dialog;
        }
    }

    static DialogBuilder dialog(Context context) {
        return new DialogBuilder(context);
    }

    /**
     * After show: mist card window, apricot primary buttons, muted cancel.
     * Call from any custom {@code OnShowListener} (create → setOnShow → show).
     */
    static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        Context context = dialog.getContext();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(
                    round(context, surface(context), RADIUS_LIST, outline(context), 1));
        }
        int titleId = context.getResources().getIdentifier("alertTitle", "id", "android");
        if (titleId != 0) {
            View title = dialog.findViewById(titleId);
            if (title instanceof TextView) {
                TextView titleView = (TextView) title;
                titleView.setTextColor(textColor(context));
                titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            }
        }
        Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positive != null) positive.setTextColor(accentColor(context));
        Button negative = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (negative != null) negative.setTextColor(mutedColor(context));
        Button neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (neutral != null) neutral.setTextColor(mutedColor(context));
    }

    /** Chains mist chrome with a caller OnShowListener (in-game sheets). */
    static void onShow(AlertDialog dialog, android.content.DialogInterface.OnShowListener extra) {
        dialog.setOnShowListener(shown -> {
            applyDialogChrome(dialog);
            if (extra != null) extra.onShow(shown);
        });
    }

    static AlertDialog.Builder sheet(Activity activity, CharSequence title, View content) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        padDialog(content);
        scroll.addView(content);
        // Page / cards already mist-coloured; keep sheet body on the same surface.
        scroll.setBackgroundColor(background(activity));
        return dialog(activity).setTitle(title).setView(scroll);
    }

    /**
     * Single-choice picker as Orchard Mist rows (not the stock AlertDialog list).
     * Used by the in-game pause sheet so choice dialogs match list cards.
     */
    interface ChoicePick {
        void onChosen(int index);
    }

    static void choose(Activity activity, CharSequence title, String[] labels, int selected,
            ChoicePick pick) {
        choose(activity, title, null, labels, selected, pick);
    }

    static void choose(Activity activity, CharSequence title, CharSequence message,
            String[] labels, int selected, ChoicePick pick) {
        LinearLayout page = page(activity);
        // sheet() already sets the dialog title; skip a matching in-page heading.
        if (message != null && message.length() > 0) {
            page.addView(small(activity, message));
        }
        LinearLayout card = listCard(activity);
        final AlertDialog[] open = {null};
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            boolean on = index == selected;
            Setting row = setting(activity, on ? "check" : "settings", labels[i], view -> {
                MenuFeel.select(view);
                if (open[0] != null) open[0].dismiss();
                if (pick != null) pick.onChosen(index);
            }).chevron(activity);
            if (on) row.value("Selected");
            card.addView(row.view);
        }
        page.addView(card, gapTop(activity, SPACE_2));
        AlertDialog dialog = sheet(activity, title, page)
                .setNegativeButton("Cancel", null)
                .create();
        open[0] = dialog;
        onShow(dialog, ignored -> MenuFeel.open(page));
        dialog.show();
    }

    /** Label with a middle-dot separator, matching peanuts {@code PUi.joined}. */
    static String joined(String first, String second) {
        if (second == null || second.isEmpty()) return first == null ? "" : first;
        if (first == null || first.isEmpty()) return second;
        return first + " · " + second;
    }

    /**
     * Search field for sheet dialogs: search action, no landscape extract UI
     * (keyboard stays beside content instead of going full-screen).
     */
    static EditText searchField(Context context, String hint, String initial) {
        EditText field = new EditText(context);
        field.setSingleLine(true);
        field.setTextColor(textColor(context));
        field.setHintTextColor(mutedColor(context));
        field.setHint(hint);
        field.setContentDescription(hint);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        padField(field);
        field.setBackground(round(context, tonalSurfaceColor(context),
                RADIUS_CONTROL, outlineColor(context), 1));
        field.setMinHeight(dp(context, CONTROL_MIN));
        String text = initial == null ? "" : initial;
        field.setText(text);
        field.setSelection(text.length());
        return field;
    }

    /** Soft keyboard visible and resized; B / Back dismisses like peanuts sheets. */
    static void prepareSearchSheet(AlertDialog dialog, EditText field) {
        bindControllerBack(dialog);
        dialog.setOnShowListener(ignored -> {
            Window window = dialog.getWindow();
            if (window != null) {
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                        | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
            field.requestFocus();
            InputMethodManager input = (InputMethodManager) field.getContext()
                    .getSystemService(Context.INPUT_METHOD_SERVICE);
            if (input != null) input.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    /** Hide the IME when the search key / Enter is pressed so results stay visible. */
    static void hideImeOnSearch(EditText field) {
        field.setOnEditorActionListener((view, actionId, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId != EditorInfo.IME_ACTION_SEARCH && !enter) return false;
            InputMethodManager input = (InputMethodManager) view.getContext()
                    .getSystemService(Context.INPUT_METHOD_SERVICE);
            if (input != null) input.hideSoftInputFromWindow(view.getWindowToken(), 0);
            return true;
        });
    }

    static Activity activityOf(Context context) {
        if (context instanceof Activity) return (Activity) context;
        throw new IllegalArgumentException("expected Activity context");
    }

    static void confirmDanger(Activity activity, String title, CharSequence message,
            String yes, Runnable action) {
        AlertDialog dialog = dialog(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(yes, (ignored, which) -> action.run())
                .setNegativeButton("Cancel", null)
                .create();
        onShow(dialog, ignored -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (positive != null) positive.setTextColor(dangerColor(activity));
            Button negative = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (negative != null) negative.requestFocus();
        });
        dialog.show();
    }

    static Drawable icon(Context context, String drawableName, int color) {
        int id = context.getResources().getIdentifier(drawableName, "drawable",
                context.getPackageName());
        if (id == 0) return null;
        Drawable drawable = context.getDrawable(id);
        if (drawable == null) return null;
        drawable = drawable.mutate();
        drawable.setTint(color);
        return drawable;
    }

    static int surfaceColor(Context context) {
        return surface(context);
    }

    static int tonalSurfaceColor(Context context) {
        return tonalSurface(context);
    }

    static int outlineColor(Context context) {
        return outline(context);
    }

    static int accentColor(Context context) {
        return isDark(context) ? DARK_ACCENT : ACCENT;
    }

    static int bananaColor() {
        return BANANA;
    }

    static int bananaDeepColor() {
        return BANANA_DEEP;
    }

    static int onBananaColor() {
        return ON_BANANA;
    }

    static int leafColor(Context context) {
        return isDark(context) ? DARK_LEAF : LEAF;
    }

    static int dangerColor(Context context) {
        return isDark(context) ? DARK_DANGER : DANGER;
    }

    static int warnTint(Context context) {
        return isDark(context) ? DARK_WARN_TINT : WARN_TINT;
    }

    static int background(Context context) {
        return isDark(context) ? DARK_BG : BG;
    }

    static int textColor(Context context) {
        return isDark(context) ? DARK_TEXT : TEXT;
    }

    static int mutedColor(Context context) {
        return isDark(context) ? DARK_TEXT_2 : TEXT_2;
    }

    static int focusColor(Context context) {
        return isDark(context) ? DARK_ACCENT : ACCENT;
    }

    static Drawable round(Context context, int fill, float radiusDp, int strokeColor,
            float strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(context, radiusDp));
        if (strokeDp > 0) {
            drawable.setStroke(dp(context, strokeDp), strokeColor);
        }
        return drawable;
    }

    static Drawable ripple(Context context, Drawable content) {
        GradientDrawable shape = content instanceof GradientDrawable
                ? (GradientDrawable) content
                : (GradientDrawable) round(context, Color.BLACK, RADIUS_CONTROL, 0, 0);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.BLACK);
        mask.setCornerRadius(shape.getCornerRadius());
        return new RippleDrawable(ColorStateList.valueOf(0x33FF6B35), content, mask);
    }

    static void enter(View view) {
        enter(view, 0);
    }

    static void enter(View view, long delayMillis) {
        view.animate().cancel();
        if (!animationsEnabled()) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            return;
        }
        view.setAlpha(0f);
        view.setTranslationY(dp(view.getContext(), SPACE_2));
        view.animate().alpha(1f).translationY(0f).setStartDelay(Math.max(0, delayMillis))
                .setDuration(190)
                .setInterpolator(new AccelerateDecelerateInterpolator()).start();
    }

    static void pressed(final View view) {
        view.setFocusable(true);
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View target, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    scale(target, 0.98f);
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    scale(target, 1f);
                }
                return false;
            }
        });
    }

    private static void scale(View view, float value) {
        view.animate().cancel();
        if (animationsEnabled()) {
            view.animate().scaleX(value).scaleY(value).setDuration(90)
                    .setInterpolator(new AccelerateDecelerateInterpolator()).start();
        } else {
            view.setScaleX(value);
            view.setScaleY(value);
        }
    }

    static TextView text(Context context, CharSequence value, float size, int color,
            int weight) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setTypeface(face(weight));
        view.setLineSpacing(0, 1.1f);
        return view;
    }

    private static LinearLayout column(Context context) {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private static void styleButton(Context context, View view, Kind kind, float radiusDp) {
        int fill;
        int stroke = 0;
        float strokeDp = 0f;
        switch (kind) {
            case PRIMARY:
                fill = BANANA;
                break;
            case TONAL:
                fill = tonalSurface(context);
                break;
            case SOFT:
                fill = Color.TRANSPARENT;
                stroke = outline(context);
                strokeDp = 1.5f;
                break;
            case DANGER:
                fill = isDark(context) ? DARK_DANGER_TINT : DANGER_TINT;
                break;
            case QUIET:
            default:
                fill = Color.TRANSPARENT;
                break;
        }
        view.setBackground(ripple(context, round(context, fill, radiusDp, stroke, strokeDp)));
    }

    private static int buttonText(Context context, Kind kind) {
        switch (kind) {
            case PRIMARY:
                return ON_BANANA;
            case DANGER:
                return dangerColor(context);
            case QUIET:
                return accentColor(context);
            default:
                return textColor(context);
        }
    }

    private static int surface(Context context) {
        return isDark(context) ? DARK_CARD : CARD;
    }

    private static int tonalSurface(Context context) {
        return isDark(context) ? DARK_TINT : TINT;
    }

    private static int outline(Context context) {
        return isDark(context) ? DARK_STROKE : CARD_STROKE;
    }

    private static boolean isDark(Context context) {
        int mode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    private static boolean animationsEnabled() {
        return ValueAnimator.areAnimatorsEnabled();
    }
}
