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
                ZStack(alignment: .bottomLeading) {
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
                    .clipped()
                        .overlay(alignment: .topTrailing) {
                            statusBadge
                                .padding(ANSpace.s2)
                        }
                        .overlay(
                            RoundedRectangle(cornerRadius: ANSpace.radiusTile, style: .continuous)
                                .stroke(OrchardMist.stroke(scheme), lineWidth: 1)
                        )

                    if game.building {
                        ProgressView(value: Double(max(game.buildPercent, 0)), total: 100)
                            .tint(OrchardMist.primary)
                            .padding(ANSpace.s2)
                    }
                }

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

    @ViewBuilder
    private var statusBadge: some View {
        if game.building {
            badge("Building", color: OrchardMist.primary)
        } else if game.queued {
            badge("Queued", color: OrchardMist.tint(scheme))
        } else if !game.ready {
            badge("Build", color: OrchardMist.tint(scheme))
        }
    }

    private func badge(_ text: String, color: Color) -> some View {
        Text(text)
            .font(ANType.caption)
            .padding(.horizontal, 6)
            .padding(.vertical, 3)
            .foregroundStyle(OrchardMist.onPrimary)
            .background(color == OrchardMist.tint(scheme) ? OrchardMist.accent(scheme) : color)
            .clipShape(Capsule())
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
