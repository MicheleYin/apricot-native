import SwiftUI
#if os(macOS)
import AppKit
import UniformTypeIdentifiers
#endif

/// Mirrors Android `GamePage`: wide (≥600) left overview + right hub/area;
/// narrow stacked overview + area tiles (push into an area).
struct GameDetailView: View {
    @EnvironmentObject private var store: LauncherStore
    @Environment(\.colorScheme) private var scheme
    let gameId: String
    let onPlay: (String) -> Void
    let onBuild: (String) -> Void
    let onOpenArea: (String, String) -> Void
    let onOpenBuilds: () -> Void

    /// Wide mode keeps the area on the right instead of navigating away.
    @State private var wideAreaId: String?

    private var game: GameItem? { store.game(id: gameId) }
    private var hubAreas: [GameArea] { GameArea.all.filter { !$0.quiet } }
    private var advancedArea: GameArea? { GameArea.all.first { $0.quiet } }

    private static let wideThreshold: CGFloat = 600
    private static let threeColThreshold: CGFloat = 900
    private static let overviewWidth: CGFloat = 210

    var body: some View {
        Group {
            if let game {
                GeometryReader { geo in
                    let wide = geo.size.width >= Self.wideThreshold
                    Group {
                        if wide {
                            wideLayout(game: game, width: geo.size.width)
                        } else {
                            narrowLayout(game: game)
                        }
                    }
                    .onAppear { if !wide { wideAreaId = nil } }
                    .onChange(of: wide) { _, isWide in
                        if !isWide { wideAreaId = nil }
                    }
                }
            } else {
                ANEmptyState(title: "Missing title", message: "This pack is no longer in the library.")
            }
        }
        .background(OrchardMist.background(scheme).ignoresSafeArea())
        .navigationTitle(wideAreaId == nil ? (game?.title ?? "Game") : "")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .onChange(of: gameId) { _, _ in
            wideAreaId = nil
        }
        .onChange(of: game?.ready) { _, ready in
            if ready != true, let open = wideAreaId, open != "build" {
                wideAreaId = nil
            }
        }
        .onChange(of: game?.building) { _, building in
            if building == true, let open = wideAreaId, open != "build" {
                wideAreaId = nil
            }
        }
    }

    // MARK: - Wide (≥600)

