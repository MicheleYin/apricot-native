package io.github.pocketnative;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.pm.PackageInstaller;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Icon;
import android.graphics.drawable.StateListDrawable;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Pocket Native's launcher: the games added to it, Add game for one the PC kit
 * built (its folder, or a pack file), Device for how games show, and Update
 * for a newer release from GitHub. A game plays in Game, in a process of its
 * own.
 *
 * Each game is a folder named after its title id in games/, in the app's
 * folder on a removable card when there is one, else on shared storage:
 * game.3ds, sysdata/ and data/ (saves, its log), with name.txt and icon.png
 * from the game's own banner. Its recompiled code goes in code/ in the app's
 * own storage, read only, where Android lets an app load code from.
 */
public final class Launcher extends Activity {
    private static final int GREY = 0xFF3A3A3A;
    private static final int BLUE = 0xFF2F6FE0;
    private static final int ADD_FOLDER = 1;
    private static final int ADD_PACK = 2;
    private static final int BUILD_FOLDER = 3;
    private static final int PICK_KEYS = 4;
    private static final int SAVE_EXPORT = 5;
    private static final int SAVE_IMPORT = 6;
    /** a shortcut's intent: the game in the "game" extra, played at once. */
    private static final String PLAY_GAME = "io.github.pocketnative.PLAY";
    private static final String RELEASES = "https://api.github.com/repos/whovian64/pocket-native/releases/latest";

