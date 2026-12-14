import Foundation
import SwiftUI
#if os(macOS)
import AppKit
#endif

/// Shared launcher state. Library comes from packs/originals scan
/// (Android `GameLibraryScan` + `FolderLocations`).
@MainActor
final class LauncherStore: ObservableObject {
    @Published var games: [GameItem] = []
    @Published var query: String = ""
    @Published var filter: LibraryFilter = .all
    @Published var viewMode: LibraryViewMode = .grid {
        didSet {
            UserDefaults.standard.set(viewMode.rawValue, forKey: "library_view")
            zoom = UserDefaults.standard.integer(forKey: "library_zoom_" + viewMode.rawValue)
        }
    }
    @Published var zoom: Int = 0
    @Published var settingsSections: [SettingsSection] = SettingsCatalog.deviceSections()
    @Published var selectedSettingsSectionId: String?
    @Published var settingsSearch: String = ""
    @Published var buildNow: BuildNow?
    @Published var buildWaiting: [BuildWaiting] = []
    @Published var buildHistory: [BuildHistoryRecord] = []
    @Published var toast: String?
    @Published var isScanning = false

    let folders = FolderBookmarks.shared

    /// Convenience for PlayBridge / Settings summaries.
    var packsFolderPath: String? { folders.packsURL?.path }

    private static let playPathPrefix = "apricot.playPath."

    init() {
        if let stored = UserDefaults.standard.string(forKey: "library_view"),
           let mode = LibraryViewMode(rawValue: stored) {
            viewMode = mode
        }
        zoom = UserDefaults.standard.integer(forKey: "library_zoom_" + viewMode.rawValue)
        refreshLibrary()
        refreshSettingsSummaries()
        #if os(macOS)
        BuildRunner.shared.attach(store: self)
        #endif
        PlayBridge.shared.attach(store: self)
    }

    func stepZoom(direction: Int, widthDp: CGFloat) {
        let next = HomeViews.zoomStep(viewMode, widthDp: widthDp, zoom: zoom, direction: direction)
        guard next != zoom else { return }
        zoom = next
        UserDefaults.standard.set(zoom, forKey: "library_zoom_" + viewMode.rawValue)
    }

    struct ResolvedPlayPath {
        let romOrPack: URL
        let saveDirectory: URL?
    }

    func resolvePlayPath(gameId: String) -> ResolvedPlayPath? {
        let fm = FileManager.default
        if let game = game(id: gameId), let raw = game.playPath {
            var isDirectory: ObjCBool = false
            if fm.fileExists(atPath: raw, isDirectory: &isDirectory) {
                if isDirectory.boolValue {
                    let pack = URL(fileURLWithPath: raw, isDirectory: true)
                    if fm.fileExists(atPath: pack.appendingPathComponent("game.3ds").path) {
                        return ResolvedPlayPath(
                            romOrPack: pack,
                            saveDirectory: pack.appendingPathComponent("data", isDirectory: true)
                        )
                    }
                } else {
                    return ResolvedPlayPath(
                        romOrPack: URL(fileURLWithPath: raw),
                        saveDirectory: nil
                    )
                }
            }
        }
        if let packs = folders.packsURL {
            let pack = packs.appendingPathComponent(gameId, isDirectory: true)
            if fm.fileExists(atPath: pack.appendingPathComponent("game.3ds").path) {
                return ResolvedPlayPath(
                    romOrPack: pack,
                    saveDirectory: pack.appendingPathComponent("data", isDirectory: true)
                )
            }
        }
        return nil
    }

    func rememberPlayPath(gameId: String, url: URL) {
        UserDefaults.standard.set(url.path, forKey: Self.playPathPrefix + gameId)
        if let index = games.firstIndex(where: { $0.id == gameId }) {
            games[index].playPath = url.path
        }
    }

    func recordLaunch(gameId: String) {
        guard let index = games.firstIndex(where: { $0.id == gameId }) else { return }
        games[index].lastPlayed = Date()
    }

    var displayedGames: [GameItem] {
        games.filter { game in
            switch filter {
            case .all: break
            case .ready: if !game.ready || game.building { return false }
            case .buildNeeded: if game.ready || game.building { return false }
            }
            if query.isEmpty { return true }
            return game.title.localizedCaseInsensitiveContains(query)
                || game.id.localizedCaseInsensitiveContains(query)
        }
    }

    var libraryCountLabel: String {
        if folders.packsURL == nil && folders.originalsURL == nil {
            return "Choose packs or originals to scan"
        }
        let ready = games.filter(\.ready).count
        let needed = games.count - ready
        return "\(games.count) titles · \(ready) ready · \(needed) build needed"
    }

    func game(id: String) -> GameItem? {
        games.first { $0.id == id }
    }

    func refreshLibrary() {
        isScanning = true
        let packs = folders.packsURL
        let originals = folders.effectiveOriginalsURL
        let result = LibraryScanner.scan(packsRoot: packs, originalsRoot: originals)
        var merged = result.packs + result.dumps
        for index in merged.indices {
            let key = Self.playPathPrefix + merged[index].id
            if let stored = UserDefaults.standard.string(forKey: key),
               merged[index].playPath == nil {
                merged[index].playPath = stored
            }
        }
        // Keep in-flight build chrome across rescan / Settings ↔ Library navigation.
        reapplyLiveBuilds(to: &merged)
        games = merged
        isScanning = false
        refreshSettingsSummaries()
    }

