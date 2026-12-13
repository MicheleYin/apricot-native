import Foundation

/// Device settings hub built from `shared/ui/settings.json`
/// (`SettingsCatalogData` via `tools/regen_settings_catalog.py`).
/// Blurbs resolve through `CopyCatalog` (from `frontend/src/copy.rs`).
enum SettingsCatalog {
    static func deviceSections(
        vulkanAvailable: Bool = true,
        values: [String: String] = [:]
    ) -> [SettingsSection] {
        SettingsCatalogData.sections.compactMap { section in
            let items = expand(section: section, vulkanAvailable: vulkanAvailable, values: values)
            guard !items.isEmpty else { return nil }
            let meta = UiKit.settingsSections.first { $0.id == section.id }
            let summary: String = {
                if let key = section.summaryCopy {
                    return CopyCatalog.get(key)
                }
                if !section.summary.isEmpty { return section.summary }
                return meta?.summary ?? ""
            }()
            return SettingsSection(
                id: section.id,
                title: meta?.title ?? section.title,
                summary: summary,
                systemImage: meta?.sf ?? "gearshape",
                items: items
            )
        }
    }

    private static func expand(
        section: SettingsCatalogData.Section,
        vulkanAvailable: Bool,
        values: [String: String]
    ) -> [SettingsItem] {
        var out: [SettingsItem] = []
        let smoothOn = values["smooth_experience"] == "true"
        for item in section.items {
            if !item.platforms.contains("apple") { continue }
            if item.whenFlags.contains("vulkan"), !vulkanAvailable { continue }
            if item.whenFlags.contains("smoothOn"), !smoothOn { continue }
            if item.whenFlags.contains("gpuDriversMany") { continue }

            if item.kind == .expand {
                if item.expand == "advanced" {
                    for key in SettingsCatalogData.advancedKeys {
                        let label = SettingsCatalogData.advancedLabels[key] ?? key
                        let choices: [SettingsChoice]
                        if key == "frame_skip" {
                            choices = [
                                .init(label: "Off", value: "0"),
                                .init(label: "Up to 1", value: "1"),
                                .init(label: "Up to 2", value: "2"),
                                .init(label: "Up to 3", value: "3"),
                            ]
                        } else {
                            choices = onOff
                        }
                        let defaultValue = (key == "new3ds" || key == "third_core") ? "true" : "false"
                        out.append(.init(
                            id: "advanced:\(key)",
                            title: label,
                            description: CopyCatalog.advanced(key),
                            kind: .setting,
                            value: values["advanced:\(key)"] ?? defaultValue,
                            choices: choices,
                            systemImage: "gearshape.2"
                        ))
                    }
                } else if item.expand == "faceButtons" {
                    for name in SettingsCatalogData.faceButtons {
                        out.append(.init(
                            id: "button:\(name)",
                            title: "3DS \(name)",
                            description: "Default handheld mapping for the 3DS \(name) button. Individual games can override it.",
                            kind: .setting,
                            value: values["button:\(name)"] ?? "default",
                            choices: faceButtonChoices,
                            systemImage: "circle.grid.cross"
                        ))
                    }
                }
                continue
            }

            let kind: SettingsItemKind = {
                switch item.kind {
                case .action: return .action
                case .info: return .info
                case .subsection: return .subsection
                case .setting: return .setting
                case .expand: return .info
                }
            }()
            let description: String = {
                if kind == .info, let live = values[item.id], !live.isEmpty {
                    return live
                }
                if let key = item.copyKey { return CopyCatalog.get(key) }
                if !item.description.isEmpty { return item.description }
                return ""
            }()
            var choices = item.choices.map { SettingsChoice(label: $0.label, value: $0.value) }
            if item.id == "library_view" {
                choices = UiKit.homeViews.map { SettingsChoice(label: $0.label, value: $0.id) }
            }
            let value = item.valueKey.flatMap { values[$0] }
                ?? choices.first?.value
                ?? ""
            out.append(.init(
                id: item.id,
                title: item.title,
                description: description,
                kind: kind,
                value: value,
                choices: choices,
                systemImage: icon(for: item.id, sectionId: section.id)
            ))
        }
        return out
    }

    private static func icon(for itemId: String, sectionId: String) -> String {
        if let meta = UiKit.settingsSections.first(where: { $0.id == sectionId }) {
            return meta.sf
        }
        return "gearshape"
    }

    private static var onOff: [SettingsChoice] {
        [.init(label: "On", value: "true"), .init(label: "Off", value: "false")]
    }

    private static var faceButtonChoices: [SettingsChoice] {
        [
            .init(label: "Default", value: "default"),
            .init(label: "A", value: "A"),
            .init(label: "B", value: "B"),
            .init(label: "X", value: "X"),
            .init(label: "Y", value: "Y"),
            .init(label: "L", value: "L"),
            .init(label: "R", value: "R"),
            .init(label: "L2 / ZL", value: "L2"),
            .init(label: "R2 / ZR", value: "R2"),
            .init(label: "Select", value: "Select"),
            .init(label: "Start", value: "Start"),
            .init(label: "Off", value: "Off"),
        ]
    }
}
