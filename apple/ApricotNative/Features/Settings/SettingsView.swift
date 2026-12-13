import SwiftUI

private struct SettingsSectionID: Hashable, Identifiable {
    let raw: String
    var id: String { raw }
}

struct SettingsView: View {
    @EnvironmentObject private var store: LauncherStore
    @Environment(\.colorScheme) private var scheme
    @State private var selectedSection: SettingsSectionID?
    @State private var showSectionSheet = false
    @State private var columnVisibility = NavigationSplitViewVisibility.all

    var body: some View {
        GeometryReader { geo in
            let mode = SettingsShellMode.resolve(width: geo.size.width, height: geo.size.height)
            Group {
                switch mode {
                case .hub:
                    SettingsHubView(
                        sections: filteredSections,
                        search: $store.settingsSearch,
                        onOpen: { selectedSection = SettingsSectionID(raw: $0) }
                    )
                    .navigationDestination(item: $selectedSection) { section in
                        sectionPage(section.raw)
                    }
                case .sidebar:
                    NavigationSplitView(columnVisibility: $columnVisibility) {
                        sectionList(showsSelectionChrome: true)
                            .navigationSplitViewColumnWidth(
                                min: UiKit.Breakpoint.settingsSidebarDp,
                                ideal: max(UiKit.Breakpoint.settingsSidebarDp + 24, 220),
                                max: 280
                            )
                            .navigationTitle("Settings")
                    } detail: {
                        if let id = selectedSection?.raw ?? store.settingsSections.first?.id {
                            sectionPage(id)
                        } else {
                            Text("Choose a section")
                                .foregroundStyle(OrchardMist.muted(scheme))
                        }
                    }
                    #if os(macOS)
                    .navigationSplitViewStyle(.balanced)
                    #endif
                    .onAppear {
                        columnVisibility = .all
                        ensureSelection()
                    }
                    .onChange(of: geo.size.width) { _, _ in
                        columnVisibility = .all
                        ensureSelection()
                    }
                case .page:
                    // Android PAGE: section detail + drawer/sheet of sections (not list→push).
                    narrowPage
                }
            }
        }
        .background(OrchardMist.background(scheme).ignoresSafeArea())
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }

