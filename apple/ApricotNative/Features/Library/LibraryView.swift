import SwiftUI

struct LibraryView: View {
    @EnvironmentObject private var store: LauncherStore
    @Environment(\.colorScheme) private var scheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    let onOpenGame: (String) -> Void
    let onOpenBuilds: () -> Void
    let onOpenSettings: () -> Void
    let onPlay: (String) -> Void

    @State private var shelfIndex = 0

    var body: some View {
        GeometryReader { geo in
            VStack(spacing: 0) {
                toolbar(width: geo.size.width)
                filters(width: geo.size.width)
                // Size shelf/grid against the remaining pane, not the whole window.
                GeometryReader { pane in
                    content(size: pane.size)
                }
            }
        }
        .background(OrchardMist.background(scheme).ignoresSafeArea())
        .onAppear { store.syncLiveBuilds() }
        .onChange(of: store.viewMode) { _, mode in
            if HomeViews.shelf(mode) {
                shelfIndex = min(shelfIndex, max(0, store.displayedGames.count - 1))
            }
        }
        .onChange(of: store.displayedGames.map(\.id)) { _, ids in
            shelfIndex = min(shelfIndex, max(0, ids.count - 1))
        }
    }

    private func toolbar(width: CGFloat) -> some View {
        HStack(spacing: ANSpace.s2) {
            VStack(alignment: .leading, spacing: 2) {
                Text(UiKit.Chrome.appName)
                    .font(ANType.heading)
                    .foregroundStyle(OrchardMist.text(scheme))
                Text(store.libraryCountLabel)
                    .font(ANType.caption)
                    .foregroundStyle(OrchardMist.muted(scheme))
            }
            Spacer()
            if HomeViews.zooms(store.viewMode) {
                HStack(spacing: ANSpace.s1) {
                    ANToolbarIcon(systemImage: "minus.magnifyingglass", accessibilityLabel: "Zoom out") {
                        store.stepZoom(direction: -1, widthDp: width)
                    }
                    ANToolbarIcon(systemImage: "plus.magnifyingglass", accessibilityLabel: "Zoom in") {
                        store.stepZoom(direction: 1, widthDp: width)
                    }
                }
            }
            ANToolbarIcon(systemImage: UiKit.Icon.build.sf, accessibilityLabel: UiKit.Chrome.buildsTitle, action: onOpenBuilds)
            ANToolbarIcon(systemImage: UiKit.Icon.settings.sf, accessibilityLabel: UiKit.Chrome.settingsTitle, action: onOpenSettings)
        }
        .padding(.horizontal, pagePadding(width))
        .padding(.vertical, ANSpace.s2)
        .frame(minHeight: 56)
    }

