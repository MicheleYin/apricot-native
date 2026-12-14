import Foundation

/// Per-game `data/settings.toml` with Android-style Default vs override.
/// Absent keys inherit global `SettingsStore` / host defaults.
@MainActor
final class GameSettingsStore {
    static let shared = GameSettingsStore()

    struct Row: Identifiable, Hashable {
        let id: String
        let title: String
        let section: String
        var value: String
        var followsDefault: Bool
        let choices: [SettingsChoice]
        let isBool: Bool
    }

    /// Built-in advanced defaults matching Rust `Advanced::default()` on a strong Mac.
    static let advancedDefaults: [(id: String, title: String, isBool: Bool, strongDefault: String)] = [
        ("skip_bottom", "Bottom screen skipping", true, "false"),
        ("skip_right_eye", "Skip the right eye", true, "true"),
        ("frame_skip", "Frame skip", false, "3"),
        ("shown_only", "Draw only shown frames", true, "false"),
        ("fast", "Speed hacks", true, "true"),
        ("quick_checks", "Quick surface checks", true, "false"),
        ("half_precision", "Half-precision color", true, "false"),
        ("plain_math", "Fast vertex math", true, "false"),
        ("tile_copies", "Depth tiles on the GPU", true, "true"),
        ("gpu_clears", "Clears on the GPU", true, "true"),
        ("gpu_arrays", "Vertex arrays on the GPU", true, "true"),
        ("trust_meshes", "Trust cached meshes", true, "false"),
        ("trust_textures", "Trust cached textures", true, "false"),
        ("small_cache", "Small texture cache", true, "false"),
        ("cull", "Hide scenery out of view", true, "true"),
        ("gpu_drawing", "GPU renderer", true, "true"),
        ("gpu_vertices", "GPU vertex shading", true, "true"),
        ("gpu_transfers", "GPU display transfers", true, "true"),
        ("gpu_texture_copies", "GPU drawn texture copies", true, "true"),
        ("in_place", "Drawn textures in place", true, "true"),
        ("past_drawing", "Textures past a drawing", true, "true"),
        ("etc1", "Compressed textures", true, "true"),
        ("etc1a4", "Compressed alpha textures", true, "true"),
        ("generic_shaders", "Generic shaders", true, "false"),
        ("generic_lighting", "Generic lighting", true, "false"),
        ("draw_ranges", "Vertex ranges", true, "true"),
        ("gpu_thread", "GPU thread", true, "true"),
        ("realtime_gpu", "Real-time GPU", true, "false"),
        ("recompiled", "Recompiled CPU", true, "true"),
        ("exact_events", "Exact event timing", true, "false"),
        ("prewarm", "Shader prewarm", true, "true"),
        ("read_ahead", "ROM read-ahead", true, "true"),
        ("background_shaders", "Background shader compiling", true, "true"),
        ("stand_ins", "Shader stand-ins", true, "true"),
        ("separable_shaders", "Separable shaders", true, "false"),
        ("new3ds", "New 3DS mode", true, "true"),
        ("third_core", "New 3DS third core", true, "true"),
        ("second_core", "3DS second core", true, "true"),
    ]

    private var cache: [String: String] = [:]
    private var advanced: [String: String] = [:]
    private var path: URL?

    func load(packFolder: URL) {
        let file = packFolder.appendingPathComponent("data/settings.toml")
        path = file
        cache = [:]
        advanced = [:]
        guard let text = try? String(contentsOf: file, encoding: .utf8) else { return }
        parse(text)
    }

    func rows(for areaId: String, global: [String: String]) -> [Row] {
        switch areaId {
        case "graphics":
            return graphicsRows(global: global)
        case "profile-options":
            return optionsRows(global: global)
        case "controls":
            return controlsRows(global: global)
        case "amiibo":
            return amiiboRows(global: global)
        case "advanced":
            return advancedRows(global: global)
        default:
            return []
        }
    }

    func set(id: String, value: String, global: [String: String]) {
        if id.hasPrefix("advanced:") {
            let key = String(id.dropFirst("advanced:".count))
            if value == "default" {
                advanced.removeValue(forKey: key)
            } else {
                // Ensure an advanced table exists once any key is overridden.
                seedAdvancedDefaultsIfNeeded()
                advanced[key] = value
            }
            persist()
            return
        }
        if value == "default" {
            cache.removeValue(forKey: id)
        } else {
            cache[id] = value
        }
        _ = global // reserved for future global:* writes
        persist()
    }

