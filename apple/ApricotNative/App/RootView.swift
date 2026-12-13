import SwiftUI

struct RootView: View {
    @EnvironmentObject private var store: LauncherStore
    @Environment(\.colorScheme) private var scheme
    @State private var path = NavigationPath()
    @State private var playAlert: String?

    private let playBridge: PlayBridging = PlayBridge.shared

    var body: some View {
        NavigationStack(path: $path) {
            LibraryView(
                onOpenGame: { path.append(AppRoute.game($0)) },
                onOpenBuilds: { path.append(AppRoute.builds) },
                onOpenSettings: { path.append(AppRoute.settings) },
                onPlay: play
            )
            .navigationDestination(for: AppRoute.self) { route in
                switch route {
                case .game(let id):
                    GameDetailView(
                        gameId: id,
                        onPlay: play,
                        onBuild: { store.enqueueBuild($0) },
                        onOpenArea: { gameId, areaId in
                            path.append(AppRoute.gameArea(gameId: gameId, areaId: areaId))
                        },
                        onOpenBuilds: { path.append(AppRoute.builds) }
                    )
                case .gameArea(let gameId, let areaId):
                    if let game = store.game(id: gameId),
                       let area = GameArea.all.first(where: { $0.id == areaId }) {
                        GameAreaDetailView(game: game, area: area)
                    } else {
                        ANEmptyState(title: "Unavailable", message: "That game area could not be opened.")
                    }
                case .builds:
                    BuildsView { gameId in
                        path.append(AppRoute.game(gameId))
                    }
                case .settings:
                    SettingsView()
                case .settingsSection(let id):
                    SettingsSectionView(
                        section: store.settingsSections.first { $0.id == id },
                        onChange: { itemId, value in
                            store.updateSetting(sectionId: id, itemId: itemId, value: value)
                        },
                        onAction: { store.performAction($0) }
                    )
                }
            }
        }
        .tint(OrchardMist.primary)
        .alert("Play", isPresented: Binding(
            get: { playAlert != nil },
            set: { if !$0 { playAlert = nil } }
        )) {
            Button("OK", role: .cancel) { playAlert = nil }
        } message: {
            Text(playAlert ?? "")
        }
        .overlay(alignment: .bottom) {
            if let toast = store.toast {
                Text(toast)
                    .font(ANType.small.weight(.semibold))
                    .padding(.horizontal, ANSpace.s4)
                    .padding(.vertical, ANSpace.s3)
                    .foregroundStyle(OrchardMist.onPrimary)
                    .background(OrchardMist.primary)
                    .clipShape(Capsule())
                    .padding(.bottom, ANSpace.s6)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    .onAppear {
                        Task {
                            try? await Task.sleep(nanoseconds: 2_000_000_000)
                            if store.toast == toast {
                                store.toast = nil
                            }
                        }
                    }
            }
        }
        .animation(.easeInOut(duration: 0.2), value: store.toast)
    }

    private func play(_ gameId: String) {
        Task {
            do {
                try await playBridge.play(gameId: gameId)
            } catch {
                playAlert = error.localizedDescription
            }
        }
    }
}
