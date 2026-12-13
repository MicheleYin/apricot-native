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
                            Text(saveSummary)
                                .font(ANType.small)
                                .foregroundStyle(OrchardMist.muted(scheme))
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
                default:
                    ANCard {
                        Text("Per-game \(area.title.lowercased()) prefs bind to the same catalog keys as Android. Device defaults live in Settings.")
                            .font(ANType.small)
                            .foregroundStyle(OrchardMist.muted(scheme))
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
        .onAppear(perform: refreshSaveInfo)
        .alert("Saves", isPresented: Binding(
            get: { alertMessage != nil },
            set: { if !$0 { alertMessage = nil } }
        )) {
            Button("OK", role: .cancel) { alertMessage = nil }
        } message: {
            Text(alertMessage ?? "")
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

    private func exportSave() {
        #if os(macOS)
        let panel = NSSavePanel()
        panel.title = "Export savedata"
        panel.nameFieldStringValue = "\(game.id)-save.zip"
        panel.allowedContentTypes = [.zip]
        panel.begin { response in
            guard response == .OK, let url = panel.url else { return }
            do {
                try SaveService.exportZip(game: game, folders: store.folders, to: url)
                store.toast = "Exported save"
            } catch {
                alertMessage = error.localizedDescription
            }
        }
        #else
        alertMessage = SaveError.unsupported.localizedDescription
        #endif
    }

    private func importSave() {
        #if os(macOS)
        let panel = NSOpenPanel()
        panel.title = "Import savedata"
        panel.allowedContentTypes = [.zip]
        panel.canChooseFiles = true
        panel.canChooseDirectories = false
        panel.begin { response in
            guard response == .OK, let url = panel.url else { return }
            do {
                try SaveService.importZip(game: game, folders: store.folders, from: url)
                store.toast = "Imported save"
                refreshSaveInfo()
            } catch {
                alertMessage = error.localizedDescription
            }
        }
        #else
        alertMessage = SaveError.unsupported.localizedDescription
        #endif
    }
}
