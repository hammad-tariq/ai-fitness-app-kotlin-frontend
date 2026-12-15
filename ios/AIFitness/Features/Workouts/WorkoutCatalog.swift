import SwiftUI

/// Muscle groups shown in the "Focus Area" row and as filter chips.
enum FocusArea: String, CaseIterable, Codable, Hashable {
    case fullBody, chest, back, shoulders, arms, abs, legs, calves

    var label: String {
        switch self {
        case .fullBody: return "Full Body"
        case .chest: return "Chest"
        case .back: return "Back"
        case .shoulders: return "Shoulders"
        case .arms: return "Arms"
        case .abs: return "Abs & Core"
        case .legs: return "Legs"
        case .calves: return "Calves"
        }
    }

    var image: String {
        switch self {
        case .fullBody: return "ful_body"
        case .chest: return "chest"
        case .back: return "back"
        case .shoulders: return "shoulders"
        case .arms: return "arms"
        case .abs: return "abs"
        case .legs: return "legs"
        case .calves: return "calves"
        }
    }
}

/// Body weight used for calorie estimates: the assessment answer; 70 kg until then.
enum UserBody {
    static var weightKg: Double = 70
}

struct Exercise: Identifiable, Hashable {
    let id: String
    let name: String
    /// Work time for one set.
    var seconds: Int
    /// Metabolic equivalent (Compendium of Physical Activities).
    let met: Double
    let focusAreas: [FocusArea]

    /// Thumbnail = picture of the main muscle group the exercise works.
    var image: String { (focusAreas.first ?? .fullBody).image }

    var durationLabel: String {
        String(format: "%02d : %02d", seconds / 60, seconds % 60)
    }

    /// kcal for one set: MET x 3.5 x kg / 200 per minute of work.
    func kcalPerSet(weightKg: Double = UserBody.weightKg) -> Double {
        met * 3.5 * weightKg / 200 * Double(seconds) / 60
    }

    /// Rounded kcal for one set, for labels.
    var kcal: Int { max(1, Int(kcalPerSet().rounded())) }

    func with(seconds: Int) -> Exercise {
        var copy = self
        copy.seconds = seconds
        return copy
    }
}

struct WorkoutProgram: Identifiable, Hashable {
    let id: String
    let title: String
    let image: String
    let background: Color
    let accent: Color
    let exerciseIds: [String]
    var sets: Int = WorkoutDefaults.sets

    var exercises: [Exercise] { exerciseIds.compactMap(WorkoutCatalog.exercise) }
    var minutes: Int { workoutMinutes(exercises, sets: sets) }
    var kcal: Int { workoutKcal(exercises, sets: sets) }
}

/// Library workouts use 3 sets; rests (default 15 s) are included in the minute estimate.
enum WorkoutDefaults {
    static let sets = 3
    static let restSeconds = 15
}

func workoutMinutes(_ exercises: [Exercise], sets: Int = WorkoutDefaults.sets, restSeconds: Int = WorkoutDefaults.restSeconds) -> Int {
    let seconds = exercises.reduce(0) { $0 + ($1.seconds + restSeconds) * sets }
    return Int((Double(seconds) / 60).rounded(.up))
}

func workoutKcal(_ exercises: [Exercise], sets: Int = WorkoutDefaults.sets) -> Int {
    Int((exercises.reduce(0.0) { $0 + $1.kcalPerSet() } * Double(sets)).rounded())
}

enum WorkoutCatalog {
    private static func ex(_ id: String, _ name: String, _ seconds: Int, _ met: Double, _ areas: FocusArea...) -> Exercise {
        Exercise(id: id, name: name, seconds: seconds, met: met, focusAreas: areas)
    }

