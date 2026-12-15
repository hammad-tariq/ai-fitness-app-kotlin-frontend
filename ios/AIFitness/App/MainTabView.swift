import SwiftUI
import Observation

/// Full-screen pages opened over the tabs. The tab bar is hidden while any is open.
enum AppRoute: Hashable {
    // Workout
    case focusArea(FocusArea?)
    case pickForYou
    case warmups
    case program(String)
    case customProgram(String)
    /// A session of the user's assessment-based plan.
    case planSession(Int)
    case createYourOwn
    case selectExercises
    case newTraining
    case instruction(String)
    case workoutSettings
    case player
    // Nutrition
    case scanFood
    case scanLogs
    // AI Coach
    case coachHistory
    // App
    case settings
}

enum AppTab: Int, CaseIterable {
    case home, workout, nutrition, coach

    var title: String {
        switch self {
        case .home: return "Home"
        case .workout: return "Workout"
        case .nutrition: return "Nutrition"
        case .coach: return "AI coach"
        }
    }

    var icon: String {
        switch self {
        case .home: return "home"
        case .workout: return "workout"
        case .nutrition: return "nutrition"
        case .coach: return "ai_coach"
        }
    }
}

/// Which tab is showing and the stack of pages above it.
@Observable
final class Router {
    var path: [AppRoute] = []
    var tab: AppTab = .home
    /// The assessment opened again from the app (Home card or Settings).
    var showAssessment = false

    func push(_ route: AppRoute) {
        path.append(route)
    }

    func pop() {
        if !path.isEmpty { path.removeLast() }
    }

    /// Back to `route` if it is open, keeping the pages below it. Returns false if it isn't open.
    @discardableResult
    func popTo(_ route: AppRoute) -> Bool {
        guard let index = path.lastIndex(of: route) else { return false }
        path = Array(path.prefix(index + 1))
        return true
    }

    /// Replaces the top page.
    func replaceTop(with route: AppRoute) {
        if path.isEmpty {
            path = [route]
        } else {
            path[path.count - 1] = route
        }
    }
}

/// Home, Workout, Nutrition and AI coach with the bottom tab bar (the Android app's
/// `HomeScreen`). Progress (steps, weight, sleep, water) comes with a later version.
struct MainTabView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.scenePhase) private var scenePhase
    @State private var router = Router()
    @State private var workouts = WorkoutFlow()
    @State private var keyboardVisible = false

    var body: some View {
        NavigationStack(path: $router.path) {
            VStack(spacing: 0) {
                Group {
                    switch router.tab {
                    case .home: HomeView()
                    case .workout: WorkoutTabView()
                    case .nutrition: NutritionView()
                    case .coach: AiCoachView()
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                // Hidden while typing, so the coach's input sits right above the keyboard.
                if !keyboardVisible {
                    TabBar(selected: $router.tab)
                }
            }
            .background(AppColor.assessmentBg.ignoresSafeArea())
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(for: AppRoute.self) { route in
                RouteView(route: route)
                    .toolbar(.hidden, for: .navigationBar)
            }
        }
        .environment(router)
        .environment(workouts)
        .fullScreenCover(isPresented: $router.showAssessment) {
            AssessmentFlowView(
                onFinish: { profile in
                    model.saveProfile(profile)
                    router.showAssessment = false
                },
                onExit: { router.showAssessment = false }
            )
            .preferredColorScheme(.light)
        }
        .onChange(of: scenePhase) { _, phase in
            // A new week may have started while the app was in the background.
            if phase == .active { model.refreshWeek() }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { _ in
            keyboardVisible = true
        }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in
            keyboardVisible = false
        }
    }
}

private struct TabBar: View {
    @Binding var selected: AppTab

    var body: some View {
        HStack(spacing: 0) {
            ForEach(AppTab.allCases, id: \.self) { tab in
                let isSelected = tab == selected
                Button {
                    selected = tab
                } label: {
                    VStack(spacing: 2) {
                        AppIcon(
                            name: tab.icon,
                            size: 20,
                            color: isSelected ? AppColor.brandPrimary : AppColor.tabInactive
                        )
                        Text(tab.title)
                            .appFont(10, isSelected ? .bold : .regular)
                            .foregroundStyle(isSelected ? AppColor.brandPrimary : AppColor.tabInactive)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 2)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(tab.title)
                .accessibilityAddTraits(isSelected ? .isSelected : [])
            }
        }
        .padding(.top, 6)
        .padding(.bottom, 8)
        .background(Color.white.ignoresSafeArea(edges: .bottom))
    }
}

/// The page for a route.
private struct RouteView: View {
    let route: AppRoute

    var body: some View {
        switch route {
        case .focusArea(let area):
            WorkoutPage { FocusAreaView(initialArea: area) }
        case .pickForYou:
            WorkoutPage { PickForYouView() }
        case .warmups:
            WorkoutPage { WarmupsView() }
        case .program(let id):
            WorkoutPage { ProgramRouteView(programId: id) }
        case .customProgram(let id):
            WorkoutPage { CustomProgramRouteView(workoutId: id) }
        case .planSession(let index):
            WorkoutPage { PlanSessionRouteView(index: index) }
        case .createYourOwn:
            WorkoutPage { CreateYourOwnView() }
        case .selectExercises:
            WorkoutPage { SelectExercisesView() }
        case .newTraining:
            WorkoutPage { NewTrainingView() }
        case .instruction(let id):
            WorkoutPage { InstructionRouteView(exerciseId: id) }
        case .workoutSettings:
            WorkoutPage { WorkoutSettingView() }
        case .player:
            WorkoutPage { WorkoutPlayerView() }
        case .scanFood:
            ScanFoodHomeView()
        case .scanLogs:
            ScanLogsView()
        case .coachHistory:
            CoachHistoryView()
        case .settings:
            WorkoutPage { SettingsView() }
        }
    }
}

/// White-to-lavender background of every Workout page.
struct WorkoutPage<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(spacing: 0) {
            content
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .background(AppGradient.workoutScreen.ignoresSafeArea())
    }
}