    /// Re-stamps building / queued / percent from `buildNow` + `buildWaiting`
    /// so a library rescan does not wipe the cover pill or Builds › Now card.
    func reapplyLiveBuilds(to games: inout [GameItem]) {
        let waitingById = Dictionary(uniqueKeysWithValues: buildWaiting.map { ($0.id, $0) })
        for index in games.indices {
            let id = games[index].id
            if let now = buildNow, now.gameId == id {
                games[index].building = true
                games[index].queued = false
                games[index].ready = false
                games[index].status = "Building"
                games[index].buildPercent = now.percent
                games[index].buildDetail = now.detail
                games[index].queuePlace = 0
            } else if let waiting = waitingById[id] {
                games[index].building = true
                games[index].queued = true
                games[index].ready = false
                games[index].status = "Queued"
                games[index].buildPercent = 0
                games[index].buildDetail = "Place \(waiting.place)"
                games[index].queuePlace = waiting.place
            }
        }
    }

    /// Call when Library / Builds reappear after Settings so cover pills stay live.
    func syncLiveBuilds() {
        guard buildNow != nil || !buildWaiting.isEmpty else { return }
        var copy = games
        reapplyLiveBuilds(to: &copy)
        games = copy
    }

    func updateSetting(sectionId: String, itemId: String, value: String) {
        guard let sectionIndex = settingsSections.firstIndex(where: { $0.id == sectionId }),
              let itemIndex = settingsSections[sectionIndex].items.firstIndex(where: { $0.id == itemId })
        else { return }
        settingsSections[sectionIndex].items[itemIndex].value = value
        SettingsStore.shared.set(itemId, value: value)
        if itemId == "library_view", let mode = LibraryViewMode(rawValue: value) {
            viewMode = mode
        }
    }

    func performAction(_ actionId: String) {
        switch actionId {
        case "rescan-games":
            refreshLibrary()
            toast = "Rescanned · \(games.count) titles"
        case "choose-packs-folder":
            pickFolder(kind: .packs)
        case "choose-originals-folder":
            pickFolder(kind: .originals)
        case "free-up-space":
            toast = "Free up space sheet coming next"
        case "theme":
            toast = "Theme picker: Classic Orchard Mist is active"
        case "save-report":
            toast = "Diagnostics report stub"
        case "show-storage-usage":
            toast = storageSummaryLine()
        default:
            toast = "Action: \(actionId)"
        }
    }

    private enum FolderKind { case packs, originals }

    private func pickFolder(kind: FolderKind) {
        #if os(macOS)
        let panel = NSOpenPanel()
        panel.canChooseFiles = false
        panel.canChooseDirectories = true
        panel.allowsMultipleSelection = false
        switch kind {
        case .packs:
            panel.title = "Choose packs folder"
            panel.message = "Settled title folders with game.3ds live here."
        case .originals:
            panel.title = "Choose originals folder"
            panel.message = "Loose dumps wait here until you Build."
        }
        panel.begin { [weak self] response in
            Task { @MainActor in
                guard let self, response == .OK, let url = panel.url else { return }
                switch kind {
                case .packs:
                    self.folders.setPacks(url)
                    self.toast = "Packs folder: \(url.lastPathComponent)"
                case .originals:
                    self.folders.setOriginals(url)
                    self.toast = "Originals folder: \(url.lastPathComponent)"
                }
                self.refreshLibrary()
            }
        }
        #else
        toast = "Folder picker will use the document browser on iOS next"
        #endif
    }

    private func refreshSettingsSummaries() {
        let packsLine: String = {
            if let packs = folders.packsURL {
                let count = games.filter { !$0.isOriginalDump }.count
                return "\(packs.path) · \(count) packs"
            }
            return "No packs folder chosen yet"
        }()
        let originalsLine: String = {
            if let originals = folders.originalsURL {
                let count = games.filter(\.isOriginalDump).count
                return "\(originals.path) · \(count) dumps"
            }
            if folders.packsURL != nil {
                return "Using packs folder for loose dumps"
            }
            return "Choose an originals folder for loose dumps, or leave it to match packs."
        }()
        let usage = storageSummaryLine()

        var merged = SettingsStore.shared.allValues()
        merged["packs-summary"] = packsLine
        merged["originals-summary"] = originalsLine
        merged["storage-usage"] = usage
        settingsSections = SettingsCatalog.deviceSections(values: merged)
        SettingsStore.shared.mergeInto(sections: &settingsSections)
        patchInfo("library", "packs-summary", packsLine)
        patchInfo("library", "originals-summary", originalsLine)
        patchInfo("library", "storage-usage", usage)
    }

    private func patchInfo(_ sectionId: String, _ itemId: String, _ description: String) {
        guard let sectionIndex = settingsSections.firstIndex(where: { $0.id == sectionId }),
              let itemIndex = settingsSections[sectionIndex].items.firstIndex(where: { $0.id == itemId })
        else { return }
        settingsSections[sectionIndex].items[itemIndex].description = description
    }

    private func storageSummaryLine() -> String {
        let packBytes = games.filter { !$0.isOriginalDump }.count
        let dumpBytes = games.filter(\.isOriginalDump).count
        return "\(packBytes) packs · \(dumpBytes) originals in library"
    }

    func enqueueBuild(_ gameId: String) {
        #if os(macOS)
        BuildRunner.shared.enqueue(gameId: gameId)
        #else
        toast = "Building on device is not available on iOS yet."
        #endif
    }

    func markReady(_ gameId: String) {
        guard let index = games.firstIndex(where: { $0.id == gameId }) else { return }
        games[index].ready = true
        games[index].building = false
        games[index].queued = false
        games[index].status = "Ready"
        games[index].buildPercent = 100
        games[index].buildDetail = ""
        if buildNow?.gameId == gameId { buildNow = nil }
    }
}
