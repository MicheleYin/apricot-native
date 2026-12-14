import SwiftUI

struct BuildsView: View {
    @EnvironmentObject private var store: LauncherStore
    @Environment(\.colorScheme) private var scheme
    @State private var tab: BuildsTab = .now
    let onOpenGame: (String) -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: ANSpace.s4) {
                HStack(spacing: ANSpace.s2) {
                    ForEach(BuildsTab.allCases) { item in
                        ANChip(title: item.label, selected: tab == item) {
                            tab = item
                        }
                    }
                    Spacer()
                }

                switch tab {
                case .now:
                    nowContent
                case .history:
                    historyContent
                }
            }
            .padding(ANSpace.s5)
        }
        .background(OrchardMist.background(scheme).ignoresSafeArea())
        .navigationTitle("Builds")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .onAppear { store.syncLiveBuilds() }
        .animation(.easeInOut(duration: 0.2), value: store.buildNow?.percent)
    }

    @ViewBuilder
    private var nowContent: some View {
        if let now = store.buildNow {
            ANCard {
                VStack(alignment: .leading, spacing: ANSpace.s3) {
                    Text("Running")
                        .font(ANType.section)
                        .foregroundStyle(OrchardMist.muted(scheme))
                    Text(now.title)
                        .font(ANType.heading)
                        .foregroundStyle(OrchardMist.text(scheme))
                    ProgressView(value: Double(now.percent), total: 100)
                        .tint(OrchardMist.primary)
                    HStack {
                        Text("\(now.percent)%")
                            .font(ANType.small.weight(.semibold))
                        Spacer()
                        Text(now.eta)
                            .font(ANType.small)
                            .foregroundStyle(OrchardMist.muted(scheme))
                    }
                    Text(now.detail)
                        .font(ANType.small)
                        .foregroundStyle(OrchardMist.muted(scheme))
                    VStack(alignment: .leading, spacing: ANSpace.s2) {
                        ForEach(Array(now.steps.enumerated()), id: \.offset) { index, step in
                            HStack {
                                Image(systemName: index < now.activeStep
                                      ? "checkmark.circle.fill"
                                      : (index == now.activeStep ? "circle.inset.filled" : "circle"))
                                    .foregroundStyle(index <= now.activeStep
                                                     ? OrchardMist.primary
                                                     : OrchardMist.muted(scheme))
                                Text(step)
                                    .font(ANType.small)
                                    .foregroundStyle(OrchardMist.text(scheme))
                            }
                        }
                    }
                    HStack(spacing: ANSpace.s2) {
                        ANButton(title: "Open game", kind: .tonal, systemImage: "info.circle") {
                            onOpenGame(now.gameId)
                        }
                        #if os(macOS)
                        ANButton(title: "Cancel", kind: .soft, systemImage: "xmark") {
                            BuildRunner.shared.cancelCurrent()
                        }
                        #endif
                    }
                }
            }
        } else {
            ANEmptyState(
                title: "Nothing building",
                message: "When a title is compiling, progress and the queue show up here."
            )
        }

        if !store.buildWaiting.isEmpty {
            ANSectionLabel(title: "Up next")
            ANCard(padding: 6) {
                VStack(spacing: 0) {
                    ForEach(store.buildWaiting) { item in
                        ANSettingRow(
                            title: item.title,
                            subtitle: "Place \(item.place)",
                            systemImage: "hourglass",
                            showsChevron: true
                        ) {
                            onOpenGame(item.id)
                        }
                    }
                }
            }
        }
    }

    @ViewBuilder
    private var historyContent: some View {
        if store.buildHistory.isEmpty {
            ANEmptyState(title: "No history yet", message: "Finished builds appear here.")
        } else {
            ANCard(padding: 6) {
                VStack(spacing: 0) {
                    ForEach(store.buildHistory) { record in
                        ANSettingRow(
                            title: record.title,
                            subtitle: formatted(record.finishedAt),
                            value: record.outcome,
                            systemImage: "clock",
                            showsChevron: false
                        )
                        if record.id != store.buildHistory.last?.id {
                            Divider().overlay(OrchardMist.stroke(scheme))
                        }
                    }
                }
            }
        }
    }

    private func formatted(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        return formatter.string(from: date)
    }
}
