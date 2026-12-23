package com.micheleyin.apricotnative;

import java.io.File;

public final class GameStartPolicyTest {
    public static void main(String[] args) {
        check(!GameStartPolicy.requiresSaveDirectory(new File("packs/download-play")),
                "the Download Play launcher has no parent game's save directory");
        check(GameStartPolicy.requiresSaveDirectory(new File("packs/0004000000030800")),
                "a regular game still resolves its own save directory");
        check(!GameStartPolicy.requiresSaveDirectory(null),
                "a missing launch folder does not trigger save lookup");
        System.out.println("GameStartPolicyTest passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
