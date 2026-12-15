import Foundation
import Observation

/// Training being built on the "Create your own" pages.
struct WorkoutDraft: Equatable {
    var id: String?
    var name = "New Training"
    var named = false
    var exerciseIds: [String] = []
    var unchecked: Set<String> = []

    var checkedIds: [String] { exerciseIds.filter { !unchecked.contains($0) } }
}

/// State shared by the Workout pages: saved trainings, workout settings, the training
/// being built and the workout being played.
@Observable
final class WorkoutFlow {
    private(set) var customWorkouts: [CustomWorkout] = CustomWorkoutStore.load()
    private(set) var settings: WorkoutSettings = WorkoutSettingsStore.load()
    var draft = WorkoutDraft()
    private(set) var player: PlayerState?

    @ObservationIgnored private var cuesStorage: WorkoutCues?

    /// Beeps and voice for the running workout, made when first needed.
    var cues: WorkoutCues {
        if let cues = cuesStorage { return cues }
        let cues = WorkoutCues()
        cuesStorage = cues
        return cues
    }

    func updateSettings(_ new: WorkoutSettings) {
        settings = WorkoutSettingsStore.save(new)
    }

    func customWorkout(_ id: String) -> CustomWorkout? {
        customWorkouts.first { $0.id == id }
    }

    func saveCustom(_ workout: CustomWorkout) {
        customWorkouts = CustomWorkoutStore.save(workout)
    }

    func deleteCustom(_ id: String) {
        customWorkouts = CustomWorkoutStore.delete(id: id)
    }

    /// Starts the editor on a saved training.
    func edit(_ workout: CustomWorkout) {
        draft = WorkoutDraft(id: workout.id, name: workout.name, named: true, exerciseIds: workout.exerciseIds)
    }

    // MARK: Draft

    func toggleInSelection(_ id: String) {
        if draft.exerciseIds.contains(id) && !draft.unchecked.contains(id) {
            draft.exerciseIds.removeAll { $0 == id }
        } else {
            if !draft.exerciseIds.contains(id) { draft.exerciseIds.append(id) }
            draft.unchecked.remove(id)
        }
    }

    func toggleChecked(_ id: String) {
        if draft.unchecked.contains(id) {
            draft.unchecked.remove(id)
        } else {
            draft.unchecked.insert(id)
        }
    }

    /// Saves the draft and returns the saved training.
    func saveDraft(named name: String) -> CustomWorkout {
        let workout = CustomWorkout(id: draft.id ?? UUID().uuidString, name: name, exerciseIds: draft.checkedIds)
        saveCustom(workout)
        draft = WorkoutDraft()
        return workout
    }

    // MARK: Player

    func startWorkout(title: String, exercises: [Exercise], sets: Int = WorkoutDefaults.sets, planSessionIndex: Int? = nil) {
        player = PlayerState.start(title: title, exercises: exercises, settings: settings, sets: sets, planSessionIndex: planSessionIndex)
    }

    /// Applies a new player state: ticks the plan session off when most sets were done and
    /// saves progress to the workout history on every set change.
    func updatePlayer(_ next: PlayerState, model: AppModel) {
        guard let current = player else { return }
        if let index = next.planSessionIndex,
           next.phase == .done, current.phase != .done, next.countsAsDone {
            model.markCompleted(sessionIndex: index)
        }
        if next.phase != .ready,
           next.doneSteps != current.doneSteps || next.step != current.step || current.phase == .ready {
            WorkoutLogStore.save(next.toLog())
        }
        player = next
    }

    func closePlayer() {
        player = nil
        cuesStorage?.release()
        cuesStorage = nil
    }
}

enum PlayerPhase: String {
    case ready, work, rest, done
}

/// Progress through a workout; kept by `WorkoutFlow` so it survives opening Instruction or Setting.
struct PlayerState: Equatable {
    let title: String
    let exercises: [Exercise]
    var sets: Int = WorkoutDefaults.sets
    /// Plan session being played, recorded as done when the workout finishes.
    var planSessionIndex: Int?
    var step = 0
    var phase: PlayerPhase = .ready
    var remaining: Int
    var phaseLength: Int
    var paused = false
    /// Identifies this run in the workout history.
    var startedAtMillis = Int64(Date().timeIntervalSince1970 * 1000)
    /// Time actually spent in work sets, and the calories for it.
    var workedSeconds = 0
    var workedKcal: Double = 0
    /// Sets left with Skip before half their time; a set finished later is removed again.
    var skippedSteps: Set<Int> = []

    /// One step = one set of one exercise.
    var stepCount: Int { exercises.count * sets }
    var exerciseIndex: Int { min(max(step / max(sets, 1), 0), max(exercises.count - 1, 0)) }
    var exercise: Exercise? { exercises.isEmpty ? nil : exercises[exerciseIndex] }
    var set: Int { step % max(sets, 1) + 1 }

    /// Sets fully finished: the current one counts once its work time is over.
    var doneSteps: Int {
        switch phase {
        case .ready: return 0
        case .work: return step
        case .rest: return step + 1
        case .done: return stepCount
        }
    }