    static let exercises: [Exercise] = [
        ex("push_ups", "Push-ups", 30, 8.0, .chest, .arms, .shoulders, .fullBody),
        ex("squats", "Squats", 40, 5.0, .legs, .fullBody),
        ex("lunges", "Lunges", 40, 4.0, .legs, .calves),
        ex("burpees", "Burpees", 30, 8.0, .fullBody, .legs, .chest),
        ex("planks", "Planks", 45, 3.8, .abs, .fullBody, .shoulders),
        ex("chest_press", "Chest Press", 40, 5.0, .chest, .arms),
        ex("shoulder_press", "Shoulder Press", 40, 5.0, .shoulders, .arms),
        ex("bicep_curls", "Bicep Curls", 35, 3.5, .arms),
        ex("rows", "Rows", 40, 5.0, .back, .arms),
        ex("glute_bridges", "Glute Bridges", 40, 3.5, .legs, .abs),
        ex("calf_raises", "Calf Raises", 35, 3.0, .calves, .legs),
        ex("step_ups", "Step-ups", 40, 6.0, .legs, .calves),
        ex("crunches", "Crunches", 35, 3.8, .abs),
        ex("leg_raises", "Leg Raises", 35, 3.8, .abs, .legs),
        ex("bicycle_crunches", "Bicycle Crunches", 35, 4.0, .abs),
        ex("dead_bugs", "Dead Bugs", 40, 3.0, .abs, .back),
        ex("jumping_jacks", "Jumping Jacks", 30, 8.0, .fullBody, .calves),
        ex("mountain_climbers", "Mountain Climbers", 30, 8.0, .fullBody, .abs, .shoulders),
        ex("high_knees", "High Knees", 30, 8.0, .fullBody, .legs, .calves),
        ex("bench_press", "Barbell Bench Press", 40, 6.0, .chest, .arms, .shoulders),
        ex("deadlifts", "Deadlifts", 40, 6.0, .back, .legs, .fullBody),
        ex("overhead_press", "Overhead Press", 40, 5.0, .shoulders, .arms),
        ex("cat_cow", "Cat-Cow", 45, 2.5, .back, .abs),
        ex("childs_pose", "Child's Pose", 45, 2.0, .back, .shoulders),
        ex("downward_dog", "Downward Dog", 45, 2.5, .fullBody, .calves, .shoulders),
        ex("hip_stretches", "Hip Stretches", 45, 2.3, .legs),
        ex("gentle_stretches", "Gentle Stretches", 45, 2.3, .fullBody),
        ex("mobility_drills", "Mobility Drills", 40, 2.8, .fullBody, .shoulders),
        ex("breathing", "Breathing Exercises", 60, 1.5, .fullBody),
    ]

    private static let byId: [String: Exercise] = Dictionary(uniqueKeysWithValues: exercises.map { ($0.id, $0) })

    /// Pose pictures ("*_statue") for the exercises that have one.
    private static let photos: [String: String] = [
        "push_ups": "pushups_statue",
        "squats": "squats_statue",
        "lunges": "lunges_statue",
        "burpees": "burpees_statue",
        "planks": "planl_statue",
        "chest_press": "chestpress_statue",
        "shoulder_press": "shulderpress_statue",
        "overhead_press": "shulderpress_statue",
        "bicep_curls": "bicep_curls_statue",
        "step_ups": "step_ups_statue",
        "crunches": "crunshes_statue",
        "leg_raises": "legraises_statue",
        "bicycle_crunches": "bicycler_crunhes_statue",
        "dead_bugs": "dead_bugs_statue",
        "jumping_jacks": "jumpingjacks_statue",
        "mountain_climbers": "mountainclibers_statue",
        "high_knees": "highkness_statue",
        "bench_press": "bench_press_statue",
        "deadlifts": "deadlifts_statue",
    ]

    /// The exercise's own pose picture, or nil when there isn't one yet.
    static func photo(for exercise: Exercise) -> String? { photos[exercise.id] }

    static func exercise(_ id: String) -> Exercise? { byId[id] }

    static func exercises(for area: FocusArea?) -> [Exercise] {
        guard let area else { return exercises }
        return exercises.filter { $0.focusAreas.contains(area) }
    }