    func resetCategory(_ areaId: String) {
        let keys: [String]
        switch areaId {
        case "graphics":
            keys = [
                "layout", "swapped", "aspect", "resolution", "smooth", "gpu_backend",
                "gpu_screen_transfer", "interpolate_to", "show_performance",
                "show_building", "show_saving", "frame_cap", "power",
            ]
        case "profile-options":
            keys = ["language", "region"]
        case "controls":
            keys = [
                "touch_speed", "cursor", "buttons_layout", "left_stick", "dpad",
                "right_stick", "camera_enabled", "microphone_enabled",
                "motion_enabled", "gyro_sensitivity",
            ]
        case "amiibo":
            keys = ["amiibo_enabled"]
        case "advanced":
            advanced.removeAll()
            persist()
            return
        default:
            return
        }
        for key in keys { cache.removeValue(forKey: key) }
        persist()
    }

    // MARK: - Rows

    private func graphicsRows(global: [String: String]) -> [Row] {
        [
            choiceRow(
                "gpu_backend", "Graphics backend", "Picture",
                global: global["gpu_backend"] ?? "auto",
                choices: [
                    ("Default (global)", "default"),
                    ("Auto", "auto"),
                    ("OpenGL ES", "gles"),
                    ("Vulkan", "vulkan"),
                ]
            ),
            choiceRow(
                "layout", "Screen layout", "Picture",
                global: global["layout"] ?? "BigTop",
                choices: [
                    ("Default", "default"),
                    ("Big top", "BigTop"),
                    ("Top only", "TopOnly"),
                    ("Side by side", "SideBySide"),
                    ("Original", "Original"),
                    ("Big beside", "BigBeside"),
                ]
            ),
            choiceRow(
                "aspect", "Aspect ratio", "Picture",
                global: global["aspect"] ?? "Original",
                choices: [
                    ("Default (global)", "default"),
                    ("Original", "Original"),
                    ("Integer scale", "Integer"),
                    ("4:3", "FourThree"),
                    ("16:10", "SixteenTen"),
                    ("16:9", "SixteenNine"),
                    ("Stretch to fill", "Stretch"),
                    ("Crop (4:3 middle)", "Crop"),
                ]
            ),
            choiceRow(
                "resolution", "Resolution", "Picture",
                global: global["resolution"] ?? "2.0",
                choices: [
                    ("Default (global)", "default"),
                    ("1×", "1.0"),
                    ("1.5×", "1.5"),
                    ("2×", "2.0"),
                    ("2.5×", "2.5"),
                    ("3×", "3.0"),
                    ("4×", "4.0"),
                ]
            ),
            boolRow("smooth", "Smooth scaling", "Picture", global: global["smooth"] ?? "true"),
            choiceRow(
                "frame_cap", "Frame cap", "Speed",
                global: global["frame_cap"] ?? "60",
                choices: [
                    ("Default (global)", "default"),
                    ("15", "15"), ("20", "20"), ("30", "30"),
                    ("40", "40"), ("45", "45"), ("60", "60"),
                    ("Uncapped", "0"),
                ]
            ),
            choiceRow(
                "power", "Power mode", "Speed",
                global: global["power"] ?? "Performance",
                choices: [
                    ("Default (global)", "default"),
                    ("Saver", "Saver"),
                    ("Balanced", "Balanced"),
                    ("Performance", "Performance"),
                ]
            ),
            boolRow(
                "show_performance", "Performance HUD", "Speed",
                global: global["show_performance"] ?? "false"
            ),
            boolRow(
                "show_building", "Building shaders notice", "Speed",
                global: global["show_building"] ?? "true"
            ),
            boolRow(
                "show_saving", "Saving notice", "Speed",
                global: global["show_saving"] ?? "true"
            ),
        ]
    }

