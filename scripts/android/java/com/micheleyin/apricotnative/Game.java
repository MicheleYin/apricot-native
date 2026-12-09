package com.micheleyin.apricotnative;

import android.app.NativeActivity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * A game, in a process of its own: the NativeActivity libapricotnative.so runs,
 * full screen and in the orientation the launcher asks for. The game's folder
 * comes in the "game" extra, which android_main reads.
 */
public final class Game extends NativeActivity {
    private static native void nativePadConnected(boolean connected);
    private static native void nativeControllerConfig(int panelPad, int quickKey);
    private static native void nativePanelComboReset();
    static native void nativeCameraFrame(int port, int width, int height, byte[] rgb);
    static native void nativeCameraUnavailable(int port);
    static native void nativeMicrophoneSamples(float[] samples);
    private HostCapture hostCapture;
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
            out.write(String.valueOf(getIntent().getStringExtra("game")).getBytes(StandardCharsets.UTF_8));
        } catch (IOException error) {
            Log.w("ApricotNative", "Could not record the active game", error);
        }
        super.onCreate(state);
        hostCapture = new HostCapture(this);
        hideBars();
        GameKeyboard.screen(this);
        InGameStats.screen(this);
        PauseMenu.screen(this);
        int panelPad = getIntent().getIntExtra("panel_pad", ControllerPrefs.panelPad(this));
        int quickKey = getIntent().getIntExtra("quick_key", ControllerPrefs.quickKey(this));
        try {
            nativeControllerConfig(panelPad, quickKey);
            Pads.watch(getApplicationContext(), () -> {
                try {
                    nativePadConnected(Pads.connected(Game.this));
                } catch (UnsatisfiedLinkError ignored) {
                }
            });
            nativePadConnected(Pads.connected(this));
        } catch (UnsatisfiedLinkError ignored) {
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
    public String presentPauseMenu() {
        return PauseMenu.present();
    }

    public void setCameraCapture(int port, boolean on) {
        if (hostCapture != null) hostCapture.setCameraCapture(port, on);
    }

    public void setMicrophoneCapture(boolean on) {
        if (hostCapture != null) hostCapture.setMicrophoneCapture(on);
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
        // Peanuts Companion.back: restore Screen-2 with the game after Home / other app.
        SecondScreen.back(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hostCapture != null) hostCapture.resume();
        playSegmentStarted = SystemClock.elapsedRealtime();
    }

    @Override
    protected void onPause() {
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
        // Peanuts Companion.away: Presentations outlive activity stop; free Screen-2
        // when Home or another app is in front (skip rotate/config recreation).
        if (!isChangingConfigurations()) {
            SecondScreen.away();
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (hostCapture != null) {
            hostCapture.close();
            hostCapture = null;
        }
        GameKeyboard.gone(this);
        InGameStats.gone(this);
        PauseMenu.gone(this);
        SecondScreen.hide();
        if (isFinishing()) clearPlayingMarker();
        super.onDestroy();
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

    private void clearPlayingMarker() {
        try {
            GameRunMarker.clear(getFilesDir());
        } catch (IOException error) {
            Log.w("ApricotNative", "Could not clear the active-game marker", error);
        }
    }
}
