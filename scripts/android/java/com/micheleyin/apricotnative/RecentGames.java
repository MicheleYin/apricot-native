package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Keeps the three most recently launched titles and publishes them as dynamic shortcuts using
 * the same IDs and cover builder as pinned shortcuts. Launcher integration hook: call
 * {@link #recordLaunch} only after the normal library validation succeeds and the game is actually
 * started (not just when a shortcut intent is received); call {@link #refresh} on launcher resume
 * to republish the saved recent titles using their current cover images. A failed launch is not a
 * recent title.
 */
final class RecentGames {
    private static final String HISTORY_FILE = "pocket-native-recent-games";
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "pocket-native-recents");
        thread.setDaemon(true);
        return thread;
    });

    private RecentGames() {}

    /** Newest recent title folder name, or null. */
    static String latest(Context context) {
        List<RecentGameHistory.Entry> history = validEntries(read(context.getApplicationContext()));
        return history.isEmpty() ? null : history.get(0).id;
    }

    static void recordLaunch(Context context, File folder, String name) {
        if (!isGameFolder(folder)) {
            return;
        }
        Context app = context.getApplicationContext();
        RecentGameHistory.Entry newest = new RecentGameHistory.Entry(
                RecentGameHistory.shortcutId(folder.getName()), canonicalPath(folder),
                name == null || name.trim().isEmpty() ? folder.getName() : name.trim());
        WORKER.execute(() -> {
            List<RecentGameHistory.Entry> history = RecentGameHistory.record(read(app), newest);
            write(app, history);
            publish(app, history);
        });
    }

    static void refresh(Context context) {
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            List<RecentGameHistory.Entry> history = validEntries(read(app));
            write(app, history);
            publish(app, history);
        });
    }

    private static void publish(Context context, List<RecentGameHistory.Entry> history) {
        ShortcutManager manager = context.getSystemService(ShortcutManager.class);
        if (manager == null) {
            return;
        }
        List<ShortcutInfo> shortcuts = new ArrayList<>();
        for (RecentGameHistory.Entry entry : history) {
            File folder = new File(entry.path);
            if (isGameFolder(folder)) {
                Bitmap cover = GameShortcuts.cover(folder);
                shortcuts.add(GameShortcuts.build(context, folder, entry.name, cover));
            }
        }
        try {
            manager.setDynamicShortcuts(shortcuts);
        } catch (RuntimeException error) {
            Log.w("pocket-native", "Could not publish recent game shortcuts: " + error);
        }
    }

    private static List<RecentGameHistory.Entry> validEntries(List<RecentGameHistory.Entry> entries) {
        List<RecentGameHistory.Entry> valid = new ArrayList<>();
        for (RecentGameHistory.Entry entry : entries) {
            if (isGameFolder(new File(entry.path))) {
                valid.add(entry);
            }
        }
        return valid;
    }

    private static List<RecentGameHistory.Entry> read(Context context) {
        File file = new File(context.getFilesDir(), HISTORY_FILE);
        if (!file.isFile()) {
            return new ArrayList<>();
        }
        try {
            return RecentGameHistory.decode(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException error) {
            Log.w("pocket-native", "Could not read recent game shortcuts: " + error);
            return new ArrayList<>();
        }
    }

    private static void write(Context context, List<RecentGameHistory.Entry> entries) {
        File file = new File(context.getFilesDir(), HISTORY_FILE);
        try {
            Files.write(file.toPath(), RecentGameHistory.encode(entries).getBytes(StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException error) {
            Log.w("pocket-native", "Could not save recent game shortcuts: " + error);
        }
    }

    private static boolean isGameFolder(File folder) {
        return folder != null && folder.isDirectory() && new File(folder, "game.3ds").isFile();
    }

    private static String canonicalPath(File folder) {
        try {
            return folder.getCanonicalPath();
        } catch (IOException ignored) {
            return folder.getAbsolutePath();
        }
    }
}