    private func wideLayout(game: GameItem, width: CGFloat) -> some View {
        HStack(alignment: .top, spacing: 0) {
            overviewPanel(game)
                .frame(width: Self.overviewWidth)
                .frame(maxHeight: .infinity, alignment: .top)
                .background(OrchardMist.card(scheme).opacity(0.55))
                .overlay(alignment: .trailing) {
                    Rectangle()
                        .fill(OrchardMist.stroke(scheme))
                        .frame(width: 1)
                }

            Group {
                if let areaId = wideAreaId,
                   let area = GameArea.all.first(where: { $0.id == areaId }) {
                    wideAreaPane(game: game, area: area)
                } else {
                    ScrollView {
                        VStack(alignment: .leading, spacing: ANSpace.s3) {
                            ANSectionLabel(title: "Game areas")
                            areaHub(
                                wideTile: true,
                                columns: width >= Self.threeColThreshold ? 3 : 2,
                                openInPlace: true
                            )
                        }
                        .padding(ANSpace.s5)
                        .padding(.bottom, ANSpace.s8)
                    }
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    private func wideAreaPane(game: GameItem, area: GameArea) -> some View {
        VStack(spacing: 0) {
            HStack(spacing: ANSpace.s3) {
                Button {
                    wideAreaId = nil
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 15, weight: .semibold))
                        .frame(width: 36, height: 36)
                        .background(OrchardMist.card(scheme))
                        .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusControl, style: .continuous))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Back to game areas")

                VStack(alignment: .leading, spacing: 2) {
                    Text(area.title)
                        .font(ANType.heading)
                        .foregroundStyle(OrchardMist.text(scheme))
                    Text(area.line)
                        .font(ANType.small)
                        .foregroundStyle(OrchardMist.muted(scheme))
                        .lineLimit(1)
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, ANSpace.s4)
            .padding(.vertical, ANSpace.s3)
            .overlay(alignment: .bottom) {
                Rectangle().fill(OrchardMist.stroke(scheme)).frame(height: 1)
            }

            GameAreaDetailView(game: game, area: area, embedded: true)
        }
    }

    private func overviewPanel(_ game: GameItem) -> some View {
        VStack(alignment: .leading, spacing: ANSpace.s3) {
            CoverCell(game: game, size: 132, showsTitle: false, onTap: {})
                .frame(maxWidth: .infinity)

            Text(game.title)
                .font(ANType.heading)
                .foregroundStyle(OrchardMist.text(scheme))
                .lineLimit(2)
                .frame(maxWidth: .infinity, alignment: .leading)

            Text("Title ID · \(game.id)")
                .font(ANType.caption)
                .foregroundStyle(OrchardMist.muted(scheme))

            if !game.ready || game.building {
                Text(game.status)
                    .font(ANType.small.weight(.semibold))
                    .foregroundStyle(game.ready ? OrchardMist.leaf(scheme) : OrchardMist.accent(scheme))
            }

            if game.building {
                ProgressView(value: Double(max(game.buildPercent, 0)), total: 100)
                    .tint(OrchardMist.primary)
                Text(game.buildDetail.isEmpty ? "Building…" : game.buildDetail)
                    .font(ANType.caption)
                    .foregroundStyle(OrchardMist.muted(scheme))
                Button("Open Builds") { onOpenBuilds() }
                    .font(ANType.small.weight(.semibold))
                    .foregroundStyle(OrchardMist.accent(scheme))
            }

            Text(game.playedLabel)
                .font(ANType.small)
                .foregroundStyle(OrchardMist.muted(scheme))

            Spacer(minLength: ANSpace.s3)

            primaryButton(game)
            #if os(macOS)
            Text(game.ready ? playHint(for: game) : buildHint)
                .font(ANType.caption)
                .foregroundStyle(OrchardMist.muted(scheme))
                .fixedSize(horizontal: false, vertical: true)
            #endif
        }
        .padding(ANSpace.s3)
    }

    // MARK: - Narrow (<600)

    private func narrowLayout(game: GameItem) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: ANSpace.s4) {
                narrowOverview(game)
                ANSectionLabel(title: "Game areas")
                areaHub(wideTile: false, columns: 2, openInPlace: false)
            }
            .padding(.horizontal, ANSpace.s4)
            .padding(.bottom, ANSpace.s8)
        }
    }

    private func narrowOverview(_ game: GameItem) -> some View {
        ANCard {
            VStack(alignment: .leading, spacing: ANSpace.s3) {
                CoverCell(game: game, size: 120, showsTitle: false, onTap: {})
                    .frame(maxWidth: .infinity)

                Text(game.title)
                    .font(ANType.heading)
                    .foregroundStyle(OrchardMist.text(scheme))
                    .lineLimit(2)

                Text("Title ID  ·  \(game.id)")
                    .font(ANType.small)
                    .foregroundStyle(OrchardMist.muted(scheme))

                if !game.ready || game.building {
                    Text(game.status)
                        .font(ANType.small.weight(.semibold))
                        .foregroundStyle(game.ready ? OrchardMist.leaf(scheme) : OrchardMist.accent(scheme))
                }

                if game.building {
                    ProgressView(value: Double(max(game.buildPercent, 0)), total: 100)
                        .tint(OrchardMist.primary)
                    Text(game.buildDetail.isEmpty ? "Building…" : game.buildDetail)
                        .font(ANType.caption)
                        .foregroundStyle(OrchardMist.muted(scheme))
                    ANButton(title: "Open Builds", kind: .tonal, systemImage: "hammer") {
                        onOpenBuilds()
                    }
                }

                Text(game.playedLabel)
                    .font(ANType.small)
                    .foregroundStyle(OrchardMist.muted(scheme))

                primaryButton(game)
            }
        }
    }

    // MARK: - Shared

    @ViewBuilder
    private func primaryButton(_ game: GameItem) -> some View {
        if game.ready {
            ANButton(title: "Play", kind: .primary, systemImage: "play.fill") {
                onPlay(game.id)
            }
        } else if game.building {
            ANButton(title: "Building…", kind: .tonal, systemImage: "hammer") {
                onOpenBuilds()
            }
        } else {
            ANButton(title: "Build", kind: .primary, systemImage: "hammer") {
                onBuild(game.id)
            }
        }
    }

    private func areaHub(wideTile: Bool, columns: Int, openInPlace: Bool) -> some View {
        let gap = ANSpace.s2
        let grid = Array(repeating: GridItem(.flexible(), spacing: gap), count: max(2, columns))
        return VStack(alignment: .leading, spacing: gap) {
            LazyVGrid(columns: grid, spacing: gap) {
                ForEach(hubAreas) { area in
                    areaTile(area, wideTile: wideTile, openInPlace: openInPlace)
                }
            }
            if let advanced = advancedArea {
                areaTile(advanced, wideTile: wideTile, openInPlace: openInPlace)
            }
        }
    }

    private func areaTile(_ area: GameArea, wideTile: Bool, openInPlace: Bool) -> some View {
        let enabled = areaEnabled(area)
        return Button {
            guard enabled else { return }
            if openInPlace {
                wideAreaId = area.id
            } else {
                onOpenArea(gameId, area.id)
            }
        } label: {
            Group {
                if wideTile {
                    HStack(alignment: .center, spacing: ANSpace.s2) {
                        areaIcon(area)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(area.title)
                                .font(ANType.body.weight(.bold))
                                .foregroundStyle(OrchardMist.text(scheme))
                                .lineLimit(1)
                            Text(area.line)
                                .font(ANType.small)
                                .foregroundStyle(OrchardMist.muted(scheme))
                                .lineLimit(1)
                        }
                        Spacer(minLength: 0)
                    }
                    .frame(minHeight: 76, alignment: .center)
                } else {
                    VStack(alignment: .leading, spacing: ANSpace.s2) {
                        areaIcon(area)
                        Text(area.title)
                            .font(ANType.body.weight(.bold))
                            .foregroundStyle(OrchardMist.text(scheme))
                            .lineLimit(1)
                        Text(area.line)
                            .font(ANType.small)
                            .foregroundStyle(OrchardMist.muted(scheme))
                            .lineLimit(2)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .frame(maxWidth: .infinity, minHeight: 112, alignment: .topLeading)
                }
            }
            .padding(ANSpace.s3)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(area.quiet ? Color.clear : OrchardMist.card(scheme))
            .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusCard, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: ANSpace.radiusCard, style: .continuous)
                    .stroke(area.quiet ? Color.clear : OrchardMist.stroke(scheme), lineWidth: 1)
            )
            .opacity(enabled ? 1 : 0.55)
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }

    private func areaIcon(_ area: GameArea) -> some View {
        Image(systemName: area.systemImage)
            .font(.system(size: 16, weight: .semibold))
            .foregroundStyle(OrchardMist.text(scheme))
            .frame(width: 36, height: 36)
            .background(OrchardMist.tint(scheme))
            .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusControl, style: .continuous))
    }

    private func areaEnabled(_ area: GameArea) -> Bool {
        // Android / Peanuts: Build stays reachable; other areas need a ready pack
        // and no in-flight compile.
        if area.id == "build" { return true }
        guard let game else { return false }
        return game.ready && !game.building
    }

    #if os(macOS)
    private func playHint(for game: GameItem) -> String {
        if store.resolvePlayPath(gameId: game.id) != nil {
            return PlayBridge.shared.isAvailable
                ? "Opens the MoltenVK host in a separate window. Esc pauses."
                : "Host binary missing — run apple/scripts/bundle_host.sh or cargo build -p pocket-native."
        }
        return "Play needs a pack folder with game.3ds."
    }

    private var buildHint: String {
        BuildHostLocator.locate() != nil
            ? "Runs 3dsrecomp for aarch64-apple-darwin and adopts title.dylib into the pack."
            : "3dsrecomp missing — bash apple/scripts/bundle_recomp.sh (or APRICOT_RECOMP)."
    }
    #endif
}
