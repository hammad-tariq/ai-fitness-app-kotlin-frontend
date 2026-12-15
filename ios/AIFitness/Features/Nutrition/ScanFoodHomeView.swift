import SwiftUI

/// "Scan Your Food": the Scan Now card and the latest logged scans.
struct ScanFoodHomeView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router

    @State private var logs: [FoodScanLogSummary] = []
    @State private var loading = true
    @State private var showScanner = false
    @State private var openLog: FoodScanLogSummary?
    @State private var toast: String?

    var body: some View {
        VStack(spacing: 0) {
            ScanTopBar(title: "Scan Your Food") { router.pop() }
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    ScanNowHeroCard { showScanner = true }
                    HStack {
                        Text("Food Scan")
                            .appFont(16, .bold)
                            .foregroundStyle(AppColor.titleDark)
                            .accessibilityAddTraits(.isHeader)
                        Spacer()
                        SmallTextAction(title: "View All", color: scanPurple) { router.push(.scanLogs) }
                    }
                    .padding(.top, 22)
                    .padding(.bottom, 12)
                    if loading && logs.isEmpty {
                        ProgressView().tint(scanPurple)
                            .frame(maxWidth: .infinity)
                            .frame(height: 220)
                    } else if logs.isEmpty {
                        FoodScanEmptyState()
                            .padding(.top, 48)
                    } else {
                        VStack(spacing: 10) {
                            ForEach(logs.prefix(4)) { log in
                                FoodScanLogCard(log: log) { openLog = log }
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 18)
                .padding(.bottom, 20)
            }
            .refreshable { await load() }
        }
        .background(Color(hex: 0xF7F7FB).ignoresSafeArea())
        .task { await load() }
        .fullScreenCover(isPresented: $showScanner) {
            ScanFlowView(
                onLogged: {
                    showScanner = false
                    toast = "Meal added to log"
                    Task { await load() }
                },
                onClose: { showScanner = false }
            )
            .environment(model)
        }
        .sheet(item: $openLog) { log in
            FoodScanLogDetailSheet(log: log)
                .environment(model)
        }
        .overlay(alignment: .bottom) { ToastView(text: $toast) }
    }

    private func load() async {
        loading = true
        defer { loading = false }
        if let loaded = try? await FoodScanApi().listLogs(clientId: model.clientId, limit: 20) {
            logs = loaded
        }
    }
}

/// All logged scans, with select-and-delete.
struct ScanLogsView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router

    @State private var logs: [FoodScanLogSummary] = []
    @State private var loading = true
    @State private var loadFailed = false
    @State private var selecting = false
    @State private var selectedIds: Set<Int> = []
    @State private var openLog: FoodScanLogSummary?
    @State private var confirmDelete = false
    /// Delete was tapped in a log's details: ask once the sheet has gone.
    @State private var deleteAfterSheet = false
    @State private var deleting = false
    @State private var errorMessage: String?

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                ScanBackButton {
                    if selecting {
                        selecting = false
                        selectedIds = []
                    } else {
                        router.pop()
                    }
                }
                Text("Scan Your Food")
                    .appFont(18, .bold)
                    .foregroundStyle(AppColor.titleDark)
                Spacer()
                if selecting {
                    Button {
                        selectedIds = selectedIds.count == logs.count ? [] : Set(logs.map(\.id))
                    } label: {
                        HStack(spacing: 6) {
                            Text("Select All")
                                .appFont(13, .bold)
                                .foregroundStyle(scanPurple)
                            FoodScanCheckbox(checked: !logs.isEmpty && selectedIds.count == logs.count)
                        }
                    }
                    .buttonStyle(.plain)
                } else if !logs.isEmpty {
                    Button {
                        selecting = true
                    } label: {
                        AppIcon(name: "ic_trash", size: 20, color: AppColor.errorRed)
                            .frame(width: 36, height: 36)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Delete logs")
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)

            ScrollView {
                if loading && logs.isEmpty {
                    ProgressView().tint(scanPurple).frame(maxWidth: .infinity).padding(.top, 80)
                } else if logs.isEmpty {
                    if loadFailed {
                        ErrorRetryView(message: "Couldn't load your scans. Check your connection and try again.") {
                            Task { await load() }
                        }
                        .foregroundStyle(AppColor.textSecondary)
                        .padding(.top, 60)
                    } else {
                        FoodScanEmptyState().padding(.top, 80)
                    }
                } else {
                    LazyVStack(spacing: 10) {
                        ForEach(logs) { log in
                            FoodScanLogCard(
                                log: log,
                                selecting: selecting,
                                selected: selectedIds.contains(log.id)
                            ) {
                                if selecting {
                                    if selectedIds.contains(log.id) {
                                        selectedIds.remove(log.id)
                                    } else {
                                        selectedIds.insert(log.id)
                                    }
                                } else {
                                    openLog = log
                                }
                            }
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                }
            }
            .refreshable { await load() }

            if selecting {
                HStack(spacing: 12) {
                    PrimaryButton(title: "Cancel", background: Color(hex: 0xC8C8C8), cornerRadius: 12) {
                        selecting = false
                        selectedIds = []
                    }
                    PrimaryButton(title: "Delete Logs", background: Color(hex: 0xE55B5B), cornerRadius: 12, enabled: !selectedIds.isEmpty && !deleting) {
                        confirmDelete = true
                    }
                }
                .padding(16)
            }
        }
        .background(Color(hex: 0xF7F7FB).ignoresSafeArea())
        .task { await load() }
        .sheet(item: $openLog, onDismiss: {
            if deleteAfterSheet {
                deleteAfterSheet = false
                confirmDelete = true
            }
        }) { log in
            FoodScanLogDetailSheet(log: log) {
                // Delete from the details: only this log.
                selectedIds = [log.id]
                deleteAfterSheet = true
                openLog = nil
            }
            .environment(model)
        }
        .alert("Delete Recent Logs", isPresented: $confirmDelete) {
            Button("Cancel", role: .cancel) {
                if !selecting { selectedIds = [] }
            }
            Button("Delete", role: .destructive) { delete() }
        } message: {
            Text("Are you sure you want to delete recent logs")
        }
        .alert(errorMessage ?? "", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
            Button("OK", role: .cancel) {}
        }
    }

    private func load() async {
        loading = true
        defer { loading = false }
        do {
            logs = try await FoodScanApi().listLogs(clientId: model.clientId)
            loadFailed = false
        } catch {
            if !error.isCancellation { loadFailed = true }
        }
    }

    private func delete() {
        let ids = Array(selectedIds)
        guard !ids.isEmpty else { return }
        deleting = true
        Task {
            defer { deleting = false }
            do {
                try await FoodScanApi().deleteLogs(clientId: model.clientId, ids: ids)
                logs.removeAll { ids.contains($0.id) }
                selectedIds = []
                selecting = false
            } catch {
                errorMessage = ApiError.message(for: error)
            }
        }
    }
}