    /// Finished with most sets really done: only then does it count as a completed workout.
    var countsAsDone: Bool { phase == .done && skippedSteps.count * 2 <= stepCount }

    var isInProgress: Bool { phase == .work || phase == .rest }

    static func start(title: String, exercises: [Exercise], settings: WorkoutSettings, sets: Int, planSessionIndex: Int?) -> PlayerState {
        PlayerState(
            title: title,
            exercises: exercises,
            sets: max(sets, 1),
            planSessionIndex: planSessionIndex,
            remaining: settings.countdownSeconds,
            phaseLength: settings.countdownSeconds
        )
    }

    /// Snapshot for the workout history.
    func toLog() -> WorkoutLog {
        WorkoutLog(
            startedAtMillis: startedAtMillis,
            title: title,
            exerciseCount: exercises.count,
            sets: sets,
            doneSteps: doneSteps,
            totalSteps: stepCount,
            currentExercise: exercise?.name ?? "",
            currentSet: set,
            currentExerciseNumber: exerciseIndex + 1,
            activeSeconds: workedSeconds,
            kcal: Int(workedKcal.rounded()),
            completed: countsAsDone
        )
    }

    private func work(_ step: Int) -> PlayerState {
        var s = self
        s.step = step
        s.phase = .work
        s.paused = false
        let seconds = s.exercise?.seconds ?? 30
        s.remaining = seconds
        s.phaseLength = seconds
        return s
    }

    /// Moves to the next phase (also used by Skip).
    func advance(_ settings: WorkoutSettings) -> PlayerState {
        switch phase {
        case .ready:
            return work(0)
        case .work:
            if step >= stepCount - 1 {
                var s = self
                s.phase = .done
                s.remaining = 0
                s.paused = false
                return s
            }
            if settings.restSeconds > 0 {
                var s = self
                s.phase = .rest
                s.remaining = settings.restSeconds
                s.phaseLength = settings.restSeconds
                s.paused = false
                return s
            }
            return work(step + 1)
        case .rest:
            return work(step + 1)
        case .done:
            return self
        }
    }

    /// One second of the current work set done.
    func workedOneSecond() -> PlayerState {
        guard let ex = exercise else { return self }
        var s = self
        s.workedSeconds += 1
        s.workedKcal += ex.kcalPerSet() / Double(max(ex.seconds, 1))
        return s
    }

    /// One second passed: count down, or move on when the time is up.
    func tick(_ settings: WorkoutSettings) -> PlayerState {
        let s = phase == .work ? workedOneSecond() : self
        if s.remaining > 1 {
            var next = s
            next.remaining -= 1
            return next
        }
        return s.timeUp(settings)
    }

    /// The timer ran out: a work set that ran to the end is done, even if it was skipped before.
    private func timeUp(_ settings: WorkoutSettings) -> PlayerState {
        var s = self
        if phase == .work { s.skippedSteps.remove(step) }
        return s.advance(settings)
    }

    /// Skip during a set: leaving before half its time counts the set as skipped.
    func skip(_ settings: WorkoutSettings) -> PlayerState {
        if phase == .work && (phaseLength - remaining) * 2 < phaseLength {
            var s = self
            s.skippedSteps.insert(step)
            return s.advance(settings)
        }
        return advance(settings)
    }

    func previous() -> PlayerState {
        phase == .rest ? work(step) : work(max(step - 1, 0))
    }

    func togglePaused() -> PlayerState {
        var s = self
        s.paused.toggle()
        return s
    }

    func withPaused(_ paused: Bool) -> PlayerState {
        var s = self
        s.paused = paused
        return s
    }

    /// The step after this one (for "Next: ..." during a rest).
    var nextStepState: PlayerState {
        var s = self
        s.step = step + 1
        return s
    }
}

/// "05:00" for 300 seconds.
func formatClock(_ seconds: Int) -> String {
    String(format: "%02d:%02d", seconds / 60, seconds % 60)
}

/// "1 Exercise" / "5 Exercises".
func exerciseCountTitle(_ count: Int) -> String {
    count == 1 ? "1 Exercise" : "\(count) Exercises"
}

/// "1 exercise" / "5 exercises" (with a no-break space, as on Android).
func exerciseCountLabel(_ count: Int) -> String {
    count == 1 ? "1\u{00A0}exercise" : "\(count)\u{00A0}exercises"
}

/// "13 min | 69 kcal | 5 exercises", the same on every workout card.
func workoutMeta(minutes: Int, kcal: Int, exerciseCount: Int) -> String {
    "\(minutes) min | \(kcal) kcal | \(exerciseCountLabel(exerciseCount))"
}

func programStats(_ program: WorkoutProgram) -> String {
    workoutMeta(minutes: program.minutes, kcal: program.kcal, exerciseCount: program.exercises.count)
}

/// "off" for no rest, else "15s".
func secondsLabel(_ seconds: Int) -> String {
    seconds == 0 ? "off" : "\(seconds)s"
}
