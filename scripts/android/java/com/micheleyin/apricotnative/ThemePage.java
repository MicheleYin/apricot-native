package com.micheleyin.apricotnative;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Settings › App › Theme: pick Classic / Black / Paper / Contours / Game art / Custom.
 */
public final class ThemePage extends Activity {
    static final int REQUEST = 87;
    private static final String CHANGED = "changed";

    static void open(Activity a) {
        a.startActivityForResult(new Intent(a, ThemePage.class), REQUEST);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Themes.apply(this);
        if (getIntent().getBooleanExtra(CHANGED, false)) {
            setResult(RESULT_OK);
        }
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(PocketUi.background(this));
        BananaBackgroundView wallpaper = new BananaBackgroundView(this);
        wallpaper.setRunning(true);
        frame.addView(wallpaper, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = PocketUi.page(this);
        scroll.addView(page);
        frame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(frame);

        page.addView(PocketUi.header(this, PocketUi.back(this, v -> finish()),
                "Theme", "The background and the colours. Games never change.", null));
        String now = Themes.current(this);
        for (String k : ThemeIds.ALL) {
            page.addView(card(k, k.equals(now)),
                    PocketUi.gapTop(this, PocketUi.SPACE_2));
        }
        if (ThemeIds.CUSTOM.equals(now)) {
            page.addView(PocketUi.section(this, "Custom"),
                    PocketUi.gapTop(this, PocketUi.SECTION_GAP));
            page.addView(customPanel(), PocketUi.gapTop(this, PocketUi.SPACE_2));
        }
        page.addView(PocketUi.small(this,
                "A tap uses the theme at once. Classic is Orchard Mist."),
                PocketUi.gapTop(this, PocketUi.GAP));
        if (getWindow() != null) PadFocus.watch(getWindow());
    }

    private View card(String k, boolean inUse) {
        LinearLayout card = PocketUi.card(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        Preview preview = new Preview(this, k);
        preview.setMinimumHeight(PocketUi.dp(this, 72));
        LinearLayout.LayoutParams picLp = new LinearLayout.LayoutParams(
                PocketUi.dp(this, 96), PocketUi.dp(this, 72));
        card.addView(preview, picLp);
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(PocketUi.dp(this, PocketUi.SPACE_2), 0, 0, 0);
        TextView title = PocketUi.heading(this, Themes.name(k));
        if (inUse) {
            title.setText(Themes.name(k) + "  ✓");
        }
        words.addView(title);
        words.addView(PocketUi.small(this, Themes.line(k)),
                PocketUi.gapTop(this, PocketUi.SPACE_1));
        card.addView(words, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(Themes.name(k) + (inUse ? ", in use" : ""));
        card.setOnClickListener(v -> use(k));
        PocketUi.pressed(card);
        return card;
    }

    private View customPanel() {
        LinearLayout box = PocketUi.listCard(this);
        box.addView(PocketUi.small(this, "Ground"));
        LinearLayout grounds = PocketUi.row(this);
        for (String g : CustomTheme.GROUNDS) {
            boolean on = g.equals(CustomTheme.ground(this));
            View chip = PocketUi.filterButton(this, CustomTheme.style(g), on, v -> {
                CustomTheme.ground(this, g);
                Themes.apply(this);
                again(true);
            });
            grounds.addView(chip, PocketUi.wrap());
        }
        box.addView(grounds, PocketUi.gapTop(this, PocketUi.SPACE_2));
        box.addView(PocketUi.small(this, "Accent"),
                PocketUi.gapTop(this, PocketUi.GAP));
        LinearLayout accents = PocketUi.row(this);
        accents.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < CustomTheme.ACCENTS.length; i++) {
            String a = CustomTheme.ACCENTS[i];
            boolean on = a.equals(CustomTheme.accent(this));
            View swatch = new View(this);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(CustomTheme.ACCENT_COLOURS[i]);
            if (on) bg.setStroke(PocketUi.dp(this, 2), PocketUi.textColor(this));
            swatch.setBackground(bg);
            swatch.setContentDescription(a);
            swatch.setClickable(true);
            swatch.setFocusable(true);
            final String accent = a;
            swatch.setOnClickListener(v -> {
                CustomTheme.accent(this, accent);
                Themes.apply(this);
                again(true);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    PocketUi.dp(this, 28), PocketUi.dp(this, 28));
            lp.setMargins(0, 0, PocketUi.dp(this, 6), 0);
            accents.addView(swatch, lp);
        }
        box.addView(accents, PocketUi.gapTop(this, PocketUi.SPACE_2));
        box.addView(PocketUi.small(this, "Colour"),
                PocketUi.gapTop(this, PocketUi.GAP));
        LinearLayout colours = PocketUi.row(this);
        for (int colour : CustomTheme.COLOURS) {
            View swatch = new View(this);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(PocketUi.dp(this, 8));
            bg.setColor(colour);
            if (colour == CustomTheme.colour(this)) {
                bg.setStroke(PocketUi.dp(this, 2), PocketUi.textColor(this));
            }
            swatch.setBackground(bg);
            swatch.setClickable(true);
            swatch.setFocusable(true);
            final int c = colour;
            swatch.setOnClickListener(v -> {
                CustomTheme.colour(this, c);
                again(true);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    PocketUi.dp(this, 36), PocketUi.dp(this, 28));
            lp.setMargins(0, 0, PocketUi.dp(this, 6), 0);
            colours.addView(swatch, lp);
        }
        box.addView(colours, PocketUi.gapTop(this, PocketUi.SPACE_2));
        box.addView(PocketUi.small(this, "Dim"),
                PocketUi.gapTop(this, PocketUi.GAP));
        SeekBar dim = new SeekBar(this);
        dim.setMax(95);
        dim.setProgress(Math.round(CustomTheme.dim(this) * 100));
        dim.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) CustomTheme.dim(ThemePage.this, p / 100f);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                Backdrop.redraw();
            }
        });
        box.addView(dim, PocketUi.gapTop(this, PocketUi.SPACE_2));
        return box;
    }

    private void use(String k) {
        if (!k.equals(Themes.current(this))) {
            Themes.choose(this, k);
            again(true);
            return;
        }
        if (ThemeIds.CUSTOM.equals(k)) again(false);
    }

    private void again(boolean changed) {
        Intent next = new Intent(this, ThemePage.class);
        next.putExtra(CHANGED, changed || getIntent().getBooleanExtra(CHANGED, false));
        startActivity(next);
        finish();
    }

    /** Mini wallpaper preview for one theme key. */
    private static final class Preview extends View {
        private final String key;
        private final Resources.Theme previewTheme;

        Preview(Context context, String key) {
            super(context);
            this.key = key;
            previewTheme = context.getResources().newTheme();
            previewTheme.setTo(context.getTheme());
            int colors = Themes.id(context, "ApricotColors." + ThemeIds.styleName(key), "style");
            if (colors != 0) previewTheme.applyStyle(colors, true);
            GradientDrawable clip = new GradientDrawable();
            clip.setCornerRadius(PocketUi.dp(context, 12));
            clip.setColor(ThemeIds.colour(ThemeIds.Role.BG, key, false));
            setBackground(clip);
            setClipToOutline(true);
            Backdrop.watch(this);
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            float d = getResources().getDisplayMetrics().density;
            if (ThemeIds.CLASSIC.equals(key)) {
                canvas.drawColor(ThemeIds.colour(ThemeIds.Role.BG, key, false));
                return;
            }
            Backdrop.paint(canvas, getContext(), key, 0, 0, w / d, h / d, w / d, h / d, d, 0);
        }
    }
}
