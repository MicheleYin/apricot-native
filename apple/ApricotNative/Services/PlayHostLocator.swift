import Foundation

#if os(macOS)
/// Locates the Rust MoltenVK play host (`pocket-native` / `apricot-native-host`).
enum PlayHostLocator {
    static let bundledName = "apricot-native-host"
    static let envKey = "APRICOT_HOST"

    /// Search order matches how Android ships `libapricotnative` inside the APK:
    /// 1. `APRICOT_HOST` override
    /// 2. App bundle `Contents/MacOS/apricot-native-host`
    /// 3. App bundle `Contents/Helpers/apricot-native-host`
    /// 4. Repo `target/{release,debug}/pocket-native` next to Sources (dev)
    static func locate() -> URL? {
        if let override = ProcessInfo.processInfo.environment[envKey], !override.isEmpty {
            let url = URL(fileURLWithPath: override)
            if FileManager.default.isExecutableFile(atPath: url.path) {
                return url
            }
        }

        if let bundled = Bundle.main.url(forAuxiliaryExecutable: bundledName),
           FileManager.default.isExecutableFile(atPath: bundled.path) {
            return bundled
        }

        if let macos = Bundle.main.executableURL?.deletingLastPathComponent()
            .appendingPathComponent(bundledName),
           FileManager.default.isExecutableFile(atPath: macos.path) {
            return macos
        }

        let helpers = Bundle.main.bundleURL
            .appendingPathComponent("Contents/Helpers/\(bundledName)", isDirectory: false)
        if FileManager.default.isExecutableFile(atPath: helpers.path) {
            return helpers
        }

        if let resourceURL = Bundle.main.resourceURL {
            let resourceHost = resourceURL.appendingPathComponent("Host/\(bundledName)", isDirectory: false)
            if FileManager.default.isExecutableFile(atPath: resourceHost.path) {
                return resourceHost
            }
        }

        return locateDevBinary()
    }

    private static func locateDevBinary() -> URL? {
        // apple/ApricotNative/... → repo root is three levels up from Sources parent.
        // Prefer walking from this source file's compile-time path via Bundle resources.
        let candidates = [
            repoRoot()?.appendingPathComponent("target/release/pocket-native"),
            repoRoot()?.appendingPathComponent("target/debug/pocket-native"),
        ].compactMap { $0 }

        for url in candidates where FileManager.default.isExecutableFile(atPath: url.path) {
            return url
        }
        return nil
    }

    /// Best-effort: Xcode often runs from `apple/`; repo root is the parent.
    static func repoRoot() -> URL? {
        if let env = ProcessInfo.processInfo.environment["APRICOT_REPO"], !env.isEmpty {
            return URL(fileURLWithPath: env, isDirectory: true)
        }
        let cwd = URL(fileURLWithPath: FileManager.default.currentDirectoryPath, isDirectory: true)
        let markers = ["Cargo.toml", "frontend/Cargo.toml"]
        var cursor: URL? = cwd
        for _ in 0..<6 {
            guard let dir = cursor else { break }
            if markers.contains(where: {
                FileManager.default.fileExists(atPath: dir.appendingPathComponent($0).path)
            }) {
                return dir
            }
            // Also accept apple/ as cwd → parent is repo.
            if dir.lastPathComponent == "apple",
               FileManager.default.fileExists(atPath: dir.deletingLastPathComponent()
                    .appendingPathComponent("Cargo.toml").path) {
                return dir.deletingLastPathComponent()
            }
            cursor = dir.deletingLastPathComponent()
        }
        return nil
    }
}
#endif
