package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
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
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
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
    private static final String CHECK_INPUTS_LABEL = "Check all inputs";
    private static final String INPUT_TEST_PROMPT = "Press a control to test it.";

    private final Set<String> pressed = new HashSet<>();
    private final Set<String> seenInputs = new HashSet<>();
    private final Map<String, String> mappings = new HashMap<>();
    private final List<InputDevice> devices = new ArrayList<>();

    private InputManager inputManager;
    private InputDevice selected;
    private ControllerPadView illustration;
    private TextView deviceCount;
    private TextView selectedName;
    private TextView deviceDetails;
    private TextView eventSummary;
    private TextView axesSummary;
    private TextView checkSummary;
    private TextView setupStatus;
    private TextView setupPrompt;
    private TextView setupHint;
    private TextView gyroSourceSummary;
    private TextView gyroTestReadout;
    private Button setupButton;
    private Button setupBackButton;
    private Button setupSkipButton;
    private Button stickButton;
    private Button hapticsButton;
    private Button inputCheckButton;
    private Button gyroSourceButton;
    private Button gyroTestButton;
    private LinearLayout deviceChoices;
    private LinearLayout mappingRows;
    private LinearLayout buttonMappingRows;
    private LinearLayout setupNavigation;
    private LinearLayout page;
    private LinearLayout motionCard;
    private LinearLayout mapCard;
    private LinearLayout lowerCards;
    private AlertDialog setupDialog;
    private AlertDialog buttonMappingsDialog;
    private AlertDialog buttonCaptureDialog;
    private PocketUi.Setting buttonMappingsEntry;
    private ControllerSetup controllerSetup;
    private int controllerSetupDeviceId = -1;
    private ControllerSetup setupDraft;
    private final Map<String, Integer> setupCaptured = new HashMap<>();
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
            if (Pads.isController(device)) {
                connected.add(device);
            }
        }
        orderControllers(connected);
        return connected;
    }

    private static void orderControllers(List<InputDevice> controllers) {
        controllers.sort((first, second) -> {
            int external = Boolean.compare(second.isExternal(), first.isExternal());
            if (external != 0) return external;
            return Integer.compare(first.getId(), second.getId());
        });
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
    public void onConfigurationChanged(android.content.res.Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (page == null) return;
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) page.getLayoutParams();
        params.width = PocketUi.dp(this, Math.min(960, configuration.screenWidthDp));
        page.setLayoutParams(params);
        updateLowerCardLayout();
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
                if (setupCaptured.containsValue(event.getKeyCode())) {
                    updateSetupPrompt("Already used. Press a different button.");
                    return true;
                }
                setupCaptured.put(ControllerSetup.TARGETS[setupStep], event.getKeyCode());
                advanceButtonSetup();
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
        page = PocketUi.page(this);
        PocketUi.padBottomForSystemBars(scroll, PocketUi.SPACE_5);
        FrameLayout centered = new FrameLayout(this);
        centered.addView(page, new FrameLayout.LayoutParams(
                PocketUi.dp(this, Math.min(960,
                        getResources().getConfiguration().screenWidthDp)),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        scroll.addView(centered, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        LinearLayout titleRow = PocketUi.row(this);
        titleRow.addView(PocketUi.title(this, "Controllers"), PocketUi.weight());
        deviceCount = PocketUi.chip(this, "0 connected");
        titleRow.addView(deviceCount);
        page.addView(titleRow);
        page.addView(PocketUi.caption(this, "Test, map, and tune a connected controller."),
                top(PocketUi.SPACE_1));

        LinearLayout deviceCard = compactCard();
        LinearLayout selectorHeading = PocketUi.row(this);
        selectorHeading.addView(PocketUi.section(this, "SELECT CONTROLLER"),
                PocketUi.weight());
        deviceChoices = new LinearLayout(this);
        deviceChoices.setOrientation(LinearLayout.HORIZONTAL);
        HorizontalScrollView deviceScroll = new HorizontalScrollView(this);
        deviceScroll.setHorizontalScrollBarEnabled(false);
        deviceScroll.setClipToPadding(false);
        deviceScroll.addView(deviceChoices, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        deviceCard.addView(selectorHeading);
        deviceCard.addView(deviceScroll, top(PocketUi.SPACE_2));
        page.addView(deviceCard, top(PocketUi.SPACE_3));

        LinearLayout testCard = compactCard();
        selectedName = PocketUi.heading(this, "No controller connected");
        testCard.addView(selectedName);
        deviceDetails = PocketUi.small(this, "Connect a controller by USB or Bluetooth.");
        testCard.addView(deviceDetails, top(PocketUi.SPACE_1));
        testCard.addView(PocketUi.section(this, "LIVE INPUT"), top(PocketUi.SPACE_3));
        illustration = new ControllerPadView(this);
        testCard.addView(illustration, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(this, 180)));
        LinearLayout liveRow = PocketUi.row(this);
        eventSummary = PocketUi.body(this, INPUT_TEST_PROMPT);
        liveRow.addView(eventSummary, PocketUi.weight());
        checkSummary = PocketUi.small(this, "0/16");
        liveRow.addView(checkSummary);
        testCard.addView(liveRow, top(PocketUi.SPACE_1));
        axesSummary = PocketUi.caption(this, "");
        testCard.addView(axesSummary, top(PocketUi.SPACE_1));
        inputCheckButton = PocketUi.button(this, CHECK_INPUTS_LABEL,
                PocketUi.Kind.TONAL, view -> toggleCheck());
        testCard.addView(inputCheckButton, top(PocketUi.SPACE_2));

        LinearLayout actions = PocketUi.row(this);
        setupStatus = PocketUi.small(this, "Xbox · 0 mapped · sticks 10% / 10%");
        stickButton = PocketUi.button(this, "Calibrate", PocketUi.Kind.SOFT,
                view -> showStickCalibration());
        hapticsButton = PocketUi.button(this, "Haptics", PocketUi.Kind.SOFT,
                view -> showRumbleSettings());
        setupButton = PocketUi.button(this, "Set up", PocketUi.Kind.PRIMARY,
                view -> {
                    if (settingUp) cancelButtonSetup();
                    else startButtonSetup();
                });
        addAction(actions, setupButton);
        addAction(actions, stickButton);
        addAction(actions, hapticsButton);
        testCard.addView(setupStatus, top(PocketUi.SPACE_2));
        buttonMappingsEntry = PocketUi.setting(this, "controller", "Button mapping",
                view -> showButtonMappings()).chevron(this);
        buttonMappingsEntry.value("Edit this controller’s buttons");
        testCard.addView(buttonMappingsEntry.view, top(PocketUi.SPACE_2));
        testCard.addView(actions, top(PocketUi.SPACE_2));
        setupPrompt = PocketUi.body(this, "");
        setupPrompt.setVisibility(View.GONE);
        testCard.addView(setupPrompt, top(PocketUi.SPACE_1));
        setupHint = PocketUi.caption(this,
                "Skipped buttons keep their mapping; reassigned inputs swap.");
        setupHint.setVisibility(View.GONE);
        testCard.addView(setupHint, top(PocketUi.SPACE_1));
        setupNavigation = PocketUi.row(this);
        setupBackButton = PocketUi.button(this, "Back", PocketUi.Kind.SOFT,
                view -> backButtonSetup());
        setupBackButton.setContentDescription("Return to the previous button");
        setupSkipButton = PocketUi.button(this, "Skip", PocketUi.Kind.TONAL,
                view -> skipButtonSetup());
        setupSkipButton.setContentDescription("Skip this button");
        addAction(setupNavigation, setupBackButton);
        addAction(setupNavigation, setupSkipButton);
        setupNavigation.setVisibility(View.GONE);
        testCard.addView(setupNavigation, top(PocketUi.SPACE_1));
        page.addView(testCard, top(PocketUi.SPACE_3));

        motionCard = compactCard();
        motionCard.addView(PocketUi.heading(this, "Motion"));
        gyroSourceSummary = PocketUi.small(this, "");
        motionCard.addView(gyroSourceSummary, top(PocketUi.SPACE_1));
        LinearLayout motionActions = PocketUi.row(this);
        gyroSourceButton = PocketUi.button(this, "Controller first",
                PocketUi.Kind.SOFT,
                view -> chooseGyroSource());
        gyroTestButton = PocketUi.button(this, "Test",
                PocketUi.Kind.TONAL, view -> toggleGyroTest());
        addAction(motionActions, gyroSourceButton);
        addAction(motionActions, gyroTestButton);
        motionCard.addView(motionActions, top(PocketUi.SPACE_2));
        gyroTestReadout = PocketUi.small(this, "");
        gyroTestReadout.setVisibility(View.GONE);
        motionCard.addView(gyroTestReadout, top(PocketUi.SPACE_2));

        mapCard = compactCard();
        mapCard.addView(PocketUi.heading(this, "3DS buttons"));
        mapCard.addView(PocketUi.caption(this,
                "Default for every game; a game can override it."),
                top(PocketUi.SPACE_1));
        mappingRows = PocketUi.column(this);
        mapCard.addView(mappingRows, top(PocketUi.SPACE_2));

        lowerCards = PocketUi.row(this);
        updateLowerCardLayout();
        updateGyroSourceSummary();
        renderMappingRows();
    }

    private void updateLowerCardLayout() {
        if (page == null || motionCard == null || mapCard == null) return;
        removeFromParent(lowerCards);
        lowerCards.removeAllViews();
        removeFromParent(motionCard);
        removeFromParent(mapCard);
        if (getResources().getConfiguration().screenWidthDp >= 600) {
            addLowerCard(lowerCards, motionCard);
            addLowerCard(lowerCards, mapCard);
            page.addView(lowerCards, top(PocketUi.SPACE_3));
        } else {
            page.addView(motionCard, top(PocketUi.SPACE_3));
            page.addView(mapCard, top(PocketUi.SPACE_3));
        }
    }

    private static void removeFromParent(View view) {
        if (view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }

    private LinearLayout compactCard() {
        LinearLayout card = PocketUi.card(this);
        int inset = PocketUi.dp(this, 14);
        card.setPadding(inset, inset, inset, inset);
        return card;
    }

    private void addAction(LinearLayout row, Button action) {
        LinearLayout.LayoutParams params = PocketUi.weight();
        if (row.getChildCount() > 0) params.leftMargin = PocketUi.dp(this, PocketUi.SPACE_1);
        row.addView(action, params);
    }

    private void addLowerCard(LinearLayout row, LinearLayout card) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (row.getChildCount() > 0) params.leftMargin = PocketUi.dp(this, PocketUi.SPACE_3);
        row.addView(card, params);
    }

    private void refreshDevices(int preferredId) {
        int previousId = selected == null ? -1 : selected.getId();
        devices.clear();
        if (inputManager != null) devices.addAll(connectedControllers(this));
        selected = findDevice(preferredId);
        if (selected == null && !devices.isEmpty()) selected = devices.get(0);
        int selectedId = selected == null ? -1 : selected.getId();
        if (selectedId != previousId) {
            dismissSetupDialog();
            stopGyroTest();
            checking = false;
            checkSummary.setText("0/" + ControllerDiagnosticsModel.CHECK_INPUTS.size());
            inputCheckButton.setText(CHECK_INPUTS_LABEL);
            pressed.clear();
            seenInputs.clear();
            leftX = leftY = rightX = rightY = leftTrigger = rightTrigger = 0f;
            settingUp = false;
            setupDraft = null;
            setupCaptured.clear();
        }
        renderDeviceChoices();
        renderDeviceDetails();
        updateFeedback(selected == null ? "Input test ready when a controller connects."
                : INPUT_TEST_PROMPT);
    }

    private InputDevice findDevice(int id) {
        for (InputDevice device : devices) {
            if (device.getId() == id) return device;
        }
        return null;
    }

    private void renderDeviceChoices() {
        deviceChoices.removeAllViews();
        deviceCount.setText(devices.size() + " connected");
        if (devices.isEmpty()) {
            deviceChoices.addView(PocketUi.small(this, "Connect a controller"));
            return;
        }
        for (int i = 0; i < devices.size(); i++) {
            InputDevice device = devices.get(i);
            boolean isSelected = selected != null && selected.getId() == device.getId();
            String label = (i + 1) + " · " + device.getName();
            Button choice = PocketUi.filterButton(this, label, isSelected,
                    view -> selectDevice(device));
            choice.setMaxWidth(PocketUi.dp(this, 190));
            choice.setContentDescription("Controller " + (i + 1) + ", " + device.getName()
                    + (isSelected ? ", selected" : ""));
            deviceChoices.addView(choice);
        }
    }

    private void selectDevice(InputDevice device) {
        if (selected != null && selected.getId() == device.getId()) return;
        dismissSetupDialog();
        stopGyroTest();
        selected = device;
        settingUp = false;
        setupDraft = null;
        setupCaptured.clear();
        checking = false;
        checkSummary.setText("0/" + ControllerDiagnosticsModel.CHECK_INPUTS.size());
        inputCheckButton.setText(CHECK_INPUTS_LABEL);
        pressed.clear();
        seenInputs.clear();
        leftX = leftY = rightX = rightY = leftTrigger = rightTrigger = 0f;
        renderDeviceChoices();
        renderDeviceDetails();
        updateFeedback(INPUT_TEST_PROMPT);
    }

    private void renderDeviceDetails() {
        if (illustration != null) illustration.setDevice(selected);
        if (selected == null) {
            selectedName.setText("No controller connected");
            deviceDetails.setText("Connect by USB or Bluetooth.");
            controllerSetup = null;
            controllerSetupDeviceId = -1;
            renderControllerSetup();
            updateGyroSourceSummary();
            return;
        }
        if (controllerSetup == null || controllerSetupDeviceId != selected.getId()) {
            controllerSetup = ControllerPrefs.setup(this, selected);
            controllerSetupDeviceId = selected.getId();
        }
        selectedName.setText(selected.getName());
        deviceDetails.setText((selected.isExternal() ? "External" : "Built-in")
                + " · " + ControllerSetup.layoutName(controllerSetup.layout));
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
        gyroTestButton.setText(gyroTesting ? "Stop" : "Test");
        if (!gyroTesting) {
            stopGyroTest();
            gyroTestReadout.setText("No motion sensor available.");
            gyroTestReadout.setVisibility(View.VISIBLE);
            return;
        }
        gyroTestReadout.setVisibility(View.VISIBLE);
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
        if (gyroTestButton != null) gyroTestButton.setText("Test");
        if (gyroTestReadout != null) gyroTestReadout.setVisibility(View.GONE);
    }

    private void updateGyroSourceSummary() {
        if (gyroSourceSummary == null) return;
        long now = SystemClock.elapsedRealtime();
        boolean phoneAvailable = phoneGyroscopeAvailable(now);
        boolean controllerAvailable = controllerMotionAvailable(now);
        int preference = ControllerPrefs.gyroSource(this);
        int active = GyroSource.activeSource(preference, controllerAvailable, phoneAvailable);
        String controllerState = controllerMotionLabel(controllerAvailable);
        String phoneState = phoneAvailable ? "Phone ready" : "Phone unavailable";
        gyroSourceSummary.setText(controllerState + " · " + phoneState
                + (gyroTesting ? " · " + GyroSource.sourceName(active) : ""));
        gyroSourceButton.setText(preference == GyroSource.PHONE_FIRST
                ? "Phone first" : "Controller first");
        if (gyroTesting) updateGyroTestReadout();
    }

    private boolean phoneGyroscopeAvailable(long now) {
        if (gyroTesting) return isFresh(phoneGyroscopeAt, now);
        SensorManager phone = getSystemService(SensorManager.class);
        return phone != null && phone.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null;
    }

    private boolean controllerMotionAvailable(long now) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || selected == null) return false;
        if (gyroTesting) {
            return controllerAccelerationRegistered && controllerGyroscopeRegistered
                    && isFresh(controllerAccelerationAt, now)
                    && isFresh(controllerGyroscopeAt, now);
        }
        SensorManager controller = selected.getSensorManager();
        return controller != null
                && controller.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
                && controller.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null;
    }

    private static boolean isFresh(long timestamp, long now) {
        return timestamp > 0 && now - timestamp < 1000;
    }

    private static String controllerMotionLabel(boolean available) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return "Android 12 required";
        return available ? "Controller ready" : "Controller unavailable";
    }

    private void updateGyroTestReadout() {
        if (!gyroTesting || gyroTestReadout == null) return;
        String phone = phoneGyroscopeValues == null ? "waiting"
                : vector(phoneGyroscopeValues);
        String controller = controllerGyroscopeValues == null ? "waiting"
                : vector(controllerGyroscopeValues);
        gyroTestReadout.setText("Phone  " + phone + "\nController  " + controller);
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
            setupStatus.setText("No controller selected");
            setupButton.setEnabled(false);
            stickButton.setEnabled(false);
            hapticsButton.setEnabled(false);
            inputCheckButton.setEnabled(false);
            setupPrompt.setVisibility(View.GONE);
            if (setupHint != null) setupHint.setVisibility(View.GONE);
            if (setupNavigation != null) setupNavigation.setVisibility(View.GONE);
            if (buttonMappingsEntry != null) {
                buttonMappingsEntry.view.setEnabled(false);
                buttonMappingsEntry.view.setClickable(false);
            }
            return;
        }
        if (buttonMappingsEntry != null) {
            buttonMappingsEntry.view.setEnabled(true);
            buttonMappingsEntry.view.setClickable(true);
            buttonMappingsEntry.value(controllerSetup.buttonMap.isEmpty() ? "Default mapping"
                    : controllerSetup.buttonMap.size() + " custom buttons");
        }
        setupButton.setEnabled(true);
        stickButton.setEnabled(!settingUp);
        hapticsButton.setEnabled(!settingUp);
        inputCheckButton.setEnabled(!settingUp);
        setupButton.setText(settingUp ? "Cancel" : "Set up");
        String buttons = controllerSetup.buttonMap.isEmpty() ? "Default buttons"
                : controllerSetup.buttonMap.size() + " custom buttons";
        String summary = String.format(Locale.ROOT,
                "%s · %s · dead zone L/R %s / %s",
                ControllerSetup.layoutName(controllerSetup.layout), buttons,
                percent(controllerSetup.leftDeadzone < 0f ? 0.1f : controllerSetup.leftDeadzone),
                percent(controllerSetup.rightDeadzone < 0f ? 0.1f : controllerSetup.rightDeadzone));
        setupStatus.setText(summary);
        updateSetupPrompt(null);
    }

    private void startButtonSetup() {
        if (selected == null || controllerSetup == null) return;
        setupDraft = controllerSetup.copy();
        setupCaptured.clear();
        setupStep = 0;
        settingUp = true;
        renderControllerSetup();
    }

    private void cancelButtonSetup() {
        settingUp = false;
        setupDraft = null;
        setupCaptured.clear();
        renderControllerSetup();
    }

    private void backButtonSetup() {
        if (!settingUp || setupStep == 0) return;
        setupStep--;
        setupCaptured.remove(ControllerSetup.TARGETS[setupStep]);
        updateSetupPrompt(null);
    }

    private void skipButtonSetup() {
        if (!settingUp) return;
        setupCaptured.remove(ControllerSetup.TARGETS[setupStep]);
        advanceButtonSetup();
    }

    private void advanceButtonSetup() {
        setupStep++;
        if (setupStep == ControllerSetup.TARGETS.length) {
            finishButtonSetup();
        } else {
            updateSetupPrompt(null);
        }
    }

    private void finishButtonSetup() {
        setupDraft.applyCaptured(setupCaptured);
        controllerSetup = setupDraft;
        ControllerPrefs.setup(this, selected, controllerSetup);
        settingUp = false;
        setupDraft = null;
        setupCaptured.clear();
        Toast.makeText(this, "Button setup saved.", Toast.LENGTH_SHORT).show();
        renderControllerSetup();
    }

    private void updateSetupPrompt(String message) {
        if (setupPrompt == null) return;
        boolean active = settingUp && setupDraft != null;
        setupPrompt.setVisibility(active ? View.VISIBLE : View.GONE);
        if (setupHint != null) setupHint.setVisibility(active ? View.VISIBLE : View.GONE);
        if (setupNavigation != null) setupNavigation.setVisibility(active ? View.VISIBLE : View.GONE);
        if (!active) return;
        setupBackButton.setEnabled(setupStep > 0);
        if (message != null) {
            setupPrompt.setText(message);
            return;
        }
        String target = ControllerSetup.TARGETS[setupStep];
        setupPrompt.setText((setupStep + 1) + " of " + ControllerSetup.TARGETS.length
                + " · Press " + target);
    }

    private static String percent(float value) {
        return String.format(Locale.ROOT, "%.0f%%", value * 100f);
    }

    private void showStickCalibration() {
        if (selected == null || controllerSetup == null) return;
        ControllerSetup original = controllerSetup.copy();
        LinearLayout content = PocketUi.column(this);
        content.addView(PocketUi.caption(this,
                "Set each stick’s dead zone and travel."));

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
        setupDialog = dialog;
        dialog.setOnDismissListener(dismissed -> {
            if (setupDialog == dialog) setupDialog = null;
        });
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
        content.addView(PocketUi.caption(this,
                "For menu feedback. Phone haptics are used when needed."));
        TextView level = PocketUi.small(this, "");
        content.addView(level, top(PocketUi.SPACE_2));
        SeekBar strength = new SeekBar(this);
        strength.setMax(3);
        strength.setProgress(controllerSetup.rumble);
        content.addView(strength);
        strength.setOnSeekBarChangeListener(slider(value -> {
            controllerSetup.rumble = value;
            level.setText("Strength · "
                    + new String[] {"Off", "Weak", "Normal", "Strong"}[value]);
        }));
        level.setText("Strength · "
                + new String[] {"Off", "Weak", "Normal", "Strong"}[controllerSetup.rumble]);
        content.addView(PocketUi.button(this, "Test haptic",
                PocketUi.Kind.TONAL, view -> testRumble(controllerSetup.rumble)),
                top(PocketUi.SPACE_2));

        AlertDialog dialog = new AlertDialog.Builder(PocketUi.dialogContext(this))
                .setTitle("Navigation haptics")
                .setView(content)
                .setPositiveButton("Save", (shown, which) -> saveControllerSetup())
                .setNegativeButton("Cancel", (shown, which) -> {
                    controllerSetup = original;
                    renderControllerSetup();
                })
                .create();
        setupDialog = dialog;
        dialog.setOnDismissListener(dismissed -> {
            if (setupDialog == dialog) setupDialog = null;
        });
        dialog.setOnShowListener(ignored -> PocketUi.applyDialogChrome(dialog));
        dialog.setOnCancelListener(ignored -> {
            controllerSetup = original;
            renderControllerSetup();
        });
        dialog.show();
    }

    private void testRumble(int strength) {
        if (selected == null || strength == 0) {
            Toast.makeText(this, "Navigation haptics are off.", Toast.LENGTH_SHORT).show();
            return;
        }
        int amplitude = Math.min(255, strength * 70);
        Vibrator vibrator = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? selected.getVibrator() : null;
        boolean controller = vibrator != null && vibrator.hasVibrator();
        if (!controller) vibrator = getSystemService(Vibrator.class);
        if (vibrator == null || !vibrator.hasVibrator()) {
            Toast.makeText(this, "No haptic actuator is available.", Toast.LENGTH_SHORT).show();
            return;
        }
        vibrator.vibrate(VibrationEffect.createOneShot(40, amplitude));
        if (!controller) {
            Toast.makeText(this, "Testing phone haptics.", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveControllerSetup() {
        if (selected == null || controllerSetup == null) return;
        ControllerPrefs.setup(this, selected, controllerSetup);
        renderControllerSetup();
        Toast.makeText(this, "Controller settings saved.", Toast.LENGTH_SHORT).show();
    }

    private void showButtonMappings() {
        if (selected == null || controllerSetup == null) return;
        buttonMappingRows = PocketUi.column(this);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(buttonMappingRows, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int screenHeight = getResources().getConfiguration().screenHeightDp;
        int dialogHeight = PocketUi.dp(this, Math.max(240, Math.min(560, screenHeight - 180)));
        scroll.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dialogHeight));
        renderButtonMappingRows();

        AlertDialog dialog = new AlertDialog.Builder(PocketUi.dialogContext(this))
                .setTitle("Button mapping")
                .setView(scroll)
                .setNeutralButton("Reset", null)
                .setPositiveButton("Done", null)
                .create();
        buttonMappingsDialog = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (buttonMappingsDialog == dialog) buttonMappingsDialog = null;
            buttonMappingRows = null;
        });
        dialog.setOnShowListener(ignored -> {
            PocketUi.applyDialogChrome(dialog);
            dialog.getButton(DialogInterface.BUTTON_NEUTRAL)
                    .setOnClickListener(view -> confirmResetButtonMappings());
        });
        dialog.show();
    }

    private void renderButtonMappingRows() {
        if (buttonMappingRows == null || controllerSetup == null) return;
        buttonMappingRows.removeAllViews();
        for (int i = 0; i < ControllerSetup.TARGETS.length; i++) {
            String target = ControllerSetup.TARGETS[i];
            Integer keyCode = controllerSetup.buttonMap.get(target);
            String source = keyCode == null ? "Default"
                    : ControllerDiagnosticsModel.buttonName(keyCode);
            if (source == null) source = "Key " + keyCode;
            PocketUi.Setting row = PocketUi.setting(this, "controller", "3DS " + target,
                    view -> chooseButtonMapping(target));
            row.value(keyCode == null ? "Default mapping" : "Controller: " + source)
                    .chevron(this);
            row.view.setContentDescription("3DS " + target + ", "
                    + (keyCode == null ? "default mapping" : "controller " + source)
                    + ". Change button mapping");
            buttonMappingRows.addView(row.view);
            if (i + 1 < ControllerSetup.TARGETS.length) {
                buttonMappingRows.addView(PocketUi.divider(this));
            }
        }
    }

    private void chooseButtonMapping(String target) {
        AlertDialog dialog = new AlertDialog.Builder(PocketUi.dialogContext(this))
                .setTitle("3DS " + target)
                .setItems(new String[] {"Press a button", "Use default"}, (shown, which) -> {
                    if (which == 0) captureButton(target);
                    else clearButtonMapping(target);
                })
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(ignored -> PocketUi.applyDialogChrome(dialog));
        dialog.show();
    }

    private void captureButton(String target) {
        FrameLayout content = new FrameLayout(this);
        TextView prompt = PocketUi.body(this, "Press the controller button for 3DS " + target + ".");
        content.setPadding(PocketUi.dp(this, PocketUi.SPACE_3),
                PocketUi.dp(this, PocketUi.SPACE_3), PocketUi.dp(this, PocketUi.SPACE_3),
                PocketUi.dp(this, PocketUi.SPACE_3));
        content.addView(prompt);
        content.setFocusable(true);
        content.setFocusableInTouchMode(true);
        AlertDialog dialog = new AlertDialog.Builder(PocketUi.dialogContext(this))
                .setTitle("Map 3DS " + target)
                .setView(content)
                .setNegativeButton("Cancel", null)
                .create();
        buttonCaptureDialog = dialog;
        dialog.setOnKeyListener((shown, keyCode, event) -> {
            if (!belongsToSelection(event.getDeviceId())
                    || ControllerDiagnosticsModel.buttonName(keyCode) == null) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) {
                assignButtonMapping(target, keyCode);
                shown.dismiss();
            }
            return true;
        });
        dialog.setOnDismissListener(ignored -> {
            if (buttonCaptureDialog == dialog) buttonCaptureDialog = null;
        });
        dialog.setOnShowListener(ignored -> {
            PocketUi.applyDialogChrome(dialog);
            content.requestFocus();
        });
        dialog.show();
    }

    private void assignButtonMapping(String target, int keyCode) {
        if (selected == null || controllerSetup == null) return;
        ControllerSetup updated = controllerSetup.copy();
        updated.assignButton(target, keyCode);
        controllerSetup = updated;
        ControllerPrefs.setup(this, selected, controllerSetup);
        renderControllerSetup();
        renderButtonMappingRows();
        Toast.makeText(this, "3DS " + target + " mapped to "
                + ControllerDiagnosticsModel.buttonName(keyCode) + ".", Toast.LENGTH_SHORT).show();
    }

    private void clearButtonMapping(String target) {
        if (selected == null || controllerSetup == null) return;
        ControllerSetup updated = controllerSetup.copy();
        updated.clearButton(target);
        controllerSetup = updated;
        ControllerPrefs.setup(this, selected, controllerSetup);
        renderControllerSetup();
        renderButtonMappingRows();
        Toast.makeText(this, "3DS " + target + " uses the default mapping.",
                Toast.LENGTH_SHORT).show();
    }

    private void confirmResetButtonMappings() {
        AlertDialog dialog = new AlertDialog.Builder(PocketUi.dialogContext(this))
                .setTitle("Reset button mappings?")
                .setMessage("Only this controller’s custom buttons will be cleared.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (shown, which) -> {
                    if (selected == null || controllerSetup == null) return;
                    controllerSetup = controllerSetup.copy();
                    controllerSetup.buttonMap.clear();
                    controllerSetup.setUp = false;
                    ControllerPrefs.setup(this, selected, controllerSetup);
                    renderControllerSetup();
                    renderButtonMappingRows();
                    Toast.makeText(this, "Button mappings reset.", Toast.LENGTH_SHORT).show();
                })
                .create();
        dialog.setOnShowListener(ignored -> PocketUi.applyDialogChrome(dialog));
        dialog.show();
    }

    private void dismissSetupDialog() {
        AlertDialog dialog = setupDialog;
        setupDialog = null;
        if (dialog != null) dialog.dismiss();
        AlertDialog capture = buttonCaptureDialog;
        buttonCaptureDialog = null;
        if (capture != null) capture.dismiss();
        AlertDialog mappings = buttonMappingsDialog;
        buttonMappingsDialog = null;
        if (mappings != null) mappings.dismiss();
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
                "Left stick  %+.2f / %+.2f    Right stick  %+.2f / %+.2f\nTriggers  %.2f / %.2f",
                leftX, leftY, rightX, rightY, leftTrigger, rightTrigger));
        if (illustration != null) {
            illustration.setState(pressed, leftX, leftY, rightX, rightY,
                    leftTrigger, rightTrigger);
        }
        if (checking) {
            int count = ControllerDiagnosticsModel.checkInputsSeen(seenInputs);
            checkSummary.setText(count + "/" + ControllerDiagnosticsModel.CHECK_INPUTS.size()
                    + (count == ControllerDiagnosticsModel.CHECK_INPUTS.size()
                            ? " · done" : ""));
            inputCheckButton.setText("Reset check");
        }
    }

    private void toggleCheck() {
        if (checking) {
            checking = false;
            seenInputs.clear();
            checkSummary.setText("0/" + ControllerDiagnosticsModel.CHECK_INPUTS.size());
            inputCheckButton.setText(CHECK_INPUTS_LABEL);
        } else {
            checking = true;
            seenInputs.clear();
            checkSummary.setText("0/" + ControllerDiagnosticsModel.CHECK_INPUTS.size());
            inputCheckButton.setText("Reset check");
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
        String[] targets = ControllerDiagnosticsModel.MAPPED_BUTTONS;
        for (int i = 0; i < targets.length; i += 2) {
            LinearLayout row = PocketUi.row(this);
            addMappingCell(row, targets[i]);
            if (i + 1 < targets.length) addMappingCell(row, targets[i + 1]);
            mappingRows.addView(row);
            if (i + 2 < targets.length) mappingRows.addView(PocketUi.divider(this));
        }
    }

    private void addMappingCell(LinearLayout row, String target) {
        LinearLayout cell = PocketUi.column(this);
        TextView label = PocketUi.label(this, target);
        TextView value = PocketUi.caption(this, mappingLabel(mappings.get(target)));
        cell.addView(label);
        cell.addView(value, top(PocketUi.SPACE_1));
        cell.setPadding(PocketUi.dp(this, PocketUi.SPACE_1),
                PocketUi.dp(this, PocketUi.SPACE_2),
                PocketUi.dp(this, PocketUi.SPACE_1),
                PocketUi.dp(this, PocketUi.SPACE_2));
        cell.setMinimumHeight(PocketUi.dp(this, 64));
        cell.setFocusable(true);
        cell.setClickable(true);
        cell.setContentDescription("3DS " + target + " uses "
                + mappingLabel(mappings.get(target)) + ". Change mapping");
        cell.setOnClickListener(view -> chooseMapping(target));
        LinearLayout.LayoutParams params = PocketUi.weight();
        if (row.getChildCount() > 0) params.leftMargin = PocketUi.dp(this, PocketUi.SPACE_2);
        row.addView(cell, params);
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