    private var narrowPage: some View {
        VStack(spacing: 0) {
            phoneSectionHeader
            if let id = selectedSection?.raw ?? store.settingsSections.first?.id {
                sectionPage(id)
            } else {
                ANEmptyState(title: "Settings", message: "No sections available.")
            }
        }
        .onAppear(perform: ensureSelection)
        .sheet(isPresented: $showSectionSheet) {
            NavigationStack {
                sectionList(showsSelectionChrome: true)
                    .navigationTitle("Sections")
                    #if os(iOS)
                    .navigationBarTitleDisplayMode(.inline)
                    #endif
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("Done") { showSectionSheet = false }
                        }
                    }
            }
            #if os(macOS)
            .frame(minWidth: 320, minHeight: 420)
            #endif
        }
    }

    private var phoneSectionHeader: some View {
        let section = store.settingsSections.first {
            $0.id == (selectedSection?.raw ?? store.settingsSections.first?.id)
        }
        return HStack(spacing: ANSpace.s3) {
            Button {
                showSectionSheet = true
            } label: {
                Image(systemName: "line.3.horizontal")
                    .font(.system(size: 17, weight: .semibold))
                    .frame(width: 40, height: 40)
                    .background(OrchardMist.card(scheme))
                    .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusControl, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: ANSpace.radiusControl, style: .continuous)
                            .stroke(OrchardMist.stroke(scheme), lineWidth: 1)
                    )
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Sections of Settings")

            VStack(alignment: .leading, spacing: 2) {
                Text(section?.title ?? "Settings")
                    .font(ANType.heading)
                    .foregroundStyle(OrchardMist.text(scheme))
                if let summary = section?.summary, !summary.isEmpty {
                    Text(summary)
                        .font(ANType.small)
                        .foregroundStyle(OrchardMist.muted(scheme))
                        .lineLimit(2)
                }
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, ANSpace.s4)
        .padding(.vertical, ANSpace.s3)
        .background(OrchardMist.background(scheme))
    }

    private var filteredSections: [SettingsSection] {
        let q = store.settingsSearch.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return store.settingsSections }
        return store.settingsSections.compactMap { section in
            let items = section.items.filter {
                $0.title.localizedCaseInsensitiveContains(q)
                    || $0.description.localizedCaseInsensitiveContains(q)
                    || section.title.localizedCaseInsensitiveContains(q)
            }
            if section.title.localizedCaseInsensitiveContains(q) || !items.isEmpty {
                var copy = section
                if !items.isEmpty { copy.items = items }
                return copy
            }
            return nil
        }
    }

    private func sectionList(showsSelectionChrome: Bool) -> some View {
        List {
            Section {
                TextField("Search settings", text: $store.settingsSearch)
            }
            ForEach(filteredSections) { section in
                Button {
                    selectedSection = SettingsSectionID(raw: section.id)
                    showSectionSheet = false
                } label: {
                    Label {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(section.title)
                                .foregroundStyle(OrchardMist.text(scheme))
                            Text(section.summary)
                                .font(ANType.small)
                                .foregroundStyle(OrchardMist.muted(scheme))
                        }
                    } icon: {
                        Image(systemName: section.systemImage)
                            .foregroundStyle(OrchardMist.accent(scheme))
                    }
                }
                .listRowBackground(
                    showsSelectionChrome && selectedSection?.raw == section.id
                        ? OrchardMist.primary.opacity(0.14)
                        : Color.clear
                )
            }
        }
        .scrollContentBackground(.hidden)
    }

    private func sectionPage(_ id: String) -> some View {
        SettingsSectionView(
            section: store.settingsSections.first { $0.id == id },
            onChange: { itemId, value in
                store.updateSetting(sectionId: id, itemId: itemId, value: value)
            },
            onAction: { store.performAction($0) }
        )
    }

    private func ensureSelection() {
        if selectedSection == nil, let first = store.settingsSections.first?.id {
            selectedSection = SettingsSectionID(raw: first)
        }
    }
}

struct SettingsHubView: View {
    @Environment(\.colorScheme) private var scheme
    let sections: [SettingsSection]
    @Binding var search: String
    let onOpen: (String) -> Void

    private let columns = [GridItem(.adaptive(minimum: 220), spacing: ANSpace.s3)]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: ANSpace.s4) {
                HStack {
                    Image(systemName: "magnifyingglass")
                        .foregroundStyle(OrchardMist.muted(scheme))
                    TextField("Search settings", text: $search)
                        .textFieldStyle(.plain)
                }
                .padding(.horizontal, ANSpace.s3)
                .frame(height: 40)
                .background(OrchardMist.card(scheme))
                .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusControl, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: ANSpace.radiusControl, style: .continuous)
                        .stroke(OrchardMist.stroke(scheme), lineWidth: 1)
                )

                LazyVGrid(columns: columns, spacing: ANSpace.s3) {
                    ForEach(sections) { section in
                        Button {
                            onOpen(section.id)
                        } label: {
                            ANCard {
                                VStack(alignment: .leading, spacing: ANSpace.s2) {
                                    Image(systemName: section.systemImage)
                                        .font(.system(size: 22, weight: .semibold))
                                        .foregroundStyle(OrchardMist.accent(scheme))
                                    Text(section.title)
                                        .font(ANType.heading)
                                        .foregroundStyle(OrchardMist.text(scheme))
                                    Text(section.summary)
                                        .font(ANType.small)
                                        .foregroundStyle(OrchardMist.muted(scheme))
                                        .fixedSize(horizontal: false, vertical: true)
                                }
                                .frame(maxWidth: .infinity, minHeight: 110, alignment: .topLeading)
                            }
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .padding(ANSpace.s5)
        }
        .navigationTitle("Settings")
    }
}

