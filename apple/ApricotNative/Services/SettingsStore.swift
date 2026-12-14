import Foundation

/// Persists device settings for the SwiftUI hub and writes
/// `settings.toml` the macOS host loads (`POCKET_NATIVE_CONFIG`).
@MainActor
final class SettingsStore {
    static let shared = SettingsStore()

    private let defaultsKey = "apricot.deviceSettings"
    private var values: [String: String] = [:]

    /// Config directory the host reads when `POCKET_NATIVE_CONFIG` is set.
    var configDirectory: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? URL(fileURLWithPath: NSHomeDirectory()).appendingPathComponent("Library/Application Support")
        return base.appendingPathComponent("Apricot Native/config", isDirectory: true)
    }

    var settingsTomlURL: URL {
        configDirectory.appendingPathComponent("settings.toml")
    }

    init() {
        if let stored = UserDefaults.standard.dictionary(forKey: defaultsKey) as? [String: String] {
            values = stored
        }
        // Seed from an existing TOML when present.
        if values.isEmpty, let text = try? String(contentsOf: settingsTomlURL, encoding: .utf8) {
            values = Self.parseSimpleToml(text)
        }
        persist()
    }

    func allValues() -> [String: String] { values }

    func value(for key: String) -> String? { values[key] }

    func set(_ key: String, value: String) {
        values[key] = value
        persist()
    }

    func mergeInto(sections: inout [SettingsSection]) {
        for s in sections.indices {
            for i in sections[s].items.indices {
                let id = sections[s].items[i].id
                if let stored = values[id] {
                    sections[s].items[i].value = stored
                }
            }
        }
    }

    func persist() {
        UserDefaults.standard.set(values, forKey: defaultsKey)
        writeToml()
    }

    /// Environment overrides applied when spawning the play host.
    func playEnvironment() -> [String: String] {
        var env: [String: String] = [
            "POCKET_NATIVE_CONFIG": configDirectory.path,
        ]
        if let cap = values["frame_cap"] {
            env["ZAKURO_FPS_CAP"] = cap
        }
        if values["show_performance"] == "true" {
            env["ZAKURO_PERF"] = "1"
        }
        return env
    }

    private func writeToml() {
        let fm = FileManager.default
        try? fm.createDirectory(at: configDirectory, withIntermediateDirectories: true)
        let text = renderToml()
        try? text.write(to: settingsTomlURL, atomically: true, encoding: .utf8)
    }

    private func renderToml() -> String {
        func bool(_ key: String, fallback: Bool) -> String {
            if let v = values[key] { return v == "true" ? "true" : "false" }
            return fallback ? "true" : "false"
        }
        func num(_ key: String, fallback: String) -> String {
            values[key] ?? fallback
        }
        func str(_ key: String, fallback: String) -> String {
            let raw = values[key] ?? fallback
            return "\"\(raw.replacingOccurrences(of: "\"", with: "\\\""))\""
        }
        // Enum-ish catalog values already match Rust variant names where possible.
        func enu(_ key: String, fallback: String) -> String {
            str(key, fallback: fallback)
        }

        let resolution = num("resolution", fallback: "2.0")
        let frameCap = num("frame_cap", fallback: "60")
        let interpolate = num("interpolate_to", fallback: "0")
        let gyro = num("gyro_sensitivity", fallback: "100")

        let swapped = values["swapped"] == "true" ? "true" : "false"
        let menuBottom = (values["paused-menu-screen"] == "true" || values["menu_bottom_screen"] == "true") ? "true" : "false"
        let secondary: String = {
            switch values["screens"] ?? values["secondary_display"] ?? "bottom" {
            case "off", "Off": return "\"Off\""
            case "top", "Top": return "\"Top\""
            default: return "\"Bottom\""
            }
        }()
        let rotation: String = {
            switch values["orientation"] ?? values["rotation"] ?? "Auto" {
            case "clockwise", "Clockwise": return "\"Clockwise\""
            case "counter_clockwise", "CounterClockwise": return "\"CounterClockwise\""
            case "off", "Off": return "\"Off\""
            default: return "\"Auto\""
            }
        }()
        let languageLine: String = {
            let raw = values["language"] ?? "default"
            if raw == "default" || raw.isEmpty { return "" }
            return "language = \(raw)\n"
        }()
        let regionLine: String = {
            let raw = values["region"] ?? "default"
            if raw == "default" || raw.isEmpty { return "" }
            return "region = \(raw)\n"
        }()
        let consoleName = str("name", fallback: "Player")
        let advancedBlock = renderAdvancedTable()

        return """
        layout = "BigTop"
        swapped = \(swapped)
        smooth = \(bool("smooth", fallback: true))
        gpu_backend = \(enu("gpu_backend", fallback: "auto"))
        stretched = \(enu("stretched", fallback: "Off"))
        secondary_display = \(secondary)
        aspect = \(enu("aspect", fallback: "Original"))
        resolution = \(resolution)
        interpolate_to = \(interpolate)
        show_fps = \(bool("show_fps", fallback: false))
        show_performance = \(bool("show_performance", fallback: false))
        show_clock = \(bool("show_clock", fallback: true))
        show_building = \(bool("show_building", fallback: true))
        show_saving = \(bool("show_saving", fallback: true))
        smooth_experience = \(bool("smooth_experience", fallback: false))
        smooth_start_log = \(bool("smooth_start_log", fallback: true))
        smooth_warm = \(bool("smooth_warm", fallback: true))
        smooth_skip = \(bool("smooth_skip", fallback: true))
        menu_bottom_screen = \(menuBottom)
        rotation = \(rotation)
        frame_cap = \(frameCap)
        power = \(enu("power", fallback: "Performance"))
        touch_speed = \(enu("touch_speed", fallback: "Normal"))
        cursor = \(enu("cursor", fallback: "Auto"))
        buttons = \(enu("buttons", fallback: "Nintendo"))
        left_stick = \(enu("left_stick", fallback: "CirclePad"))
        dpad = \(enu("dpad", fallback: "Dpad"))
        right_stick = \(enu("right_stick", fallback: "CStick"))
        reverse_tilt_x = \(bool("reverse_tilt_x", fallback: false))
        reverse_tilt_y = \(bool("reverse_tilt_y", fallback: false))
        motion_enabled = \(bool("motion_enabled", fallback: true))
        camera_enabled = \(bool("camera_enabled", fallback: true))
        microphone_enabled = \(bool("microphone_enabled", fallback: true))
        amiibo_enabled = \(bool("amiibo_enabled", fallback: true))
        gyro_sensitivity = \(gyro)
        touch_controls = false
        name = \(consoleName)
        \(languageLine)\(regionLine)\(advancedBlock)
        """
    }

    /// Writes `[advanced]` when any `advanced:*` catalog value differs from
    /// built-in defaults (Android `advanced_override`).
    private func renderAdvancedTable() -> String {
        var lines: [String] = []
        var anyOverride = false
        for item in GameSettingsStore.advancedDefaults {
            let key = "advanced:\(item.id)"
            let stored = values[key] ?? values[item.id]
            let value = stored ?? item.strongDefault
            if stored != nil { anyOverride = true }
            if value == "true" || value == "false" || Double(value) != nil {
                lines.append("\(item.id) = \(value)")
            } else {
                lines.append("\(item.id) = \"\(value)\"")
            }
        }
        guard anyOverride || values["advanced_override"] == "true" else { return "" }
        return "\n[advanced]\n" + lines.joined(separator: "\n") + "\n"
    }

    private static func parseSimpleToml(_ text: String) -> [String: String] {
        var out: [String: String] = [:]
        for line in text.split(whereSeparator: \.isNewline) {
            let raw = String(line).trimmingCharacters(in: .whitespaces)
            guard !raw.isEmpty, !raw.hasPrefix("#"), let eq = raw.firstIndex(of: "=") else { continue }
            let key = String(raw[..<eq]).trimmingCharacters(in: .whitespaces)
            var value = String(raw[raw.index(after: eq)...]).trimmingCharacters(in: .whitespaces)
            if value.hasPrefix("\""), value.hasSuffix("\""), value.count >= 2 {
                value = String(value.dropFirst().dropLast())
            }
            out[key] = value
        }
        // Map TOML keys onto catalog ids where they differ.
        if let r = out["resolution"] { out["resolution"] = r }
        if let f = out["frame_cap"] { out["frame_cap"] = f }
        if let s = out["show_performance"] { out["show_performance"] = s }
        if let s = out["smooth"] { out["smooth"] = s }
        return out
    }
}
