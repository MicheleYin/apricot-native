import Foundation

#if os(macOS)
/// Runs `recomp3ds build` for macOS (`RECOMP_TARGET=aarch64-apple-darwin`),
/// then adopts the installed dylib into the pack as `title.dylib`.
@MainActor
final class BuildRunner {
    static let shared = BuildRunner()

    private weak var store: LauncherStore?
    private var active: Process?
    private var queue: [String] = []
    private var cancelling = false

    var isBusy: Bool { active?.isRunning == true || !queue.isEmpty }

    func attach(store: LauncherStore) {
        self.store = store
    }

    func enqueue(gameId: String) {
        guard let store else { return }
        guard store.game(id: gameId) != nil else { return }
        if store.buildNow?.gameId == gameId || queue.contains(gameId) {
            store.toast = "Already queued"
            return
        }
        if let index = store.games.firstIndex(where: { $0.id == gameId }) {
            store.games[index].building = true
            store.games[index].queued = store.buildNow != nil
            store.games[index].ready = false
            store.games[index].status = store.buildNow == nil ? "Building" : "Queued"
            store.games[index].buildPercent = 0
            store.games[index].buildDetail = store.buildNow == nil ? "Starting…" : "Waiting"
        }
        if store.buildNow == nil {
            start(gameId: gameId)
        } else {
            queue.append(gameId)
            refreshWaiting()
            store.toast = "Queued build for \(store.game(id: gameId)?.title ?? gameId)"
        }
    }

    func cancelCurrent() {
        cancelling = true
        active?.terminate()
        store?.toast = "Stopping build…"
    }

    private func start(gameId: String) {
        guard let store else { return }
        guard let recomp = BuildHostLocator.locate() else {
            fail(gameId: gameId, message: """
                Could not find 3dsrecomp.
                Build it with: bash apple/scripts/bundle_recomp.sh
                Or set APRICOT_RECOMP=/path/to/3dsrecomp.
                """)
            return
        }
        guard let rom = resolveRom(gameId: gameId) else {
            fail(gameId: gameId, message: "No ROM path for this title. Choose packs/originals and rescan.")
            return
        }

        let title = store.game(id: gameId)?.title ?? gameId
        store.buildNow = BuildNow(
            gameId: gameId,
            title: title,
            percent: 2,
            detail: "Analyzing…",
            eta: "Working…",
            steps: ["Prepare", "Recompile", "Link", "Pack"],
            activeStep: 0
        )
        if let index = store.games.firstIndex(where: { $0.id == gameId }) {
            store.games[index].building = true
            store.games[index].queued = false
            store.games[index].status = "Building"
            store.games[index].buildPercent = 2
            store.games[index].buildDetail = "Analyzing…"
        }
        refreshWaiting()
        store.toast = "Building \(title)"

        let process = Process()
        process.executableURL = recomp
        process.arguments = ["build", rom.path]
        process.currentDirectoryURL = recomp.deletingLastPathComponent()

        var environment = ProcessInfo.processInfo.environment
        environment["RECOMP_TARGET"] = "aarch64-apple-darwin"
        environment["RUST_LOG"] = environment["RUST_LOG"] ?? "info"
        process.environment = environment

        let stdout = Pipe()
        let stderr = Pipe()
        process.standardOutput = stdout
        process.standardError = stderr

        stdout.fileHandleForReading.readabilityHandler = { [weak self] handle in
            let data = handle.availableData
            guard !data.isEmpty, let text = String(data: data, encoding: .utf8) else { return }
            Task { @MainActor in
                self?.handleOutput(gameId: gameId, text: text)
            }
        }

        process.terminationHandler = { [weak self] finished in
            let errData = stderr.fileHandleForReading.readDataToEndOfFile()
            let errText = String(data: errData, encoding: .utf8) ?? ""
            Task { @MainActor in
                self?.finished(gameId: gameId, status: finished.terminationStatus, stderr: errText)
            }
        }

        do {
            try process.run()
            active = process
            cancelling = false
        } catch {
            fail(gameId: gameId, message: error.localizedDescription)
        }
    }

