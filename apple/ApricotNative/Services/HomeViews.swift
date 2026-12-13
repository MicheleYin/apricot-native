import CoreGraphics
import Foundation

/// Port of Android `HomeViews` — column counts, zoom, and shelf geometry.
enum HomeViews {
    static let count = 5

    static func clamp(_ mode: LibraryViewMode) -> LibraryViewMode { mode }

    static func shelf(_ mode: LibraryViewMode) -> Bool {
        mode == .row || mode == .carousel
    }

    static func zooms(_ mode: LibraryViewMode) -> Bool {
        mode == .grid || mode == .covers
    }

    static func cellGap(for mode: LibraryViewMode) -> CGFloat {
        mode == .covers ? 10 : 12
    }

    static func bigCover(
        _ mode: LibraryViewMode,
        contentDp: CGFloat,
        screenHeightDp: CGFloat,
        upright: Bool,
        belowDp: CGFloat
    ) -> CGFloat {
        if upright {
            return (contentDp * (mode == .carousel ? 0.80 : 0.77)).rounded()
        }
        let byWidth = (contentDp * (mode == .carousel ? 0.30 : 0.31)).rounded()
        return max(96, min(byWidth, screenHeightDp - 148 - belowDp))
    }

    static func smallCover(_ mode: LibraryViewMode, big: CGFloat) -> CGFloat {
        (big * (mode == .carousel ? 0.69 : 0.67)).rounded()
    }

    static func fitShelfCover(desiredDp: CGFloat, viewportDp: CGFloat) -> CGFloat {
        viewportDp <= 0 ? desiredDp : max(80, min(desiredDp, viewportDp - 56))
    }

    static func shelfCoverSize(
        _ mode: LibraryViewMode,
        contentDp: CGFloat,
        screenHeightDp: CGFloat,
        upright: Bool,
        belowDp: CGFloat,
        viewportDp: CGFloat
    ) -> CGFloat {
        let desired = max(80, bigCover(mode, contentDp: contentDp, screenHeightDp: screenHeightDp,
                                       upright: upright, belowDp: belowDp))
        return fitShelfCover(desiredDp: desired, viewportDp: viewportDp)
    }

    /// Selected cover size at distance 0 → `big`; neighbors → `small`.
    static func size(distance: CGFloat, big: CGFloat, small: CGFloat) -> CGFloat {
        let fraction = min(1, abs(distance))
        return big + (small - big) * fraction
    }

    static func rowX(distance: CGFloat, big: CGFloat, small: CGFloat, gap: CGFloat) -> CGFloat {
        if distance >= 1 { return big + gap + (distance - 1) * (small + gap) }
        if distance >= 0 { return distance * (big + gap) }
        return distance * (small + gap)
    }

    static func carouselX(distance: CGFloat, big: CGFloat, small: CGFloat, gap: CGFloat) -> CGFloat {
        let absolute = abs(distance)
        let near = (big + small) / 2 + gap
        if absolute <= 1 { return distance * near }
        return (distance >= 0 ? 1 : -1) * (near + (absolute - 1) * (small + gap))
    }

    static func settle(position: CGFloat, velocity: CGFloat, count: Int) -> Int {
        guard count > 0 else { return 0 }
        let nearest = Int(position.rounded())
        var target = Int((position + velocity * 0.12).rounded())
        if target == nearest && abs(velocity) > 1.2 {
            target += velocity > 0 ? 1 : -1
        }
        return max(0, min(count - 1, target))
    }

    static func columns(_ mode: LibraryViewMode, widthDp: CGFloat) -> Int {
        switch mode {
        case .covers:
            // Extra steps for wide desktop windows so tiles stay dense.
            if widthDp >= 1400 { return 8 }
            if widthDp >= 1100 { return 7 }
            return widthDp >= 700 ? 6 : widthDp >= 540 ? 5 : 4
        case .compact:
            return widthDp >= 540 ? 2 : 1
        case .row, .carousel:
            return 1
        case .grid:
            if widthDp >= 1400 { return 6 }
            if widthDp >= 1100 { return 5 }
            return widthDp >= 700 ? 4 : widthDp >= 540 ? 3 : 2
        }
    }

    static func columns(_ mode: LibraryViewMode, widthDp: CGFloat, zoom: Int) -> Int {
        let base = columns(mode, widthDp: widthDp)
        guard zooms(mode) else { return base }
        let covers = mode == .covers
        let minCols = covers ? 3 : 2
        let maxCols: Int = {
            if covers {
                if widthDp >= 1400 { return 14 }
                if widthDp >= 1100 { return 12 }
                return widthDp >= 700 ? 10 : widthDp >= 540 ? 7 : 6
            }
            if widthDp >= 1400 { return 10 }
            if widthDp >= 1100 { return 8 }
            return widthDp >= 700 ? 7 : widthDp >= 540 ? 5 : 4
        }()
        return max(minCols, min(maxCols, base + zoom))
    }

    /// Desktop shelf: grow the focused cover to the stage height so Row/Carousel
    /// do not leave a large empty band under the strip (Android locks the
    /// viewport and fits `largePx` to `roomPx`).
    static func fittedShelfCover(
        _ mode: LibraryViewMode,
        stageSize: CGSize,
        detailsReserve: CGFloat
    ) -> CGFloat {
        let pad: CGFloat = stageSize.width < 360 ? 16 : 20
        let contentW = max(160, stageSize.width - pad * 2)
        let room = max(120, stageSize.height - detailsReserve)
        let upright = stageSize.height > stageSize.width
        let widthFrac: CGFloat = {
            if upright { return mode == .carousel ? 0.80 : 0.77 }
            // Landscape / desktop: use more width than phone landscape (0.30).
            return mode == .carousel ? 0.42 : 0.38
        }()
        let byWidth = contentW * widthFrac
        let byHeight = room * 0.92
        return max(120, min(byWidth, byHeight)).rounded()
    }

    static func zoomStep(_ mode: LibraryViewMode, widthDp: CGFloat, zoom: Int, direction: Int) -> Int {
        guard zooms(mode), direction != 0 else { return zoom }
        let next = zoom + (direction > 0 ? 1 : -1)
        return columns(mode, widthDp: widthDp, zoom: next) == columns(mode, widthDp: widthDp, zoom: zoom)
            ? zoom : next
    }
}

/// Port of Android `LibraryCovers` cell math.
enum LibraryCovers {
    static let gapDp: CGFloat = 12
    static let sideNarrowDp: CGFloat = 16
    static let sideDp: CGFloat = 20

    static func cellDp(widthDp: CGFloat, columns: Int, gapDp: CGFloat = gapDp) -> CGFloat {
        let cols = max(1, columns)
        let side = widthDp < 360 ? sideNarrowDp : sideDp
        let gaps = max(0, gapDp) * CGFloat(cols - 1)
        // Use the full content width (Android caps at 900 for phones; desktop
        // windows need the real width so tiles grow instead of leaving gutters).
        let usable = max(160, widthDp - side * 2 - gaps)
        return max(72, usable / CGFloat(cols))
    }

    static func artDp(_ cellDp: CGFloat) -> CGFloat {
        max(48, cellDp - 8)
    }
}
