import Foundation

enum BuildInfo {
    static let cargo = "0.8.19"
    static let pocketNativeBase = "0.6.6"
    static let zakuroEngine = cargo
    static let recompiler = cargo
    static let releasesRepo = "MicheleYin/apricot-native"
}

struct GameItem: Identifiable, Hashable {
    let id: String
    var title: String
    var status: String
    var ready: Bool
    var building: Bool
    var queued: Bool
    var buildPercent: Int
    var buildDetail: String
    var queuePlace: Int
    var lastPlayed: Date?
    var playTimeSeconds: TimeInterval
    var fileSize: String
    var location: String
    var isOriginalDump: Bool
    var accentHue: Double
    /// Pack folder or `game.3ds` path when known (phase 2 scan fills this).
    var playPath: String?
    /// Optional pack `icon.png` path.
    var iconPath: String?

    var playedLabel: String {
        guard let lastPlayed else { return "Not played" }
        let days = Calendar.current.dateComponents([.day], from: lastPlayed.startOfDay, to: Date().startOfDay).day ?? 0
        if days <= 0 { return "Played today" }
        if days == 1 { return "Played yesterday" }
        if days < 7 { return "Played \(days) days ago" }
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        return "Played on \(formatter.string(from: lastPlayed))"
    }
}

struct GameArea: Identifiable, Hashable {
    let id: String
    let title: String
    let systemImage: String
    let line: String
    let quiet: Bool

    /// From `shared/ui/kit.json` via generated `UiKit.gameAreas`.
    static let all: [GameArea] = UiKit.gameAreas.map {
        GameArea(id: $0.id, title: $0.title, systemImage: $0.sf, line: $0.line, quiet: $0.quiet)
    }
}

enum LibraryFilter: Int, CaseIterable, Identifiable {
    case all = 0
    case ready
    case buildNeeded

    var id: Int { rawValue }

    var label: String {
        UiKit.libraryFilters.first { $0.index == rawValue }?.label ?? "All"
    }
}

struct SettingsChoice: Hashable {
    let label: String
    let value: String
}

enum SettingsItemKind: Hashable {
    case info
    case action
    case setting
    case subsection
}

struct SettingsItem: Identifiable, Hashable {
    let id: String
    let title: String
    var description: String
    var kind: SettingsItemKind
    var value: String
    var choices: [SettingsChoice]
    var systemImage: String
}

struct SettingsSection: Identifiable, Hashable {
    let id: String
    let title: String
    let summary: String
    let systemImage: String
    var items: [SettingsItem]
}

struct BuildWaiting: Identifiable, Hashable {
    let id: String
    let title: String
    let place: Int
}

struct BuildNow: Hashable {
    var gameId: String
    var title: String
    var percent: Int
    var detail: String
    var eta: String
    var steps: [String]
    var activeStep: Int
}

struct BuildHistoryRecord: Identifiable, Hashable {
    let id: String
    let title: String
    let outcome: String
    let finishedAt: Date
}

private extension Date {
    var startOfDay: Date {
        Calendar.current.startOfDay(for: self)
    }
}
