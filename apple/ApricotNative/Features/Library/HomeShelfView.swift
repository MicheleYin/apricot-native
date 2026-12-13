import SwiftUI

/// Selection-aware Row / Carousel strip — mirrors Android `HomeShelf`.
struct HomeShelfView: View {
    let games: [GameItem]
    let carousel: Bool
    let big: CGFloat
    let small: CGFloat
    let gap: CGFloat
    @Binding var selectedIndex: Int
    let onOpen: (String) -> Void
    let onPlay: ((String) -> Void)?

    @State private var position: CGFloat = 0
    @State private var dragOrigin: CGFloat = 0
    @State private var dragging = false

    var body: some View {
        GeometryReader { geo in
            let height = max(big + 8, small + 8)
            ZStack(alignment: carousel ? .center : .leading) {
                ForEach(Array(games.enumerated()), id: \.element.id) { index, game in
                    let distance = CGFloat(index) - position
                    let coverSize = HomeViews.size(distance: distance, big: big, small: small)
                    let scale = coverSize / max(big, 1)
                    let x = carousel
                        ? HomeViews.carouselX(distance: distance, big: big, small: small, gap: gap)
                        : HomeViews.rowX(distance: distance, big: big, small: small, gap: gap)
                    let alpha: CGFloat = {
                        if carousel { return 1 }
                        return distance < 0 ? max(0, 1 + distance) : 1
                    }()

                    CoverCell(
                        game: game,
                        size: big,
                        showsTitle: false,
                        onTap: {
                            if index == selectedIndex {
                                onOpen(game.id)
                            } else {
                                select(index, animate: true)
                            }
                        },
                        onPlay: game.ready ? { onPlay?(game.id) } : nil
                    )
                    .scaleEffect(scale, anchor: carousel ? .center : UnitPoint(x: 0, y: 1))
                    .opacity(alpha)
                    .offset(x: carousel ? x : x)
                    .zIndex(Double(1000 - abs(distance) * 10))
                    .allowsHitTesting(abs(distance) < 1.35)
                }
            }
            .frame(width: geo.size.width, height: height, alignment: carousel ? .center : .leading)
            .padding(.leading, carousel ? 0 : pageLead(in: geo.size.width))
            .contentShape(Rectangle())
            .highPriorityGesture(dragGesture(width: geo.size.width))
            .onAppear {
                position = CGFloat(selectedIndex)
            }
            .onChange(of: selectedIndex) { _, next in
                if !dragging {
                    withAnimation(.easeOut(duration: carousel ? 0.20 : 0.15)) {
                        position = CGFloat(next)
                    }
                }
            }
            .onChange(of: games.map(\.id)) { _, _ in
                let clamped = min(selectedIndex, max(0, games.count - 1))
                if clamped != selectedIndex { selectedIndex = clamped }
                position = CGFloat(clamped)
            }
        }
        .frame(height: big + 16)
    }

    private func pageLead(in width: CGFloat) -> CGFloat {
        width < 360 ? LibraryCovers.sideNarrowDp : LibraryCovers.sideDp
    }

    private func select(_ index: Int, animate: Bool) {
        let next = max(0, min(games.count - 1, index))
        selectedIndex = next
        if animate {
            withAnimation(.easeOut(duration: carousel ? 0.20 : 0.15)) {
                position = CGFloat(next)
            }
        } else {
            position = CGFloat(next)
        }
    }

    private func dragGesture(width: CGFloat) -> some Gesture {
        DragGesture(minimumDistance: 8)
            .onChanged { value in
                if !dragging {
                    dragging = true
                    dragOrigin = position
                }
                let stride = max(1, (big + small) / 2 + gap)
                let next = dragOrigin - value.translation.width / stride
                position = max(0, min(CGFloat(max(0, games.count - 1)), next))
            }
            .onEnded { value in
                let stride = max(1, (big + small) / 2 + gap)
                let velocity = -value.predictedEndTranslation.width / stride
                    + (dragOrigin - position) // residual
                let predicted = (value.translation.width / stride)
                // Prefer Android settle(position, velocity, count).
                let vx = -value.velocity.width / max(1, stride * 60) // rough → index/sec scale
                let target = HomeViews.settle(
                    position: position,
                    velocity: vx.isFinite ? vx : 0,
                    count: games.count
                )
                dragging = false
                _ = predicted
                select(target, animate: true)
            }
    }
}
