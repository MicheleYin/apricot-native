package com.micheleyin.apricotnative;

/**
 * GENERATED FILE — do not edit.
 * Source: shared/ui/kit.json
 * Regenerate: python3 tools/regen_ui_kit.py
 *
 * Token + label catalog shared with Apple {@code UiKit.swift}.
 * PocketUi layout helpers stay platform-native; constants come from here.
 */
final class UiKit {
    private UiKit() {}

    static final int VERSION = 1;

    // --- spacing (dp) ---
    static final int SPACE_1 = 4;
    static final int SPACE_2 = 8;
    static final int SPACE_3 = 12;
    static final int SPACE_4 = 16;
    static final int SPACE_5 = 20;
    static final int SPACE_6 = 24;
    static final int SPACE_8 = 32;
    static final int GAP = 12;
    static final int SECTION_GAP = 24;
    static final int CONTROL_MIN = 48;
    static final int TOOLBAR_MIN = 56;
    static final int CARD_PAD = 18;
    static final int LIST_CARD_PAD = 6;
    static final int PAGE_SIDE_NARROW = 16;
    static final int PAGE_SIDE = 20;

    // --- type (sp) ---
    static final float TEXT_TITLE = 24.0f;
    static final float TEXT_HEADING = 18.0f;
    static final float TEXT_BODY = 15.0f;
    static final float TEXT_SMALL = 13.0f;
    static final float TEXT_CAPTION = 11.0f;
    static final float TEXT_BUTTON = 15.0f;
    static final float TEXT_SECTION = 12.0f;

    // --- radius (dp) ---
    static final int RADIUS_CARD = 20;
    static final int RADIUS_LIST = 20;
    static final int RADIUS_CONTROL = 14;
    static final int RADIUS_ACTION = 16;
    static final int RADIUS_TILE = 16;
    static final int RADIUS_CHIP = 999;

    // --- classic Orchard Mist ARGB ---
    static final int LIGHT_BG = 0xFFEEF2F0;
    static final int LIGHT_CARD = 0xFFF7F9F8;
    static final int LIGHT_STROKE = 0xFFD5DDD8;
    static final int LIGHT_TINT = 0xFFFFE0D0;
    static final int LIGHT_PRIMARY = 0xFFFF6B35;
    static final int LIGHT_PRIMARY_DEEP = 0xFFE04E1C;
    static final int LIGHT_ON_PRIMARY = 0xFF1A100C;
    static final int LIGHT_TEXT = 0xFF14110F;
    static final int LIGHT_MUTED = 0xFF5C6B63;
    static final int LIGHT_ACCENT = 0xFFE04E1C;
    static final int LIGHT_LEAF = 0xFF2F6B4F;
    static final int LIGHT_ON_LEAF = 0xFFEEF2F0;
    static final int LIGHT_DANGER = 0xFFB83A12;
    static final int LIGHT_DANGER_TINT = 0xFFFDE3D8;
    static final int LIGHT_WARN_TINT = 0xFFFFE8D6;
    static final int DARK_BG = 0xFF121614;
    static final int DARK_CARD = 0xFF1C221F;
    static final int DARK_STROKE = 0xFF2A332E;
    static final int DARK_TINT = 0xFF3A2A22;
    static final int DARK_PRIMARY = 0xFFFF6B35;
    static final int DARK_PRIMARY_DEEP = 0xFFE04E1C;
    static final int DARK_ON_PRIMARY = 0xFF1A100C;
    static final int DARK_TEXT = 0xFFF5F1EA;
    static final int DARK_MUTED = 0xFFA89A8C;
    static final int DARK_ACCENT = 0xFFFF6B35;
    static final int DARK_LEAF = 0xFF7FC79A;
    static final int DARK_ON_LEAF = 0xFF10241A;
    static final int DARK_DANGER = 0xFFFF9670;
    static final int DARK_DANGER_TINT = 0xFF3D2016;
    static final int DARK_WARN_TINT = 0xFF3F2A18;

    // --- chrome labels ---
    static final String CHROME_APP_NAME = "Apricot Native";
    static final String CHROME_SETTINGS_TITLE = "Settings";
    static final String CHROME_BUILDS_TITLE = "Builds";
    static final String CHROME_LIBRARY_SEARCH_HINT = "Search library";
    static final String CHROME_SETTINGS_SEARCH_HINT = "Search settings";
    static final String CHROME_PLAY = "Play";
    static final String CHROME_BUILD = "Build";
    static final String CHROME_BUILDING = "Building…";
    static final String CHROME_SAVES = "Saves";
    static final String CHROME_FILES = "Files";
    static final String CHROME_OPEN_BUILDS = "Open Builds";
    static final String CHROME_AREAS = "Areas";
    static final String CHROME_RUNNING = "Running";
    static final String CHROME_UP_NEXT = "Up next";
    static final String CHROME_CHOOSE_PACKS_FOLDER = "Choose packs folder";
    static final String CHROME_SETUP_LIBRARY_TITLE = "Set up your library";
    static final String CHROME_SETUP_LIBRARY_BODY = "Choose a packs folder for settled titles, or an originals folder for dumps to Build.";
    static final String CHROME_NO_MATCHES_TITLE = "No matches";
    static final String CHROME_NO_MATCHES_BODY = "Try another search or filter.";

    static final String[] LIBRARY_FILTER_IDS = {
"all", "ready", "buildNeeded"};
    static final String[] LIBRARY_FILTER_LABELS = {
"All", "Ready", "Build needed"};

    static final String[] HOME_VIEW_IDS = {
"grid", "row", "compact", "carousel", "covers"};
    static final String[] HOME_VIEW_LABELS = {
"Grid", "Row", "Compact", "Carousel", "Covers"};

    static final String[] BUILDS_TAB_IDS = {
"now", "history"};
    static final String[] BUILDS_TAB_LABELS = {
"Now", "History"};

    static final String[] SETTINGS_SECTION_IDS = {
"library", "display", "performance", "advanced", "controls", "amiibo", "system", "app", "help", "about"};
    static final String[] SETTINGS_SECTION_TITLES = {
"Library & storage", "Screen & display", "Performance", "Advanced", "Controls", "NFC & Amiibo", "3DS system", "App", "Help", "About"};

    static final String[] GAME_AREA_IDS = {
"graphics", "profile-options", "controls", "amiibo", "saves", "build", "files", "help", "advanced"};
    static final String[] GAME_AREA_TITLES = {
"Graphics", "Game options", "Controls", "NFC & Amiibo", "Saves", "Build", "Files", "Help", "Advanced"};

    static final int SETTINGS_WIDE_DP = 600;
    static final int SETTINGS_SIDEBAR_DP = 196;
}
