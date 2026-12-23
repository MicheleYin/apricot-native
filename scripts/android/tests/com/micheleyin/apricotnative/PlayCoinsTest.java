package com.micheleyin.apricotnative;

public final class PlayCoinsTest {
    public static void main(String[] args) {
        check(PlayCoins.parse(null) == 42 && PlayCoins.parse("") == 42
                        && PlayCoins.parse("nope") == 42,
                "missing or unreadable coins use the unused-console count");
        check(PlayCoins.parse("120") == 120 && PlayCoins.parse(" 7 ") == 7,
                "a saved count is read as written");
        check(PlayCoins.parse("-4") == 0 && PlayCoins.parse("400") == 300,
                "coins stay between 0 and 300");
        check("42 Play Coins".equals(PlayCoins.label(42)),
                "the library label names the current count");
        check(PlayCoins.description(80).contains("80 Play Coins")
                        && PlayCoins.description(80).contains("0 to 300"),
                "the settings row shows the current count and the range");
        System.out.println("PlayCoinsTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
