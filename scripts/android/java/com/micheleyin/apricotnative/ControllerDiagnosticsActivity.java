package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Device-level diagnostics for Apricot's Nintendo 3DS controller inputs. */
public final class ControllerDiagnosticsActivity extends Activity
        implements InputManager.InputDeviceListener, SensorEventListener {
    private static final String EXTRA_DEVICE_ID = "device_id";

    private final Set<String> pressed = new HashSet<>();
    private final Set<String> seenInputs = new HashSet<>();
    private final Map<String, String> mappings = new HashMap<>();
    private final List<InputDevice> devices = new ArrayList<>();

    private InputManager inputManager;
    private InputDevice selected;
    private ControllerPadView illustration;
    private TextView deviceDetails;
    private TextView eventSummary;
    private TextView axesSummary;
    private TextView checkSummary;
    private TextView setupStatus;
    private TextView setupPrompt;
    private TextView gyroSourceSummary;
    private TextView gyroTestReadout;
    private Button setupButton;
    private Button gyroSourceButton;
    private Button gyroTestButton;
    private LinearLayout deviceChoices;
    private LinearLayout mappingRows;
    private ControllerSetup controllerSetup;
    private ControllerSetup setupDraft;
    private int setupStep;
    private boolean settingUp;
    private float leftX;
    private float leftY;
    private float rightX;
    private float rightY;
    private float leftTrigger;
    private float rightTrigger;
    private boolean checking;
    private SensorManager phoneSensorManager;
    private SensorManager controllerSensorManager;
    private Sensor phoneGyroscope;
    private Sensor controllerGyroscope;
    private Sensor controllerAccelerometer;
    private boolean phoneGyroscopeRegistered;
    private boolean controllerGyroscopeRegistered;
    private boolean controllerAccelerationRegistered;
    private long phoneGyroscopeAt;
    private long controllerGyroscopeAt;
    private long controllerAccelerationAt;
    private float[] phoneGyroscopeValues;
    private float[] controllerGyroscopeValues;
    private boolean gyroTesting;
    private final Handler gyroHandler = new Handler(Looper.getMainLooper());
    private final Runnable gyroTicker = new Runnable() {
        @Override public void run() {
            updateGyroTestReadout();
            if (gyroTesting) gyroHandler.postDelayed(this, 200);
        }
    };

    public static void open(Context context) {
        open(context, -1);
    }

    /** Opens the diagnostics page, optionally focusing an Android input device id. */
    public static void open(Context context, int deviceId) {
        Intent intent = new Intent(context, ControllerDiagnosticsActivity.class);
        if (deviceId >= 0) intent.putExtra(EXTRA_DEVICE_ID, deviceId);
        context.startActivity(intent);
    }

    static PocketUi.Setting settingsEntry(Activity activity) {
        PocketUi.Setting entry = PocketUi.setting(activity, "", "Controllers",
                view -> open(activity)).chevron(activity);
        ControllerPadView preview = new ControllerPadView(activity);
        entry.view.removeViewAt(0);
        entry.view.addView(preview, 0, new LinearLayout.LayoutParams(
                PocketUi.dp(activity, 104), PocketUi.dp(activity, 80)));
        updateSettingsEntry(activity, entry, preview);

        InputManager manager = activity.getSystemService(InputManager.class);
        if (manager != null) {
            InputManager.InputDeviceListener listener = new InputManager.InputDeviceListener() {
                @Override public void onInputDeviceAdded(int id) {
                    updateSettingsEntry(activity, entry, preview);
                }

                @Override public void onInputDeviceRemoved(int id) {
                    updateSettingsEntry(activity, entry, preview);
                }

                @Override public void onInputDeviceChanged(int id) {
                    updateSettingsEntry(activity, entry, preview);
                }
            };
            entry.view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) {
                    manager.registerInputDeviceListener(listener, new Handler(activity.getMainLooper()));
                    updateSettingsEntry(activity, entry, preview);
                }

                @Override public void onViewDetachedFromWindow(View view) {
                    manager.unregisterInputDeviceListener(listener);
                }
            });
        }
        return entry;
    }

    private static void updateSettingsEntry(Activity activity, PocketUi.Setting entry,
            ControllerPadView preview) {
        List<InputDevice> connected = connectedControllers(activity);
        InputDevice selected = connected.isEmpty() ? null : connected.get(0);
        preview.setDevice(selected);
        if (selected == null) {
            entry.value("No controller connected · Tap to set up, calibrate, or test");
        } else if (connected.size() == 1) {
            entry.value("Connected: " + selected.getName()
                    + " · Tap to configure and test");
        } else {
            entry.value(connected.size() + " controllers connected"
                    + " · Tap to choose, configure, and test");
        }
    }

    private static List<InputDevice> connectedControllers(Activity activity) {
        List<InputDevice> connected = new ArrayList<>();
        InputManager manager = activity.getSystemService(InputManager.class);
        if (manager == null) return connected;
        for (int id : manager.getInputDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (device != null && !device.isVirtual()
                    && ControllerDiagnosticsModel.isControllerSource(device.getSources())) {
                connected.add(device);
            }
        }
        return connected;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        inputManager = (InputManager) getSystemService(INPUT_SERVICE);
        readMappings();
        buildPage();
        refreshDevices(getIntent().getIntExtra(EXTRA_DEVICE_ID, -1));
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (inputManager != null) {
            inputManager.registerInputDeviceListener(this, new Handler(getMainLooper()));
            refreshDevices(selected == null ? -1 : selected.getId());
        }
    }

    @Override
    protected void onStop() {
        stopGyroTest();
        if (inputManager != null) inputManager.unregisterInputDeviceListener(this);
        super.onStop();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        String name = ControllerDiagnosticsModel.buttonName(event.getKeyCode());
        if (settingUp && name != null && belongsToSelection(event.getDeviceId())) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                for (int i = 0; i < setupStep; i++) {
                    Integer existing = setupDraft.buttonMap.get(ControllerSetup.TARGETS[i]);
                    if (existing != null && existing == event.getKeyCode()) {
                        updateSetupPrompt("That button is already assigned. Press a different button.");
                        return true;
                    }
                }
                setupDraft.mapButton(ControllerSetup.TARGETS[setupStep], event.getKeyCode());
                setupStep++;
                if (setupStep == ControllerSetup.TARGETS.length) {
                    setupDraft.setUp = true;
                    controllerSetup = setupDraft;
                    ControllerPrefs.setup(this, selected, controllerSetup);
                    settingUp = false;
                    setupDraft = null;
                    Toast.makeText(this, "Controller button setup saved.",
                            Toast.LENGTH_SHORT).show();
                    renderControllerSetup();
                } else {
                    updateSetupPrompt(null);
                }
            }
            return true;
        }
        if (name == null || !belongsToSelection(event.getDeviceId())) {
            return super.dispatchKeyEvent(event);
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            pressed.add(name);
            seenInputs.add(name);
            updateFeedback("Pressed " + name);
            return true;
        }
        if (event.getAction() == KeyEvent.ACTION_UP) {
            pressed.remove(name);
            updateFeedback("Released " + name);
            return true;
        }
        return true;
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (event.getAction() != MotionEvent.ACTION_MOVE
                || !belongsToSelection(event.getDeviceId())
                || (event.getSource() & InputDevice.SOURCE_JOYSTICK)
                        != InputDevice.SOURCE_JOYSTICK) {
            return super.onGenericMotionEvent(event);
        }

        leftX = ControllerDiagnosticsModel.clampAxis(
                event.getAxisValue(MotionEvent.AXIS_X));
        leftY = ControllerDiagnosticsModel.clampAxis(
                event.getAxisValue(MotionEvent.AXIS_Y));
        float z = event.getAxisValue(MotionEvent.AXIS_Z);
        float rz = event.getAxisValue(MotionEvent.AXIS_RZ);
        if (z == 0f && rz == 0f) {
            rightX = ControllerDiagnosticsModel.clampAxis(
                    event.getAxisValue(MotionEvent.AXIS_RX));
            rightY = ControllerDiagnosticsModel.clampAxis(
                    event.getAxisValue(MotionEvent.AXIS_RY));
        } else {
            rightX = ControllerDiagnosticsModel.clampAxis(z);
            rightY = ControllerDiagnosticsModel.clampAxis(rz);
        }
        leftTrigger = Math.max(
                ControllerDiagnosticsModel.clampAxis(
                        event.getAxisValue(MotionEvent.AXIS_LTRIGGER)),
                ControllerDiagnosticsModel.clampAxis(
                        event.getAxisValue(MotionEvent.AXIS_BRAKE)));
        rightTrigger = Math.max(
                ControllerDiagnosticsModel.clampAxis(
                        event.getAxisValue(MotionEvent.AXIS_RTRIGGER)),
                ControllerDiagnosticsModel.clampAxis(
                        event.getAxisValue(MotionEvent.AXIS_GAS)));
        setAxisButton("ZL", ControllerDiagnosticsModel.triggerPressed(leftTrigger, 0f));
        setAxisButton("ZR", ControllerDiagnosticsModel.triggerPressed(rightTrigger, 0f));
        setAxisButton("Left", event.getAxisValue(MotionEvent.AXIS_HAT_X) < -0.5f);
        setAxisButton("Right", event.getAxisValue(MotionEvent.AXIS_HAT_X) > 0.5f);
        setAxisButton("Up", event.getAxisValue(MotionEvent.AXIS_HAT_Y) < -0.5f);
        setAxisButton("Down", event.getAxisValue(MotionEvent.AXIS_HAT_Y) > 0.5f);
        if (Math.abs(leftX) > 0.5f || Math.abs(leftY) > 0.5f) seenInputs.add("Left stick");
        if (Math.abs(rightX) > 0.5f || Math.abs(rightY) > 0.5f) seenInputs.add("Right stick");
        updateFeedback("Stick or trigger moved");
        return true;
    }

    @Override
    public void onInputDeviceAdded(int deviceId) {
        refreshDevices(selected == null ? deviceId : selected.getId());
    }

    @Override
    public void onInputDeviceRemoved(int deviceId) {
        int preferredId = selected == null || selected.getId() == deviceId
                ? -1 : selected.getId();
        refreshDevices(preferredId);
    }

    @Override
    public void onInputDeviceChanged(int deviceId) {
        refreshDevices(selected == null ? deviceId : selected.getId());
    }

    private void buildPage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(PocketUi.background(this));
        LinearLayout page = PocketUi.page(this);
        PocketUi.padBottomForSystemBars(scroll, PocketUi.SPACE_5);
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        TextView title = PocketUi.text(this, "Controllers",
                PocketUi.TEXT_TITLE, PocketUi.textColor(this), 700);
        page.addView(title);
        TextView intro = PocketUi.small(this,
                "Test connected controllers and configure button maps and stick response per controller.");
        page.addView(intro, top(PocketUi.SPACE_2));

        LinearLayout deviceCard = PocketUi.card(this);
        deviceCard.addView(PocketUi.text(this, "Connected controller",
                PocketUi.TEXT_HEADING, PocketUi.textColor(this), 600));
        deviceChoices = new LinearLayout(this);
        deviceChoices.setOrientation(LinearLayout.VERTICAL);
        deviceCard.addView(deviceChoices, top(PocketUi.SPACE_2));
        deviceDetails = PocketUi.small(this, "Looking for controllers…");
        deviceCard.addView(deviceDetails, top(PocketUi.SPACE_2));
        page.addView(deviceCard, top(PocketUi.SPACE_4));

        LinearLayout testCard = PocketUi.card(this);
        testCard.addView(PocketUi.text(this, "Live input test",
                PocketUi.TEXT_HEADING, PocketUi.textColor(this), 600));
        illustration = new ControllerPadView(this);
        testCard.addView(illustration, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(this, 220)));
        eventSummary = PocketUi.small(this, "Press a controller button or move a stick.");
        testCard.addView(eventSummary, top(PocketUi.SPACE_2));
        axesSummary = PocketUi.small(this, "");
        testCard.addView(axesSummary, top(PocketUi.SPACE_1));
        checkSummary = PocketUi.small(this, "Input check not started.");
        testCard.addView(checkSummary, top(PocketUi.SPACE_2));
        testCard.addView(PocketUi.button(this, "Start input check",
                PocketUi.Kind.TONAL, view -> toggleCheck()), top(PocketUi.SPACE_3));
        page.addView(testCard, top(PocketUi.SPACE_4));

        LinearLayout gyroCard = PocketUi.card(this);
        gyroCard.addView(PocketUi.text(this, "Gyroscope",
                PocketUi.TEXT_HEADING, PocketUi.textColor(this), 600));
        gyroSourceSummary = PocketUi.small(this, "");
        gyroCard.addView(gyroSourceSummary, top(PocketUi.SPACE_1));
        gyroSourceButton = PocketUi.button(this, "", PocketUi.Kind.SOFT,
                view -> chooseGyroSource());
        gyroCard.addView(gyroSourceButton, top(PocketUi.SPACE_2));
        gyroTestReadout = PocketUi.small(this, "Start the test to read live sensor values.");
        gyroCard.addView(gyroTestReadout, top(PocketUi.SPACE_2));
        gyroTestButton = PocketUi.button(this, "Test gyro",
                PocketUi.Kind.TONAL, view -> toggleGyroTest());
        gyroCard.addView(gyroTestButton, top(PocketUi.SPACE_2));
        page.addView(gyroCard, top(PocketUi.SPACE_4));
        updateGyroSourceSummary();

        LinearLayout setupCard = PocketUi.card(this);
        setupCard.addView(PocketUi.text(this, "This controller",
                PocketUi.TEXT_HEADING, PocketUi.textColor(this), 600));
        setupStatus = PocketUi.small(this, "Select a controller to configure its buttons and sticks.");
        setupCard.addView(setupStatus, top(PocketUi.SPACE_1));
        setupPrompt = PocketUi.small(this, "");
        setupCard.addView(setupPrompt, top(PocketUi.SPACE_1));
        setupButton = PocketUi.button(this, "Set up buttons",
                PocketUi.Kind.TONAL, view -> {
                    if (settingUp) cancelButtonSetup();
                    else startButtonSetup();
                });
        setupCard.addView(setupButton, top(PocketUi.SPACE_2));
        setupCard.addView(PocketUi.button(this, "Calibrate sticks",
                PocketUi.Kind.SOFT, view -> showStickCalibration()), top(PocketUi.SPACE_1));
        setupCard.addView(PocketUi.button(this, "Rumble settings and test",
                PocketUi.Kind.SOFT, view -> showRumbleSettings()), top(PocketUi.SPACE_1));
        page.addView(setupCard, top(PocketUi.SPACE_4));

        LinearLayout mapCard = PocketUi.card(this);
        mapCard.addView(PocketUi.text(this, "3DS button mappings",
                PocketUi.TEXT_HEADING, PocketUi.textColor(this), 600));
        mapCard.addView(PocketUi.small(this,
                "These are Apricot's global game defaults. A game's own Controls settings can override them."),
                top(PocketUi.SPACE_1));
        mappingRows = PocketUi.column(this);
        mapCard.addView(mappingRows, top(PocketUi.SPACE_2));
        page.addView(mapCard, top(PocketUi.SPACE_4));
        renderMappingRows();
    }

    private void refreshDevices(int preferredId) {
        int previousId = selected == null ? -1 : selected.getId();
        devices.clear();
        if (inputManager != null) {
            for (int id : inputManager.getInputDeviceIds()) {
                InputDevice device = InputDevice.getDevice(id);
                if (device != null && !device.isVirtual()
                        && ControllerDiagnosticsModel.isControllerSource(device.getSources())) {
                    devices.add(device);
                }
            }
        }
        selected = findDevice(preferredId);
        if (selected == null && !devices.isEmpty()) selected = devices.get(0);
        pressed.clear();
        if (selected == null || selected.getId() != previousId) seenInputs.clear();
        if (selected == null || selected.getId() != previousId) {
            settingUp = false;
            setupDraft = null;
        }
        leftX = leftY = rightX = rightY = leftTrigger = rightTrigger = 0f;
        renderDeviceChoices();
        renderDeviceDetails();
        updateFeedback(selected == null
                ? "No controller connected. Connect one with Bluetooth or USB."
                : "Press any button to see its input.");
    }

    private InputDevice findDevice(int id) {
        for (InputDevice device : devices) {
            if (device.getId() == id) return device;
        }
        return null;
    }

    private void renderDeviceChoices() {
        deviceChoices.removeAllViews();
        if (devices.isEmpty()) {
            deviceChoices.addView(PocketUi.small(this, "No game controller detected."));
            return;
        }
        for (InputDevice device : devices) {
            String label = device.getName() + (selected != null
                    && selected.getId() == device.getId() ? " · Selected" : "");
            TextView choice = PocketUi.text(this, label, PocketUi.TEXT_BODY,
                    selected != null && selected.getId() == device.getId()
                            ? PocketUi.accentColor(this) : PocketUi.textColor(this), 600);
            choice.setFocusable(true);
            choice.setClickable(true);
            choice.setPadding(0, PocketUi.dp(this, 8), 0, PocketUi.dp(this, 8));
            choice.setOnClickListener(view -> {
                stopGyroTest();
                selected = device;
                pressed.clear();
                seenInputs.clear();
                leftX = leftY = rightX = rightY = leftTrigger = rightTrigger = 0f;
                renderDeviceChoices();
                renderDeviceDetails();
                updateFeedback("Press a button on " + device.getName() + ".");
            });
            deviceChoices.addView(choice);
        }
    }

    private void renderDeviceDetails() {
        if (illustration != null) illustration.setDevice(selected);
        if (selected == null) {
            deviceDetails.setText("Connect a USB or Bluetooth gamepad. Input feedback is local to this page.");
            controllerSetup = null;
            renderControllerSetup();
            updateGyroSourceSummary();
            return;
        }
        controllerSetup = ControllerPrefs.setup(this, selected);
        deviceDetails.setText(String.format(Locale.ROOT,
                "%s  ·  device %d  ·  vendor %04X  ·  product %04X",
                selected.getName(), selected.getId(), selected.getVendorId(),
                selected.getProductId()));
        renderControllerSetup();
        updateGyroSourceSummary();
    }

    private void chooseGyroSource() {
        String[] choices = {
                "Controller first · phone fallback",
                "Phone first · controller fallback"
        };
        int selectedChoice = ControllerPrefs.gyroSource(this) == GyroSource.PHONE_FIRST ? 1 : 0;
        AlertDialog dialog = new AlertDialog.Builder(PocketUi.dialogContext(this))
                .setTitle("Preferred gyro source")
                .setSingleChoiceItems(choices, selectedChoice, (shown, which) -> {
                    ControllerPrefs.gyroSource(this, which == 1
                            ? GyroSource.PHONE_FIRST : GyroSource.CONTROLLER_FIRST);
                    updateGyroSourceSummary();
                    shown.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(ignored -> PocketUi.applyDialogChrome(dialog));
        dialog.show();
    }

    private void toggleGyroTest() {
        if (gyroTesting) {
            stopGyroTest();
            updateGyroSourceSummary();
            return;
        }
        phoneGyroscopeAt = 0;
        controllerGyroscopeAt = 0;
        controllerAccelerationAt = 0;
        phoneGyroscopeValues = null;
        controllerGyroscopeValues = null;
        phoneSensorManager = getSystemService(SensorManager.class);
        phoneGyroscope = phoneSensorManager == null ? null
                : phoneSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        controllerSensorManager = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && selected != null ? selected.getSensorManager() : null;
        controllerGyroscope = controllerSensorManager == null ? null
                : controllerSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        controllerAccelerometer = controllerSensorManager == null ? null
                : controllerSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        phoneGyroscopeRegistered = phoneGyroscope != null
                && phoneSensorManager.registerListener(this, phoneGyroscope,
                        SensorManager.SENSOR_DELAY_GAME);
        controllerGyroscopeRegistered = controllerGyroscope != null
                && controllerSensorManager.registerListener(this, controllerGyroscope,
                        SensorManager.SENSOR_DELAY_GAME);
        controllerAccelerationRegistered = controllerAccelerometer != null
                && controllerSensorManager.registerListener(this, controllerAccelerometer,
                        SensorManager.SENSOR_DELAY_GAME);
        gyroTesting = phoneGyroscopeRegistered || controllerGyroscopeRegistered
                || controllerAccelerationRegistered;
        gyroTestButton.setText(gyroTesting ? "Stop gyro test" : "Test gyro");
        if (!gyroTesting) {
            gyroTestReadout.setText("No phone or controller gyroscope is accessible.");
            stopGyroTest();
            return;
        }
        updateGyroSourceSummary();
        gyroTicker.run();
    }

    private void stopGyroTest() {
        gyroTesting = false;
        gyroHandler.removeCallbacks(gyroTicker);
        if (phoneSensorManager != null) phoneSensorManager.unregisterListener(this);
        if (controllerSensorManager != null) controllerSensorManager.unregisterListener(this);
        phoneSensorManager = null;
        controllerSensorManager = null;
        phoneGyroscope = null;
        controllerGyroscope = null;
        controllerAccelerometer = null;
        phoneGyroscopeRegistered = false;
        controllerGyroscopeRegistered = false;
        controllerAccelerationRegistered = false;
        if (gyroTestButton != null) gyroTestButton.setText("Test gyro");
    }

    private void updateGyroSourceSummary() {
        if (gyroSourceSummary == null) return;
        boolean phoneAvailable;
        boolean controllerAvailable;
        if (gyroTesting) {
            long now = SystemClock.elapsedRealtime();
            phoneAvailable = phoneGyroscopeAt > 0 && now - phoneGyroscopeAt < 1000;
            controllerAvailable = controllerAccelerationRegistered
                    && controllerGyroscopeRegistered
                    && controllerAccelerationAt > 0 && now - controllerAccelerationAt < 1000
                    && controllerGyroscopeAt > 0 && now - controllerGyroscopeAt < 1000;
        } else {
            SensorManager phone = getSystemService(SensorManager.class);
            phoneAvailable = phone != null
                    && phone.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null;
            SensorManager controller = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && selected != null ? selected.getSensorManager() : null;
            controllerAvailable = controller != null
                    && controller.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
                    && controller.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null;
        }
        int preference = ControllerPrefs.gyroSource(this);
        int active = GyroSource.activeSource(preference, controllerAvailable, phoneAvailable);
        String controllerState = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                ? "requires Android 12+" : (controllerAvailable ? "ready" : "unavailable");
        String phoneState = phoneAvailable ? "ready" : "unavailable";
        gyroSourceSummary.setText("Preferred: " + GyroSource.label(preference)
                + "\nController sensors: " + controllerState + " · Phone gyro: " + phoneState
                + (gyroTesting ? "\nActive: " + GyroSource.sourceName(active) : ""));
        gyroSourceButton.setText(GyroSource.label(preference));
        if (gyroTesting) updateGyroTestReadout();
    }

    private void updateGyroTestReadout() {
        if (!gyroTesting || gyroTestReadout == null) return;
        long now = SystemClock.elapsedRealtime();
        boolean phoneFresh = phoneGyroscopeRegistered && phoneGyroscopeAt > 0
                && now - phoneGyroscopeAt < 1000;
        boolean controllerFresh = controllerAccelerationRegistered
                && controllerGyroscopeRegistered && controllerAccelerationAt > 0
                && now - controllerAccelerationAt < 1000 && controllerGyroscopeAt > 0
                && now - controllerGyroscopeAt < 1000;
        int active = GyroSource.activeSource(ControllerPrefs.gyroSource(this),
                controllerFresh, phoneFresh);
        String phone = phoneGyroscopeValues == null ? "waiting"
                : vector(phoneGyroscopeValues);
        String controller = controllerGyroscopeValues == null ? "waiting"
                : vector(controllerGyroscopeValues);
        gyroTestReadout.setText("Active: " + GyroSource.sourceName(active)
                + "\nPhone gyro (rad/s): " + phone
                + "\nController gyro (rad/s): " + controller);
    }

    private static String vector(float[] values) {
        return String.format(Locale.ROOT, "%+.2f / %+.2f / %+.2f",
                values[0], values[1], values[2]);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor == controllerAccelerometer) {
            controllerAccelerationAt = SystemClock.elapsedRealtime();
        } else if (event.sensor == phoneGyroscope) {
            phoneGyroscopeAt = SystemClock.elapsedRealtime();
            phoneGyroscopeValues = new float[] {
                    event.values[0], event.values[1], event.values[2]
            };
        } else if (event.sensor == controllerGyroscope) {
            controllerGyroscopeAt = SystemClock.elapsedRealtime();
            controllerGyroscopeValues = new float[] {
                    event.values[0], event.values[1], event.values[2]
            };
        }
        updateGyroTestReadout();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void renderControllerSetup() {
        if (setupStatus == null) return;
        if (selected == null || controllerSetup == null) {
            setupStatus.setText("Connect a controller to configure its own buttons and stick response.");
            setupButton.setEnabled(false);
            return;
        }
        setupButton.setEnabled(true);
        setupButton.setText(settingUp ? "Cancel button setup" : "Set up buttons");
        StringBuilder summary = new StringBuilder(String.format(Locale.ROOT,
                "%s layout · %d button mappings · left dead zone %s · right dead zone %s",
                ControllerSetup.layoutName(controllerSetup.layout),
                controllerSetup.buttonMap.size(),
                percent(controllerSetup.leftDeadzone < 0f ? 0.1f : controllerSetup.leftDeadzone),
                percent(controllerSetup.rightDeadzone < 0f ? 0.1f : controllerSetup.rightDeadzone)));
        for (String target : ControllerSetup.TARGETS) {
            Integer keyCode = controllerSetup.buttonMap.get(target);
            if (keyCode == null) continue;
            String physical = ControllerDiagnosticsModel.buttonName(keyCode);
            summary.append("\n").append(target).append(" \u2190 ")
                    .append(physical == null ? keyCode : physical);
        }
        setupStatus.setText(summary);
        updateSetupPrompt(null);
    }

    private void startButtonSetup() {
        if (selected == null || controllerSetup == null) return;
        setupDraft = controllerSetup.copy();
        setupDraft.buttonMap.clear();
        setupStep = 0;
        settingUp = true;
        setupButton.setText("Cancel button setup");
        updateSetupPrompt(null);
    }

    private void cancelButtonSetup() {
        settingUp = false;
        setupDraft = null;
        renderControllerSetup();
    }

    private void updateSetupPrompt(String message) {
        if (setupPrompt == null) return;
        if (!settingUp || setupDraft == null) {
            setupPrompt.setText("Button setup records each physical button for this controller model.");
            return;
        }
        if (message != null) {
            setupPrompt.setText(message);
            return;
        }
        String target = ControllerSetup.TARGETS[setupStep];
        setupPrompt.setText(String.format(Locale.ROOT, "Step %d of %d — press the controller button for %s.",
                setupStep + 1, ControllerSetup.TARGETS.length, target));
    }

    private static String percent(float value) {
        return value < 0f ? "default (10%)" : String.format(Locale.ROOT, "%.0f%%", value * 100f);
    }

    private void showStickCalibration() {
        if (selected == null || controllerSetup == null) return;
        ControllerSetup original = controllerSetup.copy();
        LinearLayout content = PocketUi.column(this);
        content.addView(PocketUi.small(this,
                "Adjust the dead zone and maximum travel independently for each stick."));

        TextView leftDeadzoneLabel = PocketUi.small(this, "");
        content.addView(leftDeadzoneLabel, top(PocketUi.SPACE_2));
        SeekBar leftDeadzone = new SeekBar(this);
        leftDeadzone.setMax(90);
        leftDeadzone.setProgress(Math.round((controllerSetup.leftDeadzone < 0f
                ? 0.1f : controllerSetup.leftDeadzone) * 100f));
        content.addView(leftDeadzone);
        leftDeadzone.setOnSeekBarChangeListener(slider(value -> {
            controllerSetup.leftDeadzone = value / 100f;
            leftDeadzoneLabel.setText("Left stick dead zone: " + value + "%");
        }));
        leftDeadzoneLabel.setText("Left stick dead zone: " + leftDeadzone.getProgress() + "%");

        TextView leftRangeLabel = PocketUi.small(this, "");
        content.addView(leftRangeLabel, top(PocketUi.SPACE_1));
        SeekBar leftRange = new SeekBar(this);
        leftRange.setMax(100);
        leftRange.setProgress(Math.round((controllerSetup.leftRange - 0.5f) * 100f));
        content.addView(leftRange);
        leftRange.setOnSeekBarChangeListener(slider(value -> {
            controllerSetup.leftRange = 0.5f + value / 100f;
            leftRangeLabel.setText(String.format(Locale.ROOT, "Left stick range: %d%%",
                    Math.round(controllerSetup.leftRange * 100f)));
        }));
        leftRangeLabel.setText(String.format(Locale.ROOT, "Left stick range: %d%%",
                Math.round(controllerSetup.leftRange * 100f)));

        TextView rightDeadzoneLabel = PocketUi.small(this, "");
        content.addView(rightDeadzoneLabel, top(PocketUi.SPACE_2));
        SeekBar rightDeadzone = new SeekBar(this);
        rightDeadzone.setMax(90);
        rightDeadzone.setProgress(Math.round((controllerSetup.rightDeadzone < 0f
                ? 0.1f : controllerSetup.rightDeadzone) * 100f));
        content.addView(rightDeadzone);
        rightDeadzone.setOnSeekBarChangeListener(slider(value -> {
            controllerSetup.rightDeadzone = value / 100f;
            rightDeadzoneLabel.setText("Right stick dead zone: " + value + "%");
        }));
        rightDeadzoneLabel.setText("Right stick dead zone: " + rightDeadzone.getProgress() + "%");

        TextView rightRangeLabel = PocketUi.small(this, "");
        content.addView(rightRangeLabel, top(PocketUi.SPACE_1));
        SeekBar rightRange = new SeekBar(this);
        rightRange.setMax(100);
        rightRange.setProgress(Math.round((controllerSetup.rightRange - 0.5f) * 100f));
        content.addView(rightRange);
        rightRange.setOnSeekBarChangeListener(slider(value -> {
            controllerSetup.rightRange = 0.5f + value / 100f;
            rightRangeLabel.setText(String.format(Locale.ROOT, "Right stick range: %d%%",
                    Math.round(controllerSetup.rightRange * 100f)));
        }));
        rightRangeLabel.setText(String.format(Locale.ROOT, "Right stick range: %d%%",
                Math.round(controllerSetup.rightRange * 100f)));

        AlertDialog dialog = new AlertDialog.Builder(PocketUi.dialogContext(this))
                .setTitle("Stick calibration")
                .setView(content)
                .setPositiveButton("Save", (shown, which) -> saveControllerSetup())
                .setNegativeButton("Cancel", (shown, which) -> {
                    controllerSetup = original;
                    renderControllerSetup();
                })
                .create();
        dialog.setOnShowListener(ignored -> PocketUi.applyDialogChrome(dialog));
        dialog.setOnCancelListener(ignored -> {
            controllerSetup = original;
            renderControllerSetup();
        });
        dialog.show();
    }

    private interface SliderValue {
        void changed(int value);
    }

    private static SeekBar.OnSeekBarChangeListener slider(SliderValue callback) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                callback.changed(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        };
    }

    private void showRumbleSettings() {
        if (selected == null || controllerSetup == null) return;
        ControllerSetup original = controllerSetup.copy();
        LinearLayout content = PocketUi.column(this);
        content.addView(PocketUi.small(this,
                "Choose this controller's UI navigation strength. If Android cannot vibrate the controller, UI feedback uses the phone."));
        TextView level = PocketUi.small(this, "");
        content.addView(level, top(PocketUi.SPACE_2));
        SeekBar strength = new SeekBar(this);
        strength.setMax(3);
        strength.setProgress(controllerSetup.rumble);
        content.addView(strength);
        strength.setOnSeekBarChangeListener(slider(value -> {
            controllerSetup.rumble = value;
            level.setText("UI haptic strength: "
                    + new String[] {"Off", "Weak", "Normal", "Strong"}[value]);
        }));
        level.setText("UI haptic strength: "
                + new String[] {"Off", "Weak", "Normal", "Strong"}[controllerSetup.rumble]);
        content.addView(PocketUi.button(this, "Test rumble",
                PocketUi.Kind.TONAL, view -> testRumble(controllerSetup.rumble)),
                top(PocketUi.SPACE_2));

        AlertDialog dialog = new AlertDialog.Builder(PocketUi.dialogContext(this))
                .setTitle("Rumble")
                .setView(content)
                .setPositiveButton("Save", (shown, which) -> saveControllerSetup())
                .setNegativeButton("Cancel", (shown, which) -> {
                    controllerSetup = original;
                    renderControllerSetup();
                })
                .create();
        dialog.setOnShowListener(ignored -> PocketUi.applyDialogChrome(dialog));
        dialog.setOnCancelListener(ignored -> {
            controllerSetup = original;
            renderControllerSetup();
        });
        dialog.show();
    }

    private void testRumble(int strength) {
        if (selected == null || strength == 0) {
            Toast.makeText(this, "Rumble is off.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            Toast.makeText(this,
                    "Controller vibration needs Android 12 or later. UI feedback will use the phone.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Vibrator vibrator = selected.getVibrator();
        if (vibrator == null || !vibrator.hasVibrator()) {
            Toast.makeText(this, "This controller does not expose a vibrator.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        int amplitude = Math.min(255, strength * 70);
        vibrator.vibrate(VibrationEffect.createOneShot(250, amplitude));
    }

    private void saveControllerSetup() {
        if (selected == null || controllerSetup == null) return;
        ControllerPrefs.setup(this, selected, controllerSetup);
        renderControllerSetup();
        Toast.makeText(this, "Controller settings saved.", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onBackPressed() {
        if (settingUp) {
            cancelButtonSetup();
        } else {
            super.onBackPressed();
        }
    }

    private void updateFeedback(String message) {
        if (eventSummary == null) return;
        eventSummary.setText(message);
        axesSummary.setText(String.format(Locale.ROOT,
                "Circle pad  %+.2f / %+.2f     C-stick  %+.2f / %+.2f     Triggers  %.2f / %.2f",
                leftX, leftY, rightX, rightY, leftTrigger, rightTrigger));
        if (illustration != null) {
            illustration.setState(pressed, leftX, leftY, rightX, rightY,
                    leftTrigger, rightTrigger);
        }
        if (checking) {
            int count = ControllerDiagnosticsModel.checkInputsSeen(seenInputs);
            checkSummary.setText(count == ControllerDiagnosticsModel.CHECK_INPUTS.size()
                    ? "Input check complete. All 16 buttons, directions, and sticks were received."
                    : "Input check: " + count + " of "
                            + ControllerDiagnosticsModel.CHECK_INPUTS.size()
                            + " buttons, directions, and sticks seen. Try the unlit controls.");
        }
    }

    private void toggleCheck() {
        if (checking) {
            checking = false;
            seenInputs.clear();
            checkSummary.setText("Input check cleared.");
        } else {
            checking = true;
            seenInputs.clear();
            checkSummary.setText("Press each button and D-pad direction; move both sticks and triggers.");
        }
    }

    private boolean belongsToSelection(int deviceId) {
        return selected != null && selected.getId() == deviceId;
    }

    private void setAxisButton(String name, boolean down) {
        if (down) {
            pressed.add(name);
            seenInputs.add(name);
        } else {
            pressed.remove(name);
        }
    }

    private void readMappings() {
        for (String target : ControllerDiagnosticsModel.MAPPED_BUTTONS) {
            mappings.put(target, "default");
        }
        try {
            Builder.ensureNative();
            String encoded = GameSettingsBridge.globalSettingsSnapshot(
                    getFilesDir().getAbsolutePath());
            JSONObject snapshot = new JSONObject(encoded);
            JSONObject buttonMapping = snapshot.optJSONObject("buttonMapping");
            if (buttonMapping == null) return;
            for (String target : ControllerDiagnosticsModel.MAPPED_BUTTONS) {
                mappings.put(target, buttonMapping.optString(target, "default"));
            }
        } catch (LinkageError | RuntimeException | org.json.JSONException ignored) {
            // The input test remains usable when the native settings library is unavailable.
        }
    }

    private void renderMappingRows() {
        if (mappingRows == null) return;
        mappingRows.removeAllViews();
        for (String target : ControllerDiagnosticsModel.MAPPED_BUTTONS) {
            LinearLayout row = PocketUi.row(this);
            TextView label = PocketUi.text(this, "3DS " + target, PocketUi.TEXT_BODY,
                    PocketUi.textColor(this), 500);
            row.addView(label, PocketUi.weight());
            TextView value = PocketUi.small(this, mappingLabel(mappings.get(target)));
            row.addView(value);
            row.setFocusable(true);
            row.setClickable(true);
            row.setPadding(PocketUi.dp(this, PocketUi.SPACE_2),
                    PocketUi.dp(this, PocketUi.SPACE_2),
                    PocketUi.dp(this, PocketUi.SPACE_2),
                    PocketUi.dp(this, PocketUi.SPACE_2));
            row.setOnClickListener(view -> chooseMapping(target));
            mappingRows.addView(row);
            if (!target.equals(ControllerDiagnosticsModel.MAPPED_BUTTONS[
                    ControllerDiagnosticsModel.MAPPED_BUTTONS.length - 1])) {
                mappingRows.addView(PocketUi.divider(this));
            }
        }
    }

    private void chooseMapping(String target) {
        String[] values = ControllerDiagnosticsModel.MAPPING_VALUES;
        String[] labels = new String[values.length];
        int selectedIndex = 0;
        for (int i = 0; i < values.length; i++) {
            labels[i] = mappingLabel(values[i]);
            if (values[i].equals(mappings.get(target))) selectedIndex = i;
        }
        AlertDialog dialog = new AlertDialog.Builder(PocketUi.dialogContext(this))
                .setTitle("3DS " + target)
                .setSingleChoiceItems(labels, selectedIndex, (shown, which) -> {
                    saveMapping(target, values[which]);
                    shown.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(ignored -> PocketUi.applyDialogChrome(dialog));
        dialog.show();
    }

    private void saveMapping(String target, String value) {
        try {
            Builder.ensureNative();
            String files = getFilesDir().getAbsolutePath();
            boolean saved = GameSettingsBridge.set(files, files,
                    "global:button:" + target, value);
            if (!saved) {
                Toast.makeText(this, "Could not save this controller mapping.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            mappings.put(target, value);
            renderMappingRows();
            Toast.makeText(this, "3DS " + target + " mapping saved.",
                    Toast.LENGTH_SHORT).show();
        } catch (LinkageError | RuntimeException error) {
            Toast.makeText(this, "Apricot's settings library is unavailable.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private static String mappingLabel(String value) {
        if (value == null || value.isEmpty() || "default".equals(value)) return "Default";
        if ("Off".equals(value)) return "Off";
        if ("L2".equals(value)) return "L2 / ZL";
        if ("R2".equals(value)) return "R2 / ZR";
        return value;
    }

    private LinearLayout.LayoutParams top(int marginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = PocketUi.dp(this, marginDp);
        return params;
    }


}