import Foundation

enum AppRoute: Hashable {
    case game(String)
    case gameArea(gameId: String, areaId: String)
    case builds
    case settings
    case settingsSection(String)
}

enum BuildsTab: Int, CaseIterable, Identifiable {
    case now = 0
    case history = 1

    var id: Int { rawValue }

    var label: String {
        UiKit.buildsTabs.first { $0.index == rawValue }?.label ?? "Now"
    }
}
