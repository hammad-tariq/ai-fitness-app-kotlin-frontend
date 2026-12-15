import Foundation

enum PlanLevel: String {
    case beginner = "Beginner"
    case intermediate = "Intermediate"

    var label: String { rawValue }
}

struct PlanSession: Identifiable, Hashable {
    let index: Int
    let title: String
    let exercises: [Exercise]
    let sets: Int

    var id: Int { index }
    var minutes: Int { workoutMinutes(exercises, sets: sets) }
    var kcal: Int { workoutKcal(exercises, sets: sets) }
}

/// One week of sessions, repeated every week.
struct WorkoutPlan: Hashable {
    let name: String
    let level: PlanLevel
    let sessions: [PlanSession]
}

/// What the Home plan card shows.
struct PlanCardState {
    let plan: WorkoutPlan?
    var week: Int = 1
    var completed: Set<Int> = []

    /// First session of this week not finished yet; nil when the week is done.
    var next: PlanSession? { plan?.sessions.first { !completed.contains($0.index) } }
    var done: Int { plan?.sessions.filter { completed.contains($0.index) }.count ?? 0 }
}

/// Builds the weekly plan from the assessment answers. Same answers always give the same
/// plan (a port of `buildWorkoutPlan` in the Android `WorkoutPlan.kt`).
enum WorkoutPlanBuilder {
    /// `focus` picks extra exercises when the pool runs short; `avoid` keeps the other half of a split out.
    private enum SessionType: CaseIterable {
        case fatBurn, fullBody, upper, lower, push, pull, legs, core, cardio, mobility

        var title: String {
            switch self {
            case .fatBurn: return "Fat Burn"
            case .fullBody: return "Full Body"
            case .upper: return "Upper Strength"
            case .lower: return "Lower Strength"
            case .push: return "Push Day"
            case .pull: return "Pull Day"
            case .legs: return "Leg Day"
            case .core: return "Core"
            case .cardio: return "Cardio Endurance"
            case .mobility: return "Mobility & Recovery"
            }
        }

        var pool: [String] {
            switch self {
            case .fatBurn: return ["jumping_jacks", "high_knees", "squats", "mountain_climbers", "push_ups", "burpees", "bicycle_crunches", "lunges", "planks", "step_ups"]
            case .fullBody: return ["squats", "push_ups", "rows", "lunges", "glute_bridges", "planks", "shoulder_press", "dead_bugs"]
            case .upper: return ["push_ups", "rows", "chest_press", "shoulder_press", "bicep_curls", "overhead_press", "planks"]
            case .lower: return ["squats", "lunges", "glute_bridges", "step_ups", "deadlifts", "calf_raises", "leg_raises"]
            case .push: return ["bench_press", "push_ups", "chest_press", "overhead_press", "shoulder_press", "planks"]
            case .pull: return ["deadlifts", "rows", "bicep_curls", "dead_bugs", "leg_raises", "glute_bridges"]
            case .legs: return ["squats", "lunges", "glute_bridges", "step_ups", "calf_raises", "deadlifts"]
            case .core: return ["planks", "crunches", "dead_bugs", "bicycle_crunches", "leg_raises", "mountain_climbers"]
            case .cardio: return ["jumping_jacks", "step_ups", "high_knees", "squats", "mountain_climbers", "lunges", "burpees"]
            case .mobility: return ["cat_cow", "downward_dog", "hip_stretches", "childs_pose", "mobility_drills", "breathing", "gentle_stretches"]
            }
        }

        var focus: Set<FocusArea> {
            switch self {
            case .fatBurn: return [.fullBody, .legs, .abs]
            case .fullBody: return [.fullBody, .legs, .chest, .back, .abs]
            case .upper: return [.chest, .back, .shoulders, .arms]
            case .lower: return [.legs, .calves]
            case .push: return [.chest, .shoulders, .arms]
            case .pull: return [.back, .arms]
            case .legs: return [.legs, .calves]
            case .core: return [.abs]
            case .cardio: return [.fullBody, .legs, .calves]
            case .mobility: return [.fullBody, .back, .legs, .shoulders]
            }
        }

        var avoid: Set<FocusArea> {
            switch self {
            case .push: return [.back]
            case .pull: return [.chest, .shoulders]
            default: return []
            }
        }
    }

    /// A session is never shorter than this, even if it has to leave its focus.
    private static let minSessionExercises = 4

    /// Gentle exercises used to fill a session when limitations remove too many.
    private static let lowImpactFallback = [
        "glute_bridges", "dead_bugs", "planks", "calf_raises", "crunches",
        "cat_cow", "mobility_drills", "hip_stretches", "gentle_stretches", "breathing",
    ]

    /// Heavy barbell lifts kept out of beginner plans, with a beginner-friendly swap.
    private static let beginnerSwaps: [String: String] = [
        "bench_press": "chest_press",
        "deadlifts": "glute_bridges",
        "overhead_press": "shoulder_press",
        "burpees": "squats",
    ]

    /// Exercises to avoid for limitations typed or picked on the assessment.
    static func excludedExercises(for limitations: [String]) -> Set<String> {
        let text = limitations.joined(separator: " ").lowercased()
        var out = Set<String>()
        if text.contains("back") || text.contains("spine") {
            out.formUnion(["deadlifts", "burpees", "rows", "leg_raises", "bicycle_crunches", "overhead_press"])
        }
        if text.contains("arthritis") || text.contains("knee") || text.contains("joint") {
            out.formUnion(["burpees", "jumping_jacks", "high_knees", "mountain_climbers", "lunges", "step_ups"])
        }
        if text.contains("asthma") {
            out.formUnion(["burpees", "high_knees", "mountain_climbers", "jumping_jacks"])
        }
        if text.contains("obes") {
            out.formUnion(["burpees", "jumping_jacks", "high_knees", "mountain_climbers"])
        }
        if text.contains("shoulder") {
            out.formUnion(["overhead_press", "shoulder_press", "bench_press"])
        }
        if text.contains("wrist") {
            out.formUnion(["push_ups", "mountain_climbers", "burpees"])
        }
        return out
    }

