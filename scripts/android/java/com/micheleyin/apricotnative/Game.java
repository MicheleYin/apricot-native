package com.micheleyin.apricotnative;

import android.app.NativeActivity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.database.Cursor;
import android.hardware.input.InputManager;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.tech.MifareUltralight;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.util.Log;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A game, in a process of its own: the NativeActivity libapricotnative.so runs,
 * full screen and in the orientation the launcher asks for. The game's folder
 * comes in the "game" extra, which android_main reads.
 */
public final class Game extends NativeActivity {
    private static final int PICK_AMIIBO = 5104;
    private static final int MAX_AMIIBO_BYTES = 1024;
    private static native void nativePadConnected(boolean connected);
    private static native void nativeControllerConfig(int panelPad, int quickKey);
    static native void nativeMotionSource(int source);
    static native void nativeControllerMotion(int deviceId, float ax, float ay, float az,
            float gx, float gy, float gz);
    static native void nativeClearControllerMotion(int deviceId);
    private static native void nativeClearControllerSetups();
    private static native void nativeControllerSetup(int deviceId, float leftDeadzone,
            float rightDeadzone, float leftRange, float rightRange, String mapping);
    private static native void nativePanelComboReset();
    private static native boolean nativeLoadAmiibo(byte[] bytes);
    private static native void nativeRemoveAmiibo();
    static native void nativeCameraFrame(int port, int width, int height, byte[] rgb);
    static native void nativeCameraUnavailable(int port);
    static native void nativeMicrophoneSamples(float[] samples);
    private HostCapture hostCapture;
    private WifiManager.MulticastLock broadcasts;
    private InputManager inputManager;
    private PadMotion padMotion;
    private final InputManager.InputDeviceListener controllerListener =
            new InputManager.InputDeviceListener() {
                @Override public void onInputDeviceAdded(int deviceId) { syncControllerSetups(); }
                @Override public void onInputDeviceRemoved(int deviceId) { syncControllerSetups(); }
                @Override public void onInputDeviceChanged(int deviceId) {
                    if (padMotion != null) padMotion.refresh(deviceId);
                    syncControllerSetups();
                }
            };
    private NfcAdapter nfcAdapter;
    private final AtomicBoolean physicalNfcSelected = new AtomicBoolean(false);
    private final AtomicReference<String> activePhysicalTag = new AtomicReference<>();
    private volatile boolean activityResumed;
    private boolean readerModeActive;
    private boolean amiiboEnabled;
    private volatile String activeAmiiboLabel;
    private final NfcAdapter.ReaderCallback nfcReader = this::onPhysicalTagDiscovered;
    private long playSegmentStarted;
    private long playSessionDuration;

