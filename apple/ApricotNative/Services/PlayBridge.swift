import Foundation

#if os(macOS)
import AppKit
#endif

/// Bridge from the SwiftUI launcher into the native MoltenVK host.
///
/// Phase 1 mirrors Android `Launcher.start` → separate `VulkanGame` activity:
/// resolve a pack folder / `game.3ds`, then spawn the Rust `pocket-native`
/// process (`frontend/src/macos.rs`). In-process Vulkan embedding comes later.
@MainActor
protocol PlayBridging: AnyObject {
    func play(gameId: String) async throws
    var isAvailable: Bool { get }
    var isPlaying: Bool { get }
}

@MainActor
final class PlayBridge: PlayBridging {
    static let shared = PlayBridge()

    private weak var store: LauncherStore?
    #if os(macOS)
    private var running: Process?
    #endif

    var isAvailable: Bool {
        #if os(macOS)
        PlayHostLocator.locate() != nil
        #else
        false
        #endif
    }

    var isPlaying: Bool {
        #if os(macOS)
        running?.isRunning == true
        #else
        false
        #endif
    }

    func attach(store: LauncherStore) {
        self.store = store
    }

    func play(gameId: String) async throws {
        #if os(macOS)
        try await playMac(gameId: gameId)
        #else
        throw PlayBridgeError.unavailable(
            "iOS play host is not available yet. The launcher UI is shared; Metal/MoltenVK embedding comes after macOS play is solid."
        )
        #endif
    }

    #if os(macOS)
    private func playMac(gameId: String) async throws {
        if let running, running.isRunning {
            throw PlayBridgeError.alreadyPlaying
        }

        guard let host = PlayHostLocator.locate() else {
            throw PlayBridgeError.hostMissing(
                """
                Could not find the MoltenVK play host.
                Build it with: cargo build --release -p pocket-native
                Or bundle it as Contents/MacOS/apricot-native-host (see apple/scripts/bundle_host.sh).
                Override with APRICOT_HOST=/path/to/pocket-native.
                """
            )
        }

        let target = try await resolvePlayTarget(gameId: gameId)
        let process = Process()
        process.executableURL = host
        var args = [target.romOrPack.path]
        if let save = target.saveDirectory {
            args = ["--save", save.path] + args
        }
        process.arguments = args
        process.currentDirectoryURL = host.deletingLastPathComponent()

        var environment = ProcessInfo.processInfo.environment
        environment["RUST_LOG"] = environment["RUST_LOG"] ?? "info"
        if environment["ZAKURO_DATA"] == nil, let save = target.saveDirectory {
            environment["ZAKURO_DATA"] = save.path
        }
        for (key, value) in SettingsStore.shared.playEnvironment() {
            if environment[key] == nil {
                environment[key] = value
            }
        }
        process.environment = environment

        let stderr = Pipe()
        process.standardError = stderr
        process.standardOutput = FileHandle.standardOutput

        process.terminationHandler = { [weak self] finished in
            Task { @MainActor in
                if self?.running === finished {
                    self?.running = nil
                }
                self?.store?.toast = finished.terminationStatus == 0
                    ? "Play ended"
                    : "Play exited (\(finished.terminationStatus))"
            }
        }

        do {
            try process.run()
        } catch {
            throw PlayBridgeError.launchFailed(error.localizedDescription)
        }
        running = process
        store?.recordLaunch(gameId: gameId)
        store?.toast = "Playing \(store?.game(id: gameId)?.title ?? gameId)"
    }

    private struct PlayTarget {
        let romOrPack: URL
        let saveDirectory: URL?
    }

    private func resolvePlayTarget(gameId: String) async throws -> PlayTarget {
        if let resolved = store?.resolvePlayPath(gameId: gameId) {
            return PlayTarget(romOrPack: resolved.romOrPack, saveDirectory: resolved.saveDirectory)
        }

        // Fallback: open panel so phase 1 is usable before library scan (phase 2).
        guard let picked = await pickRomOrPack() else {
            throw PlayBridgeError.cancelled
        }
        let save: URL?
        if picked.hasDirectoryPath {
            save = picked.appendingPathComponent("data", isDirectory: true)
        } else {
            save = nil
        }
        store?.rememberPlayPath(gameId: gameId, url: picked)
        return PlayTarget(romOrPack: picked, saveDirectory: save)
    }

    private func pickRomOrPack() async -> URL? {
        await withCheckedContinuation { continuation in
            let panel = NSOpenPanel()
            panel.title = "Choose a 3DS dump or pack folder"
            panel.message = "Select game.3ds / .cci / .cia, or a pack folder that contains game.3ds."
            panel.canChooseFiles = true
            panel.canChooseDirectories = true
            panel.allowsMultipleSelection = false
            panel.allowedContentTypes = []
            panel.begin { response in
                continuation.resume(returning: response == .OK ? panel.url : nil)
            }
        }
    }
    #endif
}

enum PlayBridgeError: LocalizedError {
    case unavailable(String)
    case hostMissing(String)
    case launchFailed(String)
    case alreadyPlaying
    case cancelled
    case missingRom(String)

    var errorDescription: String? {
        switch self {
        case .unavailable(let message), .hostMissing(let message),
             .launchFailed(let message), .missingRom(let message):
            return message
        case .alreadyPlaying:
            return "A game is already playing. Close that window first."
        case .cancelled:
            return "Play cancelled — no dump or pack was chosen."
        }
    }
}
