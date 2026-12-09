package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds pinned and dynamic shortcuts with the same stable title ID, cover art, and explicit
 * Launcher intent. Launcher integration hooks: use {@link #pin} from the game's Pin action and
 * call {@link #refreshPinned} after a library scan so existing pins pick up newly available
 * covers. Calling {@link #pin} again refreshes a pinned title's label as well. The intent
 * deliberately uses the existing PLAY action and game-folder extra; Launcher remains responsible
 * for validating that intent before starting a game.
 */
final class GameShortcuts {
    static final String ACTION_PLAY = "com.micheleyin.apricotnative.PLAY";
    static final String EXTRA_GAME = "game";

    private GameShortcuts() {}

    static void pin(Context context, File folder, String name) {
        ShortcutManager manager = context.getSystemService(ShortcutManager.class);
        if (manager == null || !manager.isRequestPinShortcutSupported()) {
            Popups.info(context, "This home screen does not take shortcuts", null);
            return;
        }
        ShortcutInfo info = build(context, folder, name, cover(folder));
        try {
            if (!manager.requestPinShortcut(info, null)) {
                Popups.info(context, "The home screen did not accept the shortcut", null);
            } else {
                manager.updateShortcuts(java.util.Collections.singletonList(info));
            }
        } catch (RuntimeException error) {
            Popups.warning(context, "Could not add the shortcut: " + error.getMessage(), null);
        }
    }

    static ShortcutInfo build(Context context, File folder, String name, Bitmap cover) {
        requireGameFolder(folder);
        String title = name == null || name.trim().isEmpty() ? folder.getName() : name.trim();
        String id = RecentGameHistory.shortcutId(folder.getName());
        Intent intent = new Intent(ACTION_PLAY)
                .setClass(context, Launcher.class)
                .putExtra(EXTRA_GAME, absolutePath(folder));
        ShortcutInfo.Builder builder = new ShortcutInfo.Builder(context, id)
                .setShortLabel(shortLabel(title))
                .setLongLabel(title)
                .setIntent(intent);
        Icon icon = cover == null
                ? letterIcon(context, title)
                : Icon.createWithAdaptiveBitmap(gameIcon(context, cover));
        return builder.setIcon(icon).build();
    }

    /**
     * Rebuilds only pinned shortcuts whose existing explicit intent still identifies a present
     * game folder. This is safe to call after scanning; it never starts the shortcut's intent.
     */
    static void refreshPinned(Context context) {
        ShortcutManager manager = context.getSystemService(ShortcutManager.class);
        if (manager == null) {
            return;
        }
        List<ShortcutInfo> updates = new ArrayList<>();
        try {
            for (ShortcutInfo pinned : manager.getPinnedShortcuts()) {
                Intent intent = pinned.getIntent();
                if (intent == null || !ACTION_PLAY.equals(intent.getAction())
                        || intent.getComponent() == null
                        || !context.getPackageName().equals(intent.getComponent().getPackageName())
                        || !Launcher.class.getName().equals(intent.getComponent().getClassName())) {
                    continue;
                }
                String path = intent.getStringExtra(EXTRA_GAME);
                if (path == null) {
                    continue;
                }
                File folder = new File(path);
                String shortcutId = RecentGameHistory.shortcutId(folder.getName());
                if (shortcutId == null || !shortcutId.equals(pinned.getId()) || !isGameFolder(folder)) {
                    continue;
                }
                CharSequence label = pinned.getLongLabel();
                if (label == null || label.length() == 0) {
                    label = pinned.getShortLabel();
                }
                updates.add(build(context, folder, label == null ? folder.getName() : label.toString(),
                        cover(folder)));
            }
            if (!updates.isEmpty()) {
                manager.updateShortcuts(updates);
            }
        } catch (RuntimeException error) {
            android.util.Log.w("pocket-native", "Could not refresh pinned game shortcuts: " + error);
        }
    }

    static Bitmap cover(File folder) {
        if (folder == null) {
            return null;
        }
        File image = new File(folder, "icon.png");
        return image.isFile() && image.length() > 0 ? BitmapFactory.decodeFile(image.getPath()) : null;
    }

    private static void requireGameFolder(File folder) {
        if (!isGameFolder(folder)) {
            throw new IllegalArgumentException("shortcut folder must contain game.3ds");
        }
    }

    private static boolean isGameFolder(File folder) {
        return folder != null && folder.isDirectory() && new File(folder, "game.3ds").isFile();
    }

    private static String absolutePath(File folder) {
        try {
            return folder.getCanonicalPath();
        } catch (java.io.IOException ignored) {
            return folder.getAbsolutePath();
        }
    }

    private static String shortLabel(String label) {
        int count = label.codePointCount(0, label.length());
        if (count <= 25) {
            return label;
        }
        return label.substring(0, label.offsetByCodePoints(0, 24)) + "\u2026";
    }

    private static Bitmap gameIcon(Context context, Bitmap source) {
        int size = 432;
        int contentSize = size * 2 / 3;
        int width = source.getWidth();
        int height = source.getHeight();
        Bitmap result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        canvas.drawColor(context.getResources().getColor(R.color.icon_background));
        float scale = (float) contentSize / Math.max(width, height);
        float drawnWidth = width * scale;
        float drawnHeight = height * scale;
        float left = (size - drawnWidth) / 2f;
        float top = (size - drawnHeight) / 2f;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(source, null,
                new android.graphics.RectF(left, top, left + drawnWidth, top + drawnHeight),
                paint);
        return result;
    }

    private static Icon letterIcon(Context context, String name) {
        int size = 432;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(PocketUi.accentColor(context));
        String initial = name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1));
        initial = initial.toUpperCase(java.util.Locale.ROOT);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(PocketUi.background(context));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(size * 0.36f);
        paint.setTextAlign(Paint.Align.CENTER);
        Rect bounds = new Rect();
        paint.getTextBounds(initial, 0, initial.length(), bounds);
        canvas.drawText(initial, size / 2f, size / 2f - bounds.exactCenterY(), paint);
        return Icon.createWithAdaptiveBitmap(bitmap);
    }
}
