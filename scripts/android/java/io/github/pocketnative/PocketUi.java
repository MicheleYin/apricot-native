package io.github.pocketnative;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

final class PocketUi {
    enum Kind { PRIMARY, TONAL, SOFT, DANGER, QUIET }

    /** 4 dp steps for margins and padding. */
    static final int SPACE_1 = 4;
    static final int SPACE_2 = 8;
    static final int SPACE_3 = 12;
    static final int SPACE_4 = 16;
    static final int SPACE_5 = 20;
    static final int SPACE_6 = 24;
    static final int SPACE_8 = 32;

    /** Slightly tighter type scale so lists and forms fit more on handheld screens. */
    static final float TEXT_TITLE = 22f;
    static final float TEXT_HEADING = 18f;
    static final float TEXT_BODY = 15f;
    static final float TEXT_SMALL = 13f;
    static final float TEXT_CAPTION = 11f;
    static final float TEXT_BUTTON = 15f;

    static final int CONTROL_MIN = 48;
    static final int RADIUS_CARD = 18;
    static final int RADIUS_LIST = 14;
    static final int RADIUS_CONTROL = 14;
    static final int RADIUS_CHIP = 20;

    private static final int CREAM = 0xFFFFF8EE;
    private static final int SURFACE = 0xFFFFFCF7;
    private static final int SURFACE_TONAL = 0xFFF4E7D1;
    private static final int INK = 0xFF38291D;
    private static final int MUTED = 0xFF735D4A;
    private static final int GOLD = 0xFFC78B2B;
    private static final int FOCUS = 0xFF8A5412;
    private static final int DARK_BACKGROUND = 0xFF191511;
    private static final int DARK_SURFACE = 0xFF282119;
    private static final int DARK_SURFACE_TONAL = 0xFF3B3022;
    private static final int DARK_INK = 0xFFFFF3E2;
    private static final int DARK_MUTED = 0xFFD0BCA2;
    private static final int DARK_GOLD = 0xFFFFC45C;
    private static final int DARK_FOCUS = 0xFFFFD27A;
    private static final int DANGER = 0xFFB63D32;
    private static final int DARK_DANGER = 0xFFC7463B;

    private PocketUi() {
    }

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static LinearLayout page(Context context) {
        LinearLayout view = column(context);
        padPage(view);
        return view;
    }

    /** Comfortable page inset: 20 dp sides, 16 dp top/bottom. */
    static void padPage(View view) {
        Context context = view.getContext();
        view.setPadding(dp(context, SPACE_5), dp(context, SPACE_4),
                dp(context, SPACE_5), dp(context, SPACE_4));
    }

    /** Toolbar / app-bar inset aligned with page sides. */
    static void padToolbar(View view) {
        Context context = view.getContext();
        view.setPadding(dp(context, SPACE_5), dp(context, SPACE_3),
                dp(context, SPACE_5), dp(context, SPACE_3));
    }

    /** Single-line search / text field horizontal inset. */
    static void padField(EditText field) {
        Context context = field.getContext();
        field.setPadding(dp(context, SPACE_4), 0, dp(context, SPACE_4), 0);
    }

    /** Dialog / sheet content inset. */
    static void padDialog(View view) {
        Context context = view.getContext();
        view.setPadding(dp(context, SPACE_6), dp(context, SPACE_4),
                dp(context, SPACE_6), dp(context, SPACE_4));
    }

    static LinearLayout card(Context context) {
        LinearLayout view = column(context);
        view.setBackground(round(context, surface(context), RADIUS_CARD, outline(context), 1));
        view.setPadding(dp(context, SPACE_4), dp(context, SPACE_4),
                dp(context, SPACE_4), dp(context, SPACE_4));
        view.setElevation(dp(context, 2));
        return view;
    }

    static LinearLayout listCard(Context context) {
        LinearLayout view = column(context);
        view.setBackground(round(context, surface(context), RADIUS_LIST, outline(context), 1));
        view.setPadding(dp(context, SPACE_4), dp(context, SPACE_3),
                dp(context, SPACE_4), dp(context, SPACE_3));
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

    static TextView title(Context context, CharSequence text) {
        TextView view = text(context, text, TEXT_TITLE, textColor(context), true);
        view.setTypeface(android.graphics.Typeface.create(
                "sans-serif-rounded", android.graphics.Typeface.BOLD));
        return view;
    }

    static TextView heading(Context context, CharSequence text) {
        return text(context, text, TEXT_HEADING, textColor(context), true);
    }

    static TextView body(Context context, CharSequence text) {
        return text(context, text, TEXT_BODY, textColor(context), false);
    }

    static TextView small(Context context, CharSequence text) {
        return text(context, text, TEXT_SMALL, mutedColor(context), false);
    }

    static TextView label(Context context, CharSequence text) {
        return text(context, text, TEXT_SMALL, textColor(context), true);
    }

    static TextView caption(Context context, CharSequence text) {
        return text(context, text, TEXT_CAPTION, mutedColor(context), false);
    }

    static TextView chip(Context context, CharSequence text) {
        TextView view = text(context, text, TEXT_SMALL, textColor(context), true);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(context, 32));
        view.setPadding(dp(context, SPACE_3), dp(context, SPACE_1),
                dp(context, SPACE_3), dp(context, SPACE_1));
        view.setBackground(round(context, tonalSurface(context), RADIUS_CHIP, outline(context), 1));
        return view;
    }

