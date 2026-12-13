// GENERATED FILE — do not edit.
// Source: shared/ui/kit.json
// Regenerate: python3 tools/regen_ui_kit.py
//
// Token + label catalog shared with Android UiKit.java.
import Foundation
import SwiftUI

enum UiKit {
    static let version = 1

    enum Space {
        static let s1: CGFloat = 4.0
        static let s2: CGFloat = 8.0
        static let s3: CGFloat = 12.0
        static let s4: CGFloat = 16.0
        static let s5: CGFloat = 20.0
        static let s6: CGFloat = 24.0
        static let s8: CGFloat = 32.0
        static let gap: CGFloat = 12.0
        static let sectionGap: CGFloat = 24.0
        static let controlMin: CGFloat = 48.0
        static let toolbarMin: CGFloat = 56.0
        static let cardPad: CGFloat = 18.0
        static let listCardPad: CGFloat = 6.0
        static let pageSideNarrow: CGFloat = 16.0
        static let pageSide: CGFloat = 20.0
    }

    enum TypeSize {
        static let title = Font.system(size: 24.0, weight: .semibold)
        static let heading = Font.system(size: 18.0, weight: .semibold)
        static let body = Font.system(size: 15.0, weight: .regular)
        static let small = Font.system(size: 13.0, weight: .regular)
        static let caption = Font.system(size: 11.0, weight: .medium)
        static let button = Font.system(size: 15.0, weight: .semibold)
        static let section = Font.system(size: 12.0, weight: .semibold)
    }

    enum Radius {
        static let card: CGFloat = 20.0
        static let list: CGFloat = 20.0
        static let control: CGFloat = 14.0
        static let action: CGFloat = 16.0
        static let tile: CGFloat = 16.0
        static let chip: CGFloat = 999.0
    }

    enum Classic {
        enum Light {
            static let bg = Color(hex: 0xEEF2F0)
            static let card = Color(hex: 0xF7F9F8)
            static let stroke = Color(hex: 0xD5DDD8)
            static let tint = Color(hex: 0xFFE0D0)
            static let primary = Color(hex: 0xFF6B35)
            static let primaryDeep = Color(hex: 0xE04E1C)
            static let onPrimary = Color(hex: 0x1A100C)
            static let text = Color(hex: 0x14110F)
            static let muted = Color(hex: 0x5C6B63)
            static let accent = Color(hex: 0xE04E1C)
            static let leaf = Color(hex: 0x2F6B4F)
            static let onLeaf = Color(hex: 0xEEF2F0)
            static let danger = Color(hex: 0xB83A12)
            static let dangerTint = Color(hex: 0xFDE3D8)
            static let warnTint = Color(hex: 0xFFE8D6)
        }
        enum Dark {
            static let bg = Color(hex: 0x121614)
            static let card = Color(hex: 0x1C221F)
            static let stroke = Color(hex: 0x2A332E)
            static let tint = Color(hex: 0x3A2A22)
            static let primary = Color(hex: 0xFF6B35)
            static let primaryDeep = Color(hex: 0xE04E1C)
            static let onPrimary = Color(hex: 0x1A100C)
            static let text = Color(hex: 0xF5F1EA)
            static let muted = Color(hex: 0xA89A8C)
            static let accent = Color(hex: 0xFF6B35)
            static let leaf = Color(hex: 0x7FC79A)
            static let onLeaf = Color(hex: 0x10241A)
            static let danger = Color(hex: 0xFF9670)
            static let dangerTint = Color(hex: 0x3D2016)
            static let warnTint = Color(hex: 0x3F2A18)
        }
    }

    enum Chrome {
        static let appName = "Apricot Native"
        static let settingsTitle = "Settings"
        static let buildsTitle = "Builds"
        static let librarySearchHint = "Search library"
        static let settingsSearchHint = "Search settings"
        static let play = "Play"
        static let build = "Build"
        static let building = "Building…"
        static let saves = "Saves"
        static let files = "Files"
        static let openBuilds = "Open Builds"
        static let areas = "Areas"
        static let running = "Running"
        static let upNext = "Up next"
        static let choosePacksFolder = "Choose packs folder"
        static let setupLibraryTitle = "Set up your library"
        static let setupLibraryBody = "Choose a packs folder for settled titles, or an originals folder for dumps to Build."
        static let noMatchesTitle = "No matches"
        static let noMatchesBody = "Try another search or filter."
    }

