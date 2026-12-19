package com.micheleyin.apricotnative;

import java.util.Arrays;

public final class ControllerDiagnosticsModelTest {
    public static void main(String[] args) {
        sourcesRequireCompleteControllerClass();
        androidKeysUseApricotLabels();
        axesAndTriggersAreBounded();
        controllerArtworkMatchesDeviceAndButtonLayout();
        checkCountsOnlyKnownInputs();
    }

    private static void sourcesRequireCompleteControllerClass() {
        check(ControllerDiagnosticsModel.isControllerSource(
                ControllerDiagnosticsModel.SOURCE_GAMEPAD), "gamepad source accepted");
        check(ControllerDiagnosticsModel.isControllerSource(
                ControllerDiagnosticsModel.SOURCE_JOYSTICK), "joystick source accepted");
        check(ControllerDiagnosticsModel.isControllerSource(
                ControllerDiagnosticsModel.SOURCE_GAMEPAD
                        | ControllerDiagnosticsModel.SOURCE_JOYSTICK),
                "combined gamepad and joystick sources accepted");
        check(!ControllerDiagnosticsModel.isControllerSource(0x00000101),
                "keyboard source rejected");
        check(!ControllerDiagnosticsModel.isControllerSource(0x00000001),
                "generic source rejected");
    }

    private static void androidKeysUseApricotLabels() {
        equal("A", ControllerDiagnosticsModel.buttonName(96));
        equal("B", ControllerDiagnosticsModel.buttonName(97));
        equal("L", ControllerDiagnosticsModel.buttonName(102));
        equal("ZL", ControllerDiagnosticsModel.buttonName(104));
        equal("Start", ControllerDiagnosticsModel.buttonName(108));
        equal("Up", ControllerDiagnosticsModel.buttonName(19));
        equal(null, ControllerDiagnosticsModel.buttonName(4));
    }

    private static void axesAndTriggersAreBounded() {
        equal(0f, ControllerDiagnosticsModel.clampAxis(Float.NaN));
        equal(1f, ControllerDiagnosticsModel.clampAxis(1.4f));
        equal(-1f, ControllerDiagnosticsModel.clampAxis(-1.4f));
        check(ControllerDiagnosticsModel.triggerPressed(0.6f, 0f),
                "trigger threshold passed");
        check(!ControllerDiagnosticsModel.triggerPressed(0.5f, 0.2f),
                "trigger threshold is strict");
        check(ControllerDiagnosticsModel.triggerPressed(0f, 0.7f),
                "alternate trigger axis accepted");
    }

    private static void controllerArtworkMatchesDeviceAndButtonLayout() {
        equal("xbox", ControllerDiagnosticsModel.controllerArtKind(
                "Xbox Wireless Controller", 0));
        equal("ps", ControllerDiagnosticsModel.controllerArtKind(
                "Wireless Controller", 0x054c));
        equal("pro", ControllerDiagnosticsModel.controllerArtKind(
                "Pro Controller", 0x057e));
        equal("joycon", ControllerDiagnosticsModel.controllerArtKind("Joy-Con (L)", 0));
        equal("thor", ControllerDiagnosticsModel.controllerArtKind("AYN Thor", 0));
        equal("generic", ControllerDiagnosticsModel.controllerArtKind(null, 0));
        equal("thor", ControllerDiagnosticsModel.controllerArtKind(
                "Odin Controller", ControllerDiagnosticsModel.AYN, true, true));
        equal("generic", ControllerDiagnosticsModel.controllerArtKind(
                "Odin Controller", ControllerDiagnosticsModel.AYN, true, false));
        equal("xbox", ControllerDiagnosticsModel.controllerArtKind(
                "Xbox Wireless Controller", ControllerDiagnosticsModel.AYN, true, true));
        equal("thor", ControllerDiagnosticsModel.controllerArtKind(
                "gpio-keys", 0, false, true));
        equal("generic", ControllerDiagnosticsModel.controllerArtKind(
                "gpio-keys", 0, false, false));
        check(ControllerDiagnosticsModel.handheldPad(
                "Odin Controller", ControllerDiagnosticsModel.AYN, true),
                "Thor Odin Controller is the handheld pad");
        check(!ControllerDiagnosticsModel.handheldPad(
                "Xbox Wireless Controller", ControllerDiagnosticsModel.AYN, true),
                "AYN-mapped Xbox pad is not the handheld");
        equal("east", ControllerDiagnosticsModel.controllerArtPart("A", "joycon"));
        equal("south", ControllerDiagnosticsModel.controllerArtPart("A", "xbox"));
        equal("dright", ControllerDiagnosticsModel.controllerArtPart("Right", "generic"));
        equal("plus", ControllerDiagnosticsModel.controllerArtPart("Start", "generic"));
        equal("xbox", ControllerDiagnosticsModel.controllerArtLabels("generic"));
    }

    private static void checkCountsOnlyKnownInputs() {
        equal(3, ControllerDiagnosticsModel.checkInputsSeen(
                Arrays.asList("A", "A", "Right stick", "Up", "Unknown")));
        equal(ControllerDiagnosticsModel.CHECK_INPUTS.size(),
                ControllerDiagnosticsModel.checkInputsSeen(
                        ControllerDiagnosticsModel.CHECK_INPUTS));
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void equal(Object expected, Object actual) {
        if (expected instanceof Float && actual instanceof Float) {
            if (Math.abs((Float) expected - (Float) actual) < 0.0001f) return;
        } else if (expected == null ? actual == null : expected.equals(actual)) {
            return;
        }
        throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