    private func handleOutput(gameId: String, text: String) {
        guard let store else { return }
        for line in text.split(whereSeparator: \.isNewline).map(String.init) {
            let trimmed = line.trimmingCharacters(in: .whitespaces)
            guard !trimmed.isEmpty else { continue }
            var percent = store.buildNow?.percent ?? 5
            var detail = trimmed
            var step = store.buildNow?.activeStep ?? 0

            if trimmed.hasPrefix("wrote ") {
                percent = 15
                detail = "Generated C…"
                step = 1
            } else if trimmed.hasPrefix("compiling ") {
                percent = 20
                detail = trimmed
                step = 1
            } else if trimmed.hasPrefix("compiled ") {
                // compiled N of M
                let parts = trimmed.split(separator: " ")
                if parts.count >= 4,
                   let done = Int(parts[1]),
                   let total = Int(parts[3]), total > 0 {
                    percent = 20 + Int((Double(done) / Double(total)) * 70.0)
                    detail = "Compiled \(done) of \(total)"
                    step = done >= total ? 2 : 1
                }
            } else if trimmed.hasPrefix("built ") {
                percent = 92
                detail = "Linking…"
                step = 2
            } else if trimmed.hasPrefix("installed ") {
                percent = 96
                detail = "Installing…"
                step = 3
            }

            store.buildNow?.percent = min(percent, 99)
            store.buildNow?.detail = detail
            store.buildNow?.activeStep = step
            if let index = store.games.firstIndex(where: { $0.id == gameId }) {
                store.games[index].buildPercent = min(percent, 99)
                store.games[index].buildDetail = detail
            }
        }
    }

    private func finished(gameId: String, status: Int32, stderr: String) {
        active = nil
        defer { drainQueue() }

        guard let store else { return }
        if cancelling || status == 15 /* SIGTERM */ {
            resetGame(gameId: gameId, status: "Build cancelled", ready: false)
            store.buildHistory.insert(
                BuildHistoryRecord(id: UUID().uuidString, title: store.game(id: gameId)?.title ?? gameId,
                                   outcome: "Cancelled", finishedAt: Date()),
                at: 0
            )
            store.buildNow = nil
            store.toast = "Build cancelled"
            cancelling = false
            return
        }

        if status != 0 {
            let message = stderr.split(whereSeparator: \.isNewline).last.map(String.init)
                ?? "recomp3ds exited (\(status))"
            fail(gameId: gameId, message: message)
            return
        }

        do {
            try adoptBuild(gameId: gameId)
            resetGame(gameId: gameId, status: "Ready", ready: true)
            store.buildHistory.insert(
                BuildHistoryRecord(id: UUID().uuidString, title: store.game(id: gameId)?.title ?? gameId,
                                   outcome: "Ready", finishedAt: Date()),
                at: 0
            )
            store.buildNow = nil
            store.toast = "Build finished"
            store.refreshLibrary()
        } catch {
            fail(gameId: gameId, message: error.localizedDescription)
        }
    }

    private func fail(gameId: String, message: String) {
        guard let store else { return }
        resetGame(gameId: gameId, status: "Build needed", ready: false)
        store.buildHistory.insert(
            BuildHistoryRecord(id: UUID().uuidString, title: store.game(id: gameId)?.title ?? gameId,
                               outcome: "Failed", finishedAt: Date()),
            at: 0
        )
        store.buildNow = nil
        store.toast = message
        refreshWaiting()
    }

    private func resetGame(gameId: String, status: String, ready: Bool) {
        guard let store, let index = store.games.firstIndex(where: { $0.id == gameId }) else { return }
        store.games[index].building = false
        store.games[index].queued = false
        store.games[index].ready = ready
        store.games[index].status = status
        store.games[index].buildPercent = ready ? 100 : -1
        store.games[index].buildDetail = ""
    }

    private func drainQueue() {
        guard let next = queue.first else {
            refreshWaiting()
            return
        }
        queue.removeFirst()
        refreshWaiting()
        start(gameId: next)
    }

