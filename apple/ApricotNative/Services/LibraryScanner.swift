import Foundation

/// Discovers packs and loose dumps — mirrors Android `GameLibraryScan` +
/// `LibraryCoverage` (hide dumps superseded by a pack; skip update/DLC CIAs).
enum LibraryScanner {
    static let defaultMaxDepth = 6
    static let romExtensions = [".3ds", ".cci", ".cia", ".zcci", ".zcia"]

    struct ScanResult: Sendable {
        var packs: [GameItem]
        var dumps: [GameItem]
    }

    static func scan(packsRoot: URL?, originalsRoot: URL?) -> ScanResult {
        var packs: [GameItem] = []
        var dumps: [GameItem] = []
        var packIds = Set<String>()
        var rememberedDumpPaths = Set<String>()

        if let packsRoot {
            for folder in findGameFolders(root: packsRoot) {
                // Ensure icon/name for packs that settled without banner extract.
                ensureBanner(pack: folder, rom: folder.appendingPathComponent("game.3ds"))
                let item = makePackItem(folder: folder)
                packIds.insert(item.id.uppercased())
                if let original = readOriginalMarker(folder) {
                    rememberedDumpPaths.formUnion(normalizedPaths(original))
                }
                packs.append(item)
            }
        }

        let originals = originalsRoot ?? packsRoot
        if let originals {
            for rom in findLooseRoms(root: originals) {
                if dumpSuperseded(rom: rom, packIds: packIds, remembered: rememberedDumpPaths) {
                    continue
                }
                dumps.append(makeDumpItem(rom: rom))
            }
        }

        packs.sort { $0.title.localizedCaseInsensitiveCompare($1.title) == .orderedAscending }
        dumps.sort { $0.title.localizedCaseInsensitiveCompare($1.title) == .orderedAscending }
        return ScanResult(packs: packs, dumps: dumps)
    }

    static func findGameFolders(root: URL, maxDepth: Int = defaultMaxDepth) -> [URL] {
        guard root.isDirectory else { return [] }
        var found: [String: URL] = [:]
        walkGames(directory: root, depth: 0, maxDepth: max(0, maxDepth), found: &found)
        return Array(found.values)
    }

    static func findLooseRoms(root: URL, maxDepth: Int = defaultMaxDepth) -> [URL] {
        guard root.isDirectory else { return [] }
        var found: [URL] = []
        walkRoms(directory: root, depth: 0, maxDepth: max(0, maxDepth), found: &found)
        return found
    }

    static func looksLikeGameFolder(_ folder: URL) -> Bool {
        let name = folder.lastPathComponent
        guard !name.hasPrefix(".") else { return false }
        return folder.isDirectory
            && FileManager.default.fileExists(atPath: folder.appendingPathComponent("game.3ds").path)
    }

    static func isSupportedRom(_ file: URL) -> Bool {
        guard file.isRegularFile else { return false }
        let name = file.lastPathComponent
        guard !name.hasPrefix(".") else { return false }
        let lower = name.lowercased()
        return romExtensions.contains { lower.hasSuffix($0) }
    }

    /// Ready when pack has `game.3ds` plus compiled code (`title.so` / `title.dylib`).
    static func isReady(packFolder: URL) -> Bool {
        let rom = packFolder.appendingPathComponent("game.3ds")
        guard FileManager.default.fileExists(atPath: rom.path) else { return false }
        let so = packFolder.appendingPathComponent("title.so")
        let dylib = packFolder.appendingPathComponent("title.dylib")
        return FileManager.default.fileExists(atPath: so.path)
            || FileManager.default.fileExists(atPath: dylib.path)
    }

    // MARK: - Coverage (Android LibraryCoverage)

    private static func dumpSuperseded(
        rom: URL, packIds: Set<String>, remembered: Set<String>
    ) -> Bool {
        let paths = normalizedPaths(rom.path)
        if !remembered.isDisjoint(with: paths) { return true }
        if let titleId = RomMetadata.tryReadTitleId(rom: rom),
           packIds.contains(titleId.uppercased()) {
            return true
        }
        return false
    }

    private static func readOriginalMarker(_ pack: URL) -> String? {
        let marker = pack.appendingPathComponent("original.txt")
        guard let text = try? String(contentsOf: marker, encoding: .utf8) else { return nil }
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }

    private static func normalizedPaths(_ path: String) -> Set<String> {
        var out: Set<String> = [path]
        if let resolved = try? URL(fileURLWithPath: path).resolvingSymlinksInPath().path {
            out.insert(resolved)
        }
        return out
    }

