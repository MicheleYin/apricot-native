package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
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
    private ControllerIllustration illustration;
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

        TextView title = PocketUi.text(this, "Controller diagnostics",
                PocketUi.TEXT_TITLE, PocketUi.textColor(this), 700);
        page.addView(title);
        TextView intro = PocketUi.small(this,
                "Check the controls Android sends to Apricot's Nintendo 3DS input layer.");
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
        illustration = new ControllerIllustration(this);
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

    private static final class ControllerIllustration extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF shell = new RectF();
        private final Set<String> active = new HashSet<>();
        private float lx, ly, rx, ry, lt, rt;

        ControllerIllustration(Context context) {
            super(context);
            setContentDescription("Original controller diagram with live 3DS button feedback");
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        void setState(Set<String> pressed, float leftX, float leftY, float rightX, float rightY,
                float leftTrigger, float rightTrigger) {
            active.clear();
            active.addAll(pressed);
            lx = leftX;
            ly = leftY;
            rx = rightX;
            ry = rightY;
            lt = leftTrigger;
            rt = rightTrigger;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float scale = getResources().getDisplayMetrics().density;
            float width = getWidth();
            float height = getHeight();
            float pad = 12f * scale;
            shell.set(pad, height * 0.13f, width - pad, height * 0.88f);
            paint.setColor(PocketUi.col(getContext(), ThemeIds.Role.CARD));
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(shell, 30f * scale, 30f * scale, paint);
            paint.setColor(PocketUi.col(getContext(), ThemeIds.Role.CARD_STROKE));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * scale);
            canvas.drawRoundRect(shell, 30f * scale, 30f * scale, paint);
            paint.setStyle(Paint.Style.FILL);

            float cx = width / 2f;
            float cy = (shell.top + shell.bottom) / 2f;
            float radius = Math.min(width * 0.045f, 18f * scale);
            stick(canvas, cx - width * 0.19f, cy + 10f * scale, radius * 1.65f,
                    lx, ly, scale);
            dpad(canvas, cx - width * 0.34f, cy + 12f * scale, radius, scale);
            stick(canvas, cx + width * 0.19f, cy + 10f * scale, radius * 1.65f,
                    rx, ry, scale);
            button(canvas, cx + width * 0.35f, cy - 19f * scale, radius,
                    "X", active.contains("X"), scale);
            button(canvas, cx + width * 0.40f, cy + 13f * scale, radius,
                    "A", active.contains("A"), scale);
            button(canvas, cx + width * 0.30f, cy + 43f * scale, radius,
                    "B", active.contains("B"), scale);
            button(canvas, cx + width * 0.25f, cy + 13f * scale, radius,
                    "Y", active.contains("Y"), scale);
            button(canvas, cx - width * 0.24f, shell.top + 17f * scale, radius * 0.72f,
                    "L", active.contains("L") || active.contains("ZL") || lt > 0.5f, scale);
            button(canvas, cx + width * 0.24f, shell.top + 17f * scale, radius * 0.72f,
                    "R", active.contains("R") || active.contains("ZR") || rt > 0.5f, scale);
            button(canvas, cx - width * 0.08f, cy + 12f * scale, radius * 0.57f,
                    "−", active.contains("Select"), scale);
            button(canvas, cx + width * 0.08f, cy + 12f * scale, radius * 0.57f,
                    "+", active.contains("Start"), scale);
        }

        private void stick(Canvas canvas, float x, float y, float radius,
                float axisX, float axisY, float scale) {
            paint.setColor(PocketUi.col(getContext(), ThemeIds.Role.TINT));
            canvas.drawCircle(x, y, radius, paint);
            paint.setColor(PocketUi.col(getContext(), ThemeIds.Role.CARD_STROKE));
            canvas.drawCircle(x, y, radius, paint);
            paint.setColor(PocketUi.col(getContext(), ThemeIds.Role.BANANA));
            canvas.drawCircle(x + axisX * radius * 0.58f, y + axisY * radius * 0.58f,
                    radius * 0.48f, paint);
        }

        private void dpad(Canvas canvas, float x, float y, float radius, float scale) {
            String[] names = {"Up", "Right", "Down", "Left"};
            float[][] offsets = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
            for (int i = 0; i < names.length; i++) {
                button(canvas, x + offsets[i][0] * radius * 1.2f,
                        y + offsets[i][1] * radius * 1.2f, radius * 0.63f,
                        names[i], active.contains(names[i]), scale);
            }
        }

        private void button(Canvas canvas, float x, float y, float radius, String label,
                boolean selected, float scale) {
            paint.setColor(PocketUi.col(getContext(), selected
                    ? ThemeIds.Role.BANANA : ThemeIds.Role.TINT));
            canvas.drawCircle(x, y, radius, paint);
            paint.setColor(PocketUi.col(getContext(), selected
                    ? ThemeIds.Role.ON_BANANA : ThemeIds.Role.TEXT));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(Math.max(9f * scale, radius * 0.82f));
            paint.setTypeface(PocketUi.face(600));
            canvas.drawText(label, x, y + paint.getTextSize() * 0.34f, paint);
        }
    }
}