    private func refreshWaiting() {
        guard let store else { return }
        store.buildWaiting = queue.enumerated().compactMap { place, id in
            guard let game = store.game(id: id) else { return nil }
            return BuildWaiting(id: id, title: game.title, place: place + 1)
        }
        for (place, id) in queue.enumerated() {
            if let index = store.games.firstIndex(where: { $0.id == id }) {
                store.games[index].queued = true
                store.games[index].queuePlace = place + 1
                store.games[index].status = "Queued"
                store.games[index].buildDetail = "Place \(place + 1)"
            }
        }
    }

    private func resolveRom(gameId: String) -> URL? {
        guard let store else { return nil }
        let fm = FileManager.default
        if let game = store.game(id: gameId), let path = game.playPath {
            var isDir: ObjCBool = false
            if fm.fileExists(atPath: path, isDirectory: &isDir) {
                if isDir.boolValue {
                    let rom = URL(fileURLWithPath: path, isDirectory: true)
                        .appendingPathComponent("game.3ds")
                    if fm.fileExists(atPath: rom.path) { return rom }
                } else {
                    return URL(fileURLWithPath: path)
                }
            }
        }
        if let packs = store.folders.packsURL {
            let rom = packs.appendingPathComponent(gameId, isDirectory: true)
                .appendingPathComponent("game.3ds")
            if fm.fileExists(atPath: rom.path) { return rom }
        }
        return nil
    }

    /// Copy installed `{TITLE}.dylib` into the pack as `title.dylib`.
    /// Loose dumps get a new pack folder under packs when possible.
    private func adoptBuild(gameId: String) throws {
        guard let store else { return }
        let fm = FileManager.default
        let home = fm.homeDirectoryForCurrentUser
        let installed = home
            .appendingPathComponent("Library/Application Support/3dsrecomp", isDirectory: true)
            .appendingPathComponent("\(gameId.uppercased()).dylib")
        guard fm.fileExists(atPath: installed.path) else {
            throw BuildRunnerError.missingLibrary(installed.path)
        }

        let pack = try ensurePackFolder(gameId: gameId)
        let dest = pack.appendingPathComponent("title.dylib")
        if fm.fileExists(atPath: dest.path) {
            try fm.removeItem(at: dest)
        }
        try fm.copyItem(at: installed, to: dest)

        let stamp = pack.appendingPathComponent("built.txt")
        try "\(ISO8601DateFormatter().string(from: Date()))\n".write(to: stamp, atomically: true, encoding: .utf8)

        store.rememberPlayPath(gameId: gameId, url: pack)
    }

    private func ensurePackFolder(gameId: String) throws -> URL {
        guard let store else {
            throw BuildRunnerError.missingLibrary("no store")
        }
        let fm = FileManager.default
        if let packs = store.folders.packsURL {
            let pack = packs.appendingPathComponent(gameId.uppercased(), isDirectory: true)
            if !fm.fileExists(atPath: pack.path) {
                try fm.createDirectory(at: pack, withIntermediateDirectories: true)
            }
            let gameRom = pack.appendingPathComponent("game.3ds")
            if !fm.fileExists(atPath: gameRom.path), let rom = resolveRom(gameId: gameId) {
                try fm.copyItem(at: rom, to: gameRom)
            }
            return pack
        }
        // Already a pack path.
        if let path = store.game(id: gameId)?.playPath {
            var isDir: ObjCBool = false
            if fm.fileExists(atPath: path, isDirectory: &isDir), isDir.boolValue {
                return URL(fileURLWithPath: path, isDirectory: true)
            }
        }
        throw BuildRunnerError.noPacksFolder
    }
}

enum BuildRunnerError: LocalizedError {
    case missingLibrary(String)
    case noPacksFolder

    var errorDescription: String? {
        switch self {
        case .missingLibrary(let path):
            return "Build finished but no library at \(path)."
        case .noPacksFolder:
            return "Choose a packs folder before building so the title can be adopted."
        }
    }
}
#endif