    private func filters(width: CGFloat) -> some View {
        VStack(spacing: ANSpace.s2) {
            HStack(spacing: ANSpace.s2) {
                Image(systemName: "magnifyingglass")
                    .foregroundStyle(OrchardMist.muted(scheme))
                TextField(UiKit.Chrome.librarySearchHint, text: $store.query)
                    .textFieldStyle(.plain)
                    .font(ANType.body)
            }
            .padding(.horizontal, ANSpace.s3)
            .frame(height: 40)
            .background(OrchardMist.card(scheme))
            .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusControl, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: ANSpace.radiusControl, style: .continuous)
                    .stroke(OrchardMist.stroke(scheme), lineWidth: 1)
            )

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: ANSpace.s2) {
                    ForEach(LibraryFilter.allCases) { filter in
                        ANChip(title: filter.label, selected: store.filter == filter) {
                            store.filter = filter
                        }
                    }
                    Divider().frame(height: 24)
                    ForEach(LibraryViewMode.allCases) { mode in
                        ANChip(title: mode.label, selected: store.viewMode == mode) {
                            store.viewMode = mode
                        }
                    }
                }
            }
        }
        .padding(.horizontal, pagePadding(width))
        .padding(.bottom, ANSpace.s3)
    }

    @ViewBuilder
    private func content(size: CGSize) -> some View {
        if store.displayedGames.isEmpty {
            ScrollView {
                ANEmptyState(
                    title: store.games.isEmpty ? UiKit.Chrome.setupLibraryTitle : UiKit.Chrome.noMatchesTitle,
                    message: store.games.isEmpty
                        ? UiKit.Chrome.setupLibraryBody
                        : UiKit.Chrome.noMatchesBody,
                    primaryTitle: store.games.isEmpty ? UiKit.Chrome.choosePacksFolder : nil,
                    primaryAction: store.games.isEmpty ? { store.performAction("choose-packs-folder") } : nil
                )
                .padding(.top, ANSpace.s6)
            }
        } else {
            switch store.viewMode {
            case .grid:
                gridView(width: size.width, coversOnly: false)
            case .covers:
                gridView(width: size.width, coversOnly: true)
            case .compact:
                compactView(width: size.width)
            case .row:
                shelfView(size: size, carousel: false)
            case .carousel:
                shelfView(size: size, carousel: true)
            }
        }
    }

    // MARK: - Grid / Covers

    private func gridView(width: CGFloat, coversOnly: Bool) -> some View {
        let mode: LibraryViewMode = coversOnly ? .covers : .grid
        let gap = HomeViews.cellGap(for: mode)
        let cols = HomeViews.columns(mode, widthDp: width, zoom: store.zoom)
        let cell = LibraryCovers.cellDp(widthDp: width, columns: cols, gapDp: gap)
        let art = LibraryCovers.artDp(cell)
        // Fixed columns from full window width so covers grow (no 900dp phone cap).
        let columns = Array(repeating: GridItem(.fixed(cell), spacing: gap), count: cols)

        return ScrollView {
            LazyVGrid(columns: columns, spacing: coversOnly ? gap : ANSpace.s4) {
                ForEach(store.displayedGames) { game in
                    CoverCell(
                        game: game,
                        size: art,
                        showsTitle: !coversOnly,
                        onTap: { onOpenGame(game.id) },
                        onPlay: game.ready ? { onPlay(game.id) } : nil
                    )
                    .frame(width: cell, alignment: .leading)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, pagePadding(width))
            .padding(.bottom, ANSpace.s8)
            .animation(.easeOut(duration: 0.18), value: cols)
        }
        .simultaneousGesture(zoomMagnify(width: width))
    }

    // MARK: - Compact

    private func compactView(width: CGFloat) -> some View {
        let cols = HomeViews.columns(.compact, widthDp: width)
        let art: CGFloat = width < 600 ? 52 : 48
        let columns = Array(repeating: GridItem(.flexible(), spacing: ANSpace.s3), count: cols)

        return ScrollView {
            LazyVGrid(columns: columns, spacing: 10) {
                ForEach(store.displayedGames) { game in
                    Button {
                        onOpenGame(game.id)
                    } label: {
                        HStack(spacing: 12) {
                            CoverCell(game: game, size: art, showsTitle: false, onTap: { onOpenGame(game.id) })
                            VStack(alignment: .leading, spacing: 2) {
                                Text(game.title)
                                    .font(ANType.body.weight(.semibold))
                                    .foregroundStyle(OrchardMist.text(scheme))
                                    .lineLimit(1)
                                if game.building {
                                    Text(game.buildDetail.isEmpty ? game.status : game.buildDetail)
                                        .font(ANType.small)
                                        .foregroundStyle(OrchardMist.muted(scheme))
                                        .lineLimit(1)
                                } else {
                                    Text(game.playedLabel)
                                        .font(ANType.caption)
                                        .foregroundStyle(OrchardMist.muted(scheme))
                                        .lineLimit(1)
                                }
                            }
                            Spacer(minLength: 0)
                            if game.ready {
                                Image(systemName: "play.circle.fill")
                                    .foregroundStyle(OrchardMist.primary)
                                    .onTapGesture { onPlay(game.id) }
                            }
                        }
                        .padding(.horizontal, 9)
                        .padding(.vertical, 8)
                        .frame(minHeight: width < 600 ? 70 : 64, alignment: .leading)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(OrchardMist.card(scheme))
                        .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusCard, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: ANSpace.radiusCard, style: .continuous)
                                .stroke(OrchardMist.stroke(scheme), lineWidth: 1)
                        )
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, pagePadding(width))
            .padding(.bottom, ANSpace.s8)
        }
    }

    // MARK: - Row / Carousel shelf

    private func shelfView(size: CGSize, carousel: Bool) -> some View {
        let mode: LibraryViewMode = carousel ? .carousel : .row
        let detailsReserve: CGFloat = carousel ? 150 : 130
        let big = HomeViews.fittedShelfCover(mode, stageSize: size, detailsReserve: detailsReserve)
        let small = HomeViews.smallCover(mode, big: big)
        let gap: CGFloat = carousel ? 16 : 14
        let games = store.displayedGames
        let selected = games.indices.contains(shelfIndex) ? games[shelfIndex] : games.first

        return VStack(spacing: ANSpace.s3) {
            HomeShelfView(
                games: games,
                carousel: carousel,
                big: big,
                small: small,
                gap: gap,
                selectedIndex: $shelfIndex,
                onOpen: onOpenGame,
                onPlay: { onPlay($0) }
            )
            .frame(maxWidth: .infinity)
            .frame(height: big + 16)

            if let selected {
                VStack(alignment: carousel ? .center : .leading, spacing: ANSpace.s2) {
                    Text(selected.title)
                        .font(ANType.heading)
                        .foregroundStyle(OrchardMist.text(scheme))
                        .multilineTextAlignment(carousel ? .center : .leading)
                        .lineLimit(2)
                    Text("\(selected.status) · \(selected.playedLabel)")
                        .font(ANType.small)
                        .foregroundStyle(OrchardMist.muted(scheme))
                    HStack(spacing: ANSpace.s2) {
                        if selected.ready {
                            ANButton(title: "Play", kind: .primary, systemImage: "play.fill") {
                                onPlay(selected.id)
                            }
                            .frame(maxWidth: 180)
                        } else if !selected.building {
                            ANButton(title: "Build", kind: .tonal, systemImage: "hammer") {
                                onOpenGame(selected.id)
                            }
                            .frame(maxWidth: 180)
                        }
                        ANButton(title: "Details", kind: .soft, systemImage: "info.circle") {
                            onOpenGame(selected.id)
                        }
                        .frame(maxWidth: 160)
                    }
                    .frame(maxWidth: .infinity, alignment: carousel ? .center : .leading)
                }
                .padding(.horizontal, pagePadding(size.width))
                .frame(maxWidth: .infinity, alignment: carousel ? .center : .leading)
                .animation(.easeOut(duration: 0.15), value: selected.id)
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
    }

    // MARK: - helpers

    private func zoomMagnify(width: CGFloat) -> some Gesture {
        MagnificationGesture()
            .onEnded { value in
                if value > 1.08 {
                    store.stepZoom(direction: -1, widthDp: width) // pinch out → fewer columns
                } else if value < 0.92 {
                    store.stepZoom(direction: 1, widthDp: width)
                }
            }
    }

    private func pagePadding(_ width: CGFloat) -> CGFloat {
        width < 360 ? LibraryCovers.sideNarrowDp : LibraryCovers.sideDp
    }
}
