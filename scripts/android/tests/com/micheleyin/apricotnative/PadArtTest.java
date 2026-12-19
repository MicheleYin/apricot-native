package com.micheleyin.apricotnative;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class PadArtTest {
    public static void main(String[] args) throws Exception {
        PadArt art;
        try (Reader reader = Files.newBufferedReader(
                Paths.get("scripts/android/assets/controller-art.txt"),
                StandardCharsets.UTF_8)) {
            art = PadArt.read(reader).ready();
        }
        equal(PadArt.KINDS.length, art.kinds.size());
        for (String kind : PadArt.KINDS) {
            check(art.kinds.containsKey(kind), "missing controller art: " + kind);
            check(!art.kinds.get(kind).planes.isEmpty(), "empty controller art: " + kind);
        }
        for (String labels : new String[] {"thor", "xbox", "nintendo", "ps", "none"}) {
            check(art.labels.containsKey(labels), "missing labels: " + labels);
        }

        PadArt.Kind kind = art.kinds.get("joycon");
        float[] matrix = new float[9];
        PadArt.matrix(kind, kind.planes.get(0), 10f, matrix);
        for (float value : matrix) check(Float.isFinite(value), "invalid geometry matrix");

        PadArt.Live live = new PadArt.Live();
        live.pulse("south");
        equal(1f, live.num(PadArt.ref("g:south"), kind));
        live.on[PadArt.part("south")] = true;
        equal(art.lit, live.paint(PadArt.ref("f:south"), kind, art));
        System.out.println("PadArtTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void equal(int expected, int actual) {
        if (expected != actual) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    private static void equal(float expected, float actual) {
        if (Math.abs(expected - actual) > 0.0001f) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
