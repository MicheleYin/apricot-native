import SwiftUI
#if os(macOS)
import AppKit
#elseif os(iOS)
import UIKit
#endif

struct CoverCell: View {
    @Environment(\.colorScheme) private var scheme
    let game: GameItem
    var size: CGFloat = 120
    var showsTitle: Bool = true
    var onTap: () -> Void
    var onPlay: (() -> Void)? = nil

    var body: some View {
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: ANSpace.s2) {
                coverArt
                if showsTitle {
                    Text(game.title)
                        .font(ANType.small.weight(.semibold))
                        .foregroundStyle(OrchardMist.text(scheme))
                        .lineLimit(2)
                        .frame(width: size, alignment: .leading)
                    Text(game.status)
                        .font(ANType.caption)
                        .foregroundStyle(OrchardMist.muted(scheme))
                }
            }
        }
        .buttonStyle(.plain)
        .contextMenu {
            if game.ready, let onPlay {
                Button("Play", systemImage: "play.fill", action: onPlay)
            }
            if !game.ready && !game.building {
                Button("Build", systemImage: "hammer") { onTap() }
            }
            Button("Details", systemImage: "info.circle", action: onTap)
        }
    }

    private var coverArt: some View {
        ZStack {
            RoundedRectangle(cornerRadius: ANSpace.radiusTile, style: .continuous)
                .fill(
                    LinearGradient(
                        colors: [
                            Color(hue: game.accentHue, saturation: 0.45, brightness: scheme == .dark ? 0.35 : 0.78),
                            Color(hue: game.accentHue, saturation: 0.55, brightness: scheme == .dark ? 0.22 : 0.62),
                        ],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )
            if let cover = coverImage {
                cover
                    .resizable()
                    .scaledToFill()
            } else {
                Image(systemName: "leaf.fill")
                    .font(.system(size: size * 0.28))
                    .foregroundStyle(.white.opacity(0.85))
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusTile, style: .continuous))
        .overlay(alignment: .topTrailing) {
            // Marks live inside the clipped cover so they never overflow the icon.
            coverMark
        }
        .overlay(
            RoundedRectangle(cornerRadius: ANSpace.radiusTile, style: .continuous)
                .stroke(OrchardMist.stroke(scheme), lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusTile, style: .continuous))
    }

    @ViewBuilder
    private var coverMark: some View {
        if game.building && game.queued {
            CoverQueuedMark(coverSize: size, place: game.queuePlace)
        } else if game.building {
            CoverBuildPill(coverSize: size, percent: game.buildPercent)
        } else if game.ready {
            readyMark
        } else {
            neededMark
        }
    }

    private var markSize: CGFloat {
        max(18, min(24, size * 0.16))
    }

    private var markInset: CGFloat {
        max(6, markSize / 3)
    }

    private var readyMark: some View {
        Image(systemName: "checkmark")
            .font(.system(size: markSize * 0.45, weight: .bold))
            .foregroundStyle(.white)
            .frame(width: markSize, height: markSize)
            .background(Circle().fill(OrchardMist.leaf(scheme)))
            .padding(markInset)
            .accessibilityHidden(true)
    }

    private var neededMark: some View {
        Image(systemName: "hammer.fill")
            .font(.system(size: markSize * 0.42, weight: .bold))
            .foregroundStyle(OrchardMist.onPrimary)
            .frame(width: markSize, height: markSize)
            .background(Circle().fill(OrchardMist.primary))
            .padding(markInset)
            .accessibilityHidden(true)
    }

    private var coverImage: Image? {
        guard let iconPath = game.iconPath else { return nil }
        #if os(macOS)
        guard let ns = NSImage(contentsOfFile: iconPath) else { return nil }
        return Image(nsImage: ns)
        #elseif os(iOS)
        guard let ui = UIImage(contentsOfFile: iconPath) else { return nil }
        return Image(uiImage: ui)
        #else
        return nil
        #endif
    }
}
