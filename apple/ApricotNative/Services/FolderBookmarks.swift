import Foundation

/// Persists packs / originals roots with security-scoped bookmarks (Apple sandbox).
/// Mirrors Android `FolderLocations` keys conceptually.
@MainActor
final class FolderBookmarks: ObservableObject {
    static let shared = FolderBookmarks()

    static let packsKey = "apricot.packsFolder"
    static let originalsKey = "apricot.originalsFolder"
    private static let packsBookmarkKey = "apricot.packsBookmark"
    private static let originalsBookmarkKey = "apricot.originalsBookmark"

    @Published private(set) var packsURL: URL?
    @Published private(set) var originalsURL: URL?

    private var packsAccessing = false
    private var originalsAccessing = false

    init() {
        packsURL = restore(pathKey: Self.packsKey, bookmarkKey: Self.packsBookmarkKey)
        originalsURL = restore(pathKey: Self.originalsKey, bookmarkKey: Self.originalsBookmarkKey)
        startAccessing()
    }

    /// Originals fall back to packs when unset (Android `FolderLocations.originalsRoot`).
    var effectiveOriginalsURL: URL? {
        originalsURL ?? packsURL
    }

    func setPacks(_ url: URL) {
        stopAccessingPacks()
        packsURL = url
        persist(url: url, pathKey: Self.packsKey, bookmarkKey: Self.packsBookmarkKey)
        packsAccessing = startScopedAccess(url)
    }

    func setOriginals(_ url: URL) {
        stopAccessingOriginals()
        originalsURL = url
        persist(url: url, pathKey: Self.originalsKey, bookmarkKey: Self.originalsBookmarkKey)
        originalsAccessing = startScopedAccess(url)
    }

    private func startAccessing() {
        if let packsURL { packsAccessing = startScopedAccess(packsURL) }
        if let originalsURL { originalsAccessing = startScopedAccess(originalsURL) }
    }

    private func stopAccessingPacks() {
        if packsAccessing, let packsURL { stopScopedAccess(packsURL) }
        packsAccessing = false
    }

    private func stopAccessingOriginals() {
        if originalsAccessing, let originalsURL { stopScopedAccess(originalsURL) }
        originalsAccessing = false
    }

    private func startScopedAccess(_ url: URL) -> Bool {
        #if os(macOS)
        return url.startAccessingSecurityScopedResource()
        #else
        return url.startAccessingSecurityScopedResource()
        #endif
    }

    private func stopScopedAccess(_ url: URL) {
        url.stopAccessingSecurityScopedResource()
    }

    private func persist(url: URL, pathKey: String, bookmarkKey: String) {
        UserDefaults.standard.set(url.path, forKey: pathKey)
        do {
            #if os(macOS)
            let data = try url.bookmarkData(
                options: .withSecurityScope,
                includingResourceValuesForKeys: nil,
                relativeTo: nil
            )
            #else
            let data = try url.bookmarkData(
                options: [],
                includingResourceValuesForKeys: nil,
                relativeTo: nil
            )
            #endif
            UserDefaults.standard.set(data, forKey: bookmarkKey)
        } catch {
            // Path-only fallback still helps non-sandboxed debug runs.
        }
    }

    private func restore(pathKey: String, bookmarkKey: String) -> URL? {
        if let data = UserDefaults.standard.data(forKey: bookmarkKey) {
            var isStale = false
            #if os(macOS)
            let options: URL.BookmarkResolutionOptions = [.withSecurityScope, .withoutUI]
            #else
            let options: URL.BookmarkResolutionOptions = [.withoutUI]
            #endif
            if let url = try? URL(
                resolvingBookmarkData: data,
                options: options,
                relativeTo: nil,
                bookmarkDataIsStale: &isStale
            ) {
                return url
            }
        }
        if let path = UserDefaults.standard.string(forKey: pathKey), !path.isEmpty {
            return URL(fileURLWithPath: path, isDirectory: true)
        }
        return nil
    }
}