    private final List<File> games = new ArrayList<>();
    private final List<File> displayedGames = new ArrayList<>();
    private volatile boolean saveFlowActive;
    private File saveFlowGame;
    private GameList list;
    private TextView empty;
    private TextView libraryCount;
    private EditText search;
    private Spinner sortSpinner, filterSpinner;
    /** the game list, and the Device page in its place while Device is lit. */
    private View gamesPage;
    private ScrollView devicePage;
    private Button deviceButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        unpackProfiles();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setFitsSystemWindows(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(8), dp(8), dp(8), dp(8));
        bar.addView(button("Update", v -> update()), weight());
        bar.addView(button("Add game", v -> addGame()), weight());
        buildButton = button("Build games", v -> buildGames());
        bar.addView(buildButton, weight());
        deviceButton = button("Device", v -> showDevice(devicePage.getVisibility() != View.VISIBLE));
        bar.addView(deviceButton, weight());
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout body = new FrameLayout(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        gamesPage = page;
        body.addView(page);
        devicePage = new ScrollView(this);
        devicePage.setVisibility(View.GONE);
        body.addView(devicePage);
        buildPage = new ScrollView(this);
        buildPage.setVisibility(View.GONE);
        body.addView(buildPage);
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        search = new EditText(this);
        search.setSingleLine(true);
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(0xFF999999);
        search.setHint("Search games by name or title ID");
        search.setContentDescription("Search games by name or title ID");
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setPadding(dp(12), 0, dp(12), 0);
        page.addView(search, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        LinearLayout discovery = new LinearLayout(this);
        discovery.setOrientation(LinearLayout.HORIZONTAL);
        discovery.setGravity(Gravity.CENTER_VERTICAL);
        discovery.setPadding(dp(8), 0, dp(8), 0);
        sortSpinner = spinner(new String[] {"Name (A–Z)", "Name (Z–A)", "Title ID"});
        filterSpinner = spinner(new String[] {"All games", "Built with this version", "Built with another version", "Build version unknown"});
        sortSpinner.setContentDescription("Sort games");
        filterSpinner.setContentDescription("Filter games by build version");
        discovery.addView(sortSpinner, new LinearLayout.LayoutParams(0, dp(48), 1));
        discovery.addView(filterSpinner, new LinearLayout.LayoutParams(0, dp(48), 1.35f));
        page.addView(discovery);

        libraryCount = text("", 13, 0xFFBBBBBB);
        libraryCount.setPadding(dp(12), dp(2), dp(12), dp(2));
        page.addView(libraryCount);

        empty = new TextView(this);
        empty.setText("No games yet. Add game builds one on this phone from your own ROM, or adds a folder or pack file that Pocket Native's kit built on a PC.");
        empty.setTextColor(0xFFBBBBBB);
        empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        empty.setPadding(dp(16), dp(24), dp(16), dp(16));
        page.addView(empty);

        ListView view = new ListView(this);
        view.setDivider(new ColorDrawable(0xFF202020));
        view.setDividerHeight(1);
        view.setSelector(highlight(Color.TRANSPARENT));
        list = new GameList();
        view.setAdapter(list);
        view.setOnItemClickListener((parent, row, position, id) -> play(displayedGames.get(position)));
        view.setOnItemLongClickListener((parent, row, position, id) -> {
            pin(displayedGames.get(position));
            return true;
        });
        page.addView(view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                updateGameList();
            }

            @Override
            public void afterTextChanged(Editable value) {}
        });
        sortSpinner.setOnItemSelectedListener(selectionListener(this::updateGameList));
        filterSpinner.setOnItemSelectedListener(selectionListener(this::updateGameList));
        setContentView(root);
        refresh();
        playShortcut(getIntent());
    }

    /** a game from a shortcut on the home screen, its folder in the extra. */
    private void playShortcut(Intent intent) {
        String game = intent.getStringExtra("game");
        if (PLAY_GAME.equals(intent.getAction()) && game != null) {
            setIntent(new Intent());
            if (new File(game, "game.3ds").isFile() && intent.getBooleanExtra("again", false)) {
                playAgain(new File(game));
            } else if (new File(game, "game.3ds").isFile()) {
                play(new File(game));
            } else {
                Toast.makeText(this, "That game is not here any more", Toast.LENGTH_LONG).show();
            }
        }
    }

    /** a game's shortcut, its icon and name, for the home screen. */
    private ShortcutInfo shortcut(File folder) {
        Bitmap icon = BitmapFactory.decodeFile(new File(folder, "icon.png").getPath());
        Intent intent = new Intent(PLAY_GAME).setClass(this, Launcher.class).putExtra("game", folder.getAbsolutePath());
        ShortcutInfo.Builder builder = new ShortcutInfo.Builder(this, folder.getName()).setShortLabel(name(folder)).setIntent(intent);
        if (icon != null) {
            builder.setIcon(Icon.createWithBitmap(Bitmap.createScaledBitmap(icon, 192, 192, false)));
        }
        return builder.build();
    }

    /** asks the home screen, Cocoon or any other, to put a game on it. */
    private void pin(File folder) {
        ShortcutManager shortcuts = getSystemService(ShortcutManager.class);
        if (shortcuts == null || !shortcuts.isRequestPinShortcutSupported()) {
            Toast.makeText(this, "This home screen does not take shortcuts", Toast.LENGTH_LONG).show();
            return;
        }
        shortcuts.requestPinShortcut(shortcut(folder), null);
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    /** an equal share of a row, a button's height. */
    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 1);
        params.setMargins(dp(3), 0, dp(3), 0);
        return params;
    }

    /** blue when pressed or picked with a pad, the colour given otherwise. */
    private static StateListDrawable highlight(int normal) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_pressed}, new ColorDrawable(BLUE));
        states.addState(new int[] {android.R.attr.state_focused}, new ColorDrawable(BLUE));
        states.addState(new int[] {android.R.attr.state_selected}, new ColorDrawable(BLUE));
        states.addState(new int[] {}, new ColorDrawable(normal));
        return states;
    }

    private Button button(String label, View.OnClickListener action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        // on one line, the text smaller where the button is narrow
        button.setMaxLines(1);
        button.setPadding(dp(4), 0, dp(4), 0);
        button.setAutoSizeTextTypeUniformWithConfiguration(9, 16, 1, TypedValue.COMPLEX_UNIT_SP);
        button.setBackground(highlight(GREY));
        button.setOnClickListener(action);
        return button;
    }

    private Spinner spinner(String[] options) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setFocusable(true);
        return spinner;
    }

    private android.widget.AdapterView.OnItemSelectedListener selectionListener(Runnable selected) {
        return new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                selected.run();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        };
    }

    // ---- the games

    /**
     * the app's folders on each storage volume, the one with the most room
     * first, which new games go on: a card's small boot partition is
     * mounted as a card too.
     */
    private List<File> volumes() {
        List<File> found = new ArrayList<>();
        for (File dir : getExternalFilesDirs(null)) {
            if (dir != null && Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState(dir))) {
                found.add(dir);
            }
        }
        Collections.sort(found, (a, b) -> Long.compare(b.getUsableSpace(), a.getUsableSpace()));
        return found;
    }

    private File codeFor(String id) {
        return new File(new File(getFilesDir(), "code"), id + ".so");
    }

    private void refresh() {
        if (keysLabel != null) {
            keysLabel.setText(keysFile().isFile() ? "Console keys: added" : "Console keys: none, needed for .cia files and encrypted games");
        }
        games.clear();
        for (File volume : volumes()) {
            File[] folders = new File(volume, "games").listFiles();
            if (folders == null) {
                continue;
            }
            for (File folder : folders) {
                // not one still coming in, or left half copied
                if (!folder.getName().startsWith(".") && new File(folder, "game.3ds").isFile()) {
                    games.add(folder);
                }
            }
        }
        Collections.sort(games, (a, b) -> name(a).compareToIgnoreCase(name(b)));
        updateGameList();
        // the games as the app's shortcuts too, for launchers that list them
        ShortcutManager shortcuts = getSystemService(ShortcutManager.class);
        if (shortcuts != null) {
            List<ShortcutInfo> each = new ArrayList<>();
            for (File folder : games.subList(0, Math.min(games.size(), shortcuts.getMaxShortcutCountPerActivity()))) {
                each.add(shortcut(folder));
            }
            try {
                shortcuts.setDynamicShortcuts(each);
            } catch (RuntimeException ignored) {
                // over the rate limit, the ones before stay
            }
        }
    }

    /** Sort and filter only on names, title IDs and recorded build versions. */
    private void updateGameList() {
        if (list == null || empty == null) {
            return;
        }
        String query = search == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
        int filter = filterSpinner == null ? 0 : filterSpinner.getSelectedItemPosition();
        String currentVersion = version();
        displayedGames.clear();
        for (File folder : games) {
            String built = builtWith(folder);
            if (filter == 1 && !currentVersion.equals(built)
                    || filter == 2 && (built.isEmpty() || currentVersion.equals(built))
                    || filter == 3 && !built.isEmpty()) {
                continue;
            }
            String title = name(folder);
            if (!query.isEmpty() && !title.toLowerCase(Locale.ROOT).contains(query)
                    && !folder.getName().toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            displayedGames.add(folder);
        }
        int sort = sortSpinner == null ? 0 : sortSpinner.getSelectedItemPosition();
        Collections.sort(displayedGames, (a, b) -> {
            int order = sort == 2
                    ? a.getName().compareToIgnoreCase(b.getName())
                    : name(a).compareToIgnoreCase(name(b));
            if (sort == 1) {
                order = -order;
            }
            return order != 0 ? order : a.getName().compareToIgnoreCase(b.getName());
        });
        empty.setText(games.isEmpty()
                ? "No games yet. Add game builds one on this phone from your own ROM, or adds a folder or pack file that Pocket Native's kit built on a PC."
                : "No games match this search and filter.");
        empty.setVisibility(displayedGames.isEmpty() ? View.VISIBLE : View.GONE);
        libraryCount.setText(displayedGames.size() == games.size()
                ? games.size() + (games.size() == 1 ? " game" : " games")
                : displayedGames.size() + " of " + games.size() + " games");
        list.notifyDataSetChanged();
    }

    /** the game's name: its profile's, or the one its banner gives. */
    private String name(File folder) {
        String id = folder.getName();
        File profile = new File(new File(new File(getFilesDir(), "titles"), id), "profile.toml");
        try {
            for (String line : new String(readAll(profile), StandardCharsets.UTF_8).split("\n")) {
                if (line.startsWith("name = \"") && line.trim().endsWith("\"")) {
                    return line.trim().substring(8, line.trim().length() - 1);
                }
            }
        } catch (IOException ignored) {
        }
        try {
            return new String(readAll(new File(folder, "name.txt")), StandardCharsets.UTF_8).trim();
        } catch (IOException ignored) {
            return id;
        }
    }

    private static byte[] readAll(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] bytes = new byte[(int) file.length()];
            int at = 0;
            while (at < bytes.length) {
                int read = in.read(bytes, at, bytes.length - at);
                if (read < 0) {
                    break;
                }
                at += read;
            }
            return bytes;
        }
    }

    private final class GameList extends BaseAdapter {
        @Override
        public int getCount() {
            return displayedGames.size();
        }

        @Override
        public Object getItem(int position) {
            return displayedGames.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            File folder = displayedGames.get(position);
            LinearLayout row = new LinearLayout(Launcher.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(8), dp(12), dp(8));
            row.setMinimumHeight(dp(64));
            ImageView icon = new ImageView(Launcher.this);
            Bitmap bitmap = BitmapFactory.decodeFile(new File(folder, "icon.png").getPath());
            if (bitmap != null) {
                icon.setImageBitmap(bitmap);
            }
            row.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));
            TextView text = new TextView(Launcher.this);
            text.setText(name(folder));
            text.setTextColor(Color.WHITE);
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            text.setPadding(dp(16), 0, 0, 0);
            text.setSingleLine(true);
            text.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            Button details = button("Details", v -> showGameDetails(folder));
            details.setContentDescription("Details for " + name(folder));
            details.setOnLongClickListener(v -> {
                pin(folder);
                return true;
            });
            row.addView(details, new LinearLayout.LayoutParams(dp(88), dp(48)));
            return row;
        }
    }

    /** Details use only metadata already present in the installed game folder. */
    private void showGameDetails(File folder) {
        String built = builtWith(folder);
        String current = version();
        String buildStatus = built.isEmpty() ? "Build version not recorded"
                : current.equals(built) ? "Up to date (Pocket Native " + built + ")"
                : "Update available (built with Pocket Native " + built + ")";
        String size = String.format(Locale.ROOT, "%.1f MB", new File(folder, "game.3ds").length() / (1024.0 * 1024.0));
        String details = "Title ID: " + folder.getName()
                + "\nGame file: " + size
                + "\nBuild status: " + buildStatus;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(12), dp(24), 0);
        content.addView(text(details, 16, Color.WHITE));
        Button rebuild = button("Rebuild / retry", null);
        content.addView(rebuild);
        Button save = button("Manage save", null);
        content.addView(save);
        Button help = button("Help & report", null);
        content.addView(help);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(name(folder))
                .setView(content)
                .setPositiveButton("Play", (dialog, which) -> play(folder))
                .setNeutralButton("Pin shortcut", (dialog, which) -> pin(folder))
                .setNegativeButton("Close", null)
                .create();
        rebuild.setOnClickListener(v -> {
            dialog.dismiss();
            rebuildGame(folder);
        });
        save.setOnClickListener(v -> {
            dialog.dismiss();
            manageSave(folder);
        });
        help.setOnClickListener(v -> {
            dialog.dismiss();
            showGameHelp(folder);
        });
        dialog.show();
    }

    /** Show support details for this title, never a compatibility estimate. */
    private void showGameHelp(File folder) {
        ScrollView details = new ScrollView(this);
        TextView summary = text(gameDiagnosticSummary(folder), 15, Color.WHITE);
        summary.setPadding(dp(24), dp(12), dp(24), dp(12));
        details.addView(summary);
        new AlertDialog.Builder(this)
                .setTitle("Help & report: " + name(folder))
                .setView(details)
                .setPositiveButton("Copy report", (dialog, which) -> copyLogs(folder))
                .setNeutralButton("Share report", (dialog, which) -> shareGameReport(folder))
                .setNegativeButton("Close", null)
                .show();
    }

    private String gameDiagnosticSummary(File folder) {
        File game = new File(folder, "game.3ds");
        String built = builtWith(folder);
        StringBuilder summary = new StringBuilder()
                .append("Title: ").append(name(folder))
                .append("\nTitle ID: ").append(folder.getName())
                .append("\nGame file: ").append(game.isFile()
                        ? String.format(Locale.ROOT, "%.1f MB", game.length() / (1024.0 * 1024.0))
                        : "missing")
                .append(game.isFile() ? " (modified " + new java.util.Date(game.lastModified()) + ")" : "")
                .append("\nBuilt with Pocket Native: ").append(built.isEmpty() ? "not recorded" : built)
                .append("\nPocket Native app: ").append(version())
                .append("\nAndroid: ").append(Build.VERSION.RELEASE)
                .append("\nDevice: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append("\n\nLogs for this title:");
        for (String path : new String[] {"data/panic.txt", "data/log.prev.txt", "data/log.txt"}) {
            File log = new File(folder, path);
            summary.append("\n").append(path).append(": ")
                    .append(log.isFile() ? formatBytes(log.length()) : "not present");
        }
        summary.append("\n\nCopy or share a report to include this title's metadata and logs. "
                + "This report does not determine game compatibility.");
        return summary.toString();
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " bytes";
        }
        if (bytes >= 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
    }

    private void shareGameReport(File folder) {
        copyLogs(folder, true);
    }

    /** Open the existing Update games workflow with just this game selected. */
    private void rebuildGame(File folder) {
        if (saveFlowActive) {
            Toast.makeText(this, "Finish managing the save first", Toast.LENGTH_LONG).show();
            return;
        }
        if (building || busyBuilding()) {
            Toast.makeText(this, "A game build is already running", Toast.LENGTH_LONG).show();
            return;
        }
        pendingRebuild = folder;
        updating = true;
        buildGames();
    }

    private void manageSave(File folder) {
        if (!saveAllowed()) {
            return;
        }
        try {
            File save = checkedSaveDirectory(folder);
            String id = SaveArchive.titleId(folder);
            File latest = SaveArchive.latestBackup(getFilesDir(), folder);
            List<String> actions = new ArrayList<>();
            if (save.isDirectory()) {
                actions.add("Export backup");
            }
            actions.add("Restore from file");
            if (latest != null) {
                actions.add("Restore last safety backup");
            }
            if (save.isDirectory()) {
                actions.add("Delete save");
            }
            String status = save.isDirectory() ? "Savedata is present."
                    : "No savedata folder exists yet.";
            String recovery = latest == null ? "" : "\nA safety backup is available in Pocket Native.";
            new AlertDialog.Builder(this)
                    .setTitle("Manage save")
                    .setMessage(status + "\nOnly data/user/savedata/" + id + " is managed; logs and other data are left alone."
                            + recovery + "\nExport a backup to keep a copy outside Pocket Native.")
                    .setItems(actions.toArray(new String[0]), (dialog, which) -> {
                        String action = actions.get(which);
                        if ("Export backup".equals(action)) {
                            startSaveExport(folder);
                        } else if ("Restore from file".equals(action)) {
                            startSaveImport(folder);
                        } else if ("Restore last safety backup".equals(action)) {
                            confirmSafetyRestore(folder, latest);
                        } else if ("Delete save".equals(action)) {
                            confirmSaveDelete(folder);
                        }
                    })
                    .setNegativeButton("Close", null)
                    .show();
        } catch (IOException error) {
            Toast.makeText(this, "Could not locate this game's save: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private boolean saveAllowed() {
        if (saveFlowActive) {
            Toast.makeText(this, "Finish the current save operation first", Toast.LENGTH_LONG).show();
            return false;
        }
        if (gameProcess() != 0) {
            Toast.makeText(this, "Close the running game before managing its save", Toast.LENGTH_LONG).show();
            return false;
        }
        return true;
    }

    /** Confirm that the library folder's ID is the same one in its game header. */
    private File checkedSaveDirectory(File folder) throws IOException {
        String id = SaveArchive.titleId(folder);
        String gameId = titleId(new File(folder, "game.3ds"));
        if (!id.equals(gameId)) {
            throw new IOException("the folder ID does not match the game's program ID");
        }
        return SaveArchive.saveDirectory(folder);
    }

    private void startSaveExport(File folder) {
        if (!saveAllowed()) {
            return;
        }
        try {
            File save = checkedSaveDirectory(folder);
            if (!save.isDirectory()) {
                throw new IOException("there is no savedata to export");
            }
            saveFlowGame = folder;
            saveFlowActive = true;
            Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/zip")
                    .putExtra(Intent.EXTRA_TITLE, "Pocket-Native-save-" + SaveArchive.titleId(folder) + ".zip");
            startActivityForResult(create, SAVE_EXPORT);
        } catch (IOException | android.content.ActivityNotFoundException error) {
            cancelSaveFlow();
            Toast.makeText(this, "Could not start save export: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void startSaveImport(File folder) {
        if (!saveAllowed()) {
            return;
        }
        try {
            checkedSaveDirectory(folder);
            saveFlowGame = folder;
            saveFlowActive = true;
            Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/zip")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(open, SAVE_IMPORT);
        } catch (IOException | android.content.ActivityNotFoundException error) {
            cancelSaveFlow();
            Toast.makeText(this, "Could not start save import: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void confirmSaveImport(Uri uri, File folder) {
        new AlertDialog.Builder(this)
                .setTitle("Restore save?")
                .setMessage("Replace only data/user/savedata/" + folder.getName()
                        + " with this Pocket Native ZIP for the same game? The current save is backed up inside Pocket Native first. "
                        + "Use Export backup to keep a copy outside the app.")
                .setPositiveButton("Back up and restore", (dialog, which) -> runSaveWork("Restoring save", progress -> {
                    if (gameProcess() != 0) {
                        throw new IOException("close the running game before restoring its save");
                    }
                    checkedSaveDirectory(folder);
                    try (InputStream input = getContentResolver().openInputStream(uri)) {
                        if (input == null) {
                            throw new IOException("could not open the selected archive");
                        }
                        File backup = SaveArchive.restore(input, folder, getFilesDir());
                        return backup == null ? "Save restored" : "Save restored. Safety backup kept in Pocket Native.";
                    }
                }))
                .setNegativeButton("Cancel", (dialog, which) -> cancelSaveFlow())
                .setOnCancelListener(dialog -> cancelSaveFlow())
                .show();
    }

    private void confirmSafetyRestore(File folder, File backup) {
        if (!saveAllowed()) {
            return;
        }
        saveFlowGame = folder;
        saveFlowActive = true;
        new AlertDialog.Builder(this)
                .setTitle("Restore safety backup?")
                .setMessage("Replace this game's current savedata with the last safety backup? "
                        + "The current save will first be backed up too.")
                .setPositiveButton("Back up and restore", (dialog, which) -> runSaveWork("Restoring save", progress -> {
                    if (gameProcess() != 0) {
                        throw new IOException("close the running game before restoring its save");
                    }
                    checkedSaveDirectory(folder);
                    SaveArchive.restoreBackup(backup, folder, getFilesDir());
                    return "Safety backup restored. The previous save is kept as another safety backup.";
                }))
                .setNegativeButton("Cancel", (dialog, which) -> cancelSaveFlow())
                .setOnCancelListener(dialog -> cancelSaveFlow())
                .show();
    }

    private void confirmSaveDelete(File folder) {
        if (!saveAllowed()) {
            return;
        }
        try {
            File save = checkedSaveDirectory(folder);
            if (!save.isDirectory()) {
                Toast.makeText(this, "There is no save to delete", Toast.LENGTH_LONG).show();
                return;
            }
            saveFlowGame = folder;
            saveFlowActive = true;
            new AlertDialog.Builder(this)
                    .setTitle("Delete save?")
                    .setMessage("Delete only data/user/savedata/" + SaveArchive.titleId(folder) + "? "
                            + "A safety backup is made first and can be restored from Manage save. "
                            + "Logs and other data are not changed.")
                    .setPositiveButton("Back up and delete", (dialog, which) -> runSaveWork("Deleting save", progress -> {
                        if (gameProcess() != 0) {
                            throw new IOException("close the running game before deleting its save");
                        }
                        checkedSaveDirectory(folder);
                        SaveArchive.delete(folder, getFilesDir());
                        return "Save deleted. Its safety backup is available under Manage save.";
                    }))
                    .setNegativeButton("Cancel", (dialog, which) -> cancelSaveFlow())
                    .setOnCancelListener(dialog -> cancelSaveFlow())
                    .show();
        } catch (IOException error) {
            Toast.makeText(this, "Could not locate this game's save: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void runSaveWork(String title, Work work) {
        if (gameProcess() != 0) {
            cancelSaveFlow();
            Toast.makeText(this, "Close the running game before managing its save", Toast.LENGTH_LONG).show();
            return;
        }
        inBackground(title, progress -> {
            try {
                if (gameProcess() != 0) {
                    throw new IOException("close the running game before managing its save");
                }
                return work.run(progress);
            } catch (RuntimeException error) {
                throw new IOException("the document provider or save operation failed: " + error.getMessage(), error);
            } finally {
                cancelSaveFlow();
            }
        });
    }

    private void cancelSaveFlow() {
        saveFlowActive = false;
        saveFlowGame = null;
    }

    /**
     * a game: the one held in the background brought back, another started
     * once that one is ended, after asking.
     */
    private void play(File folder) {
        if (saveFlowActive) {
            Toast.makeText(this, "Finish managing the save before playing", Toast.LENGTH_LONG).show();
            return;
        }
        int pid = gameProcess();
        String running = null;
        try {
            running = pid == 0 ? null : new String(readAll(new File(getFilesDir(), "playing")), StandardCharsets.UTF_8).trim();
        } catch (IOException ignored) {
            // a game process that never said which game, ended below
        }
        if (pid == 0) {
            start(folder, true);
        } else if (folder.getAbsolutePath().equals(running)) {
            start(folder, false);
        } else {
            String other = running == null ? "Another game" : name(new File(running));
            new AlertDialog.Builder(this)
                    .setMessage(other + " is still running. End it and play " + name(folder) + "? Anything not saved in it is lost.")
                    .setPositiveButton("End it", (dialog, which) -> {
                        android.os.Process.killProcess(pid);
                        playAgain(folder);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        }
    }

    /** the game process's id, 0 when none runs. */
    private int gameProcess() {
        String process = getPackageName() + ":game";
        for (ActivityManager.RunningAppProcessInfo info : getSystemService(ActivityManager.class).getRunningAppProcesses()) {
            if (process.equals(info.processName)) {
                return info.pid;
            }
        }
        return 0;
    }

    /**
     * the game in a task of its own on the main display, wherever the
     * launcher was opened, its second screen going on the other one: Cocoon
     * opens apps on the Thor's bottom display. Fresh, any task left from a
     * game before is cleared, else the one held in the background comes back.
     */
    private void start(File folder, boolean fresh) {
        Intent intent = new Intent(this, Game.class);
        intent.putExtra("game", folder.getAbsolutePath());
        intent.putExtra("orientation", prefs().getString("orientation", "auto"));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | (fresh ? Intent.FLAG_ACTIVITY_CLEAR_TASK : 0));
        ActivityOptions options = ActivityOptions.makeBasic();
        options.setLaunchDisplayId(Display.DEFAULT_DISPLAY);
        startActivity(intent, options.toBundle());
    }

    /**
     * a game started fresh once the game process is gone, for Reset in its
     * menu and for one ended to play another: one started first would go
     * into the old process as it ends.
     */
    private void playAgain(File folder) {
        new Thread(() -> {
            for (int tries = 0; tries < 40 && gameProcess() != 0; tries++) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException ignored) {
                    return;
                }
            }
            runOnUiThread(() -> play(folder));
        }).start();
    }

    // ---- adding a game

    private void addGame() {
        new AlertDialog.Builder(this)
                .setTitle("Add game")
                .setItems(new String[] {"A folder the kit built", "A pack file"}, (dialog, which) -> {
                    if (which == 0) {
                        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), ADD_FOLDER);
                    } else {
                        startActivityForResult(openable(), ADD_PACK);
                    }
                })
                .show();
    }

    private static Intent openable() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("*/*");
        return pick;
    }

    // ---- building games on the phone

    private static final String[] ROM_KINDS = {".3ds", ".cci", ".cia", ".zcci", ".zcia"};
    private static final int PROGRESS = 1, GAME_DONE = 2, FINISHED = 3;
    private ScrollView buildPage;
    private Button buildButton;
    /** how many files a build compiles at once, from the phone check. */
    private int buildJobs = 1;
    private boolean building;
    private Uri buildFolder;
    private final List<Document> foundRoms = new ArrayList<>();
    private final List<CheckBox> romChecks = new ArrayList<>();
    private LinearLayout romList, progressBox;
    private TextView folderLabel, keysLabel, currentLabel, totalLabel, noteLabel, failuresLabel, listHelp;
    /** the list shows the games built already, to build again, not a folder's. */
    private boolean updating;
    private final List<File> rebuilding = new ArrayList<>();
    private File pendingRebuild;
    private Button updateButton;
    private ProgressBar currentBar, totalBar;
    private Button folderButton, selectAll, startButton;

    /** the phone check, then the build page: refused on a phone too weak, warned on one that may struggle. */
    private void buildGames() {
        if (building || busyBuilding()) {
            showBuild(true);
            return;
        }
        String[] verdict;
        try {
            verdict = Builder.judge().split("\n", 3);
        } catch (LinkageError error) {
            pendingRebuild = null;
            Toast.makeText(this, "Building isn't in this version of the app", Toast.LENGTH_LONG).show();
            return;
        }
        buildJobs = Integer.parseInt(verdict[1]);
        if ("blocked".equals(verdict[0])) {
            pendingRebuild = null;
            new AlertDialog.Builder(this).setTitle("This phone can't build games")
                    .setMessage(verdict[2] + ".\n\nBuild them on a PC with Pocket Native's kit, with \"Build games only\" ticked, then use Add game.")
                    .setPositiveButton("OK", null).show();
        } else if ("warned".equals(verdict[0])) {
            new AlertDialog.Builder(this).setTitle("This phone may struggle to build games").setMessage(verdict[2] + ".")
                    .setPositiveButton("Build anyway", (dialog, which) -> showBuild(true))
                    .setNegativeButton("Cancel", null).show();
        } else {
            showBuild(true);
        }
    }

    private void showBuild(boolean shown) {
        devicePage.setVisibility(View.GONE);
        deviceButton.setSelected(false);
        buildPage.setVisibility(shown ? View.VISIBLE : View.GONE);
        gamesPage.setVisibility(shown ? View.GONE : View.VISIBLE);
        buildButton.setSelected(shown);
        if (!shown) {
            refresh();
            return;
        }
        if (romList == null) {
            makeBuildPage();
        } else if (pendingRebuild != null) {
            showList();
        }
        keysLabel.setText(keysFile().isFile() ? "Console keys: added" : "Console keys: none, needed for .cia files and encrypted games");
        if (!building && busyBuilding()) {
            currentLabel.setText("Games are building in the background, their progress is in the notification");
            progressBox.setVisibility(View.VISIBLE);
        }
    }

    private TextView text(String words, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(words);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setPadding(0, dp(6), 0, dp(6));
        return view;
    }

    private ProgressBar bar() {
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        return bar;
    }

    private void makeBuildPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(8), dp(16), dp(24));
        LinearLayout title = new LinearLayout(this);
        title.setOrientation(LinearLayout.HORIZONTAL);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.addView(text("Build games", 22, Color.WHITE), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        updateButton = button("Update games", v -> {
            updating = !updating;
            showList();
        });
        title.addView(updateButton);
        page.addView(title);
        listHelp = text("", 15, 0xFFBBBBBB);
        page.addView(listHelp);
        folderButton = button("Choose a folder", v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), BUILD_FOLDER));
        page.addView(folderButton);
        folderLabel = text("No folder chosen yet", 15, 0xFFBBBBBB);
        page.addView(folderLabel);
        CheckBox precache = new CheckBox(this);
        precache.setText("Precache shaders");
        precache.setTextColor(Color.WHITE);
        precache.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        precache.setChecked(prefs().getBoolean("build_precache", true));
        precache.setOnCheckedChangeListener((box, checked) -> prefs().edit().putBoolean("build_precache", checked).apply());
        page.addView(precache);
        page.addView(text("Works out the shaders a game's 3D models need, for it to build them the first time it starts instead of while you play. That first start takes longer.", 13, 0xFF999999));
        keysLabel = text("", 15, 0xFFBBBBBB);
        page.addView(keysLabel);
        page.addView(button("Add console keys (aes_keys.txt)", v -> startActivityForResult(openable(), PICK_KEYS)));
        selectAll = button("Select all", v -> {
            boolean all = romChecks.stream().allMatch(CheckBox::isChecked);
            romChecks.forEach(check -> check.setChecked(!all));
        });
        selectAll.setVisibility(View.GONE);
        page.addView(selectAll);
        romList = new LinearLayout(this);
        romList.setOrientation(LinearLayout.VERTICAL);
        page.addView(romList);
        startButton = button("Start", v -> startBuilds());
        startButton.setEnabled(false);
        page.addView(startButton);
        progressBox = new LinearLayout(this);
        progressBox.setOrientation(LinearLayout.VERTICAL);
        progressBox.setVisibility(View.GONE);
        currentLabel = text("", 16, Color.WHITE);
        currentBar = bar();
        totalLabel = text("", 16, Color.WHITE);
        totalBar = bar();
        noteLabel = text("", 13, 0xFF999999);
        failuresLabel = text("", 14, 0xFFE07070);
        for (View view : new View[] {currentLabel, currentBar, totalLabel, totalBar, noteLabel, failuresLabel}) {
            progressBox.addView(view);
        }
        page.addView(progressBox);
        page.addView(button("Back to games", v -> showBuild(false)));
        buildPage.addView(page);
        // the folder chosen last time, while the app may still read it
        String last = prefs().getString("build_folder", null);
        if (last != null) {
            Uri folder = Uri.parse(last);
            for (android.content.UriPermission granted : getContentResolver().getPersistedUriPermissions()) {
                if (granted.getUri().equals(folder) && granted.isReadPermission()) {
                    scanFolder(folder);
                }
            }
        }
    }

    /** the games in a chosen folder and the folders in it, listed with a box each. */
    private void scanFolder(Uri tree) {
        buildFolder = tree;
        folderLabel.setText("Looking for games...");
        new Thread(() -> {
            List<Document> found = new ArrayList<>();
            findRoms(tree, DocumentsContract.getTreeDocumentId(tree), 0, found);
            Collections.sort(found, (a, b) -> a.name.compareToIgnoreCase(b.name));
            runOnUiThread(() -> {
                foundRoms.clear();
                foundRoms.addAll(found);
                String name = DocumentsContract.getTreeDocumentId(tree);
                name = name.substring(name.lastIndexOf(':') + 1);
                folderLabel.setText(found.isEmpty() ? "No 3DS games in " + name : found.size() + (found.size() == 1 ? " game" : " games") + " in " + name + ". Tick the ones to build.");
                showList();
            });
        }).start();
    }

    /** the list as the mode has it: a folder's games to build, or the ones built already to build again. */
    private void showList() {
        romChecks.clear();
        romList.removeAllViews();
        folderButton.setVisibility(updating ? View.GONE : View.VISIBLE);
        folderLabel.setVisibility(updating ? View.GONE : View.VISIBLE);
        updateButton.setText(updating ? "New games" : "Update games");
        updateButton.setSelected(updating);
        List<String> labels = new ArrayList<>();
        List<Boolean> ticked = new ArrayList<>();
        if (updating) {
            // the games an older Pocket Native built first, ticked
            String now = version();
            rebuilding.clear();
            rebuilding.addAll(games);
            Collections.sort(rebuilding, (a, b) -> Boolean.compare(now.equals(builtWith(a)), now.equals(builtWith(b))));
            for (File folder : rebuilding) {
                String with = builtWith(folder);
                labels.add(name(folder) + "  (" + (with.isEmpty() ? "version not known" : "built with " + with) + ")");
                ticked.add(pendingRebuild == null && !now.equals(with));
            }
            listHelp.setText(rebuilding.isEmpty() ? "No games yet: build some first."
                    : "Your games, built again with this version of Pocket Native, for its fixes and with what each learned while you played: the shaders it built and the places it interpreted. Saves stay.");
        } else {
            for (Document rom : foundRoms) {
                labels.add(rom.name + "  (" + String.format("%.1f GB", rom.size / 1e9) + ")");
                ticked.add(false);
            }
            listHelp.setText("Choose a folder with your 3DS games (.3ds, .cci, .cia, .zcci, .zcia). The folders inside it are searched too.");
        }
        for (int i = 0; i < labels.size(); i++) {
            CheckBox check = new CheckBox(this);
            check.setText(labels.get(i));
            check.setTextColor(Color.WHITE);
            check.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            check.setChecked(ticked.get(i));
            check.setOnCheckedChangeListener((box, checked) -> updateStart());
            romChecks.add(check);
            romList.addView(check);
        }
        if (updating && pendingRebuild != null) {
            boolean selected = false;
            for (int i = 0; i < rebuilding.size(); i++) {
                if (rebuilding.get(i).equals(pendingRebuild)) {
                    romChecks.get(i).setChecked(true);
                    selected = true;
                    break;
                }
            }
            pendingRebuild = null;
            if (!selected) {
                Toast.makeText(this, "That game is no longer in the library", Toast.LENGTH_LONG).show();
            }
        }
        selectAll.setVisibility(labels.size() > 1 ? View.VISIBLE : View.GONE);
        updateStart();
    }

    /** the version of Pocket Native that built a game here, empty when it wasn't noted. */
    private static String builtWith(File folder) {
        try {
            return new String(readAll(new File(folder, "built.txt")), StandardCharsets.UTF_8).trim();
        } catch (IOException error) {
            return "";
        }
    }

    private void findRoms(Uri tree, String parent, int depth, List<Document> found) {
        for (Document document : children(tree, parent)) {
            String name = document.name.toLowerCase();
            if (document.folder) {
                if (depth < 4) {
                    findRoms(tree, document.id, depth + 1, found);
                }
            } else if (java.util.Arrays.stream(ROM_KINDS).anyMatch(name::endsWith)) {
                found.add(document);
            }
        }
    }

    private void updateStart() {
        long ticked = romChecks.stream().filter(CheckBox::isChecked).count();
        startButton.setEnabled(ticked > 0 && !building);
        startButton.setText(ticked > 1 ? "Start, " + ticked + " games" : "Start");
    }

    /** the ticked games built one after another by Builder, in its own process, its progress coming back here. */
    private void startBuilds() {
        ArrayList<String> uris = new ArrayList<>(), names = new ArrayList<>();
        int cia = 0;
        for (int i = 0; i < romChecks.size(); i++) {
            if (romChecks.get(i).isChecked() && updating) {
                File folder = rebuilding.get(i);
                uris.add(Uri.fromFile(new File(folder, "game.3ds")).toString());
                names.add(name(folder));
            } else if (romChecks.get(i).isChecked()) {
                Document rom = foundRoms.get(i);
                uris.add(DocumentsContract.buildDocumentUriUsingTree(buildFolder, rom.id).toString());
                names.add(rom.name);
                cia += rom.name.toLowerCase().matches(".*\\.z?cia$") ? 1 : 0;
            }
        }
        if (cia > 0 && !keysFile().isFile()) {
            new AlertDialog.Builder(this).setTitle("Console keys needed")
                    .setMessage(cia + (cia == 1 ? " of these is a .cia" : " of these are .cia files") + ", which can't be built without your console's keys. Add them with \"Add console keys\", or untick those games.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        List<File> volumes = volumes();
        if (volumes.isEmpty()) {
            Toast.makeText(this, "No storage to put the games on", Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 0);
        }
        Intent build = new Intent(this, Builder.class)
                .putStringArrayListExtra("roms", uris)
                .putStringArrayListExtra("names", names)
                .putExtra("keys", keysFile().isFile() ? keysFile().getPath() : null)
                .putExtra("jobs", buildJobs)
                .putExtra("precache", prefs().getBoolean("build_precache", true))
                .putExtra("games", new File(volumes.get(0), "games").getPath())
                .putExtra("receiver", progress)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startForegroundService(build);
        building = true;
        folderButton.setEnabled(false);
        updateStart();
        failuresLabel.setText("");
        progressBox.setVisibility(View.VISIBLE);
        currentLabel.setText("Starting...");
        currentBar.setIndeterminate(true);
        totalLabel.setText(names.size() > 1 ? "All " + names.size() + " games" : "");
        totalBar.setVisibility(names.size() > 1 ? View.VISIBLE : View.GONE);
        totalBar.setProgress(0);
    }

    /** what Builder says as it goes: a game's progress, a game done, the queue done. */
    private final ResultReceiver progress = new ResultReceiver(new Handler(Looper.getMainLooper())) {
        @Override
        protected void onReceiveResult(int code, Bundle data) {
            if (currentLabel == null) {
                return;
            }
            int index = data.getInt("index"), count = data.getInt("count");
            String name = data.getString("name", "");
            if (code == PROGRESS) {
                int done = data.getInt("done"), of = data.getInt("of");
                currentLabel.setText("Building " + name + (count > 1 ? " (" + (index + 1) + " of " + count + ")" : ""));
                currentBar.setIndeterminate(of == 0);
                if (of > 0) {
                    currentBar.setProgress(done * 1000 / of);
                }
                totalBar.setProgress((int) ((index + (of > 0 ? (double) done / of : 0)) * 1000 / count));
                totalLabel.setText(count > 1 ? index + " of " + count + " games done" : "");
                if (data.getString("note") != null) {
                    noteLabel.setText(data.getString("note"));
                }
            } else if (code == GAME_DONE) {
                String error = data.getString("error");
                if (error != null) {
                    failuresLabel.append(name + ": " + error + "\n");
                }
                takeBuiltQuietly();
            } else if (code == FINISHED) {
                building = false;
                folderButton.setEnabled(true);
                int built = data.getInt("built");
                currentBar.setIndeterminate(false);
                currentBar.setProgress(1000);
                totalBar.setProgress(1000);
                currentLabel.setText(built == count ? (count == 1 ? "Built. " : "All " + count + " built. ") + "Back to games to play." : "Built " + built + " of " + count + ".");
                totalLabel.setText("");
                noteLabel.setText(failuresLabel.length() > 0 ? "The build's log is build.log beside the games." : "");
                updateStart();
            }
        }
    };

    /** whether the builder's process is up, building. */
    private boolean busyBuilding() {
        ActivityManager manager = getSystemService(ActivityManager.class);
        for (ActivityManager.RunningAppProcessInfo process : manager.getRunningAppProcesses()) {
            // a process left cached after a build isn't building
            if (process.processName.endsWith(":builder") && process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE) {
                return true;
            }
        }
        return false;
    }

    private File keysFile() {
        return new File(getFilesDir(), "aes_keys.txt");
    }

    @Override
    protected void onResume() {
        super.onResume();
        // a builder that died never said it finished
        if (building && !busyBuilding()) {
            building = false;
            folderButton.setEnabled(true);
            updateStart();
        }
        // while the page builds, it takes each game in as it is done
        if (!building) {
            takeBuilt();
        }
    }

    /** the games built here since, taken in without a dialog, the list refreshed. */
    private void takeBuiltQuietly() {
        new Thread(() -> {
            synchronized (INCOMING) {
                for (File volume : volumes()) {
                    File[] found = new File(volume, "games").listFiles((dir, name) -> name.startsWith(".built-"));
                    for (File folder : found == null ? new File[0] : found) {
                        File incoming = new File(folder.getParentFile(), ".incoming");
                        deleteAll(incoming);
                        try {
                            if (folder.renameTo(incoming)) {
                                settle(incoming);
                            }
                        } catch (IOException error) {
                            deleteAll(incoming);
                        }
                    }
                }
            }
            runOnUiThread(this::refresh);
        }).start();
    }

    /** the games built here since, taken in as an added one is. */
    private void takeBuilt() {
        List<File> built = new ArrayList<>();
        for (File volume : volumes()) {
            File[] found = new File(volume, "games").listFiles((dir, name) -> name.startsWith(".built-"));
            if (found != null) {
                Collections.addAll(built, found);
            }
        }
        if (built.isEmpty()) {
            return;
        }
        inBackground("Adding", progress -> withCleanUp(() -> {
            for (File folder : built) {
                File incoming = new File(folder.getParentFile(), ".incoming");
                deleteAll(incoming);
                if (!folder.renameTo(incoming)) {
                    throw new IOException("could not take in " + folder.getName());
                }
                settle(incoming);
            }
            return built.size() == 1 ? "Added the game built here" : "Added " + built.size() + " games built here";
        }));
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == SAVE_EXPORT || request == SAVE_IMPORT) {
            if (result != RESULT_OK || data == null || data.getData() == null) {
                cancelSaveFlow();
                return;
            }
            if (gameProcess() != 0 || saveFlowGame == null) {
                cancelSaveFlow();
                Toast.makeText(this, "Close the running game before managing its save", Toast.LENGTH_LONG).show();
                return;
            }
            Uri saveUri = data.getData();
            File folder = saveFlowGame;
            if (request == SAVE_EXPORT) {
                runSaveWork("Exporting save", progress -> {
                    checkedSaveDirectory(folder);
                    try (OutputStream output = getContentResolver().openOutputStream(saveUri, "wt")) {
                        if (output == null) {
                            throw new IOException("the document provider did not open the backup");
                        }
                        SaveArchive.export(folder, output);
                    }
                    return "Save backup exported";
                });
            } else {
                confirmSaveImport(saveUri, folder);
            }
            return;
        }
        if (result != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (request == ADD_FOLDER) {
            inBackground("Adding", progress -> withCleanUp(() -> added(importFolder(uri, progress))));
        } else if (request == ADD_PACK) {
            inBackground("Adding", progress -> withCleanUp(() -> added(importPack(uri, progress))));
        } else if (request == BUILD_FOLDER) {
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // read while the app runs
            }
            prefs().edit().putString("build_folder", uri.toString()).apply();
            scanFolder(uri);
        } else if (request == PICK_KEYS) {
            inBackground("Adding", progress -> {
                InputStream in = getContentResolver().openInputStream(uri);
                if (in == null) {
                    throw new IOException("could not open it");
                }
                copy(in, keysFile(), "the keys", -1, null);
                return "Added your console's keys";
            });
        }
    }

    private interface Progress {
        void at(String what, long done, long total);
    }

    private interface Work {
        /** what to tell the person when it is done. */
        String run(Progress progress) throws IOException;
    }

    private static String added(int count) {
        return count == 0 ? "No game there: a game's folder holds game.3ds and title.so" : count == 1 ? "Added a game" : "Added " + count + " games";
    }

    /** runs work off the main thread with a progress bar, then says how it went. */
    private void inBackground(String title, Work work) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(16), dp(24), dp(16));
        TextView label = new TextView(this);
        label.setText("Copying...");
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        box.addView(label);
        box.addView(bar);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(box).setCancelable(false).show();
        new Thread(() -> {
            String outcome;
            try {
                outcome = work.run((what, done, total) -> runOnUiThread(() -> {
                    label.setText(what);
                    bar.setProgress(total > 0 ? (int) (done * 1000 / total) : 0);
                }));
            } catch (IOException error) {
                outcome = "That did not work: " + error.getMessage();
            }
            String shown = outcome;
            runOnUiThread(() -> {
                dialog.dismiss();
                if (shown != null) {
                Toast.makeText(this, shown, Toast.LENGTH_LONG).show();
            }
                refresh();
            });
        }).start();
    }

    /** a document in a picked tree: its id, name, kind and size. */
    private static final class Document {
        String id;
        String name;
        boolean folder;
        long size;
    }

    private List<Document> children(Uri tree, String parent) {
        List<Document> found = new ArrayList<>();
        Uri uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent);
        String[] columns = {
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        };
        try (Cursor cursor = getContentResolver().query(uri, columns, null, null, null)) {
            while (cursor != null && cursor.moveToNext()) {
                Document document = new Document();
                document.id = cursor.getString(0);
                document.name = cursor.getString(1);
                document.folder = DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(2));
                document.size = cursor.isNull(3) ? -1 : cursor.getLong(3);
                found.add(document);
            }
        }
        return found;
    }

    /** every game folder in a picked tree, a few levels down: the kit's whole output works too. */
    private int importFolder(Uri tree, Progress progress) throws IOException {
        List<List<Document>> found = new ArrayList<>();
        findGames(tree, DocumentsContract.getTreeDocumentId(tree), 0, found);
        for (List<Document> game : found) {
            Document rom = null, code = null, font = null;
            List<Document> mii = new ArrayList<>();
            for (Document document : game) {
                if ("game.3ds".equals(document.name)) {
                    rom = document;
                } else if ("title.so".equals(document.name)) {
                    code = document;
                } else if ("shared_font.bin".equals(document.name)) {
                    font = document;
                } else if (miiParts(document.name)) {
                    mii.add(document);
                }
            }
            File incoming = incoming();
            copy(open(tree, rom.id), new File(incoming, "game.3ds"), "game.3ds", rom.size, progress);
            copy(open(tree, code.id), new File(incoming, "title.so"), "title.so", code.size, progress);
            if (font != null) {
                copy(open(tree, font.id), new File(new File(incoming, "sysdata"), "shared_font.bin"), "system font", font.size, progress);
            }
            for (Document document : game) {
                if (document.name.startsWith("vertex/")) {
                    copy(open(tree, document.id), new File(incoming, document.name), "the game's shader list", document.size, progress);
                }
            }
            for (Document parts : mii) {
                copy(open(tree, parts.id), new File(new File(incoming, "sysdata"), parts.name), "Mii parts", parts.size, progress);
            }
            settle(incoming);
        }
        return found.size();
    }

    private void findGames(Uri tree, String parent, int depth, List<List<Document>> found) {
        List<Document> here = children(tree, parent);
        boolean rom = false, code = false;
        for (Document document : here) {
            rom |= "game.3ds".equals(document.name);
            code |= "title.so".equals(document.name);
        }
        if (rom && code) {
            // the system font is in sysdata beside them, the shaders the
            // kit found in the game in vertex
            List<Document> files = new ArrayList<>(here);
            for (Document document : here) {
                if (document.folder && "sysdata".equals(document.name)) {
                    files.addAll(children(tree, document.id));
                } else if (document.folder && "vertex".equals(document.name)) {
                    for (Document shader : children(tree, document.id)) {
                        shader.name = "vertex/" + shader.name;
                        files.add(shader);
                    }
                }
            }
            found.add(files);
            return;
        }
        if (depth < 4) {
            for (Document document : here) {
                if (document.folder) {
                    findGames(tree, document.id, depth + 1, found);
                }
            }
        }
    }

    private InputStream open(Uri tree, String id) throws IOException {
        InputStream in = getContentResolver().openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, id));
        if (in == null) {
            throw new IOException("could not open it");
        }
        return in;
    }

    /**
     * a pack file: a zip of a game's folder as the kit builds it, game.3ds,
     * title.so, sysdata/shared_font.bin and vertex/, in any folder inside it.
     */
    private int importPack(Uri uri, Progress progress) throws IOException {
        InputStream raw = getContentResolver().openInputStream(uri);
        if (raw == null) {
            throw new IOException("could not open it");
        }
        File incoming = incoming();
        boolean rom = false, code = false;
        try (ZipInputStream zip = new ZipInputStream(raw)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = new File(entry.getName()).getName();
                if ("game.3ds".equals(name)) {
                    copy(zip, new File(incoming, name), name, entry.getSize(), progress);
                    rom = true;
                } else if ("title.so".equals(name)) {
                    copy(zip, new File(incoming, name), name, entry.getSize(), progress);
                    code = true;
                } else if ("shared_font.bin".equals(name)) {
                    copy(zip, new File(new File(incoming, "sysdata"), name), "system font", entry.getSize(), progress);
                } else if (entry.getName().contains("/vertex/") && !entry.isDirectory()) {
                    copy(zip, new File(new File(incoming, "vertex"), name), "the game's shader list", entry.getSize(), progress);
                } else if (miiParts(name)) {
                    copy(zip, new File(new File(incoming, "sysdata"), name), "Mii parts", entry.getSize(), progress);
                }
            }
        }
        if (!rom || !code) {
            deleteAll(incoming);
            return 0;
        }
        settle(incoming);
        return 1;
    }

    /** the Mii parts the kit puts beside the system font, experimental. */
    private static boolean miiParts(String name) {
        return "CFL_Res.dat".equals(name) || "CFL_Res.placeholder.dat".equals(name);
    }

    private interface Adding {
        String run() throws IOException;
    }

    /** adding a game, the folder it was coming into gone if it failed. */
    private String withCleanUp(Adding adding) throws IOException {
        synchronized (INCOMING) {
            try {
                return adding.run();
            } catch (IOException error) {
                for (File volume : volumes()) {
                    deleteAll(new File(new File(volume, "games"), ".incoming"));
                }
                throw error;
            }
        }
    }

    /** the one .incoming folder, a game coming in at a time. */
    private static final Object INCOMING = new Object();

    /** an empty folder to copy a game into, on the volume games go on. */
    private File incoming() throws IOException {
        List<File> volumes = volumes();
        if (volumes.isEmpty()) {
            throw new IOException("no storage to put it on");
        }
        File folder = new File(new File(volumes.get(0), "games"), ".incoming");
        deleteAll(folder);
        if (!folder.mkdirs()) {
            throw new IOException("could not make " + folder);
        }
        return folder;
    }

    /** an incoming game in its place: its folder named by its title id, its code read only in the app's own storage. */
    private void settle(File incoming) throws IOException {
        String id = titleId(new File(incoming, "game.3ds"));
        File code = codeFor(id);
        code.getParentFile().mkdirs();
        // the old code stays until the new is all there
        File part = new File(code.getPath() + ".part");
        part.delete();
        File copied = new File(incoming, "title.so");
        try (InputStream in = new FileInputStream(copied)) {
            copy(in, part, "title.so", copied.length(), null);
        }
        part.setReadOnly();
        if (!part.renameTo(code)) {
            part.delete();
            throw new IOException("could not put the game's code in place");
        }
        copied.delete();
        banner(new File(incoming, "game.3ds"), incoming);
        File folder = new File(incoming.getParentFile(), id);
        if (folder.isDirectory()) {
            // a game added again keeps its saves and settings
            for (String name : new String[] {"game.3ds", "sysdata", "name.txt", "icon.png", "built.txt"}) {
                File old = new File(folder, name);
                deleteAll(old);
                File fresh = new File(incoming, name);
                if (fresh.exists() && !fresh.renameTo(old)) {
                    throw new IOException("could not move " + name);
                }
            }
            deleteAll(incoming);
        } else if (!incoming.renameTo(folder)) {
            throw new IOException("could not move it into place");
        }
    }

    /** in copied to a file, its folders made, for Builder. */
    static void copyFile(InputStream in, File to) throws IOException {
        copy(in, to, "", -1, null);
    }

    private static void copy(InputStream in, File to, String what, long total, Progress progress) throws IOException {
        to.getParentFile().mkdirs();
        byte[] buffer = new byte[1 << 20];
        long done = 0, shown = 0;
        try (OutputStream out = new FileOutputStream(to)) {
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
                done += read;
                if (progress != null && done - shown > (8 << 20)) {
                    progress.at("Copying " + what, done, total);
                    shown = done;
                }
            }
        }
        if (!(in instanceof ZipInputStream)) {
            in.close();
        }
    }

    static void deleteAll(File file) {
        File[] inside = file.listFiles();
        if (inside != null) {
            for (File child : inside) {
                deleteAll(child);
            }
        }
        file.delete();
    }

    /** the title id in a decrypted .3ds's header, as 16 hex digits. */
    private static String titleId(File rom) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(rom, "r")) {
            byte[] header = new byte[0x110];
            in.readFully(header);
            if (header[0x100] != 'N' || header[0x101] != 'C' || header[0x102] != 'S' || header[0x103] != 'D') {
                throw new IOException("game.3ds is not a decrypted .3ds");
            }
            long id = 0;
            for (int i = 7; i >= 0; i--) {
                id = (id << 8) | (header[0x108 + i] & 0xFF);
            }
            return String.format("%016X", id);
        }
    }

    /** name.txt and icon.png from the game's banner, its SMDH, when it has one. */
    private static void banner(File rom, File folder) {
        try (RandomAccessFile in = new RandomAccessFile(rom, "r")) {
            long first = u32(in, 0x120) * 0x200;
            byte[] magic = new byte[4];
            in.seek(first + 0x100);
            in.readFully(magic);
            if (!"NCCH".equals(new String(magic, StandardCharsets.US_ASCII))) {
                return;
            }
            long exefs = first + u32(in, first + 0x1A0) * 0x200;
            for (int entry = 0; entry < 10; entry++) {
                byte[] name = new byte[8];
                in.seek(exefs + entry * 16);
                in.readFully(name);
                if (!new String(name, StandardCharsets.US_ASCII).startsWith("icon")) {
                    continue;
                }
                long offset = u32(in, exefs + entry * 16 + 8);
                byte[] smdh = new byte[0x36C0];
                in.seek(exefs + 0x200 + offset);
                in.readFully(smdh);
                if (smdh[0] != 'S' || smdh[1] != 'M' || smdh[2] != 'D' || smdh[3] != 'H') {
                    return;
                }
                for (int language : new int[] {1, 0}) {
                    int at = 0x8 + language * 0x200;
                    String title = new String(smdh, at, 0x80, StandardCharsets.UTF_16LE).split("\0")[0].trim().replaceAll("\\s+", " ");
                    if (!title.isEmpty()) {
                        try (OutputStream out = new FileOutputStream(new File(folder, "name.txt"))) {
                            out.write(title.getBytes(StandardCharsets.UTF_8));
                        }
                        break;
                    }
                }
                // the large icon: 48x48 RGB565, in 8x8 tiles, each in Morton order
                int[] pixels = new int[48 * 48];
                for (int index = 0; index < 48 * 48; index++) {
                    int tile = index / 64, inside = index % 64;
                    int x = (tile % 6) * 8, y = (tile / 6) * 8;
                    for (int bit = 0; bit < 3; bit++) {
                        x += ((inside >> (2 * bit)) & 1) << bit;
                        y += ((inside >> (2 * bit + 1)) & 1) << bit;
                    }
                    int value = (smdh[0x24C0 + index * 2] & 0xFF) | ((smdh[0x24C0 + index * 2 + 1] & 0xFF) << 8);
                    int r = (value >> 11) & 31, g = (value >> 5) & 63, b = value & 31;
                    pixels[y * 48 + x] = Color.rgb((r << 3) | (r >> 2), (g << 2) | (g >> 4), (b << 3) | (b >> 2));
                }
                Bitmap icon = Bitmap.createBitmap(pixels, 48, 48, Bitmap.Config.ARGB_8888);
                try (OutputStream out = new FileOutputStream(new File(folder, "icon.png"))) {
                    icon.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                return;
            }
        } catch (IOException ignored) {
        }
    }

    private static long u32(RandomAccessFile in, long at) throws IOException {
        in.seek(at);
        byte[] bytes = new byte[4];
        in.readFully(bytes);
        return (bytes[0] & 0xFFL) | ((bytes[1] & 0xFFL) << 8) | ((bytes[2] & 0xFFL) << 16) | ((bytes[3] & 0xFFL) << 24);
    }

    /** the profiles in the app, unpacked into its own storage once a version. */
    private void unpackProfiles() {
        File titles = new File(getFilesDir(), "titles");
        String version = version();
        if (version.equals(prefs().getString("profiles", "")) && titles.isDirectory()) {
            return;
        }
        deleteAll(titles);
        try {
            unpackAssets("titles", titles);
            prefs().edit().putString("profiles", version).apply();
        } catch (IOException ignored) {
        }
    }

    /** the assets in path, folders and all, into to. */
    private void unpackAssets(String path, File to) throws IOException {
        String[] inside = getAssets().list(path);
        if (inside == null || inside.length == 0) {
            try (InputStream in = getAssets().open(path)) {
                copy(in, to, path, -1, null);
            }
            return;
        }
        for (String name : inside) {
            unpackAssets(path + "/" + name, new File(to, name));
        }
    }

    // ---- the device

    private SharedPreferences prefs() {
        return getSharedPreferences("launcher", Context.MODE_PRIVATE);
    }

    private File oneScreen() {
        return new File(new File(getFilesDir(), "config"), "one-screen");
    }

    /** the Device page in the game list's place, or the list back. */
    private void showDevice(boolean shown) {
        buildPage.setVisibility(View.GONE);
        buildButton.setSelected(false);
        devicePage.setVisibility(shown ? View.VISIBLE : View.GONE);
        gamesPage.setVisibility(shown ? View.GONE : View.VISIBLE);
        deviceButton.setSelected(shown);
        if (!shown) {
            return;
        }
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, 0, 0, dp(16));
        EditText settingsSearch = new EditText(this);
        settingsSearch.setSingleLine(true);
        settingsSearch.setTextColor(Color.WHITE);
        settingsSearch.setHintTextColor(0xFF999999);
        settingsSearch.setHint("Search Device settings");
        settingsSearch.setContentDescription("Search Device settings");
        settingsSearch.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        settingsSearch.setPadding(dp(12), 0, dp(12), 0);
        page.addView(settingsSearch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        LinearLayout displayGroup = settingsGroup("Screen & display");
        page.addView(displayGroup);
        String[] orientations = {"auto", "landscape", "portrait"};
        addSearchable(displayGroup, choice("Orientation", "How games are held. Auto turns with the device.",
                new String[] {"Auto", "Landscape", "Portrait"},
                indexOf(orientations, prefs().getString("orientation", "auto")), true,
                which -> prefs().edit().putString("orientation", orientations[which]).apply()),
                "orientation device turns auto landscape portrait");
        String[] aspects = {"Original", "Integer", "FourThree", "SixteenTen", "SixteenNine", "Stretch"};
        addSearchable(displayGroup, choice("Aspect ratio", "The screens' shape: as on the 3DS, scaled by whole pixels, the top one wider or narrower, or both stretched to fill.",
                new String[] {"Original", "Integer scale", "4:3", "16:10", "16:9", "Stretch"},
                indexOf(aspects, setting("aspect", "\"Original\"").replace("\"", "")), true,
                which -> putSetting("aspect", "\"" + aspects[which] + "\"")),
                "aspect ratio screen shape original integer 4:3 16:10 16:9 stretch");
        String[] resolutions = {"Native", "1.25x", "1.5x", "1.75x", "2x", "2.25x", "2.5x", "2.75x", "3x", "3.25x", "3.5x"};
        int resolution = 0;
        try {
            resolution = (int) Math.round((Double.parseDouble(setting("resolution", "1.0")) - 1.0) * 4.0);
        } catch (NumberFormatException ignored) {
        }
        addSearchable(displayGroup, choice("Resolution", "How sharp the 3D is drawn, times the 3DS's own. Higher takes more of the GPU.",
                resolutions, Math.max(0, Math.min(resolution, resolutions.length - 1)), true,
                which -> putSetting("resolution", String.valueOf(1.0 + which * 0.25))),
                "resolution sharp 3d gpu native scale");
        addSearchable(displayGroup, choice("Smooth scaling", "Blends the pixels as the screens are scaled to fit. Off is sharper, with uneven pixels.",
                new String[] {"On", "Off"}, "false".equals(setting("smooth", "true")) ? 1 : 0, true,
                which -> putSetting("smooth", which == 0 ? "true" : "false")),
                "smooth scaling blends pixels sharp");
        boolean second = getSystemService(DisplayManager.class).getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).length > 0;
        addSearchable(displayGroup, choice("Screens", second ? "With a second display, the bottom screen can go on it by itself." : "For handhelds with a second display. This one has one.",
                new String[] {"Bottom on the second", "Both on this one"}, oneScreen().exists() ? 1 : 0, second,
                which -> {
                    File flag = oneScreen();
                    if (which == 0) {
                        flag.delete();
                    } else {
                        flag.getParentFile().mkdirs();
                        try {
                            new FileOutputStream(flag).close();
                        } catch (IOException ignored) {
                        }
                    }
                }), "screens second display bottom both");

        LinearLayout controlsGroup = settingsGroup("Controls");
        page.addView(controlsGroup);
        addSearchable(controlsGroup, choice("Touch controls", "Buttons and a circle pad on the screen. They hide while a gamepad is used.",
                new String[] {"On", "Off"}, "false".equals(setting("touch_controls", "true")) ? 1 : 0, true,
                which -> putSetting("touch_controls", which == 0 ? "true" : "false")),
                "touch controls buttons circle pad gamepad");

        LinearLayout diagnosticsGroup = settingsGroup("Diagnostics");
        page.addView(diagnosticsGroup);
        Button copyLogs = button("Copy game logs to Downloads", v -> copyLogs());
        copyLogs.setMinimumHeight(dp(48));
        addSearchable(diagnosticsGroup, copyLogs, "copy game logs to downloads diagnostics report");

        TextView note = new TextView(this);
        note.setText("Changes take effect the next time a game starts. More settings are in the menu in game, the Menu button or Back, where Edit touch controls moves and sizes them.\n\nPocket Native " + version());
        note.setTextColor(0xFF777777);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        note.setPadding(dp(16), dp(20), dp(16), 0);
        note.setTag("device-settings-note");
        page.addView(note);
        settingsSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                filterDeviceSettings(page, value.toString());
            }

            @Override
            public void afterTextChanged(Editable value) {}
        });
        filterDeviceSettings(page, "");
        devicePage.removeAllViews();
        devicePage.addView(page);
    }

    private LinearLayout settingsGroup(String title) {
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        TextView heading = text(title, 19, Color.WHITE);
        heading.setPadding(dp(16), dp(20), dp(16), 0);
        group.addView(heading);
        group.setTag("device-settings-group");
        return group;
    }

    private void addSearchable(LinearLayout group, View setting, String searchTerms) {
        String category = ((TextView) group.getChildAt(0)).getText().toString();
        StringBuilder terms = new StringBuilder(category).append(' ').append(searchTerms);
        appendSearchText(setting, terms);
        setting.setTag(terms.toString().toLowerCase(Locale.ROOT));
        group.addView(setting);
    }

    private void appendSearchText(View view, StringBuilder terms) {
        if (view instanceof TextView) {
            terms.append(' ').append(((TextView) view).getText());
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                appendSearchText(group.getChildAt(i), terms);
            }
        }
    }

    private void filterDeviceSettings(LinearLayout page, String query) {
        String needle = query.trim().toLowerCase(Locale.ROOT);
        for (int i = 1; i < page.getChildCount(); i++) {
            View child = page.getChildAt(i);
            if ("device-settings-note".equals(child.getTag())) {
                child.setVisibility(needle.isEmpty() ? View.VISIBLE : View.GONE);
                continue;
            }
            if (!(child instanceof LinearLayout) || !"device-settings-group".equals(child.getTag())) {
                continue;
            }
            LinearLayout group = (LinearLayout) child;
            boolean hasMatch = needle.isEmpty();
            for (int row = 1; row < group.getChildCount(); row++) {
                View item = group.getChildAt(row);
                Object tag = item.getTag();
                boolean matches = needle.isEmpty();
                if (!matches && tag instanceof String) {
                    matches = true;
                    for (String term : needle.split("\\s+")) {
                        if (!((String) tag).contains(term)) {
                            matches = false;
                            break;
                        }
                    }
                }
                item.setVisibility(matches ? View.VISIBLE : View.GONE);
                hasMatch |= matches;
            }
            group.setVisibility(hasMatch ? View.VISIBLE : View.GONE);
        }
    }

    /** Export the existing latest-game bundle, or a report for one title. */
    private void copyLogs() {
        copyLogs(null, false);
    }

    private void copyLogs(File selectedGame) {
        copyLogs(selectedGame, false);
    }

    private void copyLogs(File selectedGame, boolean share) {
        new Thread(() -> {
            File game = selectedGame == null ? mostRecentGame() : selectedGame;
            String report = selectedGame == null ? buildLogBundle(game) : buildDiagnosticReport(game);
            String filename = selectedGame == null ? "pocket-native-logs.txt"
                    : "pocket-native-" + selectedGame.getName() + "-report.txt";
            String said;
            try {
                android.content.ContentResolver resolver = getContentResolver();
                Uri downloads = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                try {
                    resolver.delete(downloads, android.provider.MediaStore.MediaColumns.DISPLAY_NAME
                            + "=?", new String[] {filename});
                } catch (SecurityException ignored) {
                    // A file from an earlier install stays beside the new one.
                }
                android.content.ContentValues values = new android.content.ContentValues();
                values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, filename);
                values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                Uri copy = resolver.insert(downloads, values);
                if (copy == null) {
                    throw new IOException("Downloads took no new file");
                }
                try (OutputStream out = resolver.openOutputStream(copy)) {
                    if (out == null) {
                        throw new IOException("Downloads did not open the report");
                    }
                    out.write(report.getBytes(StandardCharsets.UTF_8));
                }
                if (share && selectedGame != null) {
                    Uri reportUri = copy;
                    runOnUiThread(() -> {
                        Intent send = new Intent(Intent.ACTION_SEND);
                        send.setType("text/plain");
                        send.putExtra(Intent.EXTRA_SUBJECT, "Pocket Native report: " + name(selectedGame));
                        send.putExtra(Intent.EXTRA_STREAM, reportUri);
                        send.setClipData(android.content.ClipData.newRawUri("Game report", reportUri));
                        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try {
                            startActivity(Intent.createChooser(send, "Share game report"));
                        } catch (android.content.ActivityNotFoundException error) {
                            Toast.makeText(this, "No app can share this report", Toast.LENGTH_LONG).show();
                        }
                    });
                    return;
                }
                said = game == null ? "No game log yet, Android's notes copied to Downloads"
                        : "Logs copied to Downloads as " + filename;
            } catch (IOException e) {
                said = "Could not copy the logs, " + e.getMessage();
            }
            String shown = said;
            runOnUiThread(() -> Toast.makeText(this, shown, Toast.LENGTH_LONG).show());
        }).start();
    }

    private String buildLogBundle(File game) {
        StringBuilder report = new StringBuilder("Pocket Native " + version() + ", "
                + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + "\n");
        appendExitInfo(report);
        appendGameLogs(report, game);
        return report.toString();
    }

    private String buildDiagnosticReport(File game) {
        StringBuilder report = new StringBuilder("Pocket Native game report\n")
                .append(gameDiagnosticSummary(game)).append("\n\nRecent Android process exits:\n");
        appendExitInfo(report);
        appendGameLogs(report, game);
        return report.toString();
    }

    private void appendExitInfo(StringBuilder report) {
        for (android.app.ApplicationExitInfo exit : getSystemService(ActivityManager.class)
                .getHistoricalProcessExitReasons(null, 0, 10)) {
            report.append(exit.getProcessName()).append(" ended ")
                    .append(new java.util.Date(exit.getTimestamp())).append(", reason ")
                    .append(exit.getReason()).append(", status ").append(exit.getStatus())
                    .append(", ").append(exit.getDescription()).append('\n');
        }
    }

    private void appendGameLogs(StringBuilder report, File game) {
        if (game == null) {
            report.append("\nNo game folder or logs found.\n");
            return;
        }
        boolean found = false;
        for (String path : new String[] {"data/panic.txt", "data/log.prev.txt", "data/log.txt"}) {
            File file = new File(game, path);
            if (!file.isFile()) {
                continue;
            }
            found = true;
            report.append("\n== ").append(game.getName()).append('/').append(path)
                    .append(" (last up to 1 MiB)\n");
            try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
                long start = Math.max(0, in.length() - (1 << 20));
                byte[] bytes = new byte[(int) (in.length() - start)];
                in.seek(start);
                in.readFully(bytes);
                report.append(new String(bytes, StandardCharsets.UTF_8));
                if (bytes.length > 0 && bytes[bytes.length - 1] != '\n') {
                    report.append('\n');
                }
            } catch (IOException e) {
                report.append(e).append('\n');
            }
        }
        if (!found) {
            report.append("\nNo logs are present for ").append(game.getName()).append(".\n");
        }
    }

    private File mostRecentGame() {
        File last = null;
        for (File volume : volumes()) {
            File[] folders = new File(volume, "games").listFiles();
            for (File folder : folders == null ? new File[0] : folders) {
                File log = new File(folder, "data/log.txt");
                if (log.lastModified() > (last == null
                        ? 0 : new File(last, "data/log.txt").lastModified())) {
                    last = folder;
                }
            }
        }
        return last;
    }

    private interface Pick {
        void picked(int which);
    }

    /**
     * a setting: its name, what it does, and a button for each choice, three
     * to a row, the one chosen lit.
     */
    private View choice(String title, String help, String[] labels, int chosen, boolean enabled, Pick pick) {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setPadding(dp(16), dp(16), dp(16), 0);
        TextView name = new TextView(this);
        name.setText(title);
        name.setTextColor(Color.WHITE);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        section.addView(name);
        TextView about = new TextView(this);
        about.setText(help);
        about.setTextColor(0xFF999999);
        about.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        section.addView(about);
        List<Button> buttons = new ArrayList<>();
        // as many to a row as fit at 110dp each, the rows even
        int fit = Math.max(2, (getResources().getConfiguration().screenWidthDp - 32) / 110);
        int rows = (labels.length + fit - 1) / fit;
        int across = (labels.length + rows - 1) / rows;
        LinearLayout row = null;
        for (int i = 0; i < labels.length; i++) {
            if (i % across == 0) {
                row = new LinearLayout(this);
                row.setPadding(0, dp(8), 0, 0);
                section.addView(row);
            }
            final int which = i;
            Button button = button(labels[i], v -> {
                for (Button other : buttons) {
                    other.setSelected(other == v);
                }
                pick.picked(which);
            });
            button.setSelected(i == chosen);
            button.setEnabled(enabled);
            button.setAlpha(enabled ? 1f : 0.4f);
            buttons.add(button);
            row.addView(button, weight());
        }
        return section;
    }

    private static int indexOf(String[] values, String value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return i;
            }
        }
        return 0;
    }

    /** the settings every game shares, which the menu in game sets too. */
    private File settingsFile() {
        return new File(new File(getFilesDir(), "config"), "settings.toml");
    }

    /** a setting's value as settings.toml has it, quotes and all. */
    private String setting(String key, String fallback) {
        try {
            for (String line : new String(readAll(settingsFile()), StandardCharsets.UTF_8).split("\n")) {
                String[] parts = line.split("=", 2);
                if (parts.length == 2 && parts[0].trim().equals(key)) {
                    return parts[1].trim();
                }
            }
        } catch (IOException ignored) {
        }
        return fallback;
    }

    /** a setting's value into settings.toml, at the top, where no table holds it. */
    private void putSetting(String key, String value) {
        File file = settingsFile();
        List<String> lines = new ArrayList<>();
        try {
            for (String line : new String(readAll(file), StandardCharsets.UTF_8).split("\n")) {
                String[] parts = line.split("=", 2);
                if (!line.isEmpty() && !(parts.length == 2 && parts[0].trim().equals(key))) {
                    lines.add(line);
                }
            }
        } catch (IOException ignored) {
            // none yet, the games' defaults hold
        }
        lines.add(0, key + " = " + value);
        file.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write((String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException error) {
            Toast.makeText(this, "Could not save the setting: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration changed) {
        super.onConfigurationChanged(changed);
        // turned: the choices laid out again for the new width
        if (devicePage.getVisibility() == View.VISIBLE) {
            showDevice(true);
        }
    }

    @Override
    public void onBackPressed() {
        if (devicePage.getVisibility() == View.VISIBLE) {
            showDevice(false);
        } else if (buildPage.getVisibility() == View.VISIBLE) {
            showBuild(false);
        } else {
            super.onBackPressed();
        }
    }

    // ---- updating

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception error) {
            return "0";
        }
    }

    /** whether release version a, as 1.2.3, is newer than b. */
    private static boolean newer(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? parse(x[i]) : 0, q = i < y.length ? parse(y[i]) : 0;
            if (p != q) {
                return p > q;
            }
        }
        return false;
    }

    private static int parse(String number) {
        try {
            return Integer.parseInt(number.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException error) {
            return 0;
        }
    }

    private void update() {
        Toast.makeText(this, "Looking for a new version...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String message = null;
            try {
                HttpURLConnection connection = (HttpURLConnection) new URL(RELEASES).openConnection();
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                JSONObject release;
                try (InputStream in = connection.getInputStream()) {
                    java.io.ByteArrayOutputStream text = new java.io.ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        text.write(buffer, 0, read);
                    }
                    release = new JSONObject(text.toString("UTF-8"));
                }
                String latest = release.getString("tag_name").replaceFirst("^v", "");
                String apk = null;
                JSONArray assets = release.getJSONArray("assets");
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.getJSONObject(i);
                    if (asset.getString("name").endsWith(".apk")) {
                        apk = asset.getString("browser_download_url");
                    }
                }
                if (!newer(latest, version())) {
                    message = "Pocket Native " + version() + " is the latest";
                } else if (apk == null) {
                    message = "Pocket Native " + latest + " is out, but has no Android app yet";
                } else {
                    String url = apk;
                    runOnUiThread(() -> new AlertDialog.Builder(this)
                            .setTitle("Pocket Native " + latest)
                            .setMessage("Download and install it? Your games and saves stay.")
                            .setPositiveButton("Update", (dialog, which) -> download(url))
                            .setNegativeButton("Not now", null)
                            .show());
                }
            } catch (Exception error) {
                message = "Could not reach GitHub: " + error.getMessage();
            }
            String shown = message;
            if (shown != null) {
                runOnUiThread(() -> Toast.makeText(this, shown, Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void download(String url) {
        inBackground("Updating", progress -> {
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            File apk = new File(getCacheDir(), "update.apk");
            try (InputStream in = connection.getInputStream()) {
                copy(in, apk, "the update", connection.getContentLengthLong(), progress);
            }
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            int id = installer.createSession(new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL));
            try (PackageInstaller.Session session = installer.openSession(id)) {
                try (OutputStream out = session.openWrite("pocket-native.apk", 0, apk.length()); InputStream in = new FileInputStream(apk)) {
                    byte[] buffer = new byte[1 << 20];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        out.write(buffer, 0, read);
                    }
                    session.fsync(out);
                }
                Intent done = new Intent(this, Launcher.class).setAction("installed");
                PendingIntent pending = PendingIntent.getActivity(this, 0, done, PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                session.commit(pending.getIntentSender());
            }
            return null;
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        playShortcut(intent);
        // the installer asks the person first, through the intent it sends back
        if ("installed".equals(intent.getAction())
                && intent.getIntExtra(PackageInstaller.EXTRA_STATUS, 0) == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = (Intent) intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                startActivity(confirm);
            }
        }
    }
}