    struct LibraryFilter: Identifiable, Hashable {
        let id: String
        let label: String
        let index: Int
    }

    static let libraryFilters: [LibraryFilter] = [
        .init(id: "all", label: "All", index: 0),
        .init(id: "ready", label: "Ready", index: 1),
        .init(id: "buildNeeded", label: "Build needed", index: 2),
    ]

    struct HomeView: Identifiable, Hashable {
        let id: String
        let label: String
        let icon: String
        let sf: String
    }

    static let homeViews: [HomeView] = [
        .init(id: "grid", label: "Grid", icon: "library", sf: "square.grid.2x2"),
        .init(id: "row", label: "Row", icon: "screen-landscape", sf: "rectangle.split.3x1"),
        .init(id: "compact", label: "Compact", icon: "list", sf: "list.bullet"),
        .init(id: "carousel", label: "Carousel", icon: "display", sf: "rectangle.on.rectangle.angled"),
        .init(id: "covers", label: "Covers", icon: "picture", sf: "photo"),
    ]

    struct BuildsTab: Identifiable, Hashable {
        let id: String
        let label: String
        let index: Int
    }

    static let buildsTabs: [BuildsTab] = [
        .init(id: "now", label: "Now", index: 0),
        .init(id: "history", label: "History", index: 1),
    ]

    struct SettingsSectionMeta: Identifiable, Hashable {
        let id: String
        let title: String
        let summary: String
        let icon: String
        let sf: String
    }

    static let settingsSections: [SettingsSectionMeta] = [
        .init(id: "library", title: "Library & storage", summary: "Manage your library, folders, and storage.", icon: "library", sf: "books.vertical"),
        .init(id: "display", title: "Screen & display", summary: "Orientation, aspect, resolution, and secondary display.", icon: "display", sf: "rectangle.split.2x1"),
        .init(id: "performance", title: "Performance", summary: "Frame rate, power, and graphics backend.", icon: "gauge", sf: "gauge.with.dots.needle.67percent"),
        .init(id: "advanced", title: "Advanced", summary: "Experimental GPU and host toggles.", icon: "settings", sf: "gearshape.2"),
        .init(id: "controls", title: "Controls", summary: "Input, sticks, and controller mapping.", icon: "controller", sf: "gamecontroller"),
        .init(id: "amiibo", title: "NFC & Amiibo", summary: "Choose whether games can use Amiibo tags.", icon: "game", sf: "wave.3.right"),
        .init(id: "system", title: "3DS system", summary: "Language, region, console name, and keys.", icon: "console", sf: "desktopcomputer"),
        .init(id: "app", title: "App", summary: "Theme, home view, haptics, and updates.", icon: "settings", sf: "app.badge"),
        .init(id: "help", title: "Help", summary: "Shortcuts, readiness, and diagnostics.", icon: "info", sf: "questionmark.circle"),
        .init(id: "about", title: "About", summary: "Versions and credits.", icon: "apricot", sf: "info.circle"),
    ]

    struct GameAreaMeta: Identifiable, Hashable {
        let id: String
        let title: String
        let line: String
        let icon: String
        let sf: String
        let quiet: Bool
    }

