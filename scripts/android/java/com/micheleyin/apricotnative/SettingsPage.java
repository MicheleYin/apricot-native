package com.micheleyin.apricotnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.hardware.input.InputManager;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.TypefaceSpan;
import android.view.InputDevice;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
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
 * narrow phone overview cards then a section page. Per-game settings can use a flat,
 * inline list.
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

    private static final class SectionBlock {
        final LinearLayout container;
        final List<PageModels.Item> items = new ArrayList<>();

        SectionBlock(LinearLayout container) {
            this.container = container;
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
         * from screen size: tablet hub, wide sidebar, phone overview — not hub-only.
         */
        final boolean hubNavigation;
        final boolean startAtHub;
        /** Render all sections into one list card without section navigation. */
        final boolean inlineSections;
        final boolean showInlineHeader;
        /** Library game count for the phone overview; -1 when the host did not pass one. */
        final int libraryGames;
        /** App version shown on the phone About card. */
        final String appVersion;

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
            this(title, subtitle, note, searchQuery, selectedSectionId, sections,
                    showResetCategory, resetCategoryEnabled, hubNavigation, startAtHub,
                    inlineSections, resetCategoryLabel, showInlineHeader, -1, "");
        }

        Model(String title, String subtitle, String note, String searchQuery,
                String selectedSectionId, List<PageModels.Section> sections,
                boolean showResetCategory, boolean resetCategoryEnabled,
                boolean hubNavigation, boolean startAtHub, boolean inlineSections,
                String resetCategoryLabel, boolean showInlineHeader, int libraryGames,
                String appVersion) {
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
            this.libraryGames = libraryGames;
            this.appVersion = appVersion == null ? "" : appVersion;
        }

        static Model device(PageModels.DeviceValues values, String selectedSectionId,
                String searchQuery, String version) {
            return device(values, selectedSectionId, searchQuery, version, true);
        }

        static Model device(PageModels.DeviceValues values, String selectedSectionId,
                String searchQuery, String version, boolean startAtHub) {
            return device(values, selectedSectionId, searchQuery, version, startAtHub, -1);
        }

        static Model device(PageModels.DeviceValues values, String selectedSectionId,
                String searchQuery, String version, boolean startAtHub, int libraryGames) {
            return new Model("Settings", "", "",
                    searchQuery, selectedSectionId, PageModels.deviceSettings(values, version),
                    false, false, true, startAtHub, false, null, true, libraryGames,
                    version == null ? "" : version);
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
    private final Map<String, List<SectionBlock>> sectionBlocks = new LinkedHashMap<>();
    private final Map<String, View> itemViews = new LinkedHashMap<>();
    private final Map<String, PocketUi.Setting> settingRows = new LinkedHashMap<>();
    private final Map<String, CompoundButton.OnCheckedChangeListener> toggleListeners =
            new LinkedHashMap<>();
    private final List<String> visibleSectionIds = new ArrayList<>();
    private final List<TextView> sectionButtons = new ArrayList<>();
    private final List<View> sidebarEntries = new ArrayList<>();
    private final android.widget.FrameLayout stage;
    private final ImageView searchButton;
    private View hubView;
    private View detailBody;
    private TextView sectionTitleView;
    private TextView sectionSubView;
    private TextView sectionLineView;
    private Spinner selector;
    private boolean bindingSections;
    private boolean atHub;
    private String selectedSection;
    private String query;
    private String aboutTab = PageModels.ABOUT_OVERVIEW;
    private LinearLayout aboutTabRow;
    private Button aboutOverviewTab;
    private Button aboutCreditsTab;
    private Button aboutLicensesTab;
    private AlertDialog searchDialog;
    private View resetCategoryButton;
    private final List<Runnable> glances = new ArrayList<>();
    private final List<View> overviewEntries = new ArrayList<>();
    private boolean scrollToSelectedSection = true;

    private SettingsPage(Context context, Model model, Callbacks callbacks) {
        this(context, model, callbacks, true);
    }

    private SettingsPage(Context context, Model model, Callbacks callbacks,
            boolean scrollToSelectedSection) {
        this.context = context;
        this.model = model;
        this.callbacks = callbacks;
        this.scrollToSelectedSection = scrollToSelectedSection;
        this.query = model.searchQuery == null ? "" : model.searchQuery;
        android.content.res.Configuration config = context.getResources().getConfiguration();
        this.shell = SettingsShell.mode(model.hubNavigation,
                config.smallestScreenWidthDp, config.screenWidthDp);
        this.atHub = sectionsFirst() && model.startAtHub;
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
                TextView title = shell == SettingsShell.Mode.HUB
                        ? PocketUi.title(context, model.title)
                        : PocketUi.heading(context,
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
            for (PageModels.Section section : model.sections) {
                LinearLayout group = new LinearLayout(context);
                group.setOrientation(LinearLayout.VERTICAL);
                boolean headingShown = model.sections.size() > 1 && section.showTitle;
                if (headingShown) {
                    group.addView(PocketUi.section(context, section.title));
                }
                // Untitled groups start at the same offset as the other game pages.
                addSectionItems(group, section, headingShown, !headingShown);
                sectionViews.put(section.id, group);
                if (model.sections.size() > 1) {
                    content.addView(group, PocketUi.gapBottom(context, PocketUi.SECTION_GAP));
                } else {
                    content.addView(group);
                }
            }
        } else {
            for (PageModels.Section section : model.sections) {
                LinearLayout group = new LinearLayout(context);
                group.setOrientation(LinearLayout.VERTICAL);
                // Sidebar / phone page already name the section; skip the in-card heading there.
                if (shell == SettingsShell.Mode.HUB || shell == SettingsShell.Mode.NONE) {
                    group.addView(PocketUi.section(context, section.title));
                }
                addSectionItems(group, section, true, false);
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
                    scroll.getPaddingRight(), PocketUi.dp(context, PocketUi.PAGE_BOTTOM));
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
            sectionLineView = PocketUi.text(context, "", 13,
                    PocketUi.mutedColor(context), 400);
            sectionLineView.setPadding(PocketUi.dp(context, 2), PocketUi.dp(context, 1), 0, 0);
            content.addView(sectionLineView, 1,
                    PocketUi.gapBottom(context, PocketUi.SPACE_1));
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
        int bottomSpace = PocketUi.PAGE_BOTTOM;
        if (model.inlineSections
                && config.screenWidthDp >= SettingsShell.WIDE_DP) {
            bottomSpace += PocketUi.SPACE_6;
        }
        PocketUi.padBottomForSystemBars(scroll, bottomSpace);
        LinearLayout.LayoutParams stageParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        // Game-area pages already place their own header. Device Settings keeps the gap under its chrome.
        stageParams.topMargin = model.inlineSections ? 0 : PocketUi.dp(context, PocketUi.GAP);
        page.addView(stage, stageParams);
        selectedSection = model.selectedSectionId;
        filter(query);
        scrollToSelectedSection = true;
        if (sectionsFirst()) {
            hubView = shell == SettingsShell.Mode.PAGE ? buildPhoneOverview() : buildHub();
            if (atHub) showHub(false);
            else showSectionDetail(false);
        } else {
            stage.addView(detailBody, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (shell == SettingsShell.Mode.SIDEBAR) {
                refreshSectionChrome();
            }
        }
    }

    private boolean sectionsFirst() {
        return shell == SettingsShell.Mode.HUB || shell == SettingsShell.Mode.PAGE;
    }

    private void addSectionItems(LinearLayout group, PageModels.Section section,
            boolean addTopGap, boolean tightLead) {
        List<SectionBlock> blocks = new ArrayList<>();
        LinearLayout card = null;
        SectionBlock current = null;
        if ("about".equals(section.id)) {
            group.addView(aboutHeader(), leadCardParams(group, addTopGap, tightLead));
        }
        for (PageModels.Item item : section.items) {
            if (item instanceof PageModels.Subsection) {
                if (current != null && current.container == card && !current.items.isEmpty()) {
                    group.addView(card, leadCardParams(group, addTopGap, tightLead));
                }
                LinearLayout subsection = new LinearLayout(context);
                subsection.setOrientation(LinearLayout.VERTICAL);
                TextView heading = PocketUi.section(context, item.title);
                card = PocketUi.listCard(context);
                subsection.addView(heading);
                subsection.addView(card, PocketUi.gapTop(context, PocketUi.SPACE_2));
                group.addView(subsection, tightLead && group.getChildCount() == 0
                        ? wrapContent()
                        : PocketUi.gapTop(context, PocketUi.SECTION_GAP));
                current = new SectionBlock(subsection);
                current.items.add(item);
                blocks.add(current);
                itemViews.put(key(section.id, item.id), heading);
                continue;
            }
            if (current == null) {
                card = PocketUi.listCard(context);
                current = new SectionBlock(card);
                blocks.add(current);
            }
            View row = createItem(section, item);
            itemViews.put(key(section.id, item.id), row);
            card.addView(row);
            current.items.add(item);
        }
        if (current != null && current.container == card && !current.items.isEmpty()) {
            group.addView(card, leadCardParams(group, addTopGap, tightLead));
        }
        sectionBlocks.put(section.id, blocks);
    }

    private LinearLayout.LayoutParams leadCardParams(LinearLayout group, boolean addTopGap,
            boolean tightLead) {
        if (addTopGap && !(tightLead && group.getChildCount() == 0)) {
            return PocketUi.gapTop(context, PocketUi.SPACE_2);
        }
        return wrapContent();
    }

    private static LinearLayout.LayoutParams wrapContent() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static SettingsPage bind(Context context, Model model, Callbacks callbacks) {
        return bind(context, model, callbacks, true);
    }

    static SettingsPage bind(Context context, Model model, Callbacks callbacks,
            boolean scrollToSelectedSection) {
        return new SettingsPage(context, model, callbacks, scrollToSelectedSection);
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
            return "D-pad: move · A: open section · B / Back: overview or library";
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

    /** Search control for a game-area header. The area page owns the title. */
    ImageView searchButton() {
        return searchButton;
    }

    void addScrollableContent(View view, LinearLayout.LayoutParams params) {
        content.addView(view, 0, params);
    }

    boolean atHub() {
        return sectionsFirst() && atHub;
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
            if (row.toggle != null) {
                row.toggle.setOnCheckedChangeListener(null);
                row.toggle.setChecked("true".equals(setting.value));
                row.toggle.setOnCheckedChangeListener(
                        toggleListeners.get(key(sectionId, settingId)));
            }
            Icons.tile(row.tile, rowIcon(sectionId, settingId, setting.value));
            row.view.setContentDescription(setting.title + ": " + label);
        }
        return true;
    }

    /** Enables/disables a setting row in place so a related choice can unlock it. */
    boolean applySettingEnabled(String sectionId, String settingId, boolean enabled) {
        PageModels.Item item = item(sectionId, settingId);
        if (!(item instanceof PageModels.Setting)) return false;
        PageModels.Setting setting = (PageModels.Setting) item;
        setting.enabled = enabled;
        PocketUi.Setting row = settingRows.get(key(sectionId, settingId));
        if (row != null) {
            row.view.setEnabled(enabled);
            row.view.setAlpha(enabled ? 1f : 0.55f);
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

    /** Pop section → overview on tablet and upright phone (Peanuts). Sidebar leaves Settings. */
    boolean consumeBack() {
        if (!sectionsFirst() || atHub) return false;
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
        PocketUi.padBottomForSystemBars(sideScroll, PocketUi.PAGE_BOTTOM);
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

    /** Peanuts phone: Back to the overview, section title over "Settings". */
    private View buildPhoneSectionHeader() {
        LinearLayout header = PocketUi.row(context);
        header.setMinimumHeight(PocketUi.dp(context, 56));
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(PocketUi.back(context, view -> {
            if (callbacks != null) callbacks.onBack();
        }), settingsIconParams());
        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(PocketUi.dp(context, 14), 0, PocketUi.dp(context, 8), 0);
        sectionTitleView = PocketUi.text(context, "", 22, PocketUi.textColor(context), 800);
        sectionTitleView.setAccessibilityHeading(true);
        titles.addView(sectionTitleView);
        sectionSubView = PocketUi.text(context, "", 12, PocketUi.mutedColor(context), 400);
        sectionSubView.setPadding(PocketUi.dp(context, 2), PocketUi.dp(context, 1), 0, 0);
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
        if (sectionLineView != null) {
            String line = section == null ? "" : section.summary;
            sectionLineView.setText(line);
            sectionLineView.setVisibility(line.isEmpty() ? View.GONE : View.VISIBLE);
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

    /**
     * Upright phone overview: About as the app card, everyday sections two by two
     * with what each is set to, Advanced as the last full-width row.
     */
    private View buildPhoneOverview() {
        glances.clear();
        overviewEntries.clear();
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = PocketUi.row(context);
        header.setMinimumHeight(PocketUi.dp(context, 56));
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(PocketUi.back(context, view -> {
            if (callbacks != null) callbacks.onBack();
        }), settingsIconParams());
        TextView title = PocketUi.title(context, "Settings");
        title.setAccessibilityHeading(true);
        title.setPadding(PocketUi.dp(context, 14), 0, PocketUi.dp(context, 8), 0);
        header.addView(title, PocketUi.weight());
        header.addView(PocketUi.iconButton(context, "ic_search", "Search settings",
                PocketUi.Kind.TONAL, view -> openSearch()), settingsIconParams());
        col.addView(header);
        PageModels.Section about = sectionById("about");
        if (about != null) {
            col.addView(overviewAppCard(about), PocketUi.gapTop(context, 14));
        }
        List<PageModels.Section> grid = new ArrayList<>();
        PageModels.Section last = null;
        for (PageModels.Section section : model.sections) {
            if ("about".equals(section.id)) continue;
            if ("advanced".equals(section.id)) {
                last = section;
                continue;
            }
            grid.add(section);
        }
        for (int i = 0; i < grid.size(); i += 2) {
            LinearLayout row = PocketUi.row(context);
            row.setBaselineAligned(false);
            col.addView(row, PocketUi.gapTop(context, 10));
            for (int k = i; k < i + 2; k++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                if (k > i) lp.setMarginStart(PocketUi.dp(context, 10));
                row.addView(k < grid.size() ? overviewCard(grid.get(k))
                        : new android.widget.Space(context), lp);
            }
        }
        if (last != null) {
            final PageModels.Section advanced = last;
            LinearLayout list = PocketUi.listCard(context);
            col.addView(list, PocketUi.gapTop(context, 14));
            PocketUi.Setting row = PocketUi.setting(context, advanced.icon, advanced.title,
                    view -> openSection(advanced.id)).chevron(context)
                    .value(SettingsGlance.brief(advanced.id));
            row.view.setTag("settings-hub:" + advanced.id);
            overviewEntries.add(row.view);
            list.addView(row.view);
        }
        ScrollView hubScroll = new ScrollView(context);
        hubScroll.setFillViewport(true);
        hubScroll.addView(col);
        PocketUi.padBottomForSystemBars(hubScroll, PocketUi.PAGE_BOTTOM);
        LinearLayout wrap = new LinearLayout(context);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(hubScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return wrap;
    }

    private View overviewAppCard(PageModels.Section section) {
        LinearLayout card = PocketUi.row(context);
        card.setTag("settings-hub:" + section.id);
        card.setPadding(PocketUi.dp(context, 16), PocketUi.dp(context, 16),
                PocketUi.dp(context, 14), PocketUi.dp(context, 16));
        card.setBackground(PocketUi.ripple(context,
                PocketUi.round(context, PocketUi.col(context, ThemeIds.Role.TINT),
                        PocketUi.dp(context, 22), PocketUi.outlineColor(context), 1)));
        card.addView(overviewBadge(), new LinearLayout.LayoutParams(
                PocketUi.dp(context, 56), PocketUi.dp(context, 56)));
        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(PocketUi.dp(context, 14), 0, PocketUi.dp(context, 8), 0);
        titles.addView(PocketUi.text(context, "Apricot Native", 20,
                PocketUi.textColor(context), 800));
        TextView line = PocketUi.text(context, "", 13, PocketUi.mutedColor(context), 400);
        titles.addView(line, PocketUi.gapTop(context, 2));
        card.addView(titles, PocketUi.weight());
        card.addView(overviewChevron());
        Runnable glance = () -> {
            String text = SettingsGlance.aboutLine(model.appVersion);
            line.setText(text);
            card.setContentDescription(section.title + ", Apricot Native. " + text);
        };
        glance.run();
        glances.add(glance);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(Feel.button(view -> openSection(section.id)));
        card.setOnFocusChangeListener((view, focused) -> {
            if (focused && callbacks != null) callbacks.onSectionFocused(section.id);
        });
        overviewEntries.add(card);
        return card;
    }

    private View overviewBadge() {
        int id = context.getResources().getIdentifier("ic_launcher", "mipmap",
                context.getPackageName());
        if (id != 0) {
            ImageView badge = new ImageView(context);
            badge.setImageResource(id);
            badge.setScaleType(ImageView.ScaleType.FIT_CENTER);
            badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            return badge;
        }
        TextView tile = PocketUi.tile(context, "Apricot", 56);
        Icons.tile(tile, "apricot");
        return tile;
    }

    private View overviewCard(PageModels.Section section) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setTag("settings-hub:" + section.id);
        int pad = PocketUi.dp(context, 14);
        card.setPadding(pad, pad, pad, pad);
        card.setMinimumHeight(PocketUi.dp(context, 108));
        card.setBackground(PocketUi.ripple(context,
                PocketUi.round(context, PocketUi.surfaceColor(context), PocketUi.RADIUS_CARD,
                        PocketUi.outlineColor(context), 1)));
        LinearLayout head = PocketUi.row(context);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView tile = PocketUi.tile(context, section.title, 34);
        tile.setBackground(PocketUi.round(context, PocketUi.col(context, ThemeIds.Role.TINT),
                PocketUi.dp(context, 11), 0, 0));
        Icons.tile(tile, section.icon);
        head.addView(tile);
        TextView name = PocketUi.text(context, section.title, 16,
                PocketUi.textColor(context), 700);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nameParams = PocketUi.weight();
        nameParams.setMarginStart(PocketUi.dp(context, 10));
        head.addView(name, nameParams);
        card.addView(head);
        TextView line = PocketUi.text(context, "", 13, PocketUi.mutedColor(context), 400);
        line.setMaxLines(3);
        line.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(line, PocketUi.gapTop(context, 10));
        Runnable glance = () -> {
            CharSequence text = overviewGlance(section);
            line.setText(text);
            card.setContentDescription(section.title + ". " + text);
        };
        glance.run();
        glances.add(glance);
        if ("controls".equals(section.id)) followControllers(card, glance);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(Feel.button(view -> openSection(section.id)));
        card.setOnFocusChangeListener((view, focused) -> {
            if (focused && callbacks != null) callbacks.onSectionFocused(section.id);
        });
        overviewEntries.add(card);
        return card;
    }

    private void followControllers(View card, Runnable glance) {
        InputManager manager = context.getSystemService(InputManager.class);
        if (manager == null) return;
        InputManager.InputDeviceListener listener = new InputManager.InputDeviceListener() {
            @Override public void onInputDeviceAdded(int id) { glance.run(); }
            @Override public void onInputDeviceRemoved(int id) { glance.run(); }
            @Override public void onInputDeviceChanged(int id) {}
        };
        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {
                manager.registerInputDeviceListener(listener,
                        new android.os.Handler(android.os.Looper.getMainLooper()));
                glance.run();
            }
            @Override public void onViewDetachedFromWindow(View view) {
                manager.unregisterInputDeviceListener(listener);
            }
        });
    }

    private CharSequence overviewGlance(PageModels.Section section) {
        int controllers = "controls".equals(section.id) ? connectedControllers() : -1;
        List<SettingsGlance.Fact> facts = SettingsGlance.facts(
                section, model.libraryGames, controllers);
        if (facts.isEmpty()) return SettingsGlance.brief(section.id);
        SpannableStringBuilder text = new SpannableStringBuilder();
        for (SettingsGlance.Fact fact : facts) {
            if (text.length() > 0) text.append('\n');
            text.append(fact.word).append(": ");
            int at = text.length();
            text.append(fact.value);
            text.setSpan(new ForegroundColorSpan(fact.missing
                            ? PocketUi.accentColor(context) : PocketUi.textColor(context)),
                    at, text.length(), 0);
            text.setSpan(new TypefaceSpan(PocketUi.face(fact.missing ? 700 : 600)),
                    at, text.length(), 0);
        }
        return text;
    }

    private int connectedControllers() {
        int count = 0;
        InputManager manager = context.getSystemService(InputManager.class);
        if (manager == null) return 0;
        for (int id : manager.getInputDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (Pads.isController(device)) count++;
        }
        return count;
    }

    private ImageView overviewChevron() {
        ImageView chevron = new ImageView(context);
        android.graphics.drawable.Drawable drawable =
                PocketUi.icon(context, "ic_chevron", PocketUi.mutedColor(context));
        if (drawable != null) chevron.setImageDrawable(drawable);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        chevron.setLayoutParams(new LinearLayout.LayoutParams(
                PocketUi.dp(context, 20), PocketUi.dp(context, 20)));
        return chevron;
    }

    private void openSection(String sectionId) {
        selectSection(sectionId, true, true);
        showSectionDetail(true);
    }

    private LinearLayout buildHub() {
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        int avail = LibraryCovers.contentWidthDp(
                context.getResources().getConfiguration().screenWidthDp);
        int cols = HomeViews.columnsForWidth(avail, 160, PocketUi.GAP, 4);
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
        PocketUi.padBottomForSystemBars(hubScroll, PocketUi.PAGE_BOTTOM);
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
        tile.setOnClickListener(Feel.button(view -> openSection(section.id)));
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
        for (Runnable glance : glances) glance.run();
        if (animate) PocketUi.enter(hubView);
        if (animate && !hubView.isInTouchMode()) {
            hubView.post(this::focusOverviewSection);
        }
        if (callbacks != null) callbacks.onSectionSelected("hub");
    }

    private void focusOverviewSection() {
        if (selectedSection == null) return;
        String tag = "settings-hub:" + selectedSection;
        for (View entry : overviewEntries) {
            if (tag.equals(String.valueOf(entry.getTag()))) {
                entry.requestFocus();
                return;
            }
        }
        focusHubTile(hubView, tag);
    }

    private boolean focusHubTile(View root, String tag) {
        if (tag.equals(String.valueOf(root.getTag()))) {
            root.requestFocus();
            return true;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (focusHubTile(group.getChildAt(i), tag)) return true;
            }
        }
        return false;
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
                    : PageModels.itemIcon(section.id, item.id);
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
            if (sectionsFirst() && atHub) showSectionDetail(true);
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
            PocketUi.Setting row;
            if (PageModels.isBooleanToggle(setting.choices)) {
                CompoundButton.OnCheckedChangeListener toggleListener =
                        (button, checked) -> callbacks.onSettingChanged(
                                section.id, setting.id, checked ? "true" : "false");
                toggleListeners.put(key(section.id, setting.id), toggleListener);
                row = PocketUi.setting(context, icon, setting.title, view ->
                        callbacks.onSettingChanged(section.id, setting.id,
                                "true".equals(setting.value) ? "false" : "true"))
                        .toggle(context, "true".equals(setting.value),
                                toggleListener)
                        .value(currentChoice(setting));
            } else {
                row = PocketUi.setting(context, icon, setting.title, view ->
                        choose(section, setting)).chevron(context)
                        .value(currentChoice(setting));
            }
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
            PocketUi.Setting row;
            if ("controller-setup".equals(action.id) && context instanceof Activity) {
                row = ControllerDiagnosticsActivity.settingsEntry((Activity) context);
            } else {
                row = PocketUi.setting(context, icon, action.title, view ->
                        callbacks.onAction(action.id)).chevron(context);
                if (!action.description.isEmpty()) {
                    row.value(action.description);
                    indentSubmenuDescription(row);
                }
            }
            row.view.setEnabled(action.enabled);
            row.view.setAlpha(action.enabled ? 1f : 0.55f);
            settingRows.put(key(section.id, item.id), row);
            rowView = row.view;
        } else {
            PageModels.Info info = (PageModels.Info) item;
            // Read-only, but focusable: Help / About (and other Info rows) must
            // take D-pad / keyboard focus inside the list card. Disabling focus
            // left the section with nothing to land on after the hub or sidebar.
            PocketUi.Setting row = PocketUi.setting(context, icon, info.title, view -> { });
            if (!info.description.isEmpty()) {
                row.value(info.description);
                indentSubmenuDescription(row);
            }
            row.view.setClickable(false);
            row.view.setFocusable(true);
            row.view.setFocusableInTouchMode(false);
            row.view.setContentDescription(info.title
                    + (info.description.isEmpty() ? "" : ". " + info.description));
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
        if (!setting.enabled) return;
        if (ResolutionScale.isResolutionId(setting.id)) {
            boolean allowDefault = false;
            for (PageModels.Choice choice : setting.choices) {
                if ("default".equals(choice.value)) allowDefault = true;
            }
            ResolutionSlider.show(context, setting.title, setting.value,
                    setting.followsDefault, allowDefault, value ->
                            callbacks.onSettingChanged(section.id, setting.id, value));
            return;
        }
        if (DownscaleScale.isDownscaleId(setting.id)) {
            boolean allowDefault = false;
            for (PageModels.Choice choice : setting.choices) {
                if ("default".equals(choice.value)) allowDefault = true;
            }
            DownscaleSlider.show(context, setting.title, setting.value,
                    setting.followsDefault, allowDefault, value ->
                            callbacks.onSettingChanged(section.id, setting.id, value));
            return;
        }
        String[] labels = new String[setting.choices.size()];
        for (int i = 0; i < setting.choices.size(); i++) {
            labels[i] = setting.choices.get(i).label;
        }
        int selected = PageModels.selectedChoiceIndex(
                setting.choices, setting.value, setting.followsDefault);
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
        if (shell == SettingsShell.Mode.PAGE && atHub) {
            for (Runnable glance : glances) glance.run();
        }
        boolean scrollNow = scrollToSelectedSection;
        scroll.post(() -> {
            LinearLayout group = sectionViews.get(sectionId);
            if (scrollNow && group != null) {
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
            List<SectionBlock> blocks = sectionBlocks.get(section.id);
            if (blocks == null) blocks = Collections.emptyList();
            for (SectionBlock block : blocks) {
                boolean subsectionMatched = false;
                for (PageModels.Item item : block.items) {
                    if (item instanceof PageModels.Subsection && matches(item, needle)) {
                        subsectionMatched = true;
                        break;
                    }
                }
                boolean blockHasMatch = false;
                for (PageModels.Item item : block.items) {
                    View view = itemViews.get(key(section.id, item.id));
                    if (item instanceof PageModels.Subsection) {
                        view.setVisibility(View.VISIBLE);
                    } else {
                        boolean matches = subsectionMatched || matches(item, needle);
                        if ("about".equals(section.id)) {
                            matches = visibleAboutItem(item, matches, needle);
                        }
                        view.setVisibility(matches ? View.VISIBLE : View.GONE);
                        blockHasMatch |= matches;
                    }
                }
                block.container.setVisibility(blockHasMatch ? View.VISIBLE : View.GONE);
                sectionHasMatch |= blockHasMatch;
            }
            if ("about".equals(section.id) && needle.isEmpty()) sectionHasMatch = true;
            if (!model.inlineSections) group.setVisibility(sectionHasMatch ? View.VISIBLE : View.GONE);
            if (sectionHasMatch) visibleSectionIds.add(section.id);
            if (model.inlineSections) {
                group.setVisibility(sectionHasMatch ? View.VISIBLE : View.GONE);
            }
            hasResults |= sectionHasMatch;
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

    /** About tabs hide rows that belong to another tab when search is empty. */
    private boolean visibleAboutItem(PageModels.Item item, boolean matches, String needle) {
        return matches && (!needle.isEmpty() || aboutTab.equals(PageModels.aboutTab(item.id)));
    }

    /**
     * Show the About rows for the current tab without refiltering other sections.
     * {@link #filter(String)} rebuilds section visibility and can move controller
     * focus to Library & storage.
     */
    private void applyAboutRows() {
        List<SectionBlock> blocks = sectionBlocks.get("about");
        if (blocks == null) return;
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (SectionBlock block : blocks) {
            boolean subsectionMatched = false;
            for (PageModels.Item item : block.items) {
                if (item instanceof PageModels.Subsection && matches(item, needle)) {
                    subsectionMatched = true;
                    break;
                }
            }
            boolean blockHasMatch = false;
            for (PageModels.Item item : block.items) {
                View view = itemViews.get(key("about", item.id));
                if (view == null) continue;
                if (item instanceof PageModels.Subsection) {
                    view.setVisibility(View.VISIBLE);
                } else {
                    boolean matches = visibleAboutItem(item,
                            subsectionMatched || matches(item, needle), needle);
                    view.setVisibility(matches ? View.VISIBLE : View.GONE);
                    blockHasMatch |= matches;
                }
            }
            block.container.setVisibility(blockHasMatch ? View.VISIBLE : View.GONE);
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
        return PageModels.settingValueLabel(
                setting.value, setting.choices, setting.followsDefault);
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

    private View aboutHeader() {
        LinearLayout card = PocketUi.card(context);
        ImageView art = new ImageView(context);
        int artId = context.getResources().getIdentifier(
                "ic_apricot_happy", "drawable", context.getPackageName());
        if (artId != 0) art.setImageResource(artId);
        art.setAdjustViewBounds(true);
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        art.setContentDescription("Apricot Native");
        LinearLayout.LayoutParams artParams = new LinearLayout.LayoutParams(
                PocketUi.dp(context, 120), PocketUi.dp(context, 120));
        artParams.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(art, artParams);
        TextView name = PocketUi.heading(context, "Apricot Native");
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(name, PocketUi.gapTop(context, PocketUi.SPACE_2));
        String version = model.appVersion;
        TextView line = PocketUi.small(context, version.isEmpty()
                ? "Ahead-of-time 3DS recompiler"
                : version + " · Ahead-of-time 3DS recompiler");
        line.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(line, PocketUi.gapTop(context, PocketUi.SPACE_1));
        aboutTabRow = PocketUi.row(context);
        aboutTabRow.setGravity(Gravity.CENTER_HORIZONTAL);
        paintAboutTabs();
        card.addView(aboutTabRow, PocketUi.gapTop(context, PocketUi.SPACE_3));
        return card;
    }

    private void paintAboutTabs() {
        if (aboutTabRow == null) return;
        if (aboutOverviewTab == null) {
            aboutOverviewTab = aboutTabButton("Overview", PageModels.ABOUT_OVERVIEW);
            aboutCreditsTab = aboutTabButton("Credits", PageModels.ABOUT_CREDITS);
            aboutLicensesTab = aboutTabButton("Licenses", PageModels.ABOUT_LICENSES);
            aboutTabRow.addView(aboutOverviewTab, PocketUi.wrap());
            LinearLayout.LayoutParams credits = PocketUi.wrap();
            credits.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
            aboutTabRow.addView(aboutCreditsTab, credits);
            LinearLayout.LayoutParams licenses = PocketUi.wrap();
            licenses.leftMargin = PocketUi.dp(context, PocketUi.SPACE_2);
            aboutTabRow.addView(aboutLicensesTab, licenses);
            return;
        }
        paintAboutTab(aboutOverviewTab, PageModels.ABOUT_OVERVIEW);
        paintAboutTab(aboutCreditsTab, PageModels.ABOUT_CREDITS);
        paintAboutTab(aboutLicensesTab, PageModels.ABOUT_LICENSES);
    }

    private void paintAboutTab(Button button, String tab) {
        if (button == null) return;
        PocketUi.paintFilterButton(button, tab.equals(aboutTab), view -> selectAboutTab(tab, view));
    }

    private Button aboutTabButton(String label, String tab) {
        return PocketUi.filterButton(context, label, tab.equals(aboutTab),
                view -> selectAboutTab(tab, view));
    }

    /** Switch About rows in place and keep controller focus on the pressed tab. */
    private void selectAboutTab(String tab, View focused) {
        aboutTab = tab;
        paintAboutTabs();
        applyAboutRows();
        if (focused != null && !focused.isInTouchMode()) focused.requestFocus();
    }

    private static String rowIcon(String sectionId, String itemId, String value) {
        String byValue = PageModels.valueIcon(sectionId, itemId, value);
        return byValue == null ? PageModels.itemIcon(sectionId, itemId) : byValue;
    }
}
