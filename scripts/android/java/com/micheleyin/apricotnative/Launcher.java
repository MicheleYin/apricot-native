package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.pm.PackageInstaller;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Insets;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Icon;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.os.Looper;
import android.os.ResultReceiver;
import android.os.Environment;
import android.provider.Settings;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.ZipInputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Apricot Native's launcher: packs listed from a packs folder, loose dumps
 * read from an originals folder, Settings for the device, and a Build queue.
 * A game plays in Game, in a process of its own.
 *
 * Each settled pack is a folder named after its title ID under the packs
 * folder (Settings > Storage): game.3ds, sysdata/ and data/, with name.txt
 * and icon.png from the banner. Original dumps stay under the originals
 * folder until you build; Build writes new packs into the packs folder.
 * Recompiled code goes in code/ in the app's own storage.
 */
public final class Launcher extends Activity {
    private static final String GAME_SETTINGS_TRACE_TAG = "ApricotGameSettings";
    private static final String RESET_AMIIBO_DATA_ACTION = "reset-amiibo-data-";
    private static final int PICK_KEYS = 4;
    private static final int SAVE_EXPORT = 5;
    private static final int SAVE_IMPORT = 6;
    private static final int PICK_STORAGE_FOLDER = 7;
    private static final int SAVE_REPORT = 9;
    private static final int SAVE_BUILD_LOG = 10;
    private static final int IMPORT_MOD = 20;
    private static final int IMPORT_CHEATS = 21;
    private static final int IMPORT_TEXTURES = 22;
    private static final int IMPORT_GPU_DRIVER = 23;
    private static final int IMPORT_FILTERS = 24;
    private static final String[] DEVICE_SECTIONS = {
        "Library & storage", "Screen & display", "Performance", "Advanced", "Controls",
        "3DS system", "App", "Help", "About"
    };

    private static final class DeviceSettingsData {
        final Map<String, String> values;
        final List<PageModels.ProfileOptionDefault> profileOptions;

        DeviceSettingsData(Map<String, String> values,
                List<PageModels.ProfileOptionDefault> profileOptions) {
            this.values = values;
            this.profileOptions = profileOptions;
        }
    }

    private static final class DeviceSettingTag {
        final String key;
        final String searchTerms;
        final String description;

        DeviceSettingTag(String key, String searchTerms, String description) {
            this.key = key;
            this.searchTerms = searchTerms;
            this.description = description;
        }
    }

    private static final class GameSettingInfo {
        final String sectionId;
        final String section;
        final String label;
        final String description;
        final String value;
        final String valueLabel;
        final boolean followsDefault;
        final List<String> choices;

        GameSettingInfo(String section, String label, String description, String value,
                boolean followsDefault, List<String> choices) {
            this("", section, label, description, value, followsDefault, choices, null);
        }

        GameSettingInfo(String sectionId, String section, String label, String description,
                String value, boolean followsDefault, List<String> choices) {
            this(sectionId, section, label, description, value, followsDefault, choices, null);
        }

        GameSettingInfo(String sectionId, String section, String label, String description,
                String value, boolean followsDefault, List<String> choices, String valueLabel) {
            this.sectionId = sectionId == null ? "" : sectionId;
            this.section = section;
            this.label = label;
            this.description = description == null ? "" : description;
            this.value = value;
            this.followsDefault = followsDefault;
            this.choices = choices;
            String resolvedValueLabel = valueLabel == null
                    ? PageModels.onOffLabel(value) : valueLabel;
            this.valueLabel = followsDefault && !resolvedValueLabel.startsWith("Default")
                    ? "Default · " + resolvedValueLabel : resolvedValueLabel;
        }

        String displayValue() {
            return valueLabel;
        }
    }

    /** Storage facts available to the build-progress view without moving its rendering here. */
    static final class BuildProgressStorageMetadata {
        final String outputTargetPath;
        final long currentBuildBytes;
        final boolean currentBuildBytesAvailable;
        final long outputVolumeFreeBytes;
        final String error;
        final String currentBuildError;

        BuildProgressStorageMetadata(StorageUsage.OutputSpace output, String currentBuildError) {
            outputTargetPath = output.targetPath;
            currentBuildBytes = output.currentGameBytes;
            currentBuildBytesAvailable = output.currentGameBytesAvailable;
            outputVolumeFreeBytes = output.freeBytes;
            error = output.error;
            this.currentBuildError = currentBuildError == null ? "" : currentBuildError;
        }
    }

    /** a shortcut's intent: the game in the "game" extra, played at once. */
    private static final String PLAY_GAME = "com.micheleyin.apricotnative.PLAY";
    /** Builder FGS notification tap → open Builds (Now). */
    static final String EXTRA_OPEN_BUILDS = "open_builds";
    /** Texture notification tap → that game's Mods, cheats, textures page. */
    static final String EXTRA_OPEN_TEXTURES = "open_textures";
    static final String EXTRA_TEXTURE_GAME = "texture_game";

    private final List<File> games = new ArrayList<>();
    /** Loose ROM dumps under originals, shown as Build needed covers. */
    private final List<File> looseDumps = new ArrayList<>();
    private final List<File> displayedGames = new ArrayList<>();
    private final List<File> displayedDumps = new ArrayList<>();
    private volatile StorageUsage.Report storageUsageReport;
    private volatile StorageUsage.OutputSpace packsRootSpace;
    private volatile StorageUsage.OutputSpace originalsRootSpace;
    private boolean storageScanInFlight;
    private boolean storageScanPending;
    private final List<Consumer<StorageUsage.Report>> storageReportWaiters = new ArrayList<>();
    private volatile BuildProgressStorageMetadata buildStorageMetadata;
    private String buildStorageRequestKey = "";
    private boolean buildStorageScanInFlight;
    private long buildStorageLastScanElapsedMs;
    private File selectedDump;
    private volatile boolean saveFlowActive;
    private volatile boolean storageMoveActive;
    private final TextureQueue.Listener textureListener = this::onTextureQueue;
    private final java.util.Map<String, Boolean> textureUnread = new java.util.HashMap<>();
    private final java.util.Set<String> textureUnreadScanning = new java.util.HashSet<>();
    private String textureLayoutSignature = "";
    private String announcedTextureJob = "";
    private TextView textureProgressView;
    private TextView textureUnreadView;
    private LinearLayout textureQueueSummary;
    private File saveFlowGame;
    private SaveInterop.Kind saveFlowExportKind = SaveInterop.Kind.APRICOT_NATIVE;
    private File saveFlowImportSpool;
    private File pendingReportSaveGame;
    private boolean reportSavePending;
    private GameList list;
    private GridView gameGridView;
    private File selectedGame;
    private TextView empty;
    private TextView libraryCount;
    private int libraryFilter;
    private String libraryQuery = "";
    private LibraryPage libraryPage;
    private int libraryLayoutWidthDp = -1;
    private int libraryLayoutHeightDp = -1;
    private int libraryLayoutSmallestWidthDp = -1;
    /** the game list, and Settings in its place while that destination is open. */
    private View gamesPage;
    private FrameLayout devicePage;
    private LinearLayout launcherRoot;
    private FrameLayout toolbarHost;
    private LinearLayout settingsButton;
    private View screensOffButton;
    private View.OnClickListener settingsAction;
    private boolean resumedBefore;
    private AlertDialog gameSettingsDialog;
    private AlertDialog gameSettingsChoiceDialog;
    private AlertDialog gameSettingsConfirmDialog;
    private int deviceSection;
    private int gameSettingsSection;
    private boolean deviceNavFocused;
    private boolean gameSettingsNavFocused;
    private String deviceFocusKey = "";
    private String deviceSettingFocusLabel = "";
    /** SettingsPage row currently explained on the second display ({@code sectionId}). */
    private String deviceFocusSectionId = "";
    /** SettingsPage row currently explained on the second display ({@code itemId}). */
    private String deviceFocusItemId = "";
    private String deviceSearchText = "";
    private static final String STATE_DEVICE_SETTINGS_VISIBLE = "device_settings_visible";
    private static final String STATE_DEVICE_SETTINGS_SCROLL_Y = "device_settings_scroll_y";
    private static final String STATE_GAME_PAGE_VISIBLE = "game_page_visible";
    private static final String STATE_GAME_PAGE_ID = "game_page_id";
    private static final String STATE_GAME_PAGE_OVERVIEW = "game_page_overview";
    private static final String STATE_GAME_PAGE_AREA = "game_page_area";
    private static final String STATE_GAME_PAGE_SCROLL_Y = "game_page_scroll_y";
    private String gameSettingsFocusId = "";
    private String gameSettingsSectionName = "";
    private File gameSettingsFocusFolder;
    private final Map<String, GameSettingInfo> gameSettingsRows = new LinkedHashMap<>();
    private Amiibo3dsDb amiibo3dsDatabase;
    private final Map<String, String> gameSettingsFirstRow = new LinkedHashMap<>();
    private File activeGamePageFolder;
    private String activeGameAreaId;
    private String activeGameSettingsArea = GamePage.AREA_PROFILE_OPTIONS;
    private GamePage.Model activeGamePageModel;
    private GamePage.Callbacks activeGamePageCallbacks;
    private String focusedGameAreaId = "";
    private String focusedGameActionId = "";
    private boolean gamePlayFocused;
    private String gameAreaSummaryId = "";
    private Map<String, String> gameAreaSummaryCache = Collections.emptyMap();
    private String gameSettingsSearchText = "";
    private boolean gameOverviewVisible;
    private boolean gameSettingsPageVisible;
    private Configuration lastGamePageConfiguration;
    /** Builds page (Now / History) covering the library body. */
    private boolean buildsPageVisible;
    /** GPU drivers page covering Settings or a game's Graphics page. */
    private boolean driversPageVisible;
    private DriversPage driversPage;
    private File driversReturnGame;
    private String driversReturnArea;
    /** File picker opened from the drivers page; restore that page when it returns. */
    private boolean driverImportPending;
    private File driverImportGame;
    private String driverImportArea;
    /** Keep the drivers page up while the file picker closes and for a moment after. */
    private long driversHoldUntil;
    private final LibraryYPress libraryYPress = new LibraryYPress();
    private BuildsPage buildsPage;
    /** Game page to restore when Back leaves Builds; null returns to the library. */
    private BuildsReturn.Target buildsReturn;
    /** Game page › Saves: export / import / clear / per-game save folder. */
    private boolean gameSavesPageVisible;
    private SettingsPage deviceSettingsPage;
    private SettingsPage gameSettingsPage;
    private boolean deviceAtHub = true;
    private BananaBackgroundView bananaBackground;
    private AlertDialog deviceSettingChoiceDialog;
    private boolean launcherResumed;
    private LauncherSecondDisplay launcherSecondDisplay;
    private String pendingFolderKind;
    private File pendingFolderGame;
    private String launcherSecondDisplaySignature;
    private String launcherSecondDisplayIconPath;
    private Bitmap launcherSecondDisplayIcon;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        boolean restoreDriversPage = state != null
                && (state.getBoolean("drivers_page_visible", false)
                || state.getBoolean("driver_import_pending", false));
        File restoredDriversGame = null;
        String restoredDriversArea = null;
        if (restoreDriversPage) {
            String gamePath = state.getString("drivers_return_game", "");
            if (gamePath != null && !gamePath.isEmpty()) restoredDriversGame = new File(gamePath);
            restoredDriversArea = state.getString("drivers_return_area", null);
            driverImportPending = state.getBoolean("driver_import_pending", false);
            String importGame = state.getString("driver_import_game", "");
            if (importGame != null && !importGame.isEmpty()) driverImportGame = new File(importGame);
            driverImportArea = state.getString("driver_import_area", null);
        }
        boolean restoreDeviceSettings = state != null && !restoreDriversPage
                && state.getBoolean(STATE_DEVICE_SETTINGS_VISIBLE, false);
        int restoredDeviceSettingsScrollY = 0;
        if (restoreDeviceSettings) {
            deviceAtHub = state.getBoolean("device_at_hub", true);
            deviceSection = state.getInt("device_section", 0);
            deviceSearchText = state.getString("device_search_text", "");
            deviceNavFocused = state.getBoolean("device_nav_focused", false);
            deviceFocusSectionId = state.getString("device_focus_section_id", "");
            deviceFocusItemId = state.getString("device_focus_item_id", "");
            deviceSettingFocusLabel = state.getString("device_focus_label", "");
            restoredDeviceSettingsScrollY = state.getInt(STATE_DEVICE_SETTINGS_SCROLL_Y, 0);
        }
        boolean restoreGamePage = state != null && !restoreDriversPage && !restoreDeviceSettings
                && state.getBoolean(STATE_GAME_PAGE_VISIBLE, false);
        String restoredGamePageId = restoreGamePage ? state.getString(STATE_GAME_PAGE_ID, "") : "";
        boolean restoredGameOverview = restoreGamePage
                && state.getBoolean(STATE_GAME_PAGE_OVERVIEW, true);
        String restoredGameArea = restoreGamePage ? state.getString(STATE_GAME_PAGE_AREA, "") : "";
        int restoredGamePageScrollY = restoreGamePage
                ? state.getInt(STATE_GAME_PAGE_SCROLL_Y, 0) : 0;
        BuildTrace.installCrashHook(this);
        BuildTrace.mark(this, "launcher onCreate sdk=" + Build.VERSION.SDK_INT
                + " app=" + version());
        unpackProfiles();
        Haptics.refresh(this);
        Motion.refresh(this);
        LinearLayout root = new LinearLayout(this);
        launcherRoot = root;
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PocketUi.background(this));
        int rootPaddingLeft = root.getPaddingLeft();
        int rootPaddingTop = root.getPaddingTop();
        int rootPaddingRight = root.getPaddingRight();
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(rootPaddingLeft + safe.left, rootPaddingTop + safe.top,
                    rootPaddingRight + safe.right, view.getPaddingBottom());
            return insets;
        });

        settingsButton = new LinearLayout(this);
        settingsButton.setOrientation(LinearLayout.VERTICAL);
        settingsButton.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView settingsIcon = PocketUi.iconButton(this, "pi_settings", "Settings (X)",
                PocketUi.Kind.QUIET, view -> {
                    if (settingsAction != null) settingsAction.onClick(view);
                });
        settingsButton.addView(settingsIcon);
        TextView settingsLabel = PocketUi.text(this, "Settings · X", 10,
                PocketUi.accentColor(this), 700);
        settingsLabel.setGravity(Gravity.CENTER);
        settingsLabel.setSingleLine(true);
        settingsButton.addView(settingsLabel);
        settingsAction = v -> showDevice(true);
        settingsButton.setOnClickListener(v -> {
            if (settingsAction != null) settingsAction.onClick(v);
        });
        toolbarHost = new FrameLayout(this);
        root.addView(toolbarHost, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        showLibraryChrome();

        FrameLayout body = new FrameLayout(this);
        bananaBackground = new BananaBackgroundView(this);
        bananaBackground.setRunning(true);
        body.addView(bananaBackground, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        GameArt.setIcons(new GameArt.Icons() {
            @Override public File iconFor(String titleId) {
                File folder = findGame(titleId);
                if (folder == null) return null;
                File icon = new File(folder, "icon.png");
                return icon.isFile() ? icon : null;
            }
            @Override public String latestTitleId() {
                return RecentGames.latest(Launcher.this);
            }
        });
        libraryPage = new LibraryPage(this,
                new LibraryPage.Model("", libraryFilter, "", "", Collections.emptyList()),
                new LibraryPage.Callbacks() {
                    @Override public void onSearchChanged(String query) {
                        libraryQuery = query;
                        updateGameList();
                    }

                    @Override public void onFilterChanged(int filter) {
                        libraryFilter = filter;
                        updateGameList();
                    }

                    @Override public void onSortChanged(String sort) {
                        prefs().edit().putString("library_sort",
                                LibrarySort.MODES[LibrarySort.index(sort)]).apply();
                        updateGameList();
                    }

                    @Override public void onGroupSortChanged(boolean grouped) {
                        prefs().edit().putBoolean("library_sort_grouped", grouped).apply();
                        updateGameList();
                    }

                    @Override public void onViewChanged(int view) {
                        prefs().edit().putString("library_view", HomeViews.key(view)).apply();
                        updateGameList();
                    }

                    @Override public void onZoomChanged(int view, int zoom) {
                        prefs().edit().putInt("library_zoom_" + HomeViews.key(view), zoom).apply();
                        updateGameList();
                    }

                    @Override public void onBuildAll() {
                        buildAllFromHome();
                    }

                    @Override public void onGameSelected(String gameId) {
                        if (isDumpId(gameId)) {
                            selectedDump = findDump(gameId);
                            selectedGame = null;
                            updateLauncherSecondDisplay();
                            return;
                        }
                        selectedDump = null;
                        File folder = findGame(gameId);
                        if (folder != null) selectGame(folder);
                        GameArt.focus(gameId);
                    }

                    @Override public void onBuild(String gameId) {
                        if (isDumpId(gameId)) {
                            File dump = findDump(gameId);
                            if (dump != null) showDumpManageSheet(dump);
                            return;
                        }
                        File folder = findGame(gameId);
                        if (folder != null) playOrBuild(folder);
                    }

                    @Override public void onSetupChoosePacks() {
                        requestFolderSelection("game_root", null);
                    }

                    @Override public void onSetupChooseOriginals() {
                        requestFolderSelection("originals_root", null);
                    }

                    @Override public void onSetupAddKeys() {
                        startActivityForResult(openable(), PICK_KEYS);
                    }

                    @Override public void onPlay(String gameId) {
                        if (isDumpId(gameId)) {
                            File dump = findDump(gameId);
                            if (dump != null) showDumpManageSheet(dump);
                            return;
                        }
                        File folder = findGame(gameId);
                        if (folder != null) play(folder);
                    }

                    @Override public void onOpenDetails(String gameId) {
                        if (isDumpId(gameId)) {
                            File dump = findDump(gameId);
                            if (dump != null) showDumpManageSheet(dump);
                            return;
                        }
                        File folder = findGame(gameId);
                        if (folder != null) showGameDetails(folder);
                    }

                    @Override public void onOpenBuildProgress(String gameId) {
                        if (gameId != null) {
                            if (isDumpId(gameId)) {
                                selectedDump = findDump(gameId);
                                selectedGame = null;
                            } else {
                                selectedDump = null;
                                File folder = findGame(gameId);
                                if (folder != null) selectGame(folder);
                            }
                        }
                        showBuildsPage(gameId);
                    }

                    @Override public void onLibraryFolderAction() {
                        libraryFolderAction();
                    }

                    @Override public void onScreensOff() {
                        showScreensOff();
                    }

                    @Override public void onSettingsShortcut() {
                        showDevice(true);
                    }
                });
        gamesPage = libraryPage.view();
        body.addView(gamesPage);
        showLibraryChrome();
        devicePage = new FrameLayout(this);
        devicePage.setVisibility(View.GONE);
        body.addView(devicePage);
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout screensOffAction = new LinearLayout(this);
        screensOffAction.setOrientation(LinearLayout.VERTICAL);
        screensOffAction.setGravity(Gravity.CENTER_HORIZONTAL);
        screensOffAction.addView(PocketUi.iconButton(this, "pi_screens_cover",
                "Screens off while a build runs", PocketUi.Kind.QUIET, v -> showScreensOff()));
        TextView screensOffLabel = PocketUi.text(this, "Screens off", 10,
                PocketUi.accentColor(this), 700);
        screensOffLabel.setGravity(Gravity.CENTER);
        screensOffLabel.setSingleLine(true);
        screensOffAction.addView(screensOffLabel);
        screensOffButton = screensOffAction;
        screensOffButton.setVisibility(View.GONE);
        ScreensOff.setAfterHide(() -> runOnUiThread(this::updateLauncherSecondDisplay));

        setContentView(root);
        SystemBars.watch(this);
        root.requestApplyInsets();
        lastGamePageConfiguration = new Configuration(getResources().getConfiguration());
        if (getWindow() != null) PadFocus.watch(getWindow());
        Pads.watch(getApplicationContext(), this::refreshPadChrome);
        // targetSdk 34 enables predictive back: system Back (and B mapped to
        // KEYCODE_BACK) skips onBackPressed / key dispatch and would finish the
        // activity. Register so Settings / game details pop to the library.
        registerLauncherBackCallback();
        refresh();
        if (restoreDriversPage) {
            showDriversPage(restoredDriversGame, restoredDriversArea);
        } else if (restoreDeviceSettings) {
            showDevice(true);
            SettingsPage restoredPage = deviceSettingsPage;
            int scrollY = restoredDeviceSettingsScrollY;
            if (restoredPage != null && scrollY > 0) {
                restoredPage.contentScroll().post(
                        () -> restoredPage.contentScroll().scrollTo(0, scrollY));
            }
        } else if (restoreGamePage) {
            File folder = findGame(restoredGamePageId);
            if (folder != null) {
                if (restoredGameOverview || restoredGameArea == null || restoredGameArea.isEmpty()) {
                    showGameDetails(folder);
                } else {
                    activeGamePageFolder = folder;
                    routeGameArea(folder, restoredGameArea);
                }
                restoreGamePagePlace(state, restoredGamePageScrollY);
            }
        }
        playShortcut(getIntent());
        openBuildsFromIntent(getIntent());
        openTexturesFromIntent(getIntent());
        TextureQueue.Job priorTexture = TextureQueue.shared().lastFinished();
        if (priorTexture != null) announcedTextureJob = priorTexture.id;
        TextureQueue.shared().addListener(textureListener);
        if (TextureQueue.shared().busy()) watchTextureService();
    }

    /** OLED burn-in guard while a build runs: blank DEVICE screens, keep awake. */
    private void showScreensOff() {
        if (!isBuildProgressVisible()) return;
        if (launcherSecondDisplay != null) {
            launcherSecondDisplay.suspendForScreensOff();
        }
        ScreensOff.show(this);
    }

    /**
     * Show the toolbar Screens-off control while a build runs; auto-clear the
     * cover when nothing is left building.
     */
    private void syncScreensOffUi() {
        boolean active = building || busyBuilding();
        if (!active) {
            boolean wasOn = ScreensOff.on();
            ScreensOff.hide();
            if (wasOn) {
                updateLauncherSecondDisplay();
            }
        }
        if (screensOffButton != null) {
            screensOffButton.setVisibility(active ? View.VISIBLE : View.GONE);
        }
    }

    /** Hotplug: redraw Home and second-screen face-button glyphs. */
    private void refreshPadChrome() {
        runOnUiThread(() -> {
            if (libraryPage != null) libraryPage.refreshKeyBar();
            if (launcherSecondDisplay != null) launcherSecondDisplay.refreshPadGlyphs();
        });
    }

    private void registerLauncherBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return;
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                new OnBackInvokedCallback() {
                    @Override public void onBackInvoked() {
                        if (!navigateUp()) {
                            finish();
                        }
                    }
                });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        playShortcut(intent);
        openBuildsFromIntent(intent);
        openTexturesFromIntent(intent);
        // the installer asks the person first, through the intent it sends back
        if ("installed".equals(intent.getAction())
                && intent.getIntExtra(PackageInstaller.EXTRA_STATUS, 0) == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = (Intent) intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                startActivity(confirm);
            }
        }
    }

    /** Notification / deep-link into Builds while a compile is running. */
    private void openBuildsFromIntent(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(EXTRA_OPEN_BUILDS, false)) return;
        intent.removeExtra(EXTRA_OPEN_BUILDS);
        showBuildsPage(null);
    }

    private void openTexturesFromIntent(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(EXTRA_OPEN_TEXTURES, false)) return;
        intent.removeExtra(EXTRA_OPEN_TEXTURES);
        String gameId = intent.getStringExtra(EXTRA_TEXTURE_GAME);
        intent.removeExtra(EXTRA_TEXTURE_GAME);
        File folder = gameId == null ? null : findGame(gameId);
        if (folder == null) {
            Popups.warning(this, "That game is not here any more", "game-gone");
            return;
        }
        showGameDetails(folder);
        showGameContentPage(folder);
    }

    /** a game from a shortcut on the home screen, its folder in the extra. */
    private void playShortcut(Intent intent) {
        String game = intent.getStringExtra(GameShortcuts.EXTRA_GAME);
        if (GameShortcuts.ACTION_PLAY.equals(intent.getAction()) && game != null) {
            setIntent(new Intent());
            if (new File(game, "game.3ds").isFile() && intent.getBooleanExtra("again", false)) {
                playAgain(new File(game));
            } else if (new File(game, "game.3ds").isFile()) {
                File folder = new File(game);
                if (LibraryReadiness.ready(folder, codeFor(folder.getName()))) {
                    play(folder);
                } else {
                    showGameDetails(folder);
                }
            } else {
                Popups.warning(this, "That game is not here any more", "game-gone");
            }
        }
    }

    /** a game's shortcut, its icon and name, for the home screen. */
    private ShortcutInfo shortcut(File folder) {
        return GameShortcuts.build(this, folder, name(folder), GameShortcuts.cover(folder));
    }

    /** asks the home screen, Cocoon or any other, to put a game on it. */
    private void pin(File folder) {
        if (folder == null || !new File(folder, "game.3ds").isFile()) {
            Popups.warning(this, "That game is no longer available", "game-gone");
            return;
        }
        GameShortcuts.pin(this, folder, name(folder));
    }

    private int dp(int value) {
        return dp(this, value);
    }

    private int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics());
    }

    /** an equal share of a row, a button's height. */
    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(PocketUi.CONTROL_MIN), 1);
        params.setMargins(dp(PocketUi.SPACE_1), 0, dp(PocketUi.SPACE_1), 0);
        return params;
    }

    /** Banana focus fill keeps controller and keyboard focus visible. */
    private StateListDrawable highlight(int normal) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_pressed},
                new ColorDrawable(PocketUi.bananaDeepColor(this)));
        states.addState(new int[] {android.R.attr.state_focused},
                new ColorDrawable(PocketUi.bananaColor(this)));
        states.addState(new int[] {android.R.attr.state_selected},
                new ColorDrawable(PocketUi.bananaColor(this)));
        states.addState(new int[] {}, new ColorDrawable(normal));
        return states;
    }

    private Button button(String label, View.OnClickListener action) {
        return button(this, label, action);
    }

    private Button button(Context context, String label, View.OnClickListener action) {
        boolean primary = label.equals("Play") || label.equals("Rescan")
                || label.equals("Start") || label.startsWith("Update")
                || label.startsWith("Build") || label.equals("Choose folder");
        boolean danger = label.startsWith("Delete") || label.startsWith("Reset")
                || label.startsWith("Remove");
        Button button = PocketUi.button(context, label,
                primary ? PocketUi.Kind.PRIMARY
                        : danger ? PocketUi.Kind.DANGER : PocketUi.Kind.TONAL,
                action);
        // on one line, the text smaller where the button is narrow
        button.setMaxLines(1);
        button.setPadding(dp(context, PocketUi.SPACE_3), dp(context, PocketUi.SPACE_1),
                dp(context, PocketUi.SPACE_3), dp(context, PocketUi.SPACE_1));
        button.setAutoSizeTextTypeUniformWithConfiguration(9, (int) PocketUi.TEXT_BUTTON, 1,
                TypedValue.COMPLEX_UNIT_SP);
        button.setMinHeight(dp(context, PocketUi.CONTROL_MIN));
        button.setOnClickListener(action);
        return button;
    }

    private void styleSelected(Button button, boolean selected) {
        button.setSelected(selected);
        int fill = selected ? PocketUi.bananaColor(this) : PocketUi.tonalSurfaceColor(this);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused},
                PocketUi.round(this, fill, PocketUi.RADIUS_CONTROL, PocketUi.focusColor(this), 2));
        states.addState(new int[] {android.R.attr.state_selected},
                PocketUi.round(this, PocketUi.bananaColor(this),
                        PocketUi.RADIUS_CONTROL, 0, 0));
        states.addState(new int[] {},
                PocketUi.round(this, fill, PocketUi.RADIUS_CONTROL, 0, 0));
        button.setBackground(PocketUi.ripple(this, states));
        button.setTextColor(selected ? PocketUi.onBananaColor(this) : PocketUi.textColor(this));
    }

    private Spinner spinner(String[] options) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setFocusable(true);
        return spinner;
    }

    // ---- the games

    /** User-chosen game root only; no app-private default volume. */
    private File selectedGames() throws IOException {
        clearLegacyVolumePreference();
        return FolderLocations.requirePacksRoot(prefs());
    }

    private File configuredGameRoot() {
        clearLegacyVolumePreference();
        return FolderLocations.packsRoot(prefs());
    }

    private File configuredOriginalsRoot() {
        clearLegacyVolumePreference();
        return FolderLocations.originalsRoot(prefs());
    }

    private String originalsSummaryText() {
        File packs = configuredGameRoot();
        File originals = FolderLocations.configuredRoot(prefs(), FolderLocations.ORIGINALS_ROOT);
        if (originals == null) {
            return packs == null
                    ? "Not chosen yet — defaults to the packs folder once that is set."
                    : "Same as packs (default): " + packs.getPath();
        }
        StorageUsage.OutputSpace space = originalsRootSpace;
        if (space == null) return originals.getPath() + " · Checking available space…";
        if (!space.error.isEmpty()) return "Chosen folder is unavailable: " + originals.getPath();
        return originals.getPath() + " · " + StorageUsage.format(space.freeBytes) + " free";
    }

    private void clearLegacyVolumePreference() {
        if (prefs().contains("storage_volume")) {
            prefs().edit().remove("storage_volume").apply();
        }
    }

    /** Former app-specific games/ trees, used only to migrate existing installs. */
    private List<File> legacyAppGameRoots() {
        List<File> roots = new ArrayList<>();
        File[] dirs = getExternalFilesDirs(null);
        if (dirs == null) return roots;
        for (File dir : dirs) {
            if (dir == null) continue;
            File games = new File(dir, "games");
            if (games.isDirectory()) roots.add(games);
        }
        return roots;
    }

    private boolean hasLegacyGames() {
        for (File root : legacyAppGameRoots()) {
            if (!GameLibraryScan.findGameFolders(root, 1).isEmpty()) return true;
        }
        return false;
    }

    private File saveDirectory(File folder) throws IOException {
        return FolderLocations.saveDirectory(prefs(), folder.getName(), folder);
    }

    private File shaderDataDirectory(File folder) {
        return FolderLocations.shaderDataDirectory(prefs(), folder.getName());
    }

    private static String locationKey(String id) {
        return "game_location_" + id;
    }

    private void rememberLocation(File folder) throws IOException {
        prefs().edit().putString(locationKey(folder.getName()), folder.getCanonicalPath()).apply();
    }

    private boolean isCanonicalLocation(File folder) {
        String remembered = prefs().getString(locationKey(folder.getName()), "");
        if (remembered.isEmpty()) {
            return true;
        }
        try {
            return folder.getCanonicalPath().equals(new File(remembered).getCanonicalPath());
        } catch (IOException error) {
            return false;
        }
    }

    private File codeFor(String id) {
        return TitleCode.inApp(getFilesDir(), id);
    }

    private void refresh() {
        clearLegacyVolumePreference();
        games.clear();
        looseDumps.clear();
        java.util.Map<String, File> discovered = new java.util.LinkedHashMap<>();
        java.util.Map<String, File> preferred = new java.util.LinkedHashMap<>();
        java.util.Map<String, String> remembered = prefs().getAll().entrySet().stream()
                .filter(entry -> entry.getKey().startsWith("game_location_") && entry.getValue() instanceof String)
                .collect(java.util.stream.Collectors.toMap(entry -> entry.getKey().substring("game_location_".length()),
                        entry -> (String) entry.getValue()));
        File configuredRoot = configuredGameRoot();
        List<File> gameRoots = new ArrayList<>();
        if (configuredRoot != null) {
            gameRoots.add(configuredRoot);
        } else {
            // Existing installs may still have games under old app-specific trees until
            // the user picks a folder; surface them so the library is not emptied overnight.
            gameRoots.addAll(legacyAppGameRoots());
        }
        // Decode/copy first step often leaves title folders under originals
        // (…/<titleId>/game.3ds) before compile. List them as Build needed.
        File originalsRoot = FolderLocations.originalsRoot(prefs());
        if (originalsRoot != null) {
            boolean already = false;
            for (File root : gameRoots) {
                try {
                    if (StorageLane.samePath(root, originalsRoot)) {
                        already = true;
                        break;
                    }
                } catch (IOException ignored) {
                }
            }
            if (!already) {
                gameRoots.add(originalsRoot);
            }
        }
        Set<String> hidden = LibraryExclusion.hidden(prefs());
        File packsRoot = configuredRoot;
        for (File root : gameRoots) {
            for (File folder : GameLibraryScan.findGameFolders(root)) {
                String id = folder.getName();
                if (hidden.contains(id.toUpperCase(Locale.ROOT))) continue;
                File previous = discovered.get(id);
                discovered.put(id, LibraryCoverage.preferPackOverOriginals(
                        previous, folder, packsRoot, originalsRoot));
                String canonical = remembered.get(id);
                try {
                    if (canonical != null && folder.getCanonicalPath().equals(new File(canonical).getCanonicalPath())) {
                        preferred.put(id, folder);
                    }
                } catch (IOException ignored) {
                }
            }
        }
        for (java.util.Map.Entry<String, String> entry : remembered.entrySet()) {
            if (hidden.contains(entry.getKey().toUpperCase(Locale.ROOT))) continue;
            File folder = new File(entry.getValue());
            if (entry.getKey().equals(folder.getName())
                    && (GameLibraryScan.looksLikeGameFolder(folder)
                    || !Environment.isExternalStorageManager())) {
                File previous = discovered.get(entry.getKey());
                discovered.put(entry.getKey(), LibraryCoverage.preferPackOverOriginals(
                        previous, folder, packsRoot, originalsRoot));
                // Remembered originals must not beat an existing packs entry.
                File chosen = discovered.get(entry.getKey());
                if (chosen != null && LibraryCoverage.underRoot(chosen, packsRoot)) {
                    preferred.put(entry.getKey(), chosen);
                } else if (!LibraryCoverage.underRoot(folder, originalsRoot)
                        || previous == null
                        || !LibraryCoverage.underRoot(previous, packsRoot)) {
                    preferred.put(entry.getKey(), folder);
                }
            }
        }
        for (java.util.Map.Entry<String, File> entry : preferred.entrySet()) {
            File previous = discovered.get(entry.getKey());
            discovered.put(entry.getKey(), LibraryCoverage.preferPackOverOriginals(
                    previous, entry.getValue(), packsRoot, originalsRoot));
        }
        SharedPreferences.Editor locations = prefs().edit();
        for (java.util.Map.Entry<String, File> entry : discovered.entrySet()) {
            File folder = entry.getValue();
            games.add(folder);
            // Pack keeps title.so; app storage holds the loadable copy.
            TitleCode.sync(folder, getFilesDir());
            try {
                String key = entry.getKey();
                String prior = remembered.get(key);
                if (prior == null) {
                    locations.putString(locationKey(key), folder.getCanonicalPath());
                } else {
                    // Point memory at the packs folder when we superseded originals.
                    File priorFolder = new File(prior);
                    if (LibraryCoverage.underRoot(priorFolder, originalsRoot)
                            && LibraryCoverage.underRoot(folder, packsRoot)
                            && !priorFolder.getCanonicalPath().equals(folder.getCanonicalPath())) {
                        locations.putString(locationKey(key), folder.getCanonicalPath());
                    }
                }
            } catch (IOException ignored) {
            }
        }
        File packs = configuredGameRoot();
        if (packs != null) {
            File play = new File(packs, "download-play");
            play.mkdirs();
            games.add(play);
        }
        locations.apply();
        Collections.sort(games, (a, b) -> name(a).compareToIgnoreCase(name(b)));
        if (originalsRoot != null && originalsRoot.isDirectory()) {
            Set<String> packIds = LibraryCoverage.packTitleIds(games);
            Set<String> linkedDumps = LibraryCoverage.rememberedDumpPaths(games,
                    id -> prefs().getString(dumpSourcePrefKey(id), ""));
            for (File rom : GameLibraryScan.findLooseRoms(originalsRoot)) {
                // After a dump is built into a pack, keep one library cover (the pack).
                if (LibraryCoverage.dumpSupersededByPack(rom, packIds, linkedDumps)) {
                    continue;
                }
                looseDumps.add(rom);
            }
            Collections.sort(looseDumps, (a, b) -> dumpTitle(a).compareToIgnoreCase(dumpTitle(b)));
        }
        if (selectedDump != null && !looseDumps.contains(selectedDump)) {
            selectedDump = null;
        }
        recoverTextureFolders();
        updateGameList();
        GameShortcuts.refreshPinned(this);
        requestStorageUsageRefresh();
        refreshVisibleGameOverview();
    }

    /**
     * Library refresh leaves an open game overview on screen, matching device
     * Settings and the Peanuts game page. Rebuild when the page's own facts
     * changed; the rebuild keeps the scroll and focus.
     */
    private void refreshVisibleGameOverview() {
        if (!gameOverviewVisible || devicePage == null
                || devicePage.getVisibility() != View.VISIBLE
                || activeGamePageFolder == null) {
            return;
        }
        File current = findGame(activeGamePageFolder.getName());
        if (current != null) activeGamePageFolder = current;
        GamePage.Model next = gamePageModel(activeGamePageFolder);
        if (sameOverview(activeGamePageModel, next)) {
            if (next.building) updateGameOverviewBuildProgress();
            return;
        }
        renderGameOverview();
    }

    /** Live build percent is painted in place, so it does not force a rebuild. */
    private static boolean sameOverview(GamePage.Model previous, GamePage.Model next) {
        if (previous == null || next == null) return false;
        if (!previous.id.equals(next.id)
                || previous.ready != next.ready
                || previous.building != next.building
                || previous.updateAvailable != next.updateAvailable
                || previous.settingsEnabled != next.settingsEnabled
                || previous.foldersEnabled != next.foldersEnabled
                || previous.moveEnabled != next.moveEnabled
                || previous.originalDumpAvailable != next.originalDumpAvailable
                || previous.lastPlayed != next.lastPlayed
                || previous.playTime != next.playTime) {
            return false;
        }
        if (!previous.title.equals(next.title)
                || !previous.fileSize.equals(next.fileSize)
                || !previous.location.equals(next.location)
                || !previous.buildStatus.equals(next.buildStatus)
                || !previous.updateStatus.equals(next.updateStatus)
                || !previous.contentBase.equals(next.contentBase)
                || !previous.contentGameUpdate.equals(next.contentGameUpdate)
                || !previous.contentDlc.equals(next.contentDlc)
                || !java.util.Objects.equals(previous.iconPath, next.iconPath)
                || !previous.areaSummaries.equals(next.areaSummaries)) {
            return false;
        }
        if (previous.building && next.building) return true;
        return previous.launchStatus.equals(next.launchStatus)
                && previous.buildPercent == next.buildPercent
                && previous.buildIndeterminate == next.buildIndeterminate
                && previous.buildDetail.equals(next.buildDetail);
    }

    /** Build the Home view model from readiness, search, history, and saved sort choices. */
    private void updateGameList() {
        if (libraryPage == null) {
            return;
        }
        File playLedgerFile = new File(getFilesDir(), "apricot-play-ledger.tsv");
        Map<String, PlayLedger.Stats> playStats;
        boolean historyReadable = true;
        try {
            playStats = PlayLedger.read(playLedgerFile);
        } catch (IOException error) {
            android.util.Log.w("ApricotNative", "Could not read play history", error);
            playStats = new HashMap<>();
            historyReadable = false;
        }
        boolean historyChanged = false;
        long historyNow = System.currentTimeMillis();
        boolean showBuilding = isBuildProgressVisible();
        if (!showBuilding && libraryFilter == LibraryReadiness.FILTER_BUILDING) {
            libraryFilter = LibraryReadiness.FILTER_ALL;
        }
        int readyTotal = 0;
        int buildNeededTotal = 0;
        int buildAllTotal = 0;
        for (File folder : games) {
            if (isLibraryGameBuilding(folder.getName())) continue;
            boolean ready = LibraryReadiness.ready(folder, codeFor(folder.getName()));
            if (ready) readyTotal++;
            else buildNeededTotal++;
            if (new File(folder, "game.3ds").isFile()
                    && (!ready || builtWith(folder).isEmpty() || gameNeedsAppUpdate(folder))) {
                buildAllTotal++;
            }
        }
        for (File rom : looseDumps) {
            if (!isLibraryGameBuilding(dumpBuildKey(rom))) {
                buildNeededTotal++;
                if (GameLibraryScan.isSupportedRom(rom)) buildAllTotal++;
            }
        }
        int buildingTotal = showBuilding
                ? Math.max(1, BuildQueuePolicy.remainingFrom(
                        buildTargetKeys, removedBuildTargetKeys, buildActiveIndex))
                : 0;
        if ((libraryFilter == LibraryReadiness.FILTER_READY && readyTotal == 0)
                || (libraryFilter == LibraryReadiness.FILTER_BUILD_NEEDED
                        && buildNeededTotal == 0)) {
            libraryFilter = LibraryReadiness.FILTER_ALL;
        }
        String query = libraryQuery.trim().toLowerCase(Locale.ROOT);
        int filter = libraryFilter;
        displayedGames.clear();
        displayedDumps.clear();
        for (File folder : games) {
            boolean ready = LibraryReadiness.ready(folder, codeFor(folder.getName()));
            boolean buildingGame = isLibraryGameBuilding(folder.getName())
                    && !removedBuildTargetKeys.contains(folder.getName());
            if (!LibraryReadiness.matches(filter, ready, buildingGame)) {
                continue;
            }
            String title = name(folder);
            if (!query.isEmpty() && !title.toLowerCase(Locale.ROOT).contains(query)
                    && !folder.getName().toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            displayedGames.add(folder);
        }
        for (File rom : looseDumps) {
            String key = dumpBuildKey(rom);
            boolean buildingDump = isLibraryGameBuilding(key)
                    && !removedBuildTargetKeys.contains(key);
            if (!LibraryReadiness.matches(filter, false, buildingDump)) {
                continue;
            }
            String title = dumpTitle(rom);
            if (!query.isEmpty() && !title.toLowerCase(Locale.ROOT).contains(query)
                    && !rom.getName().toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            displayedDumps.add(rom);
        }
        List<LibraryPage.GameItem> items = new ArrayList<>();
        for (File folder : displayedGames) {
            boolean ready = LibraryReadiness.ready(folder, codeFor(folder.getName()));
            String built = builtWith(folder);
            boolean buildingGame = isLibraryGameBuilding(folder.getName());
            boolean queued = buildingGame && !isActiveBuildTarget(folder.getName());
            int percent = buildingGame && isActiveBuildTarget(folder.getName())
                    ? liveBuildPercent() : -1;
            String status;
            String detail = "";
            int queuePlace = 0;
            if (buildingGame) {
                if (queued) {
                    queuePlace = buildQueuePlace(folder.getName());
                    status = queuePlace > 0
                            ? "Queued · " + queuePlace + " of " + remainingBuildCount()
                            : "Queued";
                    detail = "Waiting while another game builds";
                } else {
                    status = percent >= 0
                            ? PocketUi.joined("Building", percent + " %")
                            : "Building";
                    detail = !buildProgressNote.isEmpty() ? buildProgressNote
                            : (!buildCurrentStatus.isEmpty() ? buildCurrentStatus
                                    : "Progress updates live on this card");
                }
            } else if (!ready) {
                status = "Build needed";
            } else if (built.isEmpty()) {
                status = "Ready to play · build version unknown";
            } else if (version().equals(built)) {
                status = "Ready to play";
            } else {
                status = "Ready · update available · built with " + built;
            }
            PlayLedger.Stats stats = playStats.get(folder.getName().toUpperCase(Locale.ROOT));
            if (stats == null || stats.addedAt == 0) {
                stats = PlayLedger.rememberAdded(playStats, folder.getName(),
                        folder.lastModified(), historyNow);
                historyChanged = true;
            }
            items.add(new LibraryPage.GameItem(folder.getName(), name(folder), status,
                    new File(folder, "icon.png").getPath(), ready, buildingGame, queued,
                    percent, detail, queuePlace, stats == null ? 0 : stats.lastPlayed,
                    stats.addedAt, stats.playTime));
        }
        for (File rom : displayedDumps) {
            String key = dumpBuildKey(rom);
            boolean buildingDump = isLibraryGameBuilding(key);
            boolean queued = buildingDump && !isActiveBuildTarget(key);
            int percent = buildingDump && isActiveBuildTarget(key) ? liveBuildPercent() : -1;
            String status;
            String detail = "";
            int queuePlace = 0;
            if (buildingDump) {
                if (queued) {
                    queuePlace = buildQueuePlace(key);
                    status = queuePlace > 0
                            ? "Queued · " + queuePlace + " of " + remainingBuildCount()
                            : "Queued";
                    detail = "Waiting while another game builds";
                } else {
                    status = percent >= 0
                            ? PocketUi.joined("Building", percent + " %")
                            : "Building";
                    detail = !buildProgressNote.isEmpty() ? buildProgressNote
                            : (!buildCurrentStatus.isEmpty() ? buildCurrentStatus
                                    : "Progress updates live on this card");
                }
            } else {
                status = "Build needed";
                detail = "Original dump · tap to build into packs";
            }
            PlayLedger.Stats stats = playStats.get(key.toUpperCase(Locale.ROOT));
            if (stats == null || stats.addedAt == 0) {
                stats = PlayLedger.rememberAdded(playStats, key, rom.lastModified(), historyNow);
                historyChanged = true;
            }
            items.add(new LibraryPage.GameItem(key, dumpTitle(rom), status, null,
                    false, buildingDump, queued, percent, detail, queuePlace,
                    stats.lastPlayed, stats.addedAt, stats.playTime));
        }
        if (historyChanged && historyReadable) {
            try {
                PlayLedger.write(playLedgerFile, playStats);
            } catch (IOException error) {
                android.util.Log.w("ApricotNative", "Could not save library history", error);
            }
        }
        boolean groupLibrarySort = prefs().getBoolean("library_sort_grouped", true);
        java.util.Comparator<LibraryPage.GameItem> order = LibrarySort.order(
                prefs().getString("library_sort", LibrarySort.LAST), item -> item.title,
                item -> item.lastPlayed, item -> item.addedAt, item -> item.playTime,
                item -> item.building, item -> item.ready, groupLibrarySort);
        Collections.sort(items, (left, right) -> {
            if (groupLibrarySort && left.building && right.building) {
                if (left.queued != right.queued) return left.queued ? 1 : -1;
                if (left.queued && left.queuePlace != right.queuePlace) {
                    return Integer.compare(left.queuePlace, right.queuePlace);
                }
            }
            return order.compare(left, right);
        });
        int listed = displayedGames.size() + displayedDumps.size();
        int total = games.size() + looseDumps.size();
        String count;
        if (filter == LibraryReadiness.FILTER_READY) {
            count = displayedGames.size() + " ready to play · " + total + " total";
        } else if (filter == LibraryReadiness.FILTER_BUILD_NEEDED) {
            count = listed + " need a build · " + total + " total";
        } else if (filter == LibraryReadiness.FILTER_BUILDING) {
            count = buildingCountLabel();
        } else {
            count = listed + " of " + total + " games · "
                    + readyTotal + " ready · " + buildNeededTotal + " need a build"
                    + (showBuilding ? " · building" : "");
        }
        count = count + " · " + PlayCoins.label(currentPlayCoins());
        File root = configuredGameRoot();
        File originals = FolderLocations.originalsRoot(prefs());
        String emptyMessage;
        if (root == null) {
            emptyMessage = hasLegacyGames()
                    ? "Games are still under the old app storage. Choose a user-accessible packs folder; Apricot Native will offer to copy them."
                    : "Choose a packs folder in Settings › Storage. Covers appear here; Build needed opens Manage on that title.";
        } else if (games.isEmpty() && looseDumps.isEmpty() && !showBuilding) {
            emptyMessage = "No packs or dumps found. Put title folders (with game.3ds) under packs, or loose .3ds/.cia dumps under originals"
                    + (originals != null ? " (" + originals.getPath() + ")" : "")
                    + ", then Rescan.";
        } else if (filter == LibraryReadiness.FILTER_READY) {
            emptyMessage = "No ready-to-play games match this search.";
        } else if (filter == LibraryReadiness.FILTER_BUILD_NEEDED) {
            emptyMessage = "No games needing a build match this search.";
        } else if (filter == LibraryReadiness.FILTER_BUILDING) {
            emptyMessage = "Nothing is building right now.";
        } else {
            emptyMessage = "No games match this search.";
        }
        String folderAction = root == null ? "Choose packs" : "Rescan";
        LibraryPage.BuildProgress pinned = showBuilding ? pinnedBuildProgress() : null;
        boolean setupEmpty = root == null && games.isEmpty() && looseDumps.isEmpty() && !showBuilding;
        boolean showFilterTabs = LibraryReadiness.showFilterTabs(
                buildingTotal, readyTotal, buildNeededTotal);
        int view = HomeViews.fromKey(prefs().getString("library_view", HomeViews.KEYS[0]));
        int widthDp = getResources().getConfiguration().screenWidthDp;
        int heightDp = getResources().getConfiguration().screenHeightDp;
        int smallestWidthDp = getResources().getConfiguration().smallestScreenWidthDp;
        boolean dock = HomeViews.dock(widthDp, heightDp,
                smallestWidthDp);
        boolean split = HomeViews.split(view, DisplayScreens.available(this), dock,
                widthDp, heightDp) && filter != LibraryReadiness.FILTER_BUILDING;
        int zoom = prefs().getInt("library_zoom_" + HomeViews.key(view), 0);
        libraryPage.render(new LibraryPage.Model(libraryQuery, filter, count, emptyMessage,
                folderAction, showBuilding, pinned, setupEmpty,
                view,
                prefs().getString("library_sort", LibrarySort.LAST),
                dock, total, buildingTotal, readyTotal, buildNeededTotal, showFilterTabs,
                buildAllTotal > 0, split, zoom,
                groupLibrarySort,
                items));
        libraryLayoutWidthDp = widthDp;
        libraryLayoutHeightDp = heightDp;
        libraryLayoutSmallestWidthDp = smallestWidthDp;
        if (selectedGame != null && !displayedGames.contains(selectedGame)) {
            selectedGame = null;
        }
        if (selectedDump != null && !displayedDumps.contains(selectedDump)) {
            selectedDump = null;
        }
        if (selectedGame == null && selectedDump == null) {
            if (!displayedGames.isEmpty()) {
                selectedGame = displayedGames.get(0);
            } else if (!displayedDumps.isEmpty()) {
                selectedDump = displayedDumps.get(0);
            }
        }
        syncScreensOffUi();
        if (gamesPage != null && gamesPage.getVisibility() == View.VISIBLE && libraryPage != null) {
            showLibraryChrome();
        }
        updateLauncherSecondDisplay();
    }

    private static boolean isDumpId(String id) {
        return id != null && id.startsWith("dump:");
    }

    private File findDump(String id) {
        if (!isDumpId(id)) return null;
        String path = id.substring("dump:".length());
        for (File rom : looseDumps) {
            if (rom.getAbsolutePath().equals(path)) return rom;
        }
        return null;
    }

    private static String dumpTitle(File rom) {
        if (rom == null) return "Dump";
        String name = rom.getName();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private File findGame(String id) {
        if (id == null || isDumpId(id)) return null;
        for (File folder : games) {
            if (id.equals(folder.getName())) return folder;
        }
        return null;
    }

    private void selectGame(File folder) {
        if (folder != null && !folder.equals(selectedGame)) {
            selectedGame = folder;
            updateLauncherSecondDisplay();
        }
    }

    /** Publish the visible launcher page; the helper owns presentation discovery and windows. */
    private void updateLauncherSecondDisplay() {
        if (!launcherResumed) {
            return;
        }
        ensureLauncherSecondDisplay();
        LauncherSecondDisplay.State state = secondDisplayState();
        String signature = state.mode + "\n" + state.title + "\n" + state.subtitle + "\n"
                + state.status + "\n" + state.detail + "\n" + state.body + "\n" + state.value
                + "\n" + state.deflt + "\n" + state.progress + "\n" + state.indeterminate
                + "\n" + state.primaryLabel + "\n" + state.secondaryLabel + "\n" + state.dimmed
                + "\n" + state.totalPlayTime + "\n" + state.lastRun + "\n" + state.lastPlayed
                + "\n" + state.cardId + "\n" + state.cardPosition + "\n" + state.cardColumns
                + "\n" + (selectedGame == null ? "" : selectedGame.getAbsolutePath())
                + "\n" + (state.icon == null ? "" : Integer.toHexString(state.icon.hashCode()));
        if (!signature.equals(launcherSecondDisplaySignature)) {
            launcherSecondDisplaySignature = signature;
            launcherSecondDisplay.update(state);
        }
    }

    private void ensureLauncherSecondDisplay() {
        if (launcherSecondDisplay == null) {
            launcherSecondDisplay = new LauncherSecondDisplay(this, new LauncherSecondDisplay.Actions() {
                @Override
                public void primary() {
                    // Keep label → action pairs in sync with secondDisplayState().
                    String selectedBuild = selectedBuildId();
                    if (deviceSettingChoiceDialog != null && deviceSettingChoiceDialog.isShowing()) {
                        ListView choices = deviceSettingChoiceDialog.getListView();
                        int position = choices == null ? -1 : choices.getSelectedItemPosition();
                        if (position >= 0 && position < choices.getCount()) {
                            choices.performItemClick(choices.getSelectedView(), position, position);
                        }
                    } else if (gameSettingsChoiceDialog != null
                            && gameSettingsChoiceDialog.isShowing()) {
                        performSelectedDialogItem(gameSettingsChoiceDialog);
                    } else if (gameSettingsDialog != null && gameSettingsDialog.isShowing()) {
                        if (gameSettingsDialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
                            gameSettingsDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                        }
                    } else if (gameSettingsPageVisible && gamePlayFocused
                            && activeGamePageFolder != null) {
                        if (!isLibraryGameBuilding(activeGamePageFolder.getName())) {
                            playOrBuild(activeGamePageFolder);
                        }
                    } else if (gameSavesPageVisible && activeGamePageFolder != null) {
                        // "Back to game"
                        showGameDetails(activeGamePageFolder);
                    } else if (gameSettingsPageVisible && activeGamePageFolder != null) {
                        // "Back to game"
                        showGameDetails(activeGamePageFolder);
                    } else if (gameOverviewVisible && devicePage.getVisibility() == View.VISIBLE
                            && !focusedGameAreaId.isEmpty() && activeGamePageFolder != null) {
                        routeGameArea(activeGamePageFolder, focusedGameAreaId);
                    } else if (gameOverviewVisible && devicePage.getVisibility() == View.VISIBLE
                            && activeGamePageFolder != null) {
                        // "Play" / "Build"
                        playOrBuild(activeGamePageFolder);
                    } else if (driversPageVisible) {
                        if (driversPage != null && driversPage.consumeBack()) {
                            updateLauncherSecondDisplay();
                        } else {
                            closeDriversPage();
                        }
                    } else if (devicePage.getVisibility() == View.VISIBLE) {
                        secondDisplaySettingsPrimary();
                    } else if (selectedBuild != null) {
                        showBuildsPage(selectedBuild);
                    } else if (selectedGame != null) {
                        // "Play" / "Build"
                        playOrBuild(selectedGame);
                    } else if (configuredGameRoot() == null) {
                        libraryFolderAction();
                    } else {
                        deviceSection = sectionIndex("Library & storage");
                        showDevice(true);
                    }
                }

                @Override
                public void secondary() {
                    if ((deviceSettingChoiceDialog != null && deviceSettingChoiceDialog.isShowing())
                            || (gameSettingsChoiceDialog != null
                                    && gameSettingsChoiceDialog.isShowing())
                            || (gameSettingsDialog != null && gameSettingsDialog.isShowing())) {
                        return;
                    } else if (gameSavesPageVisible && activeGamePageFolder != null) {
                        showGameDetails(activeGamePageFolder);
                    } else if (gameSettingsPageVisible && activeGamePageFolder != null) {
                        // Explain mode has no secondary; keep a safe back-to-game.
                        showGameDetails(activeGamePageFolder);
                    } else if (gameOverviewVisible && devicePage.getVisibility() == View.VISIBLE
                            && activeGamePageFolder != null) {
                        returnToGameLibrary();
                    } else if (selectedBuildId() != null && selectedDump != null) {
                        showDumpManageSheet(selectedDump);
                    } else if (selectedGame != null) {
                        // "Details"
                        showGameDetails(selectedGame);
                    }
                }

                @Override
                public void screensOff() {
                    if (selectedBuildId() != null) {
                        ScreensOff.show(Launcher.this);
                    }
                }

                @Override
                public void openSettings() {
                    if (devicePage.getVisibility() != View.VISIBLE) {
                        showDevice(true);
                    }
                }

                private void performSelectedDialogItem(AlertDialog dialog) {
                    ListView choices = dialog.getListView();
                    int position = choices == null ? -1 : choices.getSelectedItemPosition();
                    if (position >= 0 && position < choices.getCount()) {
                        choices.performItemClick(choices.getSelectedView(), position,
                                choices.getAdapter().getItemId(position));
                    }
                }
            });
        }
    }

    private boolean secondDisplayDialogDimmed() {
        return (deviceSettingChoiceDialog != null && deviceSettingChoiceDialog.isShowing())
                || (gameSettingsChoiceDialog != null && gameSettingsChoiceDialog.isShowing())
                || (gameSettingsDialog != null && gameSettingsDialog.isShowing());
    }

    /**
     * Settings second-display primary: hub / focused setting → "Back to library";
     * open section with no focused row → "Back to hub".
     */
    private void secondDisplaySettingsPrimary() {
        if (deviceSettingsPage != null && deviceSettingsPage.atHub()) {
            showDevice(false);
            return;
        }
        boolean rowFocused = !deviceNavFocused && (
                (!deviceFocusItemId.isEmpty() && deviceSettingsPage != null
                        && deviceSettingsPage.item(deviceFocusSectionId, deviceFocusItemId) != null)
                        || findDeviceSetting(devicePage, deviceFocusKey) != null);
        if (rowFocused) {
            // Label: "Back to library"
            showDevice(false);
            return;
        }
        // Label: "Back to hub"
        if (deviceSettingsPage != null && deviceSettingsPage.consumeBack()) {
            deviceAtHub = true;
            deviceFocusSectionId = "";
            deviceFocusItemId = "";
            updateLauncherSecondDisplay();
            return;
        }
        deviceAtHub = true;
        deviceNavFocused = false;
        deviceSettingFocusLabel = "";
        deviceFocusSectionId = "";
        deviceFocusItemId = "";
        showDevice(true);
    }

    private static String gameSettingExplainBody(GameSettingInfo focused) {
        if (focused.description != null && !focused.description.isEmpty()) {
            return focused.description;
        }
        if (focused.choices == null || focused.choices.isEmpty()) {
            return "Setting for this game.";
        }
        return "Choices: " + String.join(" · ", focused.choices);
    }

    private PageModels.Item gameSettingPageItem(GameSettingInfo focused) {
        return gameSettingsPage == null || focused == null || focused.sectionId.isEmpty()
                ? null : gameSettingsPage.item(focused.sectionId, gameSettingsFocusId);
    }

    private String gameSettingValueLabel(GameSettingInfo focused) {
        PageModels.Item item = gameSettingPageItem(focused);
        return item == null ? focused.displayValue() : gameSettingsPage.valueLabel(item);
    }

    private String gameSettingDefaultLabel(GameSettingInfo focused) {
        PageModels.Item item = gameSettingPageItem(focused);
        String label = item == null
                ? SettingsHelp.defaultValue(gameSettingsFocusId, strongSettingsDefaults())
                : gameSettingsPage.defaultLabel(item);
        if (label.isEmpty() && focused.followsDefault) return "Follows the default";
        return label;
    }

    private String gameSettingDescription(GameSettingInfo focused) {
        PageModels.Item item = gameSettingPageItem(focused);
        return item == null ? gameSettingExplainBody(focused) : item.description;
    }

    private String gameSettingsSectionRoster(String section) {
        if (section == null || section.isEmpty()) return "";
        List<String> labels = new ArrayList<>();
        for (GameSettingInfo info : gameSettingsRows.values()) {
            if (section.equals(info.section)) labels.add(info.label);
        }
        return SettingsHelp.sectionRoster(labels);
    }

    private Bitmap secondDisplayIcon(File folder) {
        if (folder == null) {
            return null;
        }
        String iconPath = folder.getAbsolutePath();
        if (!iconPath.equals(launcherSecondDisplayIconPath)) {
            launcherSecondDisplayIconPath = iconPath;
            launcherSecondDisplayIcon = BitmapFactory.decodeFile(
                    new File(folder, "icon.png").getPath());
        }
        return launcherSecondDisplayIcon;
    }

    private String selectedBuildId() {
        if (gamesPage == null || gamesPage.getVisibility() != View.VISIBLE
                || devicePage.getVisibility() == View.VISIBLE) {
            return null;
        }
        String selectedId = selectedGame != null ? selectedGame.getName()
                : selectedDump != null ? dumpBuildKey(selectedDump) : null;
        String activeId = activeBuildLibraryId();
        return SecondDisplayChrome.isSelectedBuild(selectedId, activeId) ? activeId : null;
    }

    private LauncherSecondDisplay.State secondDisplayState() {
        boolean dimmed = secondDisplayDialogDimmed();
        if (driversPageVisible) {
            return LauncherSecondDisplay.State.explain("GPU drivers", "Settings",
                    "Pick a driver, download one from a public release, or add a zip.",
                    "", "", "Back", true, dimmed);
        }
        if (gameSettingsDialog != null && gameSettingsDialog.isShowing()) {
            File folder = gameSettingsFocusFolder;
            GameSettingInfo focused = gameSettingsNavFocused
                    ? null : gameSettingsRows.get(gameSettingsFocusId);
            String section = focused == null ? gameSettingsSectionName : focused.section;
            String place = gameSettingsSectionLabel(activeGameSettingsArea, section);
            if (place.isEmpty()) place = "Game settings";
            if (focused != null) {
                return LauncherSecondDisplay.State.explain(focused.label, place,
                        gameSettingDescription(focused), gameSettingValueLabel(focused),
                        gameSettingDefaultLabel(focused),
                        "Done", true, dimmed);
            }
            String body = gameSettingsFocusId.startsWith("reset-")
                    ? gameSettingsResetCategoryLabel(activeGameSettingsArea)
                    : (folder == null ? "Game settings" : name(folder) + " settings");
            if (!gameSettingsFocusId.startsWith("reset-")) {
                String roster = gameSettingsSectionRoster(gameSettingsSectionName);
                if (!roster.isEmpty()) body += "\nOptions: " + roster;
            }
            return LauncherSecondDisplay.State.explain(
                    folder == null ? "Game settings" : name(folder),
                    place, body, "", "", "Done", true, dimmed);
        }
        if (gameSettingsPageVisible && activeGamePageFolder != null) {
            File folder = activeGamePageFolder;
            if (GamePage.AREA_BUILD.equals(activeGameSettingsArea)
                    || GamePage.AREA_FILES.equals(activeGameSettingsArea)
                    || GamePage.AREA_HELP.equals(activeGameSettingsArea)
                    || GamePage.AREA_SAVES.equals(activeGameSettingsArea)
                    || GameAreas3ds.contentArea(activeGameSettingsArea)
                    || GamePage.AREA_MULTIPLAYER.equals(activeGameSettingsArea)) {
                if (gamePlayFocused) {
                    boolean readyForPlay = LibraryReadiness.ready(folder,
                            codeFor(folder.getName()));
                    return LauncherSecondDisplay.State.explain(
                            readyForPlay ? "Play" : "Build", name(folder),
                            GameHelp.action(readyForPlay ? "play" : "build"),
                            "", "", readyForPlay ? "Play" : "Build", true, dimmed);
                }
                if (!focusedGameActionId.isEmpty()) {
                    return LauncherSecondDisplay.State.explain(
                            GameHelp.actionTitle(focusedGameActionId),
                            GamePage.areaTitle(activeGameSettingsArea),
                            GameHelp.action(focusedGameActionId), "", "",
                            "Back to game", true, dimmed);
                }
                String summary = activeGamePageModel == null ? ""
                        : GamePage.areaSummary(activeGamePageModel, activeGameSettingsArea);
                return LauncherSecondDisplay.State.explain(
                        GamePage.areaTitle(activeGameSettingsArea), name(folder),
                        GameHelp.area(activeGameSettingsArea), summary, "",
                        "Back to game", true, dimmed);
            }
            GameSettingInfo focused = gameSettingsNavFocused
                    ? null : gameSettingsRows.get(gameSettingsFocusId);
            String place = gameSettingsAreaTitle(activeGameSettingsArea);
            if (focused != null) {
                return LauncherSecondDisplay.State.explain(focused.label, place,
                        gameSettingDescription(focused), gameSettingValueLabel(focused),
                        gameSettingDefaultLabel(focused),
                        "Back to game", true, dimmed);
            }
            String roster = gameSettingsSectionRoster(gameSettingsSectionName);
            String sectionName = gameSettingsSectionLabel(activeGameSettingsArea,
                    gameSettingsSectionName);
            String sectionBody = sectionName.isEmpty()
                    ? "Settings for this game only."
                    : "Section: " + sectionName;
            if (!roster.isEmpty()) sectionBody += "\nOptions: " + roster;
            return LauncherSecondDisplay.State.explain(name(folder) + " settings", place,
                    sectionBody,
                    "", "", "Back to game", true, dimmed);
        }
        if (gameSavesPageVisible && activeGamePageFolder != null) {
            File folder = activeGamePageFolder;
            return LauncherSecondDisplay.State.explain("Saves", name(folder),
                    "Manage this game's save.",
                    "", "", SecondDisplayChrome.BACK_TO_GAME, true, dimmed);
        }
        if (activeGameAreaId != null && activeGamePageFolder != null
                && devicePage.getVisibility() == View.VISIBLE) {
            return LauncherSecondDisplay.State.explain(GamePage.areaTitle(activeGameAreaId),
                    name(activeGamePageFolder), GamePage.areaDescription(activeGameAreaId),
                    "", "", SecondDisplayChrome.BACK_TO_GAME, true, dimmed);
        }
        if (gameOverviewVisible && devicePage.getVisibility() == View.VISIBLE
                && activeGamePageFolder != null) {
            File folder = activeGamePageFolder;
            if (!focusedGameAreaId.isEmpty()) {
                String summary = activeGamePageModel == null ? ""
                        : GamePage.areaSummary(activeGamePageModel, focusedGameAreaId);
                return LauncherSecondDisplay.State.explain(
                        GamePage.areaTitle(focusedGameAreaId), name(folder),
                        GameHelp.area(focusedGameAreaId), summary,
                        "", "Open", true, dimmed);
            }
            if (gamePlayFocused) {
                boolean readyForPlay = LibraryReadiness.ready(folder,
                        codeFor(folder.getName()));
                return LauncherSecondDisplay.State.explain(
                        readyForPlay ? "Play" : "Build", name(folder),
                        GameHelp.action(readyForPlay ? "play" : "build"),
                        "", "", readyForPlay ? "Play" : "Build", true, dimmed);
            }
            boolean ready = LibraryReadiness.ready(folder, codeFor(folder.getName()));
            String built = builtWith(folder);
            String detail = built.isEmpty() ? "Title ID  " + folder.getName()
                    : version().equals(built)
                            ? "Up to date · Apricot Native " + built
                            : "Built with Apricot Native " + built;
            File gameFile = new File(folder, "game.3ds");
            String body = StorageUsage.format(gameFile.length()) + " · " + folder.getName();
            PlayLedger.Stats stats = playStats(folder);
            return LauncherSecondDisplay.State.card(name(folder),
                    ready ? "Ready to play" : "Build needed", detail, body,
                    secondDisplayIcon(folder), ready,
                    SecondDisplayChrome.gamePrimaryLabel(ready), ready ? "ic_play" : "ic_build",
                    SecondDisplayChrome.gamePageSecondaryLabel(), "ic_back", true, dimmed, true,
                    stats == null ? 0 : stats.playTime, stats == null ? 0 : stats.lastRun,
                    stats == null ? 0 : stats.lastPlayed,
                    folder.getName(),
                    libraryPage.gamePosition(folder.getName()), libraryPage.gameColumns());
        }
        String selectedBuildId = selectedBuildId();
        if (selectedBuildId != null && devicePage.getVisibility() != View.VISIBLE) {
            File folder = isDumpId(selectedBuildId) ? null : findGame(selectedBuildId);
            String title = buildDisplayName(selectedBuildId);
            String status = buildCurrentStatus.isEmpty() ? "Building…" : buildCurrentStatus;
            String body = !buildProgressNote.isEmpty() ? buildProgressNote
                    : (!buildTotalStatus.isEmpty() ? buildTotalStatus : "Progress is on the cover.");
            int progress = -1;
            boolean indeterminate = buildCurrentIndeterminate || buildCurrentProgress < 0;
            if (!indeterminate) {
                progress = Math.max(0, Math.min(100, buildCurrentProgress / 10));
            }
            return LauncherSecondDisplay.State.build(
                    title, status, body, secondDisplayIcon(folder), progress, indeterminate,
                    SecondDisplayChrome.buildPrimaryLabel(), "ic_build",
                    SecondDisplayChrome.buildSecondaryLabel(), dimmed, selectedBuildId,
                    libraryPage.gamePosition(selectedBuildId), libraryPage.gameColumns());
        }
        if (devicePage.getVisibility() == View.VISIBLE) {
            if (deviceSettingsPage != null && deviceSettingsPage.atHub()) {
                PageModels.Section focusedSection = deviceSettingsPage.section(
                        deviceFocusSectionId);
                if (focusedSection != null) {
                    return LauncherSecondDisplay.State.explain(focusedSection.title,
                            "Settings", focusedSection.summary, "", "", null, dimmed);
                }
                return LauncherSecondDisplay.State.explain("Settings",
                        "Choose a section",
                        "Open Library & storage, Screen, Performance, Controls, 3DS system, "
                                + "App, Help or About.",
                        "", "", null, dimmed);
            }
            int section = Math.max(0, Math.min(deviceSection, DEVICE_SECTIONS.length - 1));
            // SettingsPage path: explain the focused row (Peanuts SettingsPage.explainRow).
            if (!deviceNavFocused && deviceSettingsPage != null
                    && !deviceFocusItemId.isEmpty()) {
                PageModels.Item item = deviceSettingsPage.item(
                        deviceFocusSectionId, deviceFocusItemId);
                PageModels.Section place = deviceSettingsPage.section(deviceFocusSectionId);
                if (item != null && place != null) {
                    return LauncherSecondDisplay.State.explain(item.title, place.title,
                            item.description, deviceSettingsPage.valueLabel(item),
                            deviceSettingsPage.defaultLabel(item),
                            SecondDisplayChrome.settingsPrimaryLabel(true), dimmed);
                }
            }
            // Legacy DeviceSettingTag path (showDeviceLegacy helpers).
            DeviceSettingTag focused = deviceNavFocused
                    ? null : findDeviceSetting(devicePage, deviceFocusKey);
            if (focused != null) {
                return LauncherSecondDisplay.State.explain(deviceSettingLabel(focused.key),
                        DEVICE_SECTIONS[section], focused.description,
                        deviceSettingValue(focused),
                        SettingsHelp.defaultValue(focused.key, strongSettingsDefaults()),
                        SecondDisplayChrome.settingsPrimaryLabel(true), dimmed);
            }
            PageModels.Section modelSection = deviceSettingsPage == null
                    ? null : deviceSettingsPage.section(deviceSectionId());
            File root = configuredGameRoot();
            String body;
            String roster = "";
            if (modelSection != null && !modelSection.summary.isEmpty()) {
                body = modelSection.summary;
                roster = SettingsHelp.sectionRoster(modelSection);
            } else if ("Library & storage".equals(DEVICE_SECTIONS[section])) {
                body = games.size() + (games.size() == 1 ? " game discovered. " : " games discovered. ")
                        + (root == null ? "Choose a packs folder to scan."
                                : "Packs folder: " + root.getPath());
            } else {
                body = "Settings for this device.";
            }
            String title = modelSection != null ? modelSection.title : DEVICE_SECTIONS[section];
            if (!roster.isEmpty()) {
                return LauncherSecondDisplay.State.section(title, "Settings", body, roster,
                        dimmed);
            }
            return LauncherSecondDisplay.State.explain(title,
                    "Settings", body, "", "",
                    null, dimmed);
        }
        if (selectedGame == null) {
            File root = configuredGameRoot();
            String subtitle;
            if (root == null) {
                subtitle = "Choose a packs folder in Settings";
            } else if (games.isEmpty()) {
                subtitle = "No games yet · Rescan from Settings";
            } else if (displayedGames.isEmpty()) {
                subtitle = "No matches for this search";
            } else {
                subtitle = "Apricot Native " + version() + " · " + PlayCoins.label(currentPlayCoins());
            }
            return LauncherSecondDisplay.State.logo(subtitle, true, dimmed);
        }
        boolean ready = LibraryReadiness.ready(selectedGame, codeFor(selectedGame.getName()));
        String built = builtWith(selectedGame);
        String detail = built.isEmpty() ? "Title ID  " + selectedGame.getName()
                : version().equals(built)
                        ? "Up to date · Apricot Native " + built
                        : "Built with Apricot Native " + built;
        File gameFile = new File(selectedGame, "game.3ds");
        String body = StorageUsage.format(gameFile.length()) + " · " + selectedGame.getName();
        PlayLedger.Stats stats = playStats(selectedGame);
        return LauncherSecondDisplay.State.card(name(selectedGame),
                ready ? "Ready to play" : "Build needed", detail, body,
                secondDisplayIcon(selectedGame), ready,
                ready ? "Play" : "Build", ready ? "ic_play" : "ic_build",
                "Details", null, true, dimmed, false,
                stats == null ? 0 : stats.playTime, stats == null ? 0 : stats.lastRun,
                stats == null ? 0 : stats.lastPlayed,
                selectedGame.getName(),
                libraryPage.gamePosition(selectedGame.getName()), libraryPage.gameColumns());
    }

    private PlayLedger.Stats playStats(File folder) {
        try {
            return PlayLedger.read(new File(getFilesDir(), "apricot-play-ledger.tsv"))
                    .get(folder.getName().toUpperCase(Locale.ROOT));
        } catch (IOException error) {
            android.util.Log.w("ApricotNative", "Could not read game play history", error);
            return null;
        }
    }

    /** the game's name: its profile's, or the one its banner gives. */
    private String name(File folder) {
        String id = folder.getName();
        if ("download-play".equals(id)) return "Download Play";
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
            LinearLayout tile = PocketUi.card(Launcher.this);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(dp(PocketUi.SPACE_3), dp(PocketUi.SPACE_3),
                    dp(PocketUi.SPACE_3), dp(PocketUi.SPACE_3));
            tile.setFocusable(true);
            tile.setMinimumHeight(dp(172));
            android.graphics.drawable.Drawable defaultBackground = tile.getBackground();
            StateListDrawable backgrounds = new StateListDrawable();
            backgrounds.addState(new int[] {android.R.attr.state_focused},
                    PocketUi.round(Launcher.this, PocketUi.background(Launcher.this),
                            PocketUi.RADIUS_CARD, PocketUi.accentColor(Launcher.this), 2));
            backgrounds.addState(new int[] {android.R.attr.state_selected},
                    PocketUi.round(Launcher.this, PocketUi.background(Launcher.this),
                            PocketUi.RADIUS_CARD, PocketUi.accentColor(Launcher.this), 1));
            backgrounds.addState(new int[] {}, defaultBackground);
            tile.setBackground(PocketUi.ripple(Launcher.this, backgrounds));

            FrameLayout cover = new FrameLayout(Launcher.this);
            LinearLayout.LayoutParams coverParams = new LinearLayout.LayoutParams(dp(100), dp(100));
            coverParams.bottomMargin = dp(PocketUi.SPACE_2);
            tile.addView(cover, coverParams);
            Bitmap bitmap = BitmapFactory.decodeFile(new File(folder, "icon.png").getPath());
            if (bitmap != null) {
                ImageView icon = new ImageView(Launcher.this);
                icon.setImageBitmap(bitmap);
                icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
                icon.setBackground(PocketUi.round(Launcher.this,
                        PocketUi.background(Launcher.this), PocketUi.RADIUS_CONTROL, 0, 0));
                icon.setClipToOutline(true);
                cover.addView(icon, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            } else {
                String gameName = name(folder);
                TextView letter = new TextView(Launcher.this);
                letter.setText(gameName.isEmpty() ? "?" : gameName.substring(0, 1).toUpperCase(Locale.ROOT));
                letter.setTextColor(PocketUi.onBananaColor(Launcher.this));
                letter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 36);
                letter.setTypeface(PocketUi.face(800));
                letter.setGravity(Gravity.CENTER);
                letter.setBackground(PocketUi.round(Launcher.this,
                        PocketUi.bananaColor(Launcher.this),
                        PocketUi.RADIUS_TILE, 0, 0));
                cover.addView(letter, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }

            String gameName = name(folder);
            TextView title = PocketUi.heading(Launcher.this, gameName);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, PocketUi.TEXT_BODY);
            title.setGravity(Gravity.CENTER);
            title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            String built = builtWith(folder);
            boolean ready = LibraryReadiness.ready(folder, codeFor(folder.getName()));
            String buildSummary = !ready ? "Build needed"
                    : built.isEmpty() ? "Ready to play · build version unknown"
                    : version().equals(built) ? "Ready to play"
                    : "Ready · update available · built with " + built;
            TextView state = PocketUi.chip(Launcher.this, buildSummary);
            state.setTextSize(TypedValue.COMPLEX_UNIT_SP, PocketUi.TEXT_CAPTION);
            state.setMaxLines(1);
            state.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tile.addView(title, PocketUi.fill());
            LinearLayout.LayoutParams stateParams = PocketUi.gapTop(Launcher.this, PocketUi.SPACE_1);
            tile.addView(state, stateParams);
            tile.setContentDescription(gameName + ", " + buildSummary
                    + ". Tap to play or build. Hold or press Y for details.");
            tile.setOnFocusChangeListener((view, focused) -> {
                if (focused) {
                    selectGame(folder);
                }
            });
            tile.setOnKeyListener((view, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                        && keyCode == KeyEvent.KEYCODE_BUTTON_Y) {
                    selectGame(folder);
                    showGameDetails(folder);
                    return true;
                }
                return false;
            });
            return tile;
        }
    }

    private AlertDialog dumpBuildSheetDialog;

    /**
     * Dismiss the build sheet, then run {@code action} on a view that stays attached.
     * Posting on the sheet's content after dismiss never runs (detached RunQueue).
     */
    private void runAfterBuildSheet(Runnable action) {
        if (dumpBuildSheetDialog != null) {
            dumpBuildSheetDialog.dismiss();
            dumpBuildSheetDialog = null;
        }
        // Never post on the dismissed sheet content (ManageSheetDispatch).
        ManageSheetDispatch.Host where = ManageSheetDispatch.hostAfterDismiss(
                toolbarHost != null,
                getWindow() != null && getWindow().getDecorView() != null);
        if (where == ManageSheetDispatch.Host.TOOLBAR) {
            toolbarHost.post(action);
        } else if (where == ManageSheetDispatch.Host.DECOR) {
            getWindow().getDecorView().post(action);
        } else {
            action.run();
        }
    }

    /** Details use only metadata already present in the installed game folder. */
    private void showGameDetails(File folder) {
        if (folder == null) return;
        selectedGame = folder;
        activeGamePageFolder = folder;
        activeGameAreaId = null;
        focusedGameAreaId = "";
        focusedGameActionId = "";
        gamePlayFocused = false;
        gameOverviewVisible = true;
        gameSettingsPageVisible = false;
        gameSavesPageVisible = false;
        gameSettingsPage = null;
        gamesPage.setVisibility(View.GONE);
        devicePage.setVisibility(View.VISIBLE);
        devicePage.requestApplyInsets();
        hideToolbarChrome();
        renderGameOverview();
        updateLauncherSecondDisplay();
    }

    private void renderGameOverview() {
        File folder = activeGamePageFolder;
        if (!gameOverviewVisible || folder == null) return;
        GamePage.Model model = gamePageModel(folder);
        activeGamePageModel = model;
        GamePage.Callbacks callbacks = gamePageCallbacks(folder);
        activeGamePageCallbacks = callbacks;
        View showing = devicePage.getChildCount() == 0 ? null : devicePage.getChildAt(0);
        PagePlace keep = showing != null
                && GamePage.overviewTag(folder.getName()).equals(showing.getTag())
                ? PagePlace.of(GamePage.pageScroll(showing)) : null;
        View page = GamePage.create(this, model, callbacks);
        devicePage.removeAllViews();
        devicePage.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (keep != null) {
            keep.restore(GamePage.pageScroll(page));
        } else {
            PocketUi.enter(page);
            focusGamePageIfIdle(page, () -> {
                View focus = GamePage.firstAreaTile(page);
                return focus != null ? focus : firstFocusable(page);
            });
        }
    }

    private GamePage.Model gamePageModel(File folder) {
        String built = builtWith(folder);
        String current = version();
        PlayLedger.Stats playStats = null;
        try {
            playStats = PlayLedger.read(new File(getFilesDir(), "apricot-play-ledger.tsv"))
                    .get(folder.getName().toUpperCase(Locale.ROOT));
        } catch (IOException error) {
            android.util.Log.w("ApricotNative", "Could not read game play history", error);
        }
        String buildStatus = built.isEmpty() ? "Build version not recorded"
                : current.equals(built) ? "Up to date (Apricot Native " + built + ")"
                : "Update available (built with Apricot Native " + built + ")";
        boolean ready = LibraryReadiness.ready(folder, codeFor(folder.getName()));
        boolean buildingGame = isLibraryGameBuilding(folder.getName());
        boolean updateAvailable = gameNeedsAppUpdate(folder);
        int livePercent = buildingGame && isActiveBuildTarget(folder.getName())
                ? liveBuildPercent() : -1;
        String launchStatus = buildingGame
                ? (livePercent >= 0
                        ? PocketUi.joined("Building", livePercent + " %")
                        : (buildCurrentStatus.isEmpty() ? "Building…" : buildCurrentStatus))
                : (ready ? "Ready to play" : "Build needed");
        String size = StorageUsage.format(new File(folder, "game.3ds").length());
        String location = folder.getPath();
        if (!isCanonicalLocation(folder)) {
            location += " (older copy; its remembered folder is unavailable)";
        }
        File originalDump = dumpSourceFor(folder);
        PackContentStatus.Summary content = PackContentStatus.forPack(folder, originalDump);
        GamePage.Model model = new GamePage.Model(folder.getName(), name(folder), size,
                launchStatus, location, buildStatus, gameUpdateStatus(folder),
                content.base, content.gameUpdate, content.dlc,
                ready, buildingGame,
                updateAvailable, livePercent, buildingGame && buildCurrentIndeterminate,
                buildingGame ? (!buildProgressNote.isEmpty() ? buildProgressNote : buildCurrentStatus)
                        : "",
                !titleIsRunning(folder) && !buildingGame
                        && !TextureQueue.shared().busyFor(folder.getName()),
                !titleIsRunning(folder) && !buildingGame
                        && !TextureQueue.shared().busyFor(folder.getName()), !buildingGame,
                new File(folder, "icon.png").getPath(), gameAreaSummaries(folder),
                ready && !buildingGame && originalDump != null && originalDump.isFile(),
                playStats == null ? 0 : playStats.lastPlayed,
                playStats == null ? 0 : playStats.playTime);
        return model;
    }

    private GamePage.Callbacks gamePageCallbacks(File folder) {
        return new GamePage.Callbacks() {
            @Override public void onPrimaryAction(String gameId) {
                if (!folder.getName().equals(gameId)) return;
                if (isLibraryGameBuilding(folder.getName())) {
                    libraryFilter = LibraryReadiness.FILTER_BUILDING;
                    showLibrary();
                } else {
                    playOrBuild(folder);
                }
            }
            @Override public void onAreaSelected(String gameId, String areaId) {
                if (folder.getName().equals(gameId)) routeGameArea(folder, areaId);
            }
            @Override public void onRebuild(String gameId) {
                if (folder.getName().equals(gameId)) rebuildGame(folder);
            }
            @Override public void onUpdate(String gameId) {
                if (folder.getName().equals(gameId)) rebuildGame(folder);
            }
            @Override public void onClearBuild(String gameId) {
                if (folder.getName().equals(gameId)) confirmClearBuild(folder);
            }
            @Override public void onRemoveFromLibrary(String gameId) {
                if (folder.getName().equals(gameId)) confirmRemoveFromLibrary(folder);
            }
            @Override public void onGameSettings(String gameId) {
                if (folder.getName().equals(gameId)) {
                    showGameSettingsPage(folder, GamePage.AREA_PROFILE_OPTIONS);
                }
            }
            @Override public void onSelectFolder(String gameId, GamePage.FolderTarget target) {
                if (!folder.getName().equals(gameId)) return;
                String kind;
                switch (target) {
                    case GAME:
                        kind = "game";
                        break;
                    case SAVE:
                        kind = "save";
                        break;
                    case BUILD:
                        kind = "build";
                        break;
                    default:
                        throw new IllegalStateException("Unknown game folder target: " + target);
                }
                requestFolderSelection(kind, folder);
            }
            @Override public void onResetFolders(String gameId) {
                if (folder.getName().equals(gameId)) confirmResetGameFolders(folder);
            }
            @Override public void onManageSave(String gameId) {
                if (folder.getName().equals(gameId)) showGameSavesPage(folder);
            }
            @Override public void onMoveGame(String gameId) {
                if (folder.getName().equals(gameId)) chooseMoveTarget(folder);
            }
            @Override public void onDeleteOriginalDump(String gameId) {
                if (folder.getName().equals(gameId)) confirmDeleteOriginalDump(folder);
            }
            @Override public void onHelpAndReport(String gameId) {
                if (folder.getName().equals(gameId)) showGameHelp(folder);
            }
            @Override public void onPinShortcut(String gameId) {
                if (folder.getName().equals(gameId)) pin(folder);
            }
            @Override public void onClose() {
                returnToGameLibrary();
            }
            @Override public void onOpenBuilds(String gameId) {
                showBuildsPage(gameId);
            }
            @Override public void onAreaFocused(String gameId, String areaId) {
                if (!folder.getName().equals(gameId)) return;
                focusedGameAreaId = areaId;
                focusedGameActionId = "";
                gamePlayFocused = false;
                updateLauncherSecondDisplay();
            }
            @Override public void onPlayFocused(String gameId) {
                if (!folder.getName().equals(gameId)) return;
                focusedGameAreaId = "";
                focusedGameActionId = "";
                gamePlayFocused = true;
                updateLauncherSecondDisplay();
            }
            @Override public void onActionFocused(String gameId, String actionId) {
                if (!folder.getName().equals(gameId)) return;
                focusedGameAreaId = "";
                focusedGameActionId = actionId;
                gamePlayFocused = false;
                updateLauncherSecondDisplay();
            }
        };
    }

    private void confirmDeleteOriginalDump(File folder) {
        File dump = dumpSourceFor(folder);
        if (dump == null || !dump.isFile()) return;
        String size = StorageUsage.format(dump.length());
        String addonNote = TitleUpdateDump.cleanupSummary(dump, folder);
        PocketUi.confirmDanger(this, "Delete the original dump?",
                dump.getName() + " (" + size + ") is deleted. " + name(folder)
                        + " keeps playing from its pack, with its saves."
                        + (addonNote.isEmpty() ? "" : " " + addonNote),
                "Delete", () -> deleteOriginalDump(folder, dump, null));
    }

    private Map<String, String> gameAreaSummaries(File folder) {
        String id = folder.getName();
        if (id.equals(gameAreaSummaryId)) return gameAreaSummaryCache;
        gameAreaSummaryId = id;
        Map<String, String> summaries = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        String encoded = GameSettingsBridge.snapshot(
                folder.getAbsolutePath(), getFilesDir().getAbsolutePath());
        if (encoded != null) {
            try {
                JSONArray rows = new JSONObject(encoded).getJSONArray("rows");
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject row = rows.getJSONObject(i);
                    String section = row.optString("section", "");
                    String area = null;
                    for (String candidate : new String[] {
                            GamePage.AREA_GRAPHICS, GamePage.AREA_PROFILE_OPTIONS,
                            GamePage.AREA_CONTROLS, GamePage.AREA_AMIIBO,
                            GamePage.AREA_ADVANCED}) {
                        if (gameSettingsAreaIncludes(candidate, section)) {
                            area = candidate;
                            break;
                        }
                    }
                    if (area == null || counts.getOrDefault(area, 0) >= 2) continue;
                    String rowId = row.optString("id", "");
                    if (GamePage.AREA_CONTROLS.equals(area)
                            && (rowId.startsWith("button:") || rowId.startsWith("global:"))) {
                        continue;
                    }
                    String value = row.optString("value", "").trim();
                    if (value.isEmpty()) continue;
                    String part = row.optString("label", "Setting") + " · " + value;
                    if (part.length() > 38) part = part.substring(0, 35).trim() + "…";
                    String prior = summaries.get(area);
                    summaries.put(area, prior == null ? part : prior + "  ·  " + part);
                    counts.put(area, counts.getOrDefault(area, 0) + 1);
                }
            } catch (org.json.JSONException error) {
                BuildTrace.mark(this, "Could not read game area summaries for " + id, error);
            }
        }
        TextureQueue.Job textureJob = TextureQueue.shared().snapshot().forGame(folder.getName());
        summaries.put(GamePage.AREA_CONTENT, ContentFiles.modsSummary(folder)
                + " · " + ContentFiles.cheatsSummary(folder)
                + " · " + (textureJob == null
                        ? ContentFiles.texturesSummary(folder)
                        : TextureQueue.progressLine(textureJob)));
        summaries.put(GamePage.AREA_MULTIPLAYER, multiplayerSummary());
        gameAreaSummaryCache = Collections.unmodifiableMap(summaries);
        return gameAreaSummaryCache;
    }

    private void returnToGameLibrary() {
        File folder = activeGamePageFolder;
        showLibrary();
        if (folder != null) {
            selectedGame = folder;
            restoreLibraryGameFocus(folder);
        }
    }

    /** Peanuts Builds page: Now / History over the library body. */
    private void showBuildsPage(String focusId) {
        if (!buildsPageVisible) {
            buildsReturn = BuildsReturn.fromGamePage(gameSettingsPageVisible, gameOverviewVisible,
                    activeGamePageFolder == null ? null : activeGamePageFolder.getName(),
                    activeGameSettingsArea);
        }
        buildsPageVisible = true;
        activeGameAreaId = null;
        gameOverviewVisible = false;
        gameSettingsPageVisible = false;
        gameSavesPageVisible = false;
        gameSettingsPage = null;
        activeGamePageFolder = null;
        gamesPage.setVisibility(View.GONE);
        devicePage.setVisibility(View.VISIBLE);
        devicePage.requestApplyInsets();
        hideToolbarChrome();
        buildsPage = new BuildsPage(this, new BuildsPage.Host() {
            @Override public BuildSteps.Now now() {
                return buildsNowSnapshot();
            }

            @Override public List<BuildSteps.Waiting> waiting() {
                return buildsWaitingSnapshot();
            }

            @Override public List<BuildHistory.Record> history() {
                return BuildHistory.list(Launcher.this);
            }

            @Override public void onRetry(String gameId) {
                closeBuildsPage();
                if (isDumpId(gameId)) {
                    File dump = findDump(gameId);
                    if (dump != null) startImmediateDumpBuild(dump);
                    return;
                }
                File folder = findGame(gameId);
                if (folder != null) rebuildGame(folder);
            }

            @Override public void onOpenGame(String gameId) {
                closeBuildsPage();
                if (isDumpId(gameId)) {
                    File dump = findDump(gameId);
                    if (dump != null) showDumpManageSheet(dump);
                    return;
                }
                File folder = findGame(gameId);
                if (folder != null) showGameDetails(folder);
            }

            @Override public void onRemoveWaiting(String gameId) {
                removeWaitingBuild(gameId);
            }

            @Override public void onBuildNext(String gameId) {
                reorderWaitingBuild(gameId, Builder.MOVE_NEXT);
            }

            @Override public void onMoveWaiting(String gameId, int delta) {
                reorderWaitingBuild(gameId, delta);
            }

            @Override public void onPause() {
                sendBuildCommand(Builder.ACTION_PAUSE);
            }

            @Override public void onResume() {
                sendBuildCommand(Builder.ACTION_RESUME);
            }

            @Override public void onStop() {
                confirmStopBuild();
            }

            @Override public boolean paused() {
                return buildPaused;
            }

            @Override public void onShareLog(BuildHistory.Record record) {
                shareBuildLog(record);
            }

            @Override public void onClose() {
                closeBuildsPage();
            }
        });
        if (focusId != null && !isBuildProgressVisible()) {
            buildsPage.setTab(BuildsPage.TAB_HISTORY);
        }
        devicePage.removeAllViews();
        devicePage.addView(buildsPage.view(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        PocketUi.enter(buildsPage.view());
        updateLauncherSecondDisplay();
    }

    private boolean buildPaused;

    private void reorderWaitingBuild(String gameId, int move) {
        if (!isBuildProgressVisible() || gameId == null) return;
        Intent request = new Intent(this, Builder.class)
                .setAction(Builder.ACTION_REORDER)
                .putExtra(Builder.EXTRA_QUEUE_KEY, gameId)
                .putExtra(Builder.EXTRA_QUEUE_MOVE, move)
                .putExtra("receiver", progress);
        try {
            if (startService(request) == null) {
                Popups.warning(this, "Could not contact the build queue", null);
            }
        } catch (RuntimeException error) {
            BuildTrace.mark(this, "could not reorder waiting build " + gameId, error);
            Popups.warning(this, "Could not reorder the build queue: " + error.getMessage(), null);
        }
    }

    private void sendBuildCommand(String action) {
        if (!isBuildProgressVisible()) return;
        Intent request = new Intent(this, Builder.class)
                .setAction(action)
                .putExtra("receiver", progress);
        try {
            if (startService(request) == null) {
                Popups.warning(this, "Could not contact the build queue", null);
            }
        } catch (RuntimeException error) {
            BuildTrace.mark(this, "build command failed " + action, error);
            Popups.warning(this, "Could not update the build: " + error.getMessage(), null);
        }
    }

    private void confirmStopBuild() {
        PocketUi.dialog(this)
                .setTitle("Stop this build?")
                .setMessage("The game stays as it was. Waiting games stay in the queue.")
                .setPositiveButton("Stop", (dialog, which) -> {
                    buildPaused = false;
                    sendBuildCommand(Builder.ACTION_STOP);
                })
                .setNegativeButton("Keep building", null)
                .show();
    }

    private void shareBuildLog(BuildHistory.Record record) {
        if (record == null) return;
        File dir = new File(getFilesDir(), "build-logs");
        File log = !BuildLogShare.keptName(record.log) ? BuildLogShare.newestLog(dir, record.id)
                : new File(dir, record.log);
        if (log == null || !log.isFile()) {
            Popups.info(this, "No build log was kept for this build", null);
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(PocketUi.small(this,
                "The zip holds this build's log and a short summary. No keys, game files, or saves."),
                PocketUi.fill());
        AlertDialog sheet = PocketUi.sheet(this, "Build log of " + record.name, box)
                .setPositiveButton("Share", null)
                .setNeutralButton("Save to a folder", null)
                .setNegativeButton("Cancel", null)
                .show();
        sheet.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            sheet.dismiss();
            writeBuildLogZip(record, log, null, true);
        });
        sheet.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            sheet.dismiss();
            pendingBuildLog = log;
            pendingBuildLogRecord = record;
            Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/zip")
                    .putExtra(Intent.EXTRA_TITLE, "apricot-build-" + BuildLogShare.safeId(record.id) + ".zip");
            try {
                startActivityForResult(create, SAVE_BUILD_LOG);
            } catch (android.content.ActivityNotFoundException error) {
                pendingBuildLog = null;
                pendingBuildLogRecord = null;
                Popups.warning(this, "No document picker is available to save the build log.",
                        "save-build-log");
            }
        });
    }

    private File pendingBuildLog;
    private BuildHistory.Record pendingBuildLogRecord;

    private void writeBuildLogZip(BuildHistory.Record record, File log, Uri destination,
            boolean share) {
        final Uri[] shared = new Uri[1];
        inBackground(share ? "Sharing build log" : "Saving build log", progress -> {
            File zip = new File(getCacheDir(),
                    "apricot-build-" + BuildLogShare.safeId(record.id) + ".zip");
            String summary = BuildLogShare.summary(version(),
                    Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE,
                    record.name, record.id, BuildHistory.OK.equals(record.result), record.message);
            BuildLogShare.writeZip(zip, summary, log);
            if (destination != null) {
                try (InputStream in = new FileInputStream(zip);
                        OutputStream out = getContentResolver().openOutputStream(destination)) {
                    if (out == null) {
                        throw new IOException("the document provider did not open the log");
                    }
                    byte[] buffer = new byte[1 << 16];
                    int read;
                    while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
                }
                return "Build log saved";
            }
            String filename = zip.getName();
            android.content.ContentResolver resolver = getContentResolver();
            Uri downloads = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            try {
                resolver.delete(downloads,
                        android.provider.MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                        new String[] {filename});
            } catch (SecurityException ignored) {
            }
            android.content.ContentValues values = new android.content.ContentValues();
            values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, filename);
            values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/zip");
            Uri copy = resolver.insert(downloads, values);
            if (copy == null) throw new IOException("Downloads took no new file");
            try (InputStream in = new FileInputStream(zip);
                    OutputStream out = resolver.openOutputStream(copy)) {
                if (out == null) throw new IOException("Downloads did not open the log");
                byte[] buffer = new byte[1 << 16];
                int read;
                while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            }
            shared[0] = copy;
            return null;
        }, () -> {
            if (!share || shared[0] == null) return;
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/zip");
            send.putExtra(Intent.EXTRA_SUBJECT, "Apricot Native build log: " + record.name);
            send.putExtra(Intent.EXTRA_STREAM, shared[0]);
            send.setClipData(android.content.ClipData.newRawUri("Build log", shared[0]));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                startActivity(Intent.createChooser(send, "Share build log"));
            } catch (android.content.ActivityNotFoundException error) {
                Popups.info(this, "No app can share this build log", null);
            }
        });
    }

    private void removeWaitingBuild(String gameId) {
        int index = buildTargetIndex(gameId);
        if (!isBuildProgressVisible() || index <= buildActiveIndex
                || removedBuildTargetKeys.contains(gameId)
                || !pendingBuildQueueRemovals.add(gameId)) {
            return;
        }
        Intent request = new Intent(this, Builder.class)
                .setAction(Builder.ACTION_REMOVE_WAITING)
                .putExtra(Builder.EXTRA_QUEUE_KEY, gameId)
                .putExtra("receiver", progress);
        try {
            if (startService(request) == null) {
                pendingBuildQueueRemovals.remove(gameId);
                Popups.warning(this, "Could not contact the build queue", null);
            }
        } catch (RuntimeException error) {
            pendingBuildQueueRemovals.remove(gameId);
            BuildTrace.mark(this, "could not remove waiting build " + gameId, error);
            Popups.warning(this, "Could not remove the waiting build: " + error.getMessage(), null);
        }
    }

    private void showDriversPage(File game, String area) {
        driversReturnGame = game;
        driversReturnArea = area;
        driversPageVisible = true;
        gameSettingsPageVisible = false;
        gameOverviewVisible = false;
        gamesPage.setVisibility(View.GONE);
        devicePage.setVisibility(View.VISIBLE);
        devicePage.requestApplyInsets();
        hideToolbarChrome();
        driversPage = new DriversPage(this, new DriversPage.Host() {
            @Override public List<String> drivers() {
                return GpuDrivers.list(gpuDriversDir(), builtInTurnip());
            }

            @Override public String label(String name) {
                return GpuDrivers.label(gpuDriversDir(), name);
            }

            @Override public String chosen() {
                if (driversReturnGame != null) {
                    String encoded = GameSettingsBridge.snapshot(
                            driversReturnGame.getAbsolutePath(), getFilesDir().getAbsolutePath());
                    if (encoded == null) return "default";
                    try {
                        org.json.JSONArray rows = new org.json.JSONObject(encoded).getJSONArray("rows");
                        for (int i = 0; i < rows.length(); i++) {
                            org.json.JSONObject row = rows.getJSONObject(i);
                            if ("gpu_driver".equals(row.optString("id"))) {
                                return row.optBoolean("followsDefault")
                                        ? "default" : row.optString("value", "default");
                            }
                        }
                    } catch (org.json.JSONException ignored) {
                    }
                    return "default";
                }
                return serializedSetting("gpu_driver",
                        adrenoVulkanDefault() ? GpuDrivers.BUILT_IN : "system");
            }

            @Override public boolean forGame() {
                return driversReturnGame != null;
            }

            @Override public String gpu() {
                return rememberedGpu();
            }

            @Override public File cacheDir() {
                return getCacheDir();
            }

            @Override public File driversDir() {
                return gpuDriversDir();
            }

            @Override public void pick(String name) {
                pickGpuDriver(name);
                if (driversPage != null) driversPage.render();
            }

            @Override public void remove(String name) {
                confirmRemoveGpuDriver(name);
            }

            @Override public void pickZip() {
                startGpuDriverImport();
            }

            @Override public void installed(String name) {
                pickGpuDriver(name);
            }

            @Override public void failed(String message) {
                Popups.warning(Launcher.this, message, "gpu-driver");
            }

            @Override public void onClose() {
                closeDriversPage();
            }
        });
        devicePage.removeAllViews();
        devicePage.addView(driversPage.view(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        PocketUi.enter(driversPage.view());
        updateLauncherSecondDisplay();
    }

    private void closeDriversPage() {
        if (holdingDriversPage()) {
            restoreDriversPageIfHeld();
            return;
        }
        File game = driversReturnGame;
        String area = driversReturnArea;
        driversPageVisible = false;
        driversPage = null;
        driversReturnGame = null;
        driversReturnArea = null;
        if (game != null && area != null) {
            showGameSettingsPage(game, area);
            return;
        }
        showDevice(true);
    }

    private String rememberedGpu() {
        try {
            String gpu = new String(readAll(new File(new File(getFilesDir(), "config"), "gpu.txt")),
                    StandardCharsets.UTF_8).trim();
            return gpu.isEmpty() ? null : gpu;
        } catch (IOException ignored) {
            return null;
        }
    }

    private void pickGpuDriver(String name) {
        if (driversReturnGame != null) {
            if (!GameSettingsBridge.set(driversReturnGame.getAbsolutePath(),
                    getFilesDir().getAbsolutePath(), "gpu_driver", name)) {
                Popups.warning(this, "Could not save this game's GPU driver", "gpu-driver");
            }
            return;
        }
        applyDeviceSetting("gpu_driver", name);
    }

    private void confirmRemoveGpuDriver(String name) {
        PocketUi.dialog(this).setTitle("Remove " + GpuDrivers.label(gpuDriversDir(), name) + "?")
                .setMessage("This deletes the app's copy of the driver. Games and saves stay.")
                .setPositiveButton("Remove", (dialog, which) -> {
                    try {
                        GpuDrivers.delete(gpuDriversDir(), name, settingsFile());
                        if (name.equals(serializedSetting("gpu_driver", "system"))) {
                            applyDeviceSetting("gpu_driver", "system");
                        }
                        if (driversReturnGame != null) {
                            String chosen = null;
                            // A game still naming the removed driver follows the app default again.
                            String encoded = GameSettingsBridge.snapshot(
                                    driversReturnGame.getAbsolutePath(),
                                    getFilesDir().getAbsolutePath());
                            if (encoded != null) {
                                org.json.JSONArray rows = new org.json.JSONObject(encoded)
                                        .getJSONArray("rows");
                                for (int i = 0; i < rows.length(); i++) {
                                    org.json.JSONObject row = rows.getJSONObject(i);
                                    if ("gpu_driver".equals(row.optString("id"))
                                            && !row.optBoolean("followsDefault")) {
                                        chosen = row.optString("value");
                                    }
                                }
                            }
                            if (name.equals(chosen)) {
                                GameSettingsBridge.set(driversReturnGame.getAbsolutePath(),
                                        getFilesDir().getAbsolutePath(), "gpu_driver", "default");
                            }
                        }
                        if (driversPage != null) driversPage.render();
                    } catch (IOException | org.json.JSONException error) {
                        Popups.warning(this, "Could not remove that driver", "gpu-driver");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void closeBuildsPage() {
        BuildsReturn.Target back = buildsReturn;
        buildsReturn = null;
        buildsPageVisible = false;
        buildsPage = null;
        if (back != null) {
            File folder = findGame(back.gameId);
            if (folder != null) {
                if (back.buildPage) showGameBuildPage(folder);
                else showGameDetails(folder);
                return;
            }
        }
        showLibrary();
    }

    private BuildSteps.Now buildsNowSnapshot() {
        if (!building && !busyBuilding()) return null;
        String id = activeBuildLibraryId();
        if (id == null && !buildTargetKeys.isEmpty()
                && buildActiveIndex >= 0 && buildActiveIndex < buildTargetKeys.size()) {
            id = buildTargetKeys.get(buildActiveIndex);
        }
        if (id == null && !buildTargetKeys.isEmpty()) {
            id = buildTargetKeys.get(0);
        }
        if (id == null) return null;
        BuildSteps.Now n = new BuildSteps.Now();
        n.id = id;
        n.name = buildDisplayName(id);
        n.percent = liveBuildPercent();
        n.stage = buildCurrentStage;
        n.stagePercent = buildCurrentStagePercent;
        n.detail = !buildProgressNote.isEmpty() ? buildProgressNote : buildCurrentStatus;
        n.leftMs = BuildTime.leftMs(buildStartedAtMs, n.percent, System.currentTimeMillis());
        return n;
    }

    private List<BuildSteps.Waiting> buildsWaitingSnapshot() {
        List<BuildSteps.Waiting> out = new ArrayList<>();
        if (buildTargetKeys.isEmpty()) return out;
        int of = remainingBuildCount();
        int place = 0;
        for (int i = Math.max(0, buildActiveIndex + 1); i < buildTargetKeys.size(); i++) {
            String id = buildTargetKeys.get(i);
            if (removedBuildTargetKeys.contains(id)) continue;
            place++;
            out.add(new BuildSteps.Waiting(id, buildDisplayName(id), place, of));
        }
        return out;
    }

    private String buildDisplayName(String id) {
        if (id == null) return "";
        if (isDumpId(id)) {
            File dump = findDump(id);
            return dump != null ? dumpTitle(dump)
                    : new File(id.substring("dump:".length())).getName();
        }
        File folder = findGame(id);
        return folder != null ? name(folder) : id;
    }

    private void restoreLibraryGameFocus(File folder) {
        if (gamesPage == null || folder == null) return;
        gamesPage.post(() -> requestLibraryGameFocus(gamesPage, folder.getName()));
    }

    private boolean requestLibraryGameFocus(View view, String gameId) {
        if (LibraryCovers.isCardTag(view.getTag(), gameId) && view.isFocusable()) {
            return view.requestFocus();
        }
        if (!(view instanceof ViewGroup)) return false;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            if (requestLibraryGameFocus(group.getChildAt(i), gameId)) return true;
        }
        return false;
    }

    private void routeGameArea(File folder, String areaId) {
        if (GamePage.AREA_SAVES.equals(areaId)) {
            showGameSavesPage(folder);
        } else if (GameAreas3ds.contentArea(areaId)) {
            showGameContentPage(folder);
        } else if (GamePage.AREA_MULTIPLAYER.equals(areaId)) {
            showGameMultiplayerPage(folder);
        } else if (GamePage.AREA_BUILD.equals(areaId)) {
            showGameBuildPage(folder);
        } else if (GamePage.AREA_FILES.equals(areaId)) {
            showGameFilesPage(folder);
        } else if (GamePage.AREA_HELP.equals(areaId)) {
            showGameHelp(folder);
        } else if (GamePage.AREA_GRAPHICS.equals(areaId)
                || GamePage.AREA_PROFILE_OPTIONS.equals(areaId)
                || GamePage.AREA_CONTROLS.equals(areaId)
                || GamePage.AREA_AMIIBO.equals(areaId)
                || GamePage.AREA_ADVANCED.equals(areaId)) {
            showGameSettingsPage(folder, areaId);
        } else {
            Popups.warning(this, "That game area is not available", "game-area-missing");
        }
    }

    private void showGameBuildPage(File folder) {
        if (folder == null) return;
        activeGamePageFolder = folder;
        activeGamePageModel = gamePageModel(folder);
        activeGamePageCallbacks = gamePageCallbacks(folder);
        gameSettingsPage = null;
        gameSettingsRows.clear();
        View content = GamePage.buildArea(this, activeGamePageModel, activeGamePageCallbacks);
        showGameAreaPage(folder, GamePage.AREA_BUILD, content);
    }

    private void showGameFilesPage(File folder) {
        if (folder == null) return;
        activeGamePageFolder = folder;
        activeGamePageModel = gamePageModel(folder);
        activeGamePageCallbacks = gamePageCallbacks(folder);
        gameSettingsPage = null;
        gameSettingsRows.clear();
        String saveLocation;
        try {
            File save = saveDirectory(folder);
            saveLocation = save == null ? "Unavailable" : save.getPath();
        } catch (IOException error) {
            saveLocation = "Unavailable";
        }
        File buildData = shaderDataDirectory(folder);
        String buildLocation = buildData == null
                ? "Default game data and app cache" : buildData.getPath();
        View content = GamePage.filesArea(this, activeGamePageModel, activeGamePageCallbacks,
                folder.getPath(), saveLocation, buildLocation);
        if (content instanceof ViewGroup) {
            ((ViewGroup) content).addView(gameStorageGraph(folder),
                    PocketUi.gapTop(this, PocketUi.SPACE_2));
        }
        showGameAreaPage(folder, GamePage.AREA_FILES, content);
    }

    private void showGameSettingsPage(File folder, String areaId) {
        if (folder == null) return;
        if (titleIsRunning(folder)) {
            Popups.warning(this, "Close this game before changing its settings", "close-game-settings");
            return;
        }
        boolean samePage = gameSettingsPageVisible && gameSettingsFocusFolder != null
                && gameSettingsFocusFolder.equals(folder)
                && areaId.equals(activeGameSettingsArea);
        android.util.Log.i(GAME_SETTINGS_TRACE_TAG, "settings request"
                + " area=" + areaId
                + " game=" + folder.getName()
                + " samePage=" + samePage
                + " visible=" + gameSettingsPageVisible,
                new Throwable("settings page request call site"));
        PagePlace keep = samePage && gameSettingsPage != null
                ? PagePlace.of(gameSettingsPage.contentScroll()) : null;
        if (!samePage) {
            gameSettingsSearchText = "";
            gameSettingsSectionName = "";
            gameSettingsFocusId = "";
            gameSettingsNavFocused = false;
        }
        String encoded = GameSettingsBridge.snapshot(
                folder.getAbsolutePath(), getFilesDir().getAbsolutePath());
        if (encoded == null) {
            Popups.warning(this, "Could not read this game's settings", null);
            showLegacyGameSettingsFallback(folder, areaId);
            return;
        }
        try {
            JSONObject snapshot = new JSONObject(encoded);
            JSONArray rows = snapshot.getJSONArray("rows");
            Map<String, List<PageModels.Item>> grouped = new LinkedHashMap<>();
            Map<String, String> generatedByTitle = new LinkedHashMap<>();
            Map<String, String> titleByGenerated = new LinkedHashMap<>();
            Map<String, JSONObject> includedRows = new LinkedHashMap<>();
            gameSettingsRows.clear();
            gameSettingsFirstRow.clear();
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String sourceSection = row.getString("section");
                String id = row.getString("id");
                if (!gameSettingsAreaIncludes(areaId, sourceSection)) continue;
                if (GamePage.AREA_CONTROLS.equals(areaId)
                        && (id.startsWith("button:") || id.startsWith("global:"))) {
                    continue;
                }
                if (GamePage.AREA_GRAPHICS.equals(areaId) && "gpu_driver".equals(id)) {
                    includedRows.put(id, row);
                    continue;
                }
                String sectionTitle = gameSettingsDisplaySection(areaId, sourceSection, id);
                String sectionId = generatedByTitle.get(sectionTitle);
                if (sectionId == null) {
                    sectionId = "game-section-" + generatedByTitle.size();
                    generatedByTitle.put(sectionTitle, sectionId);
                    titleByGenerated.put(sectionId, sectionTitle);
                    grouped.put(sectionTitle, new ArrayList<>());
                }
                String label = row.getString("label");
                String value = row.getString("value");
                boolean followsDefault = row.getBoolean("followsDefault");
                JSONArray rowChoices = row.getJSONArray("choices");
                List<PageModels.Choice> choices = new ArrayList<>();
                List<String> choiceLabels = new ArrayList<>();
                for (int index = 0; index < rowChoices.length(); index++) {
                    JSONObject choice = rowChoices.getJSONObject(index);
                    String choiceLabel = choice.getString("label");
                    choices.add(new PageModels.Choice(choiceLabel, choice.getString("value")));
                    choiceLabels.add(choiceLabel);
                }
                if (choices.isEmpty()) continue;
                String group = row.optString("group", "").trim();
                if (!group.isEmpty()) {
                    List<PageModels.Item> sectionItems = grouped.get(sectionTitle);
                    String headingId = sectionId + "-" + group.toLowerCase(Locale.ROOT).replace(' ', '-');
                    if (PageModels.needsGroupHeading(sectionItems, headingId)) {
                        String headingHelp = "Graphics API".equals(group)
                                ? "OpenGL ES or Vulkan."
                                : group + ".";
                        sectionItems.add(new PageModels.Subsection(
                                headingId, group, headingHelp, group));
                    }
                }
                String help = row.optString("help", "").trim();
                String description = !help.isEmpty()
                        ? help
                        : ("Default follows the global setting, this game's profile, or built-in defaults."
                                + (choiceLabels.isEmpty() || ResolutionScale.isResolutionId(id) ? ""
                                        : " Choices: " + String.join(" · ", choiceLabels) + "."));
                grouped.get(sectionTitle).add(new PageModels.Setting(id, label,
                        description, id + " " + label, value, choices, true, followsDefault));
                gameSettingsRows.put(id, new GameSettingInfo(
                        sectionId, sectionTitle, label, description, value, followsDefault,
                        choiceLabels, PageModels.settingValueLabel(
                                value, choices, followsDefault)));
                gameSettingsFirstRow.putIfAbsent(sectionTitle, id);
                includedRows.put(id, row);
            }

            if (GamePage.AREA_AMIIBO.equals(areaId)) {
                List<PageModels.Item> amiiboItems = grouped.get("NFC / Amiibo");
                if (amiiboItems != null) addAmiiboCompatibilityItems(folder, amiiboItems);
            }
            if (GamePage.AREA_CONTROLS.equals(areaId)) {
                List<PageModels.Item> controlItems = grouped.get("Controls");
                if (controlItems != null) {
                    arrangeGameControls(folder, controlItems);
                    gameSettingsFirstRow.put("Controls", "game-button-mapping");
                }
            }
            if (GamePage.AREA_GRAPHICS.equals(areaId)) {
                List<PageModels.Item> picture = grouped.get("Picture");
                if (picture != null) {
                    PageModels.insertGameGpuDrivers(picture, new PageModels.Action(
                            "open-gpu-drivers", "GPU drivers",
                            gameGpuDriverSummary(includedRows.get("gpu_driver")),
                            "gpu driver drivers download turnip vulkan zip install remove system",
                            true));
                }
            }

            List<PageModels.Section> sections = new ArrayList<>();
            for (Map.Entry<String, List<PageModels.Item>> entry : grouped.entrySet()) {
                // Graphics already names the page; Picture rows keep their group headings.
                boolean showTitle = !(GamePage.AREA_GRAPHICS.equals(areaId)
                        && "Picture".equals(entry.getKey()));
                sections.add(new PageModels.Section(generatedByTitle.get(entry.getKey()),
                        entry.getKey(), entry.getValue(), showTitle));
            }
            if (sections.isEmpty()) {
                String sectionId = "game-section-empty";
                sections.add(new PageModels.Section(sectionId, "Settings", Collections.singletonList(
                        new PageModels.Info("none", "No settings in this area",
                                "This game's settings model provides no options here.",
                                "no options"))));
                generatedByTitle.put("Settings", sectionId);
                titleByGenerated.put(sectionId, "Settings");
                gameSettingsSectionName = "Settings";
            } else if (!generatedByTitle.containsKey(gameSettingsSectionName)) {
                gameSettingsSectionName = sections.get(0).title;
                gameSettingsSection = 0;
            }
            String selectedSectionId = generatedByTitle.get(gameSettingsSectionName);
            if (selectedSectionId == null) {
                selectedSectionId = sections.get(0).id;
                gameSettingsSectionName = sections.get(0).title;
            }
            activeGamePageFolder = folder;
            activeGameSettingsArea = areaId;
            activeGameAreaId = null;
            gameSettingsFocusFolder = folder;
            activeGamePageFolder = folder;
            gameOverviewVisible = false;
            gameSettingsPageVisible = true;
            gameSavesPageVisible = false;
            devicePage.setVisibility(View.VISIBLE);
            devicePage.requestApplyInsets();
            gamesPage.setVisibility(View.GONE);

            String title = name(folder);
            String subtitle = "";
            SettingsPage.Model model = new SettingsPage.Model(title, subtitle, "",
                    gameSettingsSearchText, selectedSectionId, sections, true,
                    gameSettingsCategoryHasOverrides(snapshot, areaId),
                    false, true, true, gameSettingsResetCategoryLabel(areaId),
                    !GamePage.AREA_GRAPHICS.equals(areaId)
                            && !GamePage.AREA_PROFILE_OPTIONS.equals(areaId)
                            && !GamePage.AREA_CONTROLS.equals(areaId)
                            && !GamePage.AREA_AMIIBO.equals(areaId)
                            && !GamePage.AREA_ADVANCED.equals(areaId));
            gameSettingsPage = SettingsPage.bind(this, model, new SettingsPage.Callbacks() {
                @Override public void onAction(String actionId) {
                    if ("browse-compatible-amiibo".equals(actionId)) {
                        showCompatibleAmiibo(folder);
                    } else if (actionId.startsWith(RESET_AMIIBO_DATA_ACTION)) {
                        resetAmiiboGameData(folder,
                                actionId.substring(RESET_AMIIBO_DATA_ACTION.length()));
                    } else if ("open-gpu-drivers".equals(actionId)) {
                        showDriversPage(folder, areaId);
                    } else if ("game-button-mapping".equals(actionId)) {
                        if (titleIsRunning(folder)) {
                            Popups.warning(Launcher.this,
                                    "Close this game before changing its settings",
                                    "close-game-settings");
                            return;
                        }
                        gameSettingsFocusId = actionId;
                        gameSettingsSectionName = "Controls";
                        gameSettingsNavFocused = false;
                        ButtonMapUi.forGame(Launcher.this, folder.getAbsolutePath(),
                                getFilesDir().getAbsolutePath(), name(folder), () -> {
                                    refreshGameSettingsRowsInPlace(folder);
                                    updateLauncherSecondDisplay();
                                });
                    }
                }

                @Override public void onSettingChanged(String sectionId, String settingId, String value) {
                    if (titleIsRunning(folder)) {
                        Popups.warning(Launcher.this, "Close this game before changing its settings", "close-game-settings");
                    } else if (!GameSettingsBridge.set(folder.getAbsolutePath(),
                            getFilesDir().getAbsolutePath(), settingId, value)) {
                        Popups.warning(Launcher.this, "Could not save this game's setting", "save-game-setting");
                    } else {
                        gameSettingsFocusId = settingId;
                        gameSettingsSectionName = titleByGenerated.get(sectionId);
                        gameSettingsNavFocused = false;
                        refreshGameSettingsRowsInPlace(folder);
                        updateLauncherSecondDisplay();
                    }
                }

                @Override public void onSectionSelected(String sectionId) {
                    gameSettingsSectionName = titleByGenerated.get(sectionId);
                    gameSettingsSection = Math.max(0,
                            new ArrayList<>(generatedByTitle.keySet()).indexOf(gameSettingsSectionName));
                    gameSettingsNavFocused = true;
                    gameSettingsFocusId = "";
                    focusedGameActionId = "";
                    updateLauncherSecondDisplay();
                }

                @Override public void onItemFocused(String sectionId, String itemId) {
                    gameSettingsSectionName = titleByGenerated.get(sectionId);
                    gameSettingsSection = Math.max(0,
                            new ArrayList<>(generatedByTitle.keySet()).indexOf(gameSettingsSectionName));
                    gameSettingsNavFocused = false;
                    gameSettingsFocusId = itemId == null ? "" : itemId;
                    focusedGameActionId = "";
                    updateLauncherSecondDisplay();
                }

                @Override public void onSearchChanged(String query) {
                    gameSettingsSearchText = query;
                    updateLauncherSecondDisplay();
                }

                @Override public void onResetCategory() {
                    gameSettingsFocusId = "reset-category";
                    gameSettingsNavFocused = false;
                    updateLauncherSecondDisplay();
                    confirmResetCategory(folder, areaId);
                }
            }, !samePage);
            View settings = gameSettingsPage.view();
            for (Map.Entry<String, JSONObject> entry : includedRows.entrySet()) {
                GameSettingInfo info = gameSettingsRows.get(entry.getKey());
                if (info == null) continue;
                View settingRow = findFocusableDescriptionIncludingHidden(settings, info.label + ":");
                if (settingRow != null) {
                    String settingId = entry.getKey();
                    JSONObject row = entry.getValue();
                    settingRow.setOnClickListener(view -> {
                        gameSettingsFocusId = settingId;
                        gameSettingsSectionName = info.section;
                        gameSettingsNavFocused = false;
                        updateLauncherSecondDisplay();
                        chooseGameSetting(folder, settingId, info.label, row);
                    });
                }
            }
            showGameAreaPage(folder, areaId, settings, keep == null);
            if (keep != null) {
                keep.restore(gameSettingsPage.contentScroll());
            } else {
                PocketUi.enter(settings);
                // A new page takes focus. A rebuild that kept its place lets
                // PagePlace put the same row back, matching device Settings.
                // Peanuts leaves that row alone when it already has the focus.
                settings.post(() -> {
                    if (gamePageHasFocus(settings)) return;
                    restoreGameSettingsFocus(settings, areaId);
                });
            }
            updateLauncherSecondDisplay();
        } catch (org.json.JSONException | IllegalArgumentException error) {
            gameSettingsPage = null;
            Popups.warning(this, "Could not read this game's settings: " + error.getMessage(), null);
            showLegacyGameSettingsFallback(folder, areaId);
        }
    }

    private View gameStorageGraph(File folder) {
        StorageUsage.Report report = storageUsageReport;
        StorageUsage.GameBreakdown gameUsage = null;
        if (report != null) {
            for (StorageUsage.GameBreakdown game : report.games) {
                if (game.id.equals(folder.getName())) {
                    gameUsage = game;
                    break;
                }
            }
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(5), dp(10), dp(5));
        card.setBackground(PocketUi.round(this, PocketUi.background(this),
                PocketUi.RADIUS_CARD, PocketUi.outlineColor(this), 1));
        String storageLabel = report == null ? "Storage · Measuring…"
                : gameUsage == null ? "Storage · Unavailable"
                : "Storage · " + (gameUsage.complete() ? ""
                        : "at least ") + StorageUsage.format(gameUsage.bytes);
        TextView summary = PocketUi.small(this, storageLabel);
        summary.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(summary);
        if (gameUsage != null) {
            card.addView(StorageBreakdownDialog.meter(this, gameUsage),
                    PocketUi.gapTop(this, 4));
            card.addView(StorageBreakdownDialog.legend(this, gameUsage),
                    PocketUi.gapTop(this, 4));
        }

        if (report == null) {
            requestStorageUsageRefresh(ready -> {
                if (gameSettingsPageVisible && folder.equals(activeGamePageFolder)
                        && GamePage.AREA_FILES.equals(activeGameAreaId)) {
                    showGameFilesPage(folder);
                }
            });
        }
        return card;
    }

    private void arrangeGameControls(File folder, List<PageModels.Item> items) {
        Map<String, PageModels.Item> byId = new LinkedHashMap<>();
        for (PageModels.Item item : items) byId.put(item.id, item);
        items.clear();
        items.add(new PageModels.Action("game-button-mapping", "Button mapping",
                ButtonMapUi.label(folder.getAbsolutePath(), getFilesDir().getAbsolutePath()),
                "button mapping 3ds a b x y l r zl zr start select controller", true));
        items.add(new PageModels.Subsection("touch", "Touch controls",
                "Touch cursor speed and visibility for this game. Unset values follow Settings.",
                "touch controls cursor speed visibility"));
        addGameControlRows(items, byId, "touch_speed", "cursor");
        items.add(new PageModels.Subsection("controller-mapping", "Controller mapping",
                "Face-button layout and stick routing for this game. Unset values follow Settings.",
                "controller mapping a b layout left stick d-pad right stick"));
        addGameControlRows(items, byId, "buttons_layout", "left_stick", "dpad", "right_stick");
        items.add(new PageModels.Subsection("input", "Input",
                "Camera, microphone, motion sensors, and gyroscope for this game.",
                "input camera microphone motion gyro sensitivity"));
        addGameControlRows(items, byId, "camera_enabled", "microphone_enabled",
                "motion_enabled", "gyro_sensitivity");
        for (PageModels.Item leftover : byId.values()) items.add(leftover);
    }

    private static void addGameControlRows(List<PageModels.Item> items,
            Map<String, PageModels.Item> byId, String... ids) {
        for (String id : ids) {
            PageModels.Item item = byId.remove(id);
            if (item != null) items.add(item);
        }
    }

    private void addAmiiboCompatibilityItems(File folder, List<PageModels.Item> items) {
        Amiibo3dsDb database = null;
        try {
            database = amiibo3dsDatabase();
            List<Amiibo3dsDb.Amiibo> compatible = database.fitting(folder.getName());
            if (compatible.isEmpty()) {
                items.add(new PageModels.Info("amiibo-database-empty",
                        "No Amiibo listed for this title",
                        "AmiiboAPI has no 3DS compatibility entries for this game. The game may still accept tags that are not listed.",
                        "amiibo compatibility unsupported unknown 3ds title"));
            } else {
                String gameName = database.gameName(folder.getName());
                String title = gameName == null ? "this game" : gameName;
                items.add(new PageModels.Info("amiibo-database-summary",
                        "AmiiboAPI compatibility",
                        compatible.size() + " Amiibo are listed for " + title + " in the 3DS database.",
                        "amiibo compatible database supported count 3ds"));
                items.add(new PageModels.Action("browse-compatible-amiibo",
                        "Browse compatible Amiibo",
                        "Search the " + compatible.size() + " Amiibo listed for this 3DS title.",
                        "amiibo compatibility supported list search name id", true));
            }
        } catch (IOException | RuntimeException error) {
            BuildTrace.mark(this, "Could not load the offline 3DS Amiibo catalog", error);
            items.add(new PageModels.Info("amiibo-database-unavailable",
                    "Compatibility list unavailable",
                    "Apricot could not read its bundled AmiiboAPI database.",
                    "amiibo compatibility offline database error"));
        }

        try {
            List<AmiiboGameData.Saved> saved = AmiiboGameData.list(folder);
            items.add(new PageModels.Subsection("used-amiibo-data",
                    "Used in this game", "Amiibo with saved game data",
                    "used amiibo game data"));
            if (saved.isEmpty()) {
                items.add(new PageModels.Info("no-used-amiibo-data",
                        "No saved Amiibo data",
                        "Amiibo application-area data saved by this game will appear here.",
                        "no used amiibo saved data"));
                return;
            }
            for (AmiiboGameData.Saved entry : saved) {
                Amiibo3dsDb.Amiibo amiibo = database == null
                        ? null : database.byId(entry.id);
                String name = amiibo == null ? "Amiibo " + entry.id : amiibo.name;
                String areaLabel = entry.areaCount == 1
                        ? "1 saved game area" : entry.areaCount + " saved game areas";
                items.add(new PageModels.Action(
                        RESET_AMIIBO_DATA_ACTION + entry.key(),
                        "Reset game data: " + name,
                        areaLabel + " - UID " + entry.uid
                                + ". Resets only this game's saved data for this Amiibo.",
                        "amiibo reset game data used " + name + " " + entry.id + " " + entry.uid,
                        true));
            }
        } catch (IOException | SecurityException error) {
            BuildTrace.mark(this, "Could not list this game's saved Amiibo data", error);
            items.add(new PageModels.Info("amiibo-data-unavailable",
                    "Saved Amiibo data unavailable",
                    "Apricot could not read the Amiibo data saved for this game.",
                    "amiibo saved game data read error"));
        }
    }

    private void resetAmiiboGameData(File folder, String key) {
        if (titleIsRunning(folder)) {
            Popups.warning(this, "Close this game before resetting its Amiibo game data",
                    "close-game-amiibo-reset");
            return;
        }

        final AmiiboGameData.Saved saved;
        try {
            saved = findSavedAmiibo(folder, key);
        } catch (IOException | SecurityException error) {
            BuildTrace.mark(this, "Could not read this game's saved Amiibo data", error);
            Popups.warning(this, "Could not read this game's saved Amiibo data.",
                    "amiibo-data-read");
            return;
        }
        if (saved == null) {
            Popups.info(this, "No saved game data was found for this Amiibo.", null);
            refreshAmiiboSettings(folder);
            return;
        }

        String name = "Amiibo " + saved.id;
        try {
            Amiibo3dsDb.Amiibo amiibo = amiibo3dsDatabase().byId(saved.id);
            if (amiibo != null) name = amiibo.name;
        } catch (IOException | RuntimeException error) {
            BuildTrace.mark(this, "Could not identify the Amiibo selected for reset", error);
        }
        String amiiboName = name;
        gameSettingsConfirmDialog = PocketUi.dialog(this)
                .setTitle("Reset Amiibo game data?")
                .setMessage("Delete " + saved.areaCount + " saved game area"
                        + (saved.areaCount == 1 ? "" : "s") + " for " + amiiboName
                        + " in this game pack? Other games and the Amiibo source are unchanged.")
                .setPositiveButton("Reset", (dialog, which) -> {
                    if (titleIsRunning(folder)) {
                        Popups.warning(this,
                                "Close this game before resetting its Amiibo game data",
                                "close-game-amiibo-reset");
                        return;
                    }
                    try {
                        AmiiboGameData.Saved current = findSavedAmiibo(folder, key);
                        if (current == null || AmiiboGameData.reset(folder, current) == 0) {
                            Popups.info(this, "No saved game data was found for this Amiibo.", null);
                        } else {
                            Popups.success(this, amiiboName + " game data reset",
                                    "amiibo-data-reset");
                        }
                        refreshAmiiboSettings(folder);
                    } catch (IOException | SecurityException error) {
                        BuildTrace.mark(this, "Could not reset saved Amiibo game data", error);
                        Popups.warning(this, "Could not reset this Amiibo's game data: "
                                + error.getMessage(), "amiibo-data-reset");
                    }
                })
                .setNegativeButton("Cancel", null)
                .create();
        gameSettingsConfirmDialog.setOnKeyListener((dialog, keyCode, event) ->
                handleSettingsControllerKey(gameSettingsConfirmDialog, keyCode, event));
        gameSettingsConfirmDialog.show();
    }

    private AmiiboGameData.Saved findSavedAmiibo(File folder, String key) throws IOException {
        for (AmiiboGameData.Saved saved : AmiiboGameData.list(folder)) {
            if (saved.key().equals(key)) return saved;
        }
        return null;
    }

    private void refreshAmiiboSettings(File folder) {
        gameSettingsFocusId = "";
        gameSettingsSectionName = "";
        gameSettingsNavFocused = false;
        activeGameSettingsArea = "";
        showGameSettingsPage(folder, GamePage.AREA_AMIIBO);
    }

    private Amiibo3dsDb amiibo3dsDatabase() throws IOException {
        if (amiibo3dsDatabase != null) return amiibo3dsDatabase;
        try (InputStream input = getResources().openRawResource(R.raw.amiibo_3ds_db);
             InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            amiibo3dsDatabase = Amiibo3dsDb.parse(reader);
        }
        return amiibo3dsDatabase;
    }

    private void showCompatibleAmiibo(File folder) {
        final Amiibo3dsDb database;
        final List<Amiibo3dsDb.Amiibo> compatible;
        try {
            database = amiibo3dsDatabase();
            compatible = database.fitting(folder.getName());
        } catch (IOException | RuntimeException error) {
            BuildTrace.mark(this, "Could not load the offline 3DS Amiibo catalog", error);
            Popups.warning(this, "Could not load the Amiibo compatibility list.",
                    "amiibo-database-read");
            return;
        }
        if (compatible.isEmpty()) {
            Popups.info(this, "AmiiboAPI lists no compatible Amiibo for this 3DS title.", null);
            return;
        }

        LinearLayout page = PocketUi.page(this);
        String gameName = database.gameName(folder.getName());
        TextView resultCount = PocketUi.small(this, compatible.size() + " Amiibo listed for "
                + (gameName == null ? name(folder) : gameName) + ".");
        page.addView(resultCount);
        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("Search by name or Amiibo ID");
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        PocketUi.halfScreenKeyboard(search);
        page.addView(search, PocketUi.gapTop(this, PocketUi.SPACE_2));

        ArrayAdapter<Amiibo3dsDb.Amiibo> adapter =
                new ArrayAdapter<Amiibo3dsDb.Amiibo>(this,
                        android.R.layout.simple_list_item_1, new ArrayList<>(compatible)) {
                    @Override public View getView(int position, View convertView, ViewGroup parent) {
                        TextView row = (TextView) super.getView(position, convertView, parent);
                        row.setTextColor(PocketUi.textColor(Launcher.this));
                        row.setPadding(PocketUi.dp(Launcher.this, 12),
                                PocketUi.dp(Launcher.this, 10),
                                PocketUi.dp(Launcher.this, 12),
                                PocketUi.dp(Launcher.this, 10));
                        return row;
                    }
                };
        ListView list = new ListView(this);
        list.setAdapter(adapter);
        int screenHeight = getResources().getConfiguration().screenHeightDp;
        int listHeight = Math.max(120, Math.min(420, screenHeight - 220));
        page.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(this, listHeight)));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count,
                    int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before,
                    int charCount) {
                adapter.getFilter().filter(value, matched -> resultCount.setText(
                        matched + " of " + compatible.size() + " Amiibo "
                                + (matched == 1 ? "match." : "matches.")));
            }
            @Override public void afterTextChanged(android.text.Editable value) {}
        });

        PocketUi.padDialog(page);
        AlertDialog dialog = PocketUi.dialog(this)
                .setTitle("Compatible Amiibo")
                .setView(page)
                .setPositiveButton("Done", null)
                .create();
        PocketUi.onShow(dialog, ignored -> {
            MenuFeel.open(page);
        });
        dialog.show();
    }

    private void showLegacyGameSettingsFallback(File folder, String areaId) {
        activeGamePageFolder = folder;
        activeGameAreaId = null;
        gameOverviewVisible = false;
        gameSettingsPageVisible = true;
        gameSavesPageVisible = false;
        activeGameSettingsArea = areaId;
        gameSettingsPage = null;
        gameSettingsRows.clear();
        LinearLayout content = PocketUi.page(this);
        content.addView(PocketUi.section(this, "Game settings"));
        content.addView(PocketUi.small(this,
                "Apricot Native could not load this game's settings model. Go back and try again after checking the game pack."),
                PocketUi.gapTop(this, PocketUi.SPACE_2));
        showGameAreaPage(folder, areaId, content);
    }

    private boolean gameSettingsAreaIncludes(String areaId, String sectionTitle) {
        if (GamePage.AREA_GRAPHICS.equals(areaId)) {
            return "Picture".equals(sectionTitle)
                    || "Speed".equals(sectionTitle)
                    || "Display".equals(sectionTitle)
                    || "Performance".equals(sectionTitle);
        }
        if (GamePage.AREA_PROFILE_OPTIONS.equals(areaId)) {
            return "Profile".equals(sectionTitle) || "Profile options".equals(sectionTitle);
        }
        if (GamePage.AREA_CONTROLS.equals(areaId)) return "Controls".equals(sectionTitle);
        if (GamePage.AREA_AMIIBO.equals(areaId)) return "NFC / Amiibo".equals(sectionTitle);
        if (GamePage.AREA_ADVANCED.equals(areaId)) return "Advanced".equals(sectionTitle);
        return false;
    }

    private String gameSettingsDisplaySection(String areaId, String sourceSection, String id) {
        return sourceSection;
    }

    /** Graphics already names the page, so Picture is not shown as its own heading. */
    private String gameSettingsSectionLabel(String areaId, String sectionName) {
        if (GamePage.AREA_GRAPHICS.equals(areaId) && "Picture".equals(sectionName)) {
            return "Graphics";
        }
        return sectionName == null ? "" : sectionName;
    }

    private String gameSettingsAreaTitle(String areaId) {
        if (GamePage.AREA_GRAPHICS.equals(areaId)) return "Graphics";
        if (GamePage.AREA_PROFILE_OPTIONS.equals(areaId)) return "Game options";
        if (GamePage.AREA_CONTROLS.equals(areaId)) return "Controls";
        if (GamePage.AREA_AMIIBO.equals(areaId)) return "NFC & Amiibo";
        if (GamePage.AREA_ADVANCED.equals(areaId)) return "Advanced";
        return "Game settings";
    }

    private void restoreGameSettingsFocus(View settings, String areaId) {
        if (settings == null) return;
        View focus = null;
        if (gameSettingsNavFocused) {
            focus = findFocusableText(settings, gameSettingsSectionName);
        } else if (gameSettingsFocusId.startsWith("reset-")) {
            focus = findFocusableText(settings, gameSettingsResetCategoryLabel(areaId));
        } else if (gameSettingsRows.containsKey(gameSettingsFocusId)) {
            GameSettingInfo row = gameSettingsRows.get(gameSettingsFocusId);
            focus = findFocusableDescription(settings, row.label + ":");
        }
        if (focus == null) focus = firstFocusable(settings);
        if (focus != null) focus.requestFocus();
    }

    private View findFocusableText(View view, String text) {
        if (view.getVisibility() == View.VISIBLE && view instanceof TextView && view.isFocusable()
                && text.contentEquals(((TextView) view).getText())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findFocusableText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private View findFocusableDescription(View view, String prefix) {
        CharSequence description = view.getContentDescription();
        if (view.getVisibility() == View.VISIBLE && view.isFocusable() && description != null
                && description.toString().startsWith(prefix)) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findFocusableDescription(group.getChildAt(i), prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    private View findFocusableDescriptionIncludingHidden(View view, String prefix) {
        CharSequence description = view.getContentDescription();
        if (view.isFocusable() && description != null && description.toString().startsWith(prefix)) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findFocusableDescriptionIncludingHidden(group.getChildAt(i), prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void confirmResetGameFolders(File folder) {
        if (folder == null || !folderChangesAllowed()) return;
        String id = folder.getName();
        PocketUi.dialog(this).setTitle("Reset folder overrides?")
                .setMessage("Existing save and shader data stay where they are and are not moved.")
                .setPositiveButton("Reset", (dialog, which) -> {
                    prefs().edit()
                            .remove(FolderLocations.saveKey(id))
                            .remove(FolderLocations.buildKey(id))
                            .apply();
                    showGameFilesPage(folder);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showStorageFolders() {
        File packsRoot = configuredGameRoot();
        File originalsRoot = FolderLocations.configuredRoot(prefs(), FolderLocations.ORIGINALS_ROOT);
        String[] rows = {
            "Game packs  ·  " + (packsRoot == null ? "Not chosen" : packsRoot.getPath()),
            "Original dumps  ·  " + (originalsRoot == null
                    ? (packsRoot == null ? "Not chosen (defaults to packs)" : "Same as packs")
                    : originalsRoot.getPath())
        };
        PocketUi.dialog(this).setTitle("Storage folders")
                .setMessage("Two folders: originals hold your loose dumps for building; packs hold settled title folders (game.3ds) for the library. Saves and shader data default inside each pack.")
                .setItems(rows, (dialog, which) -> requestFolderSelection(
                        which == 0 ? "game_root" : "originals_root", null))
                .setNeutralButton("Reset folders", (dialog, which) -> {
                    if (!folderChangesAllowed()) return;
                    PocketUi.dialog(this).setTitle("Reset storage folders?")
                            .setMessage("The library will stop using these folders until you choose them again. Existing files stay where they are and are not moved.")
                            .setPositiveButton("Reset", (confirm, action) -> {
                                prefs().edit()
                                        .remove(FolderLocations.PACKS_ROOT)
                                        .remove(FolderLocations.ORIGINALS_ROOT)
                                        .remove(FolderLocations.SAVE_ROOT)
                                        .remove(FolderLocations.BUILD_ROOT)
                                        .remove("storage_volume")
                                        .remove("build_folder")
                                        .apply();
                                refresh();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void offerLegacyMigration(File targetRoot) {
        List<File> sources = new ArrayList<>();
        for (File root : legacyAppGameRoots()) {
            sources.addAll(GameLibraryScan.findGameFolders(root, 1));
        }
        if (sources.isEmpty()) return;
        PocketUi.dialog(this).setTitle("Copy games from old app storage?")
                .setMessage(sources.size() + (sources.size() == 1 ? " game is" : " games are")
                        + " still under the old app-private storage. Copy "
                        + (sources.size() == 1 ? "it" : "them")
                        + " into " + targetRoot.getPath()
                        + "? Originals stay unchanged. You can also leave them and only use games already in the chosen folder.")
                .setPositiveButton("Copy", (dialog, which) -> migrateLegacyGames(targetRoot, sources))
                .setNegativeButton("Not now", null)
                .show();
    }

    private void migrateLegacyGames(File targetRoot, List<File> sources) {
        if (!folderChangesAllowed()) return;
        storageMoveActive = true;
        AlertDialog wait = PocketUi.dialog(this).setTitle("Copying games")
                .setMessage("Copying from the old app storage into your chosen folder. Originals stay unchanged.")
                .setCancelable(false).show();
        new Thread(() -> {
            int copied = 0;
            String error = null;
            try {
                for (File source : sources) {
                    File target = new File(targetRoot, source.getName());
                    if (StorageLane.samePath(source, target)) {
                        copied++;
                        continue;
                    }
                    if (target.exists()) {
                        File[] files = target.listFiles();
                        if (files != null && files.length == 0) {
                            StorageLane.copyIntoEmpty(source, target);
                            copied++;
                        } else if (GameLibraryScan.looksLikeGameFolder(target)) {
                            rememberLocation(target);
                            copied++;
                        }
                        continue;
                    }
                    StorageLane.copyVerified(source, target);
                    rememberLocation(target);
                    copied++;
                }
            } catch (IOException | SecurityException failure) {
                error = failure.getMessage();
            }
            String result = error;
            int done = copied;
            runOnUiThread(() -> {
                storageMoveActive = false;
                wait.dismiss();
                refresh();
                if (result != null) {
                    Popups.warning(this, "Migration stopped: " + result
                                    + ". Completed copies are safe duplicates; originals remain.", null);
                } else {
                    Popups.success(this, "Copied " + done + " game"
                                    + (done == 1 ? "" : "s") + " into the chosen folder.", null);
                }
            });
        }, "pn-legacy-migrate").start();
    }

    private void requestFolderSelection(String kind, File game) {
        if (!folderChangesAllowed()) {
            return;
        }
        if (!Environment.isExternalStorageManager()) {
            PocketUi.dialog(this).setTitle("Allow file access")
                    .setMessage("Apricot Native needs All files access to use selected folders as filesystem paths for the game, saves, and build data.")
                    .setPositiveButton("Open settings", (dialog, which) -> {
                        Intent settings = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:" + getPackageName()));
                        try {
                            startActivity(settings);
                        } catch (android.content.ActivityNotFoundException error) {
                            Popups.warning(this, "Could not open file access settings: " + error.getMessage(), null);
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }
        pendingFolderKind = kind;
        pendingFolderGame = game;
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(pick, PICK_STORAGE_FOLDER);
        } catch (android.content.ActivityNotFoundException error) {
            pendingFolderKind = null;
            pendingFolderGame = null;
            Popups.warning(this, "Could not open the folder picker: " + error.getMessage(), null);
        }
    }

    private boolean folderChangesAllowed() {
        if (gameIsRunning() || storageMoveActive || saveFlowActive || building || busyBuilding()
                || TextureQueue.shared().busy()) {
            Popups.warning(this, "Close the running game and finish other storage work before changing folders.", null);
            return false;
        }
        return true;
    }

    private void selectedStorageFolder(Uri uri) {
        String kind = pendingFolderKind;
        File game = pendingFolderGame;
        pendingFolderKind = null;
        pendingFolderGame = null;
        if (kind == null) return;
        final File selected;
        try {
            selected = FolderSelection.fromTree(this, uri);
            if (!selected.canRead() || !selected.canWrite()) {
                throw new IOException("the selected folder is not readable and writable");
            }
        } catch (IOException | RuntimeException error) {
            Popups.warning(this, "Could not use that folder: " + error.getMessage(), null);
            return;
        }
        try {
            getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException error) {
            Popups.warning(this, "The folder permission could not be kept: " + error.getMessage(), null);
            return;
        }
        if ("move_parent".equals(kind) && game != null) {
            moveGame(game, selected);
            return;
        }
        if (kind.endsWith("_root")) {
            String key = folderPreferenceKey(kind);
            String note;
            if ("game_root".equals(kind)) {
                note = "Built and imported game packs (title folders with game.3ds) will live here and appear in the library.";
                if (hasLegacyGames()) {
                    note += "\n\nGames are still under the old app storage. After confirming, you can copy them here.";
                }
            } else if ("originals_root".equals(kind)) {
                note = "Loose original dumps (.3ds, .cia, …) here feed the build queue. Built packs still go to the packs folder.";
            } else {
                note = "Existing per-game data is copied into empty folders where possible; its original files are kept. Per-game folder choices take precedence.";
            }
            PocketUi.dialog(this).setTitle("Use this folder?")
                    .setMessage(selected.getPath() + "\n\n" + note)
                    .setPositiveButton("Use folder", (dialog, which) -> {
                        applyGlobalFolder(kind, key, selected);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        } else if (game != null) {
            applyGameFolder(kind, game, selected);
        }
    }

    private static String folderPreferenceKey(String kind) {
        if ("game_root".equals(kind)) return FolderLocations.PACKS_ROOT;
        if ("originals_root".equals(kind)) return FolderLocations.ORIGINALS_ROOT;
        if ("save_root".equals(kind)) return FolderLocations.SAVE_ROOT;
        return FolderLocations.BUILD_ROOT;
    }

    private void applyGlobalFolder(String kind, String preference, File selected) {
        if ("game_root".equals(kind)) {
            prefs().edit().putString(preference, selected.getPath())
                    .remove("storage_volume")
                    .remove("build_folder")
                    .apply();
            refresh();
            refreshDeviceSettingsIfVisible();
            if (hasLegacyGames()) {
                offerLegacyMigration(selected);
            } else {
                Popups.info(this, "Packs folder " + selected.getPath() + " · "
                                + games.size() + " in library", "folder-picked");
            }
            return;
        }
        if ("originals_root".equals(kind)) {
            prefs().edit().putString(preference, selected.getPath()).apply();
            refresh();
            refreshDeviceSettingsIfVisible();
            Popups.info(this, "Originals folder " + selected.getPath(), "folder-picked");
            return;
        }
        storageMoveActive = true;
        AlertDialog wait = PocketUi.dialog(this).setTitle("Preparing storage folder")
                .setMessage("Copying existing save data or shader lists where needed. Original files are kept.")
                .setCancelable(false).show();
        new Thread(() -> {
            String error = null;
            try {
                for (File game : new ArrayList<>(games)) {
                    if ("save_root".equals(kind)) {
                        if (prefs().contains(FolderLocations.saveKey(game.getName()))) continue;
                        File source = saveDirectory(game);
                        File target = new File(selected, game.getName());
                        if (StorageLane.samePath(source, target) || !source.isDirectory()) continue;
                        if (target.exists()) {
                            File[] files = target.listFiles();
                            if (files == null) throw new IOException("could not read " + target);
                            if (files.length == 0) StorageLane.copyIntoEmpty(source, target);
                        } else {
                            StorageLane.copyVerified(source, target);
                        }
                    } else {
                        if (prefs().contains(FolderLocations.buildKey(game.getName()))) continue;
                        File old = shaderDataDirectory(game);
                        File source = old == null ? new File(new File(game, "data"), "shaders.txt")
                                : new File(old, "shaders.txt");
                        if (!source.isFile()) continue;
                        File targetFolder = new File(selected, game.getName());
                        if (!targetFolder.isDirectory() && !targetFolder.mkdirs()) {
                            throw new IOException("could not create " + targetFolder);
                        }
                        File target = new File(targetFolder, "shaders.txt");
                        if (!target.exists()) java.nio.file.Files.copy(source.toPath(), target.toPath());
                    }
                }
            } catch (IOException | SecurityException failure) {
                error = failure.getMessage();
            }
            String result = error;
            runOnUiThread(() -> {
                storageMoveActive = false;
                wait.dismiss();
                if (result != null) {
                    Popups.info(this, "The default folder was not changed: " + result
                                    + ". Any completed copies are safe duplicates; originals remain unchanged.", null);
                    return;
                }
                prefs().edit().putString(preference, selected.getPath()).apply();
                refresh();
                Popups.success(this, "Default folder selected. Original files were kept.", null);
            });
        }, "pn-folder-migrate").start();
    }

    private void refreshDeviceSettingsIfVisible() {
        if (deviceSettingsPage != null && devicePage.getVisibility() == View.VISIBLE) {
            showDevice(true);
        }
    }

    private void applyGameFolder(String kind, File game, File selected) {
        String id = game.getName();
        if ("game".equals(kind)) {
            try {
                if (!selected.isDirectory() || !new File(selected, "game.3ds").isFile()
                        || !id.equals(titleId(new File(selected, "game.3ds")))) {
                    throw new IOException("choose the folder containing this game's game.3ds file");
                }
                String path = selected.getCanonicalPath();
                prefs().edit().putString(locationKey(id), path).apply();
                refresh();
                Popups.success(this, "Game folder selected. The previous folder was left unchanged.", null);
            } catch (IOException error) {
                Popups.warning(this, "Could not use that game folder: " + error.getMessage(), null);
            }
            return;
        }
        if ("save".equals(kind)) {
            applySaveFolder(game, selected);
            return;
        }
        applyBuildFolder(game, selected);
    }

    private void applySaveFolder(File game, File selected) {
        final File old;
        try {
            old = saveDirectory(game);
            if (StorageLane.samePath(old, selected)) return;
        } catch (IOException error) {
            Popups.warning(this, "Could not locate the current save: " + error.getMessage(), null);
            return;
        }
        File[] entries = selected.listFiles();
        if (entries == null) {
            Popups.warning(this, "Could not read the selected save folder", null);
            return;
        }
        if (entries.length == 0 && old.isDirectory()) {
            PocketUi.dialog(this).setTitle("Copy this game's save?")
                    .setMessage("The selected folder is empty. Copy the current save from " + old.getPath()
                            + " into it? The original save stays unchanged.")
                    .setPositiveButton("Copy and use", (dialog, which) ->
                            copyFolderThenSelect(old, selected, FolderLocations.saveKey(game.getName())))
                    .setNeutralButton("Use empty", (dialog, which) ->
                            setGameFolder(FolderLocations.saveKey(game.getName()), selected))
                    .setNegativeButton("Cancel", null)
                    .show();
        } else {
            setGameFolder(FolderLocations.saveKey(game.getName()), selected);
        }
    }

    private void applyBuildFolder(File game, File selected) {
        File old = shaderDataDirectory(game);
        try {
            if (old != null && StorageLane.samePath(old, selected)) return;
            File manifest = new File(old == null ? new File(game, "data") : old, "shaders.txt");
            File target = new File(selected, "shaders.txt");
            if (manifest.isFile() && !target.exists()) {
                java.nio.file.Files.copy(manifest.toPath(), target.toPath());
            }
        } catch (IOException error) {
            Popups.warning(this, "Could not preserve the shader list: " + error.getMessage(), null);
            return;
        }
        setGameFolder(FolderLocations.buildKey(game.getName()), selected);
    }

    private void copyFolderThenSelect(File source, File target, String preference) {
        storageMoveActive = true;
        AlertDialog wait = PocketUi.dialog(this).setTitle("Copying save")
                .setMessage("The current save is being copied. The original will stay unchanged.")
                .setCancelable(false).show();
        new Thread(() -> {
            String error = null;
            try {
                StorageLane.copyIntoEmpty(source, target);
            } catch (IOException | SecurityException failure) {
                error = failure.getMessage();
            }
            String result = error;
            runOnUiThread(() -> {
                storageMoveActive = false;
                wait.dismiss();
                if (result != null) {
                    Popups.info(this, "The save folder was not changed: " + result, null);
                    return;
                }
                setGameFolder(preference, target);
            });
        }, "pn-folder-copy").start();
    }

    private void setGameFolder(String preference, File selected) {
        try {
            prefs().edit().putString(preference, selected.getCanonicalPath()).apply();
            refresh();
            Popups.success(this, "Folder selected. The previous folder was left unchanged.", null);
            if (gameSavesPageVisible && activeGamePageFolder != null
                    && preference.equals(FolderLocations.saveKey(activeGamePageFolder.getName()))) {
                showGameSavesPage(activeGamePageFolder);
            } else if (gameSettingsPageVisible && activeGamePageFolder != null
                    && GamePage.AREA_FILES.equals(activeGameSettingsArea)) {
                showGameFilesPage(activeGamePageFolder);
            }
        } catch (IOException error) {
            Popups.warning(this, "Could not remember that folder: " + error.getMessage(), null);
        }
    }

    private void showGameSettings(File folder) {
        String areaId = gameSettingsPageVisible && folder != null
                && folder.equals(activeGamePageFolder)
                ? activeGameSettingsArea : GamePage.AREA_PROFILE_OPTIONS;
        showGameSettingsPage(folder, areaId);
    }

    /** Legacy controller-aware editor retained as a fallback for older native settings data. */
    private void showGameSettingsLegacy(File folder) {
        if (titleIsRunning(folder)) {
            Popups.warning(this, "Close this game before changing its settings", "close-game-settings");
            return;
        }
        String encoded = GameSettingsBridge.snapshot(
                folder.getAbsolutePath(), getFilesDir().getAbsolutePath());
        if (encoded == null) {
            Popups.warning(this, "Could not read this game's settings", null);
            return;
        }
        try {
            if (gameSettingsFocusFolder == null
                    || !gameSettingsFocusFolder.getAbsolutePath().equals(folder.getAbsolutePath())) {
                gameSettingsFocusFolder = folder;
                gameSettingsFocusId = "";
                gameSettingsNavFocused = false;
            }
            JSONObject snapshot = new JSONObject(encoded);
            JSONArray rows = snapshot.getJSONArray("rows");
            LinearLayout content = settingsColumn();
            Map<String, LinearLayout> sections = new LinkedHashMap<>();
            Map<String, View> settingViews = new LinkedHashMap<>();
            List<String> sectionNames = new ArrayList<>();
            gameSettingsRows.clear();
            gameSettingsFirstRow.clear();
            String focusSection = null;
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String section = row.getString("section");
                if (!sections.containsKey(section)) {
                    LinearLayout group = settingsGroup(section);
                    sections.put(section, group);
                    sectionNames.add(section);
                    content.addView(group);
                }
                String id = row.getString("id");
                if (id.equals(gameSettingsFocusId)) {
                    focusSection = section;
                }
                String label = row.getString("label");
                String value = row.getString("value");
                boolean followsDefault = row.getBoolean("followsDefault");
                List<String> choices = new ArrayList<>();
                List<PageModels.Choice> modelChoices = new ArrayList<>();
                JSONArray rowChoices = row.optJSONArray("choices");
                if (rowChoices != null) {
                    for (int choice = 0; choice < rowChoices.length(); choice++) {
                        JSONObject option = rowChoices.getJSONObject(choice);
                        String optionLabel = option.getString("label");
                        choices.add(optionLabel);
                        modelChoices.add(new PageModels.Choice(
                                optionLabel, option.getString("value")));
                    }
                }
                String valueLabel = PageModels.settingValueLabel(
                        value, modelChoices, followsDefault);
                String help = row.optString("help", "").trim();
                String description = !help.isEmpty()
                        ? help
                        : ("Default follows the global setting, this game's profile, or built-in defaults."
                                + (choices.isEmpty() ? ""
                                        : " Choices: " + String.join(" · ", choices) + "."));
                gameSettingsRows.put(id, new GameSettingInfo(
                        "", section, label, description, value, followsDefault, choices,
                        valueLabel));
                gameSettingsFirstRow.putIfAbsent(section, id);
                String shownValue = valueLabel;
                LinearLayout setting = new LinearLayout(this);
                setting.setOrientation(LinearLayout.VERTICAL);
                setting.setGravity(Gravity.CENTER_VERTICAL);
                setting.setPadding(dp(PocketUi.SPACE_4), dp(PocketUi.SPACE_3),
                        dp(PocketUi.SPACE_4), dp(PocketUi.SPACE_3));
                setting.setBackground(PocketUi.ripple(this, PocketUi.round(this,
                        PocketUi.background(this), PocketUi.RADIUS_LIST,
                        PocketUi.outlineColor(this), 1)));
                TextView title = text(label, (int) PocketUi.TEXT_BODY, PocketUi.textColor(this));
                title.setTypeface(null, android.graphics.Typeface.BOLD);
                TextView current = text(shownValue, (int) PocketUi.TEXT_SMALL, followsDefault
                        ? PocketUi.mutedColor(this) : PocketUi.accentColor(this));
                setting.addView(title);
                setting.addView(current);
                setting.setContentDescription(label + ": " + shownValue);
                setting.setFocusable(true);
                setting.setMinimumHeight(dp(56));
                setting.setOnFocusChangeListener((view, focused) -> {
                    if (focused) {
                        gameSettingsNavFocused = false;
                        gameSettingsFocusId = id;
                        gameSettingsSectionName = section;
                        updateLauncherSecondDisplay();
                    }
                });
                setting.setOnClickListener(v -> {
                    gameSettingsFocusId = id;
                    gameSettingsSectionName = section;
                    updateLauncherSecondDisplay();
                    chooseGameSetting(folder, id, label, row);
                });
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                params.setMargins(0, dp(PocketUi.SPACE_1), 0, dp(PocketUi.SPACE_1));
                sections.get(section).addView(setting, params);
                settingViews.put(id, setting);
            }
            if (focusSection == null && !sectionNames.isEmpty()) {
                focusSection = sectionNames.get(0);
            }
            if (focusSection != null) {
                gameSettingsSectionName = focusSection;
            }
            if (focusSection != null && !gameSettingsNavFocused) {
                gameSettingsSection = Math.max(0, sectionNames.indexOf(focusSection));
            }
            if (!sectionNames.isEmpty()) {
                gameSettingsSection = Math.max(0,
                        Math.min(gameSettingsSection, sectionNames.size() - 1));
                gameSettingsSectionName = sectionNames.get(gameSettingsSection);
            }
            for (int i = 0; i < sectionNames.size(); i++) {
                sections.get(sectionNames.get(i)).setVisibility(
                        i == gameSettingsSection ? View.VISIBLE : View.GONE);
            }
            TextView note = text("Changes apply to this game only. Launcher settings stay global.",
                    (int) PocketUi.TEXT_SMALL, PocketUi.mutedColor(this));
            note.setPadding(0, 0, 0, dp(PocketUi.SPACE_3));
            note.setLineSpacing(dp(PocketUi.SPACE_1 / 2), 1f);
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(true);
            scroll.addView(content);
            LinearLayout page = settingsColumn();
            PocketUi.padPage(page);
            page.addView(note);
            boolean wide = getResources().getConfiguration().screenWidthDp >= 600;
            List<Button> navigation = new ArrayList<>();
            if (wide) {
                LinearLayout body = new LinearLayout(this);
                body.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout rail = new LinearLayout(this);
                rail.setOrientation(LinearLayout.VERTICAL);
                rail.setPadding(0, 0, dp(PocketUi.SPACE_3), 0);
                for (int i = 0; i < sectionNames.size(); i++) {
                    final int index = i;
                    Button item = settingsNavButton(sectionNames.get(i), i == gameSettingsSection, v -> {
                        selectGameSettingsSection(index, sectionNames, sections, scroll,
                                navigation, true);
                    });
                    item.setOnFocusChangeListener((view, focused) -> {
                        if (focused) {
                            gameSettingsNavFocused = true;
                            selectGameSettingsSection(index, sectionNames, sections, scroll,
                                    navigation, false);
                        }
                    });
                    navigation.add(item);
                    rail.addView(item, settingsButtonParams());
                }
                ScrollView railScroll = new ScrollView(this);
                railScroll.setFillViewport(true);
                railScroll.setVerticalScrollBarEnabled(true);
                railScroll.addView(rail, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                body.addView(railScroll, new LinearLayout.LayoutParams(dp(176),
                        ViewGroup.LayoutParams.MATCH_PARENT));
                body.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
                page.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
            } else {
                Spinner selector = spinner(sectionNames.toArray(new String[0]));
                selector.setOnFocusChangeListener((view, focused) -> {
                    if (focused) {
                        gameSettingsNavFocused = true;
                        if (!sectionNames.isEmpty()) {
                            gameSettingsSectionName = sectionNames.get(Math.max(0,
                                    Math.min(gameSettingsSection, sectionNames.size() - 1)));
                        }
                        updateLauncherSecondDisplay();
                    }
                });
                if (!sectionNames.isEmpty()) {
                    selector.setSelection(Math.max(0, Math.min(gameSettingsSection, sectionNames.size() - 1)));
                }
                page.addView(selector, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(PocketUi.CONTROL_MIN)));
                selector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                        selectGameSettingsSection(position, sectionNames, sections, scroll,
                                navigation, true);
                    }

                    @Override
                    public void onNothingSelected(android.widget.AdapterView<?> parent) {}
                });
                page.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
            }
            if (gameSettingsDialog != null && gameSettingsDialog.isShowing()) {
                gameSettingsDialog.dismiss();
            }
            gameSettingsDialog = PocketUi.dialog(this)
                    .setTitle(name(folder) + " settings")
                    .setView(page)
                    .setPositiveButton("Done", null)
                    .create();
            gameSettingsDialog.setOnKeyListener((dialog, keyCode, event) ->
                    handleSettingsControllerKey(gameSettingsDialog, keyCode, event));
            AlertDialog settingsDialog = gameSettingsDialog;
            settingsDialog.setOnDismissListener(dialog -> {
                if (gameSettingsDialog == settingsDialog) {
                    gameSettingsDialog = null;
                    updateLauncherSecondDisplay();
                }
            });
            gameSettingsDialog.show();
            if (gameSettingsNavFocused) {
                View navFocus = wide && !navigation.isEmpty()
                        ? navigation.get(Math.max(0, Math.min(gameSettingsSection, navigation.size() - 1)))
                        : page.getChildAt(1);
                if (navFocus != null) {
                    gameSettingsDialog.getWindow().getDecorView().post(navFocus::requestFocus);
                }
            } else if (gameSettingsFocusId.startsWith("reset-")) {
                View resetFocus = firstFocusable(content);
                if (resetFocus != null) {
                    gameSettingsDialog.getWindow().getDecorView().post(resetFocus::requestFocus);
                }
            } else {
                View restore = settingViews.get(gameSettingsFocusId);
                if (restore == null && !settingViews.isEmpty()) {
                    restore = settingViews.values().iterator().next();
                    gameSettingsFocusId = rows.getJSONObject(0).getString("id");
                }
                if (restore != null) {
                    View focusView = restore;
                    gameSettingsDialog.getWindow().getDecorView().post(focusView::requestFocus);
                }
            }
            if (gameSettingsDialog.getWindow() != null) {
                int width = Math.min(dp(820), getResources().getDisplayMetrics().widthPixels
                        - dp(PocketUi.SPACE_8));
                int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.84f);
                gameSettingsDialog.getWindow().setLayout(width, height);
            }
            updateLauncherSecondDisplay();
        } catch (Exception error) {
            Popups.warning(this, "Could not read this game's settings", null);
        }
    }

    private LinearLayout settingsColumn() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private LinearLayout.LayoutParams settingsButtonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(PocketUi.SPACE_1), 0, dp(PocketUi.SPACE_1));
        return params;
    }

    private Button settingsNavButton(String label, boolean selected, View.OnClickListener action) {
        Button button = button(label, action);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        button.setPadding(dp(PocketUi.SPACE_3), 0, dp(PocketUi.SPACE_2), 0);
        button.setMinHeight(dp(PocketUi.CONTROL_MIN));
        styleSelected(button, selected);
        return button;
    }

    private void selectGameSettingsSection(int index, List<String> names,
            Map<String, LinearLayout> sections, ScrollView scroll,
            List<Button> navigation, boolean focus) {
        if (index < 0 || index >= names.size()) {
            return;
        }
        gameSettingsSection = index;
        gameSettingsSectionName = names.get(index);
        for (String section : names) {
            sections.get(section).setVisibility(
                    section.equals(gameSettingsSectionName) ? View.VISIBLE : View.GONE);
        }
        selectNavigation(navigation, index);
        String firstRow = gameSettingsFirstRow.get(gameSettingsSectionName);
        if (firstRow != null) {
            gameSettingsFocusId = firstRow;
        }
        scrollSettingsTo(sections.get(names.get(index)), scroll, focus);
        updateLauncherSecondDisplay();
    }

    private void selectNavigation(List<Button> navigation, int selected) {
        for (int i = 0; i < navigation.size(); i++) {
            styleSelected(navigation.get(i), i == selected);
        }
    }

    private void scrollSettingsTo(View section, ScrollView scroll, boolean focus) {
        if (section == null) {
            return;
        }
        scroll.post(() -> {
            scroll.smoothScrollTo(0, section.getTop());
            if (focus) {
                View target = firstFocusable(section);
                if (target != null) {
                    target.requestFocus();
                }
            }
        });
    }

    private View firstFocusable(View view) {
        if (view.getVisibility() != View.VISIBLE || !view.isEnabled()) {
            return null;
        }

        if (view.isFocusable()) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = firstFocusable(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private void chooseGameSetting(File folder, String id, String label, JSONObject row) {
        if (titleIsRunning(folder)) {
            Popups.warning(this, "Close this game before changing its settings", "close-game-settings");
            return;
        }
        try {
            JSONArray choices = row.getJSONArray("choices");
            String[] labels = new String[choices.length()];
            String[] values = new String[choices.length()];
            String current = row.optString("value", "");
            boolean follows = row.optBoolean("followsDefault", false);
            for (int i = 0; i < choices.length(); i++) {
                JSONObject choice = choices.getJSONObject(i);
                labels[i] = choice.getString("label");
                values[i] = choice.getString("value");
            }
            int selected = selectedGameSettingChoice(values, current, follows);
            // Prefer the live value from the open page when rows were updated in place.
            if (gameSettingsPage != null) {
                for (PageModels.Section section : gameSettingsPage.sections()) {
                    PageModels.Item item = gameSettingsPage.item(section.id, id);
                    if (item instanceof PageModels.Setting) {
                        PageModels.Setting setting = (PageModels.Setting) item;
                        selected = selectedGameSettingChoice(
                                values, setting.value, setting.followsDefault);
                        current = setting.value;
                        follows = setting.followsDefault;
                        break;
                    }
                }
            }
            if (ResolutionScale.isResolutionId(id) || DownscaleScale.isDownscaleId(id)) {
                final String sliderValue = current;
                final boolean sliderFollows = follows;
                ResolutionSlider.Pick gamePick = value -> {
                            if (titleIsRunning(folder)) {
                                Popups.warning(this, "Close this game before changing its settings",
                                        "close-game-settings");
                                return;
                            }
                            if (!GameSettingsBridge.set(folder.getAbsolutePath(),
                                    getFilesDir().getAbsolutePath(), id, value)) {
                                Popups.warning(this, "Could not save this game's setting",
                                        "save-game-setting");
                                return;
                            }
                            gameSettingsFocusId = id;
                            refreshGameSettingsRowsInPlace(folder);
                            updateLauncherSecondDisplay();
                        };
                gameSettingsChoiceDialog = DownscaleScale.isDownscaleId(id)
                        ? DownscaleSlider.show(this, label, sliderValue, sliderFollows, true,
                                gamePick::onPicked)
                        : ResolutionSlider.show(this, label, sliderValue, sliderFollows, true,
                                gamePick);
                gameSettingsChoiceDialog.setOnKeyListener((dialog, keyCode, event) ->
                        handleSettingsControllerKey(gameSettingsChoiceDialog, keyCode, event));
                gameSettingsChoiceDialog.setOnDismissListener(dialog -> {
                    if (gameSettingsChoiceDialog == dialog) gameSettingsChoiceDialog = null;
                });
                return;
            }
            gameSettingsChoiceDialog = PocketUi.dialog(this)
                    .setTitle(label)
                    .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                        if (titleIsRunning(folder)) {
                            Popups.warning(this, "Close this game before changing its settings", "close-game-settings");
                            return;
                        }
                        if (!GameSettingsBridge.set(folder.getAbsolutePath(),
                                getFilesDir().getAbsolutePath(), id, values[which])) {
                            Popups.warning(this, "Could not save this game's setting", "save-game-setting");
                            return;
                        }
                        gameSettingsFocusId = id;
                        refreshGameSettingsRowsInPlace(folder);
                        dialog.dismiss();
                        updateLauncherSecondDisplay();
                    })
                    .setNegativeButton("Cancel", null)
                    .create();
            gameSettingsChoiceDialog.setOnKeyListener((dialog, keyCode, event) ->
                    handleSettingsControllerKey(gameSettingsChoiceDialog, keyCode, event));
            gameSettingsChoiceDialog.setOnDismissListener(dialog -> {
                if (gameSettingsChoiceDialog == dialog) gameSettingsChoiceDialog = null;
            });
            gameSettingsChoiceDialog.show();
        } catch (Exception error) {
            Popups.warning(this, "Could not open this setting", null);
        }
    }

    private static int selectedGameSettingChoice(
            String[] values, String current, boolean followsDefault) {
        if (followsDefault) {
            for (int i = 0; i < values.length; i++) {
                if ("default".equals(values[i])) return i;
            }
        }
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) return i;
        }
        return -1;
    }

    /**
     * Re-read the game settings snapshot and patch visible rows in place so a
     * value change does not rebuild the page (keeps scroll and focus).
     */
    private void refreshGameSettingsRowsInPlace(File folder) {
        if (gameSettingsPage == null || folder == null) return;
        gameAreaSummaryId = "";
        gameAreaSummaryCache = Collections.emptyMap();
        String encoded = GameSettingsBridge.snapshot(
                folder.getAbsolutePath(), getFilesDir().getAbsolutePath());
        if (encoded == null) return;
        try {
            JSONObject snapshot = new JSONObject(encoded);
            JSONArray rows = snapshot.getJSONArray("rows");
            Map<String, String> sectionIdByTitle = new LinkedHashMap<>();
            for (PageModels.Section section : gameSettingsPage.sections()) {
                sectionIdByTitle.put(section.title, section.id);
            }
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String id = row.getString("id");
                String sectionTitle = gameSettingsDisplaySection(activeGameSettingsArea,
                        row.getString("section"), id);
                String sectionId = sectionIdByTitle.get(sectionTitle);
                if (sectionId == null) continue;
                String value = row.getString("value");
                boolean followsDefault = row.optBoolean("followsDefault", false);
                List<PageModels.Choice> choices = new ArrayList<>();
                List<String> choiceLabels = new ArrayList<>();
                JSONArray encodedChoices = row.optJSONArray("choices");
                if (encodedChoices != null) {
                    for (int choiceIndex = 0; choiceIndex < encodedChoices.length(); choiceIndex++) {
                        JSONObject choice = encodedChoices.getJSONObject(choiceIndex);
                        String choiceLabel = choice.getString("label");
                        choiceLabels.add(choiceLabel);
                        choices.add(new PageModels.Choice(
                                choiceLabel, choice.getString("value")));
                    }
                }
                if (gameSettingsRows.containsKey(id)) {
                    gameSettingsPage.applySettingValue(sectionId, id, value, followsDefault);
                }
                GameSettingInfo info = gameSettingsRows.get(id);
                if (info != null) {
                    gameSettingsRows.put(id, new GameSettingInfo(info.sectionId, info.section,
                            info.label,
                            info.description, value, followsDefault, choiceLabels,
                            PageModels.settingValueLabel(value, choices, followsDefault)));
                }
            }
            if (GamePage.AREA_CONTROLS.equals(activeGameSettingsArea)) {
                String sectionId = sectionIdByTitle.get("Controls");
                if (sectionId != null) {
                    gameSettingsPage.applyActionState(sectionId, "game-button-mapping",
                            true, ButtonMapUi.label(folder.getAbsolutePath(),
                                    getFilesDir().getAbsolutePath()));
                }
            }
            if (GamePage.AREA_GRAPHICS.equals(activeGameSettingsArea)) {
                String sectionId = sectionIdByTitle.get("Picture");
                JSONObject driverRow = null;
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject row = rows.getJSONObject(i);
                    if ("gpu_driver".equals(row.optString("id"))) {
                        driverRow = row;
                        break;
                    }
                }
                if (sectionId != null) {
                    gameSettingsPage.applyActionState(sectionId, "open-gpu-drivers",
                            true, gameGpuDriverSummary(driverRow));
                }
            }
            gameSettingsPage.setResetCategoryEnabled(
                    gameSettingsCategoryHasOverrides(snapshot, activeGameSettingsArea));
        } catch (org.json.JSONException ignored) {
        }
    }

    private void confirmResetCategory(File folder, String areaId) {
        if (titleIsRunning(folder)) {
            Popups.warning(this, "Close this game before resetting its settings", null);
            return;
        }
        String areaTitle = gameSettingsAreaTitle(areaId);
        gameSettingsConfirmDialog = PocketUi.dialog(this)
                .setTitle("Reset " + areaTitle + " settings only?")
                .setMessage("This clears this game's " + areaTitle
                        + " overrides so they follow the global setting, this game's profile, "
                        + "or built-in defaults. Other categories and global settings are unchanged.")
                .setPositiveButton("Reset " + areaTitle, (dialog, which) -> {
                    if (titleIsRunning(folder)) {
                        Popups.warning(this, "Close this game before resetting its settings", null);
                    } else if (!GameSettingsBridge.resetCategory(
                            folder.getAbsolutePath(), gameSettingsResetCategory(areaId))) {
                        Popups.warning(this, "Could not reset " + areaTitle.toLowerCase(Locale.ROOT)
                                + " settings", "reset-game-category-fail");
                    } else {
                        Popups.success(this, areaTitle + " settings reset", "reset-game-category-ok");
                        refreshGameSettingsRowsInPlace(folder);
                        updateLauncherSecondDisplay();
                    }
                })
                .setNegativeButton("Cancel", null)
                .create();
        gameSettingsConfirmDialog.setOnKeyListener((dialog, keyCode, event) ->
                handleSettingsControllerKey(gameSettingsConfirmDialog, keyCode, event));
        gameSettingsConfirmDialog.show();
    }

    private String gameSettingsResetCategory(String areaId) {
        if (GamePage.AREA_GRAPHICS.equals(areaId)) return "graphics";
        if (GamePage.AREA_PROFILE_OPTIONS.equals(areaId)) return "options";
        if (GamePage.AREA_CONTROLS.equals(areaId)) return "controls";
        if (GamePage.AREA_AMIIBO.equals(areaId)) return "amiibo";
        if (GamePage.AREA_ADVANCED.equals(areaId)) return "advanced";
        return "";
    }

    private String gameSettingsResetCategoryLabel(String areaId) {
        return "Reset " + gameSettingsAreaTitle(areaId) + " only";
    }

    private boolean gameSettingsCategoryHasOverrides(JSONObject snapshot, String areaId)
            throws org.json.JSONException {
        if (GamePage.AREA_ADVANCED.equals(areaId)) {
            return snapshot.optBoolean("advancedOverride", false);
        }
        JSONArray rows = snapshot.getJSONArray("rows");
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String id = row.getString("id");
            boolean categorySetting = GamePage.AREA_GRAPHICS.equals(areaId)
                    ? (("Picture".equals(row.optString("section", ""))
                            || "Speed".equals(row.optString("section", "")))
                            && !id.startsWith("global:"))
                    : GamePage.AREA_PROFILE_OPTIONS.equals(areaId)
                            ? ("language".equals(id) || "region".equals(id)
                                    || id.startsWith("option:"))
                    : GamePage.AREA_CONTROLS.equals(areaId)
                            ? "Controls".equals(row.optString("section", ""))
                                    && !id.startsWith("global:")
                            : GamePage.AREA_AMIIBO.equals(areaId)
                                    && "amiibo_enabled".equals(id);
            if (categorySetting && !row.optBoolean("followsDefault", true)) return true;
        }
        return false;
    }

    private boolean titleIsRunning(File folder) {
        return GameRunMarker.matches(getFilesDir(), folder, gameProcess() != 0);
    }

    private boolean handleSettingsControllerKey(AlertDialog dialog, int keyCode, KeyEvent event) {
        // Match PocketUi.bindControllerBack / Peanuts PadFocus: consume B on both
        // down and up, cancel only on up. Cancelling on down let the matching up
        // reach the Activity and pop Settings / game details behind the dialog.
        if (PocketUi.isBack(keyCode)) {
            PocketUi.markBackConsumed(event);
            if (event.getAction() == KeyEvent.ACTION_UP && event.getRepeatCount() == 0) {
                dialog.cancel();
            }
            return true;
        }
        if (event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() != 0) {
            return false;
        }
        if (keyCode != KeyEvent.KEYCODE_BUTTON_A) {
            return false;
        }
        View focused = dialog.getWindow() == null ? null : dialog.getWindow().getDecorView().findFocus();
        if (focused != null && focused.isEnabled() && focused.isClickable()) {
            return focused.performClick();
        }
        ListView choices = dialog.getListView();
        if (choices != null) {
            int position = choices.getSelectedItemPosition();
            if (position >= 0 && position < choices.getCount()) {
                return choices.performItemClick(choices.getSelectedView(), position,
                        choices.getAdapter().getItemId(position));
            }
        }
        return false;
    }

    private void chooseMoveTarget(File folder) {
        if (!isCanonicalLocation(folder)) {
            Popups.warning(this, "This is an older copy. Make its remembered folder available before moving it.", null);
            return;
        }
        PocketUi.dialog(this).setTitle("Copy " + name(folder))
                .setMessage("Choose a destination folder. Apricot Native will copy this game into a title-ID subfolder there and keep the original unchanged.")
                .setPositiveButton("Choose folder", (dialog, which) ->
                        requestFolderSelection("move_parent", folder))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void moveGame(File source, File parent) {
        if (!isCanonicalLocation(source)) {
            Popups.warning(this, "This is an older copy. Make its remembered folder available before moving it.", null);
            return;
        }
        if (storageMoveActive || saveFlowActive || building || busyBuilding() || gameIsRunning()
                || TextureQueue.shared().busyFor(source.getName())) {
            Popups.warning(this, "Close the running game and finish other storage work first", null);
            return;
        }
        File target = new File(parent, source.getName());
        TextView message = text("Copying the whole game folder and verifying every file. The original will be kept.",
                (int) PocketUi.TEXT_BODY, Color.WHITE);
        PocketUi.padDialog(message);
        AlertDialog dialog = PocketUi.dialog(this).setTitle("Moving " + name(source))
                .setView(message).setCancelable(false).show();
        storageMoveActive = true;
        new Thread(() -> {
            String error = null;
            try {
                if (!parent.isDirectory() || !parent.canWrite()) {
                    throw new IOException("the selected destination folder is not available");
                }
                StorageLane.copyVerified(source, target);
                rememberLocation(target);
            } catch (IOException failure) {
                error = failure.getMessage();
            }
            String result = error;
            runOnUiThread(() -> {
                storageMoveActive = false;
                dialog.dismiss();
                refresh();
                if (result == null) {
                    PocketUi.dialog(this).setTitle("Game copied and verified")
                            .setMessage("The library now uses " + target.getPath()
                                    + ". The original folder remains unchanged at " + source.getPath()
                                    + "; remove it yourself only after confirming the game and its saves work.")
                            .setPositiveButton("OK", null).show();
                } else {
                    PocketUi.dialog(this).setTitle("Game was not moved")
                            .setMessage(result + "\n\nThe original game folder was not changed.")
                            .setPositiveButton("OK", null).show();
                }
            });
        }).start();
    }

    /** Show support details for this title, never a compatibility estimate. */
    private void showGameHelp(File folder) {
        if (folder == null) return;
        gameSettingsPage = null;
        gameSettingsRows.clear();
        LinearLayout content = PocketUi.page(this);
        TextView summary = text(gameDiagnosticSummary(folder),
                (int) PocketUi.TEXT_BODY, PocketUi.textColor(this));
        summary.setFocusable(false);
        summary.setFocusableInTouchMode(false);
        summary.setPadding(dp(PocketUi.SPACE_3), dp(PocketUi.SPACE_2),
                dp(PocketUi.SPACE_3), dp(PocketUi.SPACE_2));
        content.addView(summary, PocketUi.gapTop(this, PocketUi.SPACE_2));
        Button save = PocketUi.button(this, "Save report", PocketUi.Kind.TONAL,
                view -> startReportSave(folder));
        GamePage.watchAction(save, folder.getName(), "save-report", activeGamePageCallbacks);
        content.addView(save, PocketUi.gapTop(this, PocketUi.SPACE_2));
        Button share = PocketUi.button(this, "Share report", PocketUi.Kind.TONAL,
                view -> shareReport(folder));
        GamePage.watchAction(share, folder.getName(), "share-report", activeGamePageCallbacks);
        content.addView(share, PocketUi.gapTop(this, PocketUi.SPACE_1));
        showGameAreaPage(folder, GamePage.AREA_HELP, content);
    }

    private void showGameAreaPage(File folder, String areaId, View content) {
        showGameAreaPage(folder, areaId, content, true);
    }

    private void showGameAreaPage(File folder, String areaId, View content,
            boolean focusInitialContent) {
        if (folder == null || areaId == null || content == null) return;
        boolean settingsContent = gameSettingsPage != null && content == gameSettingsPage.view();
        boolean sameArea = gameSettingsPageVisible && activeGamePageFolder != null
                && folder.getName().equals(activeGamePageFolder.getName())
                && (areaId.equals(activeGameAreaId) || areaId.equals(activeGameSettingsArea));
        View showing = devicePage.getChildCount() == 0 ? null : devicePage.getChildAt(0);
        PagePlace areaKeep = !settingsContent && sameArea
                ? PagePlace.of(GamePage.pageScroll(showing)) : null;
        if (areaKeep != null) focusInitialContent = false;
        if (gameSettingsPage != null || GamePage.AREA_GRAPHICS.equals(areaId)
                || GamePage.AREA_PROFILE_OPTIONS.equals(areaId)
                || GamePage.AREA_CONTROLS.equals(areaId)
                || GamePage.AREA_AMIIBO.equals(areaId)
                || GamePage.AREA_ADVANCED.equals(areaId)) {
            android.util.Log.i(GAME_SETTINGS_TRACE_TAG, "page rebuild"
                    + " area=" + areaId
                    + " game=" + folder.getName()
                    + " currentArea=" + activeGameSettingsArea
                    + " visible=" + gameSettingsPageVisible
                    + " previousPage=" + Integer.toHexString(System.identityHashCode(
                            devicePage.getChildCount() == 0 ? null : devicePage.getChildAt(0)))
                    + " newContent=" + Integer.toHexString(System.identityHashCode(content)),
                    new Throwable("game settings page rebuild call site"));
        }
        if (activeGamePageModel == null || !folder.getName().equals(activeGamePageModel.id)) {
            activeGamePageFolder = folder;
            activeGamePageModel = gamePageModel(folder);
            activeGamePageCallbacks = gamePageCallbacks(folder);
        }
        activeGamePageFolder = folder;
        activeGameAreaId = areaId;
        activeGameSettingsArea = areaId;
        gameOverviewVisible = false;
        gameSettingsPageVisible = true;
        gameSavesPageVisible = GamePage.AREA_SAVES.equals(areaId);
        deviceSettingsPage = null;
        gamesPage.setVisibility(View.GONE);
        devicePage.setVisibility(View.VISIBLE);
        devicePage.requestApplyInsets();
        focusedGameAreaId = "";
        focusedGameActionId = "";
        gamePlayFocused = false;
        hideToolbarChrome();
        View page = GamePage.areaPage(this, activeGamePageModel, activeGamePageCallbacks,
                areaId, content, gameSettingsPage != null && content == gameSettingsPage.view()
                        ? gameSettingsPage.scrollContent() : null,
                () -> {
                    android.util.Log.i(GAME_SETTINGS_TRACE_TAG, "touch back"
                            + " area=" + areaId
                            + " game=" + folder.getName()
                            + " settingsVisible=" + gameSettingsPageVisible
                            + " overviewVisible=" + gameOverviewVisible
                            + " deviceVisible=" + (devicePage.getVisibility() == View.VISIBLE));
                    showGameDetails(folder);
                });
        devicePage.removeAllViews();
        devicePage.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (areaKeep != null) {
            areaKeep.restore(GamePage.pageScroll(page));
        } else if (focusInitialContent) {
            PocketUi.enter(page);
            focusGamePageIfIdle(page, () -> {
                View contentRoot = GamePage.areaContent(page);
                View focus = contentRoot == null ? null : firstFocusable(contentRoot);
                return focus != null ? focus : firstFocusable(page);
            });
        }
        updateLauncherSecondDisplay();
    }

    private String gameDiagnosticSummary(File folder) {
        File game = new File(folder, "game.3ds");
        String built = builtWith(folder);
        StringBuilder summary = new StringBuilder()
                .append("Title: ").append(name(folder))
                .append("\nTitle ID: ").append(folder.getName())
                .append("\nGame file: ").append(game.isFile()
                        ? StorageUsage.format(game.length())
                        : "missing")
                .append(game.isFile() ? " (modified " + new java.util.Date(game.lastModified()) + ")" : "")
                .append("\nBuilt with Apricot Native: ").append(built.isEmpty() ? "not recorded" : built)
                .append("\nApricot Native app: ").append(version())
                .append("\nAndroid: ").append(Build.VERSION.RELEASE)
                .append("\nDevice: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append("\n\nLogs for this title:");
        for (String path : new String[] {"data/panic.txt", "data/log.prev.txt", "data/log.txt"}) {
            File log = new File(folder, path);
            summary.append("\n").append(path).append(": ")
                    .append(log.isFile() ? formatBytes(log.length()) : "not present");
        }
        summary.append("\n\nSave or share a report to include this title's metadata and logs. "
                + "This report does not determine game compatibility.");
        return summary.toString();
    }

    private static String formatBytes(long bytes) {
        return StorageUsage.format(bytes);
    }

    /** Start building this library game immediately — no Build queue or folder pickers. */
    private void rebuildGame(File folder) {
        BuildTrace.mark(this, "rebuildGame path=" + (folder == null ? "null" : folder.getPath()));
        if (!isCanonicalLocation(folder)) {
            BuildTrace.mark(this, "rebuildGame abort: not canonical");
            Popups.warning(this, "This is an older copy. Make the game's remembered folder available before rebuilding it.", null);
            return;
        }
        if (saveFlowActive) {
            BuildTrace.mark(this, "rebuildGame abort: save flow active");
            Popups.warning(this, "Finish managing the save first", null);
            return;
        }
        if (folder != null && TextureQueue.shared().busyFor(folder.getName())) {
            Popups.warning(this, "Wait for this game's texture job to finish", null);
            return;
        }
        if (building || busyBuilding()) {
            BuildTrace.mark(this, "rebuildGame abort: already building=" + building
                    + " busyBuilding=" + busyBuilding());
            Popups.info(this, "Building now: progress is on the cover.", null);
            libraryFilter = LibraryReadiness.FILTER_BUILDING;
            showLibrary();
            return;
        }
        runBuildCapabilityCheck(() -> startImmediateGameBuild(folder));
    }

    /** Phone capability gate shared by the Build queue and one-tap per-game Build. */
    private void runBuildCapabilityCheck(Runnable proceed) {
        BuildTrace.mark(this, "capability check: ensureNative begin");
        String[] verdict;
        try {
            Builder.ensureNative();
            BuildTrace.mark(this, "capability check: ensureNative ok, judge begin");
            verdict = Builder.judge().split("\n", 3);
            BuildTrace.mark(this, "capability check: judge=" + verdict[0]
                    + (verdict.length > 1 ? " jobs=" + verdict[1] : ""));
        } catch (LinkageError error) {
            BuildTrace.mark(this, "capability check: native missing", error);
            Popups.info(this, "Building isn't in this version of the app", null);
            return;
        }
        if (verdict.length < 2) {
            Popups.info(this, "Building isn't in this version of the app", null);
            return;
        }
        try {
            buildJobs = Integer.parseInt(verdict[1]);
        } catch (NumberFormatException error) {
            Popups.info(this, "Building isn't in this version of the app", null);
            return;
        }
        String why = verdict.length > 2 ? verdict[2] : "building is unavailable";
        if ("blocked".equals(verdict[0])) {
            PocketUi.dialog(this).setTitle("This phone can't build games")
                    .setMessage(why + ".\n\nBuild them on a PC with Apricot Native's kit, with \"Build games only\" ticked, then put the game folder under your configured games folder. Apricot Native discovers it automatically.")
                    .setPositiveButton("OK", null).show();
        } else if ("warned".equals(verdict[0])) {
            PocketUi.dialog(this).setTitle("This phone may struggle to build games").setMessage(why + ".")
                    .setPositiveButton("Build anyway", (dialog, which) -> proceed.run())
                    .setNegativeButton("Cancel", null).show();
        } else {
            proceed.run();
        }
    }

    private void buildAllFromHome() {
        if (storageMoveActive) {
            Popups.warning(this, "Wait for the game storage copy to finish", "wait-storage-copy");
            return;
        }
        if (saveFlowActive) {
            Popups.warning(this, "Finish managing the save first", null);
            return;
        }
        if (building || busyBuilding()) {
            Popups.info(this, "Building now: progress is on the cover.", null);
            libraryFilter = LibraryReadiness.FILTER_BUILDING;
            showLibrary();
            return;
        }
        ArrayList<File> entries = new ArrayList<>();
        for (File folder : games) {
            if (isLibraryGameBuilding(folder.getName())
                    || !new File(folder, "game.3ds").isFile()) continue;
            boolean ready = LibraryReadiness.ready(folder, codeFor(folder.getName()));
            if (!ready || builtWith(folder).isEmpty() || gameNeedsAppUpdate(folder)) {
                entries.add(folder);
            }
        }
        for (File rom : looseDumps) {
            if (GameLibraryScan.isSupportedRom(rom)
                    && !isLibraryGameBuilding(dumpBuildKey(rom))) {
                entries.add(rom);
            }
        }
        if (entries.isEmpty()) {
            Popups.info(this, "Every game is built with this version of Apricot Native.",
                    null);
            return;
        }
        int count = entries.size();
        PocketUi.dialog(this).setTitle(count == 1 ? "Build 1 game?" : "Build " + count + " games?")
                .setMessage("These titles will build one after another. Games built with an earlier app version may be rebuilt.")
                .setPositiveButton("Build all",
                        (dialog, which) -> runBuildCapabilityCheck(
                                () -> startHomeBuildAll(entries)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startHomeBuildAll(List<File> entries) {
        if (entries == null || entries.isEmpty()) return;
        if (storageMoveActive) {
            Popups.warning(this, "Wait for the game storage copy to finish", "wait-storage-copy");
            return;
        }
        if (saveFlowActive) {
            Popups.warning(this, "Finish managing the save first", null);
            return;
        }
        if (building || busyBuilding()) {
            Popups.info(this, "Building now: progress is on the cover.", null);
            return;
        }
        if (configuredGameRoot() == null) {
            PocketUi.dialog(this).setTitle("Packs folder needed")
                    .setMessage("Choose a packs folder under Settings > Storage before building.")
                    .setPositiveButton("Open Storage", (dialog, which) -> {
                        deviceSection = sectionIndex("Library & storage");
                        showDevice(true);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }
        buildQueue.clear();
        buildQueue.addAll(entries);
        buildCurrentStatus = "Starting...";
        buildCurrentProgress = 0;
        buildCurrentIndeterminate = true;
        buildTotalStatus = "";
        buildTotalProgress = 0;
        buildProgressNote = "";
        buildFailures = "";
        libraryFilter = LibraryReadiness.FILTER_BUILDING;
        showLibrary();
        startBuilds();
    }

    /**
     * Start Builder for this one pack. Peanuts-style: progress on the Home cover,
     * Building pin, Builds page, and notification — no originals-folder pick:
     * the pack's own {@code game.3ds} is the input (settled rebuild).
     */
    private void startImmediateGameBuild(File folder) {
        BuildTrace.mark(this, "startImmediateGameBuild path="
                + (folder == null ? "null" : folder.getPath()));
        if (folder != null && TextureQueue.shared().busyFor(folder.getName())) {
            Popups.warning(this, "Wait for this game's texture job to finish", null);
            return;
        }
        if (folder == null || !new File(folder, "game.3ds").isFile()) {
            BuildTrace.mark(this, "startImmediateGameBuild abort: no game.3ds");
            Popups.info(this, "This game has no game.3ds to build", null);
            return;
        }
        if (configuredGameRoot() == null) {
            BuildTrace.mark(this, "startImmediateGameBuild abort: no packs root");
            PocketUi.dialog(this).setTitle("Packs folder needed")
                    .setMessage("Build uses this title's pack folder (game.3ds). Choose a packs folder under Settings > Storage first. An originals folder is only for loose dumps you have not settled yet.")
                    .setPositiveButton("Open Storage", (d, w) -> {
                        deviceSection = sectionIndex("Library & storage");
                        showDevice(true);
                    })
                    .setNegativeButton("Cancel", null).show();
            return;
        }
        buildQueue.clear();
        buildQueue.add(folder);
        buildCurrentStatus = "Starting...";
        buildCurrentProgress = 0;
        buildCurrentIndeterminate = true;
        buildTotalStatus = "";
        buildTotalProgress = 0;
        buildProgressNote = "";
        buildFailures = "";
        libraryFilter = LibraryReadiness.FILTER_BUILDING;
        showLibrary();
        startBuilds();
    }

    /** Build sheet for a loose original dump (Build needed cover). */
    private void showDumpManageSheet(File rom) {
        if (rom == null || !rom.isFile()) return;
        selectedDump = rom;
        selectedGame = null;
        String key = dumpBuildKey(rom);
        boolean buildingDump = isLibraryGameBuilding(key);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        String status = buildingDump ? "Building… progress is on the cover." : "Build needed";
        box.addView(PocketUi.small(this, status),
                PocketUi.gapBottom(this, PocketUi.SPACE_2));
        PackContentStatus.Summary content = PackContentStatus.forDump(rom);
        box.addView(PocketUi.setting(this, "cartridge", "Base", null)
                .value(content.base + " · " + rom.getName()).view,
                PocketUi.gapBottom(this, PocketUi.SPACE_2));
        box.addView(PocketUi.setting(this, "download", "Game update", null)
                .value(content.gameUpdate).view,
                PocketUi.gapBottom(this, PocketUi.SPACE_2));
        box.addView(PocketUi.setting(this, "dlc", "DLC", null)
                .value(content.dlc).view,
                PocketUi.gapBottom(this, PocketUi.SPACE_2));
        if (!buildingDump) {
            box.addView(PocketUi.body(this,
                    "Build copies and compiles this dump into your packs folder. Progress stays on the cover and Builds."),
                    PocketUi.gapBottom(this, PocketUi.SPACE_2));
            box.addView(PocketUi.action(this, "ic_build", "Build", PocketUi.Kind.PRIMARY, v -> {
                runAfterBuildSheet(() -> startImmediateDumpBuild(rom));
            }), PocketUi.gapBottom(this, PocketUi.SPACE_2));
        } else {
            box.addView(PocketUi.action(this, "ic_build", "Open Builds",
                    PocketUi.Kind.TONAL, v -> {
                        runAfterBuildSheet(() -> showBuildsPage(key));
                    }), PocketUi.gapBottom(this, PocketUi.SPACE_2));
        }
        dumpBuildSheetDialog = PocketUi.sheet(this, "Build " + dumpTitle(rom), box)
                .setNegativeButton("Close", null)
                .show();
        updateLauncherSecondDisplay();
    }

    /**
     * First-time build from a loose dump under originals: Builder copies, then
     * settles the pack under the packs folder.
     */
    private void startImmediateDumpBuild(File rom) {
        BuildTrace.mark(this, "startImmediateDumpBuild path="
                + (rom == null ? "null" : rom.getPath()));
        if (rom == null || !GameLibraryScan.isSupportedRom(rom)) {
            BuildTrace.mark(this, "startImmediateDumpBuild abort: not a supported dump");
            Popups.info(this, "This is not a supported dump", null);
            return;
        }
        if (configuredGameRoot() == null) {
            BuildTrace.mark(this, "startImmediateDumpBuild abort: no packs root");
            PocketUi.dialog(this).setTitle("Packs folder needed")
                    .setMessage("Choose a packs folder under Settings > Storage first. Built games settle there after the dump is compiled.")
                    .setPositiveButton("Open Storage", (d, w) -> {
                        deviceSection = sectionIndex("Library & storage");
                        showDevice(true);
                    })
                    .setNegativeButton("Cancel", null).show();
            return;
        }
        if (saveFlowActive) {
            Popups.warning(this, "Finish managing the save first", null);
            return;
        }
        if (building || busyBuilding()) {
            Popups.info(this, "Building now: progress is on the cover.", null);
            libraryFilter = LibraryReadiness.FILTER_BUILDING;
            showLibrary();
            return;
        }
        runBuildCapabilityCheck(() -> {
            buildQueue.clear();
            buildQueue.add(rom);
            buildCurrentStatus = "Starting...";
            buildCurrentProgress = 0;
            buildCurrentIndeterminate = true;
            buildTotalStatus = "";
            buildTotalProgress = 0;
            buildProgressNote = "";
            buildFailures = "";
            libraryFilter = LibraryReadiness.FILTER_BUILDING;
            showLibrary();
            startBuilds();
        });
    }

    private void playOrBuild(File folder) {
        if (!new File(folder, "game.3ds").isFile()) {
            play(folder);
            return;
        }
        // Reinstall / clear-data: restore code/<id>.so from the pack's title.so.
        TitleCode.sync(folder, getFilesDir());
        if (LibraryReadiness.ready(folder, codeFor(folder.getName()))) {
            play(folder);
        } else {
            rebuildGame(folder);
        }
    }

    private void confirmClearBuild(File folder) {
        if (folder == null) return;
        if (isLibraryGameBuilding(folder.getName()) || building) {
            Popups.warning(this, "Wait for the build to finish", null);
            return;
        }
        if (TextureQueue.shared().busyFor(folder.getName())) {
            Popups.warning(this, "Wait for this game's texture job to finish", null);
            return;
        }
        PocketUi.confirmDanger(this, "Clear build for " + name(folder) + "?",
                "Removes the compiled game (title.so), the app's loadable copy, the build stamp, and leftover build staging. "
                        + "The game file and saves stay. Use Build afterwards to compile again.",
                "Clear build", () -> {
                    File packs = configuredGameRoot();
                    File scratch = new File(getNoBackupFilesDir(), "build");
                    String summary = BuildCleanup.clear(folder, getFilesDir(), packs, scratch);
                    Popups.info(this, summary, null);
                    requestStorageUsageRefresh();
                    if (gameOverviewVisible && activeGamePageFolder != null
                            && activeGamePageFolder.getName().equals(folder.getName())) {
                        renderGameOverview();
                    }
                    updateGameList();
                    updateLauncherSecondDisplay();
                });
    }

    /**
     * Hide from the library (files stay) or delete the pack folder and app code.
     * Saves in a separate save folder stay; saves inside the pack go with Delete files.
     */
    private void confirmRemoveFromLibrary(File folder) {
        if (folder == null) return;
        if (isLibraryGameBuilding(folder.getName()) || building) {
            Popups.warning(this, "Wait for the build to finish", null);
            return;
        }
        final File save;
        try {
            save = saveDirectory(folder);
        } catch (IOException error) {
            Popups.warning(this, "Could not locate this game's save: " + error.getMessage(), null);
            return;
        }
        boolean saveInsidePack = isNestedPath(folder, save);
        String saveNote = saveInsidePack
                ? "Saves live inside this pack folder — Delete files removes them too (export a backup first if you need them)."
                : (save != null
                        ? "Your saves stay at " + save.getPath() + "."
                        : "Your saves stay.");
        PocketUi.dialog(this)
                .setTitle("Remove " + name(folder) + "?")
                .setMessage("Remove from list only hides this title; the pack folder stays and Settings › Library can show it again. "
                        + "Delete files removes the pack folder and the app's compiled copy. " + saveNote)
                .setPositiveButton("Remove from list", (d, w) -> removeFromLibrary(folder, false))
                .setNeutralButton("Delete files", (d, w) -> {
                    String warn = saveInsidePack
                            ? "Deleted: " + folder.getPath() + " (including saves in this pack) and the app's compiled copy. This cannot be undone."
                            : "Deleted: " + folder.getPath() + " and the app's compiled copy. Saves outside the pack stay. This cannot be undone.";
                    PocketUi.confirmDanger(this, "Delete pack files?", warn, "Delete files",
                            () -> removeFromLibrary(folder, true));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void removeFromLibrary(File folder, boolean deleteFiles) {
        String id = folder.getName();
        String title = name(folder);
        if (deleteFiles) {
            File code = codeFor(id);
            //noinspection ResultOfMethodCallIgnored
            code.setWritable(true);
            //noinspection ResultOfMethodCallIgnored
            code.delete();
            deleteAll(folder);
            prefs().edit()
                    .remove(locationKey(id))
                    .remove(FolderLocations.saveKey(id))
                    .remove(FolderLocations.buildKey(id))
                    .apply();
            LibraryExclusion.unhide(prefs(), id);
        } else {
            LibraryExclusion.hide(prefs(), id);
        }
        if (selectedGame != null && selectedGame.getName().equals(id)) {
            selectedGame = null;
        }
        if (activeGamePageFolder != null && activeGamePageFolder.getName().equals(id)) {
            activeGamePageFolder = null;
            gameOverviewVisible = false;
        }
        refresh();
        showLibrary();
        Popups.success(this, deleteFiles
                ? title + " removed and pack files deleted"
                : title + " removed from the list", null);
    }

    /** True when {@code child} is the same as or under {@code parent}. */
    private static boolean isNestedPath(File parent, File child) {
        if (parent == null || child == null) return false;
        try {
            String root = parent.getCanonicalPath();
            String path = child.getCanonicalPath();
            return path.equals(root) || path.startsWith(root + File.separator);
        } catch (IOException ignored) {
            String root = parent.getAbsolutePath();
            String path = child.getAbsolutePath();
            return path.equals(root) || path.startsWith(root + File.separator);
        }
    }

    /**
     * Game page › Saves: Peanuts-style rows for export, import, clear, and a
     * per-game save folder override.
     */
    private void showGameSavesPage(File folder) {
        if (folder == null) return;
        if (!isCanonicalLocation(folder)) {
            Popups.warning(this, "This is an older copy. Make the game's remembered folder available before managing its save.", null);
            return;
        }
        if (titleIsRunning(folder)) {
            Popups.warning(this, "Close this game before managing its save", null);
            return;
        }
        if (storageMoveActive || saveFlowActive) {
            saveAllowed();
            return;
        }
        File save;
        File latest;
        try {
            save = checkedSaveDirectory(folder);
            latest = SaveArchive.latestBackup(getFilesDir(), folder, save);
        } catch (IOException error) {
            Popups.warning(this, "Could not locate this game's save: " + error.getMessage(), null);
            return;
        }
        boolean hasSave = save.isDirectory();
        String override = prefs().getString(FolderLocations.saveKey(folder.getName()), "");
        boolean customFolder = override != null && !override.isEmpty();

        activeGamePageFolder = folder;
        activeGameAreaId = GamePage.AREA_SAVES;
        gameOverviewVisible = false;
        gameSettingsPageVisible = true;
        gameSavesPageVisible = true;
        gameSettingsPage = null;

        LinearLayout page = PocketUi.page(this);
        LinearLayout actions = PocketUi.listCard(this);
        PocketUi.Setting export = PocketUi.setting(this, "save-up",
                GameSavesCatalog.EXPORT_BACKUP, v -> {
            if (!hasSave) {
                Popups.warning(this, "There is no save to export", null);
                return;
            }
            chooseSaveExportFormat(folder);
        }).chevron(this).value(hasSave
                ? "Apricot Native or Citra/Azahar ZIP"
                : "No savedata to export");
        GamePage.watchAction(export.view, folder.getName(), "save-export",
                activeGamePageCallbacks);
        actions.addView(export.view);
        PocketUi.Setting importSave = PocketUi.setting(this, "save-down",
                GameSavesCatalog.IMPORT_SAVE, v ->
                startSaveImport(folder)
        ).chevron(this).value("Apricot, Citra/Azahar, or Checkpoint ZIP (current save is backed up first)");
        GamePage.watchAction(importSave.view, folder.getName(), "save-import",
                activeGamePageCallbacks);
        actions.addView(importSave.view, PocketUi.gapTop(this, PocketUi.SPACE_1));
        if (GameSavesCatalog.includesRestoreWhenBackupExists(latest != null)) {
            PocketUi.Setting restore = PocketUi.setting(this, "history",
                    GameSavesCatalog.RESTORE_SAFETY, v ->
                    confirmSafetyRestore(folder, latest)
            ).chevron(this).value("Replace savedata with the last in-app safety backup");
            GamePage.watchAction(restore.view, folder.getName(), "save-restore",
                    activeGamePageCallbacks);
            actions.addView(restore.view, PocketUi.gapTop(this, PocketUi.SPACE_1));
        }
        page.addView(actions, PocketUi.gapTop(this, PocketUi.SPACE_2));
        Button clearSave = PocketUi.button(this, GameSavesCatalog.CLEAR_SAVE,
                PocketUi.Kind.DANGER, view -> confirmSaveDelete(folder));
        clearSave.setEnabled(hasSave);
        GamePage.watchAction(clearSave, folder.getName(), "save-clear",
                activeGamePageCallbacks);
        page.addView(clearSave, PocketUi.gapTop(this, PocketUi.SPACE_2));

        LinearLayout folderCard = PocketUi.listCard(this);
        PocketUi.Setting saveFolder = PocketUi.setting(this, "folder",
                GameSavesCatalog.SAVE_FOLDER, v -> {
            if (!folderChangesAllowed()) return;
            requestFolderSelection("save", folder);
        }).chevron(this).value(save.getPath());
        GamePage.watchAction(saveFolder.view, folder.getName(), "save-folder",
                activeGamePageCallbacks);
        folderCard.addView(saveFolder.view);
        if (customFolder) {
            folderCard.addView(PocketUi.setting(this, "undo", "Use default save folder", v -> {
                if (!folderChangesAllowed()) return;
                PocketUi.dialog(this).setTitle("Reset save folder?")
                        .setMessage("This game will use the global or pack default save location again. Files in the custom folder stay where they are and are not moved.")
                        .setPositiveButton("Reset", (d, w) -> {
                            prefs().edit().remove(FolderLocations.saveKey(folder.getName())).apply();
                            Popups.success(this, "Save folder reset to default", null);
                            showGameSavesPage(folder);
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }).chevron(this).value("Clear the per-game override").view,
                    PocketUi.gapTop(this, PocketUi.SPACE_1));
        }
        page.addView(folderCard, PocketUi.gapTop(this, PocketUi.SECTION_GAP));

        boolean states = "true".equals(serializedSetting("save_states", "false"));
        page.addView(PocketUi.section(this, "Save states"), PocketUi.gapTop(this, PocketUi.SECTION_GAP));
        page.addView(PocketUi.small(this,
                "Experimental. A state loads only for the same game and this app version. Wireless play or a keyboard blocks it. Loading does not roll back the in-game save."));
        LinearLayout stateCard = PocketUi.listCard(this);
        stateCard.addView(PocketUi.setting(this, "saves", "Save states", v ->
                choosePageSetting("Save states", new String[] {"Off", "On"},
                        new String[] {"false", "true"}, states ? "true" : "false", value -> {
                            applyDeviceSetting("save_states", value);
                            showGameSavesPage(folder);
                        })).chevron(this).value(states ? "On" : "Off").view);
        for (int slot = 1; slot <= 3; slot++) {
            final int chosen = slot;
            File state = new File(save, "state-" + slot + ".bin");
            stateCard.addView(PocketUi.setting(this, "delete", "Slot " + slot, v -> {
                if (!state.isFile()) return;
                if (state.delete()) showGameSavesPage(folder);
                else Popups.warning(this, "Could not delete slot " + chosen, null);
            }).value(state.isFile() ? "Saved · tap to delete" : "Empty").view,
                    PocketUi.gapTop(this, PocketUi.SPACE_1));
        }
        page.addView(stateCard, PocketUi.gapTop(this, PocketUi.SPACE_2));

        showGameAreaPage(folder, GamePage.AREA_SAVES, page);
    }

    /** Legacy dialog entry; prefer {@link #showGameSavesPage}. */
    private void manageSave(File folder) {
        showGameSavesPage(folder);
    }

    private File contentPack;
    private int contentImport;

    private boolean contentAllowed(File folder) {
        if (folder == null) return false;
        if (titleIsRunning(folder)) {
            Popups.warning(this, "Close this game before changing its mods, cheats, or textures", null);
            return false;
        }
        if (isLibraryGameBuilding(folder.getName())) {
            Popups.warning(this, "Wait for this game's build to finish", null);
            return false;
        }
        return true;
    }

    private boolean contentEditable(File folder) {
        if (!contentAllowed(folder)) return false;
        if (TextureQueue.shared().busyFor(folder.getName())) {
            Popups.warning(this, "Wait for this game's texture job to finish", null);
            return false;
        }
        return true;
    }

    private void recoverTextureFolders() {
        for (File folder : games) {
            if (folder != null && !TextureQueue.shared().busyFor(folder.getName())) {
                TextureQueue.recover(folder);
            }
        }
    }

    private void onTextureQueue(TextureQueue.Snapshot snapshot) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            TextureQueue.Job finished = TextureQueue.shared().lastFinished();
            String signature = textureLayoutSignature(snapshot);
            boolean layoutChanged = !signature.equals(textureLayoutSignature);
            textureLayoutSignature = signature;
            if (finished != null && !finished.id.equals(announcedTextureJob)
                    && (finished.stage == TextureQueue.Stage.DONE
                            || finished.stage == TextureQueue.Stage.FAILED)) {
                announcedTextureJob = finished.id;
                textureUnread.put(finished.gameId, finished.unread);
                requestStorageUsageRefresh();
                if (finished.stage == TextureQueue.Stage.FAILED) {
                    Popups.warning(this, finished.error.isEmpty()
                            ? "Texture job failed" : finished.error, null);
                } else {
                    Popups.success(this, finished.kind == TextureQueue.Kind.REMOVE
                            ? "Texture pack removed" : "Texture pack installed", null);
                }
            }
            if (gameSettingsPageVisible && activeGamePageFolder != null
                    && GamePage.AREA_CONTENT.equals(activeGameAreaId)) {
                boolean busyHere = snapshot.forGame(activeGamePageFolder.getName()) != null;
                if (layoutChanged || (busyHere && !updateTextureProgress(snapshot))) {
                    gameAreaSummaryId = "";
                    showGameContentPage(activeGamePageFolder);
                }
            } else if (layoutChanged && gameOverviewVisible && activeGamePageFolder != null) {
                gameAreaSummaryId = "";
                renderGameOverview();
            }
        });
    }

    /** Job identity and whether a queued job still shows Remove from queue. */
    private static String textureLayoutSignature(TextureQueue.Snapshot snapshot) {
        StringBuilder text = new StringBuilder(snapshot.busy ? "busy" : "idle");
        for (TextureQueue.Job job : snapshot.jobs) {
            text.append('|').append(job.id).append(':')
                    .append(job.stage == TextureQueue.Stage.QUEUED ? "queued" : "running");
        }
        TextureQueue.Job finished = TextureQueue.shared().lastFinished();
        if (finished != null) text.append('|').append(finished.id).append(':').append(finished.stage);
        return text.toString();
    }

    private boolean updateTextureProgress(TextureQueue.Snapshot snapshot) {
        if (activeGamePageFolder == null || textureProgressView == null
                || !textureProgressView.isAttachedToWindow()) {
            return false;
        }
        TextureQueue.Job job = snapshot.forGame(activeGamePageFolder.getName());
        if (job == null) return false;
        textureProgressView.setText(TextureQueue.progressLine(job));
        if (textureQueueSummary != null && textureQueueSummary.isAttachedToWindow()) {
            int count = Math.min(textureQueueSummary.getChildCount(), snapshot.jobs.size());
            for (int i = 0; i < count; i++) {
                View child = textureQueueSummary.getChildAt(i);
                if (child instanceof TextView) {
                    ((TextView) child).setText(TextureQueue.summary(snapshot.jobs.get(i)));
                }
            }
            if (textureQueueSummary.getChildCount() != snapshot.jobs.size()) return false;
        }
        return true;
    }

    private void watchTextureService() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 0);
        }
        try {
            startForegroundService(new Intent(this, TextureService.class)
                    .setAction(TextureService.ACTION_WATCH));
        } catch (RuntimeException error) {
            Popups.warning(this, "Texture work continues, but progress may stop if you leave the app: "
                    + error.getMessage(), null);
        }
    }

    private void enqueueTexture(File folder, TextureQueue.Kind kind, File source) {
        try {
            TextureQueue.shared().enqueue(folder, name(folder), kind, source);
            watchTextureService();
            showGameContentPage(folder);
        } catch (IOException error) {
            Popups.warning(this, "Could not start texture work: " + error.getMessage(), null);
        }
    }

    private void scanUnreadTextures(File folder) {
        if (folder == null || textureUnread.containsKey(folder.getName())) return;
        if (!textureUnreadScanning.add(folder.getName())) return;
        File pack = folder;
        // Name walk stays off the UI thread. Opening this page must not list
        // every texture, and the pictures are not read until the game starts.
        new Thread(() -> {
            boolean unread = ContentFiles.texturePackPresent(pack)
                    && ContentFiles.hasUnreadTextures(ContentFiles.texturesDir(pack));
            runOnUiThread(() -> {
                textureUnreadScanning.remove(pack.getName());
                textureUnread.put(pack.getName(), unread);
                if (unread && textureUnreadView != null && textureUnreadView.isAttachedToWindow()
                        && gameSettingsPageVisible && pack.equals(activeGamePageFolder)
                        && GamePage.AREA_CONTENT.equals(activeGameAreaId)) {
                    textureUnreadView.setVisibility(View.VISIBLE);
                }
            });
        }, "ApricotTextureCheck").start();
    }

    private void showGameContentPage(File folder) {
        if (!contentAllowed(folder)) return;
        gameAreaSummaryId = "";
        textureProgressView = null;
        textureUnreadView = null;
        textureQueueSummary = null;
        LinearLayout page = PocketUi.page(this);
        page.addView(PocketUi.section(this, "Mods"));
        page.addView(PocketUi.small(this,
                "Mods stay in this game's pack. A folder with no title ID is matched by name. Code mods need a rebuild."),
                PocketUi.gapTop(this, PocketUi.SPACE_1));
        LinearLayout modsList = PocketUi.listCard(this);
        List<ContentFiles.Mod> mods = ContentFiles.mods(folder);
        if (mods.isEmpty()) {
            page.addView(PocketUi.small(this, "No mods yet."), PocketUi.gapTop(this, PocketUi.SPACE_2));
        }
        for (ContentFiles.Mod mod : mods) {
            String value = (mod.on ? "On" : "Off") + (mod.code ? " · code mod, rebuild to apply" : "");
            if (ContentFiles.matchedByName(mod.folder, folder.getName())) {
                value += " · matched by name";
            }
            PocketUi.Setting row = PocketUi.setting(this, "build", mod.name, v ->
                    choosePageSetting(mod.name, new String[] {"Off", "On"},
                            new String[] {"false", "true"}, mod.on ? "true" : "false", chosen -> {
                                boolean on = "true".equals(chosen);
                                if (on == mod.on) return;
                                toggleMod(folder, mod);
                            })).chevron(this).value(value);
            modsList.addView(row.view);
            PocketUi.Setting remove = PocketUi.setting(this, "delete", "Remove " + mod.name, v -> {
                if (!contentEditable(folder)) return;
                Launcher.deleteAll(mod.folder);
                showGameContentPage(folder);
            });
            modsList.addView(remove.view, PocketUi.gapTop(this, PocketUi.SPACE_1));
        }
        if (!mods.isEmpty()) page.addView(modsList, PocketUi.gapTop(this, PocketUi.SPACE_2));
        page.addView(PocketUi.button(this, "Import mod", PocketUi.Kind.PRIMARY, v -> startContentImport(folder, IMPORT_MOD)),
                PocketUi.gapTop(this, PocketUi.SPACE_2));

        page.addView(PocketUi.section(this, "Cheats"), PocketUi.gapTop(this, PocketUi.SECTION_GAP));
        page.addView(PocketUi.small(this,
                "Citra or Azahar cheat file. Code cheats need a rebuild after you turn them on."),
                PocketUi.gapTop(this, PocketUi.SPACE_1));
        try {
            List<ContentFiles.Cheat> cheats = ContentFiles.cheats(folder);
            if (cheats.isEmpty()) {
                page.addView(PocketUi.small(this, "No cheats yet."), PocketUi.gapTop(this, PocketUi.SPACE_2));
            } else {
                LinearLayout list = PocketUi.listCard(this);
                for (int i = 0; i < cheats.size(); i++) {
                    final int index = i;
                    ContentFiles.Cheat cheat = cheats.get(i);
                    list.addView(PocketUi.setting(this, "game", cheat.name, v ->
                            choosePageSetting(cheat.name, new String[] {"Off", "On"},
                                    new String[] {"false", "true"}, cheat.on ? "true" : "false",
                                    chosen -> {
                                        boolean on = "true".equals(chosen);
                                        if (on == cheat.on) return;
                                        if (!contentEditable(folder)) return;
                                        try {
                                            ContentFiles.setCheatOn(folder, index, on);
                                            showGameContentPage(folder);
                                        } catch (IOException error) {
                                            Popups.warning(this, "Could not switch " + cheat.name, null);
                                        }
                                    })).chevron(this).value(cheat.on ? "On" : "Off").view);
                }
                page.addView(list, PocketUi.gapTop(this, PocketUi.SPACE_2));
            }
        } catch (IOException error) {
            Popups.warning(this, "Could not read cheats: " + error.getMessage(), null);
        }
        page.addView(PocketUi.button(this, "Import cheats", PocketUi.Kind.PRIMARY, v -> startContentImport(folder, IMPORT_CHEATS)),
                PocketUi.gapTop(this, PocketUi.SPACE_2));
        page.addView(PocketUi.button(this, "Add cheats", PocketUi.Kind.TONAL, v -> addCheats(folder)),
                PocketUi.gapTop(this, PocketUi.SPACE_1));

        page.addView(PocketUi.section(this, "Textures"), PocketUi.gapTop(this, PocketUi.SECTION_GAP));
        TextureQueue.Snapshot textureSnapshot = TextureQueue.shared().snapshot();
        TextureQueue.Job textureJob = textureSnapshot.forGame(folder.getName());
        boolean textureBusy = textureJob != null;
        boolean present = ContentFiles.texturePackPresent(folder);
        page.addView(PocketUi.small(this, present
                ? "A new pack replaces the one this game has. Only PNG pictures load."
                : "A Citra or Azahar texture pack folder. Only PNG pictures load, not DDS or KTX."),
                PocketUi.gapTop(this, PocketUi.SPACE_1));
        if (textureBusy) {
            textureProgressView = PocketUi.small(this, TextureQueue.progressLine(textureJob));
            page.addView(textureProgressView, PocketUi.gapTop(this, PocketUi.SPACE_1));
            if (textureJob.stage == TextureQueue.Stage.QUEUED) {
                page.addView(PocketUi.button(this, "Remove from queue", PocketUi.Kind.TONAL, v -> {
                    TextureQueue.shared().dropWaiting(textureJob.id);
                    showGameContentPage(folder);
                }), PocketUi.gapTop(this, PocketUi.SPACE_1));
            }
        } else {
            scanUnreadTextures(folder);
            textureUnreadView = PocketUi.small(this, "This pack has DDS or KTX pictures. Only PNG loads.");
            textureUnreadView.setVisibility(Boolean.TRUE.equals(textureUnread.get(folder.getName()))
                    ? View.VISIBLE : View.GONE);
            page.addView(textureUnreadView, PocketUi.gapTop(this, PocketUi.SPACE_1));
        }
        if (textureSnapshot.jobs.size() > 1) {
            textureQueueSummary = PocketUi.column(this);
            for (TextureQueue.Job queued : textureSnapshot.jobs) {
                textureQueueSummary.addView(PocketUi.small(this, TextureQueue.summary(queued)),
                        PocketUi.gapTop(this, PocketUi.SPACE_1));
            }
            page.addView(textureQueueSummary);
        }
        Button textureAction = PocketUi.button(this, present ? "Replace texture pack" : "Import texture pack",
                PocketUi.Kind.PRIMARY, v -> startContentImport(folder, IMPORT_TEXTURES));
        textureAction.setEnabled(!textureBusy);
        page.addView(textureAction, PocketUi.gapTop(this, PocketUi.SPACE_2));
        if (present) {
            Button removeTextures = PocketUi.button(this, "Remove texture pack", PocketUi.Kind.DANGER, v -> {
                if (!contentEditable(folder)) return;
                textureUnread.remove(folder.getName());
                enqueueTexture(folder, TextureQueue.Kind.REMOVE, null);
            });
            removeTextures.setEnabled(!textureBusy);
            page.addView(removeTextures, PocketUi.gapTop(this, PocketUi.SPACE_1));
        }
        showGameAreaPage(folder, GamePage.AREA_CONTENT, page);
    }

    private void toggleMod(File folder, ContentFiles.Mod mod) {
        if (!contentEditable(folder)) return;
        try {
            ContentFiles.setModOn(mod, !mod.on);
            showGameContentPage(folder);
        } catch (IOException error) {
            Popups.warning(this, "Could not switch " + mod.name + ": " + error.getMessage(), null);
        }
    }

    private void addCheats(File folder) {
        if (!contentEditable(folder)) return;
        EditText codes = new EditText(this);
        codes.setHint("Cheat name, then Gateway codes");
        codes.setMinLines(4);
        codes.setGravity(Gravity.TOP | Gravity.START);
        PocketUi.halfScreenKeyboard(codes);
        PocketUi.dialog(this).setTitle("Add cheats")
                .setView(paddedDialogField(codes))
                .setPositiveButton("Add", (dialog, which) -> {
                    try {
                        List<ContentFiles.Cheat> typed = ContentFiles.parse(codes.getText().toString());
                        if (typed.isEmpty()) {
                            String[] lines = codes.getText().toString().split("\n");
                            List<String> only = new ArrayList<>();
                            for (String line : lines) {
                                String[] words = line.trim().split("\\s+");
                                if (words.length == 2 && words[0].length() == 8 && words[1].length() == 8) {
                                    only.add(words[0].toUpperCase(java.util.Locale.ROOT) + " "
                                            + words[1].toUpperCase(java.util.Locale.ROOT));
                                }
                            }
                            if (only.isEmpty()) {
                                Popups.warning(this, "No Gateway codes in that text", null);
                                return;
                            }
                            typed.add(new ContentFiles.Cheat("Cheat " + (ContentFiles.cheats(folder).size() + 1),
                                    false, new ArrayList<>(), only));
                        }
                        List<ContentFiles.Cheat> have = ContentFiles.cheats(folder);
                        int added = ContentFiles.merge(have, typed);
                        ContentFiles.save(folder, have);
                        Popups.success(this, added == 0 ? "Those cheats are already here" : added + " added", null);
                        showGameContentPage(folder);
                    } catch (IOException error) {
                        Popups.warning(this, "Could not add cheats: " + error.getMessage(), null);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String multiplayerSummary() {
        return "true".equals(serializedSetting("local_wireless", "false"))
                ? "Local wireless on" : "Local wireless off";
    }

    private void showGameMultiplayerPage(File folder) {
        if (folder == null) return;
        if (titleIsRunning(folder)) {
            Popups.warning(this, "Close this game before changing multiplayer", null);
            return;
        }
        JSONObject play = playSettings();
        LinearLayout page = PocketUi.page(this);
        page.addView(PocketUi.small(this,
                "Local wireless starts off. Nearby play works with Apricot Native and Pocket Native 0.7.5 on the same processor. Azahar rooms are experimental. A save state will not load during wireless play."));
        LinearLayout list = PocketUi.listCard(this);
        boolean wireless = play.optBoolean("local_wireless", false)
                || "true".equals(play.optString("local_wireless"));
        list.addView(PocketUi.setting(this, "game", "Local wireless", v ->
                choosePageSetting("Local wireless", new String[] {"Off", "On"},
                        new String[] {"false", "true"}, wireless ? "true" : "false", value -> {
                            applyDeviceSetting("local_wireless", value);
                            showGameMultiplayerPage(folder);
                        })).chevron(this).value(wireless ? "On" : "Off").view);
        list.addView(PocketUi.setting(this, "settings", "Console name", v -> editPlayText(
                folder, "Console name", play.optString("name", "Player"), "name")).chevron(this)
                .value(play.optString("name", "Player")).view, PocketUi.gapTop(this, PocketUi.SPACE_1));
        list.addView(PocketUi.setting(this, "settings", "Addresses broadcasts miss", v -> editPlayText(
                folder, "Addresses", play.optString("wireless_peers", ""), "wireless_peers")).chevron(this)
                .value(play.optString("wireless_peers", "").isEmpty() ? "None" : play.optString("wireless_peers")).view,
                PocketUi.gapTop(this, PocketUi.SPACE_1));
        String room = play.optString("room", "off");
        list.addView(PocketUi.setting(this, "game", "Azahar room", v ->
                choosePageSetting("Azahar room", new String[] {"Off", "Join", "Host"},
                        new String[] {"off", "join", "host"}, room, value -> {
                            applyDeviceSetting("room", value);
                            showGameMultiplayerPage(folder);
                        })).chevron(this)
                .value("host".equals(room) ? "Host" : "join".equals(room) ? "Join" : "Off").view,
                PocketUi.gapTop(this, PocketUi.SPACE_1));
        list.addView(PocketUi.setting(this, "settings", "Room address", v -> editPlayText(
                folder, "Room address", play.optString("room_address", ""), "room_address")).chevron(this)
                .value(play.optString("room_address", "").isEmpty() ? "None" : play.optString("room_address")).view,
                PocketUi.gapTop(this, PocketUi.SPACE_1));
        list.addView(PocketUi.setting(this, "settings", "Room password", v -> editPlayText(
                folder, "Room password", "", "room_password")).chevron(this)
                .value(play.optBoolean("room_password") ? "Set" : "None").view,
                PocketUi.gapTop(this, PocketUi.SPACE_1));
        page.addView(list, PocketUi.gapTop(this, PocketUi.SPACE_2));
        addPlayerList(page, folder, "Favorites", play.optJSONArray("favorites"), false);
        addPlayerList(page, folder, "Blocked", play.optJSONArray("blocked"), true);
        showGameAreaPage(folder, GamePage.AREA_MULTIPLAYER, page);
    }

    private JSONObject playSettings() {
        try {
            Builder.ensureNative();
            String encoded = GameSettingsBridge.globalSettingsSnapshot(getFilesDir().getAbsolutePath());
            if (encoded != null && !encoded.isEmpty()) return new JSONObject(encoded);
        } catch (LinkageError | RuntimeException | org.json.JSONException ignored) {
        }
        return new JSONObject();
    }

    private void editPlayText(File folder, String title, String current, String id) {
        EditText field = new EditText(this);
        field.setSingleLine(!"wireless_peers".equals(id));
        if ("wireless_peers".equals(id)) {
            field.setMinLines(3);
            field.setGravity(Gravity.TOP | Gravity.START);
        }
        PocketUi.halfScreenKeyboard(field);
        field.setText(current);
        field.setSelection(field.length());
        PocketUi.dialog(this).setTitle(title).setView(paddedDialogField(field))
                .setPositiveButton("Save", (dialog, which) -> {
                    applyDeviceSetting(id, field.getText().toString());
                    showGameMultiplayerPage(folder);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Same inset field box as the console-name dialog. */
    private LinearLayout paddedDialogField(EditText field) {
        field.setTextColor(PocketUi.textColor(this));
        field.setHintTextColor(PocketUi.mutedColor(this));
        PocketUi.padField(field);
        field.setMinHeight(dp(PocketUi.CONTROL_MIN));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(PocketUi.SPACE_6), dp(PocketUi.SPACE_2), dp(PocketUi.SPACE_6),
                dp(PocketUi.SPACE_2));
        box.addView(field, PocketUi.fill());
        return box;
    }

    /** Choice dialog used by game-page settings, matching device and per-game settings. */
    private void choosePageSetting(String title, String[] labels, String[] values, String current,
            Consumer<String> pick) {
        int selected = indexOf(values, current);
        PocketUi.dialog(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    if (which >= 0 && which < values.length && pick != null) {
                        pick.accept(values[which]);
                    }
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void addPlayerList(LinearLayout page, File folder, String title, JSONArray players, boolean blocked) {
        page.addView(PocketUi.section(this, title), PocketUi.gapTop(this, PocketUi.SECTION_GAP));
        if (players == null || players.length() == 0) {
            page.addView(PocketUi.small(this, blocked ? "No blocked players." : "No favorites yet."));
            return;
        }
        LinearLayout list = PocketUi.listCard(this);
        for (int i = 0; i < players.length(); i++) {
            JSONObject player = players.optJSONObject(i);
            if (player == null) continue;
            String id = player.optString("id");
            String name = player.optString("name", id);
            list.addView(PocketUi.setting(this, "close", name, v -> {
                applyDeviceSetting("player_forget", id + "\t" + name + "\t");
                showGameMultiplayerPage(folder);
            }).value("Remove").view);
        }
        page.addView(list, PocketUi.gapTop(this, PocketUi.SPACE_2));
    }

    private File gpuDriversDir() {
        return new File(getFilesDir(), "drivers");
    }

    private boolean builtInTurnip() {
        if (new File(gpuDriversDir(), GpuDrivers.BUILT_IN + "/meta.json").isFile()) return true;
        try {
            getAssets().open("drivers/turnip/meta.json").close();
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    private String gameGpuDriverSummary(JSONObject row) {
        if (row == null) return "Default";
        String value = row.optString("value", "system");
        String label = GpuDrivers.label(gpuDriversDir(), value);
        if ("system".equals(value)) label = "System";
        return row.optBoolean("followsDefault") ? "Default · " + label : label;
    }

    private boolean adrenoVulkanDefault() {
        if (!builtInTurnip()) return false;
        File note = new File(new File(getFilesDir(), "config"), "vulkan.crashed");
        if (note.isFile() || new File(new File(getFilesDir(), "config"), "vulkan.starting").isFile()) return false;
        try {
            String gpu = new String(readAll(new File(new File(getFilesDir(), "config"), "gpu.txt")), StandardCharsets.UTF_8).trim();
            if (gpu.isEmpty()) return true;
            int at = gpu.indexOf("Adreno");
            if (at < 0) return false;
            String rest = gpu.substring(at + "Adreno".length()).trim();
            if (rest.startsWith("(TM)")) rest = rest.substring(4).trim();
            int digits = 0;
            while (digits < rest.length() && Character.isDigit(rest.charAt(digits))) digits++;
            return digits == 3 && rest.charAt(0) >= '6' && rest.charAt(0) <= '8';
        } catch (IOException ignored) {
            return true;
        }
    }

    private String filterChoices() {
        StringBuilder packed = new StringBuilder("Off\toff\nLCD grid\tLCD grid\nScanlines\tScanlines");
        File root = new File(new File(getFilesDir(), "config"), "filters");
        collectFilters(root, "", packed);
        return packed.toString();
    }

    private void collectFilters(File dir, String prefix, StringBuilder packed) {
        File[] files = dir.listFiles();
        if (files == null) return;
        java.util.Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File file : files) {
            if (file.getName().startsWith(".")) continue;
            String path = prefix.isEmpty() ? file.getName() : prefix + "/" + file.getName();
            if (file.isDirectory()) {
                collectFilters(file, path, packed);
                continue;
            }
            String lower = file.getName().toLowerCase(java.util.Locale.ROOT);
            if (!(lower.endsWith(".glsl") || lower.endsWith(".slang") || lower.endsWith(".glslp") || lower.endsWith(".slangp"))) continue;
            String label = file.getName();
            int dot = label.lastIndexOf('.');
            if (dot > 0) label = label.substring(0, dot);
            packed.append('\n').append(label).append('\t').append(path);
        }
    }

    private void startFilterImport() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(pick, IMPORT_FILTERS);
        } catch (ActivityNotFoundException error) {
            Popups.warning(this, "Could not open the picker: " + error.getMessage(), null);
        }
    }

    private void finishFilterImport(Intent data) {
        File root = new File(new File(getFilesDir(), "config"), "filters");
        if (!root.isDirectory() && !root.mkdirs()) {
            Popups.warning(this, "Could not keep the filters", "filters");
            return;
        }
        java.util.ArrayList<Uri> picked = new java.util.ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                picked.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            picked.add(data.getData());
        }
        int kept = 0;
        for (Uri uri : picked) {
            String name = displayName(uri);
            if (name == null) continue;
            String lower = name.toLowerCase(java.util.Locale.ROOT);
            if (!(lower.endsWith(".glsl") || lower.endsWith(".slang") || lower.endsWith(".glslp") || lower.endsWith(".slangp"))) continue;
            try (java.io.InputStream in = getContentResolver().openInputStream(uri);
                    FileOutputStream out = new FileOutputStream(new File(root, new File(name).getName()))) {
                if (in == null) continue;
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) >= 0) out.write(buffer, 0, read);
                kept++;
            } catch (IOException ignored) {
            }
        }
        if (kept == 0) Popups.warning(this, "No filter files were imported", "filters");
        else showDevice(true);
    }

    private void startGpuDriverImport() {
        driverImportPending = true;
        driverImportGame = driversReturnGame;
        driverImportArea = driversReturnArea;
        driversHoldUntil = Long.MAX_VALUE;
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(pick, IMPORT_GPU_DRIVER);
        } catch (ActivityNotFoundException error) {
            driverImportPending = false;
            driversHoldUntil = 0;
            Popups.warning(this, "Could not open the picker: " + error.getMessage(), null);
        }
    }

    private void finishGpuDriverImport(Uri uri) {
        File returnGame = driverImportGame;
        String returnArea = driverImportArea;
        driverImportPending = false;
        // The picker is only opened from the drivers page. Stay there.
        driversHoldUntil = SystemClock.uptimeMillis() + 1500;
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("could not open it");
            String picked = displayName(uri);
            String name = GpuDrivers.install(gpuDriversDir(), in, picked);
            GpuDrivers.rememberOrigin(gpuDriversDir(), name, null, picked);
            if (!driversPageVisible || driversPage == null) {
                showDriversPage(returnGame, returnArea);
            }
            pickGpuDriver(name);
            if (driversPage != null) {
                driversPage.showStatus("Installed " + GpuDrivers.label(gpuDriversDir(), name)
                        + ". It applies from the next game start.", false);
            }
        } catch (IOException | RuntimeException error) {
            if (!driversPageVisible || driversPage == null) {
                showDriversPage(returnGame, returnArea);
            }
            Popups.warning(this, "Could not add that driver: " + error.getMessage(), "gpu-driver");
        }
    }

    private void returnToDriversAfterImportCancel() {
        File game = driverImportGame;
        String area = driverImportArea;
        driverImportPending = false;
        driversHoldUntil = SystemClock.uptimeMillis() + 1500;
        if (!driversPageVisible || driversPage == null) showDriversPage(game, area);
    }

    private boolean holdingDriversPage() {
        return driverImportPending || SystemClock.uptimeMillis() < driversHoldUntil;
    }

    private void restoreDriversPageIfHeld() {
        if (!holdingDriversPage()) return;
        if (driversPageVisible && driversPage != null) return;
        showDriversPage(driverImportGame, driverImportArea);
    }

    private String displayName(Uri uri) {
        try (android.database.Cursor cursor = getContentResolver().query(uri,
                new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return new File(cursor.getString(0)).getName();
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    private void removeGpuDriver() {
        List<String> added = new ArrayList<>();
        for (String name : GpuDrivers.list(gpuDriversDir(), builtInTurnip())) {
            if (!"system".equals(name) && !GpuDrivers.BUILT_IN.equals(name)) added.add(name);
        }
        if (added.isEmpty()) {
            Popups.info(this, "No added GPU driver to remove", null);
            return;
        }
        String[] labels = new String[added.size()];
        for (int i = 0; i < added.size(); i++) labels[i] = GpuDrivers.label(gpuDriversDir(), added.get(i));
        PocketUi.dialog(this).setTitle("Remove added GPU driver")
                .setItems(labels, (dialog, which) -> {
                    if (which < 0 || which >= added.size()) return;
                    String name = added.get(which);
                    try {
                        GpuDrivers.delete(gpuDriversDir(), name, settingsFile());
                        if (name.equals(serializedSetting("gpu_driver", "system"))) {
                            applyDeviceSetting("gpu_driver", "system");
                        }
                        showDevice(true);
                    } catch (IOException error) {
                        Popups.warning(this, "Could not remove that driver", "gpu-driver");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startContentImport(File folder, int request) {
        if (!contentEditable(folder)) return;
        contentPack = folder;
        contentImport = request;
        Intent pick = request == IMPORT_CHEATS
                ? new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                : new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(pick, request);
        } catch (android.content.ActivityNotFoundException error) {
            contentPack = null;
            Popups.warning(this, "Could not open the picker: " + error.getMessage(), null);
        }
    }

    private void finishContentImport(int request, Uri uri) {
        File folder = contentPack;
        contentPack = null;
        if (folder == null || uri == null || !contentEditable(folder)) return;
        try {
            if (request == IMPORT_CHEATS) {
                byte[] bytes;
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) throw new IOException("could not open the cheat file");
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    byte[] chunk = new byte[8192];
                    for (int count; (count = input.read(chunk)) != -1; ) {
                        if (output.size() + count > 8 * 1024 * 1024) {
                            throw new IOException("cheat file is too large");
                        }
                        output.write(chunk, 0, count);
                    }
                    bytes = output.toByteArray();
                }
                List<ContentFiles.Cheat> have = ContentFiles.cheats(folder);
                int added = ContentFiles.merge(have, ContentFiles.parse(new String(bytes, StandardCharsets.UTF_8)));
                ContentFiles.save(folder, have);
                Popups.success(this, added == 0 ? "No new cheats" : added + " cheats added", null);
                showGameContentPage(folder);
            } else {
                File source = FolderSelection.fromTree(this, uri);
                if (request == IMPORT_MOD) {
                    importMods(folder, source);
                    showGameContentPage(folder);
                } else {
                    textureUnread.remove(folder.getName());
                    TextureQueue.Kind kind = ContentFiles.texturePackPresent(folder)
                            ? TextureQueue.Kind.REPLACE : TextureQueue.Kind.IMPORT;
                    enqueueTexture(folder, kind, source);
                }
            }
        } catch (IOException error) {
            Popups.warning(this, "Could not import: " + error.getMessage(), null);
        }
    }

    private void importMods(File pack, File source) throws IOException {
        File mods = ContentFiles.modsDir(pack);
        if (!mods.isDirectory() && !mods.mkdirs()) throw new IOException("could not create the mods folder");
        if (ContentFiles.looksLikeMod(source)) {
            copyTree(source, new File(mods, source.getName()));
            if (ContentFiles.matchedByName(source, pack.getName())) {
                Popups.warning(this, "Imported " + source.getName()
                        + ". It has no title ID for this game, so it is matched by folder name", null);
            } else {
                Popups.success(this, "Imported " + source.getName(), null);
            }
            return;
        }
        File[] children = source.listFiles();
        int added = 0;
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory() && ContentFiles.looksLikeMod(child)) {
                    copyTree(child, new File(mods, child.getName()));
                    added++;
                }
            }
        }
        if (added == 0) throw new IOException("that folder has no romfs folder, code.ips, or code.bps");
        int unnamed = 0;
        for (ContentFiles.Mod mod : ContentFiles.mods(pack)) {
            if (ContentFiles.matchedByName(mod.folder, pack.getName())) unnamed++;
        }
        if (unnamed > 0) {
            Popups.warning(this, added + " mods imported. " + unnamed
                    + " have no title ID for this game and are matched by folder name", null);
        } else {
            Popups.success(this, added + " mods imported", null);
        }
    }

    private static void copyTree(File from, File to) throws IOException {
        if (from.isDirectory()) {
            if (!to.isDirectory() && !to.mkdirs()) throw new IOException("could not create " + to.getName());
            File[] children = from.listFiles();
            if (children == null) return;
            for (File child : children) copyTree(child, new File(to, child.getName()));
        } else {
            File parent = to.getParentFile();
            if (parent != null) parent.mkdirs();
            try (InputStream input = new FileInputStream(from)) {
                copyFile(input, to);
            }
        }
    }

    private boolean saveAllowed() {
        if (storageMoveActive) {
            Popups.warning(this, "Wait for the game storage copy to finish", "wait-storage-copy");
            return false;
        }
        if (saveFlowActive) {
            Popups.warning(this, "Finish the current save operation first", null);
            return false;
        }
        if (gameIsRunning()) {
            Popups.warning(this, "Close the running game before managing its save", "close-game-save");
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
        return saveDirectory(folder);
    }

    private void chooseSaveExportFormat(File folder) {
        if (!saveAllowed()) {
            return;
        }
        final String[] labels = {
                GameSavesCatalog.EXPORT_APRICOT,
                GameSavesCatalog.EXPORT_CITRA
        };
        PocketUi.dialog(this)
                .setTitle("Export save as")
                .setItems(labels, (dialog, which) -> {
                    SaveInterop.Kind kind = which == 1
                            ? SaveInterop.Kind.CITRA_AZAHAR
                            : SaveInterop.Kind.APRICOT_NATIVE;
                    startSaveExport(folder, kind);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startSaveExport(File folder, SaveInterop.Kind kind) {
        if (!saveAllowed()) {
            return;
        }
        try {
            File save = checkedSaveDirectory(folder);
            if (!save.isDirectory()) {
                throw new IOException("there is no savedata to export");
            }
            saveFlowGame = folder;
            saveFlowExportKind = kind;
            saveFlowActive = true;
            Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/zip")
                    .putExtra(Intent.EXTRA_TITLE,
                            SaveInterop.exportFileName(kind, SaveArchive.titleId(folder)));
            startActivityForResult(create, SAVE_EXPORT);
        } catch (IOException | android.content.ActivityNotFoundException error) {
            cancelSaveFlow();
            Popups.warning(this, "Could not start save export: " + error.getMessage(), null);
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
                    .setType("*/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(open, SAVE_IMPORT);
        } catch (IOException | android.content.ActivityNotFoundException error) {
            cancelSaveFlow();
            Popups.warning(this, "Could not start save import: " + error.getMessage(), null);
        }
    }

    private void confirmSaveImport(Uri uri, File folder) {
        // Identify without cancelSaveFlow: the spool must survive until confirm/restore.
        inBackground("Reading save", progress -> {
            try {
                if (gameIsRunning()) {
                    throw new IOException("close the running game before restoring its save");
                }
                checkedSaveDirectory(folder);
                File spoolDir = new File(getFilesDir(), "save-import-spool");
                if (!spoolDir.exists() && !spoolDir.mkdirs()) {
                    throw new IOException("could not prepare save import staging");
                }
                File spool = new File(spoolDir, "import-" + SaveArchive.titleId(folder) + "-"
                        + System.currentTimeMillis() + ".bin");
                try (InputStream input = getContentResolver().openInputStream(uri);
                        OutputStream output = new FileOutputStream(spool)) {
                    if (input == null) {
                        throw new IOException("could not open the selected archive");
                    }
                    byte[] buffer = new byte[32768];
                    long total = 0;
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        total += read;
                        if (total > 2L * 1024 * 1024 * 1024) {
                            throw new IOException("save archive is too large");
                        }
                        output.write(buffer, 0, read);
                    }
                    output.flush();
                }
                SaveInterop.Detection detected = SaveInterop.identify(spool);
                if (detected.kind == SaveInterop.Kind.DISA_RAW
                        || detected.kind == SaveInterop.Kind.UNKNOWN) {
                    //noinspection ResultOfMethodCallIgnored
                    spool.delete();
                    throw new IOException(detected.detail != null
                            ? detected.detail
                            : "unrecognized save backup");
                }
                saveFlowImportSpool = spool;
                final SaveInterop.Detection shown = detected;
                runOnUiThread(() -> showSaveImportConfirm(folder, shown));
                return null;
            } catch (IOException error) {
                runOnUiThread(this::cancelSaveFlow);
                throw error;
            }
        });
    }

    private void showSaveImportConfirm(File folder, SaveInterop.Detection detected) {
        if (saveFlowImportSpool == null || !saveFlowImportSpool.isFile()) {
            cancelSaveFlow();
            Popups.warning(this, "The imported save could not be prepared", null);
            return;
        }
        String checkpointNote = detected.kind == SaveInterop.Kind.CHECKPOINT
                ? " Checkpoint-style ZIPs are assumed to belong to this game."
                : "";
        PocketUi.dialog(this)
                .setTitle("Restore save?")
                .setMessage("Detected " + detected.detail + ". Replace only data/user/savedata/"
                        + folder.getName() + " with this backup? The current save is backed up inside "
                        + "Apricot Native first." + checkpointNote)
                .setPositiveButton("Back up and restore", (dialog, which) -> runSaveWork("Restoring save", progress -> {
                    if (gameIsRunning()) {
                        throw new IOException("close the running game before restoring its save");
                    }
                    checkedSaveDirectory(folder);
                    File spool = saveFlowImportSpool;
                    if (spool == null || !spool.isFile()) {
                        throw new IOException("the imported save is no longer available");
                    }
                    try {
                        File backup = SaveArchive.restoreFile(spool, folder, saveDirectory(folder), getFilesDir());
                        return backup == null
                                ? "Save restored (" + detected.kind.label + ")"
                                : "Save restored (" + detected.kind.label
                                        + "). Safety backup kept in Apricot Native.";
                    } finally {
                        //noinspection ResultOfMethodCallIgnored
                        spool.delete();
                        saveFlowImportSpool = null;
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
        PocketUi.dialog(this)
                .setTitle("Restore safety backup?")
                .setMessage("Replace this game's current savedata with the last safety backup? "
                        + "The current save will first be backed up too.")
                .setPositiveButton("Back up and restore", (dialog, which) -> runSaveWork("Restoring save", progress -> {
                    if (gameIsRunning()) {
                        throw new IOException("close the running game before restoring its save");
                    }
                    checkedSaveDirectory(folder);
                    SaveArchive.restoreBackup(backup, folder, saveDirectory(folder), getFilesDir());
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
                Popups.warning(this, "There is no save to delete", "no-save-delete");
                return;
            }
            saveFlowGame = folder;
            saveFlowActive = true;
            PocketUi.dialog(this)
                    .setTitle("Delete save?")
                    .setMessage("Delete only this game's selected savedata folder? "
                            + "A safety backup is made first and can be restored from Saves. "
                            + "Logs and other data are not changed.")
                    .setPositiveButton("Back up and delete", (dialog, which) -> runSaveWork("Deleting save", progress -> {
                        if (gameIsRunning()) {
                            throw new IOException("close the running game before deleting its save");
                        }
                        checkedSaveDirectory(folder);
                        SaveArchive.delete(folder, saveDirectory(folder), getFilesDir());
                        return "Save deleted. Its safety backup is available under Saves.";
                    }))
                    .setNegativeButton("Cancel", (dialog, which) -> cancelSaveFlow())
                    .setOnCancelListener(dialog -> cancelSaveFlow())
                    .show();
        } catch (IOException error) {
            Popups.warning(this, "Could not locate this game's save: " + error.getMessage(), null);
        }
    }

    private void runSaveWork(String title, Work work) {
        if (gameIsRunning()) {
            cancelSaveFlow();
            Popups.warning(this, "Close the running game before managing its save", "close-game-save");
            return;
        }
        final File refreshFolder = saveFlowGame;
        inBackground(title, progress -> {
            try {
                if (gameIsRunning()) {
                    throw new IOException("close the running game before managing its save");
                }
                return work.run(progress);
            } catch (RuntimeException error) {
                throw new IOException("the document provider or save operation failed: " + error.getMessage(), error);
            } finally {
                cancelSaveFlow();
            }
        }, () -> {
            if (gameSavesPageVisible && refreshFolder != null
                    && refreshFolder.equals(activeGamePageFolder)) {
                showGameSavesPage(refreshFolder);
            }
        });
    }

    private void cancelSaveFlow() {
        saveFlowActive = false;
        saveFlowGame = null;
        saveFlowExportKind = SaveInterop.Kind.APRICOT_NATIVE;
        if (saveFlowImportSpool != null) {
            //noinspection ResultOfMethodCallIgnored
            saveFlowImportSpool.delete();
            saveFlowImportSpool = null;
        }
    }

    /**
     * a game: the one held in the background brought back, another started
     * once that one is ended, after asking.
     */
    private void play(File folder) {
        if (storageMoveActive) {
            Popups.warning(this, "Wait for the game storage copy to finish", "wait-storage-copy");
            return;
        }
        if (folder != null && TextureQueue.shared().busyFor(folder.getName())) {
            Popups.warning(this, "Wait for this game's texture job to finish", null);
            return;
        }
        if (!"download-play".equals(folder.getName()) && !isCanonicalLocation(folder)) {
            Popups.warning(this, "This is an older copy. Make the game's remembered folder available before playing it.", null);
            return;
        }
        if (!"download-play".equals(folder.getName()) && !new File(folder, "game.3ds").isFile()) {
            Popups.warning(this, "Game files are unavailable. Check All files access and mount the selected storage.", null);
            return;
        }
        if (saveFlowActive) {
            Popups.warning(this, "Finish managing the save before playing", "finish-save-flow");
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
        } else if (running == null && !GameRunMarker.isActive(getFilesDir())) {
            android.os.Process.killProcess(pid);
            playAgain(folder);
        } else {
            String other = running == null ? "Another game"
                    : "touch-editor".equals(running) ? "The touch controls editor"
                    : name(new File(running));
            PocketUi.dialog(this)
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

    private boolean gameIsRunning() {
        return gameProcess() != 0 && GameRunMarker.isActive(getFilesDir());
    }

    /**
     * the game in a task of its own on the main display, wherever the
     * launcher was opened, its second screen going on the other one: Cocoon
     * opens apps on the Thor's bottom display. Fresh, any task left from a
     * game before is cleared, else the one held in the background comes back.
     */
    private void start(File folder, boolean fresh) {
        final File save;
        if (GameStartPolicy.requiresSaveDirectory(folder)) {
            try {
                save = saveDirectory(folder);
            } catch (IOException error) {
                Popups.warning(this, "Could not locate this game's save: " + error.getMessage(), null);
                return;
            }
        } else {
            save = null;
        }
        Intent intent = new Intent(this, Game.class);
        intent.putExtra("game", folder.getAbsolutePath());
        intent.putExtra("panel_pad", ControllerPrefs.panelPad(this));
        intent.putExtra("quick_key", ControllerPrefs.quickKey(this));
        intent.putExtra("gyro_source", ControllerPrefs.gyroSource(this));
        if (save != null) intent.putExtra("save", save.getPath());
        File shaderData = shaderDataDirectory(folder);
        if (shaderData != null) {
            try {
                if (!shaderData.isDirectory() && !shaderData.mkdirs()) {
                    throw new IOException("could not create the selected build-data folder");
                }
                File oldManifest = new File(new File(folder, "data"), "shaders.txt");
                File newManifest = new File(shaderData, "shaders.txt");
                if (!newManifest.exists() && oldManifest.isFile()) {
                    java.nio.file.Files.copy(oldManifest.toPath(), newManifest.toPath());
                }
            } catch (IOException error) {
                Popups.warning(this, "Could not prepare shader data: " + error.getMessage(), null);
                return;
            }
            intent.putExtra("shader_data", shaderData.getPath());
        }
        intent.putExtra("orientation", prefs().getString("orientation", "auto"));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | (fresh ? Intent.FLAG_ACTIVITY_CLEAR_TASK : 0));
        ActivityOptions options = ActivityOptions.makeBasic();
        options.setLaunchDisplayId(Display.DEFAULT_DISPLAY);
        // Peanuts: BottomScreen stays hidden until Companion.tell → handOff.
        // Apricot: dismiss so :game SecondScreen can take Screen-2 (see releaseForGame).
        if (launcherSecondDisplay != null) {
            launcherSecondDisplay.releaseForGame();
        }
        startActivity(intent, options.toBundle());
        RecentGames.recordLaunch(this, folder, name(folder));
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

    // ---- library folder

    private void libraryFolderAction() {
        if (storageMoveActive) {
            Popups.warning(this, "Wait for the game storage copy to finish", "wait-storage-copy");
            return;
        }
        if (configuredGameRoot() == null) {
            requestFolderSelection("game_root", null);
            return;
        }
        refresh();
        Popups.info(this, games.size() + " games in library", null);
    }

    private static Intent openable() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("*/*");
        return pick;
    }

    private TextView text(String words, int sp, int color) {
        return text(this, words, sp, color);
    }

    private TextView text(Context context, String words, int sp, int color) {
        TextView view = new TextView(context);
        view.setText(words);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setPadding(0, dp(context, PocketUi.SPACE_1), 0, dp(context, PocketUi.SPACE_1));
        return view;
    }

    // ---- building games on the phone

    private static final int PROGRESS = 1, GAME_DONE = 2, FINISHED = 3;
    private static final long BUILDER_START_GRACE_MS = 30_000;
    private static final long BUILDER_MISSING_GRACE_MS = 5_000;
    private final Handler builderWatchHandler = new Handler(Looper.getMainLooper());
    private final Runnable builderWatch = this::checkBuilderProcess;
    /** how many files a build compiles at once, from the phone check. */
    private int buildJobs = 1;
    private boolean building;
    private boolean buildProcessFailure;
    private long builderRunStartedAtMs;
    private long builderRunStartedElapsedMs;
    private long builderMissingSinceElapsedMs;
    private String pendingBuilderFailureMessage = "";
    /** Active build job entries (usually one pack from Manage / game page). */
    private final List<File> buildQueue = new ArrayList<>();
    private String buildCurrentStatus = "";
    private String buildTotalStatus = "";
    private String buildProgressNote = "";
    private String buildFailures = "";
    private int buildCurrentProgress;
    private int buildTotalProgress;
    private boolean buildCurrentIndeterminate;
    /**
     * Keys for the games currently handed to Builder: library title IDs, or
     * {@code dump:<absolute path>} for loose originals. Index matches Builder’s
     * queue so live progress can mark the active card.
     */
    private final List<String> buildTargetKeys = new ArrayList<>();
    private final Set<String> removedBuildTargetKeys = new HashSet<>();
    private final Set<String> pendingBuildQueueRemovals = new HashSet<>();
    private int buildActiveIndex = -1;
    private int buildCurrentStage = -1;
    private int buildCurrentStagePercent = -1;
    private long buildStartedAtMs;
    /**
     * Loose dumps successfully handed to Builder this run; after FINISHED + settle,
     * offer deleting them (Peanuts Free up space).
     */
    private final List<File> dumpsBuiltThisRun = new ArrayList<>();

    /** True when this pack was built with a different Apricot Native than the one installed. */
    private boolean gameNeedsAppUpdate(File folder) {
        if (folder == null || !new File(folder, "game.3ds").isFile()) return false;
        String built = builtWith(folder);
        return !built.isEmpty() && !version().equals(built);
    }

    /** Value line for the per-game App version setting (Build area). */
    private String gameUpdateStatus(File folder) {
        String built = builtWith(folder);
        if (built.isEmpty()) {
            return LibraryReadiness.ready(folder, codeFor(folder.getName()))
                    ? "Build version not recorded. Rebuild to stamp this Apricot Native."
                    : "Not built yet — use Build below.";
        }
        if (version().equals(built)) {
            return "Up to date · Apricot Native " + built;
        }
        return "Rebuild available · built with Apricot Native " + built
                + ". Tap to rebuild with " + version() + ".";
    }

    /** the version of Apricot Native that built a game here, empty when it wasn't noted. */
    private static String builtWith(File folder) {
        try {
            return new String(readAll(new File(folder, "built.txt")), StandardCharsets.UTF_8).trim();
        } catch (IOException error) {
            return "";
        }
    }

    /** the ticked games built one after another by Builder, in its own process, its progress coming back here. */
    private void startBuilds() {
        BuildTrace.mark(this, "startBuilds queue=" + buildQueue.size()
                + " notifyPerm=" + (Build.VERSION.SDK_INT < 33 ? "n/a"
                : (checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        == android.content.pm.PackageManager.PERMISSION_GRANTED ? "granted" : "denied")));
        if (storageMoveActive) {
            BuildTrace.mark(this, "startBuilds abort: storage move");
            Popups.warning(this, "Wait for the game storage copy to finish", "wait-storage-copy");
            return;
        }
        for (File entry : buildQueue) {
            if (entry != null && TextureQueue.shared().busyFor(entry.getName())) {
                Popups.warning(this, "Wait for " + name(entry) + "'s texture job to finish", null);
                return;
            }
        }
        ArrayList<String> uris = new ArrayList<>(), names = new ArrayList<>(), shaderDirs = new ArrayList<>();
        ArrayList<String> keys = new ArrayList<>();
        int cia = 0;
        for (File entry : buildQueue) {
            if (GameLibraryScan.looksLikeGameFolder(entry)) {
                uris.add(Uri.fromFile(new File(entry, "game.3ds")).toString());
                names.add(name(entry));
                keys.add(entry.getName());
                File shaderData = shaderDataDirectory(entry);
                shaderDirs.add(shaderData == null ? "" : shaderData.getPath());
            } else {
                uris.add(Uri.fromFile(entry).toString());
                names.add(entry.getName());
                keys.add(dumpBuildKey(entry));
                shaderDirs.add("");
                String lower = entry.getName().toLowerCase(Locale.ROOT);
                if (lower.endsWith(".zcia") || (lower.endsWith(".cia") && encrypted(entry))) cia++;
            }
        }
        if (uris.isEmpty()) {
            BuildTrace.mark(this, "startBuilds abort: empty uris");
            Popups.warning(this, "Nothing to build", "nothing-to-build");
            return;
        }
        if (cia > 0 && !keysFile().isFile()) {
            BuildTrace.mark(this, "startBuilds abort: cia without keys");
            PocketUi.dialog(this).setTitle("Console keys needed")
                    .setMessage(cia + (cia == 1 ? " of these is an encrypted .cia" : " of these are encrypted .cia files")
                            + ", which can't be built without your console's keys. Add them under Settings > 3DS system > Console keys. A decrypted .cia builds without them.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        File gameRoot;
        try {
            gameRoot = selectedGames();
        } catch (IOException error) {
            BuildTrace.mark(this, "startBuilds abort: games unavailable", error);
            PocketUi.dialog(this).setTitle("Game storage unavailable")
                    .setMessage(error.getMessage()).setPositiveButton("OK", null).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            BuildTrace.mark(this, "startBuilds requesting POST_NOTIFICATIONS");
            requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 0);
        }
        Intent build = new Intent(this, Builder.class)
                .putStringArrayListExtra("roms", uris)
                .putStringArrayListExtra("names", names)
                .putStringArrayListExtra("shader_dirs", shaderDirs)
                .putStringArrayListExtra(Builder.EXTRA_QUEUE_KEYS, keys)
                .putExtra("keys", keysFile().isFile() ? keysFile().getPath() : null)
                .putExtra("build_root", prefs().getString(FolderLocations.BUILD_ROOT, ""))
                .putExtra("jobs", buildJobs)
                .putExtra("precache", prefs().getBoolean("build_precache", true))
                .putExtra("games", gameRoot.getPath())
                .putExtra("receiver", progress)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        BuildTrace.mark(this, "startForegroundService begin roms=" + uris.size()
                + " games=" + gameRoot.getPath()
                + " first=" + (uris.isEmpty() ? "-" : uris.get(0)));
        try {
            startForegroundService(build);
            BuildTrace.mark(this, "startForegroundService returned");
        } catch (RuntimeException error) {
            BuildTrace.mark(this, "startForegroundService threw", error);
            Popups.warning(this, "Could not start the builder: " + error.getMessage(), null);
            return;
        }
        building = true;
        buildProcessFailure = false;
        syncKeepScreenOnForBuild();
        buildTargetKeys.clear();
        buildTargetKeys.addAll(keys);
        removedBuildTargetKeys.clear();
        pendingBuildQueueRemovals.clear();
        dumpsBuiltThisRun.clear();
        buildActiveIndex = keys.isEmpty() ? -1 : 0;
        buildFailures = "";
        buildCurrentStatus = "Starting...";
        buildCurrentProgress = 0;
        buildCurrentIndeterminate = true;
        buildTotalStatus = names.size() > 1 ? "All " + names.size() + " games" : "";
        buildTotalProgress = 0;
        buildProgressNote = "";
        buildCurrentStage = BuildSteps.PREPARING;
        buildCurrentStagePercent = -1;
        buildStartedAtMs = System.currentTimeMillis();
        startBuilderWatch();
        libraryFilter = LibraryReadiness.FILTER_BUILDING;
        updateGameList();
        if (gameOverviewVisible) {
            renderGameOverview();
        }
        if (buildsPageVisible && buildsPage != null) {
            buildsPage.render();
        }
        updateLauncherSecondDisplay();
    }

    /** Keep the main (and with the second panel, both) displays awake while building. */
    private void syncKeepScreenOnForBuild() {
        boolean keep = building || busyBuilding();
        if (getWindow() == null) {
            return;
        }
        if (keep) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    /** what Builder says as it goes: a game's progress, a game done, the queue done. */
    private final ResultReceiver progress = new ResultReceiver(new Handler(Looper.getMainLooper())) {
        @Override
        protected void onReceiveResult(int code, Bundle data) {
            int index = data.getInt("index"), count = data.getInt("count");
            String name = data.getString("name", "");
            if (code == PROGRESS) {
                int done = data.getInt("done"), of = data.getInt("of");
                buildActiveIndex = index;
                int position = data.getInt("position", buildLogicalPosition(index));
                buildCurrentStatus = buildPaused ? "Paused"
                        : "Building " + name
                        + (count > 1 ? " (" + position + " of " + count + ")" : "");
                buildCurrentIndeterminate = of == 0;
                if (of > 0) {
                    buildCurrentProgress = done * 1000 / of;
                }
                buildTotalProgress = (int) ((position - 1
                        + (of > 0 ? (double) done / of : 0)) * 1000 / Math.max(1, count));
                buildTotalStatus = count > 1 ? (position - 1) + " of " + count + " games done" : "";
                if (data.getString("note") != null) {
                    buildProgressNote = data.getString("note");
                }
                if (data.containsKey("stage")) {
                    buildCurrentStage = data.getInt("stage", buildCurrentStage);
                } else if (buildProgressNote != null && !buildProgressNote.isEmpty()) {
                    buildCurrentStage = BuildSteps.stageFromNote(buildProgressNote);
                }
                buildCurrentStagePercent = data.containsKey("stagePercent")
                        ? data.getInt("stagePercent", -1)
                        : (of > 0 ? Math.max(0, Math.min(100, done * 100 / of)) : -1);
                if (buildStartedAtMs <= 0) {
                    buildStartedAtMs = System.currentTimeMillis();
                }
                publishLiveBuildProgress(false);
            } else if (code == GAME_DONE) {
                String error = data.getString("error");
                String warning = data.getString("warning");
                BuildTrace.mark(Launcher.this, "progress GAME_DONE name=" + name
                        + " error=" + (error == null ? "none" : error)
                        + " warning=" + (warning == null || warning.isEmpty() ? "none" : warning));
                File dumpSource = null;
                if (error == null && index >= 0 && index < buildTargetKeys.size()) {
                    String key = buildTargetKeys.get(index);
                    if (isDumpId(key)) {
                        dumpSource = new File(key.substring("dump:".length()));
                        if (dumpSource.isFile()) {
                            dumpsBuiltThisRun.add(dumpSource);
                        } else {
                            dumpSource = null;
                        }
                    }
                }
                if (error != null) {
                    buildFailures += name + ": " + error + "\n";
                    Popups.warning(Launcher.this, "Build stopped".equals(error)
                            ? name + " was stopped. Waiting games stay in the queue."
                            : name + " failed to build. See Builds > History for details.", null);
                } else if (warning != null && !warning.isEmpty()) {
                    buildFailures += name + " (warning): " + warning + "\n";
                    buildProgressNote = warning;
                    Popups.info(Launcher.this, name + ": " + warning, null);
                }
                String doneId = index >= 0 && index < buildTargetKeys.size()
                        ? buildTargetKeys.get(index) : "";
                BuildHistory.add(Launcher.this, new BuildHistory.Record(
                        doneId, name,
                        error == null ? BuildHistory.OK : BuildHistory.FAIL,
                        error != null ? error : (warning == null ? "" : warning),
                        buildCurrentStage, liveBuildPercent(),
                        System.currentTimeMillis(),
                        data.getString("log", "")));
                buildActiveIndex = nextBuildTargetIndex(index + 1);
                buildCurrentStage = -1;
                buildCurrentStagePercent = -1;
                buildStartedAtMs = System.currentTimeMillis();
                takeBuiltQuietly(dumpSource);
                requestStorageUsageRefresh();
                publishLiveBuildProgress(true, Collections.singletonList(doneId));
            } else if (code == FINISHED) {
                BuildTrace.mark(Launcher.this, "progress FINISHED built=" + data.getInt("built")
                        + " of " + count);
                stopBuilderWatch();
                building = false;
                buildPaused = false;
                buildProcessFailure = false;
                syncKeepScreenOnForBuild();
                int built = data.getInt("built");
                buildCurrentIndeterminate = false;
                buildCurrentProgress = 1000;
                buildTotalProgress = 1000;
                buildCurrentStatus = built == count
                        ? (count == 1 ? "Built. " : "All " + count + " built. ") + "Back to games to play."
                        : "Built " + built + " of " + count + ".";
                buildTotalStatus = "";
                if (!buildFailures.isEmpty() && built < count) {
                    buildProgressNote = "The build's log is build.log beside the games.";
                } else if (!buildFailures.isEmpty() && buildFailures.contains("(warning)")) {
                    // Soft update/DLC bake warning — keep it on the cover after success.
                    buildProgressNote = buildFailures.trim();
                } else if (!buildFailures.isEmpty()) {
                    buildProgressNote = "The build's log is build.log beside the games.";
                } else {
                    buildProgressNote = "";
                }
                List<File> offerDumps = new ArrayList<>(dumpsBuiltThisRun);
                dumpsBuiltThisRun.clear();
                List<String> finishedBuildKeys = new ArrayList<>(buildTargetKeys);
                buildTargetKeys.clear();
                removedBuildTargetKeys.clear();
                pendingBuildQueueRemovals.clear();
                buildActiveIndex = -1;
                buildCurrentStage = -1;
                buildCurrentStagePercent = -1;
                buildStartedAtMs = 0;
                requestStorageUsageRefresh();
                publishLiveBuildProgress(true, finishedBuildKeys);
                if (built > 0 && !offerDumps.isEmpty()) {
                    scheduleFreeUpOffer(offerDumps);
                }
            } else if (code == Builder.QUEUE_REMOVED) {
                String key = data.getString(Builder.EXTRA_QUEUE_KEY, "");
                pendingBuildQueueRemovals.remove(key);
                if (!key.isEmpty() && removedBuildTargetKeys.add(key)) {
                    int removedIndex = buildTargetIndex(key);
                    if (buildActiveIndex == removedIndex) {
                        buildActiveIndex = nextBuildTargetIndex(removedIndex + 1);
                    }
                }
                updateGameList();
                if (buildsPageVisible && buildsPage != null) buildsPage.render();
                updateLauncherSecondDisplay();
            } else if (code == Builder.QUEUE_REORDERED) {
                ArrayList<String> order = data.getStringArrayList(Builder.EXTRA_QUEUE_KEYS);
                if (order != null && !order.isEmpty()) {
                    String active = activeBuildLibraryId();
                    buildTargetKeys.clear();
                    buildTargetKeys.addAll(order);
                    buildActiveIndex = active == null ? buildActiveIndex : buildTargetIndex(active);
                }
                updateGameList();
                if (buildsPageVisible && buildsPage != null) buildsPage.render();
                updateLauncherSecondDisplay();
            } else if (code == Builder.QUEUE_REORDER_REJECTED) {
                Popups.info(Launcher.this, "That game cannot move in the queue now", null);
            } else if (code == Builder.QUEUE_PAUSED) {
                buildPaused = true;
                buildCurrentStatus = "Paused";
                if (buildsPageVisible && buildsPage != null) buildsPage.render();
                updateLauncherSecondDisplay();
            } else if (code == Builder.QUEUE_RESUMED) {
                buildPaused = false;
                if (buildsPageVisible && buildsPage != null) buildsPage.render();
                updateLauncherSecondDisplay();
            } else if (code == Builder.QUEUE_REMOVE_REJECTED) {
                String key = data.getString(Builder.EXTRA_QUEUE_KEY, "");
                pendingBuildQueueRemovals.remove(key);
                if (!key.isEmpty()) {
                    Popups.warning(Launcher.this,
                            "That build is already running or no longer waiting", null);
                }
                if (buildsPageVisible && buildsPage != null) buildsPage.render();
            } else {
                updateLauncherSecondDisplay();
            }
        }
    };

    /**
     * Push Builder progress into library cards, game page, and second screen.
     * Live ticks update existing views in place (Peanuts {@code updateBuildCard});
     * a full {@link #updateGameList()} rebuild only when the set of cards changes —
     * otherwise covers flash as {@link PocketUi#enter} re-runs on every percent tick.
     */
    private void publishLiveBuildProgress(boolean structureChanged) {
        publishLiveBuildProgress(structureChanged, Collections.emptyList());
    }

    private void publishLiveBuildProgress(boolean structureChanged,
            List<String> changedBuildKeys) {
        if (libraryPage == null || structureChanged || !isBuildProgressVisible()) {
            updateGameList();
        } else {
            String activeId = activeBuildLibraryId();
            int percent = liveBuildPercent();
            String statusLabel = percent >= 0
                    ? PocketUi.joined("Building", percent + " %")
                    : (buildCurrentStatus.isEmpty() ? "Building" : buildCurrentStatus);
            String detail = !buildProgressNote.isEmpty() ? buildProgressNote : buildCurrentStatus;
            libraryPage.updateLiveProgress(pinnedBuildProgress(), activeId, percent,
                    buildCurrentIndeterminate, statusLabel, detail, buildingCountLabel());
        }
        boolean onBuildArea = gameSettingsPageVisible && activeGamePageFolder != null
                && GamePage.AREA_BUILD.equals(activeGameSettingsArea);
        if (gameOverviewVisible || onBuildArea) {
            String pageGameId = activeGamePageFolder == null
                    ? null : activeGamePageFolder.getName();
            if (BuildQueuePolicy.pageTargetChanged(
                    structureChanged, pageGameId, changedBuildKeys)) {
                if (gameOverviewVisible) {
                    renderGameOverview();
                } else {
                    showGameBuildPage(activeGamePageFolder);
                }
            } else {
                updateGameOverviewBuildProgress();
            }
        }
        syncScreensOffUi();
        if (buildsPageVisible && buildsPage != null) {
            if (structureChanged || buildsPage.live()) {
                buildsPage.render();
            }
        }
        updateLauncherSecondDisplay();
    }

    /** In-place game-page build strip / status (avoids re-decoding the cover every tick). */
    private void updateGameOverviewBuildProgress() {
        File folder = activeGamePageFolder;
        if (folder == null || devicePage == null) return;
        boolean buildingGame = isLibraryGameBuilding(folder.getName());
        if (!buildingGame) {
            return;
        }
        int livePercent = isActiveBuildTarget(folder.getName()) ? liveBuildPercent() : -1;
        String launchStatus = livePercent >= 0
                ? PocketUi.joined("Building", livePercent + " %")
                : (buildCurrentStatus.isEmpty() ? "Building…" : buildCurrentStatus);
        String detail = !buildProgressNote.isEmpty() ? buildProgressNote : buildCurrentStatus;
        if (!GamePage.updateLiveBuild(devicePage, launchStatus, detail, livePercent,
                buildCurrentIndeterminate || livePercent < 0)) {
            renderGameOverview();
        }
    }

    private static String dumpBuildKey(File entry) {
        return "dump:" + entry.getAbsolutePath();
    }

    private boolean isBuildProgressVisible() {
        return building || busyBuilding() || !buildTargetKeys.isEmpty();
    }

    private boolean isLibraryGameBuilding(String titleId) {
        int place = buildTargetIndex(titleId);
        return place >= 0 && place >= buildActiveIndex && building;
    }

    private boolean isActiveBuildTarget(String titleId) {
        int place = buildTargetIndex(titleId);
        return place >= 0 && place == buildActiveIndex && building;
    }

    private int buildTargetIndex(String titleId) {
        if (titleId == null) return -1;
        for (int i = 0; i < buildTargetKeys.size(); i++) {
            if (titleId.equals(buildTargetKeys.get(i))) return i;
        }
        return -1;
    }

    private String activeBuildLibraryId() {
        if (!building || buildActiveIndex < 0 || buildActiveIndex >= buildTargetKeys.size()) {
            return null;
        }
        return buildTargetKeys.get(buildActiveIndex);
    }

    private int buildQueuePlace(String titleId) {
        int place = buildTargetIndex(titleId);
        if (place < 0 || removedBuildTargetKeys.contains(titleId)) return -1;
        return buildLogicalPosition(place);
    }

    private int buildLogicalPosition(int index) {
        return BuildQueuePolicy.position(buildTargetKeys, removedBuildTargetKeys, index);
    }

    private int remainingBuildCount() {
        return BuildQueuePolicy.remaining(buildTargetKeys, removedBuildTargetKeys);
    }

    private int nextBuildTargetIndex(int start) {
        return BuildQueuePolicy.next(buildTargetKeys, removedBuildTargetKeys, start);
    }

    private int liveBuildPercent() {
        if (buildProcessFailure) return -1;
        if (buildCurrentIndeterminate) return -1;
        return Math.max(0, Math.min(100, buildCurrentProgress / 10));
    }

    private String buildingCountLabel() {
        if (buildProcessFailure) return "Build stopped";
        int n = remainingBuildCount();
        if (n <= 0) {
            return busyBuilding() ? "Building in the background" : "Nothing building";
        }
        if (n == 1) {
            int percent = liveBuildPercent();
            return percent >= 0 ? "Building · " + percent + " %" : "Building 1 game";
        }
        int active = buildLogicalPosition(buildActiveIndex);
        return "Building " + active + " of " + n;
    }

    private LibraryPage.BuildProgress pinnedBuildProgress() {
        if (!isBuildProgressVisible()) return null;
        String title = "Building";
        String iconPath = null;
        String activeId = activeBuildLibraryId();
        if (activeId != null) {
            if (isDumpId(activeId)) {
                File dump = findDump(activeId);
                title = dump != null ? dumpTitle(dump)
                        : new File(activeId.substring("dump:".length())).getName();
            } else {
                File folder = findGame(activeId);
                if (folder != null) {
                    title = name(folder);
                    iconPath = new File(folder, "icon.png").getPath();
                }
            }
        } else if (!buildCurrentStatus.isEmpty()) {
            title = buildCurrentStatus;
        }
        int percent = liveBuildPercent();
        String status = buildCurrentStatus.isEmpty()
                ? (busyBuilding() && !building
                        ? "Building in the background"
                        : "Starting…")
                : buildCurrentStatus;
        String body = !buildProgressNote.isEmpty()
                ? buildProgressNote
                : (buildTargetKeys.size() > 1
                        ? buildTotalStatus.isEmpty()
                                ? (buildActiveIndex + 1) + " of " + buildTargetKeys.size()
                                        + " in the queue."
                                : buildTotalStatus
                        : "Live progress also stays on this card if you leave Build.");
        requestBuildStorageMetadata(activeId);
        BuildProgressStorageMetadata storage = buildStorageMetadata;
        String storageLabel;
        int storagePermille = 0;
        boolean storageAvailable = false;
        if (storage == null) {
            storageLabel = "Checking build output storage…";
        } else if (!storage.error.isEmpty()) {
            storageLabel = "Output storage unavailable: " + storage.error;
        } else if (!storage.currentBuildBytesAvailable) {
            storageLabel = "Build output size unavailable"
                    + (storage.currentBuildError.isEmpty()
                            ? "" : " · " + storage.currentBuildError)
                    + " · free: " + StorageUsage.format(storage.outputVolumeFreeBytes);
        } else {
            storageLabel = "Build output: " + StorageUsage.format(storage.currentBuildBytes)
                    + " used · " + StorageUsage.format(storage.outputVolumeFreeBytes) + " free";
            storagePermille = StorageUsage.usedVsFreePermille(
                    storage.currentBuildBytes, storage.outputVolumeFreeBytes);
            storageAvailable = storagePermille >= 0;
        }
        String percentLabel = percent >= 0 ? percent + " %" : "";
        return new LibraryPage.BuildProgress(title, status, body, percentLabel,
                Math.max(0, percent), !buildProcessFailure
                        && (buildCurrentIndeterminate || percent < 0), iconPath,
                storageLabel, storagePermille, storageAvailable);
    }

    /** Integration hook for progress renderers that want numeric storage metadata. */
    BuildProgressStorageMetadata buildProgressStorageMetadata() {
        return buildStorageMetadata;
    }

    private void requestBuildStorageMetadata(String activeId) {
        File packsRoot = configuredGameRoot();
        File target = packsRoot == null ? null : new File(packsRoot, ".building");
        String key = (activeId == null ? "" : activeId) + "|"
                + (target == null ? "" : target.getAbsolutePath());
        boolean sameRequest = key.equals(buildStorageRequestKey);
        if (!sameRequest) {
            buildStorageRequestKey = key;
            buildStorageMetadata = null;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if (buildStorageScanInFlight
                || (sameRequest && buildStorageMetadata != null
                        && now - buildStorageLastScanElapsedMs < 2500L)) {
            return;
        }
        buildStorageLastScanElapsedMs = now;
        buildStorageScanInFlight = true;
        new Thread(() -> {
            long currentBuildBytes = 0L;
            boolean currentBuildBytesAvailable = false;
            String currentBuildError = "";
            try {
                if (target == null || !target.isDirectory()) {
                    currentBuildError = "build output is not available yet";
                } else if (java.nio.file.Files.isSymbolicLink(target.toPath())) {
                    currentBuildError = "build output is a symbolic link";
                } else {
                    currentBuildBytes = StorageLane.directorySize(target);
                    currentBuildBytesAvailable = true;
                }
            } catch (IOException | SecurityException error) {
                currentBuildError = error.getMessage() == null
                        ? "could not measure build output" : error.getMessage();
            }
            StorageUsage.OutputSpace output = StorageUsage.measureOutput(target, packsRoot,
                    currentBuildBytes, currentBuildBytesAvailable);
            BuildProgressStorageMetadata metadata =
                    new BuildProgressStorageMetadata(output, currentBuildError);
            runOnUiThread(() -> {
                buildStorageScanInFlight = false;
                if (key.equals(buildStorageRequestKey)) {
                    buildStorageMetadata = metadata;
                    if (isBuildProgressVisible()) publishLiveBuildProgress(false);
                } else if (isBuildProgressVisible()) {
                    requestBuildStorageMetadata(activeBuildLibraryId());
                }
            });
        }, "ApricotBuildStorage").start();
    }

    private void startBuilderWatch() {
        buildStorageRequestKey = "";
        buildStorageMetadata = null;
        buildStorageLastScanElapsedMs = 0L;
        builderRunStartedAtMs = System.currentTimeMillis();
        builderRunStartedElapsedMs = android.os.SystemClock.elapsedRealtime();
        builderMissingSinceElapsedMs = 0;
        pendingBuilderFailureMessage = "";
        builderWatchHandler.removeCallbacks(builderWatch);
        builderWatchHandler.postDelayed(builderWatch, 2_000);
    }

    private void stopBuilderWatch() {
        builderWatchHandler.removeCallbacks(builderWatch);
        builderRunStartedAtMs = 0;
        builderRunStartedElapsedMs = 0;
        builderMissingSinceElapsedMs = 0;
    }

    private void checkBuilderProcess() {
        builderWatchHandler.removeCallbacks(builderWatch);
        if (!building || builderRunStartedElapsedMs == 0) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - builderRunStartedElapsedMs < BUILDER_START_GRACE_MS) {
            builderWatchHandler.postDelayed(builderWatch, 2_000);
            return;
        }
        if (busyBuilding()) {
            builderMissingSinceElapsedMs = 0;
        } else if (builderMissingSinceElapsedMs == 0) {
            builderMissingSinceElapsedMs = now;
        } else if (now - builderMissingSinceElapsedMs >= BUILDER_MISSING_GRACE_MS) {
            reportBuilderProcessEnded();
            return;
        }
        builderWatchHandler.postDelayed(builderWatch, 2_000);
    }

    private String builderProcessFailureMessage(long startedAtMs) {
        String processName = getPackageName() + ":builder";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ActivityManager manager = getSystemService(ActivityManager.class);
            List<android.app.ApplicationExitInfo> exits =
                    manager.getHistoricalProcessExitReasons(getPackageName(), 0, 10);
            if (exits != null) {
                for (android.app.ApplicationExitInfo exit : exits) {
                    if (!processName.equals(exit.getProcessName())
                            || exit.getTimestamp() < startedAtMs) {
                        continue;
                    }
                    if (exit.getReason() == android.app.ApplicationExitInfo.REASON_LOW_MEMORY) {
                        return "Android stopped the build to free memory. Close other apps and retry; the compiler now limits parallel work based on available RAM. Any partial details may be in build.log beside the game packs.";
                    }
                    return "The build process ended before reporting completion ("
                            + exitReasonName(exit.getReason())
                            + "). Check build.log beside the game packs for any partial details.";
                }
            }
        }
        return "The build process ended before reporting completion. Check build.log beside the game packs for any partial details.";
    }

    private void reportBuilderProcessEnded() {
        if (!building) return;
        String message = builderProcessFailureMessage(builderRunStartedAtMs);
        BuildTrace.mark(this, "builder process ended unexpectedly: " + message);
        stopBuilderWatch();
        building = false;
        buildProcessFailure = true;
        buildCurrentStatus = "Build stopped";
        buildProgressNote = message;
        buildFailures += message + "\n";
        buildCurrentIndeterminate = false;
        buildTotalStatus = "";
        buildStartedAtMs = 0;
        syncKeepScreenOnForBuild();
        publishLiveBuildProgress(true);
        pendingBuilderFailureMessage = message;
        showPendingBuilderFailure();
    }

    private void showPendingBuilderFailure() {
        if (!launcherResumed || pendingBuilderFailureMessage.isEmpty() || isFinishing()) return;
        String message = pendingBuilderFailureMessage;
        pendingBuilderFailureMessage = "";
        Popups.warning(this, message, "builder-process-ended");
    }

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

    /**
     * whether a .cia needs the console's keys: its first content isn't a plain
     * NCCH. A damaged file is left for the build to name.
     */
    private boolean encrypted(File cia) {
        try (java.io.RandomAccessFile in = new java.io.RandomAccessFile(cia, "r")) {
            int at = 0;
            for (int part : new int[] {0, 2, 3, 4}) {
                in.seek(part * 4L);
                int size = Integer.reverseBytes(in.readInt());
                at = at + size + 63 & ~63;
            }
            if (at < 32 || at > 1 << 20) return false;
            in.seek(at + 0x100L);
            return in.readInt() != 0x4E434348;
        } catch (IOException error) {
            return true;
        }
    }

    private File keysFile() {
        return new File(getFilesDir(), "aes_keys.txt");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (gameSettingsPageVisible) {
            android.util.Log.i(GAME_SETTINGS_TRACE_TAG, "activity onResume"
                    + " area=" + activeGameSettingsArea
                    + " game=" + (activeGamePageFolder == null
                            ? "null" : activeGamePageFolder.getName()));
        }
        launcherResumed = true;
        SystemBars.fit(this);
        checkBuilderProcess();
        showPendingBuilderFailure();
        syncKeepScreenOnForBuild();
        syncScreensOffUi();
        // while the page builds, it takes each game in as it is done
        if (!building) {
            takeBuilt();
            if (resumedBefore) {
                refresh();
            }
        }
        RecentGames.refresh(this);
        resumedBefore = true;
        restoreDriversPageIfHeld();
        ensureLauncherSecondDisplay();
        launcherSecondDisplay.resume();
        updateLauncherSecondDisplay();
        if (bananaBackground != null) bananaBackground.setRunning(true);
    }

    @Override
    protected void onPause() {
        if (gameSettingsPageVisible) {
            android.util.Log.i(GAME_SETTINGS_TRACE_TAG, "activity onPause"
                    + " area=" + activeGameSettingsArea
                    + " game=" + (activeGamePageFolder == null
                            ? "null" : activeGamePageFolder.getName()));
        }
        launcherResumed = false;
        if (bananaBackground != null) bananaBackground.setRunning(false);
        if (launcherSecondDisplay != null) {
            launcherSecondDisplay.pause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        builderWatchHandler.removeCallbacks(builderWatch);
        ScreensOff.setAfterHide(null);
        ScreensOff.hide();
        if (launcherSecondDisplay != null) {
            launcherSecondDisplay.destroy();
            launcherSecondDisplay = null;
        }
        launcherSecondDisplaySignature = null;
        launcherSecondDisplayIconPath = null;
        launcherSecondDisplayIcon = null;
        TextureQueue.shared().removeListener(textureListener);
        super.onDestroy();
    }

    /** the games built here since, taken in without a dialog, the list refreshed. */
    private void takeBuiltQuietly() {
        takeBuiltQuietly(null);
    }

    /**
     * @param dumpSource loose original that produced this settle, or null for pack rebuilds
     */
    private void takeBuiltQuietly(File dumpSource) {
        new Thread(() -> {
            List<String> failed = new ArrayList<>();
            synchronized (INCOMING) {
                File root;
                try {
                    root = selectedGames();
                } catch (IOException error) {
                    root = null;
                }
                File[] found = root == null ? null
                        : root.listFiles((dir, name) -> name.startsWith(".built-"));
                for (File folder : found == null ? new File[0] : found) {
                    File incoming = new File(folder.getParentFile(), ".incoming");
                    deleteAll(incoming);
                    try {
                        if (folder.renameTo(incoming)) {
                            String idHint = folder.getName().startsWith(".built-")
                                    ? folder.getName().substring(".built-".length()) : null;
                            settle(incoming);
                            File pack = (root != null && idHint != null && !idHint.isEmpty())
                                    ? new File(root, idHint) : null;
                            if (dumpSource != null && pack != null && pack.isDirectory()) {
                                rememberDumpSource(pack, dumpSource);
                            }
                        }
                    } catch (IOException error) {
                        deleteAll(incoming);
                        failed.add(folder.getName() + ": " + error.getMessage());
                    }
                }
            }
            runOnUiThread(() -> {
                refresh();
                if (!failed.isEmpty()) {
                    Popups.warning(this, "Could not add built game: " + failed.get(0), null);
                }
            });
        }, "apricot-take-built").start();
    }

    private static String dumpSourcePrefKey(String titleId) {
        return "dump_source_" + titleId;
    }

    /** Record which loose dump produced this pack (Settings › Free up space). */
    private void rememberDumpSource(File packFolder, File dump) {
        if (packFolder == null || dump == null) return;
        String path;
        try {
            path = dump.getCanonicalPath();
        } catch (IOException error) {
            path = dump.getAbsolutePath();
        }
        prefs().edit().putString(dumpSourcePrefKey(packFolder.getName()), path).apply();
        try (FileOutputStream out = new FileOutputStream(new File(packFolder, "original.txt"))) {
            out.write(path.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    private void forgetDumpSource(File packFolder) {
        if (packFolder == null) return;
        prefs().edit().remove(dumpSourcePrefKey(packFolder.getName())).apply();
        //noinspection ResultOfMethodCallIgnored
        new File(packFolder, "original.txt").delete();
    }

    /**
     * Original dump still on disk for a ready pack, or null.
     * Prefers {@code original.txt} in the pack, then prefs; also matches a
     * decrypted loose .3ds under originals by title ID.
     */
    private File dumpSourceFor(File packFolder) {
        if (packFolder == null) return null;
        String path = "";
        File marker = new File(packFolder, "original.txt");
        if (marker.isFile()) {
            try {
                path = new String(readAll(marker), StandardCharsets.UTF_8).trim();
            } catch (IOException ignored) {
            }
        }
        if (path.isEmpty()) {
            path = prefs().getString(dumpSourcePrefKey(packFolder.getName()), "");
        }
        if (!path.isEmpty()) {
            File dump = new File(path);
            if (dump.isFile()) return dump;
        }
        String id = packFolder.getName();
        for (File rom : looseDumps) {
            if (rom == null || !rom.isFile()) continue;
            try {
                if (id.equalsIgnoreCase(titleId(rom))) return rom;
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    private static final class FreeableDump {
        final File pack;
        final File dump;
        final String title;

        FreeableDump(File pack, File dump, String title) {
            this.pack = pack;
            this.dump = dump;
            this.title = title;
        }
    }

    private List<FreeableDump> freeableOriginalDumps() {
        List<FreeableDump> ready = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (File game : games) {
            if (game == null || !new File(game, "game.3ds").isFile()) continue;
            if (!LibraryReadiness.ready(game, codeFor(game.getName()))) continue;
            File dump = dumpSourceFor(game);
            if (dump == null || !dump.isFile()) continue;
            String key;
            try {
                key = dump.getCanonicalPath();
            } catch (IOException error) {
                key = dump.getAbsolutePath();
            }
            if (!seen.add(key)) continue;
            ready.add(new FreeableDump(game, dump, name(game)));
        }
        return ready;
    }

    /**
     * Settings › Library › Free up space: delete original dumps of games already
     * built into packs (Peanuts-style).
     */
    /**
     * Settings › Library: list titles hidden by Remove from list and show
     * one or all again without deleting packs.
     */
    private void showHiddenGames() {
        List<String> ids = LibraryExclusionIds.sorted(LibraryExclusion.hidden(prefs()));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        AlertDialog[] dialog = new AlertDialog[1];
        if (ids.isEmpty()) {
            box.addView(PocketUi.small(this,
                    "No games are hidden. Remove from list on a game page hides a title here without deleting its pack."),
                    PocketUi.gapBottom(this, PocketUi.SPACE_2));
        } else {
            box.addView(PocketUi.small(this,
                    "These titles stay on disk but are left out of the library. Show again lists the pack cover."),
                    PocketUi.gapBottom(this, PocketUi.SPACE_2));
            for (String id : ids) {
                String title = hiddenGameTitle(id);
                box.addView(PocketUi.setting(this, "library", title, v -> {
                            LibraryExclusion.unhide(prefs(), id);
                            refresh();
                            Popups.success(this, title + " shown again", null);
                            if (dialog[0] != null) dialog[0].dismiss();
                            showDevice(true);
                            showHiddenGames();
                        })
                        .value(id).chevron(this).view,
                        PocketUi.gapBottom(this, PocketUi.SPACE_2));
            }
            box.addView(PocketUi.button(this, "Show all again", PocketUi.Kind.TONAL, v -> {
                int cleared = LibraryExclusion.clearAll(prefs());
                refresh();
                Popups.success(this, cleared + " game" + (cleared == 1 ? "" : "s")
                        + " shown again", null);
                if (dialog[0] != null) dialog[0].dismiss();
                showDevice(true);
            }), PocketUi.gapTop(this, PocketUi.SPACE_2));
        }
        dialog[0] = PocketUi.sheet(this, "Hidden games", box)
                .setPositiveButton("Done", null)
                .show();
        updateLauncherSecondDisplay();
    }

    /** Display name for a hidden title ID (pack folder or profile when present). */
    private String hiddenGameTitle(String id) {
        if (id == null || id.isEmpty()) return "";
        File root = configuredGameRoot();
        if (root != null) {
            File pack = new File(root, id);
            if (!pack.isDirectory()) {
                // Prefs store uppercase IDs; folder names may differ in case.
                File[] children = root.listFiles();
                if (children != null) {
                    for (File child : children) {
                        if (child.isDirectory() && id.equalsIgnoreCase(child.getName())) {
                            pack = child;
                            break;
                        }
                    }
                }
            }
            if (pack.isDirectory() && new File(pack, "game.3ds").isFile()) {
                return name(pack);
            }
        }
        File profile = new File(new File(new File(getFilesDir(), "titles"), id), "profile.toml");
        if (profile.isFile()) {
            try {
                for (String line : new String(readAll(profile), StandardCharsets.UTF_8).split("\n")) {
                    if (line.startsWith("name = \"") && line.trim().endsWith("\"")) {
                        return line.trim().substring(8, line.trim().length() - 1);
                    }
                }
            } catch (IOException ignored) {
            }
        }
        return id;
    }

    private void freeUpSpace() {
        List<FreeableDump> ready = freeableOriginalDumps();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        AlertDialog[] dialog = new AlertDialog[1];
        if (ready.isEmpty()) {
            box.addView(PocketUi.small(this,
                    "Nothing to free: no built game still has its original dump in your folders."),
                    PocketUi.gapBottom(this, PocketUi.SPACE_2));
        } else {
            box.addView(PocketUi.small(this,
                    "These games are built, so they play and rebuild from the pack without the original dump. Keep the original if you will rebuild from the dump again."),
                    PocketUi.gapBottom(this, PocketUi.SPACE_2));
        }
        for (FreeableDump entry : ready) {
            File dump = entry.dump;
            String size = StorageUsage.format(dump.length());
            long addonBytes = 0;
            for (File addon : TitleUpdateDump.cleanupAddons(dump, entry.pack)) {
                if (addon != null && addon.isFile()) {
                    addonBytes += addon.length();
                }
            }
            String sizeLabel = addonBytes > 0
                    ? StorageUsage.format(dump.length() + addonBytes)
                    : size;
            String addonNote = TitleUpdateDump.cleanupSummary(dump, entry.pack);
            box.addView(PocketUi.setting(this, "trash", entry.title, v ->
                    PocketUi.confirmDanger(this, "Delete the original dump?",
                            dump.getName() + " (" + size + ") is deleted. "
                                    + entry.title
                                    + " keeps playing from its pack, with its saves. "
                                    + "To rebuild from the dump you will need this file again."
                                    + (addonNote.isEmpty() ? "" : " " + addonNote),
                            "Delete", () -> deleteOriginalDump(entry.pack, dump, () -> {
                                if (dialog[0] != null) dialog[0].dismiss();
                                freeUpSpace();
                            })))
                    .value(PocketUi.joined("Original " + sizeLabel, dump.getName())).view,
                    PocketUi.gapBottom(this, PocketUi.SPACE_2));
        }
        dialog[0] = PocketUi.sheet(this, "Free up space", box)
                .setPositiveButton("Done", null)
                .show();
        updateLauncherSecondDisplay();
    }

    private void scheduleFreeUpOffer(List<File> dumps) {
        if (dumps == null || dumps.isEmpty()) return;
        View host = getWindow() != null ? getWindow().getDecorView() : null;
        if (host == null) return;
        host.postDelayed(() -> {
            if (isFinishing() || isDestroyed()) return;
            List<FreeableDump> still = new ArrayList<>();
            Set<String> want = new HashSet<>();
            for (File dump : dumps) {
                if (dump == null || !dump.isFile()) continue;
                try {
                    want.add(dump.getCanonicalPath());
                } catch (IOException error) {
                    want.add(dump.getAbsolutePath());
                }
            }
            for (FreeableDump entry : freeableOriginalDumps()) {
                String key;
                try {
                    key = entry.dump.getCanonicalPath();
                } catch (IOException error) {
                    key = entry.dump.getAbsolutePath();
                }
                if (want.contains(key)) still.add(entry);
            }
            if (still.isEmpty()) return;
            if (still.size() == 1) {
                FreeableDump entry = still.get(0);
                String size = StorageUsage.format(entry.dump.length());
                String addonNote = TitleUpdateDump.cleanupSummary(entry.dump, entry.pack);
                PocketUi.confirmDanger(this, "Delete the original dump?",
                        entry.dump.getName() + " (" + size + ") is deleted. "
                                + entry.title
                                + " keeps playing from its pack, with its saves. "
                                + "Keep the original if you will rebuild from the dump again."
                                + (addonNote.isEmpty() ? "" : " " + addonNote),
                        "Delete", () -> deleteOriginalDump(entry.pack, entry.dump, null));
            } else {
                freeUpSpace();
            }
        }, 1000);
    }

    private void deleteOriginalDump(File pack, File dump, Runnable after) {
        new Thread(() -> {
            boolean packOk = pack != null
                    && new File(pack, "game.3ds").isFile()
                    && LibraryReadiness.ready(pack, codeFor(pack.getName()));
            long bytes = dump != null && dump.isFile() ? dump.length() : 0;
            String dumpName = dump == null ? "dump" : dump.getName();
            List<File> addons = packOk && dump != null
                    ? TitleUpdateDump.cleanupAddons(dump, pack)
                    : Collections.emptyList();
            for (File addon : addons) {
                if (addon != null && addon.isFile()) {
                    bytes += addon.length();
                }
            }
            boolean ok = packOk && dump != null && dump.isFile() && dump.delete();
            int addonsDeleted = 0;
            if (ok) {
                for (File addon : addons) {
                    if (addon != null && addon.isFile() && addon.delete()) {
                        addonsDeleted++;
                    }
                }
                forgetDumpSource(pack);
            }
            int deletedAddons = addonsDeleted;
            long freed = bytes;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                String message;
                if (ok) {
                    message = "Deleted " + dumpName + ", " + StorageUsage.format(freed) + " freed";
                    if (deletedAddons > 0) {
                        message += " (including "
                                + deletedAddons + " baked update"
                                + (deletedAddons == 1 ? "" : "s") + "/DLC)";
                    }
                } else {
                    message = "Could not delete " + dumpName;
                }
                Popups.info(this, message, null);
                refresh();
                if (after != null) after.run();
            });
        }, "apricot-free-space").start();
    }

    /** the games built here since, taken in as an added one is. */
    private void takeBuilt() {
        List<File> built = new ArrayList<>();
        try {
            File root = selectedGames();
            File[] found = root.listFiles((dir, name) -> name.startsWith(".built-"));
            if (found != null) {
                Collections.addAll(built, found);
            }
        } catch (IOException ignored) {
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
    protected void onSaveInstanceState(Bundle outState) {
        outState.putBoolean("drivers_page_visible", driversPageVisible);
        outState.putBoolean("driver_import_pending", driverImportPending);
        if (driversPageVisible || driverImportPending) {
            File game = driverImportPending ? driverImportGame : driversReturnGame;
            String area = driverImportPending ? driverImportArea : driversReturnArea;
            outState.putString("drivers_return_game", game == null ? "" : game.getAbsolutePath());
            outState.putString("drivers_return_area", area);
            outState.putString("driver_import_game",
                    driverImportGame == null ? "" : driverImportGame.getAbsolutePath());
            outState.putString("driver_import_area", driverImportArea);
        }
        boolean settingsVisible = !driversPageVisible && devicePage != null
                && devicePage.getVisibility() == View.VISIBLE && deviceSettingsPage != null;
        outState.putBoolean(STATE_DEVICE_SETTINGS_VISIBLE, settingsVisible);
        if (settingsVisible) {
            outState.putBoolean("device_at_hub", deviceAtHub);
            outState.putInt("device_section", deviceSection);
            outState.putString("device_search_text", deviceSearchText);
            outState.putBoolean("device_nav_focused", deviceNavFocused);
            outState.putString("device_focus_section_id", deviceFocusSectionId);
            outState.putString("device_focus_item_id", deviceFocusItemId);
            outState.putString("device_focus_label", deviceSettingFocusLabel);
            outState.putInt(STATE_DEVICE_SETTINGS_SCROLL_Y,
                    deviceSettingsPage.contentScroll().getScrollY());
        }
        boolean gamePageVisible = gamePageShowing();
        outState.putBoolean(STATE_GAME_PAGE_VISIBLE, gamePageVisible);
        if (gamePageVisible) {
            outState.putString(STATE_GAME_PAGE_ID, activeGamePageFolder.getName());
            outState.putBoolean(STATE_GAME_PAGE_OVERVIEW, gameOverviewVisible);
            outState.putString(STATE_GAME_PAGE_AREA,
                    activeGameAreaId == null ? "" : activeGameAreaId);
            ScrollView scroll = visibleGamePageScroll();
            outState.putInt(STATE_GAME_PAGE_SCROLL_Y, scroll == null ? 0 : scroll.getScrollY());
            PagePlace.save(outState, scroll);
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == TouchControlsActivity.REQUEST) {
            deviceAtHub = false;
            deviceSection = deviceSectionIndex("controls");
            showDevice(true);
            return;
        }
        if (request == ThemePage.REQUEST) {
            if (result == RESULT_OK) recreate();
            return;
        }
        if (request == PICK_STORAGE_FOLDER) {
            if (result != RESULT_OK || data == null || data.getData() == null) {
                pendingFolderKind = null;
                pendingFolderGame = null;
                return;
            }
            selectedStorageFolder(data.getData());
            return;
        }
        if (request == SAVE_REPORT) {
            File game = pendingReportSaveGame;
            pendingReportSaveGame = null;
            reportSavePending = false;
            if (result == RESULT_OK && data != null && data.getData() != null) {
                writeDiagnosticReport(data.getData(), game);
            }
            return;
        }
        if (request == SAVE_BUILD_LOG) {
            BuildHistory.Record record = pendingBuildLogRecord;
            File log = pendingBuildLog;
            pendingBuildLogRecord = null;
            pendingBuildLog = null;
            if (result == RESULT_OK && data != null && data.getData() != null
                    && record != null && log != null) {
                writeBuildLogZip(record, log, data.getData(), false);
            }
            return;
        }
        if (request == IMPORT_GPU_DRIVER) {
            if (result != RESULT_OK || data == null || data.getData() == null) {
                returnToDriversAfterImportCancel();
                return;
            }
            finishGpuDriverImport(data.getData());
            restoreDriversPageIfHeld();
            return;
        }
        if (request == IMPORT_FILTERS) {
            if (result != RESULT_OK || data == null) return;
            finishFilterImport(data);
            return;
        }
        if (request == IMPORT_MOD || request == IMPORT_CHEATS || request == IMPORT_TEXTURES) {
            if (result != RESULT_OK || data == null || data.getData() == null) {
                contentPack = null;
                return;
            }
            finishContentImport(request, data.getData());
            return;
        }
        if (request == SAVE_EXPORT || request == SAVE_IMPORT) {
            if (result != RESULT_OK || data == null || data.getData() == null) {
                cancelSaveFlow();
                return;
            }
            if (gameIsRunning() || saveFlowGame == null) {
                cancelSaveFlow();
                Popups.warning(this, "Close the running game before managing its save", "close-game-save");
                return;
            }
            Uri saveUri = data.getData();
            File folder = saveFlowGame;
            if (request == SAVE_EXPORT) {
                final SaveInterop.Kind exportKind = saveFlowExportKind;
                runSaveWork("Exporting save", progress -> {
                    checkedSaveDirectory(folder);
                    try (OutputStream output = getContentResolver().openOutputStream(saveUri, "wt")) {
                        if (output == null) {
                            throw new IOException("the document provider did not open the backup");
                        }
                        if (exportKind == SaveInterop.Kind.CITRA_AZAHAR) {
                            SaveInterop.writeCitraZip(saveDirectory(folder),
                                    SaveArchive.titleId(folder), output);
                        } else {
                            SaveArchive.export(folder, saveDirectory(folder), output);
                        }
                    }
                    return "Save backup exported (" + exportKind.label + ")";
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
        if (request == PICK_KEYS) {
            inBackground("Adding", progress -> {
                InputStream in = getContentResolver().openInputStream(uri);
                if (in == null) {
                    throw new IOException("could not open it");
                }
                copy(in, keysFile(), "the keys", -1, null);
                return "Added your console's keys";
            }, () -> {
                if (devicePage.getVisibility() == View.VISIBLE && !gameOverviewVisible
                        && !gameSettingsPageVisible) {
                    deviceSection = deviceSectionIndex("system");
                    showDevice(true);
                }
            });
            return;
        }
    }

    private interface Progress {
        void at(String what, long done, long total);
    }

    private interface Work {
        /** what to tell the person when it is done. */
        String run(Progress progress) throws IOException;
    }

    /** runs work off the main thread with a progress bar, then says how it went. */
    private void inBackground(String title, Work work) {
        inBackground(title, work, null);
    }

    private void inBackground(String title, Work work, Runnable after) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        PocketUi.padDialog(box);
        TextView label = new TextView(this);
        label.setText("Copying...");
        ProgressBar bar = Strip.card(this);
        bar.setMax(1000);
        box.addView(label);
        box.addView(bar);
        AlertDialog dialog = PocketUi.dialog(this).setTitle(title).setView(box).setCancelable(false).show();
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
                    Popups.info(this, shown, null);
                }
                refresh();
                if (after != null) after.run();
            });
        }).start();
    }

    private interface Adding {
        String run() throws IOException;
    }

    /** taking in a phone-built game; clean the staging folder if it failed. */
    private String withCleanUp(Adding adding) throws IOException {
        synchronized (INCOMING) {
            try {
                return adding.run();
            } catch (IOException error) {
                try {
                    deleteAll(new File(selectedGames(), ".incoming"));
                } catch (IOException ignored) {
                }
                throw error;
            }
        }
    }

    /** the one .incoming folder, a game coming in at a time. */
    private static final Object INCOMING = new Object();

    private void ensureSelectedSpace(long required) throws IOException {
        File root = selectedGames();
        if (required > 0 && root.getUsableSpace() < required) {
            throw new IOException("not enough free space in " + root.getPath()
                    + "; choose another game folder in Settings > Storage or free space");
        }
    }

    /** an empty folder to copy a game into, under the selected game root. */
    private File incoming() throws IOException {
        File folder = new File(selectedGames(), ".incoming");
        deleteAll(folder);
        if (!folder.mkdirs()) {
            throw new IOException("could not create the import folder on the selected storage; check that it is mounted and has free space");
        }
        return folder;
    }

    /**
     * An incoming game in its place: folder named by title id; loadable code
     * installed under app storage, and {@code title.so} kept in the pack so a
     * reinstall can adopt it without rebuilding.
     */
    private void settle(File incoming) throws IOException {
        String id = titleId(new File(incoming, "game.3ds"));
        File folder = new File(incoming.getParentFile(), id);
        ensureCanonicalDestination(id, folder);
        File code = codeFor(id);
        File copied = new File(incoming, "title.so");
        if (!copied.isFile()) {
            throw new IOException("the build left no title.so");
        }
        if (!TitleCode.install(copied, code, true)) {
            throw new IOException("could not put the game's code in place");
        }
        banner(new File(incoming, "game.3ds"), incoming);
        if (folder.isDirectory()) {
            // a game added again keeps its saves and settings; replace title.so too
            for (String name : new String[] {
                    "game.3ds", "sysdata", "name.txt", "icon.png", "built.txt", "title.so"}) {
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
        rememberLocation(folder);
    }

    private void ensureCanonicalDestination(String id, File destination) throws IOException {
        String remembered = prefs().getString(locationKey(id), "");
        String target = destination.getCanonicalPath();
        if (!remembered.isEmpty()) {
            if (!target.equals(new File(remembered).getCanonicalPath())) {
                throw new IOException("this title already has a canonical game folder elsewhere; use its existing library entry or move it from Details");
            }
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
        return NcsdTitleId.read(rom);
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

    /** Azahar-style secondary: off / bottom / top (aliases both, bottom-on-second). */
    private String secondaryDisplayMode() {
        if (oneScreen().exists()) {
            return "off";
        }
        String raw = setting("secondary_display", "Bottom");
        if ("\"Top\"".equals(raw) || "Top".equals(raw) || "top".equals(raw)) {
            return "top";
        }
        if ("\"Off\"".equals(raw) || "Off".equals(raw) || "off".equals(raw)) {
            return "off";
        }
        return "bottom";
    }

    private int secondaryDisplayChoiceIndex() {
        String mode = secondaryDisplayMode();
        if ("off".equals(mode)) return 0;
        if ("top".equals(mode)) return 2;
        return 1;
    }

    private void applySecondaryDisplaySetting(String value) {
        String mode = "top".equals(value) ? "top"
                : ("off".equals(value) || "both".equals(value)) ? "off" : "bottom";
        File flag = oneScreen();
        if ("off".equals(mode)) {
            flag.getParentFile().mkdirs();
            try {
                new FileOutputStream(flag).close();
            } catch (IOException ignored) {
            }
            putSetting("secondary_display", "\"Off\"");
        } else {
            flag.delete();
            putSetting("secondary_display", "top".equals(mode) ? "\"Top\"" : "\"Bottom\"");
        }
    }

    private void showLibrary() {
        boolean returningToLibrary = gamesPage.getVisibility() != View.VISIBLE;
        activeGameAreaId = null;
        gameOverviewVisible = false;
        gameSettingsPageVisible = false;
        gameSavesPageVisible = false;
        buildsPageVisible = false;
        buildsPage = null;
        buildsReturn = null;
        driversPageVisible = false;
        driversPage = null;
        driversReturnGame = null;
        driversReturnArea = null;
        gameSettingsPage = null;
        activeGamePageFolder = null;
        devicePage.setVisibility(View.GONE);
        gamesPage.setVisibility(View.VISIBLE);
        if (returningToLibrary) PocketUi.enter(gamesPage);
        showLibraryChrome();
        if (libraryLayoutChanged()) updateGameList();
        updateLauncherSecondDisplay();
    }

    private boolean libraryLayoutChanged() {
        Configuration configuration = getResources().getConfiguration();
        return configuration.screenWidthDp != libraryLayoutWidthDp
                || configuration.screenHeightDp != libraryLayoutHeightDp
                || configuration.smallestScreenWidthDp != libraryLayoutSmallestWidthDp;
    }

    /** Peanuts-style single chrome: library = app title; other screens = back + screen title. */
    private void showLibraryChrome() {
        settingsAction = v -> showDevice(true);
        ImageView brand = new ImageView(this);
        brand.setImageResource(R.mipmap.ic_launcher);
        brand.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brand.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        brand.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        setToolbarChrome(brand, "Apricot Native",
                version() + " · " + PlayCoins.label(currentPlayCoins()), true,
                libraryPage == null ? null : libraryPage.headerTools());
        if (libraryPage != null) libraryPage.setScrollingHeader(toolbarHost);
    }

    private void setToolbarChrome(View leading, CharSequence title, CharSequence subtitle,
            boolean showSettings) {
        setToolbarChrome(leading, title, subtitle, showSettings, null);
    }

    private void setToolbarChrome(View leading, CharSequence title, CharSequence subtitle,
            boolean showSettings, View homeTools) {
        toolbarHost.setVisibility(View.VISIBLE);
        toolbarHost.removeAllViews();
        // settingsButton is reused across chrome swaps. removeAllViews() detaches the old
        // bar but leaves the button parented to the old trailing row, which crashed
        // Build → showLibrary() with "child already has a parent" (ViewReparent).
        if (ViewReparent.needsDetach(settingsButton != null && settingsButton.getParent() != null)) {
            detachFromParent(settingsButton);
        }
        if (ViewReparent.needsDetach(screensOffButton != null && screensOffButton.getParent() != null)) {
            detachFromParent(screensOffButton);
        }
        if (ViewReparent.needsDetach(homeTools != null && homeTools.getParent() != null)) {
            detachFromParent(homeTools);
        }
        LinearLayout trailing = PocketUi.row(this);
        if (showSettings) {
            if (homeTools != null) trailing.addView(homeTools, PocketUi.wrap());
            if (screensOffButton != null) {
                LinearLayout.LayoutParams offParams = PocketUi.wrap();
                offParams.rightMargin = PocketUi.dp(this, PocketUi.SPACE_2);
                trailing.addView(screensOffButton, offParams);
            }
            trailing.addView(settingsButton, PocketUi.wrap());
        }
        View trailingView = trailing.getChildCount() == 0 ? null : trailing;
        LinearLayout bar = PocketUi.header(this, leading, title, subtitle, trailingView);
        PocketUi.padToolbar(bar);
        toolbarHost.addView(bar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        syncScreensOffUi();
    }

    private void hideToolbarChrome() {
        if (libraryPage != null) libraryPage.setScrollingHeader(null);
        attachToolbarHostToRoot();
        toolbarHost.removeAllViews();
        toolbarHost.setVisibility(View.GONE);
    }

    private void attachToolbarHostToRoot() {
        if (toolbarHost.getParent() instanceof ViewGroup) {
            ((ViewGroup) toolbarHost.getParent()).removeView(toolbarHost);
        }
        launcherRoot.addView(toolbarHost, 0, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static void detachFromParent(View child) {
        if (child == null) {
            return;
        }
        android.view.ViewParent parent = child.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(child);
        }
    }

    private void showBackChrome(CharSequence title, Runnable onBack) {
        if (libraryPage != null) libraryPage.setScrollingHeader(null);
        attachToolbarHostToRoot();
        settingsAction = null;
        setToolbarChrome(PocketUi.back(this, v -> onBack.run()), title, null, false);
    }

    /** Settings replaces the library; selecting Library always returns to it. */
    private void showDevice(boolean shown) {
        if (shown && holdingDriversPage()) {
            restoreDriversPageIfHeld();
            return;
        }
        if (!shown) {
            driversPageVisible = false;
            driversPage = null;
            deviceAtHub = true;
            deviceSettingsPage = null;
            gameSettingsPage = null;
            deviceFocusSectionId = "";
            deviceFocusItemId = "";
            deviceSettingFocusLabel = "";
            deviceNavFocused = false;
            showLibrary();
            return;
        }
        driversPageVisible = false;
        driversPage = null;
        PagePlace keep = deviceSettingsPage != null && !deviceSettingsPage.atHub()
                ? PagePlace.of(deviceSettingsPage.contentScroll()) : null;
        activeGameAreaId = null;
        gameOverviewVisible = false;
        gameSettingsPageVisible = false;
        gameSavesPageVisible = false;
        gameSettingsPage = null;
        activeGamePageFolder = null;
        devicePage.setVisibility(View.VISIBLE);
        devicePage.requestApplyInsets();
        gamesPage.setVisibility(View.GONE);
        hideToolbarChrome();

        boolean secondDisplay = DisplayScreens.available(this);
        File gameRoot = configuredGameRoot();
        DeviceSettingsData settingsData = deviceSettingsData();
        Map<String, String> serializedSettings = settingsData.values;
        int hiddenCount = LibraryExclusion.hidden(prefs()).size();
        PageModels.DeviceValues values = new PageModels.DeviceValues(
                prefs().getString("orientation", "auto"),
                setting("aspect", "\"Original\"").replace("\"", ""),
                setting("resolution", serializedSettings.get("resolution")),
                setting("smooth", "true"),
                oneScreen().exists() ? "off" : secondaryDisplayMode(),
                "true".equals(setting("menu_bottom_screen", "false")) ? "bottom" : "main",
                PageModels.touchControlsValue(setting("touch_controls", "\"auto\"")),
                storageSummary(),
                gameRoot == null
                        ? "Choose a packs folder. Settled title folders appear in the library without building."
                        : "Packs: " + gameRoot.getPath() + ". Listed automatically; build from originals when you want.",
                originalsSummaryText(),
                secondDisplay,
                LauncherSecondDisplay.bottomScreenEnabled(this),
                prefs().getBoolean("build_precache", true),
                keysFile().isFile()
                        ? "Added — needed for .cia files and encrypted games"
                        : "Not added — needed for .cia files and encrypted games. Tap to add aes_keys.txt.",
                LibraryExclusionIds.summary(hiddenCount),
                serializedSettings,
                prefs().getString("library_view", HomeViews.KEYS[0]),
                settingsData.profileOptions);
        SettingsPage.Model model = SettingsPage.Model.device(values,
                deviceSectionId(), deviceSearchText, version(), deviceAtHub, games.size());
        SettingsPage.Callbacks callbacks = new SettingsPage.Callbacks() {
            @Override public void onAction(String actionId) {
                if ("rescan-games".equals(actionId)) {
                    refresh();
                    Popups.info(Launcher.this, games.size() + " games in library", null);
                } else if ("free-up-space".equals(actionId)) {
                    freeUpSpace();
                } else if ("manage-hidden-games".equals(actionId)) {
                    showHiddenGames();
                } else if ("choose-packs-folder".equals(actionId)) {
                    requestFolderSelection("game_root", null);
                } else if ("choose-originals-folder".equals(actionId)) {
                    requestFolderSelection("originals_root", null);
                } else if ("choose-folders".equals(actionId)) {
                    showStorageFolders();
                } else if ("show-storage-usage".equals(actionId)) {
                    showStorageUsage();
                } else if ("copy-logs".equals(actionId)) {
                    copyLogs();
                } else if ("save-report".equals(actionId)) {
                    startReportSave(null);
                } else if ("share-report".equals(actionId)) {
                    shareReport(null);
                } else if ("edit-console-name".equals(actionId)) {
                    editConsoleName();
                } else if ("edit-wireless-peers".equals(actionId)) {
                    editSystemText("Addresses broadcasts miss", "wireless_peers",
                            multiplayerSetting("wireless_peers", ""), false);
                } else if ("edit-wireless-port".equals(actionId)) {
                    editSystemText("Local play port", "wireless_port",
                            multiplayerSetting("wireless_port", "24880"), true);
                } else if ("edit-room-address".equals(actionId)) {
                    editSystemText("Room address", "room_address",
                            multiplayerSetting("room_address", ""), true);
                } else if ("edit-room-password".equals(actionId)) {
                    editSystemText("Room password", "room_password", "", true);
                } else if ("manage-favorite-players".equals(actionId)) {
                    showSystemPlayers(false);
                } else if ("manage-blocked-players".equals(actionId)) {
                    showSystemPlayers(true);
                } else if ("edit-play-coins".equals(actionId)) {
                    editPlayCoins();
                } else if ("add-console-keys".equals(actionId)) {
                    startActivityForResult(openable(), PICK_KEYS);
                } else if ("open-gpu-drivers".equals(actionId)
                        || "import-gpu-driver".equals(actionId)) {
                    showDriversPage(null, null);
                } else if ("import-filters".equals(actionId)) {
                    startFilterImport();
                } else if ("remove-gpu-driver".equals(actionId)) {
                    removeGpuDriver();
                } else if ("check-app-update".equals(actionId)) {
                    update();
                } else if ("about-github".equals(actionId)) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/" + BuildInfo.RELEASES_REPO)));
                    } catch (ActivityNotFoundException unavailable) {
                        Popups.warning(Launcher.this,
                                "No browser is available to open the Apricot Native GitHub page.",
                                "about-github");
                    }
                } else if ("theme".equals(actionId)) {
                    ThemePage.open(Launcher.this);
                } else if ("controller-setup".equals(actionId)) {
                    ControllerDiagnosticsActivity.open(Launcher.this, -1);
                } else if ("touch-controls".equals(actionId)) {
                    TouchControlsActivity.open(Launcher.this);
                } else if ("quick-menu-button".equals(actionId)) {
                    QuickButton.row(Launcher.this, () -> showDevice(true));
                } else if ("advanced-reset".equals(actionId)) {
                    deviceSection = deviceSectionIndex("advanced");
                    deviceNavFocused = false;
                    deviceFocusSectionId = "advanced";
                    deviceFocusItemId = "advanced-reset";
                    deviceSettingFocusLabel = "Reset advanced defaults";
                    applyDeviceSetting("advanced-reset", "default");
                    refreshDeviceAdvancedRowsInPlace();
                    updateLauncherSecondDisplay();
                }
            }

            @Override public void onSettingChanged(String sectionId, String settingId, String value) {
                deviceAtHub = false;
                deviceSection = deviceSectionIndex(sectionId);
                deviceNavFocused = false;
                deviceFocusSectionId = sectionId == null ? "" : sectionId;
                deviceFocusItemId = settingId == null ? "" : settingId;
                deviceSettingFocusLabel = settingLabel(model.sections, sectionId, settingId);
                applyDeviceSetting(settingId, value);
                if ("smooth_experience".equals(settingId)) {
                    showDevice(true);
                    return;
                }
                if (settingId != null && settingId.startsWith("advanced:")) {
                    if (deviceSettingsPage != null) {
                        deviceSettingsPage.applySettingValue(sectionId, settingId, value, false);
                        refreshAdaptiveRows(settingId, value);
                        deviceSettingsPage.applyActionState("advanced", "advanced-reset", true,
                                "Clear the global advanced block so every game without its own "
                                        + "override uses built-in (and title-profile) defaults again.");
                    }
                } else if (deviceSettingsPage != null) {
                    deviceSettingsPage.applySettingValue(
                            sectionId, settingId, value, "default".equals(value));
                }
                updateLauncherSecondDisplay();
            }

            @Override public void onSectionSelected(String sectionId) {
                if ("hub".equals(sectionId)) {
                    deviceAtHub = true;
                    deviceNavFocused = false;
                    deviceSettingFocusLabel = "";
                    deviceFocusSectionId = "";
                    deviceFocusItemId = "";
                    updateLauncherSecondDisplay();
                    return;
                }
                deviceAtHub = false;
                deviceSection = deviceSectionIndex(sectionId);
                deviceNavFocused = true;
                deviceSettingFocusLabel = "";
                deviceFocusSectionId = sectionId == null ? "" : sectionId;
                deviceFocusItemId = "";
                updateLauncherSecondDisplay();
            }

            @Override public void onSectionFocused(String sectionId) {
                deviceSection = deviceSectionIndex(sectionId);
                deviceNavFocused = true;
                deviceFocusSectionId = sectionId == null ? "" : sectionId;
                deviceFocusItemId = "";
                deviceSettingFocusLabel = "";
                updateLauncherSecondDisplay();
            }

            @Override public void onBack() {
                if (deviceSettingsPage != null && deviceSettingsPage.consumeBack()) {
                    deviceAtHub = true;
                    updateLauncherSecondDisplay();
                    return;
                }
                showDevice(false);
            }

            @Override public void onItemFocused(String sectionId, String itemId) {
                deviceAtHub = false;
                deviceSection = deviceSectionIndex(sectionId);
                deviceNavFocused = false;
                deviceFocusSectionId = sectionId == null ? "" : sectionId;
                deviceFocusItemId = itemId == null ? "" : itemId;
                deviceSettingFocusLabel = settingLabel(model.sections, sectionId, itemId);
                updateLauncherSecondDisplay();
            }

            @Override public void onSearchChanged(String query) {
                deviceSearchText = query;
                updateLauncherSecondDisplay();
            }

            @Override public void onResetCategory() {}
        };
        deviceSettingsPage = SettingsPage.bind(this, model, callbacks);
        View page = deviceSettingsPage.view();
        for (PageModels.Section section : model.sections) {
            for (PageModels.Item item : section.items) {
                if (!(item instanceof PageModels.Setting)) continue;
                PageModels.Setting setting = (PageModels.Setting) item;
                View row = findFocusableDescriptionIncludingHidden(page, setting.title + ":");
                if (row != null) {
                    row.setOnClickListener(view -> chooseDeviceSetting(section.id, setting));
                }
            }
        }
        devicePage.removeAllViews();
        devicePage.addView(page);
        if (keep != null) {
            keep.restore(deviceSettingsPage.contentScroll());
        } else {
            PocketUi.enter(page);
            page.post(() -> {
                View focus = null;
                if (deviceSettingsPage.atHub()) {
                    focus = firstFocusable(page);
                } else {
                    focus = deviceNavFocused ? findFocusableText(page,
                            DEVICE_SECTIONS[Math.max(0, Math.min(deviceSection,
                                    DEVICE_SECTIONS.length - 1))]) : null;
                    if (focus == null && deviceNavFocused) focus = findFocusableSpinner(page);
                    if (focus == null && !deviceSettingFocusLabel.isEmpty()) {
                        focus = findFocusableDescription(page, deviceSettingFocusLabel + ":");
                    }
                    if (focus == null) focus = firstFocusable(page);
                }
                if (focus != null) focus.requestFocus();
            });
        }
        updateLauncherSecondDisplay();
    }

    private void chooseDeviceSetting(String sectionId, PageModels.Setting setting) {
        // Prefer the live model row (value may have changed in place).
        PageModels.Setting live = setting;
        if (deviceSettingsPage != null) {
            PageModels.Item item = deviceSettingsPage.item(sectionId, setting.id);
            if (item instanceof PageModels.Setting) live = (PageModels.Setting) item;
        }
        if (!live.enabled) return;
        String[] labels = new String[live.choices.size()];
        int selected = -1;
        for (int i = 0; i < live.choices.size(); i++) {
            PageModels.Choice choice = live.choices.get(i);
            labels[i] = choice.label;
            if (choice.value.equals(live.value)) selected = i;
        }
        final PageModels.Setting chosen = live;
        if (ResolutionScale.isResolutionId(chosen.id) || DownscaleScale.isDownscaleId(chosen.id)) {
            ResolutionSlider.Pick resolutionPick = value -> {
                        deviceSection = deviceSectionIndex(sectionId);
                        deviceNavFocused = false;
                        deviceFocusSectionId = sectionId;
                        deviceFocusItemId = chosen.id;
                        deviceSettingFocusLabel = chosen.title;
                        applyDeviceSetting(chosen.id, value);
                        if (deviceSettingsPage != null) {
                            deviceSettingsPage.applySettingValue(sectionId, chosen.id, value, false);
                            refreshAdaptiveRows(chosen.id, value);
                        }
                        updateLauncherSecondDisplay();
                    };
            deviceSettingChoiceDialog = DownscaleScale.isDownscaleId(chosen.id)
                    ? DownscaleSlider.show(this, chosen.title, chosen.value, false, false,
                            resolutionPick::onPicked)
                    : ResolutionSlider.show(this, chosen.title, chosen.value, false, false,
                            resolutionPick);
            deviceSettingChoiceDialog.setOnKeyListener((dialog, keyCode, event) ->
                    handleSettingsControllerKey(deviceSettingChoiceDialog, keyCode, event));
            deviceSettingChoiceDialog.setOnDismissListener(dialog -> {
                if (deviceSettingChoiceDialog == dialog) deviceSettingChoiceDialog = null;
            });
            return;
        }
        deviceSettingChoiceDialog = PocketUi.dialog(this)
                .setTitle(chosen.title)
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    if (which >= 0 && which < chosen.choices.size()) {
                        String value = chosen.choices.get(which).value;
                        deviceSection = deviceSectionIndex(sectionId);
                        deviceNavFocused = false;
                        deviceFocusSectionId = sectionId;
                        deviceFocusItemId = chosen.id;
                        deviceSettingFocusLabel = chosen.title;
                        applyDeviceSetting(chosen.id, value);
                        if ("smooth_experience".equals(chosen.id)) {
                            dialog.dismiss();
                            showDevice(true);
                            return;
                        }
                        if (deviceSettingsPage != null) {
                            deviceSettingsPage.applySettingValue(sectionId, chosen.id, value, false);
                            refreshAdaptiveRows(chosen.id, value);
                            if (chosen.id.startsWith("advanced:")) {
                                deviceSettingsPage.applyActionState("advanced", "advanced-reset",
                                        true,
                                        "Clear the global advanced block so every game without "
                                                + "its own override uses built-in (and "
                                                + "title-profile) defaults again.");
                            }
                        }
                        dialog.dismiss();
                        updateLauncherSecondDisplay();
                    }
                })
                .setNegativeButton("Cancel", null)
                .create();
        deviceSettingChoiceDialog.setOnKeyListener((dialog, keyCode, event) ->
                handleSettingsControllerKey(deviceSettingChoiceDialog, keyCode, event));
        deviceSettingChoiceDialog.setOnDismissListener(dialog -> {
            if (deviceSettingChoiceDialog == dialog) deviceSettingChoiceDialog = null;
        });
        deviceSettingChoiceDialog.show();
    }

    /** Adaptive resolution and its downscale slider stay in step on Display and Advanced. */
    private void refreshAdaptiveRows(String settingId, String value) {
        if (deviceSettingsPage == null || settingId == null) return;
        if ("advanced:dynamic_resolution".equals(settingId)) {
            boolean on = "true".equals(value);
            deviceSettingsPage.applySettingValue("display", settingId, value, false);
            deviceSettingsPage.applySettingValue("advanced", settingId, value, false);
            deviceSettingsPage.applySettingEnabled("display", "advanced:dynamic_downscale", on);
            deviceSettingsPage.applySettingEnabled("advanced", "advanced:dynamic_downscale", on);
        } else if ("advanced:dynamic_downscale".equals(settingId)) {
            deviceSettingsPage.applySettingValue("display", settingId, value, false);
            deviceSettingsPage.applySettingValue("advanced", settingId, value, false);
        }
    }

    /** Reload Advanced section values after clearing the global override, without rebuilding. */
    private void refreshDeviceAdvancedRowsInPlace() {
        if (deviceSettingsPage == null) return;
        Map<String, String> values = new LinkedHashMap<>();
        putGlobalSettingsSerialized(values, new ArrayList<>());
        for (String key : PageModels.ADVANCED_SETTING_KEYS) {
            String id = "advanced:" + key;
            String value = values.get(id);
            if (value == null) continue;
            deviceSettingsPage.applySettingValue("advanced", id, value, true);
        }
        String adaptive = values.get("advanced:dynamic_resolution");
        String downscale = values.get("advanced:dynamic_downscale");
        if (adaptive != null) {
            deviceSettingsPage.applySettingValue("display", "advanced:dynamic_resolution", adaptive, true);
            deviceSettingsPage.applySettingEnabled("display", "advanced:dynamic_downscale",
                    "true".equals(adaptive));
            deviceSettingsPage.applySettingEnabled("advanced", "advanced:dynamic_downscale",
                    "true".equals(adaptive));
        }
        if (downscale != null) {
            deviceSettingsPage.applySettingValue("display", "advanced:dynamic_downscale", downscale, true);
        }
        boolean override = "true".equalsIgnoreCase(values.get("advanced_override"));
        deviceSettingsPage.applyActionState("advanced", "advanced-reset", override,
                override
                        ? "Clear the global advanced block so every game without its own "
                                + "override uses built-in (and title-profile) defaults again."
                        : "No global advanced override is set. Built-in defaults already apply "
                                + "unless a game overrides them.");
    }

    private String deviceSectionId() {
        if ("controller-mapping".equals(deviceFocusSectionId)) return "controls";
        switch (Math.max(0, Math.min(deviceSection, DEVICE_SECTIONS.length - 1))) {
            case 0: return "library";
            case 1: return "display";
            case 2: return "performance";
            case 3: return "advanced";
            case 4: return "controls";
            case 5: return "system";
            case 6: return "app";
            case 7: return "help";
            default: return "about";
        }
    }

    private int deviceSectionIndex(String id) {
        if ("library".equals(id) || "storage".equals(id)) return 0;
        if ("display".equals(id)) return 1;
        if ("performance".equals(id)) return 2;
        if ("advanced".equals(id)) return 3;
        if ("controls".equals(id) || "controller-mapping".equals(id)) return 4;
        if ("system".equals(id)) return 5;
        if ("app".equals(id)) return 6;
        if ("help".equals(id) || "diagnostics".equals(id)) return 7;
        if ("about".equals(id)) return 8;
        return 0;
    }

    private String settingLabel(List<PageModels.Section> sections, String sectionId, String itemId) {
        for (PageModels.Section section : sections) {
            if (!section.id.equals(sectionId)) continue;
            for (PageModels.Item item : section.items) {
                if (item.id.equals(itemId)) return item.title;
            }
        }
        return "";
    }

    private View findFocusableSpinner(View view) {
        if (view.getVisibility() == View.VISIBLE && view instanceof Spinner && view.isFocusable()) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findFocusableSpinner(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private DeviceSettingsData deviceSettingsData() {
        Map<String, String> values = new LinkedHashMap<>();
        boolean strong = strongSettingsDefaults();
        values.put("resolution", serializedSetting("resolution", strong ? "2.0" : "1.0"));
        values.put("layout", serializedSetting("layout", "\"BigTop\""));
        values.put("swapped", serializedSetting("swapped", "false"));
        values.put("widescreen", serializedSetting("widescreen", "\"Auto\""));
        values.put("filter", serializedSetting("filter", "\"\""));
        values.put("small_corner", serializedSetting("small_corner", "\"BottomRight\""));
        values.put("small_size", serializedSetting("small_size", "35"));
        values.put("small_solid", serializedSetting("small_solid", "75"));
        values.put("frame_cap", serializedSetting("frame_cap", strong ? "60" : "30"));
        values.put("fast_forward", serializedSetting("fast_forward", "2"));
        values.put("save_states", serializedSetting("save_states", "false"));
        values.put("fast_forward_shortcut", serializedSetting("fast_forward_shortcut", "off"));
        values.put("shortcut_menu", serializedSetting("shortcut_menu", "L3+R2"));
        values.put("shortcut_quit", serializedSetting("shortcut_quit", "FN+Start"));
        values.put("shortcut_swap", serializedSetting("shortcut_swap", "FN+L1"));
        values.put("shortcut_one_screen", serializedSetting("shortcut_one_screen", "FN+R1"));
        values.put("shortcut_dpad", serializedSetting("shortcut_dpad", "FN+Select"));
        values.put("shortcut_right_stick", serializedSetting("shortcut_right_stick", "R3"));
        values.put("local_wireless", serializedSetting("local_wireless", "false"));
        values.put("power", serializedSetting("power", "\"Performance\""));
        values.put("interpolate_to", serializedSetting("interpolate_to", "0"));
        values.put("show_fps", serializedSetting("show_fps", "false"));
        values.put("show_performance", serializedSetting("show_performance", "false"));
        values.put("show_clock", serializedSetting("show_clock", "true"));
        values.put("show_building", serializedSetting("show_building", "true"));
        values.put("show_saving", serializedSetting("show_saving", "true"));
        values.put("touch_speed", serializedSetting("touch_speed", "\"Normal\""));
        values.put("cursor", serializedSetting("cursor", "\"Auto\""));
        values.put("buttons", serializedSetting("buttons", "\"Nintendo\""));
        values.put("left_stick", serializedSetting("left_stick", "\"CirclePad\""));
        values.put("dpad", serializedSetting("dpad", "\"Dpad\""));
        values.put("right_stick", serializedSetting("right_stick", "\"CStick\""));
        values.put("reverse_tilt_x", serializedSetting("reverse_tilt_x", "false"));
        values.put("reverse_tilt_y", serializedSetting("reverse_tilt_y", "false"));
        values.put("camera_enabled", serializedSetting("camera_enabled", "true"));
        values.put("microphone_enabled", serializedSetting("microphone_enabled", "true"));
        values.put("amiibo_enabled", serializedSetting("amiibo_enabled", "true"));
        values.put("motion_enabled", serializedSetting("motion_enabled", "true"));
        values.put("gyro_sensitivity", serializedSetting("gyro_sensitivity", "100"));
        values.put("language", serializedSetting("language", "\"default\""));
        values.put("region", serializedSetting("region", "\"default\""));
        values.put("play_coins", Integer.toString(currentPlayCoins()));
        values.put("name", serializedSetting("name", "\"\""));
        values.put("haptics", Haptics.hapticsOff(this) ? "false" : "true");
        values.put("motion", Motion.motionReduced(this) ? "false" : "true");
        values.put("menu_tones", MenuFeel.tones(this) ? "true" : "false");
        values.put("smooth_experience", serializedSetting("smooth_experience", "false"));
        values.put("smooth_start_log", serializedSetting("smooth_start_log", "true"));
        values.put("smooth_warm", serializedSetting("smooth_warm", "true"));
        values.put("smooth_skip", serializedSetting("smooth_skip", "true"));
        boolean vulkanDefault = adrenoVulkanDefault();
        values.put("renderer", serializedSetting("renderer", vulkanDefault ? "vulkan" : "gles"));
        String gpuDriver = serializedSetting("gpu_driver", vulkanDefault ? "turnip" : "system");
        values.put("gpu_driver", gpuDriver);
        values.put("gpu_driver_label", GpuDrivers.label(gpuDriversDir(), gpuDriver));
        values.put("filter_choices", filterChoices());
        File config = new File(getFilesDir(), "config");
        if (new File(config, "vulkan.starting").exists() || new File(config, "vulkan.crashed").exists()) {
            values.put("renderer_note", "Vulkan crashed last time, using OpenGL ES.");
        }
        values.put("launcher_theme", Themes.current(this));
        values.put("popups_on", Popups.enabled(this) ? "true" : "false");
        values.put("popups_place", PopupQueue.PLACES[Popups.placeIndex(this)]);
        values.put("popups_time", PopupQueue.TIMES[Popups.timeIndex(this)]);
        values.put("popups_size", PopupQueue.SIZES[Popups.sizeIndex(this)]);
        values.put("popups_at_once", PopupQueue.AT_ONCE[Popups.atOnceIndex(this)]);
        values.put("panel_pad", String.valueOf(ControllerPrefs.panelPad(this)));
        List<PageModels.ProfileOptionDefault> profileOptions = new ArrayList<>();
        putGlobalSettingsSerialized(values, profileOptions);
        return new DeviceSettingsData(values, profileOptions);
    }

    /** Merge global game defaults and discovered profile options from native. */
    private void putGlobalSettingsSerialized(Map<String, String> values,
            List<PageModels.ProfileOptionDefault> profileOptions) {
        try {
            Builder.ensureNative();
            String encoded = GameSettingsBridge.globalSettingsSnapshot(
                    getFilesDir().getAbsolutePath());
            if (encoded == null || encoded.isEmpty()) return;
            JSONObject json = new JSONObject(encoded);
            values.put("advanced_override", json.optBoolean("override", false) ? "true" : "false");
            values.put("language", json.optString("language", "default"));
            values.put("region", json.optString("region", "default"));
            values.put("local_wireless", json.optString("local_wireless", "false"));
            values.put("room", json.optString("room", "off"));
            values.put("room_address", json.optString("room_address", ""));
            values.put("room_password", json.optBoolean("room_password", false) ? "true" : "false");
            values.put("wireless_peers", json.optString("wireless_peers", ""));
            values.put("wireless_port", json.optString("wireless_port", "24880"));
            values.put("favorites_summary", playerSummary(json.optJSONArray("favorites"), false));
            values.put("blocked_summary", playerSummary(json.optJSONArray("blocked"), true));
            for (String key : PageModels.ADVANCED_SETTING_KEYS) {
                String id = "advanced:" + key;
                if (json.has(id)) values.put(id, json.optString(id, ""));
            }
            JSONArray options = json.optJSONArray("profileOptions");
            if (options != null) {
                for (int i = 0; i < options.length(); i++) {
                    JSONObject option = options.getJSONObject(i);
                    JSONArray encodedChoices = option.getJSONArray("choices");
                    List<PageModels.Choice> choices = new ArrayList<>();
                    for (int choice = 0; choice < encodedChoices.length(); choice++) {
                        JSONObject encodedChoice = encodedChoices.getJSONObject(choice);
                        choices.add(new PageModels.Choice(
                                encodedChoice.getString("label"),
                                encodedChoice.getString("value")));
                    }
                    profileOptions.add(new PageModels.ProfileOptionDefault(
                            option.getString("id"), option.optString("gameTitle", ""),
                            option.getString("label"), option.optString("description", ""),
                            option.getString("value"), choices,
                            option.optBoolean("followsDefault", false)));
                }
            }
        } catch (LinkageError | RuntimeException | org.json.JSONException ignored) {
            // JDK / missing native: PageModels falls back to built-in game defaults.
        }
    }

    private String serializedSetting(String key, String fallback) {
        String value = setting(key, fallback).trim();
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private boolean strongSettingsDefaults() {
        String override = System.getenv("ZAKURO_STRONG");
        if ("1".equals(override)) return true;
        if ("0".equals(override)) return false;
        String cpuinfo = "";
        String meminfo = "";
        try {
            cpuinfo = new String(readAll(new File("/proc/cpuinfo")), StandardCharsets.UTF_8);
            meminfo = new String(readAll(new File("/proc/meminfo")), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
        if (cpuinfo.contains("vendor_id")) {
            for (String line : meminfo.split("\n")) {
                if (!line.startsWith("MemTotal:")) continue;
                String[] parts = line.substring("MemTotal:".length()).trim().split("\\s+");
                try {
                    return Long.parseLong(parts[0]) >= 6_815_744L;
                } catch (NumberFormatException | ArrayIndexOutOfBoundsException ignored) {
                    return false;
                }
            }
            return false;
        }
        try {
            Builder.ensureNative();
            return "fine".equals(Builder.judge().split("\n", 2)[0]);
        } catch (LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    private void applyDeviceSetting(String id, String value) {
        if ("language".equals(id) || "region".equals(id)
                || (id != null && id.startsWith("profile_option:"))) {
            try {
                Builder.ensureNative();
                if (!GameSettingsBridge.set(getFilesDir().getAbsolutePath(),
                        getFilesDir().getAbsolutePath(), "global:" + id, value)) {
                    Popups.warning(this, "Could not save global game default", "save-game-default");
                }
            } catch (LinkageError | RuntimeException error) {
                Popups.warning(this, "Could not save global game default", "save-game-default");
            }
        } else if ("library_view".equals(id)) {
            prefs().edit().putString("library_view",
                    HomeViews.key(HomeViews.fromKey(value))).apply();
            updateGameList();
        } else if ("orientation".equals(id)) {
            prefs().edit().putString("orientation", value).apply();
        } else if ("build_precache".equals(id)) {
            prefs().edit().putBoolean("build_precache", "true".equals(value)).apply();
        } else if ("aspect".equals(id)) {
            putSetting("aspect", "\"" + value + "\"");
        } else if ("widescreen".equals(id) || "layout".equals(id)
                || "filter".equals(id) || "small_corner".equals(id)
                || "small_size".equals(id) || "small_solid".equals(id)
                || "fast_forward".equals(id) || "save_states".equals(id)
                || "fast_forward_shortcut".equals(id) || "local_wireless".equals(id)
                || "shortcut_menu".equals(id) || "shortcut_quit".equals(id)
                || "shortcut_swap".equals(id) || "shortcut_one_screen".equals(id)
                || "shortcut_dpad".equals(id) || "shortcut_right_stick".equals(id)
                || "renderer".equals(id) || "gpu_driver".equals(id)
                || "room".equals(id) || "room_address".equals(id) || "room_password".equals(id)
                || "wireless_peers".equals(id) || "wireless_port".equals(id) || "name".equals(id)
                || "player_favorite".equals(id) || "player_block".equals(id)
                || "player_forget".equals(id)) {
            try {
                Builder.ensureNative();
                if (!GameSettingsBridge.set(getFilesDir().getAbsolutePath(),
                        getFilesDir().getAbsolutePath(), "global:" + id, value)) {
                    Popups.warning(this, "Could not save display setting", "save-display");
                }
            } catch (LinkageError | RuntimeException error) {
                Popups.warning(this, "Could not save display setting", "save-display");
            }
        } else if ("smooth".equals(id) || "resolution".equals(id)
                || "frame_cap".equals(id) || "interpolate_to".equals(id)
                || "show_fps".equals(id) || "show_performance".equals(id)
                || "show_clock".equals(id) || "show_building".equals(id)
                || "show_saving".equals(id) || "smooth_experience".equals(id)
                || "smooth_start_log".equals(id) || "smooth_warm".equals(id)
                || "smooth_skip".equals(id) || "reverse_tilt_x".equals(id)
                || "reverse_tilt_y".equals(id) || "camera_enabled".equals(id)
                || "microphone_enabled".equals(id) || "amiibo_enabled".equals(id)
                || "motion_enabled".equals(id)
                || "gyro_sensitivity".equals(id)) {
            putSetting(id, value);
        } else if ("touch-controls".equals(id)) {
            String mode = PageModels.touchControlsValue(value);
            if ("auto".equals(mode)) {
                putSetting("touch_controls", "\"auto\"");
            } else {
                putSetting("touch_controls", mode);
            }
            ControllerPrefs.touchMode(this,
                    "false".equals(mode) ? ControllerPrefs.TOUCH_OFF
                            : "true".equals(mode) ? ControllerPrefs.TOUCH_ON
                            : ControllerPrefs.TOUCH_AUTO);
        } else if ("panel-pad".equals(id)) {
            try {
                ControllerPrefs.panelPad(this, Integer.parseInt(value));
            } catch (NumberFormatException ignored) {
                ControllerPrefs.panelPad(this, PadPanel.OPEN_BOTH);
            }
        } else if ("power".equals(id) || "touch_speed".equals(id)
                || "cursor".equals(id) || "buttons".equals(id)
                || "left_stick".equals(id) || "dpad".equals(id)
                || "right_stick".equals(id)) {
            putSetting(id, "\"" + value + "\"");
        } else if ("bottom-screen".equals(id)) {
            prefs().edit().putBoolean(LauncherSecondDisplay.PREF_BOTTOM_SCREEN,
                    "true".equals(value)).apply();
            ensureLauncherSecondDisplay();
            if (launcherSecondDisplay != null) {
                launcherSecondDisplay.settingChanged();
            }
        } else if ("screens".equals(id)) {
            applySecondaryDisplaySetting(value);
            // In-game SecondScreen reads config/one-screen; refresh companion chrome.
            ensureLauncherSecondDisplay();
            if (launcherSecondDisplay != null) {
                launcherSecondDisplay.settingChanged();
            }
            updateLauncherSecondDisplay();
        } else if ("paused-menu-screen".equals(id)) {
            putSetting("menu_bottom_screen", "bottom".equals(value) ? "true" : "false");
        } else if ("haptics".equals(id)) {
            Haptics.setHapticsOff(this, !"true".equals(value));
            Haptics.refresh(this);
        } else if ("motion".equals(id)) {
            Motion.setMotionReduced(this, !"true".equals(value));
            Motion.refresh(this);
        } else if ("menu_tones".equals(id)) {
            MenuFeel.tones(this, "true".equals(value));
        } else if ("popups_on".equals(id)) {
            Popups.setEnabled(this, "true".equals(value));
            if (Popups.enabled(this)) Popups.sample(this);
        } else if ("popups_place".equals(id)) {
            Popups.setPlaceIndex(this, Popups.indexOf(PopupQueue.PLACES, value, 0));
            Popups.sample(this);
        } else if ("popups_time".equals(id)) {
            Popups.setTimeIndex(this, Popups.indexOf(PopupQueue.TIMES, value, 1));
            Popups.sample(this);
        } else if ("popups_size".equals(id)) {
            Popups.setSizeIndex(this, Popups.indexOf(PopupQueue.SIZES, value, 1));
            Popups.sample(this);
        } else if ("popups_at_once".equals(id)) {
            Popups.setAtOnceIndex(this, Popups.indexOf(PopupQueue.AT_ONCE, value, 0));
            Popups.sample(this);
        } else if (id != null && id.startsWith("advanced:")) {
            try {
                Builder.ensureNative();
                if (!GameSettingsBridge.set(getFilesDir().getAbsolutePath(),
                        getFilesDir().getAbsolutePath(), "global:" + id, value)) {
                    Popups.warning(this, "Could not save advanced setting", "save-advanced");
                }
            } catch (LinkageError | RuntimeException error) {
                Popups.warning(this, "Could not save advanced setting", "save-advanced");
            }
        } else if ("advanced-reset".equals(id)) {
            try {
                Builder.ensureNative();
                if (!GameSettingsBridge.set(getFilesDir().getAbsolutePath(),
                        getFilesDir().getAbsolutePath(), "global:advanced-reset", "default")) {
                    Popups.warning(this, "Could not reset advanced defaults", null);
                }
            } catch (LinkageError | RuntimeException error) {
                Popups.warning(this, "Could not reset advanced defaults", null);
            }
        }
    }

    /** Play Coins kept in settings.toml, or 42 before any game or edit. */
    private int currentPlayCoins() {
        return PlayCoins.parse(setting("play_coins", Integer.toString(PlayCoins.FIRST)));
    }

    private void editPlayCoins() {
        EditText coins = new EditText(this);
        coins.setSingleLine(true);
        coins.setHint("0 to 300");
        coins.setContentDescription("Play Coins");
        coins.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        PocketUi.halfScreenKeyboard(coins);
        coins.setTextColor(PocketUi.textColor(this));
        coins.setHintTextColor(PocketUi.mutedColor(this));
        coins.setText(Integer.toString(currentPlayCoins()));
        coins.setSelection(coins.length());
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(PocketUi.SPACE_6), dp(PocketUi.SPACE_2), dp(PocketUi.SPACE_6), 0);
        box.addView(coins, PocketUi.fill());
        PocketUi.dialog(this)
                .setTitle("Play Coins")
                .setMessage(Copy.get("play_coins"))
                .setView(box)
                .setPositiveButton("Save", (dialog, which) -> {
                    int next = PlayCoins.parse(coins.getText().toString());
                    putSetting("play_coins", Integer.toString(next));
                    deviceSection = deviceSectionIndex("system");
                    deviceNavFocused = false;
                    deviceFocusSectionId = "system";
                    deviceFocusItemId = "edit-play-coins";
                    deviceSettingFocusLabel = "Play Coins";
                    showDevice(true);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void editConsoleName() {
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("Console name");
        name.setContentDescription("Console name");
        name.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        PocketUi.halfScreenKeyboard(name);
        name.setTextColor(PocketUi.textColor(this));
        name.setHintTextColor(PocketUi.mutedColor(this));
        name.setText(serializedSetting("name", "\"\""));
        name.setSelection(name.length());
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(PocketUi.SPACE_6), dp(PocketUi.SPACE_2), dp(PocketUi.SPACE_6), 0);
        box.addView(name, PocketUi.fill());
        PocketUi.dialog(this)
                .setTitle("Console name")
                .setView(box)
                .setPositiveButton("Save", (dialog, which) -> {
                    putSetting("name", JSONObject.quote(name.getText().toString()));
                    deviceSection = deviceSectionIndex("system");
                    deviceNavFocused = false;
                    deviceFocusSectionId = "system";
                    deviceFocusItemId = "edit-console-name";
                    deviceSettingFocusLabel = "Console name";
                    showDevice(true);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String multiplayerSetting(String key, String fallback) {
        JSONObject play = playSettings();
        if (!play.has(key)) return serializedSetting(key, fallback);
        String value = play.optString(key, fallback);
        return value == null || value.isEmpty() ? fallback : value;
    }

    private void editSystemText(String title, String id, String current, boolean singleLine) {
        EditText field = new EditText(this);
        field.setSingleLine(singleLine);
        if (!singleLine) {
            field.setMinLines(3);
            field.setGravity(Gravity.TOP | Gravity.START);
        }
        if ("wireless_port".equals(id)) {
            field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        }
        PocketUi.halfScreenKeyboard(field);
        field.setText(current == null ? "" : current);
        field.setSelection(field.length());
        PocketUi.dialog(this).setTitle(title).setView(paddedDialogField(field))
                .setPositiveButton("Save", (dialog, which) -> {
                    applyDeviceSetting(id, field.getText().toString());
                    deviceSection = deviceSectionIndex("system");
                    deviceNavFocused = false;
                    deviceFocusSectionId = "system";
                    deviceFocusItemId = systemActionFor(id);
                    deviceSettingFocusLabel = title;
                    showDevice(true);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String systemActionFor(String id) {
        if ("wireless_peers".equals(id)) return "edit-wireless-peers";
        if ("wireless_port".equals(id)) return "edit-wireless-port";
        if ("room_address".equals(id)) return "edit-room-address";
        if ("room_password".equals(id)) return "edit-room-password";
        return id;
    }

    private void showSystemPlayers(boolean blocked) {
        JSONObject play = playSettings();
        JSONArray players = play.optJSONArray(blocked ? "blocked" : "favorites");
        LinearLayout page = PocketUi.page(this);
        AlertDialog[] open = new AlertDialog[1];
        if (players == null || players.length() == 0) {
            page.addView(PocketUi.small(this, blocked ? "No blocked players." : "No favorite players."));
        } else {
            LinearLayout list = PocketUi.listCard(this);
            for (int i = 0; i < players.length(); i++) {
                JSONObject player = players.optJSONObject(i);
                if (player == null) continue;
                String id = player.optString("id");
                String name = player.optString("name", id);
                list.addView(PocketUi.setting(this, "close", name, v -> {
                    applyDeviceSetting("player_forget", id + "\t" + name + "\t");
                    deviceSection = deviceSectionIndex("system");
                    deviceNavFocused = false;
                    deviceFocusSectionId = "system";
                    deviceFocusItemId = blocked ? "manage-blocked-players" : "manage-favorite-players";
                    deviceSettingFocusLabel = blocked ? "Blocked players" : "Favorite players";
                    if (open[0] != null) open[0].dismiss();
                    showDevice(true);
                    showSystemPlayers(blocked);
                }).value("Remove").view);
            }
            page.addView(list);
        }
        open[0] = PocketUi.dialog(this)
                .setTitle(blocked ? "Blocked players" : "Favorite players")
                .setView(page)
                .setPositiveButton("Done", null)
                .show();
    }

    private static String playerSummary(JSONArray players, boolean blocked) {
        if (players == null || players.length() == 0) {
            return blocked ? "No blocked players." : "No favorite players.";
        }
        if (players.length() == 1) {
            JSONObject player = players.optJSONObject(0);
            String name = player == null ? "" : player.optString("name", player.optString("id"));
            return name.isEmpty() ? "1 player" : name;
        }
        return players.length() + " players";
    }

    /** Legacy settings implementation retained for its existing focus and search helpers. */
    private void showDeviceLegacy(boolean shown) {
        if (!shown) {
            showLibrary();
            return;
        }
        devicePage.setVisibility(View.VISIBLE);
        devicePage.requestApplyInsets();
        gamesPage.setVisibility(View.GONE);
        showBackChrome("Settings", this::showLibrary);
        LinearLayout page = settingsColumn();
        PocketUi.padPage(page);
        TextView subtitle = PocketUi.body(this, "Applies to every game");
        subtitle.setTextColor(PocketUi.mutedColor(this));
        subtitle.setPadding(0, 0, 0, dp(PocketUi.SPACE_2));
        page.addView(subtitle);
        EditText settingsSearch = new EditText(this);
        settingsSearch.setSingleLine(true);
        settingsSearch.setTextColor(PocketUi.textColor(this));
        settingsSearch.setHintTextColor(PocketUi.mutedColor(this));
        settingsSearch.setHint("Search settings");
        settingsSearch.setContentDescription("Search settings");
        settingsSearch.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        settingsSearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        PocketUi.halfScreenKeyboard(settingsSearch);
        PocketUi.padField(settingsSearch);
        settingsSearch.setBackground(PocketUi.round(this, PocketUi.background(this),
                PocketUi.RADIUS_CONTROL, PocketUi.outlineColor(this), 1));
        page.addView(settingsSearch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(PocketUi.CONTROL_MIN)));
        settingsSearch.setText(deviceSearchText);
        settingsSearch.setOnFocusChangeListener((view, focused) -> {
            if (focused) {
                deviceNavFocused = false;
                deviceFocusKey = "";
                updateLauncherSecondDisplay();
            }
        });
        TextView prompt = PocketUi.small(this, "D-pad: move · A / Enter: choose · B / Back: return");
        prompt.setPadding(0, dp(PocketUi.SPACE_2), 0, dp(PocketUi.SPACE_2));
        page.addView(prompt);

        Map<String, LinearLayout> groups = new LinkedHashMap<>();
        for (String section : DEVICE_SECTIONS) {
            LinearLayout group = settingsGroup(section);
            groups.put(section, group);
        }
        LinearLayout libraryGroup = groups.get("Library");
        File gameRoot = configuredGameRoot();
        TextView discovery = PocketUi.body(this, gameRoot == null
                ? "Choose a packs folder. Settled title folders appear in the library without building."
                : "Packs: " + gameRoot.getPath() + ". Listed automatically; build dumps from the originals folder when you want.");
        discovery.setTextColor(PocketUi.mutedColor(this));
        addSearchable(libraryGroup, discovery, "discover scan packs game folder");
        Button rescanGames = button("Rescan game packs", v -> {
            refresh();
            Popups.info(this, games.size() + " games in library", null);
        });
        addSearchable(libraryGroup, rescanGames, "rescan refresh discover packs game folders");
        Button freeUp = button("Free up space", v -> freeUpSpace());
        freeUp.setMinimumHeight(dp(PocketUi.CONTROL_MIN));
        addSearchable(libraryGroup, freeUp,
                "free up space delete original dump rom 3ds cia storage");
        int legacyHiddenCount = LibraryExclusion.hidden(prefs()).size();
        TextView hiddenSummary = PocketUi.body(this, LibraryExclusionIds.summary(legacyHiddenCount));
        hiddenSummary.setTextColor(PocketUi.mutedColor(this));
        addSearchable(libraryGroup, hiddenSummary, "hidden remove from list restore packs");
        Button restoreHidden = button("Show hidden games", v -> showHiddenGames());
        addSearchable(libraryGroup, restoreHidden, "show hidden restore unhide remove from list");

        LinearLayout storageGroup = groups.get("Storage");
        TextView storageSummaryView = PocketUi.body(this, storageSummary());
        storageSummaryView.setTextColor(PocketUi.mutedColor(this));
        addSearchable(storageGroup, storageSummaryView, "packs folder settled games library");
        TextView originalsSummaryView = PocketUi.body(this, originalsSummaryText());
        originalsSummaryView.setTextColor(PocketUi.mutedColor(this));
        addSearchable(storageGroup, originalsSummaryView, "original dumps loose roms folder");
        Button choosePacks = button("Choose packs folder", v -> requestFolderSelection("game_root", null));
        choosePacks.setMinimumHeight(dp(PocketUi.CONTROL_MIN));
        addSearchable(storageGroup, choosePacks, "packs folder settled games library game.3ds");
        Button chooseOriginals = button("Choose originals folder",
                v -> requestFolderSelection("originals_root", null));
        chooseOriginals.setMinimumHeight(dp(PocketUi.CONTROL_MIN));
        addSearchable(storageGroup, chooseOriginals, "original dumps loose roms 3ds cia folder");
        Button storageBreakdown = button("Storage breakdown", v -> showStorageUsage());
        storageBreakdown.setMinimumHeight(dp(PocketUi.CONTROL_MIN));
        addSearchable(storageGroup, storageBreakdown, "storage utilization total per game breakdown");

        LinearLayout displayGroup = groups.get("Screen & display");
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
        java.util.List<PageModels.Choice> resolutionChoices = PageModels.resolutionChoices();
        String[] resolutions = new String[resolutionChoices.size()];
        String[] resolutionValues = new String[resolutionChoices.size()];
        for (int i = 0; i < resolutionChoices.size(); i++) {
            resolutions[i] = resolutionChoices.get(i).label;
            resolutionValues[i] = resolutionChoices.get(i).value;
        }
        int resolution = 0;
        String currentResolution = setting("resolution", "1.0");
        for (int i = 0; i < resolutionValues.length; i++) {
            if (resolutionValues[i].equals(currentResolution)
                    || ("1.0".equals(resolutionValues[i]) && "1".equals(currentResolution))) {
                resolution = i;
                break;
            }
        }
        addSearchable(displayGroup, choice("Resolution", "How sharp the 3D is drawn, times the 3DS's own. Higher takes more of the GPU.",
                resolutions, Math.max(0, Math.min(resolution, resolutions.length - 1)), true,
                which -> putSetting("resolution", resolutionValues[which])),
                "resolution sharp 3d gpu native scale");
        addSearchable(displayGroup, choice("Widescreen", Copy.get("widescreen"),
                new String[] {"Auto", "On", "Off"},
                indexOf(new String[] {"Auto", "On", "Off"},
                        setting("widescreen", "\"Auto\"").replace("\"", "")), true,
                which -> applyDeviceSetting("widescreen",
                        new String[] {"Auto", "On", "Off"}[which])),
                "widescreen 16:9 thor auto 5:3");
        java.util.List<PageModels.Choice> filters = PageModels.filterChoices(filterChoices());
        String[] filterLabels = new String[filters.size()];
        String[] filterValues = new String[filters.size()];
        String currentFilter = setting("filter", "\"\"").replace("\"", "");
        if (currentFilter.isEmpty()) currentFilter = "off";
        int filterAt = 0;
        for (int i = 0; i < filters.size(); i++) {
            filterLabels[i] = filters.get(i).label;
            filterValues[i] = filters.get(i).value;
            if (filterValues[i].equals(currentFilter)) filterAt = i;
        }
        addSearchable(displayGroup, choice("Filter", Copy.get("filter"),
                filterLabels, filterAt, true,
                which -> applyDeviceSetting("filter", filterValues[which])),
                "filter lcd grid scanlines import");
        addSearchable(displayGroup, button("Import filters", v -> startFilterImport()),
                "import filters shader");
        addSearchable(displayGroup, choice("Smooth scaling", "Blends the pixels as the screens are scaled to fit. Off is sharper, with uneven pixels.",
                new String[] {"On", "Off"}, "false".equals(setting("smooth", "true")) ? 1 : 0, true,
                which -> putSetting("smooth", which == 0 ? "true" : "false")),
                "smooth scaling blends pixels sharp");
        boolean second = DisplayScreens.available(this);
        boolean bottomOn = LauncherSecondDisplay.bottomScreenEnabled(this);
        addSearchable(displayGroup, choice("Bottom screen",
                second
                        ? (bottomOn
                                ? "On: a second screen shows the library game you are on, with Play and its page. Tap Off to leave that screen to Android."
                                : "Off: a second screen shows Android's own launcher while you are here. Tap On to use it for Apricot Native.")
                        : "For handhelds with a second display. This one has one.",
                new String[] {"On", "Off"}, bottomOn ? 0 : 1, second,
                which -> {
                    prefs().edit().putBoolean(LauncherSecondDisplay.PREF_BOTTOM_SCREEN, which == 0)
                            .apply();
                    ensureLauncherSecondDisplay();
                    if (launcherSecondDisplay != null) {
                        launcherSecondDisplay.settingChanged();
                    }
                }), "bottom screen second display launcher companion android");
        addSearchable(displayGroup, choice("Secondary display", second
                        ? "Off: both 3DS screens on main (layouts apply, docked). Bottom/Top: that screen on the companion."
                        : "For handhelds with a second display. This one has one.",
                new String[] {"Off (both on main)", "Bottom screen", "Top screen"},
                secondaryDisplayChoiceIndex(), second,
                which -> applySecondaryDisplaySetting(
                        which == 0 ? "off" : which == 2 ? "top" : "bottom")),
                "screens secondary display azahar bottom top docked");
        addSearchable(displayGroup, choice("Paused menu screen",
                second ? "Show the in-game menu over the bottom screen while paused. Both game screens stay in place; B, Back or Menu resumes the game."
                        : "Needs an active second display. Without one, the menu stays on the main screen.",
                new String[] {"Main screen", "Bottom screen"}, "true".equals(setting("menu_bottom_screen", "false")) ? 1 : 0, second,
                which -> putSetting("menu_bottom_screen", which == 1 ? "true" : "false")),
                "paused menu overlay second display bottom screen");

        LinearLayout controlsGroup = groups.get("Controls");
        String touchMode = PageModels.touchControlsValue(setting("touch_controls", "\"auto\""));
        int touchWhich = "false".equals(touchMode) ? 2 : "true".equals(touchMode) ? 1 : 0;
        addSearchable(controlsGroup, choice("Touch controls",
                "Buttons and a circle pad on the screen. Auto hides them while a gamepad is connected or used.",
                new String[] {"Auto", "On", "Off"}, touchWhich, true,
                which -> {
                    String value = which == 2 ? "false" : which == 1 ? "true" : "\"auto\"";
                    putSetting("touch_controls", value);
                    ControllerPrefs.touchMode(Launcher.this, which);
                }),
                "touch controls buttons circle pad gamepad auto");
        addSearchable(controlsGroup, ControllerDiagnosticsActivity.settingsEntry(this).view,
                "controllers gamepad test input mapping buttons sticks");
        addSearchable(controlsGroup, choice("Controller: pause menu",
                "How a controller opens the in-game pause menu.",
                PadPanel.OPEN_NAMES, ControllerPrefs.panelPad(this), true,
                which -> ControllerPrefs.panelPad(Launcher.this, which)),
                "controller pause menu home select start hold");
        addSearchable(controlsGroup, PocketUi.action(this, "controller", "Quick menu button",
                PocketUi.Kind.TONAL, v -> QuickButton.row(Launcher.this, null)),
                "quick menu button controller thor pause");
        LinearLayout diagnosticsGroup = groups.get("Diagnostics");
        Button copyLogs = button("Copy game logs to Downloads", v -> copyLogs());
        copyLogs.setMinimumHeight(dp(PocketUi.CONTROL_MIN));
        addSearchable(diagnosticsGroup, copyLogs, "copy game logs to downloads diagnostics report");

        TextView noResults = PocketUi.body(this, "No matching settings.");
        noResults.setTextColor(PocketUi.mutedColor(this));
        noResults.setPadding(dp(PocketUi.SPACE_4), dp(PocketUi.SPACE_5),
                dp(PocketUi.SPACE_4), dp(PocketUi.SPACE_3));
        noResults.setTag("device-settings-empty");
        noResults.setVisibility(View.GONE);
        LinearLayout content = settingsColumn();
        for (String section : DEVICE_SECTIONS) {
            content.addView(groups.get(section), PocketUi.gapBottom(this, PocketUi.SPACE_3));
        }
        content.addView(noResults);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content);
        boolean wide = getResources().getConfiguration().screenWidthDp >= 600;
        List<Button> navigation = new ArrayList<>();
        List<String> visibleSections = new ArrayList<>();
        Spinner selector = null;
        if (wide) {
            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout rail = settingsColumn();
            rail.setPadding(0, dp(PocketUi.SPACE_1), dp(PocketUi.SPACE_3), 0);
            for (int i = 0; i < DEVICE_SECTIONS.length; i++) {
                final int index = i;
                Button item = settingsNavButton(DEVICE_SECTIONS[i], i == deviceSection, v -> {
                    deviceSection = index;
                    updateDeviceNavigation(navigation, null, visibleSections, groups, deviceSection);
                    scrollSettingsTo(groups.get(DEVICE_SECTIONS[index]), scroll, true);
                    updateLauncherSecondDisplay();
                });
                item.setOnFocusChangeListener((view, focused) -> {
                    if (focused) {
                        deviceNavFocused = true;
                        deviceSection = index;
                        updateDeviceNavigation(navigation, null, visibleSections, groups, deviceSection);
                        scrollSettingsTo(groups.get(DEVICE_SECTIONS[index]), scroll, false);
                        updateLauncherSecondDisplay();
                    }
                });
                navigation.add(item);
                rail.addView(item, settingsButtonParams());
            }
            ScrollView railScroll = new ScrollView(this);
            railScroll.setFillViewport(true);
            railScroll.setVerticalScrollBarEnabled(true);
            railScroll.addView(rail, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            body.addView(railScroll, new LinearLayout.LayoutParams(dp(176),
                    ViewGroup.LayoutParams.MATCH_PARENT));
            body.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
            page.addView(body, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        } else {
            selector = spinner(DEVICE_SECTIONS);
            selector.setOnFocusChangeListener((view, focused) -> {
                if (focused) {
                    deviceNavFocused = true;
                    updateLauncherSecondDisplay();
                }
            });
            selector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                    if (position >= 0 && position < visibleSections.size()) {
                        String section = visibleSections.get(position);
                        deviceSection = sectionIndex(section);
                        updateDeviceNavigation(navigation, null, visibleSections,
                                groups, deviceSection);
                        scrollSettingsTo(groups.get(section), scroll, true);
                        updateLauncherSecondDisplay();
                    }
                }

                @Override
                public void onNothingSelected(android.widget.AdapterView<?> parent) {}
            });
            page.addView(selector, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(PocketUi.CONTROL_MIN)));
            page.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }
        final Spinner sectionSelector = selector;
        trackDeviceFocus(content, navigation, sectionSelector, visibleSections, groups);
        devicePage.removeAllViews();
        devicePage.addView(page);
        page.setBackgroundColor(PocketUi.background(this));
        PocketUi.enter(page);
        settingsSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                deviceSearchText = value.toString();
                boolean searchHadFocus = settingsSearch.hasFocus();
                filterDeviceSettings(content, deviceSearchText);
                updateDeviceNavigation(navigation, sectionSelector, visibleSections, groups, deviceSection);
                updateLauncherSecondDisplay();
                if (searchHadFocus) {
                    settingsSearch.post(settingsSearch::requestFocus);
                }
            }

            @Override
            public void afterTextChanged(Editable value) {}
        });
        filterDeviceSettings(content, deviceSearchText);
        updateDeviceNavigation(navigation, sectionSelector, visibleSections, groups, deviceSection);
        page.post(() -> {
            View restore = null;
            if (deviceNavFocused) {
                if (sectionSelector != null) {
                    restore = sectionSelector;
                } else if (deviceSection >= 0 && deviceSection < navigation.size()) {
                    restore = navigation.get(deviceSection);
                }
                if (restore != null && restore.getVisibility() != View.VISIBLE) {
                    restore = null;
                }
            }
            if (restore == null) {
                restore = findDeviceFocus(content, deviceFocusKey);
            }
            if (restore == null) {
                restore = firstFocusable(groups.get(DEVICE_SECTIONS[Math.max(0,
                        Math.min(deviceSection, DEVICE_SECTIONS.length - 1))]));
            }
            if (restore != null) {
                restore.requestFocus();
            }
        });
        updateLauncherSecondDisplay();
    }

    private int sectionIndex(String section) {
        for (int i = 0; i < DEVICE_SECTIONS.length; i++) {
            if (DEVICE_SECTIONS[i].equals(section)) {
                return i;
            }
        }
        return 0;
    }

    private void updateDeviceNavigation(List<Button> navigation, Spinner selector,
            List<String> visibleSections, Map<String, LinearLayout> groups, int selected) {
        List<String> previousSections = new ArrayList<>(visibleSections);
        visibleSections.clear();
        for (int i = 0; i < DEVICE_SECTIONS.length; i++) {
            String name = DEVICE_SECTIONS[i];
            boolean matches = hasVisibleDeviceRow(groups.get(name));
            if (matches) {
                visibleSections.add(name);
            }
            if (i < navigation.size()) {
                navigation.get(i).setVisibility(matches ? View.VISIBLE : View.GONE);
                styleSelected(navigation.get(i), i == selected);
            }
        }
        if (visibleSections.isEmpty()) {
            for (String section : DEVICE_SECTIONS) {
                groups.get(section).setVisibility(View.GONE);
            }
            if (selector != null) {
                selector.setVisibility(View.GONE);
            }
            return;
        }
        if (selector != null) {
            selector.setVisibility(View.VISIBLE);
        }
        if (selected < 0 || selected >= DEVICE_SECTIONS.length
                || !visibleSections.contains(DEVICE_SECTIONS[selected])) {
            selected = sectionIndex(visibleSections.get(0));
            deviceSection = selected;
        }
        for (String section : DEVICE_SECTIONS) {
            groups.get(section).setVisibility(
                    section.equals(DEVICE_SECTIONS[selected]) ? View.VISIBLE : View.GONE);
        }
        if (selector != null) {
            int visibleIndex = visibleSections.indexOf(DEVICE_SECTIONS[selected]);
            if (!previousSections.equals(visibleSections)) {
                ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                        android.R.layout.simple_spinner_item, visibleSections);
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                selector.setAdapter(adapter);
            }
            selector.setSelection(Math.max(0, visibleIndex));
        }
    }

    private boolean hasVisibleDeviceRow(LinearLayout group) {
        for (int i = 1; i < group.getChildCount(); i++) {
            if (group.getChildAt(i).getVisibility() == View.VISIBLE) {
                return true;
            }
        }
        return false;
    }

    private void trackDeviceFocus(View view, List<Button> navigation, Spinner selector,
            List<String> visibleSections, Map<String, LinearLayout> groups) {
        String key = deviceFocusKey(view);
        if (view.isFocusable() && key != null) {
            view.setOnFocusChangeListener((focusedView, focused) -> {
                if (!focused) {
                    return;
                }
                deviceNavFocused = false;
                deviceFocusKey = key;
                String section = key.substring(0, key.indexOf(':'));
                deviceSection = sectionIndex(section);
                updateDeviceNavigation(navigation, selector, visibleSections,
                        groups, deviceSection);
                if (selector != null) {
                    int visibleIndex = visibleSections.indexOf(section);
                    if (visibleIndex >= 0) {
                        selector.setSelection(visibleIndex);
                    }
                }
                updateLauncherSecondDisplay();
            });
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                trackDeviceFocus(group.getChildAt(i), navigation, selector, visibleSections, groups);
            }
        }
    }

    private View findDeviceFocus(View view, String key) {
        if (key != null && !key.isEmpty() && key.equals(deviceFocusKey(view))
                && view.getVisibility() == View.VISIBLE && view.isEnabled() && view.isFocusable()) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findDeviceFocus(group.getChildAt(i), key);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private String deviceFocusKey(View view) {
        Object tag = view.getTag();
        if (tag instanceof DeviceSettingTag) {
            return ((DeviceSettingTag) tag).key;
        }
        return tag instanceof String ? (String) tag : null;
    }

    private String storageSummary() {
        File root = configuredGameRoot();
        if (root == null) {
            return !games.isEmpty()
                    ? "No packs folder yet. Games are still under old app storage — choose a user-accessible packs folder."
                    : "No packs folder yet. Choose where built game packs should live.";
        }
        StorageUsage.OutputSpace space = packsRootSpace;
        if (space == null) return root.getPath() + " · Checking available space…";
        if (!space.error.isEmpty()) return "Chosen packs folder is unavailable: " + root.getPath();
        return root.getPath() + " · " + StorageUsage.format(space.freeBytes) + " free";
    }

    private List<StorageUsage.Paths> storagePaths(List<File> gameFolders) {
        List<StorageUsage.Paths> paths = new ArrayList<>();
        File originalsRoot = configuredOriginalsRoot();
        File packsRoot = configuredGameRoot();
        for (File folder : gameFolders) {
            if (LibraryCoverage.underRoot(folder, originalsRoot)
                    && !LibraryCoverage.underRoot(folder, packsRoot)) {
                continue;
            }
            paths.add(storagePathsForGame(folder));
        }
        return paths;
    }

    private StorageUsage.Paths storagePathsForGame(File folder) {
        File save = null;
        String saveError = "";
        String saveOverride = prefs().getString(FolderLocations.saveKey(folder.getName()), null);
        String saveRoot = prefs().getString(FolderLocations.SAVE_ROOT, null);
        try {
            save = saveDirectory(folder);
        } catch (IOException | SecurityException error) {
            saveError = folder.getPath() + " saves — "
                    + (error.getMessage() == null ? "unavailable" : error.getMessage());
        }
        String buildOverride = prefs().getString(FolderLocations.buildKey(folder.getName()), null);
        String buildRoot = prefs().getString(FolderLocations.BUILD_ROOT, null);
        File buildFolder = shaderDataDirectory(folder);
        if (buildFolder == null) buildFolder = new File(folder, "data");
        return new StorageUsage.Paths(folder.getName(), folder, save,
                buildFolder, codeFor(folder.getName()), saveError, "", "",
                name(folder), !isEmpty(saveOverride) || !isEmpty(saveRoot),
                !isEmpty(buildOverride) || !isEmpty(buildRoot), false);
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }

    private List<File> reclaimableOriginalPaths(List<File> gameFolders, List<File> dumpFiles) {
        List<File> originals = new ArrayList<>(dumpFiles);
        File originalsRoot = configuredOriginalsRoot();
        File packsRoot = configuredGameRoot();
        if (originalsRoot != null) {
            for (File folder : gameFolders) {
                if (LibraryCoverage.underRoot(folder, originalsRoot)
                        && !LibraryCoverage.underRoot(folder, packsRoot)) {
                    originals.add(folder);
                }
            }
        }
        return originals;
    }

    private void requestStorageUsageRefresh() {
        requestStorageUsageRefresh(null);
    }

    private void requestStorageUsageRefresh(Consumer<StorageUsage.Report> whenReady) {
        if (whenReady != null) storageReportWaiters.add(whenReady);
        if (storageScanInFlight) {
            storageScanPending = true;
            return;
        }
        storageScanInFlight = true;
        List<File> gameFolders = new ArrayList<>(games);
        List<File> dumpFiles = new ArrayList<>(looseDumps);
        new Thread(() -> {
            List<StorageUsage.Paths> paths = storagePaths(gameFolders);
            List<File> originals = reclaimableOriginalPaths(gameFolders, dumpFiles);
            StorageUsage.Report report = StorageUsage.measure(paths, originals);
            File packsRoot = configuredGameRoot();
            File originalsRoot = configuredOriginalsRoot();
            StorageUsage.OutputSpace packsSpace = StorageUsage.measureRoot(packsRoot);
            StorageUsage.OutputSpace originalsSpace = StorageUsage.measureRoot(originalsRoot);
            List<String> rootErrors = new ArrayList<>();
            if (packsRoot != null && !packsSpace.error.isEmpty()) rootErrors.add(packsSpace.error);
            if (originalsRoot != null && !originalsSpace.error.isEmpty()) {
                rootErrors.add(originalsSpace.error);
            }
            if (!rootErrors.isEmpty()) {
                report = new StorageUsage.Report(report.totalBytes,
                        report.games, report.originals, rootErrors);
            }
            StorageUsage.Report measuredReport = report;
            runOnUiThread(() -> {
                storageScanInFlight = false;
                storageUsageReport = measuredReport;
                packsRootSpace = packsSpace;
                originalsRootSpace = originalsSpace;
                if (storageScanPending) {
                    storageScanPending = false;
                    requestStorageUsageRefresh();
                    return;
                }
                List<Consumer<StorageUsage.Report>> waiters =
                        new ArrayList<>(storageReportWaiters);
                storageReportWaiters.clear();
                for (Consumer<StorageUsage.Report> waiter : waiters) {
                    waiter.accept(measuredReport);
                }
                if (!isFinishing() && !isDestroyed() && devicePage != null
                        && devicePage.getVisibility() == View.VISIBLE
                        && !gameSettingsPageVisible && !gameOverviewVisible) {
                    showDevice(true);
                }
            });
        }, "ApricotStorageUsage").start();
    }

    private void showStorageUsage() {
        AlertDialog loading = PocketUi.dialog(this).setTitle("Storage breakdown")
                .setMessage("Measuring installed game data and loose originals…")
                .setNegativeButton("Cancel", null)
                .create();
        loading.show();
        requestStorageUsageRefresh(report -> {
            boolean stillShowing = loading.isShowing();
            if (stillShowing) loading.dismiss();
            if (!stillShowing) return;
            if (isFinishing() || isDestroyed()) return;
            StorageBreakdownDialog.show(this, report);
        });
    }

    private LinearLayout settingsGroup(String title) {
        LinearLayout group = PocketUi.card(this);
        TextView heading = PocketUi.heading(this, title);
        group.addView(heading);
        group.setTag("device-settings-group");
        return group;
    }

    private void addSearchable(LinearLayout group, View setting, String searchTerms) {
        String category = ((TextView) group.getChildAt(0)).getText().toString();
        StringBuilder terms = new StringBuilder(category).append(' ').append(searchTerms);
        appendSearchText(setting, terms);
        String key = category + ":" + firstSettingsText(setting);
        tagDeviceRow(setting, key);
        setting.setTag(new DeviceSettingTag(key, terms.toString().toLowerCase(Locale.ROOT),
                settingDescription(setting)));
        group.addView(setting);
    }

    private String settingDescription(View setting) {
        if (!(setting instanceof ViewGroup)) {
            return "";
        }
        int textCount = 0;
        ViewGroup group = (ViewGroup) setting;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof TextView && ++textCount == 2) {
                return ((TextView) child).getText().toString();
            }
        }
        return "";
    }

    private DeviceSettingTag findDeviceSetting(View view, String key) {
        Object tag = view.getTag();
        if (tag instanceof DeviceSettingTag && ((DeviceSettingTag) tag).key.equals(key)) {
            return (DeviceSettingTag) tag;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                DeviceSettingTag found = findDeviceSetting(group.getChildAt(i), key);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private String deviceSettingLabel(String key) {
        int separator = key.indexOf(':');
        return separator < 0 ? key : key.substring(separator + 1);
    }

    private String deviceSettingValue(DeviceSettingTag setting) {
        if (setting.key.endsWith(":Choose folders") || setting.key.endsWith(":Storage breakdown")) {
            return storageSummary();
        }
        Button selected = selectedChoice(devicePage, setting.key);
        return selected == null ? "" : selected.getText().toString();
    }

    private Button selectedChoice(View view, String key) {
        Object tag = view.getTag();
        if (tag instanceof String && key.equals(tag)
                && view instanceof Button && view.isSelected()) {
            return (Button) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                Button found = selectedChoice(group.getChildAt(i), key);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private String firstSettingsText(View view) {
        if (view instanceof TextView) {
            return ((TextView) view).getText().toString();
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                String found = firstSettingsText(group.getChildAt(i));
                if (!found.isEmpty()) {
                    return found;
                }
            }
        }
        return "";
    }

    private void tagDeviceRow(View view, String key) {
        view.setTag(key);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                tagDeviceRow(group.getChildAt(i), key);
            }
        }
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

    private void filterDeviceSettings(LinearLayout content, String query) {
        String needle = query.trim().toLowerCase(Locale.ROOT);
        boolean hasVisibleGroup = false;
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            if ("device-settings-empty".equals(child.getTag())) {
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
                if (!matches && tag instanceof DeviceSettingTag) {
                    matches = true;
                    String terms = ((DeviceSettingTag) tag).searchTerms;
                    for (String term : needle.split("\\s+")) {
                        if (!terms.contains(term)) {
                            matches = false;
                            break;
                        }
                    }
                }
                item.setVisibility(matches ? View.VISIBLE : View.GONE);
                hasMatch |= matches;
            }
            group.setVisibility(hasMatch ? View.VISIBLE : View.GONE);
            hasVisibleGroup |= hasMatch;
        }
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            if ("device-settings-empty".equals(child.getTag())) {
                child.setVisibility(!needle.isEmpty() && !hasVisibleGroup ? View.VISIBLE : View.GONE);
            }
        }
    }

    /** Export the existing latest-game bundle, or a report for one title. */
    private void copyLogs() {
        copyLogs(null, false);
    }

    private void startReportSave(File selectedGame) {
        if (reportSavePending) return;
        reportSavePending = true;
        pendingReportSaveGame = selectedGame;
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, selectedGame == null
                        ? "apricot-native-logs.txt"
                        : "apricot-native-" + selectedGame.getName() + "-report.txt");
        try {
            startActivityForResult(create, SAVE_REPORT);
        } catch (android.content.ActivityNotFoundException error) {
            pendingReportSaveGame = null;
            reportSavePending = false;
            Popups.warning(this, "No document picker is available to save the report.",
                    "save-report");
        }
    }

    private void writeDiagnosticReport(Uri destination, File selectedGame) {
        inBackground("Saving report", progress -> {
            File game = selectedGame == null ? mostRecentGame() : selectedGame;
            String report = selectedGame == null
                    ? buildLogBundle(game) : buildDiagnosticReport(selectedGame);
            try (OutputStream output = getContentResolver().openOutputStream(destination, "wt")) {
                if (output == null) {
                    throw new IOException("the document provider did not open the report");
                }
                output.write(report.getBytes(StandardCharsets.UTF_8));
            }
            return "Diagnostic report saved";
        });
    }

    private void shareReport(File selectedGame) {
        copyLogs(selectedGame, true);
    }

    private void copyLogs(File selectedGame, boolean share) {
        new Thread(() -> {
            File game = selectedGame == null ? mostRecentGame() : selectedGame;
            String report = selectedGame == null ? buildLogBundle(game) : buildDiagnosticReport(game);
            String filename = selectedGame == null ? "apricot-native-logs.txt"
                    : "apricot-native-" + selectedGame.getName() + "-report.txt";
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
                if (share) {
                    Uri reportUri = copy;
                    runOnUiThread(() -> {
                        Intent send = new Intent(Intent.ACTION_SEND);
                        send.setType("text/plain");
                        send.putExtra(Intent.EXTRA_SUBJECT, selectedGame == null
                                ? "Apricot Native diagnostic report"
                                : "Apricot Native report: " + name(selectedGame));
                        send.putExtra(Intent.EXTRA_STREAM, reportUri);
                        send.setClipData(android.content.ClipData.newRawUri("Game report", reportUri));
                        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try {
                            startActivity(Intent.createChooser(send, "Share diagnostic report"));
                        } catch (android.content.ActivityNotFoundException error) {
                            Popups.info(this, "No app can share this report", null);
                        }
                    });
                    return;
                }
                said = game == null ? "No game log yet, Android's notes copied to Downloads"
                        : "Logs copied to Downloads as " + filename;
            } catch (IOException e) {
                said = (share ? "Could not prepare the report, " : "Could not copy the logs, ")
                        + e.getMessage();
            }
            String shown = said;
            runOnUiThread(() -> {
                if (shown.startsWith("Could not")) {
                    Popups.warning(this, shown, share ? "share-report" : "copy-logs");
                } else {
                    Popups.success(this, shown, "copy-logs");
                }
            });
        }).start();
    }

    private String buildLogBundle(File game) {
        StringBuilder report = new StringBuilder("Apricot Native " + version() + ", "
                + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + "\n");
        appendExitInfo(report);
        appendBuildTrace(report);
        appendGameLogs(report, game);
        return report.toString();
    }

    private String buildDiagnosticReport(File game) {
        StringBuilder report = new StringBuilder("Apricot Native game report\n")
                .append(gameDiagnosticSummary(game)).append("\n\nRecent Android process exits:\n");
        appendExitInfo(report);
        appendBuildTrace(report);
        appendGameLogs(report, game);
        return report.toString();
    }

    private void appendBuildTrace(StringBuilder report) {
        report.append("\n== build-start.log ==\n");
        report.append(BuildTrace.readForReport(this));
    }

    private static String exitReasonName(int reason) {
        switch (reason) {
            case 1: return "EXIT_SELF";
            case 2: return "SIGNALED";
            case 3: return "LOW_MEMORY";
            case 4: return "CRASH";
            case 5: return "CRASH_NATIVE";
            case 6: return "ANR";
            case 7: return "INITIALIZATION";
            case 8: return "PERMISSION_CHANGE";
            case 9: return "EXCESSIVE_RESOURCE_USAGE";
            case 10: return "USER_REQUESTED";
            case 11: return "USER_STOPPED";
            case 12: return "DEPENDENCY_DIED";
            case 13: return "OTHER";
            case 14: return "FREEZER";
            default: return "UNKNOWN";
        }
    }

    private void appendExitInfo(StringBuilder report) {
        for (android.app.ApplicationExitInfo exit : getSystemService(ActivityManager.class)
                .getHistoricalProcessExitReasons(null, 0, 20)) {
            String description = exit.getDescription();
            if (description == null || description.isEmpty()) {
                description = "no description";
            }
            report.append(exit.getProcessName()).append(" ended ")
                    .append(new java.util.Date(exit.getTimestamp())).append(", reason ")
                    .append(exit.getReason()).append('(').append(exitReasonName(exit.getReason()))
                    .append("), status ").append(exit.getStatus())
                    .append(", importance ").append(exit.getImportance())
                    .append(", ").append(description).append('\n');
            try {
                java.io.InputStream trace = exit.getTraceInputStream();
                if (trace == null) {
                    continue;
                }
                ByteArrayOutputStream sink = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int n;
                while ((n = trace.read(chunk)) > 0) {
                    sink.write(chunk, 0, n);
                    if (sink.size() > 8000) {
                        break;
                    }
                }
                trace.close();
                String text = sink.toString(StandardCharsets.UTF_8.name()).trim();
                if (text.isEmpty()) {
                    continue;
                }
                report.append("--- exit trace ---\n").append(text).append('\n');
            } catch (IOException ignored) {
            }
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
        for (File folder : games) {
            File log = new File(folder, "data/log.txt");
            if (log.lastModified() > (last == null
                    ? 0 : new File(last, "data/log.txt").lastModified())) {
                last = folder;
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
        section.setPadding(dp(PocketUi.SPACE_4), dp(PocketUi.SPACE_4), dp(PocketUi.SPACE_4), 0);
        TextView name = new TextView(this);
        name.setText(title);
        name.setTextColor(PocketUi.textColor(this));
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, PocketUi.TEXT_HEADING);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        section.addView(name);
        TextView about = new TextView(this);
        about.setText(help);
        about.setTextColor(PocketUi.mutedColor(this));
        about.setTextSize(TypedValue.COMPLEX_UNIT_SP, PocketUi.TEXT_SMALL);
        about.setLineSpacing(dp(PocketUi.SPACE_1 / 2), 1f);
        section.addView(about);
        List<Button> buttons = new ArrayList<>();
        // as many to a row as fit at 110dp each, the rows even
        int fit = Math.max(2, (getResources().getConfiguration().screenWidthDp - 40) / 110);
        int rows = (labels.length + fit - 1) / fit;
        int across = (labels.length + rows - 1) / rows;
        LinearLayout row = null;
        for (int i = 0; i < labels.length; i++) {
            if (i % across == 0) {
                row = new LinearLayout(this);
                row.setPadding(0, dp(PocketUi.SPACE_2), 0, 0);
                section.addView(row);
            }
            final int which = i;
            Button button = button(labels[i], v -> {
                for (Button other : buttons) {
                    styleSelected(other, other == v);
                }
                pick.picked(which);
                updateLauncherSecondDisplay();
            });
            styleSelected(button, i == chosen);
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
            Popups.warning(this, "Could not save the setting: " + error.getMessage(), null);
        }
        updateLauncherSecondDisplay();
    }

    @Override
    public void onConfigurationChanged(Configuration changed) {
        super.onConfigurationChanged(changed);
        SystemBars.fit(this);
        String previousConfiguration = gamePageConfigurationLabel(lastGamePageConfiguration);
        boolean gamePageLayoutChanged = gamePageLayoutChanged(changed);
        if (gameSettingsPageVisible) {
            android.util.Log.i(GAME_SETTINGS_TRACE_TAG, "configuration changed"
                    + " previous=" + previousConfiguration
                    + " current=" + gamePageConfigurationLabel(changed)
                    + " layoutChanged=" + gamePageLayoutChanged
                    + " area=" + activeGameSettingsArea);
        }
        if (gamePageShowing()) {
            // Device Settings and Peanuts rebuild the open page on every
            // configuration change, then put the saved place back.
            rebuildVisibleGamePageKeepingPlace();
        } else if (gameSettingsDialog != null && gameSettingsDialog.isShowing()
                && gameSettingsFocusFolder != null
                && (gameSettingsChoiceDialog == null || !gameSettingsChoiceDialog.isShowing())) {
            showGameSettings(gameSettingsFocusFolder);
        } else if (driversPageVisible || holdingDriversPage()) {
            // The file picker and dual-screen layout changes rebuild Settings
            // when devicePage is visible. Keep the drivers page instead.
            if (driversPage == null || !driversPageVisible) {
                showDriversPage(holdingDriversPage() ? driverImportGame : driversReturnGame,
                        holdingDriversPage() ? driverImportArea : driversReturnArea);
            }
        } else if (buildsPageVisible && buildsPage != null) {
            buildsPage.render();
        } else if (devicePage.getVisibility() == View.VISIBLE) {
            showDevice(true);
        } else if (isHomeScreen() && libraryPage != null) {
            updateGameList();
        }
    }

    private boolean gamePageShowing() {
        return devicePage != null
                && devicePage.getVisibility() == View.VISIBLE
                && !driversPageVisible && !holdingDriversPage() && !buildsPageVisible
                && activeGamePageFolder != null
                && (gameOverviewVisible || gameSettingsPageVisible || activeGameAreaId != null);
    }

    /** The open game page's ScrollView, the same role as Settings {@code contentScroll}. */
    private ScrollView visibleGamePageScroll() {
        if (gameSettingsPageVisible && gameSettingsPage != null) {
            return gameSettingsPage.contentScroll();
        }
        if (devicePage == null || devicePage.getChildCount() == 0) return null;
        return GamePage.pageScroll(devicePage.getChildAt(0));
    }

    /**
     * Peanuts {@code onConfigurationChanged} and device Settings {@code showDevice}:
     * take the place, build the same page again, put the place back.
     */
    private void rebuildVisibleGamePageKeepingPlace() {
        ScrollView scroll = visibleGamePageScroll();
        int y = scroll == null ? 0 : scroll.getScrollY();
        PagePlace place = PagePlace.of(scroll);
        if (gameSettingsPageVisible) {
            routeGameArea(activeGamePageFolder, activeGameSettingsArea);
        } else if (activeGameAreaId != null) {
            routeGameArea(activeGamePageFolder, activeGameAreaId);
        } else {
            renderGameOverview();
        }
        restoreGamePagePlace(place, y);
    }

    private void restoreGamePagePlace(Bundle saved, int y) {
        ScrollView scroll = visibleGamePageScroll();
        PagePlace.restore(saved, scroll);
        scrollGamePageTo(scroll, y);
    }

    private void restoreGamePagePlace(PagePlace place, int y) {
        ScrollView scroll = visibleGamePageScroll();
        if (place != null) place.restore(scroll);
        scrollGamePageTo(scroll, y);
    }

    /** Peanuts scrolls the game page back to the saved Y after it is built again. */
    private static void scrollGamePageTo(ScrollView scroll, int y) {
        if (scroll != null && y > 0) scroll.post(() -> scroll.scrollTo(0, y));
    }

    /**
     * Peanuts {@code build}: a controller's first focus is applied only when
     * the rebuilt page does not already have the restored row.
     */
    private void focusGamePageIfIdle(View page, java.util.function.Supplier<View> first) {
        page.post(() -> {
            if (gamePageHasFocus(page)) return;
            View focus = first.get();
            if (focus != null) focus.requestFocus();
        });
    }

    private boolean gamePageHasFocus(View page) {
        if (page == null || page.isInTouchMode()) return true;
        View focused = getCurrentFocus();
        return focused != null && page.hasFocus();
    }

    /** Records the configuration and notes whether the wide or turned layout changed. */
    private boolean gamePageLayoutChanged(Configuration changed) {
        Configuration previous = lastGamePageConfiguration;
        lastGamePageConfiguration = new Configuration(changed);
        if (previous == null) return true;
        if (previous.orientation != changed.orientation) return true;
        if (previous.screenLayout != changed.screenLayout) return true;
        boolean wasWide = previous.screenWidthDp >= 600;
        boolean nowWide = changed.screenWidthDp >= 600;
        return wasWide != nowWide;
    }

    private static String gamePageConfigurationLabel(Configuration configuration) {
        if (configuration == null) return "unknown";
        return "orientation=" + configuration.orientation
                + ",widthDp=" + configuration.screenWidthDp
                + ",heightDp=" + configuration.screenHeightDp
                + ",smallestWidthDp=" + configuration.smallestScreenWidthDp
                + ",screenLayout=" + configuration.screenLayout;
    }

    /**
     * Pop one launcher screen toward the library
     * (dialogs → game settings → game page → Build → Settings → library).
     * @return true when Back/B was consumed instead of leaving the app.
     */
    private boolean navigateUp() {
        if (gameSettingsPageVisible || activeGamePageFolder != null
                || devicePage.getVisibility() == View.VISIBLE) {
            android.util.Log.i(GAME_SETTINGS_TRACE_TAG, "navigateUp"
                    + " settingsVisible=" + gameSettingsPageVisible
                    + " overviewVisible=" + gameOverviewVisible
                    + " savesVisible=" + gameSavesPageVisible
                    + " buildsVisible=" + buildsPageVisible
                    + " deviceVisible=" + (devicePage.getVisibility() == View.VISIBLE)
                    + " settingsPage=" + (gameSettingsPage != null)
                    + " deviceSettingsPage=" + (deviceSettingsPage != null)
                    + " activeArea=" + activeGameAreaId
                    + " settingsArea=" + activeGameSettingsArea
                    + " game=" + (activeGamePageFolder == null
                            ? "null" : activeGamePageFolder.getName()),
                    new Throwable("Back navigation call site"));
        }
        if (dumpBuildSheetDialog != null && dumpBuildSheetDialog.isShowing()) {
            dumpBuildSheetDialog.cancel();
            return true;
        }
        if (deviceSettingChoiceDialog != null && deviceSettingChoiceDialog.isShowing()) {
            deviceSettingChoiceDialog.cancel();
            return true;
        }
        if (gameSettingsChoiceDialog != null && gameSettingsChoiceDialog.isShowing()) {
            gameSettingsChoiceDialog.cancel();
            return true;
        }
        if (gameSettingsConfirmDialog != null && gameSettingsConfirmDialog.isShowing()) {
            gameSettingsConfirmDialog.cancel();
            return true;
        }
        if (gameSettingsDialog != null && gameSettingsDialog.isShowing()) {
            gameSettingsDialog.cancel();
            return true;
        }
        // Game details and Settings both host on devicePage: prefer the game stack.
        if (buildsPageVisible) {
            closeBuildsPage();
            return true;
        }
        if (holdingDriversPage()) {
            restoreDriversPageIfHeld();
            if (driversPage != null && driversPage.consumeBack()) return true;
            return true;
        }
        if (driversPageVisible) {
            if (driversPage != null && driversPage.consumeBack()) return true;
            closeDriversPage();
            return true;
        }
        if (gameSavesPageVisible && activeGamePageFolder != null) {
            showGameDetails(activeGamePageFolder);
            return true;
        }
        if (gameSettingsPageVisible && activeGamePageFolder != null) {
            showGameDetails(activeGamePageFolder);
            return true;
        }
        if (activeGameAreaId != null && activeGamePageFolder != null) {
            showGameDetails(activeGamePageFolder);
            return true;
        }
        if (gameOverviewVisible || (devicePage.getVisibility() == View.VISIBLE
                && deviceSettingsPage == null && activeGamePageFolder != null)) {
            returnToGameLibrary();
            return true;
        }
        if (devicePage.getVisibility() == View.VISIBLE) {
            if (deviceSettingsPage != null && deviceSettingsPage.consumeBack()) {
                deviceAtHub = true;
                updateLauncherSecondDisplay();
                return true;
            }
            // Settings top (hub / sidebar section / phone overview): always library.
            showDevice(false);
            return true;
        }
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (!navigateUp()) {
            super.onBackPressed();
        }
    }

    /**
     * Peanuts-style controller Back: handle B / Back in {@code dispatchKeyEvent} on
     * release so nested pages pop instead of finishing the activity. Dialogs built
     * with {@link PocketUi#dialog} cancel themselves first via their OnKeyListener.
     * System Back on API 33+ also goes through {@link #registerLauncherBackCallback()}.
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        if (keyCode == KeyEvent.KEYCODE_BUTTON_X && isHomeScreen()) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                    && settingsAction != null) {
                settingsAction.onClick(settingsButton);
            }
            return true;
        }
        boolean pageOverlay = LauncherNav.hasOverlay(gameSettingsPageVisible, gameOverviewVisible,
                devicePage.getVisibility() == View.VISIBLE)
                || (dumpBuildSheetDialog != null && dumpBuildSheetDialog.isShowing());
        if (keyCode == KeyEvent.KEYCODE_BUTTON_Y) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                    && !pageOverlay && gamesPage.getVisibility() == View.VISIBLE) {
                libraryYPress.startedInLibrary(event.getDownTime());
                return false;
            }
            if (event.getAction() == KeyEvent.ACTION_UP
                    && libraryYPress.consumeRelease(event.getDownTime())) {
                return true;
            }
        }
        if (keyCode == KeyEvent.KEYCODE_BUTTON_X && !pageOverlay
                && gamesPage.getVisibility() == View.VISIBLE) {
            if (event.getAction() == KeyEvent.ACTION_UP && event.getRepeatCount() == 0) {
                showDevice(true);
            }
            return true;
        }
        if (PocketUi.isBack(keyCode) && event.getAction() == KeyEvent.ACTION_UP
                && event.getRepeatCount() == 0
                && (gameSettingsPageVisible || activeGamePageFolder != null
                        || devicePage.getVisibility() == View.VISIBLE)) {
            android.util.Log.i(GAME_SETTINGS_TRACE_TAG, "back key"
                    + " keyCode=" + keyCode
                    + " pageOverlay=" + pageOverlay
                    + " settingsVisible=" + gameSettingsPageVisible
                    + " overviewVisible=" + gameOverviewVisible
                    + " deviceVisible=" + (devicePage.getVisibility() == View.VISIBLE));
        }
        // L1 / R1 step game areas (Peanuts GamePage.step / PadFocus.tabStep).
        int areaStep = PadFocus.tabStep(keyCode);
        if (areaStep != 0 && gameSettingsPageVisible && activeGamePageFolder != null
                && activeGameSettingsArea != null
                && event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            String next = GamePage.stepArea(activeGameSettingsArea, areaStep);
            if (next != null && !next.equals(activeGameSettingsArea)) {
                Haptics.play(devicePage, Haptics.Word.CLICK);
                routeGameArea(activeGamePageFolder, next);
            }
            return true;
        }
        // Y plays / builds from the game page (Peanuts playKey), on release.
        if (keyCode == KeyEvent.KEYCODE_BUTTON_Y && activeGamePageFolder != null
                && devicePage.getVisibility() == View.VISIBLE
                && (gameOverviewVisible || gameSettingsPageVisible)
                && !secondDisplayDialogDimmed()) {
            if (event.getAction() == KeyEvent.ACTION_UP && event.getRepeatCount() == 0) {
                if (isLibraryGameBuilding(activeGamePageFolder.getName())) return true;
                View play = findTagged(devicePage, GamePage.PLAY_TAG);
                if (play != null && play.isShown() && play.isEnabled()) {
                    play.performClick();
                } else {
                    playOrBuild(activeGamePageFolder);
                }
            }
            return true;
        }
        if (pageOverlay && event.getAction() == KeyEvent.ACTION_DOWN
                && event.getRepeatCount() == 0 && keyCode == KeyEvent.KEYCODE_BUTTON_A) {
            View focused = getCurrentFocus();
            if (focused != null && focused.isEnabled() && focused.isClickable()) {
                focused.performClick();
                return true;
            }
        }
        // Consume B/Back above the library so KEYCODE_BACK (pads often map B here)
        // cannot finish the activity under predictive back. When a choice dialog
        // already handled this same press, do not also pop Settings / game details.
        if (PocketUi.isBack(keyCode) && pageOverlay) {
            if (event.getAction() == KeyEvent.ACTION_UP && event.getRepeatCount() == 0
                    && !PocketUi.backConsumedByDialog(event)) {
                navigateUp();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private boolean isHomeScreen() {
        return gamesPage != null && gamesPage.getVisibility() == View.VISIBLE
                && devicePage.getVisibility() != View.VISIBLE
                && !gameOverviewVisible && !gameSettingsPageVisible && !gameSavesPageVisible
                && !buildsPageVisible && !driversPageVisible;
    }

    private static View findTagged(View root, Object tag) {
        if (root == null) return null;
        if (tag.equals(root.getTag())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findTagged(group.getChildAt(i), tag);
                if (found != null) return found;
            }
        }
        return null;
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
        Popups.info(this, "Looking for a new version...", null);
        new Thread(() -> {
            String message = null;
            try {
                HttpURLConnection connection = (HttpURLConnection) new URL(BuildInfo.RELEASES_API)
                        .openConnection();
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", "apricot-native");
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
                String apk = releaseApkUrl(release.getJSONArray("assets"));
                if (!newer(latest, version())) {
                    message = "Apricot Native " + version() + " is the latest";
                } else if (apk == null) {
                    message = "Apricot Native " + latest + " is out, but has no Android app yet";
                } else {
                    String url = apk;
                    runOnUiThread(() -> PocketUi.dialog(this)
                            .setTitle("Apricot Native " + latest)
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
                runOnUiThread(() -> {
                    if (shown.startsWith("Could not") || shown.toLowerCase().contains("fail")) {
                        Popups.warning(this, shown, "app-update");
                    } else {
                        Popups.info(this, shown, "app-update");
                    }
                });
            }
        }).start();
    }

    /** Prefer {@link BuildInfo#RELEASE_APK_NAME}; skip test APKs. */
    private static String releaseApkUrl(JSONArray assets) throws org.json.JSONException {
        String fallback = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            String name = asset.getString("name");
            if (!name.endsWith(".apk")) continue;
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.contains("test")) continue;
            String url = asset.getString("browser_download_url");
            if (BuildInfo.RELEASE_APK_NAME.equals(name)) return url;
            if (fallback == null) fallback = url;
        }
        return fallback;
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
                try (OutputStream out = session.openWrite("apricot-native.apk", 0, apk.length()); InputStream in = new FileInputStream(apk)) {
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
}
