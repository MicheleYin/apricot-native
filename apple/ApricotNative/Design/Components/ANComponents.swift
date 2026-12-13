import SwiftUI

struct ANCard<Content: View>: View {
    @Environment(\.colorScheme) private var scheme
    var padding: CGFloat = UiKit.Space.cardPad
    @ViewBuilder var content: () -> Content

    var body: some View {
        content()
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(OrchardMist.card(scheme))
            .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusCard, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: ANSpace.radiusCard, style: .continuous)
                    .stroke(OrchardMist.stroke(scheme), lineWidth: 1)
            )
    }
}

enum ANButtonKind {
    case primary, tonal, soft, danger, quiet
}

struct ANButton: View {
    @Environment(\.colorScheme) private var scheme
    let title: String
    var kind: ANButtonKind = .primary
    var systemImage: String? = nil
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: ANSpace.s2) {
                if let systemImage {
                    Image(systemName: systemImage)
                }
                Text(title)
                    .font(ANType.button)
            }
            .frame(maxWidth: .infinity)
            .frame(minHeight: ANSpace.controlMin - 8)
            .padding(.horizontal, ANSpace.s4)
            .foregroundStyle(foreground)
            .background(background)
            .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusAction, style: .continuous))
        }
        .buttonStyle(.plain)
    }

    private var foreground: Color {
        switch kind {
        case .primary: return OrchardMist.onPrimary
        case .danger: return .white
        case .tonal, .soft, .quiet: return OrchardMist.text(scheme)
        }
    }

    private var background: Color {
        switch kind {
        case .primary: return OrchardMist.primary
        case .tonal: return OrchardMist.tint(scheme)
        case .soft: return OrchardMist.card(scheme)
        case .danger: return OrchardMist.danger(scheme)
        case .quiet: return .clear
        }
    }
}

struct ANChip: View {
    @Environment(\.colorScheme) private var scheme
    let title: String
    var selected: Bool = false
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(ANType.small.weight(.semibold))
                .padding(.horizontal, ANSpace.s3)
                .padding(.vertical, ANSpace.s2)
                .foregroundStyle(selected ? OrchardMist.onPrimary : OrchardMist.text(scheme))
                .background(selected ? OrchardMist.primary : OrchardMist.card(scheme))
                .clipShape(Capsule())
                .overlay(
                    Capsule()
                        .stroke(selected ? Color.clear : OrchardMist.stroke(scheme), lineWidth: 1)
                )
        }
        .buttonStyle(.plain)
    }
}

struct ANSectionLabel: View {
    @Environment(\.colorScheme) private var scheme
    let title: String

    var body: some View {
        Text(title.uppercased())
            .font(ANType.section)
            .tracking(0.6)
            .foregroundStyle(OrchardMist.muted(scheme))
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.top, ANSpace.s2)
    }
}

/// Shared left-aligned settings chrome (icon · title/subtitle · trailing).
/// Use this inside `Menu` labels — do not wrap another `Button`.
struct ANSettingRowLabel<Trailing: View>: View {
    @Environment(\.colorScheme) private var scheme
    let title: String
    var subtitle: String = ""
    var value: String? = nil
    var systemImage: String = "gearshape"
    var showsChevron: Bool = true
    var trailing: Trailing

    init(
        title: String,
        subtitle: String = "",
        value: String? = nil,
        systemImage: String = "gearshape",
        showsChevron: Bool = true,
        @ViewBuilder trailing: () -> Trailing
    ) {
        self.title = title
        self.subtitle = subtitle
        self.value = value
        self.systemImage = systemImage
        self.showsChevron = showsChevron
        self.trailing = trailing()
    }

    var body: some View {
        HStack(alignment: .center, spacing: ANSpace.s3) {
            Image(systemName: systemImage)
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(OrchardMist.accent(scheme))
                .frame(width: 28, height: 28, alignment: .center)
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(ANType.body.weight(.medium))
                    .foregroundStyle(OrchardMist.text(scheme))
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if !subtitle.isEmpty {
                    Text(subtitle)
                        .font(ANType.small)
                        .foregroundStyle(OrchardMist.muted(scheme))
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if let value, !value.isEmpty {
                Text(value)
                    .font(ANType.small)
                    .foregroundStyle(OrchardMist.muted(scheme))
                    .lineLimit(1)
            }
            trailing
            if showsChevron {
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(OrchardMist.muted(scheme))
            }
        }
        .padding(.horizontal, ANSpace.s3)
        .padding(.vertical, ANSpace.s3)
        .frame(maxWidth: .infinity, minHeight: ANSpace.controlMin, alignment: .leading)
        .contentShape(Rectangle())
    }
}

extension ANSettingRowLabel where Trailing == EmptyView {
    init(
        title: String,
        subtitle: String = "",
        value: String? = nil,
        systemImage: String = "gearshape",
        showsChevron: Bool = true
    ) {
        self.init(
            title: title,
            subtitle: subtitle,
            value: value,
            systemImage: systemImage,
            showsChevron: showsChevron,
            trailing: { EmptyView() }
        )
    }
}

struct ANSettingRow: View {
    let title: String
    var subtitle: String = ""
    var value: String? = nil
    var systemImage: String = "gearshape"
    var showsChevron: Bool = true
    var action: (() -> Void)? = nil

    var body: some View {
        Button {
            action?()
        } label: {
            ANSettingRowLabel(
                title: title,
                subtitle: subtitle,
                value: value,
                systemImage: systemImage,
                showsChevron: showsChevron
            )
        }
        .buttonStyle(.plain)
        .disabled(action == nil)
    }
}

struct ANEmptyState: View {
    @Environment(\.colorScheme) private var scheme
    let title: String
    let message: String
    var primaryTitle: String? = nil
    var primaryAction: (() -> Void)? = nil

    var body: some View {
        ANCard {
            VStack(alignment: .leading, spacing: ANSpace.s3) {
                Text(title)
                    .font(ANType.heading)
                    .foregroundStyle(OrchardMist.text(scheme))
                Text(message)
                    .font(ANType.body)
                    .foregroundStyle(OrchardMist.muted(scheme))
                if let primaryTitle, let primaryAction {
                    ANButton(title: primaryTitle, kind: .primary, systemImage: "folder") {
                        primaryAction()
                    }
                }
            }
        }
        .padding(.horizontal, ANSpace.s5)
    }
}

struct ANToolbarIcon: View {
    @Environment(\.colorScheme) private var scheme
    let systemImage: String
    var accessibilityLabel: String
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: systemImage)
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(OrchardMist.text(scheme))
                .frame(width: 40, height: 40)
                .background(OrchardMist.card(scheme))
                .clipShape(RoundedRectangle(cornerRadius: ANSpace.radiusControl, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: ANSpace.radiusControl, style: .continuous)
                        .stroke(OrchardMist.stroke(scheme), lineWidth: 1)
                )
        }
        .buttonStyle(.plain)
        .accessibilityLabel(accessibilityLabel)
    }
}
