package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.style.ReplacementSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Searchable global or per-game settings page driven entirely by host-supplied data.
 * Device settings follow Peanuts layout modes: tablet hub tiles, wide sidebar + detail,
 * narrow phone section page + drawer. Per-game settings can use a flat, inline list.
 */
final class SettingsPage {
    private static final class SearchHit {
        final PageModels.Section section;
        final PageModels.Item item;
        final int rank;

        SearchHit(PageModels.Section section, PageModels.Item item, int rank) {
            this.section = section;
            this.item = item;
            this.rank = rank;
        }
    }

    interface Callbacks {
        void onAction(String actionId);
        void onSettingChanged(String sectionId, String settingId, String value);
        void onSectionSelected(String sectionId);
        default void onSectionFocused(String sectionId) {}
        /** Peanuts BottomScreen.explain: D-pad focus or a tap on a settings row. */
        default void onItemFocused(String sectionId, String itemId) {}
        default void onBack() {}
        void onSearchChanged(String query);
        void onResetCategory();
    }

    static final class Model {
        final String title;
        final String subtitle;
        final String note;
        final String searchQuery;
        final String selectedSectionId;
        final List<PageModels.Section> sections;
        final boolean showResetCategory;
        final boolean resetCategoryEnabled;
        final String resetCategoryLabel;
        /**
         * Device Settings shell (Peanuts section navigation). Layout mode is chosen
         * from screen size: tablet hub, wide sidebar, phone drawer — not hub-only.
         */
        final boolean hubNavigation;
        final boolean startAtHub;
        /** Render all sections into one list card without section navigation. */
        final boolean inlineSections;
        final boolean showInlineHeader;

        Model(String title, String subtitle, String note, String searchQuery,
                String selectedSectionId, List<PageModels.Section> sections,
                boolean showResetCategory, boolean resetCategoryEnabled) {
            this(title, subtitle, note, searchQuery, selectedSectionId, sections,
                    showResetCategory, resetCategoryEnabled, false, true, false);
        }

        Model(String title, String subtitle, String note, String searchQuery,
                String selectedSectionId, List<PageModels.Section> sections,
                boolean showResetCategory, boolean resetCategoryEnabled,
                boolean hubNavigation, boolean startAtHub) {
            this(title, subtitle, note, searchQuery, selectedSectionId, sections,
                    showResetCategory, resetCategoryEnabled,
                    hubNavigation, startAtHub, false, null);
        }

        Model(String title, String subtitle, String note, String searchQuery,
                String selectedSectionId, List<PageModels.Section> sections,
                boolean showResetCategory, boolean resetCategoryEnabled,
                boolean hubNavigation, boolean startAtHub, boolean inlineSections) {
            this(title, subtitle, note, searchQuery, selectedSectionId, sections,
                    showResetCategory, resetCategoryEnabled,
                    hubNavigation, startAtHub, inlineSections, null);
        }

        Model(String title, String subtitle, String note, String searchQuery,
                String selectedSectionId, List<PageModels.Section> sections,
                boolean showResetCategory, boolean resetCategoryEnabled,
                boolean hubNavigation, boolean startAtHub, boolean inlineSections,
                String resetCategoryLabel) {
            this(title, subtitle, note, searchQuery, selectedSectionId, sections,
                    showResetCategory, resetCategoryEnabled, hubNavigation, startAtHub,
                    inlineSections, resetCategoryLabel, true);
        }

        Model(String title, String subtitle, String note, String searchQuery,
                String selectedSectionId, List<PageModels.Section> sections,
                boolean showResetCategory, boolean resetCategoryEnabled,
                boolean hubNavigation, boolean startAtHub, boolean inlineSections,
                String resetCategoryLabel, boolean showInlineHeader) {
            this.title = title == null ? "Settings" : title;
            this.subtitle = subtitle == null ? "" : subtitle;
            this.note = note == null ? "" : note;
            this.searchQuery = searchQuery == null ? "" : searchQuery;
            this.selectedSectionId = selectedSectionId;
            this.sections = sections == null ? new ArrayList<>() : new ArrayList<>(sections);
            this.showResetCategory = showResetCategory;
            this.resetCategoryEnabled = resetCategoryEnabled;
            this.resetCategoryLabel = resetCategoryLabel == null
                    ? "Reset category settings" : resetCategoryLabel;
            this.hubNavigation = hubNavigation;
            this.startAtHub = startAtHub;
            this.inlineSections = inlineSections;
            this.showInlineHeader = showInlineHeader;
        }

        static Model device(PageModels.DeviceValues values, String selectedSectionId,
                String searchQuery, String version) {
            return device(values, selectedSectionId, searchQuery, version, true);
        }

        static Model device(PageModels.DeviceValues values, String selectedSectionId,
                String searchQuery, String version, boolean startAtHub) {
            return new Model("Settings", "", "",
                    searchQuery, selectedSectionId, PageModels.deviceSettings(values, version),
                    false, false, true, startAtHub);
        }
    }

    private final Context context;
    private final Model model;
    private final Callbacks callbacks;
    private final SettingsShell.Mode shell;
    private final LinearLayout page;
    private final ScrollView scroll;
    private final LinearLayout content;
    private final TextView noResults;
    private final Map<String, LinearLayout> sectionViews = new LinkedHashMap<>();
    private final Map<String, View> itemViews = new LinkedHashMap<>();
    private final Map<String, PocketUi.Setting> settingRows = new LinkedHashMap<>();
    private final List<String> visibleSectionIds = new ArrayList<>();
    private final List<TextView> sectionButtons = new ArrayList<>();
    private final List<View> sidebarEntries = new ArrayList<>();
    private final android.widget.FrameLayout stage;
    private final ImageView searchButton;
    private View hubView;
    private View detailBody;
    private TextView sectionTitleView;
    private TextView sectionSubView;
    private Spinner selector;
    private boolean bindingSections;
    private boolean atHub;
    private String selectedSection;
    private String query;
    private AlertDialog searchDialog;
    private Dialog drawerDialog;
    private View resetCategoryButton;