    private func optionsRows(global: [String: String]) -> [Row] {
        [
            choiceRow(
                "language", "Language", "Profile",
                global: global["language"] ?? "default",
                choices: [
                    ("Default (global)", "default"),
                    ("Japanese", "0"), ("English", "1"), ("French", "2"),
                    ("German", "3"), ("Italian", "4"), ("Spanish", "5"),
                    ("Chinese (simplified)", "6"), ("Korean", "7"),
                    ("Dutch", "8"), ("Portuguese", "9"), ("Russian", "10"),
                    ("Chinese (traditional)", "11"),
                ]
            ),
            choiceRow(
                "region", "Region", "Profile",
                global: global["region"] ?? "default",
                choices: [
                    ("Default (global)", "default"),
                    ("Japan", "0"), ("USA", "1"), ("Europe", "2"),
                    ("Australia", "3"), ("China", "4"), ("Korea", "5"),
                    ("Taiwan", "6"),
                ]
            ),
        ]
    }

    private func controlsRows(global: [String: String]) -> [Row] {
        [
            choiceRow(
                "buttons_layout", "Face-button layout", "Controls",
                global: global["buttons"] ?? "Nintendo",
                choices: [
                    ("Default (global)", "default"),
                    ("Nintendo", "Nintendo"),
                    ("Xbox", "Xbox"),
                ]
            ),
            choiceRow(
                "left_stick", "Left stick", "Controls",
                global: global["left_stick"] ?? "CirclePad",
                choices: [
                    ("Default (global)", "default"),
                    ("Circle pad", "CirclePad"),
                    ("D-pad", "Dpad"),
                    ("Touch", "Touch"),
                ]
            ),
            choiceRow(
                "dpad", "D-pad", "Controls",
                global: global["dpad"] ?? "Dpad",
                choices: [
                    ("Default (global)", "default"),
                    ("D-pad", "Dpad"),
                    ("Circle pad", "CirclePad"),
                    ("Touch", "Touch"),
                ]
            ),
            choiceRow(
                "right_stick", "Right stick", "Controls",
                global: global["right_stick"] ?? "CStick",
                choices: [
                    ("Default (global)", "default"),
                    ("C-stick", "CStick"),
                    ("Touch cursor", "Cursor"),
                ]
            ),
            choiceRow(
                "cursor", "Touch cursor", "Controls",
                global: global["cursor"] ?? "Auto",
                choices: [
                    ("Default (global)", "default"),
                    ("Auto", "Auto"),
                    ("Shown", "Shown"),
                    ("Hidden", "Hidden"),
                ]
            ),
            boolRow(
                "motion_enabled", "Motion controls", "Controls",
                global: global["motion_enabled"] ?? "true"
            ),
            boolRow(
                "camera_enabled", "Camera", "Controls",
                global: global["camera_enabled"] ?? "true"
            ),
            boolRow(
                "microphone_enabled", "Microphone", "Controls",
                global: global["microphone_enabled"] ?? "true"
            ),
            choiceRow(
                "gyro_sensitivity", "Gyroscope sensitivity", "Controls",
                global: global["gyro_sensitivity"] ?? "100",
                choices: [
                    ("Default (global)", "default"),
                    ("50%", "50"), ("75%", "75"), ("100%", "100"),
                    ("125%", "125"), ("150%", "150"), ("200%", "200"),
                ]
            ),
        ]
    }

    private func amiiboRows(global: [String: String]) -> [Row] {
        [
            boolRow(
                "amiibo_enabled", "Amiibo", "NFC & Amiibo",
                global: global["amiibo_enabled"] ?? "true"
            ),
        ]
    }

    private func advancedRows(global: [String: String]) -> [Row] {
        Self.advancedDefaults.map { item in
            let globalValue = global["advanced:\(item.id)"]
                ?? global[item.id]
                ?? item.strongDefault
            if item.isBool {
                return boolRow(
                    "advanced:\(item.id)",
                    item.title,
                    "Advanced",
                    global: globalValue,
                    storageKey: item.id,
                    inAdvanced: true
                )
            }
            return choiceRow(
                "advanced:\(item.id)",
                item.title,
                "Advanced",
                global: globalValue,
                storageKey: item.id,
                inAdvanced: true,
                choices: [
                    ("Default", "default"),
                    ("0", "0"), ("1", "1"), ("2", "2"), ("3", "3"),
                    ("4", "4"), ("5", "5"), ("6", "6"), ("8", "8"),
                ]
            )
        }
    }

