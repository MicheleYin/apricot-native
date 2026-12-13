import Foundation
#if os(macOS)
import AppKit
#endif

/// Pack save import/export matching Android `SaveArchive` (Apricot ZIP Format 1).
@MainActor
enum SaveService {
    private static let manifestPath = "__pocket_native_save__/manifest.txt"
    private static let defaultFormat: [UInt8] = [
        0x00, 0x00, 0x10, 0x00,
        0x64, 0x00, 0x00, 0x00,
        0x64, 0x00, 0x00, 0x00,
        0x00, 0x00, 0x00, 0x00,
    ]

    struct SaveInfo {
        let directory: URL
        let exists: Bool
        let byteCount: Int64
        let fileCount: Int
    }

    static func packFolder(for game: GameItem, folders: FolderBookmarks) -> URL? {
        let fm = FileManager.default
        if let path = game.playPath {
            var isDir: ObjCBool = false
            if fm.fileExists(atPath: path, isDirectory: &isDir), isDir.boolValue {
                return URL(fileURLWithPath: path, isDirectory: true)
            }
        }
        if let packs = folders.packsURL {
            let pack = packs.appendingPathComponent(game.id, isDirectory: true)
            if fm.fileExists(atPath: pack.appendingPathComponent("game.3ds").path) {
                return pack
            }
        }
        return nil
    }

    static func saveDirectory(pack: URL) throws -> URL {
        let id = pack.lastPathComponent.uppercased()
        guard id.range(of: #"^[0-9A-F]{16}$"#, options: .regularExpression) != nil else {
            throw SaveError.badTitleId
        }
        return pack
            .appendingPathComponent("data", isDirectory: true)
            .appendingPathComponent("user", isDirectory: true)
            .appendingPathComponent("savedata", isDirectory: true)
            .appendingPathComponent(id, isDirectory: true)
    }

    static func formatSidecar(for saveDirectory: URL) -> URL {
        saveDirectory.deletingLastPathComponent()
            .appendingPathComponent(saveDirectory.lastPathComponent + ".format")
    }

    static func ensureFormatSidecar(saveDirectory: URL) throws {
        let sidecar = formatSidecar(for: saveDirectory)
        let fm = FileManager.default
        if fm.fileExists(atPath: sidecar.path) { return }
        try fm.createDirectory(at: sidecar.deletingLastPathComponent(), withIntermediateDirectories: true)
        try Data(defaultFormat).write(to: sidecar, options: .atomic)
    }

    static func info(for game: GameItem, folders: FolderBookmarks) throws -> SaveInfo {
        guard let pack = packFolder(for: game, folders: folders) else {
            throw SaveError.noPack
        }
        let dir = try saveDirectory(pack: pack)
        let fm = FileManager.default
        guard fm.fileExists(atPath: dir.path) else {
            return SaveInfo(directory: dir, exists: false, byteCount: 0, fileCount: 0)
        }
        var bytes: Int64 = 0
        var files = 0
        if let enumerator = fm.enumerator(at: dir, includingPropertiesForKeys: [.isRegularFileKey, .fileSizeKey]) {
            for case let url as URL in enumerator {
                let values = try url.resourceValues(forKeys: [.isRegularFileKey, .fileSizeKey])
                if values.isRegularFile == true {
                    files += 1
                    bytes += Int64(values.fileSize ?? 0)
                }
            }
        }
        return SaveInfo(directory: dir, exists: true, byteCount: bytes, fileCount: files)
    }

    static func exportZip(game: GameItem, folders: FolderBookmarks, to destination: URL) throws {
        guard let pack = packFolder(for: game, folders: folders) else {
            throw SaveError.noPack
        }
        let save = try saveDirectory(pack: pack)
        let id = pack.lastPathComponent.uppercased()
        let entries = try collectEntries(root: save)
        let manifest = "Apricot Native save archive\nTitle ID: \(id)\nFormat: 1\n"
        var files: [(String, Data)] = [(manifestPath, Data(manifest.utf8))]
        for (name, url) in entries {
            files.append((name, try Data(contentsOf: url)))
        }
        try ZipStore.write(files: files, to: destination)
    }

    static func importZip(game: GameItem, folders: FolderBookmarks, from archive: URL) throws {
        guard let pack = packFolder(for: game, folders: folders) else {
            throw SaveError.noPack
        }
        let save = try saveDirectory(pack: pack)
        let id = pack.lastPathComponent.uppercased()
        let extracted = try ZipStore.read(archive)
        guard let manifestData = extracted[manifestPath],
              let manifest = String(data: manifestData, encoding: .utf8),
              manifest.contains("Title ID: \(id)") || manifest.contains("Title ID: \(id.lowercased())")
        else {
            // Checkpoint-style: no manifest — install flat files.
            try installFlat(extracted.filter { !$0.key.hasPrefix("__") }, into: save)
            try ensureFormatSidecar(saveDirectory: save)
            return
        }
        var tree: [String: Data] = [:]
        for (key, data) in extracted where !key.hasPrefix("__pocket_native_save__") {
            tree[key] = data
        }
        try installFlat(tree, into: save)
        try ensureFormatSidecar(saveDirectory: save)
    }