    private static func rotation(for goal: FitnessGoal, days: Int) -> [SessionType] {
        let list: [SessionType]
        switch goal {
        case .loseWeight:
            list = [.fatBurn, .fullBody, .core, .cardio, .fatBurn, .lower, .mobility]
        case .bulks:
            if days <= 3 {
                list = [.fullBody, .upper, .lower]
            } else if days == 4 {
                list = [.upper, .lower, .upper, .lower]
            } else {
                list = [.push, .pull, .legs, .push, .pull, .legs, .mobility]
            }
        case .endurance:
            list = [.cardio, .lower, .core, .fullBody, .cardio, .upper, .mobility]
        case .aiCoach, .justTrying:
            list = [.fullBody, .upper, .lower, .core, .cardio, .fullBody, .mobility]
        }
        return Array(list.prefix(min(max(days, 1), 7)))
    }

    private static func planName(_ goal: FitnessGoal) -> String {
        switch goal {
        case .loseWeight: return "Fat Loss Plan"
        case .bulks: return "Muscle Building Plan"
        case .endurance: return "Endurance Plan"
        case .aiCoach, .justTrying: return "Balanced Fitness Plan"
        }
    }

    static func build(_ profile: AssessmentProfile) -> WorkoutPlan {
        let level: PlanLevel = profile.experienced && profile.age < 60 ? .intermediate : .beginner
        let poorSleep = profile.sleep == .bad || profile.sleep == .insomniac
        let excluded = excludedExercises(for: profile.limitations)
        var types = rotation(for: profile.goal, days: profile.daysPerWeek)
        // Poor sleep: make the last session of a 4+ day week a recovery day.
        if poorSleep && types.count >= 4 && !types.contains(.mobility) {
            types = Array(types.dropLast()) + [.mobility]
        }
        var perSession = level == .intermediate ? 7 : 6
        if profile.age >= 50 { perSession -= 1 }
        if poorSleep { perSession -= 1 }
        perSession = max(perSession, 5)
        // 3 sets for everyone; 60+ gets 2 to keep sessions manageable.
        let sets = profile.age >= 60 ? 2 : 3
        let workSeconds = level == .intermediate ? 45 : 30

        var seen: [SessionType: Int] = [:]
        var sessions: [PlanSession] = []
        for (index, type) in types.enumerated() {
            let occurrence = seen[type, default: 0]
            seen[type] = occurrence + 1

            var pool = type.pool
            if level == .beginner { pool = pool.map { beginnerSwaps[$0] ?? $0 } }
            pool = uniqued(pool).filter { !excluded.contains($0) }
            // Second "Upper Strength" etc. starts further into the pool for variety.
            let shift = pool.isEmpty ? 0 : (occurrence * 2) % pool.count
            pool = Array(pool.dropFirst(shift)) + Array(pool.prefix(shift))

            let count = type == .mobility ? 5 : perSession
            // Top up a short pool with exercises of the same focus (stretches only on mobility
            // days, gentlest first), so a Core day stays a core day; only below the minimum
            // does it fall back to the general low-impact list.
            let candidates = WorkoutCatalog.exercises.enumerated().filter { pair -> Bool in
                // Split up so the compiler doesn't time out on one long expression.
                let ex = pair.element
                let allowed = !excluded.contains(ex.id) && !pool.contains(ex.id)
                let notSwapped = level != .beginner || beginnerSwaps[ex.id] == nil
                let rightIntensity = (type == .mobility) == (ex.met < 3)
                let matchesFocus = ex.focusAreas.contains { type.focus.contains($0) }
                let avoided = ex.focusAreas.contains { type.avoid.contains($0) }
                return allowed && notSwapped && rightIntensity && matchesFocus && !avoided
            }
            // Stable sort: low-impact first, then by MET, then catalog order.
            let fillers = candidates.sorted { a, b in
                let aLow = lowImpactFallback.contains(a.element.id)
                let bLow = lowImpactFallback.contains(b.element.id)
                if aLow != bLow { return aLow }
                if a.element.met != b.element.met { return a.element.met < b.element.met }
                return a.offset < b.offset
            }.map { $0.element.id }

            let onFocus = Array((pool + fillers).prefix(count))
            let ids: [String]
            if onFocus.count >= minSessionExercises {
                ids = onFocus
            } else {
                let extra = lowImpactFallback.filter { !excluded.contains($0) && !onFocus.contains($0) }
                ids = Array((onFocus + extra).prefix(minSessionExercises))
            }
            let exercises = ids.compactMap(WorkoutCatalog.exercise).map { ex in
                // Stretches / holds keep their own length; everything else uses the level's work time.
                ex.met < 3 ? ex : ex.with(seconds: workSeconds)
            }
            let total = types.filter { $0 == type }.count
            sessions.append(
                PlanSession(
                    index: index,
                    title: total > 1 ? "\(type.title) \(occurrence + 1)" : type.title,
                    exercises: exercises,
                    sets: sets
                )
            )
        }
        return WorkoutPlan(name: planName(profile.goal), level: level, sessions: sessions)
    }

    private static func uniqued(_ items: [String]) -> [String] {
        var seen = Set<String>()
        return items.filter { seen.insert($0).inserted }
    }
}