// MARK: - Pieces

struct ScanBackButton: View {
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            AppIcon(name: "ic_back_chevron", size: 18, color: AppColor.titleDark)
                .frame(width: 40, height: 40)
                .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(AppColor.backButtonBg))
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Back")
    }
}

private struct ScanTopBar: View {
    let title: String
    let onBack: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            ScanBackButton(action: onBack)
            Text(title)
                .appFont(18, .bold)
                .foregroundStyle(AppColor.titleDark)
                .accessibilityAddTraits(.isHeader)
            Spacer()
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
    }
}

private struct ScanNowHeroCard: View {
    let onScanNow: () -> Void

    var body: some View {
        GeometryReader { proxy in
            ZStack(alignment: .leading) {
                Color.white
                Image("scan_food")
                    .resizable()
                    .scaledToFill()
                    .frame(width: proxy.size.width * 0.42, height: proxy.size.height)
                    .clipped()
                    .offset(x: proxy.size.width * 0.58 + 10)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 0) {
                    Text("Scan Your Food")
                        .appFont(16, .bold)
                        .foregroundStyle(AppColor.titleDark)
                    Text("Instant nutrition facts from a single photo.")
                        .appFont(12)
                        .foregroundStyle(AppColor.textSecondary)
                        .lineLimit(2)
                        .padding(.top, 4)
                    Button(action: onScanNow) {
                        HStack(spacing: 6) {
                            AppIcon(name: "scan_now", size: 14, color: .white)
                            Text("Scan Now")
                                .appFont(13, .bold)
                                .foregroundStyle(.white)
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(scanPurple))
                    }
                    .buttonStyle(.plain)
                    .padding(.top, 12)
                }
                .frame(width: proxy.size.width * 0.62, alignment: .leading)
                .padding(.leading, 16)
            }
        }
        .frame(height: 150)
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .background(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .fill(Color.white)
                .shadow(color: .black.opacity(0.1), radius: 10, y: 4)
        )
    }
}

struct FoodScanEmptyState: View {
    var body: some View {
        VStack(spacing: 12) {
            Image("nor_record_found")
                .resizable()
                .scaledToFit()
                .frame(width: 108)
                .accessibilityHidden(true)
            Text("No Record Found")
                .appFont(18, .bold)
                .foregroundStyle(AppColor.titleDark)
        }
        .frame(maxWidth: .infinity)
    }
}

struct FoodScanLogCard: View {
    let log: FoodScanLogSummary
    var selecting = false
    var selected = false
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 12) {
                AppIcon(name: "ic_food_scan", size: 24, color: scanPurple)
                    .frame(width: 46, height: 46)
                    .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color(hex: 0xEBE8FE)))
                VStack(alignment: .leading, spacing: 2) {
                    Text(log.title)
                        .appFont(14, .bold)
                        .foregroundStyle(AppColor.titleDark)
                        .lineLimit(1)
                    Text(log.meta)
                        .appFont(12)
                        .foregroundStyle(AppColor.textSecondary)
                        .lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                VStack(alignment: .trailing, spacing: 0) {
                    Text(Int(log.totalKcal.rounded()).formatted(.number))
                        .appFont(15, .bold)
                        .foregroundStyle(AppColor.titleDark)
                    Text("Kcal")
                        .appFont(11)
                        .foregroundStyle(AppColor.textSecondary)
                }
                if selecting {
                    FoodScanCheckbox(checked: selected)
                        .padding(.leading, 2)
                }
            }
            .padding(12)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(Color.white)
                    .shadow(color: .black.opacity(0.06), radius: 6, y: 2)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selecting && selected ? .isSelected : [])
    }
}

