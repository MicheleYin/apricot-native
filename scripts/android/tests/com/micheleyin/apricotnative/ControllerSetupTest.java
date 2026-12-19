package com.micheleyin.apricotnative;

public final class ControllerSetupTest {
    public static void main(String[] args) {
        modelDefaultsFollowControllerFamily();
        profileRoundTripsPerButtonMappingAndCalibration();
        partialSetupKeepsSkippedButtonsAndMovesCapturedKeys();
        individualButtonChangesSwapAndReset();
        invalidProfileValuesAreBounded();
        nativeMappingsUseFrontendButtonCodes();
        System.out.println("ControllerSetupTest: ok");
    }

    private static void modelDefaultsFollowControllerFamily() {
        equal(ControllerSetup.PLAYSTATION,
                ControllerSetup.forDevice("Wireless Controller", 0x054c).layout);
        equal(ControllerSetup.NINTENDO,
                ControllerSetup.forDevice("Nintendo Switch Pro Controller").layout);
        equal(ControllerSetup.XBOX,
                ControllerSetup.forDevice("Xbox Wireless Controller").layout);
    }

    private static void profileRoundTripsPerButtonMappingAndCalibration() {
        ControllerSetup setup = ControllerSetup.forDevice("Xbox Controller");
        setup.mapButton("A", 96);
        setup.mapButton("Start", 108);
        setup.leftDeadzone = 0.17f;
        setup.rightDeadzone = 0.23f;
        setup.leftRange = 1.2f;
        setup.rightRange = 0.8f;
        setup.rumble = 3;
        setup.setUp = true;

        ControllerSetup restored = ControllerSetup.decode(setup.encode(), "Xbox Controller");
        equal(96, restored.buttonMap.get("A"));
        equal(108, restored.buttonMap.get("Start"));
        near(0.17f, restored.leftDeadzone);
        near(0.23f, restored.rightDeadzone);
        near(1.2f, restored.leftRange);
        near(0.8f, restored.rightRange);
        equal(3, restored.rumble);
        check(restored.setUp, "completed setup is retained");
    }

    private static void partialSetupKeepsSkippedButtonsAndMovesCapturedKeys() {
        ControllerSetup setup = new ControllerSetup();
        setup.mapButton("A", 96);
        setup.mapButton("B", 97);
        setup.mapButton("Start", 108);

        java.util.Map<String, Integer> captured = new java.util.LinkedHashMap<>();
        captured.put("A", 97);
        captured.put("Up", 19);
        setup.applyCaptured(captured);

        equal(97, setup.buttonMap.get("A"));
        equal(96, setup.buttonMap.get("B"));
        equal(108, setup.buttonMap.get("Start"));
        equal(null, setup.buttonMap.get("Up"));
        check(setup.setUp, "partial setup is saved");
    }

    private static void individualButtonChangesSwapAndReset() {
        ControllerSetup setup = new ControllerSetup();
        setup.mapButton("A", 96);
        setup.mapButton("B", 97);

        setup.assignButton("A", 97);
        equal(97, setup.buttonMap.get("A"));
        equal(96, setup.buttonMap.get("B"));

        setup.clearButton("A");
        equal(null, setup.buttonMap.get("A"));
        equal(null, setup.buttonMap.get("B"));
    }

    private static void invalidProfileValuesAreBounded() {
        ControllerSetup setup = ControllerSetup.decode(
                "v1;3;0.95;-0.2;2.0;0.1;9;1;A=96,Unknown=97",
                "Wireless Controller", 0x054c);
        equal(ControllerSetup.PLAYSTATION, setup.layout);
        near(0.9f, setup.leftDeadzone);
        near(-1f, setup.rightDeadzone);
        near(1.5f, setup.leftRange);
        near(0.5f, setup.rightRange);
        equal(3, setup.rumble);
        equal(1, setup.buttonMap.size());
    }

    private static void nativeMappingsUseFrontendButtonCodes() {
        ControllerSetup setup = new ControllerSetup();
        setup.mapButton("A", 96);
        setup.mapButton("L3", 106);
        setup.mapButton("Up", 19);
        equal("96:305,106:706,19:544", setup.nativeMapping());
        equal(0, ControllerSetup.padCode("Not a button"));
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void near(float expected, float actual) {
        if (Math.abs(expected - actual) >= 0.0001f) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static void equal(Object expected, Object actual) {
        if (expected == null ? actual == null : expected.equals(actual)) return;
        throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