    private static func ensureBanner(pack: URL, rom: URL) {
        let icon = pack.appendingPathComponent("icon.png")
        let name = pack.appendingPathComponent("name.txt")
        let needIcon = !FileManager.default.fileExists(atPath: icon.path)
        let needName = !FileManager.default.fileExists(atPath: name.path)
        guard needIcon || needName, FileManager.default.fileExists(atPath: rom.path) else { return }
        RomMetadata.extractBanner(rom: rom, into: pack)
    }

    // MARK: - walkers

    private static func walkGames(
        directory: URL, depth: Int, maxDepth: Int, found: inout [String: URL]
    ) {
        if looksLikeGameFolder(directory) {
            found[directory.lastPathComponent.uppercased()] = directory
            return
        }
        guard depth < maxDepth else { return }
        let children = (try? FileManager.default.contentsOfDirectory(
            at: directory,
            includingPropertiesForKeys: [.isDirectoryKey],
            options: [.skipsHiddenFiles]
        )) ?? []
        for child in children where child.isDirectory {
            walkGames(directory: child, depth: depth + 1, maxDepth: maxDepth, found: &found)
        }
    }

    private static func walkRoms(
        directory: URL, depth: Int, maxDepth: Int, found: inout [URL]
    ) {
        if looksLikeGameFolder(directory) { return }
        let children = (try? FileManager.default.contentsOfDirectory(
            at: directory,
            includingPropertiesForKeys: [.isDirectoryKey, .isRegularFileKey],
            options: [.skipsHiddenFiles]
        )) ?? []
        for child in children {
            if child.isRegularFile,
               isSupportedRom(child),
               child.lastPathComponent.lowercased() != "game.3ds",
               !RomMetadata.isAddonContent(fileName: child.lastPathComponent) {
                found.append(child)
            } else if child.isDirectory, depth < maxDepth {
                walkRoms(directory: child, depth: depth + 1, maxDepth: maxDepth, found: &found)
            }
        }
    }

    private static func makePackItem(folder: URL) -> GameItem {
        let id = folder.lastPathComponent
        let title = readName(folder: folder) ?? id
        let rom = folder.appendingPathComponent("game.3ds")
        let ready = isReady(packFolder: folder)
        let size = byteCount(rom)
        return GameItem(
            id: id,
            title: title,
            status: ready ? "Ready" : "Build needed",
            ready: ready,
            building: false,
            queued: false,
            buildPercent: ready ? 100 : -1,
            buildDetail: "",
            queuePlace: 0,
            lastPlayed: nil,
            playTimeSeconds: 0,
            fileSize: size,
            location: "Packs",
            isOriginalDump: false,
            accentHue: hue(for: id),
            playPath: folder.path,
            iconPath: iconPath(in: folder)
        )
    }

    private static func makeDumpItem(rom: URL) -> GameItem {
        let stem = rom.deletingPathExtension().lastPathComponent
        let id = "dump:" + rom.path
        let size = byteCount(rom)
        return GameItem(
            id: id,
            title: stem,
            status: "Build needed",
            ready: false,
            building: false,
            queued: false,
            buildPercent: -1,
            buildDetail: "",
            queuePlace: 0,
            lastPlayed: nil,
            playTimeSeconds: 0,
            fileSize: size,
            location: "Originals",
            isOriginalDump: true,
            accentHue: hue(for: id),
            playPath: rom.path,
            iconPath: nil
        )
    }

    private static func readName(folder: URL) -> String? {
        let url = folder.appendingPathComponent("name.txt")
        guard let data = try? Data(contentsOf: url),
              let text = String(data: data, encoding: .utf8)?
                .trimmingCharacters(in: .whitespacesAndNewlines),
              !text.isEmpty
        else { return nil }
        return text
    }

    private static func iconPath(in folder: URL) -> String? {
        let icon = folder.appendingPathComponent("icon.png")
        return FileManager.default.fileExists(atPath: icon.path) ? icon.path : nil
    }

    private static func byteCount(_ url: URL) -> String {
        guard let values = try? url.resourceValues(forKeys: [.fileSizeKey]),
              let size = values.fileSize
        else { return "—" }
        return ByteCountFormatter.string(fromByteCount: Int64(size), countStyle: .file)
    }

    private static func hue(for id: String) -> Double {
        let hash = id.unicodeScalars.reduce(UInt64(0)) { ($0 &* 31) &+ UInt64($1.value) }
        return Double(hash % 1000) / 1000.0
    }
}

private extension URL {
    var isDirectory: Bool {
        (try? resourceValues(forKeys: [.isDirectoryKey]).isDirectory) ?? false
    }

    var isRegularFile: Bool {
        (try? resourceValues(forKeys: [.isRegularFileKey]).isRegularFile) ?? false
    }
}
