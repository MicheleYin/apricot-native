import Foundation

#if os(macOS)
/// Locates `3dsrecomp` (crate `recomp3ds`) the way `PlayHostLocator` finds the host.
enum BuildHostLocator {
    static let envKey = "APRICOT_RECOMP"
    /// Cargo `[[bin]]` name from `recompiler/Cargo.toml`.
    static let bundledName = "3dsrecomp"

    static func locate() -> URL? {
        if let override = ProcessInfo.processInfo.environment[envKey], !override.isEmpty {
            let url = URL(fileURLWithPath: override)
            if FileManager.default.isExecutableFile(atPath: url.path) {
                return url
            }
        }

        for name in [bundledName, "recomp3ds"] {
            if let bundled = Bundle.main.url(forAuxiliaryExecutable: name),
               FileManager.default.isExecutableFile(atPath: bundled.path) {
                return bundled
            }

            if let macos = Bundle.main.executableURL?.deletingLastPathComponent()
                .appendingPathComponent(name),
               FileManager.default.isExecutableFile(atPath: macos.path) {
                return macos
            }

            let helpers = Bundle.main.bundleURL
                .appendingPathComponent("Contents/Helpers/\(name)", isDirectory: false)
            if FileManager.default.isExecutableFile(atPath: helpers.path) {
                return helpers
            }

            if let resourceURL = Bundle.main.resourceURL {
                let resource = resourceURL.appendingPathComponent("Host/\(name)", isDirectory: false)
                if FileManager.default.isExecutableFile(atPath: resource.path) {
                    return resource
                }
            }
        }

        return locateDevBinary()
    }

    private static func locateDevBinary() -> URL? {
        let root = PlayHostLocator.repoRoot()
        let candidates = [
            root?.appendingPathComponent("target/release/3dsrecomp"),
            root?.appendingPathComponent("target/debug/3dsrecomp"),
            root?.appendingPathComponent("target/release/recomp3ds"),
            root?.appendingPathComponent("target/debug/recomp3ds"),
        ].compactMap { $0 }
        for url in candidates where FileManager.default.isExecutableFile(atPath: url.path) {
            return url
        }
        return nil
    }
}
#endif
