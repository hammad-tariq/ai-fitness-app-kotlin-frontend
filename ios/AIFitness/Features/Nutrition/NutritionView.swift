import SwiftUI

/// The Nutrition tab: today's calories and macros from logged food scans, and the scanner.
/// (The Android tab also has the meal planner, other days and water; they come to iOS later.)
struct NutritionView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router

    @State private var totals: ScanDayTotals?
    @State private var loading = true

    private static let dateFormatter: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US")
        f.dateFormat = "EEEE, MMMM d"
        return f
    }()

    var body: some View {
        let targets = NutritionTargets.from(model.profile)
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                header
                    .padding(.top, 6)
                Text("Your daily nutrition")
                    .appFont(14, .bold)
                    .foregroundStyle(AppColor.titleDark)
                    .padding(.top, 6)
                    .accessibilityAddTraits(.isHeader)
                DailyNutritionCard(
                    dateLabel: Self.dateFormatter.string(from: Date()),
                    totals: totals,
                    targets: targets,
                    loading: loading && totals == nil,
                    showTargetsNote: model.profile != nil
                )
                FoodActionCard(
                    title: "Scan Your Food",
                    subtitle: "Instant nutrition facts from a single photo.",
                    button: "Scan Now",
                    buttonIcon: "scan_now",
                    image: "scan_food",
                    imageWidthFraction: 0.34
                ) {
                    router.push(.scanFood)
                }
                .frame(height: 132)
                .padding(.bottom, 12)
            }
            .padding(.horizontal, 16)
        }
        .refreshable { await load() }
        // Runs again whenever the tab comes back (e.g. after logging a scan).
        .task { await load() }
    }

    private var header: some View {
        HStack(spacing: 10) {
            Image("ai_fitness_icon")
                .resizable()
                .frame(width: 36, height: 36)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                .accessibilityHidden(true)
            Text("Nutrition")
                .appFont(22, .bold)
                .foregroundStyle(AppColor.titleDark)
                .accessibilityAddTraits(.isHeader)
            Spacer()
            SettingsSquareButton { router.push(.settings) }
        }
    }

    private func load() async {
        loading = true
        defer { loading = false }
        if let loaded = try? await FoodScanApi().todayTotals(clientId: model.clientId) {
            totals = loaded
        }
    }
}

/// Blue card with the calorie ring and the three macro bars.
private struct DailyNutritionCard: View {
    let dateLabel: String
    let totals: ScanDayTotals?
    let targets: NutritionTargets
    let loading: Bool
    let showTargetsNote: Bool

    var body: some View {
        let kcal = Int(totals?.kcal ?? 0)
        let left = targets.kcal - kcal
        VStack(alignment: .leading, spacing: 0) {
            Text(dateLabel)
                .appFont(13)
                .foregroundStyle(.white.opacity(0.85))
            HStack {
                Text("Today Nutrition")
                    .appFont(20, .bold)
                    .foregroundStyle(.white)
                Spacer()
                // What's left of the day's calorie goal, e.g. "1,450 kcal left to eat".
                Text(loading ? "" : leftLabel(left))
                    .appFont(12)
                    .foregroundStyle(.white)
                    .multilineTextAlignment(.trailing)
            }
            .padding(.top, 4)
            HStack(spacing: 18) {
                CalorieRing(kcal: kcal, goal: targets.kcal, loading: loading)
                VStack(spacing: 14) {
                    MacroBar(label: "Protein", grams: totals?.proteinG ?? 0, goal: targets.proteinG)
                    MacroBar(label: "Carbs", grams: totals?.carbsG ?? 0, goal: targets.carbsG)
                    MacroBar(label: "Fats", grams: totals?.fatG ?? 0, goal: targets.fatG)
                }
            }
            .padding(.top, 16)
            if showTargetsNote {
                Text("Targets from your assessment answers and goal.")
                    .appFont(12)
                    .foregroundStyle(.white.opacity(0.8))
                    .padding(.top, 10)
            }
        }
        .padding(.horizontal, 18)
        .padding(.top, 16)
        .padding(.bottom, 20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(AppColor.actionBlue))
    }

    private func leftLabel(_ left: Int) -> String {
        let formatted = left.magnitude.formatted(.number)
        if left > 0 { return "\(formatted) kcal left to eat" }
        if left == 0 { return "Daily calorie goal reached" }
        return "\(formatted) kcal over your goal"
    }
}

private struct CalorieRing: View {
    let kcal: Int
    let goal: Int
    let loading: Bool

    var body: some View {
        let progress = goal > 0 ? min(max(Double(kcal) / Double(goal), 0), 1) : 0
        ZStack {
            Circle()
                .stroke(Color.white.opacity(0.3), lineWidth: 12)
            if progress > 0 {
                Circle()
                    .trim(from: 0, to: progress)
                    .stroke(Color.white, style: StrokeStyle(lineWidth: 12, lineCap: .round))
                    .rotationEffect(.degrees(-90))
            }
            if loading {
                ProgressView().tint(.white)
            } else {
                VStack(spacing: 0) {
                    Text("\(kcal)/\(goal)")
                        .appFont(22, .bold)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                    Text("kcal today")
                        .appFont(13)
                }
                .foregroundStyle(.white)
                .padding(.horizontal, 16)
            }
        }
        .padding(6)
        .frame(width: 136, height: 136)
        .accessibilityElement()
        .accessibilityLabel("\(kcal) of \(goal) kcal today")
    }
}

private struct MacroBar: View {
    let label: String
    let grams: Double
    let goal: Int

    var body: some View {
        let progress = goal > 0 ? min(max(grams / Double(goal), 0), 1) : 0
        VStack(spacing: 6) {
            HStack {
                Text(label).appFont(12, .bold)
                Spacer()
                Text("\(Int(grams))g / \(goal)g").appFont(12)
            }
            .foregroundStyle(.white)
            GeometryReader { proxy in
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.white.opacity(0.3))
                    if progress > 0 {
                        Capsule().fill(Color.white).frame(width: proxy.size.width * progress)
                    }
                }
            }
            .frame(height: 6)
        }
        .accessibilityElement(children: .combine)
    }
}
