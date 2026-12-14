package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.os.Handler;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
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
        implements InputManager.InputDeviceListener {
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
    private LinearLayout deviceChoices;
    private LinearLayout mappingRows;
    private float leftX;
    private float leftY;
    private float rightX;
    private float rightY;
    private float leftTrigger;
    private float rightTrigger;
    private boolean checking;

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
            entry.value("No controller connected · Tap to test inputs and mappings");
        } else if (connected.size() == 1) {
            entry.value("Connected: " + selected.getName()
                    + " · Tap to test inputs and mappings");
        } else {
            entry.value(connected.size() + " controllers connected"
                    + " · Tap to test inputs and mappings");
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
        if (inputManager != null) inputManager.unregisterInputDeviceListener(this);
        super.onStop();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        String name = ControllerDiagnosticsModel.buttonName(event.getKeyCode());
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
                "Test connected controllers and configure Apricot's 3DS button mappings.");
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
            return;
        }
        deviceDetails.setText(String.format(Locale.ROOT,
                "%s  ·  device %d  ·  vendor %04X  ·  product %04X",
                selected.getName(), selected.getId(), selected.getVendorId(),
                selected.getProductId()));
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