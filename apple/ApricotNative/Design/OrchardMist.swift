import SwiftUI

/// Orchard Mist + PocketUi layout tokens — mirrors Android via generated `UiKit`
/// (`shared/ui/kit.json` → `tools/regen_ui_kit.py`).
enum OrchardMist {
    static let primary = UiKit.Classic.Light.primary
    static let primaryDeep = UiKit.Classic.Light.primaryDeep
    static let onPrimary = UiKit.Classic.Light.onPrimary

    static func background(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? UiKit.Classic.Dark.bg : UiKit.Classic.Light.bg
    }

    static func card(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? UiKit.Classic.Dark.card : UiKit.Classic.Light.card
    }

    static func stroke(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? UiKit.Classic.Dark.stroke : UiKit.Classic.Light.stroke
    }

    static func tint(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? UiKit.Classic.Dark.tint : UiKit.Classic.Light.tint
    }

    static func text(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? UiKit.Classic.Dark.text : UiKit.Classic.Light.text
    }

    static func muted(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? UiKit.Classic.Dark.muted : UiKit.Classic.Light.muted
    }

    static func accent(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? UiKit.Classic.Dark.accent : UiKit.Classic.Light.accent
    }

    static func leaf(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? UiKit.Classic.Dark.leaf : UiKit.Classic.Light.leaf
    }

    static func danger(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? UiKit.Classic.Dark.danger : UiKit.Classic.Light.danger
    }
}

extension Color {
    init(hex: UInt32, alpha: Double = 1) {
        let r = Double((hex >> 16) & 0xFF) / 255
        let g = Double((hex >> 8) & 0xFF) / 255
        let b = Double(hex & 0xFF) / 255
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }
}

enum ANSpace {
    static let s1 = UiKit.Space.s1
    static let s2 = UiKit.Space.s2
    static let s3 = UiKit.Space.s3
    static let s4 = UiKit.Space.s4
    static let s5 = UiKit.Space.s5
    static let s6 = UiKit.Space.s6
    static let s8 = UiKit.Space.s8
    static let gap = UiKit.Space.gap
    static let sectionGap = UiKit.Space.sectionGap
    static let controlMin = UiKit.Space.controlMin
    static let radiusCard = UiKit.Radius.card
    static let radiusControl = UiKit.Radius.control
    static let radiusAction = UiKit.Radius.action
    static let radiusTile = UiKit.Radius.tile
    static let radiusChip = UiKit.Radius.chip
}

enum ANType {
    static let title = UiKit.TypeSize.title
    static let heading = UiKit.TypeSize.heading
    static let body = UiKit.TypeSize.body
    static let small = UiKit.TypeSize.small
    static let caption = UiKit.TypeSize.caption
    static let button = UiKit.TypeSize.button
    static let section = UiKit.TypeSize.section
}

/// Mirrors Android `SettingsShell` modes. Thresholds come from
/// `UiKit.Breakpoint.settingsWideDp` (600), same as `SettingsShell.WIDE_DP`.
///
/// Android’s `smallestWidthDp` is a **device** trait (phones stay ~360–411 even
/// in landscape). Using `min(windowWidth, windowHeight)` on macOS wrongly
/// classifies every normal desktop window as a tablet hub. On Apple:
/// - macOS: wide → fixed sidebar; narrow → page + sheet (no hub tiles).
/// - iOS: same three-way split as Android (hub / sidebar / page).
enum SettingsShellMode: Equatable {
    case hub
    case sidebar
    case page

    static func resolve(width: CGFloat, height: CGFloat) -> SettingsShellMode {
        let wide = UiKit.Breakpoint.settingsWideDp
        #if os(macOS)
        // Desktop: always-visible sidebar when wide; sheet of sections when not.
        return width >= wide ? .sidebar : .page
        #else
        // Match Android SettingsShell.mode(true, smallestWidthDp, widthDp).
        let smallest = min(width, height)
        if smallest >= wide { return .hub }
        if width >= wide { return .sidebar }
        return .page
        #endif
    }
}

/// Mirrors Android `HomeViews` — ids/labels from `UiKit.homeViews`.
enum LibraryViewMode: String, CaseIterable, Identifiable {
    case grid, row, compact, carousel, covers

    var id: String { rawValue }

    var label: String {
        UiKit.homeViews.first { $0.id == rawValue }?.label ?? rawValue
    }

    var systemImage: String {
        UiKit.homeViews.first { $0.id == rawValue }?.sf ?? "square.grid.2x2"
    }

    var isShelf: Bool { self == .row || self == .carousel }
}