    static func clear(game: GameItem, folders: FolderBookmarks) throws {
        guard let pack = packFolder(for: game, folders: folders) else {
            throw SaveError.noPack
        }
        let save = try saveDirectory(pack: pack)
        let fm = FileManager.default
        if fm.fileExists(atPath: save.path) {
            try fm.removeItem(at: save)
        }
        let sidecar = formatSidecar(for: save)
        if fm.fileExists(atPath: sidecar.path) {
            try fm.removeItem(at: sidecar)
        }
    }

    static func revealInFinder(game: GameItem, folders: FolderBookmarks) throws {
        #if os(macOS)
        guard let pack = packFolder(for: game, folders: folders) else {
            throw SaveError.noPack
        }
        let save = try saveDirectory(pack: pack)
        let fm = FileManager.default
        if !fm.fileExists(atPath: save.path) {
            try fm.createDirectory(at: save, withIntermediateDirectories: true)
        }
        NSWorkspace.shared.activateFileViewerSelecting([save])
        #else
        throw SaveError.unsupported
        #endif
    }

    static func openPackFolder(game: GameItem, folders: FolderBookmarks) throws {
        #if os(macOS)
        guard let pack = packFolder(for: game, folders: folders) else {
            throw SaveError.noPack
        }
        NSWorkspace.shared.open(pack)
        #else
        throw SaveError.unsupported
        #endif
    }

    // MARK: - helpers

    private static func collectEntries(root: URL) throws -> [(String, URL)] {
        let fm = FileManager.default
        guard fm.fileExists(atPath: root.path) else { return [] }
        var out: [(String, URL)] = []
        guard let enumerator = fm.enumerator(
            at: root,
            includingPropertiesForKeys: [.isRegularFileKey, .isDirectoryKey],
            options: [.skipsHiddenFiles]
        ) else { return [] }
        for case let url as URL in enumerator {
            let values = try url.resourceValues(forKeys: [.isRegularFileKey, .isDirectoryKey])
            if values.isDirectory == true { continue }
            guard values.isRegularFile == true else { continue }
            let relative = url.path.replacingOccurrences(of: root.path + "/", with: "")
            if relative.hasPrefix("__pocket_native_save__") { continue }
            out.append((relative, url))
        }
        return out
    }

    private static func installFlat(_ tree: [String: Data], into save: URL) throws {
        let fm = FileManager.default
        if fm.fileExists(atPath: save.path) {
            try fm.removeItem(at: save)
        }
        try fm.createDirectory(at: save, withIntermediateDirectories: true)
        for (name, data) in tree {
            if name.hasSuffix("/") { continue }
            let dest = save.appendingPathComponent(name)
            try fm.createDirectory(at: dest.deletingLastPathComponent(), withIntermediateDirectories: true)
            try data.write(to: dest, options: .atomic)
        }
    }
}

enum SaveError: LocalizedError {
    case noPack
    case badTitleId
    case empty
    case unsupported
    case corruptArchive

    var errorDescription: String? {
        switch self {
        case .noPack: return "This title has no pack folder yet."
        case .badTitleId: return "Pack folder is not a 16-digit title ID."
        case .empty: return "There is no savedata to export."
        case .unsupported: return "This action is only available on macOS for now."
        case .corruptArchive: return "The archive could not be read."
        }
    }
}

/// Minimal store-only ZIP (enough for Apricot save archives).
enum ZipStore {
    static func write(files: [(String, Data)], to url: URL) throws {
        var blobs: [Data] = []
        var central: [Data] = []
        var offset: UInt32 = 0
        for (name, payload) in files {
            let nameData = Data(name.utf8)
            var local = Data()
            local.append(contentsOf: u32(0x04034b50))
            local.append(contentsOf: u16(20))
            local.append(contentsOf: u16(0))
            local.append(contentsOf: u16(0)) // store
            local.append(contentsOf: u16(0))
            local.append(contentsOf: u16(0))
            local.append(contentsOf: u32(crc32(payload)))
            local.append(contentsOf: u32(UInt32(payload.count)))
            local.append(contentsOf: u32(UInt32(payload.count)))
            local.append(contentsOf: u16(UInt16(nameData.count)))
            local.append(contentsOf: u16(0))
            local.append(nameData)
            local.append(payload)
            blobs.append(local)

            var cen = Data()
            cen.append(contentsOf: u32(0x02014b50))
            cen.append(contentsOf: u16(20))
            cen.append(contentsOf: u16(20))
            cen.append(contentsOf: u16(0))
            cen.append(contentsOf: u16(0))
            cen.append(contentsOf: u16(0))
            cen.append(contentsOf: u16(0))
            cen.append(contentsOf: u32(crc32(payload)))
            cen.append(contentsOf: u32(UInt32(payload.count)))
            cen.append(contentsOf: u32(UInt32(payload.count)))
            cen.append(contentsOf: u16(UInt16(nameData.count)))
            cen.append(contentsOf: u16(0))
            cen.append(contentsOf: u16(0))
            cen.append(contentsOf: u16(0))
            cen.append(contentsOf: u16(0))
            cen.append(contentsOf: u32(0))
            cen.append(contentsOf: u32(offset))
            cen.append(nameData)
            central.append(cen)
            offset += UInt32(local.count)
        }
        var out = Data()
        for b in blobs { out.append(b) }
        let centralStart = UInt32(out.count)
        for c in central { out.append(c) }
        let centralSize = UInt32(out.count) - centralStart
        var end = Data()
        end.append(contentsOf: u32(0x06054b50))
        end.append(contentsOf: u16(0))
        end.append(contentsOf: u16(0))
        end.append(contentsOf: u16(UInt16(files.count)))
        end.append(contentsOf: u16(UInt16(files.count)))
        end.append(contentsOf: u32(centralSize))
        end.append(contentsOf: u32(centralStart))
        end.append(contentsOf: u16(0))
        out.append(end)
        try out.write(to: url, options: .atomic)
    }

