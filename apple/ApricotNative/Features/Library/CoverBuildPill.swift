import SwiftUI

/// Peanuts / Android `CoverMarks.BuildPill`: banana capsule with hammer + percent fill,
/// sized to sit inside the cover art (never spill past the tile).
struct CoverBuildPill: View {
    let coverSize: CGFloat
    /// −1 = indeterminate (hammer only); 0…100 = filled width + label.
    let percent: Int
    var edged: Bool = false

    @State private var grow: CGFloat = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var mark: CGFloat {
        max(18, min(24, coverSize * 0.16))
    }

    private var inset: CGFloat {
        max(6, mark / 3)
    }

    private var banana: Color { OrchardMist.primary }
    private var bananaDeep: Color { OrchardMist.primaryDeep }
    private var onBanana: Color { OrchardMist.onPrimary }

    var body: some View {
        TimelineView(.animation(minimumInterval: reduceMotion ? 1 : 1.0 / 30.0)) { timeline in
            let phase = reduceMotion ? 0.80 : strikePhase(at: timeline.date)
            pill(phase: phase)
        }
        .padding(inset)
        .onAppear {
            if reduceMotion {
                grow = 1
            } else {
                withAnimation(.easeOut(duration: 0.22)) { grow = 1 }
            }
        }
    }

    private func pill(phase: CGFloat) -> some View {
        let h = mark
        let showPercent = percent >= 0
        let label = "\(max(0, min(100, percent))) %"
        let padL = h * 0.17
        let padR = h * 0.34
        let gap = h * 0.12
        let hammerSide = h * 0.67
        // Approximate full width the way Android `fullWidth()` does.
        let textW = showPercent ? CGFloat(label.count) * h * 0.28 : 0
        let fullW = showPercent
            ? padL + hammerSide + gap + textW + padR
            : padL + hammerSide + padL
        let grown = h + (fullW - h) * grow
        // Never wider than the cover face (mark inset already applied by parent padding).
        let width = min(grown, max(h, coverSize - inset * 2))
        let fillFrac = percent > 0 ? CGFloat(min(100, percent)) / 100 : 0

        return ZStack(alignment: .leading) {
            Capsule()
                .fill(banana)
            if fillFrac > 0 {
                Capsule()
                    .fill(bananaDeep)
                    .frame(width: max(h * 0.5, width * fillFrac))
            }
            HStack(spacing: gap) {
                CoverHammerMark(phase: phase, color: onBanana)
                    .frame(width: hammerSide, height: hammerSide)
                    .opacity(Double(grow))
                if showPercent {
                    Text(label)
                        .font(.system(size: h * 0.46, weight: .heavy, design: .rounded))
                        .foregroundStyle(onBanana)
                        .opacity(Double(grow))
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
            }
            .padding(.leading, padL)
            .padding(.trailing, padR)
        }
        .frame(width: width, height: h, alignment: .leading)
        .clipped()
        .clipShape(Capsule())
        .overlay {
            if edged {
                Capsule().stroke(onBanana, lineWidth: 1.5)
            }
        }
        .shadow(color: .black.opacity(0.18), radius: 1.5, y: 0.5)
        .accessibilityHidden(true)
    }

    /// 0…1 looping strike phase (~1.9s like Android `Hammer`).
    private func strikePhase(at date: Date) -> CGFloat {
        let ms = date.timeIntervalSinceReferenceDate * 1000
        return CGFloat((ms.truncatingRemainder(dividingBy: 1900)) / 1900)
    }
}

/// Queued cover mark: pale banana capsule with hourglass + optional `#n`.
struct CoverQueuedMark: View {
    let coverSize: CGFloat
    let place: Int

    private var mark: CGFloat {
        max(18, min(24, coverSize * 0.16))
    }

    private var inset: CGFloat {
        max(6, mark / 3)
    }

    var body: some View {
        HStack(spacing: mark * 0.08) {
            Image(systemName: "hourglass")
                .font(.system(size: mark * 0.45, weight: .bold))
            if place > 0 {
                Text("#\(place)")
                    .font(.system(size: mark * 0.5, weight: .heavy, design: .rounded))
            }
        }
        .foregroundStyle(OrchardMist.onPrimary)
        .padding(.horizontal, mark * 0.22)
        .frame(height: mark)
        .background(
            Capsule()
                .fill(Color(hex: 0xFFD2C0))
                .overlay(Capsule().stroke(OrchardMist.primaryDeep, lineWidth: 1))
        )
        .padding(inset)
        .accessibilityHidden(true)
    }
}

/// Compact striking hammer (angle/give from Android `HammerStrike`).
private struct CoverHammerMark: View {
    let phase: CGFloat
    let color: Color

