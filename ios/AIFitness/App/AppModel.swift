import Foundation
import Observation

/// App-wide state shared by the tabs: the assessment answers, the weekly plan built from
/// them and which plan sessions were done this week.
@Observable
final class AppModel {
    private(set) var profile: AssessmentProfile?
    private(set) var plan: WorkoutPlan?
    private(set) var completedThisWeek: Set<Int>
    let clientId: String

    init() {
        let saved = ProfileStore.loadProfile()
        profile = saved
        plan = saved.map(WorkoutPlanBuilder.build)
        completedThisWeek = ProfileStore.completedThisWeek()
        clientId = ClientIdStore.getOrCreate()
        if let saved { UserBody.weightKg = Double(saved.weightKg) }
    }

    func saveProfile(_ profile: AssessmentProfile) {
        ProfileStore.saveProfile(profile)
        self.profile = profile
        plan = WorkoutPlanBuilder.build(profile)
        completedThisWeek = []
        // Calorie estimates use the body weight from the assessment.
        UserBody.weightKg = Double(profile.weightKg)
    }

    /// Records a finished plan session for this week.
    func markCompleted(sessionIndex: Int) {
        completedThisWeek = ProfileStore.markCompleted(sessionIndex)
    }

    /// Re-reads the week, e.g. when the app comes back on a new Monday.
    func refreshWeek() {
        completedThisWeek = ProfileStore.completedThisWeek()
    }

    var weekNumber: Int {
        profile.map(ProfileStore.weekNumber) ?? 1
    }

    /// What the Home plan card shows.
    var planCard: PlanCardState {
        PlanCardState(plan: plan, week: weekNumber, completed: completedThisWeek)
    }

    /// Clears the assessment so the app starts again from the splash.
    func resetProfile() {
        ProfileStore.clearProfile()
        profile = nil
        plan = nil
        completedThisWeek = []
    }
}
