package com.micheleyin.apricotnative;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;

import java.util.concurrent.CountDownLatch;

/** Android text entry for a title's software-keyboard applet. */
final class GameKeyboard {
    private static final class Request {
        final String hint, warning;
        String initial;
        final int maxLength;
        final String[] buttons;
        final boolean password, numeric;
        final CountDownLatch completed = new CountDownLatch(1);
        volatile Bundle result;
        AlertDialog dialog;
        EditText field;
        boolean done;

        Request(String hint, String initial, int maxLength, String[] buttons,
                boolean password, boolean numeric, String warning) {
            this.hint = hint;
            this.initial = initial;
            this.maxLength = maxLength;
            this.buttons = buttons == null || buttons.length == 0 ? new String[] {"OK"} : buttons.clone();
            this.password = password;
            this.numeric = numeric;
            this.warning = warning;
        }
    }

    private static Game screen;
    private static Request pending;

    private GameKeyboard() {}

    static boolean isOpen() {
        synchronized (GameKeyboard.class) {
            return pending != null && pending.dialog != null;
        }
    }

    /** Cancel the open text dialog (Back / B). True when there was one. */
    static boolean cancelOpen() {
        final Request request;
        synchronized (GameKeyboard.class) {
            request = pending;
        }
        if (request == null || request.dialog == null) return false;
        finish(request, result(request.field != null
                ? request.field.getText().toString() : request.initial, 0, true));
        return true;
    }

    static Bundle ask(Game activity, String hint, String initial, int maxLength, String[] buttons,
                      boolean password, boolean numeric, String warning) {
        Request request = new Request(hint, initial, maxLength, buttons,
                password, numeric, warning);
        synchronized (GameKeyboard.class) {
            if (pending != null) return result(initial, 0, true);
            pending = request;
            screen = activity;
        }
        activity.runOnUiThread(GameKeyboard::showSafely);
        try {
            request.completed.await();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            activity.runOnUiThread(() -> finish(request,
                    result(request.initial, 0, true)));
        }
        return request.result;
    }

    static void screen(Game activity) {
        synchronized (GameKeyboard.class) {
            screen = activity;
        }
        showSafely();
    }

    static void gone(Game activity) {
        Request request;
        synchronized (GameKeyboard.class) {
            if (screen != activity) return;
            screen = null;
            request = pending;
        }
        if (request == null) return;
        if (request.field != null) request.initial = request.field.getText().toString();
        dismiss(request);
        if (activity.isFinishing()) {
            finish(request, result(request.initial, 0, true));
        }
    }

    private static Bundle result(String text, int button, boolean cancelled) {
        Bundle result = new Bundle();
        result.putString("text", text);
        result.putInt("button", button);
        result.putBoolean("cancelled", cancelled);
        return result;
    }

    private static void finish(Request request, Bundle answer) {
        synchronized (GameKeyboard.class) {
            if (request.done) return;
            request.done = true;
            if (pending == request) pending = null;
        }
        dismiss(request);
        request.result = answer;
        request.completed.countDown();
    }

    private static void dismiss(Request request) {
        AlertDialog dialog = request.dialog;
        request.dialog = null;
        if (dialog == null) return;
        try {
            dialog.setOnCancelListener(null);
            dialog.dismiss();
        } catch (RuntimeException error) {
            android.util.Log.w("PocketNative", "could not close the text-entry dialog", error);
        }
    }

    private static void show() {
        final Request request;
        final Game activity;
        synchronized (GameKeyboard.class) {
            request = pending;
            activity = screen;
        }
        if (request == null || request.done || request.dialog != null) return;
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            finish(request, result(request.initial, 0, true));
            return;
        }

        EditText field = new EditText(activity);
        field.setSingleLine(true);
        field.setInputType(inputType(request));
        field.setImeOptions(EditorInfo.IME_ACTION_DONE
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        field.setHint(request.hint);
        if (request.maxLength > 0) {
            field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(request.maxLength)});
        }
        String initial = request.initial == null ? "" : request.initial;
        if (request.maxLength > 0 && initial.length() > request.maxLength) {
            initial = initial.substring(0, request.maxLength);
        }
        field.setText(initial);
        field.setSelection(field.getText().length());
        FrameLayout box = new FrameLayout(activity);
        box.setPadding(PocketUi.dp(activity, PocketUi.SPACE_5),
                PocketUi.dp(activity, PocketUi.SPACE_2),
                PocketUi.dp(activity, PocketUi.SPACE_5),
                PocketUi.dp(activity, PocketUi.SPACE_4));
        box.addView(field);

        AlertDialog.Builder builder = PocketUi.dialog(activity)
                .setTitle("Enter text")
                .setView(box)
                .setCancelable(request.buttons.length > 1);
        if (request.warning != null && !request.warning.isEmpty()) {
            builder.setMessage(request.warning);
        } else if (request.hint != null && !request.hint.isEmpty()) {
            builder.setMessage(request.hint);
        }
        int count = request.buttons.length;
        if (count > 1) {
            builder.setNegativeButton(request.buttons[0],
                    (dialog, which) -> finish(request, result(field.getText().toString(), 0, false)));
        }
        if (count > 2) {
            builder.setNeutralButton(request.buttons[1],
                    (dialog, which) -> finish(request, result(field.getText().toString(), 1, false)));
        }
        String confirm = request.buttons[count - 1];
        builder.setPositiveButton(confirm, (dialog, which) -> finish(request,
                result(field.getText().toString(), count - 1, false)));

        AlertDialog dialog = builder.create();
        dialog.setCanceledOnTouchOutside(false);
        PocketUi.bindControllerBack(dialog);
        dialog.setOnCancelListener(ignored -> finish(request,
                result(field.getText().toString(), 0, true)));
        PocketUi.onShow(dialog, ignored -> {
            field.requestFocus();
            android.view.Window window = dialog.getWindow();
            if (window != null) {
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                        | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                PadFocus.watch(window);
            }
            Button confirmButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (confirmButton != null) {
                confirmButton.setBackground(PocketUi.ripple(activity,
                        PocketUi.round(activity, PocketUi.col(activity, ThemeIds.Role.BANANA),
                                PocketUi.RADIUS_CONTROL, 0, 0)));
                confirmButton.setTextColor(PocketUi.col(activity, ThemeIds.Role.ON_BANANA));
            }
            InputMethodManager input = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (input != null) input.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
        });
        field.setOnEditorActionListener((view, action, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (action == EditorInfo.IME_ACTION_DONE || enter) {
                finish(request, result(field.getText().toString(), count - 1, false));
                return true;
            }
            return false;
        });
        request.field = field;
        request.dialog = dialog;
        dialog.show();
    }

    private static void showSafely() {
        try {
            show();
        } catch (RuntimeException error) {
            android.util.Log.e("PocketNative", "could not show the Android text-entry dialog", error);
            Request request;
            synchronized (GameKeyboard.class) {
                request = pending;
            }
            if (request != null) finish(request, result(request.initial, 0, true));
        }
    }

    private static int inputType(Request request) {
        int type;
        if (request.numeric) {
            type = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                    | InputType.TYPE_NUMBER_FLAG_SIGNED;
            if (request.password) type |= InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        } else {
            type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
            if (request.password) type |= InputType.TYPE_TEXT_VARIATION_PASSWORD;
        }
        return type;
    }
}