    static TextView chip(Context context, CharSequence text, boolean selected,
            View.OnClickListener listener) {
        TextView view = chip(context, text);
        view.setMinHeight(dp(context, CONTROL_MIN));
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] { android.R.attr.state_focused },
                round(context, tonalSurface(context), RADIUS_CHIP, focusColor(context), 2));
        states.addState(new int[] { android.R.attr.state_selected },
                round(context, tonalSurface(context), RADIUS_CHIP, focusColor(context), 1));
        states.addState(new int[0], round(context, surface(context), RADIUS_CHIP, outline(context), 1));
        view.setBackground(ripple(context, states));
        view.setSelected(selected);
        view.setFocusable(true);
        view.setClickable(true);
        view.setOnClickListener(listener);
        return view;
    }

    static Button button(Context context, CharSequence text, Kind kind, View.OnClickListener listener) {
        Button view = new Button(context);
        int fill = buttonFill(context, kind);
        int textColor = buttonText(context, kind);
        Drawable normal = round(context, fill, RADIUS_CONTROL, outline(context), 1);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] { -android.R.attr.state_enabled },
                round(context, surface(context), RADIUS_CONTROL, outline(context), 1));
        states.addState(new int[] { android.R.attr.state_focused },
                round(context, fill, RADIUS_CONTROL, focusColor(context), 2));
        states.addState(new int[0], normal);
        view.setText(text);
        view.setTextColor(new ColorStateList(
                new int[][] {
                        new int[] { -android.R.attr.state_enabled },
                        new int[0]
                },
                new int[] { mutedColor(context), textColor }));
        view.setTextSize(TEXT_BUTTON);
        view.setAllCaps(false);
        view.setGravity(Gravity.CENTER);
        view.setMinWidth(dp(context, CONTROL_MIN));
        view.setMinHeight(dp(context, CONTROL_MIN));
        view.setMinimumHeight(dp(context, CONTROL_MIN));
        view.setPadding(dp(context, SPACE_4), dp(context, SPACE_2),
                dp(context, SPACE_4), dp(context, SPACE_2));
        view.setBackground(ripple(context, states));
        view.setFocusable(true);
        view.setClickable(true);
        view.setOnClickListener(listener);
        pressed(view);
        return view;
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
        return isDark(context) ? DARK_GOLD : GOLD;
    }

    static int dangerColor(Context context) {
        return isDark(context) ? DARK_DANGER : DANGER;
    }

    static int background(Context context) {
        return isDark(context) ? DARK_BACKGROUND : CREAM;
    }

    static int textColor(Context context) {
        return isDark(context) ? DARK_INK : INK;
    }

    static int mutedColor(Context context) {
        return isDark(context) ? DARK_MUTED : MUTED;
    }

    static Drawable round(Context context, int fill, float radiusDp, int strokeColor, float strokeDp) {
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
        int color = isDark(context) ? 0x55FFD27A : 0x337A4B16;
        return new RippleDrawable(ColorStateList.valueOf(color), content, null);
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

    private static TextView text(Context context, CharSequence value, float size, int color, boolean medium) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        if (medium) {
            view.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        }
        return view;
    }

    private static LinearLayout column(Context context) {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private static int buttonFill(Context context, Kind kind) {
        boolean dark = isDark(context);
        switch (kind) {
            case PRIMARY:
                return dark ? DARK_GOLD : GOLD;
            case TONAL:
                return tonalSurface(context);
            case SOFT:
                return dark ? DARK_SURFACE : 0xFFFAF0DF;
            case DANGER:
                return dark ? DARK_DANGER : DANGER;
            case QUIET:
            default:
                return surface(context);
        }
    }

    private static int buttonText(Context context, Kind kind) {
        if (kind == Kind.DANGER) {
            return Color.WHITE;
        }
        if (kind == Kind.PRIMARY && isDark(context)) {
            return DARK_BACKGROUND;
        }
        return textColor(context);
    }

    private static int surface(Context context) {
        return isDark(context) ? DARK_SURFACE : SURFACE;
    }

    private static int tonalSurface(Context context) {
        return isDark(context) ? DARK_SURFACE_TONAL : SURFACE_TONAL;
    }

    private static int outline(Context context) {
        return isDark(context) ? 0xFF594936 : 0xFFE7D6BD;
    }

    static int focusColor(Context context) {
        return isDark(context) ? DARK_FOCUS : FOCUS;
    }

    private static boolean isDark(Context context) {
        int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    private static boolean animationsEnabled() {
        return ValueAnimator.areAnimatorsEnabled();
    }
}