    /// "Pick for you" programs, the same 8 workouts as the Home screen cards.
    static let programs: [WorkoutProgram] = [
        WorkoutProgram(id: "full_body", title: "Full Body Workout", image: "full_body_workout",
                       background: Color(hex: 0xA29BF0), accent: Color(hex: 0x5F59A1),
                       exerciseIds: ["push_ups", "squats", "lunges", "burpees", "planks"]),
        WorkoutProgram(id: "upper_body", title: "Upper Body Workout", image: "upper_body_workout",
                       background: Color(hex: 0xF59494), accent: Color(hex: 0xBA6767),
                       exerciseIds: ["push_ups", "chest_press", "shoulder_press", "bicep_curls", "rows"]),
        WorkoutProgram(id: "lower_body", title: "Lower Body Workout", image: "lower_body_workout",
                       background: Color(hex: 0x82C9B5), accent: Color(hex: 0x63B49D),
                       exerciseIds: ["squats", "lunges", "glute_bridges", "calf_raises", "step_ups"]),
        WorkoutProgram(id: "abs_core", title: "Abs & Core Workout", image: "abs_work_out",
                       background: Color(hex: 0x48A7D6), accent: Color(hex: 0x1D79A7),
                       exerciseIds: ["planks", "crunches", "leg_raises", "bicycle_crunches", "dead_bugs"]),
        WorkoutProgram(id: "fat_loss", title: "Fat Loss & HIIT", image: "fat_loss",
                       background: Color(hex: 0xF3B477), accent: Color(hex: 0xE39345),
                       exerciseIds: ["jumping_jacks", "mountain_climbers", "high_knees", "burpees"]),
        WorkoutProgram(id: "muscle_building", title: "Muscle Building", image: "muscle_building",
                       background: Color(hex: 0xB69AE8), accent: Color(hex: 0x9271CE),
                       exerciseIds: ["bench_press", "deadlifts", "squats", "rows", "overhead_press"]),
        WorkoutProgram(id: "yoga", title: "Yoga & Flexibility", image: "yoga",
                       background: Color(hex: 0xA4C6A0), accent: Color(hex: 0x8AB585),
                       exerciseIds: ["cat_cow", "childs_pose", "downward_dog", "hip_stretches"]),
        WorkoutProgram(id: "recovery", title: "Recovery & Stretching", image: "recovery_exe",
                       background: Color(hex: 0x85C7E8), accent: Color(hex: 0x68B5DB),
                       exerciseIds: ["gentle_stretches", "mobility_drills", "breathing"]),
    ]

    /// "Stretching & Warm Up" cards (alternating purple / pink like the design).
    static let warmups: [WorkoutProgram] = [
        WorkoutProgram(id: "warmup_before", title: "Before Workout Warmup", image: "main_screen_work",
                       background: Color(hex: 0xA29BF0), accent: Color(hex: 0x5F59A1),
                       exerciseIds: ["jumping_jacks", "high_knees", "mobility_drills", "hip_stretches",
                                     "cat_cow", "downward_dog", "gentle_stretches", "breathing"],
                       // One round: a warm-up should take minutes (about 7), not most of a workout.
                       sets: 1),
        WorkoutProgram(id: "warmup_flexibility", title: "Yoga & Flexibility", image: "main_screen_work",
                       background: Color(hex: 0xF59494), accent: Color(hex: 0xBA6767),
                       exerciseIds: ["cat_cow", "childs_pose", "downward_dog", "hip_stretches"]),
        WorkoutProgram(id: "warmup_recovery", title: "Recovery & Stretching", image: "main_screen_work",
                       background: Color(hex: 0xA29BF0), accent: Color(hex: 0x5F59A1),
                       exerciseIds: ["gentle_stretches", "mobility_drills", "breathing"]),
    ]

    static func program(_ id: String) -> WorkoutProgram? {
        (programs + warmups).first { $0.id == id }
    }
}
