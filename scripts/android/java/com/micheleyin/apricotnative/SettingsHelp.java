package com.micheleyin.apricotnative;

/** @deprecated Use {@link Copy}; kept as a thin alias during the catalog migration. */
@Deprecated
final class SettingsHelp {
    private SettingsHelp() {}

    static String get(String id) {
        return Copy.get(id);
    }

    static String advanced(String key) {
        return Copy.advanced(key);
    }

    static String getOr(String key, String fallback) {
        return Copy.getOr(key, fallback);
    }
}