    @Override
    protected void onCreate(Bundle state) {
        String orientation = getIntent().getStringExtra("orientation");
        if ("portrait".equals(orientation)) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        } else if ("landscape".equals(orientation)) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        } else {
            // turning with the phone, the screens laid out again each time
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // which game this process plays, for the launcher to bring it back
        // rather than start another over it
        try (FileOutputStream out = new FileOutputStream(GameRunMarker.file(getFilesDir()))) {
            String running = "true".equals(getIntent().getStringExtra("edit_touch"))
                    ? "touch-editor"
                    : String.valueOf(getIntent().getStringExtra("game"));
            out.write(running.getBytes(StandardCharsets.UTF_8));
        } catch (IOException error) {
            Log.w("ApricotNative", "Could not record the active game", error);
        }
        super.onCreate(state);
        loadAmiiboSetting();
        nfcAdapter = NfcAdapter.getDefaultAdapter(this);
        inputManager = getSystemService(InputManager.class);
        hostCapture = new HostCapture(this);
        hideBars();
        GameKeyboard.screen(this);
        InGameStats.screen(this);
        PauseMenu.screen(this);
        padMotion = new PadMotion();
        int panelPad = getIntent().getIntExtra("panel_pad", ControllerPrefs.panelPad(this));
        int quickKey = getIntent().getIntExtra("quick_key", ControllerPrefs.quickKey(this));
        try {
            nativeControllerConfig(panelPad, quickKey);
            nativeMotionSource(getIntent().getIntExtra("gyro_source",
                    ControllerPrefs.gyroSource(this)));
            Pads.watch(getApplicationContext(), () -> {
                try {
                    nativePadConnected(Pads.connected(Game.this));
                } catch (UnsatisfiedLinkError ignored) {
                }
            });
            nativePadConnected(Pads.connected(this));
            syncControllerSetups();
        } catch (UnsatisfiedLinkError ignored) {
        }
    }

    private void syncControllerSetups() {
        try {
            nativeClearControllerSetups();
            for (int deviceId : InputDevice.getDeviceIds()) {
                InputDevice device = InputDevice.getDevice(deviceId);
                if (device == null || device.isVirtual()
                        || !ControllerDiagnosticsModel.isControllerSource(device.getSources())) {
                    continue;
                }
                ControllerSetup setup = ControllerPrefs.setup(this, device);
                nativeControllerSetup(deviceId,
                        setup.leftDeadzone < 0f ? 0.1f : setup.leftDeadzone,
                        setup.rightDeadzone < 0f ? 0.1f : setup.rightDeadzone,
                        setup.leftRange, setup.rightRange, setup.nativeMapping());
            }
            if (padMotion != null) padMotion.sync();
        } catch (UnsatisfiedLinkError error) {
            Log.w("ApricotNative", "Could not apply controller profiles to native input", error);
        }
    }

    public Bundle requestTextInput(String hint, String initial, int maxLength, String[] buttons,
                                   boolean password, boolean numeric, String warning) {
        return GameKeyboard.ask(this, hint, initial, maxLength, buttons, password, numeric, warning);
    }

    /** Pause-hosted Peanuts-style performance monitor; returns whether settings changed. */
    public boolean presentPerformanceMonitor() {
        return InGameStats.present();
    }

    /**
     * Pause-hosted Orchard Mist Settings sheet (PocketUi). Returns the host
     * action: resume, changed, quit, reset, edit_controls.
     */
    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        PauseMenu.onConfigurationChanged();
    }

    public String presentPauseMenu() {
        return PauseMenu.present();
    }

    static native void nativeReloadCheats();
    static native String nativePlaySnapshot();

    void reloadCheats() {
        try {
            nativeReloadCheats();
        } catch (UnsatisfiedLinkError ignored) {
        }
    }

    String playSnapshot() {
        try {
            String snapshot = nativePlaySnapshot();
            return snapshot == null ? "{}" : snapshot;
        } catch (UnsatisfiedLinkError ignored) {
            return "{}";
        }
    }

    String localWirelessAddresses(int port) {
        if (port <= 0) return "Local wireless is not listening";
        StringBuilder addresses = new StringBuilder();
        try {
            java.util.Enumeration<java.net.NetworkInterface> interfaces =
                    java.net.NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                java.net.NetworkInterface network = interfaces.nextElement();
                if (!network.isUp() || network.isLoopback()) continue;
                java.util.Enumeration<java.net.InetAddress> found = network.getInetAddresses();
                while (found.hasMoreElements()) {
                    java.net.InetAddress address = found.nextElement();
                    if (!(address instanceof java.net.Inet4Address)
                            || address.isLoopbackAddress() || address.isLinkLocalAddress()) continue;
                    if (addresses.length() > 0) addresses.append(" · ");
                    addresses.append(network.getName()).append(": ")
                            .append(address.getHostAddress()).append(":").append(port);
                }
            }
        } catch (Exception error) {
            Log.w("ApricotNative", "Could not read local wireless addresses", error);
        }
        return addresses.length() == 0 ? "No active IPv4 address found" : addresses.toString();
    }

    /**
     * the display's mode at its size refreshing at least so many times a
     * second, the fastest where none does, from the game's thread; 0 for the
     * one the system picks. A rate the window only asks for, some displays
     * keep at 60.
     */
    public void refreshAt(float rate) {
        runOnUiThread(() -> {
            Display display = getDisplay();
            if (display == null) {
                return;
            }
            Display.Mode current = display.getMode();
            Display.Mode chosen = null;
            for (Display.Mode mode : rate > 0 ? display.getSupportedModes() : new Display.Mode[0]) {
                if (mode.getPhysicalWidth() != current.getPhysicalWidth()
                        || mode.getPhysicalHeight() != current.getPhysicalHeight()) {
                    continue;
                }
                boolean enough = mode.getRefreshRate() >= rate - 1;
                if (chosen == null
                        || enough && (chosen.getRefreshRate() < rate - 1
                                || mode.getRefreshRate() < chosen.getRefreshRate())
                        || !enough && chosen.getRefreshRate() < rate - 1
                                && mode.getRefreshRate() > chosen.getRefreshRate()) {
                    chosen = mode;
                }
            }
            WindowManager.LayoutParams attributes = getWindow().getAttributes();
            int id = chosen == null ? 0 : chosen.getModeId();
            if (attributes.preferredDisplayModeId != id) {
                attributes.preferredDisplayModeId = id;
                getWindow().setAttributes(attributes);
            }
        });
    }

    public void setCameraCapture(int port, boolean on) {
        if (hostCapture != null) hostCapture.setCameraCapture(port, on);
    }

    public void setMicrophoneCapture(boolean on) {
        if (hostCapture != null) hostCapture.setMicrophoneCapture(on);
    }

    public boolean hasPhysicalNfc() {
        return nfcAdapter != null;
    }

    public boolean amiiboEnabled() {
        return amiiboEnabled;
    }

    String activeAmiiboLabel() {
        return activeAmiiboLabel;
    }

    private void setActiveAmiiboLabel(String label) {
        activeAmiiboLabel = label;
        runOnUiThread(() -> PauseMenu.amiiboStateChanged(this));
    }

    private void loadAmiiboSetting() {
        String folder = getIntent().getStringExtra("game");
        if (folder == null) return;
        try {
            String encoded = GameSettingsBridge.snapshot(folder, getFilesDir().getAbsolutePath());
            if (encoded == null) throw new IllegalStateException("Settings snapshot was unavailable.");
            JSONArray rows = new JSONObject(encoded).getJSONArray("rows");
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                if ("amiibo_enabled".equals(row.optString("id"))) {
                    amiiboEnabled = "true".equals(row.optString("value"));
                    return;
                }
            }
            Log.w("ApricotNative", "Amiibo setting was missing; keeping Amiibo disabled.");
        } catch (JSONException | RuntimeException | LinkageError error) {
            Log.e("ApricotNative", "Could not read the Amiibo setting; keeping Amiibo disabled.", error);
            amiiboEnabled = false;
        }
    }

    public void pickAmiiboFile() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(pick, PICK_AMIIBO);
        } catch (android.content.ActivityNotFoundException error) {
            Popups.warning(this, "No file picker is available.", "amiibo-picker");
        }
    }

    public boolean usePhysicalNfc() {
        if (nfcAdapter == null) return false;
        if (!nfcAdapter.isEnabled()) {
            Toast.makeText(this, "Turn on NFC in Android settings first.", Toast.LENGTH_LONG).show();
            return false;
        }
        nativeRemoveAmiibo();
        setActiveAmiiboLabel(null);
        physicalNfcSelected.set(true);
        updateNfcReaderMode();
        if (!readerModeActive) {
            physicalNfcSelected.set(false);
            nativeRemoveAmiibo();
            Toast.makeText(this, "Could not start the NFC reader.", Toast.LENGTH_LONG).show();
            return false;
        }
        Toast.makeText(this, "Hold an Amiibo near the device's NFC reader.", Toast.LENGTH_SHORT).show();
        return true;
    }

    public void stopAmiibo() {
        physicalNfcSelected.set(false);
        updateNfcReaderMode();
        activePhysicalTag.set(null);
        nativeRemoveAmiibo();
        setActiveAmiiboLabel(null);
    }

    public boolean placeVirtualAmiibo(Amiibo3dsDb.Amiibo amiibo) {
        if (!amiiboEnabled) {
            Popups.warning(this, "Enable Amiibo support and restart this game first.",
                    "amiibo-disabled");
            return false;
        }

        final byte[] bytes;
        try {
            bytes = AmiiboVirtualTag.forCatalogEntry(amiibo);
        } catch (RuntimeException error) {
            Log.e("ApricotNative", "Could not create the virtual Amiibo identity", error);
            Popups.warning(this, "Could not create this virtual Amiibo.",
                    "amiibo-catalog-invalid");
            return false;
        }

        stopAmiibo();
        if (!nativeLoadAmiibo(bytes)) {
            Log.e("ApricotNative", "The virtual Amiibo identity was rejected by the host");
            Popups.warning(this, "Could not activate this virtual Amiibo.",
                    "amiibo-catalog-rejected");
            return false;
        }
        setActiveAmiiboLabel(amiibo.name + " (virtual library)");
        Toast.makeText(this, amiibo.name + " is ready as a virtual Amiibo. Resume to scan it.",
                Toast.LENGTH_SHORT).show();
        return true;
    }

    private void updateNfcReaderMode() {
        if (nfcAdapter == null) return;
        boolean enable = activityResumed && physicalNfcSelected.get() && nfcAdapter.isEnabled();
        if (enable == readerModeActive) return;
        if (enable) {
            try {
                nfcAdapter.enableReaderMode(this, nfcReader,
                        NfcAdapter.FLAG_READER_NFC_A
                                | NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
                                | NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS,
                        null);
                readerModeActive = true;
            } catch (SecurityException | IllegalStateException error) {
                Log.e("ApricotNative", "Could not enable physical NFC reading", error);
                physicalNfcSelected.set(false);
            }
        } else {
            nfcAdapter.disableReaderMode(this);
            readerModeActive = false;
        }
    }

    private void onPhysicalTagDiscovered(Tag tag) {
        if (!physicalNfcSelected.get() || !activityResumed) return;
        String uid = hex(tag.getId());
        if (!activePhysicalTag.compareAndSet(null, uid)) return;
        new Thread(() -> readPhysicalAmiibo(tag, uid), "apricot-nfc-tag").start();
    }

    private void readPhysicalAmiibo(Tag tag, String uid) {
        if (!physicalNfcSelected.get() || !activityResumed) {
            activePhysicalTag.compareAndSet(uid, null);
            return;
        }
        MifareUltralight technology = MifareUltralight.get(tag);
        if (technology == null) {
            activePhysicalTag.compareAndSet(uid, null);
            return;
        }

        boolean loaded = false;
        try {
            technology.connect();
            byte[] uidPages = technology.readPages(0);
            byte[] amiiboIdPages = technology.readPages(20);
            if (uidPages.length < 8 || amiiboIdPages.length < 12) {
                Log.w("ApricotNative", "The NFC reader returned incomplete Amiibo identity pages");
                return;
            }
            byte[] bytes = new byte[540];
            System.arraycopy(uidPages, 0, bytes, 0, 8);
            System.arraycopy(amiiboIdPages, 4, bytes, 0x54, 8);
            if (!physicalNfcSelected.get() || !activityResumed) return;
            if (!nativeLoadAmiibo(bytes)) {
                Log.w("ApricotNative", "The NFC tag is not a supported Amiibo");
                return;
            }
            loaded = true;
            String name = catalogAmiiboName(bytes);
            setActiveAmiiboLabel(name == null ? "Physical NFC Amiibo"
                    : name + " (physical NFC)");
            while (physicalNfcSelected.get() && activityResumed && uid.equals(activePhysicalTag.get())) {
                technology.readPages(0);
                Thread.sleep(500);
            }
        } catch (IOException error) {
            if (loaded) Log.i("ApricotNative", "Physical Amiibo left the NFC reader range");
            else Log.w("ApricotNative", "Could not read the physical Amiibo", error);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        } catch (SecurityException | IllegalStateException error) {
            Log.w("ApricotNative", "Could not read the physical Amiibo", error);
        } finally {
            try {
                technology.close();
            } catch (IOException error) {
                Log.w("ApricotNative", "Could not close the NFC tag", error);
            }
            if (activePhysicalTag.compareAndSet(uid, null) && loaded) {
                nativeRemoveAmiibo();
                setActiveAmiiboLabel(null);
            }
        }
    }

    private static String hex(byte[] bytes) {
        return hex(bytes, 0, bytes.length);
    }

    private static String hex(byte[] bytes, int start, int end) {
        StringBuilder text = new StringBuilder((end - start) * 2);
        for (int i = start; i < end; i++) {
            text.append(String.format(java.util.Locale.ROOT, "%02x", bytes[i] & 0xff));
        }
        return text.toString();
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_AMIIBO || result != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        new Thread(() -> {
            byte[] bytes;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("The Amiibo file could not be opened.");
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] chunk = new byte[512];
                for (int count; (count = input.read(chunk)) != -1; ) {
                    if (output.size() + count > MAX_AMIIBO_BYTES) {
                        throw new IOException("Amiibo dumps must be 1024 bytes or smaller.");
                    }
                    output.write(chunk, 0, count);
                }
                bytes = output.toByteArray();
            } catch (IOException | SecurityException error) {
                String message = error.getMessage() == null
                        ? "Could not read the selected Amiibo file." : error.getMessage();
                runOnUiThread(() -> Popups.warning(this, message,
                        "amiibo-read-error"));
                return;
            }
            String dumpName = amiiboDumpName(uri);
            String knownName = catalogAmiiboName(bytes);
            runOnUiThread(() -> {
                stopAmiibo();
                if (nativeLoadAmiibo(bytes)) {
                    setActiveAmiiboLabel((knownName == null ? dumpName : knownName) + " (dump)");
                    Toast.makeText(this, "Simulated Amiibo loaded. Resume to scan it.",
                            Toast.LENGTH_SHORT).show();
                } else {
                    Popups.warning(this, "That file is not a supported Amiibo dump.",
                            "amiibo-invalid");
                }
            });
        }, "apricot-amiibo-file").start();
    }

    private String amiiboDumpName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri,
                new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (column >= 0) {
                    String name = cursor.getString(column);
                    if (name != null && !name.trim().isEmpty()) return name;
                }
            }
        } catch (IllegalArgumentException | SecurityException | IllegalStateException error) {
            Log.w("ApricotNative", "Could not read the Amiibo dump filename", error);
        }
        return "Amiibo dump";
    }

    private String catalogAmiiboName(byte[] bytes) {
        if (bytes.length < 0x5C) return null;
        try {
            Amiibo3dsDb.Amiibo amiibo =
                    PauseMenu.amiiboDatabase(this).byId(hex(bytes, 0x54, 0x5C));
            return amiibo == null ? null : amiibo.name;
        } catch (IOException | RuntimeException error) {
            Log.w("ApricotNative", "Could not identify the loaded Amiibo", error);
            return null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (hostCapture != null) {
            hostCapture.permissionResult(requestCode, grantResults.length > 0
                    && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (inputManager != null) {
            inputManager.registerInputDeviceListener(controllerListener, null);
            syncControllerSetups();
        }
        // Peanuts Companion.back: restore Screen-2 with the game after Home / other app.
        SecondScreen.back(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        syncControllerSetups();
        if (padMotion != null) padMotion.resume();
        updateNfcReaderMode();
        if (hostCapture != null) hostCapture.resume();
        playSegmentStarted = SystemClock.elapsedRealtime();
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        if (padMotion != null) padMotion.pause();
        updateNfcReaderMode();
        if (activePhysicalTag.getAndSet(null) != null) {
            nativeRemoveAmiibo();
            setActiveAmiiboLabel(null);
        }
        if (playSegmentStarted > 0) {
            long duration = Math.max(0, SystemClock.elapsedRealtime() - playSegmentStarted);
            playSessionDuration = Long.MAX_VALUE - playSessionDuration < duration
                    ? Long.MAX_VALUE : playSessionDuration + duration;
            String game = getIntent().getStringExtra("game");
            if (game != null) {
                try {
                    PlayLedger.record(new File(getFilesDir(), "apricot-play-ledger.tsv"),
                            new File(game).getName(), System.currentTimeMillis(), duration,
                            playSessionDuration);
                } catch (IOException error) {
                    Log.w("ApricotNative", "Could not save play history", error);
                }
            }
            playSegmentStarted = 0;
        }
        if (hostCapture != null) hostCapture.pause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (inputManager != null) inputManager.unregisterInputDeviceListener(controllerListener);
        // Peanuts Companion.away: Presentations outlive activity stop; free Screen-2
        // when Home or another app is in front (skip rotate/config recreation).
        if (!isChangingConfigurations()) {
            SecondScreen.away();
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        physicalNfcSelected.set(false);
        activityResumed = false;
        if (padMotion != null) {
            padMotion.release();
            padMotion = null;
        }
        updateNfcReaderMode();
        if (activePhysicalTag.getAndSet(null) != null) {
            nativeRemoveAmiibo();
            setActiveAmiiboLabel(null);
        }
        if (hostCapture != null) {
            hostCapture.close();
            hostCapture = null;
        }
        GameKeyboard.gone(this);
        InGameStats.gone(this);
        PauseMenu.gone(this);
        SecondScreen.hide();
        if (isFinishing()) clearPlayingMarker();
        wireless(false);
        super.onDestroy();
    }

    /**
     * local wireless on or off, from the game's thread: the broadcasts other
     * devices find this one by, which Wi-Fi drops while no lock is held.
     */
    public synchronized void wireless(boolean on) {
        if (broadcasts == null) {
            WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            if (wifi == null) {
                return;
            }
            broadcasts = wifi.createMulticastLock("apricot-native local wireless");
            broadcasts.setReferenceCounted(false);
        }
        if (on) {
            broadcasts.acquire();
        } else if (broadcasts.isHeld()) {
            broadcasts.release();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            hideBars();
            // Peanuts GameActivity: joystick MotionEvents are batched to the
            // next Choreographer frame by default (~16 ms late at 60 Hz). Ask
            // the window for unbuffered dispatch so sticks/triggers reach the
            // native input queue as they arrive (API 30+; our minSdk).
            getWindow().getDecorView()
                    .requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_JOYSTICK);
        } else {
            // Dialog / background: Select+Start releases may never arrive.
            try {
                nativePanelComboReset();
            } catch (UnsatisfiedLinkError ignored) {
            }
        }
    }

    /**
     * Back / B must not finish the game activity. Native maps Back→FN (pause menu)
     * and B→face button; Android overlays (keyboard, stats) cancel themselves.
     * Quitting is only through the pause menu's Quit path ({@link #finishWith}).
     */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (GameKeyboard.cancelOpen()) return;
        if (StatsView.cancelOpen()) return;
        if (PauseMenu.cancelOpen()) return;
        // Do not call super: finishing here exits to the launcher instead of one
        // step back in the pause menu / overlays (peanuts GameActivity.onBackPressed).
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (PocketUi.isBack(event.getKeyCode())
                && (GameKeyboard.isOpen() || StatsView.isOpen() || PauseMenu.isOpen())) {
            if (event.getAction() == KeyEvent.ACTION_UP && event.getRepeatCount() == 0) {
                if (!GameKeyboard.cancelOpen() && !StatsView.cancelOpen()) {
                    PauseMenu.cancelOpen();
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void hideBars() {
        WindowInsetsController bars = getWindow().getInsetsController();
        if (bars != null) {
            bars.hide(WindowInsets.Type.systemBars());
            bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    /**
     * ends the game, from the game's thread, its exit code 3 asking for it
     * again: waits until the activity is finishing, so that the process may
     * end right after.
     */
    public void finishWith(final int code) {
        final CountDownLatch done = new CountDownLatch(1);
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                clearPlayingMarker();
                // Reset: the launcher starts the game again once this
                // process has ended
                if (code == 3) {
                    startActivity(new Intent("com.micheleyin.apricotnative.PLAY").setClass(Game.this, Launcher.class)
                            .putExtra("game", getIntent().getStringExtra("game")).putExtra("again", true));
                } else if (code == 4) {
                    String play = getIntent().getStringExtra("game");
                    File next = play == null ? null : new File(play, "next");
                    String id = "";
                    if (next != null && next.isFile()) {
                        try (java.io.FileInputStream in = new java.io.FileInputStream(next)) {
                            byte[] bytes = new byte[(int) next.length()];
                            int read = in.read(bytes);
                            if (read > 0) id = new String(bytes, 0, read, java.nio.charset.StandardCharsets.UTF_8).trim();
                        } catch (IOException ignored) {
                        }
                    }
                    File child = childFolder(play, id);
                    if (child != null) {
                        startActivity(new Intent("com.micheleyin.apricotnative.PLAY").setClass(Game.this, Launcher.class)
                                .putExtra("game", child.getAbsolutePath()));
                    }
                }
                finish();
                done.countDown();
            }
        });
        try {
            done.await(1, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        }
    }

    /** the child folder named by next, only when that name is a child title id. */
    private static File childFolder(String play, String id) {
        if (play == null || id == null || !id.matches("00040001[0-9A-Fa-f]{8}")) return null;
        File[] entries = new File(play).listFiles();
        if (entries == null) return null;
        for (File entry : entries) {
            if (!id.equals(entry.getName()) || !entry.isDirectory()) continue;
            File[] files = entry.listFiles();
            if (files == null) return null;
            for (File file : files) {
                if ("game.3ds".equals(file.getName()) && file.isFile()) return entry;
            }
        }
        return null;
    }

    private void clearPlayingMarker() {
        try {
            GameRunMarker.clear(getFilesDir());
        } catch (IOException error) {
            Log.w("ApricotNative", "Could not clear the active-game marker", error);
        }
    }
}