    static let gameAreas: [GameAreaMeta] = [
        .init(id: "graphics", title: "Graphics", line: "How the game is drawn and how fast it runs.", icon: "picture", sf: "photo", quiet: false),
        .init(id: "profile-options", title: "Game options", line: "The game's profile and per-game overrides.", icon: "game", sf: "gamecontroller", quiet: false),
        .init(id: "controls", title: "Controls", line: "Touch controls and game input options.", icon: "controller", sf: "circle.grid.cross", quiet: false),
        .init(id: "amiibo", title: "NFC & Amiibo", line: "Amiibo support and per-game NFC access.", icon: "game", sf: "wave.3.right", quiet: false),
        .init(id: "saves", title: "Saves", line: "Back up, import, restore, or clear this game's save.", icon: "saves", sf: "externaldrive", quiet: false),
        .init(id: "build", title: "Build", line: "Build, update, inspect, or clear the compiled pack.", icon: "build", sf: "hammer", quiet: false),
        .init(id: "files", title: "Files", line: "Game, pack, save, and build folders and file actions.", icon: "storage", sf: "folder", quiet: false),
        .init(id: "help", title: "Help", line: "Logs, diagnostics, and game details.", icon: "info", sf: "info.circle", quiet: false),
        .init(id: "advanced", title: "Advanced", line: "Per-game overrides for testing and troubleshooting.", icon: "settings", sf: "gearshape.2", quiet: true),
    ]

    enum Icon {
        static let library = (android: "library", sf: "books.vertical")
        static let display = (android: "display", sf: "rectangle.split.2x1")
        static let gauge = (android: "gauge", sf: "gauge.with.dots.needle.67percent")
        static let settings = (android: "settings", sf: "gearshape")
        static let controller = (android: "controller", sf: "gamecontroller")
        static let console = (android: "console", sf: "desktopcomputer")
        static let info = (android: "info", sf: "info.circle")
        static let apricot = (android: "apricot", sf: "leaf.fill")
        static let build = (android: "build", sf: "hammer")
        static let saves = (android: "saves", sf: "externaldrive")
        static let storage = (android: "storage", sf: "folder")
        static let picture = (android: "picture", sf: "photo")
        static let game = (android: "game", sf: "gamecontroller")
        static let search = (android: "search", sf: "magnifyingglass")
        static let trash = (android: "trash", sf: "trash")
        static let folder = (android: "folder", sf: "folder")
        static let play = (android: "play", sf: "play.fill")
        static let back = (android: "undo", sf: "chevron.left")
    }

    enum Breakpoint {
        static let settingsWideDp: CGFloat = 600.0
        static let settingsSidebarDp: CGFloat = 196.0
        static let homePhoneDockSmallestWidthDp: CGFloat = 600.0
        static let homeSplitMinWidthDp: CGFloat = 840.0
        static let homeSplitMinHeightDp: CGFloat = 560.0
        static let narrowPageSideDp: CGFloat = 360.0
    }

    enum ButtonKind: String, CaseIterable, Identifiable {
        case primary
        case tonal
        case soft
        case danger
        case quiet
        var id: String { rawValue }
    }

    enum Component: String, CaseIterable, Identifiable {
        case page
        case card
        case listCard
        case button
        case chip
        case section
        case settingRow
        case header
        case searchField
        case toolbarIcon
        case emptyState
        case coverCell
        case divider
        var id: String { rawValue }
        var javaName: String {
            switch self {
            case .page: return "page"
            case .card: return "card"
            case .listCard: return "listCard"
            case .button: return "button"
            case .chip: return "chip"
            case .section: return "section"
            case .settingRow: return "setting row (SettingsPage)"
            case .header: return "header"
            case .searchField: return "searchField"
            case .toolbarIcon: return "icon button"
            case .emptyState: return "empty card (LibraryPage)"
            case .coverCell: return "cover tile (LibraryPage)"
            case .divider: return "divider"
            }
        }
        var swiftName: String {
            switch self {
            case .page: return "ANPage"
            case .card: return "ANCard"
            case .listCard: return "ANCard"
            case .button: return "ANButton"
            case .chip: return "ANChip"
            case .section: return "ANSectionLabel"
            case .settingRow: return "ANSettingRow"
            case .header: return "navigationTitle / toolbar"
            case .searchField: return "TextField in bordered control"
            case .toolbarIcon: return "ANToolbarIcon"
            case .emptyState: return "ANEmptyState"
            case .coverCell: return "CoverCell"
            case .divider: return "Divider"
            }
        }
    }
}
