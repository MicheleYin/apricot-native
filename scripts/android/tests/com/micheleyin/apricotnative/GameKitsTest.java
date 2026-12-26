package com.micheleyin.apricotnative;

/** JDK checks for kit status text and digest matching. */
public final class GameKitsTest {
    public static void main(String[] args) {
        check(GameKits.sha256(new byte[] {'a', 'b', 'c'}).equals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),
                "kit downloads check the SHA-256 of the file");
        check(GameKits.lines("").isEmpty(), "an empty kit list stays empty");
        check(GameKits.lines("000400000011C400\t2\tsigned\tOmega Ruby").size() == 1,
                "one installed kit is one line");
        check(BuildInfo.KITS_FEED.startsWith("https://raw.githubusercontent.com/MicheleYin/apricot-native/kits/"),
                "the kit feed is the kits branch of this repository");
        System.out.println("GameKitsTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