struct FoodScanCheckbox: View {
    let checked: Bool

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 5, style: .continuous)
                .fill(checked ? scanPurple : Color.white)
            RoundedRectangle(cornerRadius: 5, style: .continuous)
                .stroke(checked ? scanPurple : Color(hex: 0x9E9EA3), lineWidth: 1.5)
            if checked {
                AppIcon(name: "ic_check", size: 12, color: .white)
            }
        }
        .frame(width: 20, height: 20)
        .accessibilityHidden(true)
    }
}

/// A logged scan's calories, macros and foods.
struct FoodScanLogDetailSheet: View {
    let log: FoodScanLogSummary
    var onDelete: (() -> Void)?

    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var detail: FoodScanLogDetail?
    @State private var failed = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(log.title)
                .appFont(20, .bold)
                .foregroundStyle(AppColor.titleDark)
            Text(log.meta)
                .appFont(13)
                .foregroundStyle(AppColor.textSecondary)
                .padding(.top, 2)
            Text(kcalText(log.totalKcal, known: true))
                .appFont(28, .bold)
                .foregroundStyle(scanPurple)
                .padding(.vertical, 14)

            if let detail {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        HStack(spacing: 8) {
                            MacroTile(label: "Protein", grams: detail.macros.proteinG)
                            MacroTile(label: "Carbs", grams: detail.macros.carbsG)
                            MacroTile(label: "Fats", grams: detail.macros.fatG)
                            MacroTile(label: "Fiber", grams: detail.macros.fiberG)
                        }
                        if !detail.items.isEmpty {
                            Text("Foods")
                                .appFont(15, .bold)
                                .foregroundStyle(AppColor.titleDark)
                                .padding(.top, 16)
                            ForEach(Array(detail.items.enumerated()), id: \.offset) { index, item in
                                if index > 0 { Divider().overlay(Color(hex: 0xEDEDF2)) }
                                HStack {
                                    Text(item.name)
                                        .appFont(14)
                                        .foregroundStyle(AppColor.titleDark)
                                        .lineLimit(2)
                                    Spacer()
                                    Text("\(Int(item.grams.rounded())) g · \(Int(item.kcal.rounded())) kcal")
                                        .appFont(13)
                                        .foregroundStyle(AppColor.textSecondary)
                                }
                                .padding(.vertical, 9)
                            }
                        }
                        Text("Logged scans can't be changed. To correct one, delete it and scan the food again.")
                            .appFont(12)
                            .foregroundStyle(AppColor.textSecondary)
                            .padding(.top, 10)
                    }
                }
            } else if failed {
                Text("Couldn't load the details. Check your connection and try again.")
                    .appFont(14)
                    .foregroundStyle(AppColor.textSecondary)
            } else {
                ProgressView().tint(scanPurple)
                    .frame(maxWidth: .infinity)
                    .frame(height: 96)
            }

            Spacer(minLength: 18)
            HStack(spacing: 10) {
                if let onDelete {
                    PrimaryButton(title: "Delete", background: Color(hex: 0xFFE9E9), foreground: AppColor.errorRed, cornerRadius: 12, height: 48, action: onDelete)
                }
                PrimaryButton(title: "Close", background: scanPurple, cornerRadius: 12, height: 48) { dismiss() }
            }
        }
        .padding(22)
        .presentationDetents([.medium, .large])
        .presentationCornerRadius(24)
        .presentationBackground(Color.white)
        .preferredColorScheme(.light)
        .task(id: log.id) {
            do {
                detail = try await FoodScanApi().getLog(clientId: model.clientId, logId: log.id)
            } catch {
                if !error.isCancellation { failed = true }
            }
        }
    }
}

private struct MacroTile: View {
    let label: String
    let grams: Double?

    var body: some View {
        VStack(spacing: 2) {
            Text(label)
                .appFont(12)
                .foregroundStyle(AppColor.textSecondary)
            Text(gramsText(grams))
                .appFont(18, .bold)
                .foregroundStyle(AppColor.titleDark)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 10)
        .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color(hex: 0xF3F1FB)))
        .accessibilityElement(children: .combine)
    }
}

/// A short message at the bottom of the screen that goes away by itself (like an Android toast).
struct ToastView: View {
    @Binding var text: String?

    var body: some View {
        if let text {
            Text(text)
                .appFont(14, .bold)
                .foregroundStyle(.white)
                .padding(.horizontal, 18)
                .padding(.vertical, 12)
                .background(Capsule().fill(Color.black.opacity(0.8)))
                .padding(.bottom, 30)
                .transition(.opacity)
                .task(id: text) {
                    try? await Task.sleep(for: .seconds(2.5))
                    withAnimation { self.text = nil }
                }
                .onAppear { UIAccessibility.post(notification: .announcement, argument: text) }
        }
    }
}
