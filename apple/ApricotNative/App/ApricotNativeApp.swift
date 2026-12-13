import SwiftUI

@main
struct ApricotNativeApp: App {
    @StateObject private var store = LauncherStore()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(store)
                .onAppear {
                    PlayBridge.shared.attach(store: store)
                }
                #if os(macOS)
                .frame(minWidth: 780, minHeight: 520)
                #endif
        }
        #if os(macOS)
        .defaultSize(width: 1100, height: 720)
        .commands {
            CommandGroup(replacing: .newItem) {}
            CommandMenu("Library") {
                Button("Settings") {
                    // Navigation is view-owned; keyboard routing lands with host wiring.
                }
                .keyboardShortcut(",", modifiers: .command)
            }
        }
        #endif
    }
}
