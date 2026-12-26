package com.micheleyin.apricotnative;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guards the Java package rename (#42): JNI exports must target
 * {@code com.micheleyin.apricotnative}, not the old Pocket Native package.
 */
public final class JniPackageSymbolsTest {
    private static final String EXPECTED =
            "Java_com_micheleyin_apricotnative_";
    private static final Pattern JNI_EXPORT = Pattern.compile(
            "Java_com_[A-Za-z0-9_]+");

    public static void main(String[] args) throws Exception {
        Path lib = Paths.get("android/src/lib.rs");
        Path kits = Paths.get("android/src/kits.rs");
        if (!Files.isRegularFile(lib) || !Files.isRegularFile(kits)) {
            throw new AssertionError("android JNI sources missing from cwd; run from repo root");
        }
        String text = new String(Files.readAllBytes(lib), StandardCharsets.UTF_8)
                + new String(Files.readAllBytes(kits), StandardCharsets.UTF_8);
        Matcher matcher = JNI_EXPORT.matcher(text);
        List<String> found = new ArrayList<>();
        List<String> bad = new ArrayList<>();
        while (matcher.find()) {
            String symbol = matcher.group();
            found.add(symbol);
            if (!symbol.startsWith(EXPECTED)) {
                bad.add(symbol);
            }
        }
        check(!found.isEmpty(), "expected JNI Java_com_* exports in android/src/lib.rs");
        check(bad.isEmpty(), "stale JNI package symbols: " + bad);
        check(found.stream().anyMatch(s -> s.contains("Game_")),
                "Game JNI bindings present");
        check(found.stream().anyMatch(s -> s.contains("GameSettingsBridge_")),
                "GameSettingsBridge JNI bindings present");
        check(found.stream().anyMatch(s -> s.contains("GameKits_")),
                "GameKits JNI bindings present");
        System.out.println("JniPackageSymbolsTest passed (" + found.size() + " symbols)");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
