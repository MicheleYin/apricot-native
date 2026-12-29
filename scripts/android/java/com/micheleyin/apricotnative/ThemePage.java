package com.micheleyin.apricotnative;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Space;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import java.io.IOException;
import java.io.InputStream;

/**
 * Settings › App › Theme: choose a palette and its launcher background.
 */
public final class ThemePage extends Activity {
    static final int REQUEST = 87;
    private static final int PICK_PICTURE = 88;
    private static final String CHANGED = "changed";
    private boolean changedTheme;

    static void open(Activity a) {
        a.startActivityForResult(new Intent(a, ThemePage.class), REQUEST);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setDecorFitsSystemWindows(false);
        Themes.apply(this);
        changedTheme = saved == null
                ? getIntent().getBooleanExtra(CHANGED, false)
                : saved.getBoolean(CHANGED, false);
        if (changedTheme) {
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
        scroll.setClipToPadding(false);
        LinearLayout page = PocketUi.page(this);
        page.setPadding(0, 0, 0, 0);
        scroll.addView(page);
        frame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View statusScrim = new View(this);
        statusScrim.setBackgroundColor((PocketUi.background(this) & 0x00FFFFFF)
                | 0xEE000000);
        frame.addView(statusScrim,
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            int width = getResources().getDisplayMetrics().widthPixels;
            int gutter = PocketUi.dp(this,
                    getResources().getConfiguration().screenWidthDp < 360
                            ? PocketUi.SPACE_4 : PocketUi.SPACE_5);
            int side = Math.max(gutter,
                    (width - safe.left - safe.right - PocketUi.dp(this, 900)) / 2);
            view.setPadding(side + safe.left, safe.top + PocketUi.dp(this, PocketUi.PAGE_TOP),
                    side + safe.right, safe.bottom + PocketUi.dp(this, PocketUi.PAGE_BOTTOM));
            ViewGroup.LayoutParams scrimParams = statusScrim.getLayoutParams();
            if (scrimParams.height != safe.top) {
                scrimParams.height = safe.top;
                statusScrim.requestLayout();
            }
            return insets;
        });
        setContentView(frame);
        SystemBars.watch(this);
        frame.requestApplyInsets();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::finish);
        }

        page.addView(PocketUi.header(this, PocketUi.back(this, v -> finish()),
                "Theme", "The background and the colours. Games never change.", null));
        String now = Themes.current(this);
        int contentWidth = LibraryCovers.contentWidthDp(
                getResources().getConfiguration().screenWidthDp);
        int cols = HomeViews.columnsForWidth(contentWidth, 270, 12, 4);
        boolean across = cols > 1;
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        View selected = null;
        int index = 0;
        int margin = PocketUi.dp(this, 6);
        for (String k : ThemeIds.ALL) {
            if (index % cols == 0) {
                row = PocketUi.row(this);
                row.setGravity(Gravity.TOP);
                // Cards on the same row share a height, same as Settings and the game area hub.
                row.setBaselineAligned(false);
                grid.addView(row);
            }
            boolean inUse = k.equals(now);
            View themeCard = card(k, inUse, across);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            lp.setMargins(margin, margin, margin, margin);
            row.addView(themeCard, lp);
            if (inUse) selected = themeCard;
            index++;
        }
        int trailing = index % cols;
        if (trailing != 0 && row != null) {
            for (int i = trailing; i < cols; i++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                lp.setMargins(margin, margin, margin, margin);
                row.addView(new Space(this), lp);
            }
        }
        page.addView(grid, PocketUi.gapTop(this, PocketUi.SPACE_2));
        if (selected != null) selected.setFocusedByDefault(true);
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

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        finish();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (PocketUi.isBack(event.getKeyCode())) {
            if (event.getAction() == KeyEvent.ACTION_UP && event.getRepeatCount() == 0) {
                finish();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        out.putBoolean(CHANGED, changedTheme);
        super.onSaveInstanceState(out);
    }

    private View card(String k, boolean inUse, boolean across) {
        LinearLayout card = PocketUi.card(this);
        card.setOrientation(across ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        card.setPadding(0, 0, 0, 0);
        card.setClipToOutline(true);
        Preview preview = new Preview(this, k);
        preview.setMinimumHeight(PocketUi.dp(this, 112));
        FrameLayout picture = new FrameLayout(this);
        picture.addView(preview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (inUse && across) {
            FrameLayout.LayoutParams markParams = new FrameLayout.LayoutParams(
                    PocketUi.dp(this, 22), PocketUi.dp(this, 22), Gravity.TOP | Gravity.END);
            markParams.setMargins(0, PocketUi.dp(this, 8), PocketUi.dp(this, 8), 0);
            picture.addView(readyMark(), markParams);
        }
        if (across) {
            card.addView(picture, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 0.65f));
        } else {
            card.addView(picture, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(this, 104)));
        }
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        if (across) words.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleRow = PocketUi.row(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setPadding(PocketUi.dp(this, 12), PocketUi.dp(this, across ? 0 : 9),
                PocketUi.dp(this, across ? 10 : 12), PocketUi.dp(this, across ? 4 : 10));
        TextView title = PocketUi.text(this, Themes.name(k), 15,
                PocketUi.textColor(this), 700);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleRow.addView(title, PocketUi.weight());
        if (inUse && !across) {
            titleRow.addView(readyMark(), new LinearLayout.LayoutParams(
                    PocketUi.dp(this, 20), PocketUi.dp(this, 20)));
        }
        words.addView(titleRow);
        TextView line = PocketUi.small(this, Themes.line(k));
        line.setPadding(PocketUi.dp(this, 12), 0,
                PocketUi.dp(this, across ? 10 : 12), PocketUi.dp(this, across ? 0 : 12));
        words.addView(line);
        card.addView(words, across ? new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 0.35f)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(Themes.name(k) + (inUse ? ", in use" : ""));
        card.setOnClickListener(v -> use(k));
        PocketUi.pressed(card);
        return card;
    }

    private View readyMark() {
        return new View(this) {
            private final android.graphics.Paint paint =
                    new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Path check = new android.graphics.Path();

            @Override
            protected void onDraw(Canvas canvas) {
                float width = getWidth(), height = getHeight();
                paint.setStyle(android.graphics.Paint.Style.FILL);
                paint.setColor(PocketUi.leafColor(ThemePage.this));
                canvas.drawCircle(width / 2, height / 2, Math.min(width, height) / 2, paint);
                check.reset();
                check.moveTo(width * 0.28f, height * 0.52f);
                check.lineTo(width * 0.44f, height * 0.68f);
                check.lineTo(width * 0.73f, height * 0.36f);
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(width * 0.12f);
                paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
                paint.setColor(PocketUi.col(ThemePage.this, ThemeIds.Role.ON_LEAF));
                canvas.drawPath(check, paint);
            }
        };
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
        box.addView(PocketUi.small(this, "Background"),
                PocketUi.gapTop(this, PocketUi.GAP));
        LinearLayout backgrounds = PocketUi.row(this);
        backgrounds.addView(PocketUi.filterButton(this, "Colour",
                !CustomTheme.pictureMode(this), v -> useBackground(false)), PocketUi.wrap());
        backgrounds.addView(PocketUi.filterButton(this, "Picture",
                CustomTheme.pictureMode(this), v -> useBackground(true)), PocketUi.wrap());
        box.addView(backgrounds, PocketUi.gapTop(this, PocketUi.SPACE_2));
        box.addView(PocketUi.small(this, CustomTheme.hasPicture(this)
                        ? "Your picture is saved on this device."
                        : "Choose a picture from this device."),
                PocketUi.gapTop(this, PocketUi.SPACE_1));
        box.addView(PocketUi.button(this, "Choose picture", PocketUi.Kind.TONAL,
                        v -> choosePicture()),
                PocketUi.gapTop(this, PocketUi.SPACE_2));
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

    private void useBackground(boolean picture) {
        if (picture && !CustomTheme.hasPicture(this)) {
            choosePicture();
            return;
        }
        if (picture != CustomTheme.pictureMode(this)) {
            CustomTheme.pictureMode(this, picture);
            again(true);
        }
    }

    private void choosePicture() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("image/*");
        startActivityForResult(pick, PICK_PICTURE);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_PICTURE || result != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        new Thread(() -> {
            String error = null;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("The picture could not be opened");
                CustomTheme.savePicture(getApplicationContext(), input);
            } catch (IOException | SecurityException e) {
                String detail = e.getMessage();
                error = detail == null ? "Could not use that picture"
                        : "Could not use that picture: " + detail;
            }
            String message = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (message != null) {
                    Popups.warning(this, message, "theme-picture-error");
                    return;
                }
                again(true);
            });
        }, "apricot-theme-picture").start();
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
        changedTheme |= changed;
        if (changedTheme) setResult(RESULT_OK);
        recreate();
    }

    /** Mini wallpaper preview for one theme key. */
    private static final class Preview extends View {
        private final String key;
        private final int bg;
        private final int tint;
        private final int card;
        private final int text;
        private final int accent;
        private final int banana;
        private final android.graphics.Paint paint =
                new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        Preview(Context context, String key) {
            super(context);
            this.key = key;
            Resources.Theme previewTheme = context.getResources().newTheme();
            previewTheme.setTo(context.getTheme());
            Themes.apply(context, previewTheme, key);
            bg = Themes.colour(context, previewTheme, ThemeIds.Role.BG, key, false);
            tint = Themes.colour(context, previewTheme, ThemeIds.Role.TINT, key, false);
            card = Themes.colour(context, previewTheme, ThemeIds.Role.CARD, key, false);
            text = Themes.colour(context, previewTheme, ThemeIds.Role.TEXT, key, false);
            accent = Themes.colour(context, previewTheme, ThemeIds.Role.ACCENT, key, false);
            banana = Themes.colour(context, previewTheme, ThemeIds.Role.BANANA, key, false);
            GradientDrawable clip = new GradientDrawable();
            clip.setCornerRadius(PocketUi.dp(context, 12));
            clip.setColor(bg);
            setBackground(clip);
            setClipToOutline(true);
            Backdrop.watch(this);
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            float d = getResources().getDisplayMetrics().density;
            canvas.drawColor(bg);
            if (!ThemeIds.CLASSIC.equals(key)) {
                Backdrop.paint(canvas, getContext(), key, 0, 0, w / d, h / d, w / d, h / d, d, 0);
            }
            float u = d;
            float left = 8 * u, right = w - 8 * u;
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(text);
            canvas.drawRoundRect(left, 8 * u, left + Math.min(42 * u, right - left),
                    13 * u, 2 * u, 2 * u, paint);
            paint.setColor(accent);
            canvas.drawRoundRect(left, 18 * u, Math.min(right, left + 31 * u),
                    20 * u, u, u, paint);

            float gap = 4 * u;
            float top = 27 * u, bottom = h - 18 * u;
            float cell = (right - left - 2 * gap) / 3;
            for (int i = 0; i < 3; i++) {
                float x = left + i * (cell + gap);
                paint.setColor(i == 0 ? card : tint);
                canvas.drawRoundRect(x, top, x + cell, bottom, 4 * u, 4 * u, paint);
                if (i == 0) {
                    paint.setStyle(android.graphics.Paint.Style.STROKE);
                    paint.setStrokeWidth(1.5f * u);
                    paint.setColor(accent);
                    canvas.drawRoundRect(x - u, top - u, x + cell + u, bottom + u,
                            5 * u, 5 * u, paint);
                    paint.setStyle(android.graphics.Paint.Style.FILL);
                }
                paint.setColor(text);
                paint.setAlpha(170);
                canvas.drawRoundRect(x + 4 * u, top + 5 * u,
                        x + cell * 0.72f, top + 7 * u, u, u, paint);
                paint.setAlpha(255);
            }
            paint.setColor(banana);
            canvas.drawRoundRect(right - 43 * u, h - 13 * u, right, h - 7 * u,
                    3 * u, 3 * u, paint);
        }
    }
}
