package com.micheleyin.apricotnative;

public final class StatsConfigTest {
    public static void main(String[] args) {
        StatsConfig off = StatsConfig.fromNative("off", "", false);
        check(!off.enabled && !off.hasItems(), "off disables every HUD item");

        StatsConfig minimal = StatsConfig.fromNative("minimal", null, false);
        check(minimal.fps && minimal.graph && !minimal.pace && !minimal.battery,
                "minimal contains only FPS and the frame-time graph");

        StatsConfig normal = StatsConfig.fromNative("normal", null, false);
        check(normal.pace && normal.onePercentLow && normal.power && !normal.frame
                        && !normal.clock,
                "normal contains the live core and device metrics");

        StatsConfig custom = StatsConfig.fromNative("custom", "fps,clock", false);
        check(custom.fps && custom.clock && !custom.graph && !custom.battery,
                "custom uses the saved item selection");
        boolean[] items = custom.itemSelection();
        check("fps,clock".equals(StatsConfig.encodeItems(items)),
                "custom selections serialize to native HUD item identifiers");

        StatsConfig inherited = StatsConfig.fromNative("full", "fps", true);
        check(inherited.modeIndex == 3 && inherited.followsGlobal,
                "inherited modes retain their global value for the picker");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