    private SettingsPage(Context context, Model model, Callbacks callbacks) {
        this.context = context;
        this.model = model;
        this.callbacks = callbacks;
        this.query = model.searchQuery == null ? "" : model.searchQuery;
        android.content.res.Configuration config = context.getResources().getConfiguration();
        this.shell = SettingsShell.mode(model.hubNavigation,
                config.smallestScreenWidthDp, config.screenWidthDp);
        this.atHub = shell == SettingsShell.Mode.HUB && model.startAtHub;
        page = PocketUi.page(context);
        page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                page.getPaddingRight(), 0);
        page.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        stage = new android.widget.FrameLayout(context);
        searchButton = PocketUi.iconButton(context, "ic_search", "Search settings",
                PocketUi.Kind.TONAL, view -> openSearch());
        View scrollingHeader = null;
        if (model.showInlineHeader) {
            boolean searchInSectionHeader = !model.inlineSections
                    && (shell == SettingsShell.Mode.PAGE || shell == SettingsShell.Mode.SIDEBAR);
            if (searchInSectionHeader) {
                if (!model.subtitle.isEmpty()) {
                    TextView subtitle = PocketUi.small(context, model.subtitle);
                    subtitle.setPadding(0, PocketUi.dp(context, PocketUi.SPACE_1), 0,
                            PocketUi.dp(context, PocketUi.SPACE_2));
                    page.addView(subtitle);
                }
            } else {
                LinearLayout tools = PocketUi.row(context);
                tools.setGravity(Gravity.CENTER_VERTICAL);
                if (model.hubNavigation && shell == SettingsShell.Mode.HUB) {
                    tools.addView(PocketUi.back(context, view -> {
                        if (callbacks != null) callbacks.onBack();
                    }), settingsIconParams());
                }
                LinearLayout titles = new LinearLayout(context);
                titles.setOrientation(LinearLayout.VERTICAL);
                TextView title = PocketUi.heading(context,
                        model.inlineSections ? "Settings" : model.title);
                title.setAccessibilityHeading(true);
                titles.addView(title);
                if (!model.subtitle.isEmpty()) {
                    TextView subtitle = PocketUi.small(context, model.subtitle);
                    subtitle.setPadding(0, PocketUi.dp(context, PocketUi.SPACE_1), 0,
                            PocketUi.dp(context, PocketUi.SPACE_2));
                    titles.addView(subtitle);
                }
                tools.addView(titles, PocketUi.weight());
                tools.addView(searchButton, settingsIconParams());
                if (model.inlineSections) scrollingHeader = tools;
                else page.addView(tools);
            }
        }
        if (!model.hubNavigation && !model.inlineSections) {
            TextView prompt = PocketUi.small(context, promptFor(shell));
            page.addView(prompt, PocketUi.gapTop(context, PocketUi.SPACE_2));
        }

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        if (model.inlineSections) {
            LinearLayout group = new LinearLayout(context);
            group.setOrientation(LinearLayout.VERTICAL);
            LinearLayout card = PocketUi.listCard(context);
            for (PageModels.Section section : model.sections) {
                for (PageModels.Item item : section.items) {
                    View row = createItem(section, item);
                    itemViews.put(section.id + ":" + item.id, row);
                    card.addView(row);
                }
            }
            group.addView(card);
            for (PageModels.Section section : model.sections) {
                sectionViews.put(section.id, group);
            }
            content.addView(group);
        } else {
            for (PageModels.Section section : model.sections) {
                LinearLayout group = new LinearLayout(context);
                group.setOrientation(LinearLayout.VERTICAL);
                // Sidebar / phone page already name the section; skip the in-card heading there.
                if (shell == SettingsShell.Mode.HUB || shell == SettingsShell.Mode.NONE) {
                    group.addView(PocketUi.section(context, section.title));
                }
                LinearLayout card = PocketUi.listCard(context);
                for (PageModels.Item item : section.items) {
                    View row = createItem(section, item);
                    itemViews.put(section.id + ":" + item.id, row);
                    card.addView(row);
                }
                group.addView(card, PocketUi.gapTop(context, PocketUi.SPACE_2));
                sectionViews.put(section.id, group);
                content.addView(group, PocketUi.gapBottom(context, PocketUi.SECTION_GAP));
            }
        }
        if (model.showResetCategory) {
            resetCategoryButton = PocketUi.button(context, model.resetCategoryLabel,
                    PocketUi.Kind.DANGER, view -> callbacks.onResetCategory());
            resetCategoryButton.setEnabled(model.resetCategoryEnabled);
            LinearLayout.LayoutParams resetParams =
                    PocketUi.gapBottom(context, PocketUi.SPACE_2);
            resetParams.topMargin = PocketUi.dp(context, PocketUi.SPACE_2);
            content.addView(resetCategoryButton, resetParams);
        }
        if (!model.note.isEmpty()) {
            TextView note = PocketUi.small(context, model.note);
            note.setPadding(0, PocketUi.dp(context, PocketUi.SPACE_4),
                    0, PocketUi.dp(context, PocketUi.SPACE_2));
            content.addView(note);
        }
        if (scrollingHeader != null) {
            LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            headerParams.bottomMargin = PocketUi.dp(context, PocketUi.GAP);
            content.addView(scrollingHeader, 0, headerParams);
        }
        noResults = PocketUi.body(context, "No matching settings.");
        noResults.setVisibility(View.GONE);
        content.addView(noResults);

        scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        if (model.inlineSections
                && config.screenWidthDp >= SettingsShell.WIDE_DP) {
            scroll.setClipToPadding(false);
            scroll.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(),
                    scroll.getPaddingRight(), PocketUi.dp(context, PocketUi.SPACE_6));
        }
        scroll.addView(content);
        LinearLayout detail = new LinearLayout(context);
        detail.setOrientation(LinearLayout.VERTICAL);
        detail.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (model.inlineSections) {
            detail.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else if (shell == SettingsShell.Mode.SIDEBAR) {
            detail.addView(buildSidebarBody(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else if (shell == SettingsShell.Mode.PAGE) {
            content.addView(buildPhoneSectionHeader(), 0,
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));
            detail.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        } else if (shell == SettingsShell.Mode.HUB) {
            // Tablet hub: one section at a time, full width (Back returns to tiles).
            detail.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else if (config.screenWidthDp >= SettingsShell.WIDE_DP) {
            // Non-inline pages keep section navigation.
            LinearLayout body = PocketUi.row(context);
            LinearLayout rail = new LinearLayout(context);
            rail.setOrientation(LinearLayout.VERTICAL);
            for (PageModels.Section section : model.sections) {
                TextView button = navButton(section);
                sectionButtons.add(button);
                rail.addView(button, PocketUi.gapBottom(context, PocketUi.SPACE_2));
            }
            ScrollView railScroll = new ScrollView(context);
            railScroll.setFillViewport(true);
            railScroll.setVerticalScrollBarEnabled(true);
            railScroll.addView(rail, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams railParams = new LinearLayout.LayoutParams(
                    PocketUi.dp(context, 176), ViewGroup.LayoutParams.MATCH_PARENT);
            railParams.rightMargin = PocketUi.dp(context, PocketUi.GAP);
            body.addView(railScroll, railParams);
            body.addView(scroll, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
            detail.addView(body, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            selector = new Spinner(context);
            ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                    android.R.layout.simple_spinner_item, sectionTitles(model.sections));
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            selector.setAdapter(adapter);
            selector.setFocusable(true);
            selector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(android.widget.AdapterView<?> parent,
                        View view, int position, long id) {
                    if (!bindingSections && position >= 0 && position < visibleSectionIds.size()) {
                        selectSection(visibleSectionIds.get(position), false);
                    }
                }
                @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
            });
            LinearLayout.LayoutParams selectorParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, PocketUi.dp(context, PocketUi.CONTROL_MIN));
            selectorParams.topMargin = PocketUi.dp(context, PocketUi.GAP);
            detail.addView(selector, selectorParams);
            detail.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }
        detailBody = detail;
        int bottomSpace = PocketUi.SPACE_6;
        if (model.inlineSections
                && config.screenWidthDp >= SettingsShell.WIDE_DP) {
            bottomSpace += PocketUi.SPACE_6;
        }
        PocketUi.padBottomForSystemBars(scroll, bottomSpace);
        LinearLayout.LayoutParams stageParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        stageParams.topMargin = PocketUi.dp(context, PocketUi.GAP);
        page.addView(stage, stageParams);
        selectedSection = model.selectedSectionId;
        filter(query);
        if (shell == SettingsShell.Mode.HUB) {
            hubView = buildHub();
            if (atHub) showHub(false);
            else showSectionDetail(false);
        } else {
            stage.addView(detailBody, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (shell == SettingsShell.Mode.PAGE || shell == SettingsShell.Mode.SIDEBAR) {
                refreshSectionChrome();
            }
        }
    }

    static SettingsPage bind(Context context, Model model, Callbacks callbacks) {
        return new SettingsPage(context, model, callbacks);
    }

    static View create(Context context, Model model, Callbacks callbacks) {
        return bind(context, model, callbacks).page;
    }

    private static String promptFor(SettingsShell.Mode shell) {
        if (shell == SettingsShell.Mode.HUB) {
            return "D-pad: move · A: open section · B / Back: hub or library";
        }
        if (shell == SettingsShell.Mode.SIDEBAR) {
            return "D-pad: sections on the left · A: choose · B / Back: library";
        }
        if (shell == SettingsShell.Mode.PAGE) {
            return "Menu: sections · A: choose · B / Back: library";
        }
        return "D-pad: move · A / Enter: choose · B / Back: return";
    }

    View view() {
        return page;
    }

    /** Detail-pane ScrollView rebuilt with the page; used to keep scroll after a setting change. */
    ScrollView contentScroll() {
        return scroll;
    }

    /** Scrollable rows; used by game-area pages to place their heading in the same canvas. */
    LinearLayout scrollContent() {
        return content;
    }

    void addScrollableContent(View view, LinearLayout.LayoutParams params) {
        content.addView(view, 0, params);
    }

    boolean atHub() {
        return shell == SettingsShell.Mode.HUB && atHub;
    }

    SettingsShell.Mode shell() {
        return shell;
    }

    /** Section currently shown in the detail pane, or null. */
    String selectedSectionId() {
        return selectedSection;
    }

    PageModels.Section section(String sectionId) {
        if (sectionId == null) return null;
        for (PageModels.Section section : model.sections) {
            if (section.id.equals(sectionId)) return section;
        }
        return null;
    }

    List<PageModels.Section> sections() {
        return Collections.unmodifiableList(model.sections);
    }

    void setResetCategoryEnabled(boolean enabled) {
        if (resetCategoryButton != null) resetCategoryButton.setEnabled(enabled);
    }

    PageModels.Item item(String sectionId, String itemId) {
        PageModels.Section section = section(sectionId);
        if (section == null || itemId == null) return null;
        for (PageModels.Item item : section.items) {
            if (item.id.equals(itemId)) return item;
        }
        return null;
    }

    /** Value line shown on the second screen for a setting, else empty. */
    String valueLabel(PageModels.Item item) {
        if (item instanceof PageModels.Setting) {
            return currentChoice((PageModels.Setting) item);
        }
        return "";
    }

    String defaultLabel(PageModels.Item item) {
        return SettingsDefaults.forItem(item);
    }

    /**
     * Updates one setting row in place (no page rebuild). Used after the host
     * persists a new value so scroll position and focus stay put.
     */
    boolean applySettingValue(String sectionId, String settingId, String value,
            boolean followsDefault) {
        PageModels.Item item = item(sectionId, settingId);
        if (!(item instanceof PageModels.Setting)) return false;
        PageModels.Setting setting = (PageModels.Setting) item;
        setting.value = value == null ? "" : value;
        setting.followsDefault = followsDefault;
        PocketUi.Setting row = settingRows.get(key(sectionId, settingId));
        if (row != null) {
            String label = currentChoice(setting);
            row.value(label);
            Icons.tile(row.tile, rowIcon(sectionId, settingId, setting.value));
            row.view.setContentDescription(setting.title + ": " + label);
        }
        return true;
    }

    /** Enables/disables an action row and refreshes its value line in place. */
    boolean applyActionState(String sectionId, String actionId, boolean enabled,
            String description) {
        PageModels.Item item = item(sectionId, actionId);
        if (!(item instanceof PageModels.Action)) return false;
        PageModels.Action action = (PageModels.Action) item;
        action.enabled = enabled;
        if (description != null) action.description = description;
        PocketUi.Setting row = settingRows.get(key(sectionId, actionId));
        if (row != null) {
            row.view.setEnabled(enabled);
            row.view.setAlpha(enabled ? 1f : 0.55f);
            if (description != null) row.value(description);
        }
        return true;
    }

    private static String key(String sectionId, String itemId) {
        return sectionId + ":" + itemId;
    }

    /** Pop section → hub on tablet only (Peanuts). Sidebar / phone leave Settings. */
    boolean consumeBack() {
        if (shell != SettingsShell.Mode.HUB || atHub) return false;
        showHub(true);
        return true;
    }

    /** Peanuts wide: left sidebar (196 dp) + right section pane. */
    private View buildSidebarBody() {
        LinearLayout body = PocketUi.row(context);
        LinearLayout sideCol = new LinearLayout(context);
        sideCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout sidebarHeader = PocketUi.row(context);
        sidebarHeader.setMinimumHeight(PocketUi.dp(context, 48));
        sidebarHeader.addView(PocketUi.back(context, view -> {
            if (callbacks != null) callbacks.onBack();
        }), settingsIconParams());
        TextView title = PocketUi.heading(context, "Settings");
        title.setAccessibilityHeading(true);
        title.setPadding(PocketUi.dp(context, 12), 0, 0, 0);
        sidebarHeader.addView(title, PocketUi.weight());
        sideCol.addView(sidebarHeader);
        LinearLayout card = PocketUi.listCard(context);
        int pad = PocketUi.dp(context, 5);
        card.setPadding(pad, pad, pad, pad);
        for (PageModels.Section section : model.sections) {
            View entry = sidebarEntry(section, false);
            sidebarEntries.add(entry);
            card.addView(entry, PocketUi.gapBottom(context, 1));
        }
        sideCol.addView(card, PocketUi.gapTop(context, PocketUi.SPACE_2));
        ScrollView sideScroll = new ScrollView(context);
        sideScroll.setFillViewport(true);
        sideScroll.setVerticalScrollBarEnabled(false);
        sideScroll.addView(sideCol, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        PocketUi.padBottomForSystemBars(sideScroll, PocketUi.SPACE_4);
        LinearLayout.LayoutParams sideParams = new LinearLayout.LayoutParams(
                PocketUi.dp(context, SettingsShell.SIDEBAR_DP), ViewGroup.LayoutParams.MATCH_PARENT);
        sideParams.rightMargin = PocketUi.dp(context, 18);
        body.addView(sideScroll, sideParams);

        LinearLayout pane = new LinearLayout(context);
        pane.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = PocketUi.row(context);
        header.setMinimumHeight(PocketUi.dp(context, 48));
        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        sectionTitleView = PocketUi.heading(context, "");
        sectionTitleView.setAccessibilityHeading(true);
        sectionSubView = PocketUi.small(context, "");
        titles.addView(sectionTitleView);
        titles.addView(sectionSubView);
        header.addView(titles, PocketUi.weight());
        header.addView(searchButton, settingsIconParams());
        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headerParams.bottomMargin = PocketUi.dp(context, 14);
        content.addView(header, 0, headerParams);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, 0, 0, 0);
        pane.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        body.addView(pane, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return body;
    }

    /** Peanuts phone: menu + section title over the page. */
    private View buildPhoneSectionHeader() {
        LinearLayout header = PocketUi.row(context);
        header.setMinimumHeight(PocketUi.dp(context, 56));
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView menu = PocketUi.iconButton(context, "ic_more", "Sections of Settings",
                PocketUi.Kind.TONAL, view -> openDrawer());
        android.graphics.drawable.Drawable menuIcon =
                Icons.get(context, "menu", Icons.Ink.NORMAL);
        if (menuIcon != null) menu.setImageDrawable(menuIcon);
        header.addView(menu, settingsIconParams());
        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(PocketUi.dp(context, 14), 0, PocketUi.dp(context, 8), 0);
        sectionTitleView = PocketUi.text(context, "", 22, PocketUi.textColor(context), 800);
        sectionTitleView.setAccessibilityHeading(true);
        titles.addView(sectionTitleView);
        sectionSubView = PocketUi.small(context, "");
        sectionSubView.setPadding(0, PocketUi.dp(context, PocketUi.SPACE_1), 0,
                PocketUi.dp(context, PocketUi.SPACE_2));
        titles.addView(sectionSubView);
        header.addView(titles, PocketUi.weight());
        header.addView(searchButton, settingsIconParams());
        return header;
    }

    private LinearLayout.LayoutParams settingsIconParams() {
        int size = PocketUi.dp(context, PocketUi.CONTROL_MIN);
        return new LinearLayout.LayoutParams(size, size);
    }

    private View sidebarEntry(PageModels.Section section, boolean big) {
        LinearLayout entry = PocketUi.row(context);
        entry.setTag(section.id);
        entry.setMinimumHeight(PocketUi.dp(context, big ? 48 : 34));
        int pad = PocketUi.dp(context, big ? 14 : 10);
        entry.setPadding(pad, 0, pad, 0);
        ImageView icon = new ImageView(context);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int size = PocketUi.dp(context, big ? 22 : 20);
        entry.addView(icon, new LinearLayout.LayoutParams(size, size));
        TextView label = PocketUi.text(context, section.title, big ? 15 : 14,
                PocketUi.textColor(context), 600);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelParams = PocketUi.weight();
        labelParams.setMarginStart(PocketUi.dp(context, big ? 14 : 10));
        entry.addView(label, labelParams);
        entry.setFocusable(true);
        entry.setClickable(true);
        entry.setContentDescription(section.title);
        entry.setOnClickListener(Feel.button(view -> selectSection(section.id, true)));
        entry.setOnFocusChangeListener((view, focused) -> {
            if (focused) selectSection(section.id, false);
        });
        styleSidebarEntry(entry, false, big);
        return entry;
    }

    private void styleSidebarEntry(View entry, boolean on, boolean big) {
        if (!(entry instanceof LinearLayout)) return;
        LinearLayout row = (LinearLayout) entry;
        float radius = PocketUi.dp(context, big ? 14 : 11);
        row.setBackground(on
                ? PocketUi.round(context, PocketUi.bananaColor(context), radius, 0, 0)
                : PocketUi.ripple(context,
                        PocketUi.round(context, android.graphics.Color.TRANSPARENT, radius, 0, 0)));
        row.setSelected(on);
        String sectionId = entry.getTag() instanceof String ? (String) entry.getTag() : "";
        PageModels.Section section = sectionById(sectionId);
        String iconName = section == null ? "settings" : section.icon;
        android.graphics.drawable.Drawable drawable = Icons.get(context, iconName,
                on ? Icons.Ink.ON_BANANA : (big ? Icons.Ink.NORMAL : Icons.Ink.QUIET));
        if (row.getChildAt(0) instanceof ImageView) {
            ((ImageView) row.getChildAt(0)).setImageDrawable(drawable);
        }
        if (row.getChildAt(1) instanceof TextView) {
            TextView label = (TextView) row.getChildAt(1);
            label.setTextColor(on ? PocketUi.onBananaColor(context)
                    : (big ? PocketUi.textColor(context) : PocketUi.mutedColor(context)));
            label.setTypeface(PocketUi.face(on ? 700 : 600));
        }
    }

    private void openDrawer() {
        if (drawerDialog != null && drawerDialog.isShowing()) return;
        Activity activity = PocketUi.activityOf(context);
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = new GradientDrawable();
        background.setColor(PocketUi.tonalSurfaceColor(context));
        background.setCornerRadii(new float[] {
                0, 0, PocketUi.dp(context, 24), PocketUi.dp(context, 24),
                PocketUi.dp(context, 24), PocketUi.dp(context, 24), 0, 0
        });
        background.setStroke(PocketUi.dp(context, 1), PocketUi.outlineColor(context));
        panel.setBackground(background);
        panel.setPadding(PocketUi.dp(context, 12), PocketUi.dp(context, 18),
                PocketUi.dp(context, 12), PocketUi.dp(context, 18));
        LinearLayout header = PocketUi.row(context);
        header.setPadding(PocketUi.dp(context, 6), 0, 0, PocketUi.dp(context, 14));
        TextView title = PocketUi.heading(context, "Sections");
        header.addView(title, PocketUi.weight());
        header.addView(PocketUi.button(context, "Close", PocketUi.Kind.QUIET,
                view -> dialog.cancel()), PocketUi.wrap());
        panel.addView(header);
        ArrayList<View> entries = new ArrayList<>();
        for (PageModels.Section section : model.sections) {
            if (!visibleSectionIds.contains(section.id)) continue;
            View entry = sidebarEntry(section, true);
            boolean on = section.id.equals(selectedSection);
            styleSidebarEntry(entry, on, true);
            entry.setOnClickListener(Feel.button(view -> {
                dialog.dismiss();
                selectSection(section.id, true);
            }));
            entries.add(entry);
            panel.addView(entry, PocketUi.gapBottom(context, 4));
        }
        ScrollView drawerScroll = new ScrollView(context);
        drawerScroll.setFillViewport(true);
        drawerScroll.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        dialog.setContentView(drawerScroll);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnKeyListener((d, keyCode, event) -> {
            if (!PocketUi.isBack(keyCode)) return false;
            PocketUi.markBackConsumed(event);
            if (event.getAction() == android.view.KeyEvent.ACTION_UP) d.cancel();
            return true;
        });
        dialog.setOnDismissListener(ignored -> {
            if (drawerDialog == dialog) drawerDialog = null;
        });
        drawerDialog = dialog;
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setGravity(Gravity.START | Gravity.FILL_VERTICAL);
            int width = Math.min(300,
                    context.getResources().getConfiguration().screenWidthDp);
            window.setLayout(PocketUi.dp(context, width), ViewGroup.LayoutParams.MATCH_PARENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.65f);
            window.getDecorView().setPadding(0, 0, 0, 0);
            PadFocus.watch(window);
        }
        if (!panel.isInTouchMode()) {
            panel.post(() -> {
                for (View entry : entries) {
                    if (entry.isSelected()) {
                        entry.requestFocus();
                        break;
                    }
                }
            });
        }
    }

    private void refreshSectionChrome() {
        PageModels.Section section = sectionById(selectedSection);
        if (sectionTitleView != null) {
            sectionTitleView.setText(section == null ? "Settings" : section.title);
        }
        if (sectionSubView != null) {
            if (shell == SettingsShell.Mode.SIDEBAR) {
                String line = section == null || section.summary.isEmpty()
                        ? "Settings" : section.summary;
                sectionSubView.setText(line);
            } else if (shell == SettingsShell.Mode.PAGE) {
                sectionSubView.setText("Settings");
            }
        }
        for (View entry : sidebarEntries) {
            boolean on = entry.getTag() instanceof String
                    && entry.getTag().equals(selectedSection);
            styleSidebarEntry(entry, on, false);
            entry.setVisibility(visibleSectionIds.contains(String.valueOf(entry.getTag()))
                    ? View.VISIBLE : View.GONE);
        }
    }

    private PageModels.Section sectionById(String id) {
        if (id == null) return null;
        for (PageModels.Section section : model.sections) {
            if (section.id.equals(id)) return section;
        }
        return null;
    }

    private LinearLayout buildHub() {
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        int avail = context.getResources().getConfiguration().screenWidthDp - 40;
        int cols = Math.max(2, Math.min(4, Math.max(1, avail / 160)));
        LinearLayout row = null;
        int n = 0;
        for (PageModels.Section section : model.sections) {
            if (n % cols == 0) {
                row = PocketUi.row(context);
                row.setBaselineAligned(false);
                col.addView(row, PocketUi.gapBottom(context, PocketUi.GAP));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (n % cols > 0) lp.leftMargin = PocketUi.dp(context, PocketUi.GAP);
            row.addView(hubTile(section), lp);
            n++;
        }
        int trailing = n % cols;
        if (trailing != 0 && row != null) {
            for (int i = trailing; i < cols; i++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                lp.leftMargin = PocketUi.dp(context, PocketUi.GAP);
                row.addView(new android.widget.Space(context), lp);
            }
        }
        ScrollView hubScroll = new ScrollView(context);
        hubScroll.setFillViewport(true);
        hubScroll.addView(col);
        PocketUi.padBottomForSystemBars(hubScroll, PocketUi.SPACE_6);
        LinearLayout wrap = new LinearLayout(context);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(hubScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return wrap;
    }

    private View hubTile(PageModels.Section section) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setMinimumHeight(PocketUi.dp(context, 148));
        int pad = PocketUi.dp(context, 16);
        tile.setPadding(pad, pad, pad, pad);
        tile.setBackground(PocketUi.ripple(context,
                PocketUi.round(context, PocketUi.tonalSurfaceColor(context), PocketUi.RADIUS_CARD,
                        PocketUi.outlineColor(context), 1)));
        TextView icon = PocketUi.tile(context, section.title, 30);
        Icons.tile(icon, section.icon);
        tile.addView(icon, new LinearLayout.LayoutParams(
                PocketUi.dp(context, 30), PocketUi.dp(context, 30)));
        TextView name = PocketUi.label(context, section.title);
        name.setTextSize(17);
        tile.addView(name, PocketUi.gapTop(context, PocketUi.SPACE_3));
        String summary = section.summary.isEmpty() ? section.title : section.summary;
        TextView line = PocketUi.text(context, summary, 14,
                PocketUi.mutedColor(context), 400);
        line.setMaxLines(4);
        line.setEllipsize(android.text.TextUtils.TruncateAt.END);
        line.setLineSpacing(PocketUi.dp(context, 2), 1.2f);
        tile.addView(line, PocketUi.gapTop(context, PocketUi.SPACE_1));
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setTag("settings-hub:" + section.id);
        tile.setContentDescription(section.title + ". " + summary);
        tile.setOnClickListener(Feel.button(view -> {
            selectSection(section.id, true, true);
            showSectionDetail(true);
        }));
        tile.setOnFocusChangeListener((view, focused) -> {
            if (focused && callbacks != null) callbacks.onSectionFocused(section.id);
        });
        return tile;
    }

    private void showHub(boolean animate) {
        atHub = true;
        stage.removeAllViews();
        if (hubView.getParent() instanceof ViewGroup) {
            ((ViewGroup) hubView.getParent()).removeView(hubView);
        }
        stage.addView(hubView, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (animate) PocketUi.enter(hubView);
        if (callbacks != null) callbacks.onSectionSelected("hub");
    }

    private void showSectionDetail(boolean animate) {
        atHub = false;
        stage.removeAllViews();
        if (detailBody.getParent() instanceof ViewGroup) {
            ((ViewGroup) detailBody.getParent()).removeView(detailBody);
        }
        stage.addView(detailBody, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (animate) PocketUi.enter(detailBody);
    }

    private void openSearch() {
        if (searchDialog != null && searchDialog.isShowing()) return;
        Activity activity = PocketUi.activityOf(context);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        EditText field = PocketUi.searchField(context, "Search every setting", query);
        box.addView(field, PocketUi.fill());
        LinearLayout results = new LinearLayout(context);
        results.setOrientation(LinearLayout.VERTICAL);
        PocketUi.add(box, results, PocketUi.SPACE_1);
        AlertDialog.Builder builder = PocketUi.sheet(activity, "Search settings", box)
                .setNegativeButton("Close", null);
        if (!query.isEmpty()) {
            builder.setNeutralButton("Clear", (dialog, which) -> {
                applySearch("");
                field.setText("");
            });
        }
        AlertDialog dialog = builder.create();
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable value) {
                String next = value == null ? "" : value.toString();
                fillSearchResults(dialog, results, next);
            }
        });
        PocketUi.hideImeOnSearch(field);
        dialog.setOnDismissListener(ignored -> {
            if (searchDialog == dialog) searchDialog = null;
        });
        PocketUi.prepareSearchSheet(dialog, field);
        searchDialog = dialog;
        fillSearchResults(dialog, results, query);
        dialog.show();
    }

    private void applySearch(String next) {
        query = next == null ? "" : next;
        filter(query);
        if (callbacks != null) callbacks.onSearchChanged(query);
    }

    private void fillSearchResults(AlertDialog dialog, LinearLayout out, String needle) {
        out.removeAllViews();
        String trimmed = needle == null ? "" : needle.trim();
        if (trimmed.isEmpty()) {
            out.addView(PocketUi.small(context,
                    "A setting's name, description, or value. Matching rows appear here."),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
            return;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        List<SearchHit> hits = new ArrayList<>();
        for (PageModels.Section section : model.sections) {
            for (PageModels.Item item : section.items) {
                if (matches(item, lower)) {
                    hits.add(new SearchHit(section, item, searchRank(item, lower)));
                }
            }
        }
        hits.sort((left, right) -> Integer.compare(left.rank, right.rank));
        LinearLayout card = null;
        if (!hits.isEmpty()) {
            out.addView(PocketUi.section(context, "Settings"),
                    PocketUi.gapTop(context, PocketUi.SPACE_3));
            card = PocketUi.listCard(context);
            out.addView(card, PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
        for (SearchHit hit : hits) {
            PageModels.Section section = hit.section;
            PageModels.Item item = hit.item;
            String rowIcon = item instanceof PageModels.Setting
                    ? rowIcon(section.id, item.id, ((PageModels.Setting) item).value)
                    : emojiFor(section.id, item.id);
            PocketUi.Setting row = PocketUi.setting(context, rowIcon,
                    item.title, view -> {
                        dialog.dismiss();
                        jumpTo(section.id, item.id);
                    }).chevron(context).value(section.title);
            card.addView(row.view);
        }
        if (hits.isEmpty()) {
            out.addView(PocketUi.small(context, "Nothing matches. Try another word."),
                    PocketUi.gapTop(context, PocketUi.SPACE_2));
        }
    }

    private int searchRank(PageModels.Item item, String query) {
        String title = item.title.toLowerCase(Locale.ROOT);
        if (title.equals(query)) return 0;
        if (title.startsWith(query)) return 1;
        boolean allTermsInTitle = true;
        for (String term : query.split("\\s+")) {
            if (!title.contains(term)) {
                allTermsInTitle = false;
                break;
            }
        }
        return allTermsInTitle ? 2 : 3;
    }

    private void jumpTo(String sectionId, String itemId) {
        if (!query.trim().isEmpty()) applySearch("");
        if (visibleSectionIds.contains(sectionId)) {
            selectSection(sectionId, true, true);
            if (shell == SettingsShell.Mode.HUB && atHub) showSectionDetail(true);
        }
        scroll.post(() -> {
            View row = itemViews.get(sectionId + ":" + itemId);
            if (row == null || !row.isAttachedToWindow()) return;
            row.setVisibility(View.VISIBLE);
            android.graphics.Rect bounds = new android.graphics.Rect(
                    0, 0, Math.max(1, row.getWidth()), Math.max(1, row.getHeight()));
            scroll.offsetDescendantRectToMyCoords(row, bounds);
            scroll.smoothScrollTo(0, Math.max(0, bounds.top - PocketUi.dp(context, 48)));
            if (!row.isInTouchMode()) row.requestFocus();
        });
    }

    private View createItem(PageModels.Section section, PageModels.Item item) {
        String icon = rowIcon(section.id, item.id,
                item instanceof PageModels.Setting
                        ? ((PageModels.Setting) item).value : null);
        View rowView;
        if (item instanceof PageModels.Setting) {
            PageModels.Setting setting = (PageModels.Setting) item;
            PocketUi.Setting row = PocketUi.setting(context, icon, setting.title, view ->
                    choose(section, setting)).chevron(context)
                    .value(currentChoice(setting));
            row.view.setContentDescription(setting.title + ": " + currentChoice(setting));
            row.view.setEnabled(setting.enabled);
            row.view.setAlpha(setting.enabled ? 1f : 0.55f);
            if ("app".equals(section.id) && item.id.startsWith("smooth_")
                    && !"smooth_experience".equals(item.id)) {
                styleSmoothPart(row);
            }
            settingRows.put(key(section.id, item.id), row);
            rowView = row.view;
        } else if (item instanceof PageModels.Action) {
            PageModels.Action action = (PageModels.Action) item;
            if ("help".equals(section.id)) {
                Button button = PocketUi.button(context, action.title,
                        PocketUi.Kind.TONAL, view -> callbacks.onAction(action.id));
                button.setMinimumHeight(PocketUi.dp(context, PocketUi.CONTROL_MIN));
                button.setContentDescription(action.title
                        + (action.description.isEmpty() ? "" : ". " + action.description));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                int horizontal = PocketUi.dp(context, PocketUi.SPACE_2);
                int top = PocketUi.dp(context,
                        "save-report".equals(action.id) ? PocketUi.SPACE_2 : PocketUi.SPACE_1);
                params.setMargins(horizontal, top, horizontal,
                        PocketUi.dp(context, PocketUi.SPACE_1));
                button.setLayoutParams(params);
                button.setEnabled(action.enabled);
                button.setAlpha(action.enabled ? 1f : 0.55f);
                rowView = button;
            } else {
                PocketUi.Setting row = PocketUi.setting(context, icon, action.title, view ->
                        callbacks.onAction(action.id)).chevron(context);
                if (!action.description.isEmpty()) {
                    row.value(action.description);
                    indentSubmenuDescription(row);
                }
                row.view.setEnabled(action.enabled);
                row.view.setAlpha(action.enabled ? 1f : 0.55f);
                settingRows.put(key(section.id, item.id), row);
                rowView = row.view;
            }
        } else {
            PageModels.Info info = (PageModels.Info) item;
            // Read-only, but focusable: Help / About (and other Info rows) must
            // take D-pad / keyboard focus inside the list card. Disabling focus
            // left the section with nothing to land on after the hub or sidebar.
            PocketUi.Setting row = PocketUi.setting(context, icon, info.title, view -> { });
            String description = info.description;
            if (!info.description.isEmpty()) {
                if ("help".equals(section.id)) {
                    description = styleHelpDescription(row, info.description);
                } else {
                    row.value(info.description);
                }
                indentSubmenuDescription(row);
            }
            row.view.setClickable(false);
            row.view.setFocusable(true);
            row.view.setFocusableInTouchMode(false);
            row.view.setContentDescription(info.title
                    + (description.isEmpty() ? "" : ". " + description));
            settingRows.put(key(section.id, item.id), row);
            rowView = row.view;
        }
        watchExplain(section.id, item.id, rowView);
        return rowView;
    }

    private void indentSubmenuDescription(PocketUi.Setting row) {
        if (!model.inlineSections) return;
        row.value.setPadding(PocketUi.dp(context, PocketUi.SPACE_2), 0, 0, 0);
    }

    private String styleHelpDescription(PocketUi.Setting row, String description) {
        SpannableStringBuilder styled = new SpannableStringBuilder();
        StringBuilder plain = new StringBuilder();
        int cursor = 0;
        while (cursor < description.length()) {
            int start = description.indexOf("{pill:", cursor);
            if (start < 0) {
                String remaining = description.substring(cursor);
                styled.append(remaining);
                plain.append(remaining);
                break;
            }
            String before = description.substring(cursor, start);
            styled.append(before);
            plain.append(before);
            int end = description.indexOf('}', start + 6);
            if (end < 0) {
                String remaining = description.substring(start);
                styled.append(remaining);
                plain.append(remaining);
                break;
            }
            String label = description.substring(start + 6, end);
            int spanStart = styled.length();
            styled.append(label);
            plain.append(label);
            styled.setSpan(new HelpPillSpan(context), spanStart, styled.length(),
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            cursor = end + 1;
        }
        row.value.setText(styled);
        row.value.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14.5f);
        row.value.setTextColor(PocketUi.textColor(context));
        row.value.setLineSpacing(PocketUi.dp(context, 2), 1.2f);
        row.value.setMaxLines(6);
        return plain.toString();
    }

    private static final class HelpPillSpan extends ReplacementSpan {
        private final Context context;

        HelpPillSpan(Context context) {
            this.context = context;
        }

        private Paint pillPaint(Paint base) {
            Paint paint = new Paint(base);
            paint.setTypeface(Typeface.create(base.getTypeface(), Typeface.BOLD));
            paint.setTextSize(base.getTextSize() * 0.82f);
            paint.setAntiAlias(true);
            return paint;
        }

        @Override public int getSize(Paint paint, CharSequence text, int start, int end,
                Paint.FontMetricsInt metrics) {
            Paint label = pillPaint(paint);
            float padX = PocketUi.dp(context, 5);
            float padY = PocketUi.dp(context, 2);
            if (metrics != null) {
                Paint.FontMetrics labelMetrics = label.getFontMetrics();
                metrics.ascent = Math.min(metrics.ascent,
                        (int) Math.floor(labelMetrics.ascent - padY));
                metrics.top = Math.min(metrics.top,
                        (int) Math.floor(labelMetrics.top - padY));
                metrics.descent = Math.max(metrics.descent,
                        (int) Math.ceil(labelMetrics.descent + padY));
                metrics.bottom = Math.max(metrics.bottom,
                        (int) Math.ceil(labelMetrics.bottom + padY));
            }
            return (int) Math.ceil(label.measureText(text, start, end) + padX * 2);
        }

        @Override public void draw(Canvas canvas, CharSequence text, int start, int end,
                float x, int top, int baseline, int bottom, Paint paint) {
            Paint label = pillPaint(paint);
            Paint.FontMetrics metrics = label.getFontMetrics();
            float padX = PocketUi.dp(context, 5);
            float padY = PocketUi.dp(context, 2);
            float width = label.measureText(text, start, end);
            float pillTop = baseline + metrics.ascent - padY;
            float pillBottom = baseline + metrics.descent + padY;
            float radius = (pillBottom - pillTop) / 2f;

            Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
            background.setColor(PocketUi.tonalSurfaceColor(context));
            canvas.drawRoundRect(x, pillTop, x + width + padX * 2, pillBottom,
                    radius, radius, background);
            Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
            outline.setStyle(Paint.Style.STROKE);
            outline.setStrokeWidth(PocketUi.dp(context, 0.75f));
            outline.setColor(PocketUi.outlineColor(context));
            canvas.drawRoundRect(x, pillTop, x + width + padX * 2, pillBottom,
                    radius, radius, outline);
            label.setColor(PocketUi.accentColor(context));
            canvas.drawText(text, start, end, x + padX, baseline, label);
        }
    }

    /**
     * Peanuts SettingsPage.watch: focus or a tap updates the second-display
     * explanation for this row (BottomScreen.explain / LauncherSecondDisplay).
     */
    private void watchExplain(String sectionId, String itemId, View row) {
        row.setOnFocusChangeListener((view, focused) -> {
            if (focused) notifyItemFocused(sectionId, itemId);
        });
        row.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                notifyItemFocused(sectionId, itemId);
            }
            return false;
        });
    }

    private void notifyItemFocused(String sectionId, String itemId) {
        if (callbacks != null) callbacks.onItemFocused(sectionId, itemId);
    }

    private void choose(PageModels.Section section, PageModels.Setting setting) {
        String[] labels = new String[setting.choices.size()];
        int selected = -1;
        for (int i = 0; i < setting.choices.size(); i++) {
            PageModels.Choice choice = setting.choices.get(i);
            labels[i] = choice.label;
            if (choice.value.equals(setting.value)) selected = i;
        }
        PocketUi.dialog(context)
                .setTitle(setting.title)
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    if (which >= 0 && which < setting.choices.size()) {
                        // Host persists then calls applySettingValue so the row
                        // updates without rebuilding the page.
                        callbacks.onSettingChanged(section.id, setting.id,
                                setting.choices.get(which).value);
                    }
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private TextView navButton(PageModels.Section section) {
        TextView button = PocketUi.button(context, section.title, PocketUi.Kind.TONAL,
                view -> selectSection(section.id, true));
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        button.setPadding(PocketUi.dp(context, PocketUi.SPACE_3), 0,
                PocketUi.dp(context, PocketUi.SPACE_2), 0);
        button.setOnFocusChangeListener((view, focused) -> {
            if (focused) selectSection(section.id, false);
        });
        return button;
    }

    private void selectSection(String sectionId, boolean requestFocus) {
        selectSection(sectionId, requestFocus, true);
    }

    private void selectSection(String sectionId, boolean requestFocus, boolean notifyHost) {
        if (sectionId == null || !visibleSectionIds.contains(sectionId)) return;
        selectedSection = sectionId;
        if (!model.inlineSections) {
            for (String id : sectionViews.keySet()) {
                sectionViews.get(id).setVisibility(id.equals(sectionId) ? View.VISIBLE : View.GONE);
            }
        }
        for (int i = 0; i < sectionButtons.size(); i++) {
            PageModels.Section section = model.sections.get(i);
            boolean selected = section.id.equals(sectionId);
            TextView button = sectionButtons.get(i);
            button.setSelected(selected);
            button.setBackground(PocketUi.ripple(context,
                    PocketUi.round(context,
                            selected ? PocketUi.bananaColor(context)
                                    : PocketUi.tonalSurfaceColor(context),
                            PocketUi.RADIUS_CONTROL, 0, 0)));
            button.setTextColor(selected
                    ? PocketUi.onBananaColor(context) : PocketUi.textColor(context));
        }
        int selectedIndex = visibleSectionIds.indexOf(sectionId);
        if (selector != null && selectedIndex >= 0) {
            bindingSections = true;
            selector.setSelection(selectedIndex);
            bindingSections = false;
        }
        if (shell == SettingsShell.Mode.SIDEBAR || shell == SettingsShell.Mode.PAGE) {
            refreshSectionChrome();
        }
        scroll.post(() -> {
            LinearLayout group = sectionViews.get(sectionId);
            if (group != null) {
                int top = shell == SettingsShell.Mode.SIDEBAR
                        || shell == SettingsShell.Mode.PAGE || model.inlineSections
                        ? 0 : Math.max(0, group.getTop());
                scroll.smoothScrollTo(0, top);
            }
            if (requestFocus && group != null) {
                int cardIndex = group.getChildCount() > 1 ? 1 : 0;
                View target = group.getChildCount() > cardIndex
                        && group.getChildAt(cardIndex) instanceof ViewGroup
                        && ((ViewGroup) group.getChildAt(cardIndex)).getChildCount() > 0
                        ? ((ViewGroup) group.getChildAt(cardIndex)).getChildAt(0)
                        : group;
                target.requestFocus();
            }
        });
        if (notifyHost && callbacks != null) callbacks.onSectionSelected(sectionId);
    }

    private void filter(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        visibleSectionIds.clear();
        boolean hasResults = false;
        for (PageModels.Section section : model.sections) {
            LinearLayout group = sectionViews.get(section.id);
            boolean sectionHasMatch = false;
            LinearLayout card = null;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (group.getChildAt(i) instanceof LinearLayout) {
                    card = (LinearLayout) group.getChildAt(i);
                    break;
                }
            }
            for (PageModels.Item item : section.items) {
                boolean matches = matches(item, needle);
                View view = itemViews.get(section.id + ":" + item.id);
                view.setVisibility(matches ? View.VISIBLE : View.GONE);
                sectionHasMatch |= matches;
            }
            if (card != null && !model.inlineSections) {
                card.setVisibility(sectionHasMatch ? View.VISIBLE : View.GONE);
            }
            if (!model.inlineSections) {
                group.setVisibility(sectionHasMatch ? View.VISIBLE : View.GONE);
            }
            if (sectionHasMatch) visibleSectionIds.add(section.id);
            hasResults |= sectionHasMatch;
        }
        if (model.inlineSections) {
            for (LinearLayout group : sectionViews.values()) {
                group.setVisibility(hasResults ? View.VISIBLE : View.GONE);
                break;
            }
        }
        noResults.setVisibility(hasResults ? View.GONE : View.VISIBLE);
        for (int i = 0; i < sectionButtons.size(); i++) {
            sectionButtons.get(i).setVisibility(visibleSectionIds.contains(model.sections.get(i).id)
                    ? View.VISIBLE : View.GONE);
        }
        if (selector != null) {
            ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                    android.R.layout.simple_spinner_item, sectionTitlesForIds(visibleSectionIds));
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            bindingSections = true;
            selector.setAdapter(adapter);
            selector.setVisibility(visibleSectionIds.isEmpty() ? View.GONE : View.VISIBLE);
            bindingSections = false;
        }
        if (!visibleSectionIds.contains(selectedSection)) {
            selectedSection = visibleSectionIds.isEmpty() ? null : visibleSectionIds.get(0);
        }
        if (selectedSection != null) selectSection(selectedSection, false, false);
        else if (shell == SettingsShell.Mode.SIDEBAR || shell == SettingsShell.Mode.PAGE) {
            refreshSectionChrome();
        }
    }

    private boolean matches(PageModels.Item item, String query) {
        if (query.isEmpty()) return true;
        String searchable = (item.id + " " + item.title + " " + item.description + " "
                + item.searchTerms).toLowerCase(Locale.ROOT);
        for (String term : query.split("\\s+")) {
            if (!searchable.contains(term)) return false;
        }
        return true;
    }

    private String currentChoice(PageModels.Setting setting) {
        String label = setting.value.isEmpty() ? "Not set" : setting.value;
        for (PageModels.Choice choice : setting.choices) {
            if (choice.value.equals(setting.value)) {
                label = choice.label;
                break;
            }
        }
        return (setting.followsDefault ? "Default · " : "") + label;
    }

    private List<String> sectionTitles(List<PageModels.Section> sections) {
        List<String> titles = new ArrayList<>();
        for (PageModels.Section section : sections) titles.add(section.title);
        return titles;
    }

    private List<String> sectionTitlesForIds(List<String> ids) {
        List<String> titles = new ArrayList<>();
        for (String id : ids) {
            for (PageModels.Section section : model.sections) {
                if (section.id.equals(id)) {
                    titles.add(section.title);
                    break;
                }
            }
        }
        return titles;
    }

    /** Peanuts {@code pi_*} name for a settings row; emoji only as last-resort fallback. */
    private void styleSmoothPart(PocketUi.Setting row) {
        row.tile.setVisibility(View.GONE);
        row.view.setPadding(PocketUi.dp(context, PocketUi.SPACE_8),
                PocketUi.dp(context, PocketUi.SPACE_1), PocketUi.dp(context, PocketUi.SPACE_2),
                PocketUi.dp(context, PocketUi.SPACE_1));
        row.view.setBackground(PocketUi.ripple(context, PocketUi.round(context,
                PocketUi.col(context, ThemeIds.Role.TINT), PocketUi.RADIUS_CONTROL,
                PocketUi.outlineColor(context), 1)));
    }

    private static String rowIcon(String sectionId, String itemId, String value) {
        String byValue = PageModels.valueIcon(sectionId, itemId, value);
        return byValue == null ? emojiFor(sectionId, itemId) : byValue;
    }

    private static String emojiFor(String sectionId, String itemId) {
        String key = (sectionId + "/" + itemId).toLowerCase(Locale.ROOT);
        if (key.contains("haptic")) return "controller";
        if (key.contains("theme") || key.contains("look")) return "contrast";
        if (key.contains("motion")) return "play";
        if (key.contains("storage") || key.contains("folder") || key.contains("files")
                || key.contains("packs") || key.contains("originals")) return "folder";
        if (key.contains("build") || key.contains("shader") || key.contains("precache")) {
            return "build";
        }
        if (key.contains("bottom-screen") || key.contains("companion")) return "companion";
        if (key.contains("display") || key.contains("screen") || key.contains("layout")
                || key.contains("orientation") || key.contains("aspect")
                || key.contains("resolution") || key.contains("smooth")) {
            return "display";
        }
        if (key.contains("control") || key.contains("input") || key.contains("touch")
                || key.contains("stick") || key.contains("dpad") || key.contains("buttons")
                || key.contains("tilt") || key.contains("cursor")) {
            return "controller";
        }
        if (key.contains("save")) return "saves";
        if (key.contains("performance") || key.contains("frame") || key.contains("speed")
                || key.contains("power") || key.contains("fps") || key.contains("interpolat")
                || key.contains("clock") || key.contains("building") || key.contains("saving")) {
            return "gauge";
        }
        if (key.contains("update") || key.contains("download")) return "download";
        if (key.contains("help") || key.contains("about") || key.contains("log")
                || key.contains("diagnos")) {
            return "info";
        }
        if (key.contains("key") || key.contains("aes")) return "key";
        if (key.contains("system") || key.contains("3ds") || key.contains("console")
                || key.contains("name")) {
            return "console";
        }
        if (key.contains("library") || key.contains("game") || key.contains("rescan")) {
            return "library";
        }
        if (key.contains("advanced") || key.contains("settings")) return "settings";
        if ("library".equals(sectionId)) return "library";
        if ("storage".equals(sectionId)) return "storage";
        if ("display".equals(sectionId)) return "display";
        if ("performance".equals(sectionId)) return "gauge";
        if ("advanced".equals(sectionId)) return "settings";
        if ("controls".equals(sectionId)) return "controller";
        if ("app".equals(sectionId)) return "settings";
        if ("system".equals(sectionId)) return "console";
        if ("diagnostics".equals(sectionId)) return "info";
        return "settings";
    }
}
