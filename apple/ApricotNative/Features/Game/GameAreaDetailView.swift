import SwiftUI
#if os(macOS)
import AppKit
import UniformTypeIdentifiers
#endif

struct GameAreaDetailView: View {
    @EnvironmentObject private var store: LauncherStore
    @Environment(\.colorScheme) private var scheme
    let game: GameItem
    let area: GameArea
    var embedded: Bool = false
    @State private var saveSummary = "Checking…"
    @State private var alertMessage: String?
    @State private var rows: [GameSettingsStore.Row] = []
    @State private var openChoiceId: String?

    private var settingsAreas: Set<String> {
        ["graphics", "profile-options", "controls", "amiibo", "advanced"]
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: ANSpace.s4) {
                if !embedded {
                    ANCard {
                        VStack(alignment: .leading, spacing: ANSpace.s3) {
                            Label(area.title, systemImage: area.systemImage)
                                .font(ANType.heading)
                                .foregroundStyle(OrchardMist.text(scheme))
                            Text(area.line)
                                .font(ANType.body)
                                .foregroundStyle(OrchardMist.muted(scheme))
                            if area.id == "saves" {
                                Text(saveSummary)
                                    .font(ANType.small)
                                    .foregroundStyle(OrchardMist.muted(scheme))
                            }
                        }
                    }
                } else if area.id == "saves" {
                    Text(saveSummary)
                        .font(ANType.small)
                        .foregroundStyle(OrchardMist.muted(scheme))
                }

                switch area.id {
                case "saves":
                    savesActions
                case "files":
                    filesActions
                case "build", "help":
                    ANCard {
                        Text(area.line)
                            .font(ANType.small)
                            .foregroundStyle(OrchardMist.muted(scheme))
                    }
                default:
                    if settingsAreas.contains(area.id) {
                        gameSettingsContent
                    } else {
                        ANCard {
                            Text(area.line)
                                .font(ANType.small)
                                .foregroundStyle(OrchardMist.muted(scheme))
                        }
                    }
                }
            }
            .padding(ANSpace.s5)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .background(OrchardMist.background(scheme).ignoresSafeArea())
        .navigationTitle(embedded ? "" : area.title)
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .onAppear {
            refreshSaveInfo()
            reloadGameSettings()
        }
        .onChange(of: area.id) { _, _ in
            reloadGameSettings()
        }
        .alert("Saves", isPresented: Binding(
            get: { alertMessage != nil },
            set: { if !$0 { alertMessage = nil } }
        )) {
            Button("OK", role: .cancel) { alertMessage = nil }
        } message: {
            Text(alertMessage ?? "")
        }
    }

    @ViewBuilder
    private var gameSettingsContent: some View {
        Text("Default follows global Settings. Changing a row writes this pack’s data/settings.toml.")
            .font(ANType.caption)
            .foregroundStyle(OrchardMist.muted(scheme))

        ANCard(padding: 6) {
            VStack(spacing: 0) {
                ForEach(rows) { row in
                    gameSettingRow(row)
                    if row.id != rows.last?.id {
                        Divider().overlay(OrchardMist.stroke(scheme))
                    }
                }
            }
        }

        ANButton(title: "Reset \(area.title) to defaults", kind: .soft, systemImage: "arrow.counterclockwise") {
            GameSettingsStore.shared.resetCategory(area.id)
            reloadGameSettings()
            store.toast = "\(area.title) reset to Default"
        }
    }

    @ViewBuilder
    private func gameSettingRow(_ row: GameSettingsStore.Row) -> some View {
        let display: String = {
            if row.followsDefault {
                return row.choices.first { $0.value == "default" }?.label ?? "Default"
            }
            return row.choices.first { $0.value == row.value }?.label ?? row.value
        }()
        Button {
            openChoiceId = openChoiceId == row.id ? nil : row.id
        } label: {
            ANSettingRowLabel(
                title: row.title,
                subtitle: row.followsDefault ? "Following global" : "Override for this game",
                value: display,
                systemImage: area.systemImage,
                showsChevron: true
            )
        }
        .buttonStyle(.plain)
        .frame(maxWidth: .infinity, alignment: .leading)
        .popover(isPresented: Binding(
            get: { openChoiceId == row.id },
            set: { if !$0 { openChoiceId = nil } }
        ), arrowEdge: .trailing) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    ForEach(row.choices, id: \.value) { choice in
                        Button {
                            GameSettingsStore.shared.set(
                                id: row.id,
                                value: choice.value,
                                global: SettingsStore.shared.allValues()
                            )
                            openChoiceId = nil
                            reloadGameSettings()
                        } label: {
                            HStack(spacing: ANSpace.s3) {
                                Image(systemName: choice.value == row.value ? "checkmark" : "")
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
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .frame(minWidth: 240)
            }
            .frame(maxHeight: 360)
        }
    }

    private var savesActions: some View {
        VStack(spacing: ANSpace.s2) {
            ANButton(title: "Export save", kind: .primary, systemImage: "square.and.arrow.up") {
                exportSave()
            }
            ANButton(title: "Import save", kind: .tonal, systemImage: "square.and.arrow.down") {
                importSave()
            }
            ANButton(title: "Reveal save folder", kind: .soft, systemImage: "folder") {
                do {
                    try SaveService.revealInFinder(game: game, folders: store.folders)
                } catch {
                    alertMessage = error.localizedDescription
                }
            }
            ANButton(title: "Clear savedata", kind: .soft, systemImage: "trash") {
                do {
                    try SaveService.clear(game: game, folders: store.folders)
                    store.toast = "Savedata cleared"
                    refreshSaveInfo()
                } catch {
                    alertMessage = error.localizedDescription
                }
            }
        }
    }

    private var filesActions: some View {
        VStack(spacing: ANSpace.s2) {
            ANButton(title: "Open pack folder", kind: .primary, systemImage: "folder") {
                do {
                    try SaveService.openPackFolder(game: game, folders: store.folders)
                } catch {
                    alertMessage = error.localizedDescription
                }
            }
        }
    }

    private func reloadGameSettings() {
        guard settingsAreas.contains(area.id) else {
            rows = []
            return
        }
        guard let pack = SaveService.packFolder(for: game, folders: store.folders) else {
            rows = []
            return
        }
        GameSettingsStore.shared.load(packFolder: pack)
        rows = GameSettingsStore.shared.rows(
            for: area.id,
            global: SettingsStore.shared.allValues()
        )
    }

    private func refreshSaveInfo() {
        do {
            let info = try SaveService.info(for: game, folders: store.folders)
            if info.exists {
                let mb = Double(info.byteCount) / (1024 * 1024)
                saveSummary = String(format: "%d files · %.2f MiB · %@", info.fileCount, mb, info.directory.path)
            } else {
                saveSummary = "No savedata yet · \(info.directory.path)"
            }
        } catch {
            saveSummary = error.localizedDescription
        }
    }

    #if os(macOS)
    private func exportSave() {
        let panel = NSSavePanel()
        panel.nameFieldStringValue = "\(game.id)-save.zip"
        panel.allowedContentTypes = [.zip]
        panel.begin { response in
            Task { @MainActor in
                guard response == .OK, let dest = panel.url else { return }
                do {
                    try SaveService.exportZip(game: game, folders: store.folders, to: dest)
                    store.toast = "Exported save"
                } catch {
                    alertMessage = error.localizedDescription
                }
            }
        }
    }

    private func importSave() {
        let panel = NSOpenPanel()
        panel.allowedContentTypes = [.zip]
        panel.allowsMultipleSelection = false
        panel.begin { response in
            Task { @MainActor in
                guard response == .OK, let url = panel.url else { return }
                do {
                    try SaveService.importZip(game: game, folders: store.folders, from: url)
                    store.toast = "Imported save"
                    refreshSaveInfo()
                } catch {
                    alertMessage = error.localizedDescription
                }
            }
        }
    }
    #else
    private func exportSave() {
        alertMessage = "Export is available on macOS."
    }

    private func importSave() {
        alertMessage = "Import is available on macOS."
    }
    #endif
}