    static func read(_ url: URL) throws -> [String: Data] {
        let data = try Data(contentsOf: url)
        var result: [String: Data] = [:]
        var i = 0
        while i + 30 <= data.count {
            let sig = readU32(data, i)
            if sig != 0x04034b50 { break }
            let nameLen = Int(readU16(data, i + 26))
            let extraLen = Int(readU16(data, i + 28))
            let comp = Int(readU16(data, i + 8))
            let size = Int(readU32(data, i + 18))
            let nameStart = i + 30
            let nameEnd = nameStart + nameLen
            guard nameEnd + extraLen + size <= data.count else { throw SaveError.corruptArchive }
            let name = String(data: data.subdata(in: nameStart..<nameEnd), encoding: .utf8) ?? ""
            let payloadStart = nameEnd + extraLen
            let payload = data.subdata(in: payloadStart..<(payloadStart + size))
            if comp != 0 && size > 0 {
                // Only store-method archives from our exporter; foreign compressed
                // zips fall back to ditto on macOS.
                #if os(macOS)
                return try readViaDitto(url)
                #else
                throw SaveError.corruptArchive
                #endif
            }
            if !name.hasSuffix("/") {
                result[name] = payload
            }
            i = payloadStart + size
        }
        if result.isEmpty {
            #if os(macOS)
            return try readViaDitto(url)
            #endif
        }
        return result
    }

    #if os(macOS)
    private static func readViaDitto(_ url: URL) throws -> [String: Data] {
        let fm = FileManager.default
        let temp = fm.temporaryDirectory.appendingPathComponent("apricot-save-\(UUID().uuidString)", isDirectory: true)
        try fm.createDirectory(at: temp, withIntermediateDirectories: true)
        defer { try? fm.removeItem(at: temp) }
        let process = Process()
        process.executableURL = URL(fileURLWithPath: "/usr/bin/ditto")
        process.arguments = ["-x", "-k", url.path, temp.path]
        try process.run()
        process.waitUntilExit()
        guard process.terminationStatus == 0 else { throw SaveError.corruptArchive }
        var out: [String: Data] = [:]
        if let enumerator = fm.enumerator(at: temp, includingPropertiesForKeys: [.isRegularFileKey]) {
            for case let file as URL in enumerator {
                let values = try file.resourceValues(forKeys: [.isRegularFileKey])
                guard values.isRegularFile == true else { continue }
                let relative = file.path.replacingOccurrences(of: temp.path + "/", with: "")
                out[relative] = try Data(contentsOf: file)
            }
        }
        return out
    }
    #endif

    private static func u16(_ v: UInt16) -> [UInt8] {
        [UInt8(v & 0xff), UInt8((v >> 8) & 0xff)]
    }
    private static func u32(_ v: UInt32) -> [UInt8] {
        [UInt8(v & 0xff), UInt8((v >> 8) & 0xff), UInt8((v >> 16) & 0xff), UInt8((v >> 24) & 0xff)]
    }
    private static func readU16(_ data: Data, _ i: Int) -> UInt16 {
        UInt16(data[i]) | (UInt16(data[i + 1]) << 8)
    }
    private static func readU32(_ data: Data, _ i: Int) -> UInt32 {
        UInt32(data[i]) | (UInt32(data[i + 1]) << 8) | (UInt32(data[i + 2]) << 16) | (UInt32(data[i + 3]) << 24)
    }
    private static func crc32(_ data: Data) -> UInt32 {
        var crc: UInt32 = 0xffffffff
        for byte in data {
            let idx = Int((crc ^ UInt32(byte)) & 0xff)
            crc = (crc >> 8) ^ crcTable[idx]
        }
        return crc ^ 0xffffffff
    }

    private static let crcTable: [UInt32] = {
        (0..<256).map { i -> UInt32 in
            var c = UInt32(i)
            for _ in 0..<8 {
                c = (c & 1) != 0 ? (0xedb88320 ^ (c >> 1)) : (c >> 1)
            }
            return c
        }
    }()
}
