import Foundation
#if os(macOS)
import AppKit
#elseif os(iOS)
import UIKit
#endif

/// NCSD / ExeFS SMDH helpers — mirrors Android `NcsdTitleId` + `Launcher.banner`.
enum RomMetadata {
    /// Sibling dump names that are title updates / DLC, not library covers.
    static func isAddonContent(fileName: String) -> Bool {
        let name = fileName.lowercased()
        if name == "update.cia" || name == "update.zcia"
            || name.hasSuffix(".update.cia") || name.hasSuffix(".update.zcia") {
            return true
        }
        if name == "dlc.cia" || name == "dlc.zcia"
            || name.hasSuffix(".dlc.cia") || name.hasSuffix(".dlc.zcia") {
            return true
        }
        return false
    }

    /// Hex title id (`00040000…`) from a decrypted `.3ds` / `.cci`, or nil.
    /// Matches Android `NcsdTitleId` (NCSD header media id at 0x108).
    static func tryReadTitleId(rom: URL) -> String? {
        guard let handle = try? FileHandle(forReadingFrom: rom) else { return nil }
        defer { try? handle.close() }
        guard let header = try? read(handle, at: 0, count: 0x110), header.count >= 0x110,
              header[0x100] == 0x4E, header[0x101] == 0x43,
              header[0x102] == 0x53, header[0x103] == 0x44 // NCSD
        else { return nil }
        var value: UInt64 = 0
        for i in (0..<8).reversed() {
            value = (value << 8) | UInt64(header[0x108 + i])
        }
        return String(format: "%016X", value)
    }

    /// Writes `name.txt` and `icon.png` beside the pack from the ROM’s SMDH.
    @discardableResult
    static func extractBanner(rom: URL, into folder: URL) -> Bool {
        guard let handle = try? FileHandle(forReadingFrom: rom) else { return false }
        defer { try? handle.close() }
        guard let first = u32(handle, at: 0x120) else { return false }
        let ncch = UInt64(first) * 0x200
        guard let magic = try? read(handle, at: ncch + 0x100, count: 4),
              String(bytes: magic, encoding: .ascii) == "NCCH"
        else { return false }
        guard let exefsMedia = u32(handle, at: ncch + 0x1A0) else { return false }
        let exefs = ncch + UInt64(exefsMedia) * 0x200

        var smdh: Data?
        for entry in 0..<10 {
            guard let nameBytes = try? read(handle, at: exefs + UInt64(entry * 16), count: 8)
            else { continue }
            let name = String(bytes: nameBytes, encoding: .ascii)?
                .trimmingCharacters(in: CharacterSet(charactersIn: "\0")) ?? ""
            guard name.hasPrefix("icon") else { continue }
            guard let offset = u32(handle, at: exefs + UInt64(entry * 16 + 8)) else { continue }
            smdh = try? read(handle, at: exefs + 0x200 + UInt64(offset), count: 0x36C0)
            break
        }
        guard var data = smdh, data.count >= 0x36C0,
              data[0] == 0x53, data[1] == 0x4D, data[2] == 0x44, data[3] == 0x48 // SMDH
        else { return false }

        // English (1) then Japanese (0) short title.
        for language in [1, 0] {
            let at = 0x8 + language * 0x200
            let slice = data.subdata(in: at..<(at + 0x80))
            if let title = String(data: slice, encoding: .utf16LittleEndian)?
                .split(separator: "\0").first
                .map(String.init)?
                .trimmingCharacters(in: .whitespacesAndNewlines),
               !title.isEmpty {
                let collapsed = title.replacingOccurrences(
                    of: #"\s+"#, with: " ", options: .regularExpression
                )
                try? collapsed.write(
                    to: folder.appendingPathComponent("name.txt"),
                    atomically: true,
                    encoding: .utf8
                )
                break
            }
        }

        // Large icon: 48×48 RGB565, 8×8 tiles in Morton order (Android banner()).
        var pixels = [UInt8](repeating: 0, count: 48 * 48 * 4)
        for index in 0..<(48 * 48) {
            let tile = index / 64
            var inside = index % 64
            var x = (tile % 6) * 8
            var y = (tile / 6) * 8
            for bit in 0..<3 {
                x += ((inside >> (2 * bit)) & 1) << bit
                y += ((inside >> (2 * bit + 1)) & 1) << bit
            }
            let lo = Int(data[0x24C0 + index * 2])
            let hi = Int(data[0x24C0 + index * 2 + 1])
            let value = lo | (hi << 8)
            let r5 = (value >> 11) & 31
            let g6 = (value >> 5) & 63
            let b5 = value & 31
            let r = (r5 << 3) | (r5 >> 2)
            let g = (g6 << 2) | (g6 >> 4)
            let b = (b5 << 3) | (b5 >> 2)
            let pix = (y * 48 + x) * 4
            pixels[pix] = UInt8(r)
            pixels[pix + 1] = UInt8(g)
            pixels[pix + 2] = UInt8(b)
            pixels[pix + 3] = 255
        }

        let iconURL = folder.appendingPathComponent("icon.png")
        let colorSpace = CGColorSpaceCreateDeviceRGB()
        let bitmapInfo = CGImageAlphaInfo.premultipliedLast.rawValue
        guard let ctx = CGContext(
            data: &pixels,
            width: 48,
            height: 48,
            bitsPerComponent: 8,
            bytesPerRow: 48 * 4,
            space: colorSpace,
            bitmapInfo: bitmapInfo
        ), let cgImage = ctx.makeImage() else { return false }

        #if os(macOS)
        let rep = NSBitmapImageRep(cgImage: cgImage)
        guard let png = rep.representation(using: .png, properties: [:]) else { return false }
        #elseif os(iOS)
        let ui = UIImage(cgImage: cgImage)
        guard let png = ui.pngData() else { return false }
        #else
        return false
        #endif
        try? png.write(to: iconURL, options: .atomic)
        return FileManager.default.fileExists(atPath: iconURL.path)
    }

    // MARK: - IO

    private static func u32(_ handle: FileHandle, at offset: UInt64) -> UInt32? {
        guard let bytes = try? read(handle, at: offset, count: 4), bytes.count == 4 else { return nil }
        return UInt32(bytes[0])
            | (UInt32(bytes[1]) << 8)
            | (UInt32(bytes[2]) << 16)
            | (UInt32(bytes[3]) << 24)
    }

    private static func read(_ handle: FileHandle, at offset: UInt64, count: Int) throws -> Data {
        try handle.seek(toOffset: offset)
        guard let data = try handle.read(upToCount: count), data.count == count else {
            throw CocoaError(.fileReadCorruptFile)
        }
        return data
    }
}