    // MARK: - Row helpers

    private func boolRow(
        _ id: String,
        _ title: String,
        _ section: String,
        global: String,
        storageKey: String? = nil,
        inAdvanced: Bool = false
    ) -> Row {
        let key = storageKey ?? id
        let stored = inAdvanced ? advanced[key] : cache[key]
        let follows = stored == nil
        let effective = stored ?? global
        return Row(
            id: id,
            title: title,
            section: section,
            value: follows ? "default" : effective,
            followsDefault: follows,
            choices: [
                SettingsChoice(label: "Default (\(global == "true" ? "On" : "Off"))", value: "default"),
                SettingsChoice(label: "On", value: "true"),
                SettingsChoice(label: "Off", value: "false"),
            ],
            isBool: true
        )
    }

    private func choiceRow(
        _ id: String,
        _ title: String,
        _ section: String,
        global: String,
        storageKey: String? = nil,
        inAdvanced: Bool = false,
        choices: [(String, String)]
    ) -> Row {
        let key = storageKey ?? id
        let stored = inAdvanced ? advanced[key] : cache[key]
        let follows = stored == nil
        let mapped = choices.map { SettingsChoice(label: $0.0, value: $0.1) }
        return Row(
            id: id,
            title: title,
            section: section,
            value: follows ? "default" : (stored ?? global),
            followsDefault: follows,
            choices: mapped,
            isBool: false
        )
    }

    // MARK: - Persist

    private func seedAdvancedDefaultsIfNeeded() {
        guard advanced.isEmpty else { return }
        for item in Self.advancedDefaults {
            advanced[item.id] = item.strongDefault
        }
    }

    private func persist() {
        guard let path else { return }
        let dir = path.deletingLastPathComponent()
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let text = renderToml()
        try? text.write(to: path, atomically: true, encoding: .utf8)
    }

    private func renderToml() -> String {
        var lines: [String] = []
        func emit(_ key: String, _ value: String) {
            if value == "true" || value == "false" || Double(value) != nil {
                lines.append("\(key) = \(value)")
            } else {
                let escaped = value.replacingOccurrences(of: "\"", with: "\\\"")
                lines.append("\(key) = \"\(escaped)\"")
            }
        }
        let order = [
            "language", "region", "layout", "swapped", "aspect", "resolution", "smooth",
            "gpu_backend", "gpu_screen_transfer", "interpolate_to", "show_performance",
            "show_building", "show_saving", "frame_cap", "power", "touch_speed", "cursor",
            "buttons_layout", "left_stick", "dpad", "right_stick", "motion_enabled",
            "camera_enabled", "microphone_enabled", "amiibo_enabled", "gyro_sensitivity",
        ]
        for key in order {
            if let value = cache[key] { emit(key, value) }
        }
        for (key, value) in cache where !order.contains(key) {
            emit(key, value)
        }
        if !advanced.isEmpty {
            lines.append("")
            lines.append("[advanced]")
            for item in Self.advancedDefaults {
                if let value = advanced[item.id] {
                    emit(item.id, value)
                }
            }
        }
        return lines.joined(separator: "\n") + (lines.isEmpty ? "" : "\n")
    }

    private func parse(_ text: String) {
        var inAdvanced = false
        for raw in text.split(whereSeparator: \.isNewline) {
            let line = String(raw).trimmingCharacters(in: .whitespaces)
            if line.isEmpty || line.hasPrefix("#") { continue }
            if line.hasPrefix("[") {
                inAdvanced = line.lowercased().contains("advanced")
                continue
            }
            guard let eq = line.firstIndex(of: "=") else { continue }
            let key = String(line[..<eq]).trimmingCharacters(in: .whitespaces)
            var value = String(line[line.index(after: eq)...]).trimmingCharacters(in: .whitespaces)
            if value.hasPrefix("\""), value.hasSuffix("\""), value.count >= 2 {
                value = String(value.dropFirst().dropLast())
            }
            if inAdvanced {
                advanced[key] = value
            } else {
                cache[key] = value
            }
        }
    }
}