struct SettingsSectionView: View {
    @Environment(\.colorScheme) private var scheme
    let section: SettingsSection?
    let onChange: (String, String) -> Void
    let onAction: (String) -> Void
    @State private var openChoiceId: String?

    var body: some View {
        Group {
            if let section {
                ScrollView {
                    VStack(alignment: .leading, spacing: ANSpace.s3) {
                        Text(section.summary)
                            .font(ANType.body)
                            .foregroundStyle(OrchardMist.muted(scheme))
                        ANCard(padding: 6) {
                            VStack(spacing: 0) {
                                ForEach(section.items) { item in
                                    row(item)
                                    if item.id != section.items.last?.id {
                                        Divider().overlay(OrchardMist.stroke(scheme))
                                    }
                                }
                            }
                        }
                    }
                    .padding(ANSpace.s5)
                }
                .navigationTitle(section.title)
                #if os(iOS)
                .navigationBarTitleDisplayMode(.inline)
                #endif
            } else {
                ANEmptyState(title: "Missing section", message: "This settings group is unavailable.")
            }
        }
        .background(OrchardMist.background(scheme).ignoresSafeArea())
    }

    @ViewBuilder
    private func row(_ item: SettingsItem) -> some View {
        switch item.kind {
        case .setting:
            if item.choices.count <= 2,
               item.choices.map(\.value).sorted() == ["false", "true"] {
                ANSettingRowLabel(
                    title: item.title,
                    subtitle: item.description,
                    systemImage: item.systemImage,
                    showsChevron: false
                ) {
                    Toggle(
                        "",
                        isOn: Binding(
                            get: { item.value == "true" },
                            set: { onChange(item.id, $0 ? "true" : "false") }
                        )
                    )
                    .labelsHidden()
                    .toggleStyle(.switch)
                    .tint(OrchardMist.primary)
                }
            } else {
                // Button + popover keeps full row height; SwiftUI `Menu` compresses labels on macOS.
                Button {
                    openChoiceId = openChoiceId == item.id ? nil : item.id
                } label: {
                    ANSettingRowLabel(
                        title: item.title,
                        subtitle: item.description,
                        value: item.choices.first { $0.value == item.value }?.label ?? item.value,
                        systemImage: item.systemImage,
                        showsChevron: true
                    )
                }
                .buttonStyle(.plain)
                .frame(maxWidth: .infinity, alignment: .leading)
                .popover(isPresented: Binding(
                    get: { openChoiceId == item.id },
                    set: { if !$0 { openChoiceId = nil } }
                ), arrowEdge: .trailing) {
                    choicePopover(for: item)
                }
            }
        case .action:
            ANSettingRow(
                title: item.title,
                subtitle: item.description,
                systemImage: item.systemImage
            ) {
                onAction(item.id)
            }
        case .info, .subsection:
            ANSettingRow(
                title: item.title,
                subtitle: item.description,
                systemImage: item.systemImage,
                showsChevron: false
            )
        }
    }

    private func choicePopover(for item: SettingsItem) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                ForEach(item.choices, id: \.value) { choice in
                    Button {
                        onChange(item.id, choice.value)
                        openChoiceId = nil
                    } label: {
                        HStack(spacing: ANSpace.s3) {
                            Image(systemName: choice.value == item.value ? "checkmark" : "")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundStyle(OrchardMist.primary)
                                .frame(width: 14)
                            Text(choice.label)
                                .font(ANType.body)
                                .foregroundStyle(OrchardMist.text(scheme))
                            Spacer(minLength: 0)
                        }
                        .padding(.horizontal, ANSpace.s4)
                        .padding(.vertical, ANSpace.s3)
                        .frame(maxWidth: .infinity, minHeight: 36, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .frame(minWidth: 220, maxWidth: 320, maxHeight: 360)
        .padding(.vertical, ANSpace.s2)
    }
}
