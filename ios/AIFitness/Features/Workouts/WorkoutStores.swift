import Foundation

/// One workout the user started, saved as they go so a half-finished workout still shows
/// where they stopped (exercise, set) and how much is left.
struct WorkoutLog: Codable, Identifiable, Equatable {
    /// When the workout was started (ms since 1970); also its id.
    let startedAtMillis: Int64
    let title: String
    let exerciseCount: Int
    let sets: Int
    /// Sets finished so far, out of `totalSteps` (= exercises x sets).
    var doneSteps: Int
    let totalSteps: Int
    /// Exercise the user was on when they last left (or the last one, when finished).
    var currentExercise: String
    /// 1-based set of `currentExercise`.
    var currentSet: Int
    /// 1-based position of `currentExercise` in the workout.
    var currentExerciseNumber: Int
    var activeSeconds: Int
    var kcal: Int
    var completed: Bool

    var id: Int64 { startedAtMillis }
    var progress: Double { totalSteps <= 0 ? 0 : Double(doneSteps) / Double(totalSteps) }
    var remainingSteps: Int { max(totalSteps - doneSteps, 0) }
    var startedAt: Date { Date(timeIntervalSince1970: TimeInterval(startedAtMillis) / 1000) }
}

/// Workout history on this phone (kept 60 days), newest first.
enum WorkoutLogStore {
    private static let key = "workout_logs"
    private static let keepFor: TimeInterval = 60 * 24 * 3600

    static func all() -> [WorkoutLog] {
        guard
            let data = UserDefaults.standard.data(forKey: key),
            let logs = try? JSONDecoder().decode([WorkoutLog].self, from: data)
        else { return [] }
        return logs.sorted { $0.startedAtMillis > $1.startedAtMillis }
    }

    static func since(_ from: Date) -> [WorkoutLog] {
        let fromMillis = Int64(from.timeIntervalSince1970 * 1000)
        return all().filter { $0.startedAtMillis >= fromMillis }
    }

    /// Inserts or replaces the log with the same start time.
    static func save(_ log: WorkoutLog) {
        let cutoff = Int64((Date().timeIntervalSince1970 - keepFor) * 1000)
        var updated = all().filter { $0.startedAtMillis != log.startedAtMillis && $0.startedAtMillis >= cutoff }
        updated.append(log)
        updated.sort { $0.startedAtMillis > $1.startedAtMillis }
        if let data = try? JSONEncoder().encode(updated) {
            UserDefaults.standard.set(data, forKey: key)
        }
        NotificationCenter.default.post(name: .workoutLogsChanged, object: nil)
    }

    static func clear() {
        UserDefaults.standard.removeObject(forKey: key)
        NotificationCenter.default.post(name: .workoutLogsChanged, object: nil)
    }
}

extension Notification.Name {
    static let workoutLogsChanged = Notification.Name("workoutLogsChanged")
}

/// A training plan the user built on the "Create your own" screens.
struct CustomWorkout: Codable, Identifiable, Hashable {
    let id: String
    var name: String
    var exerciseIds: [String]

    var exercises: [Exercise] { exerciseIds.compactMap(WorkoutCatalog.exercise) }
}

enum CustomWorkoutStore {
    private static let key = "custom_workouts"

    static func load() -> [CustomWorkout] {
        guard
            let data = UserDefaults.standard.data(forKey: key),
            let items = try? JSONDecoder().decode([CustomWorkout].self, from: data)
        else { return [] }
        return items
    }

    /// Inserts `workout`, or replaces the saved one with the same id. Returns the new list.
    @discardableResult
    static func save(_ workout: CustomWorkout) -> [CustomWorkout] {
        var items = load()
        if let index = items.firstIndex(where: { $0.id == workout.id }) {
            items[index] = workout
        } else {
            items.append(workout)
        }
        write(items)
        return items
    }

    @discardableResult
    static func delete(id: String) -> [CustomWorkout] {
        let items = load().filter { $0.id != id }
        write(items)
        return items
    }

    private static func write(_ items: [CustomWorkout]) {
        if let data = try? JSONEncoder().encode(items) {
            UserDefaults.standard.set(data, forKey: key)
        }
    }
}

/// Options on the "Workout Setting" screen.
struct WorkoutSettings: Codable, Equatable {
    var muted = false
    /// Volume for beeps and voice, 0...1.
    var volume: Double = 0.75
    /// Voice announces each exercise and counts down the last seconds.
    var autoCounting = false
    /// Rest between sets, 0 = no rest.
    var restSeconds = 15
    /// "Ready to go" countdown before the workout starts.
    var countdownSeconds = 10
}

enum WorkoutSettingsStore {
    private static let key = "workout_settings"

    static func load() -> WorkoutSettings {
        guard
            let data = UserDefaults.standard.data(forKey: key),
            let settings = try? JSONDecoder().decode(WorkoutSettings.self, from: data)
        else { return WorkoutSettings() }
        return settings
    }

    @discardableResult
    static func save(_ settings: WorkoutSettings) -> WorkoutSettings {
        if let data = try? JSONEncoder().encode(settings) {
            UserDefaults.standard.set(data, forKey: key)
        }
        return settings
    }
}