    var body: some View {
        Canvas { context, size in
            let scale = min(size.width, size.height) / 24
            var xform = CGAffineTransform(scaleX: scale, y: scale)
            let angle = CoverHammerStrike.angle(phase)
            let give = CoverHammerStrike.give(phase)
            let pivot = CGPoint(x: 3.5 * scale, y: 12 * scale)

            context.translateBy(x: 0, y: give * scale)
            context.translateBy(x: pivot.x, y: pivot.y)
            context.rotate(by: .degrees(Double(angle)))
            context.translateBy(x: -pivot.x, y: -pivot.y)

            var anvil = Path()
            anvil.move(to: CGPoint(x: 11, y: 17.25).applying(xform))
            anvil.addLine(to: CGPoint(x: 21.5, y: 17.25).applying(xform))
            anvil.addLine(to: CGPoint(x: 20, y: 20.75).applying(xform))
            anvil.addLine(to: CGPoint(x: 12.5, y: 20.75).applying(xform))
            anvil.closeSubpath()

            var handle = Path()
            handle.move(to: CGPoint(x: 3.5, y: 12).applying(xform))
            handle.addLine(to: CGPoint(x: 12.3, y: 12).applying(xform))

            var head = Path()
            head.move(to: CGPoint(x: 13, y: 8.4).applying(xform))
            head.addLine(to: CGPoint(x: 16.6, y: 8.4).applying(xform))
            head.addLine(to: CGPoint(x: 17.7, y: 16.4).applying(xform))
            head.addLine(to: CGPoint(x: 11.9, y: 16.4).applying(xform))
            head.closeSubpath()

            context.stroke(
                anvil,
                with: .color(color),
                style: StrokeStyle(lineWidth: 1.75 * scale, lineCap: .round, lineJoin: .round)
            )
            context.stroke(
                handle,
                with: .color(color),
                style: StrokeStyle(lineWidth: 1.75 * scale, lineCap: .round, lineJoin: .round)
            )
            context.stroke(
                head,
                with: .color(color),
                style: StrokeStyle(lineWidth: 1.75 * scale, lineCap: .round, lineJoin: .round)
            )
        }
    }
}

private enum CoverHammerStrike {
    static func angle(_ t: CGFloat) -> CGFloat {
        if t < 0.24 { return 0 }
        if t < 0.58 { return -36 * ease(0.45, 0, 0.55, 1, (t - 0.24) / 0.34) }
        if t < 0.66 { return -36 - 3 * ease(0, 0, 0.58, 1, (t - 0.58) / 0.08) }
        if t < 0.75 { return -39 + 39 * ease(0.75, 0, 1, 0.45, (t - 0.66) / 0.09) }
        return 0
    }

    static func give(_ t: CGFloat) -> CGFloat {
        if t < 0.745 || t >= 0.82 { return 0 }
        if t < 0.76 { return 0.7 * (t - 0.745) / 0.015 }
        return 0.7 * (1 - ease(0.25, 0.1, 0.25, 1, (t - 0.76) / 0.06))
    }

    static func ease(_ x1: CGFloat, _ y1: CGFloat, _ x2: CGFloat, _ y2: CGFloat, _ t: CGFloat) -> CGFloat {
        if t <= 0 { return 0 }
        if t >= 1 { return 1 }
        var u = t
        for _ in 0..<6 {
            let x = bezier(u, x1, x2) - t
            let dx = bezierDeriv(u, x1, x2)
            if abs(dx) < 1e-6 { break }
            u -= x / dx
            u = min(1, max(0, u))
        }
        return bezier(u, y1, y2)
    }

    private static func bezier(_ t: CGFloat, _ c1: CGFloat, _ c2: CGFloat) -> CGFloat {
        let o = 1 - t
        return 3 * o * o * t * c1 + 3 * o * t * t * c2 + t * t * t
    }

    private static func bezierDeriv(_ t: CGFloat, _ c1: CGFloat, _ c2: CGFloat) -> CGFloat {
        let o = 1 - t
        return 3 * o * o * c1 + 6 * o * t * (c2 - c1) + 3 * t * t * (1 - c2)
    }
}
