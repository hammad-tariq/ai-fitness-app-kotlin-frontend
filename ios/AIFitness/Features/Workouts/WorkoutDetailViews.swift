import SwiftUI

/// Header colour of plan sessions, the same lavender as the Home plan card.
private let planSessionHeader = Color(hex: 0xB7A4FF)
/// Header colour of user-made trainings (light ActionBlue).
private let customWorkoutHeader = Color(hex: 0x8DBAFB)

// MARK: - Routes

struct ProgramRouteView: View {
    let programId: String
    @Environment(Router.self) private var router
    @Environment(WorkoutFlow.self) private var flow

    var body: some View {
        if let program = WorkoutCatalog.program(programId) {
            ProgramDetailView(
                title: program.title,
                headerColor: program.background,
                exercises: program.exercises,
                sets: program.sets
            ) {
                flow.startWorkout(title: program.title, exercises: program.exercises, sets: program.sets)
                router.push(.player)
            }
        } else {
            Color.clear // Gone (deleted or finished): the page is on its way out.
        }
    }
}

struct CustomProgramRouteView: View {
    let workoutId: String
    @Environment(Router.self) private var router
    @Environment(WorkoutFlow.self) private var flow

    var body: some View {
        if let workout = flow.customWorkout(workoutId) {
            let exercises = workout.exercises
            ProgramDetailView(
                title: workout.name,
                headerColor: customWorkoutHeader,
                exercises: exercises,
                onRename: { name in
                    var renamed = workout
                    renamed.name = name
                    flow.saveCustom(renamed)
                },
                onEdit: {
                    flow.edit(workout)
                    router.push(.newTraining)
                },
                onDelete: {
                    flow.deleteCustom(workout.id)
                    router.pop()
                }
            ) {
                flow.startWorkout(title: workout.name, exercises: exercises)
                router.push(.player)
            }
        } else {
            Color.clear // Gone (deleted or finished): the page is on its way out.
        }
    }
}

struct PlanSessionRouteView: View {
    let index: Int
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router
    @Environment(WorkoutFlow.self) private var flow

    var body: some View {
        if let session = model.plan?.sessions.first(where: { $0.index == index }) {
            ProgramDetailView(
                title: session.title,
                headerColor: planSessionHeader,
                exercises: session.exercises,
                sets: session.sets
            ) {
                flow.startWorkout(title: session.title, exercises: session.exercises, sets: session.sets, planSessionIndex: session.index)
                router.push(.player)
            }
        } else {
            Color.clear // Gone (deleted or finished): the page is on its way out.
        }
    }
}

struct InstructionRouteView: View {
    let exerciseId: String
    @Environment(Router.self) private var router

    var body: some View {
        if let exercise = WorkoutCatalog.exercise(exerciseId) {
            InstructionView(exercise: exercise) { router.pop() }
        } else {
            Color.clear // Gone (deleted or finished): the page is on its way out.
        }
    }
}

// MARK: - Training / program detail

struct ProgramDetailView: View {
    let title: String
    let headerColor: Color
    let exercises: [Exercise]
    var sets: Int = WorkoutDefaults.sets
    var onRename: ((String) -> Void)?
    var onEdit: (() -> Void)?
    var onDelete: (() -> Void)?
    let onStart: () -> Void

    @Environment(Router.self) private var router
    @State private var renaming = false
    @State private var confirmDelete = false

    var body: some View {
        VStack(spacing: 0) {
            header
            ScrollView {
                VStack(spacing: 0) {
                    Button {
                        router.push(.workoutSettings)
                    } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 0) {
                                Text("Workout setting")
                                    .appFont(17, .bold)
                                    .foregroundStyle(AppColor.titleDark)
                                Text("Music, Coach & Timer etc.")
                                    .appFont(10)
                                    .foregroundStyle(AppColor.textSecondary)
                            }
                            Spacer()
                            AppIcon(name: "ic_arrow_forward", size: 20, color: AppColor.titleDark)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 12)
                        .background(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(Color.white)
                                .shadow(color: .black.opacity(0.13), radius: 4, y: 2)
                        )
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .padding(.horizontal, 20)
                    .padding(.top, 30)

                    HStack {
                        Text("Exercise")
                            .appFont(16, .bold)
                            .foregroundStyle(AppColor.titleDark)
                        Spacer()
                        if let onEdit {
                            SmallTextAction(title: "Edit", size: 12, action: onEdit)
                        }
                    }
                    .padding(.leading, 20)
                    .padding(.trailing, 12)
                    .padding(.top, 18)

                    ForEach(exercises) { exercise in
                        ExerciseRow(exercise: exercise, showKcal: false, onTap: { router.push(.instruction(exercise.id)) }) {
                            ChevronBox()
                        }
                    }
                }
            }
            WorkoutPrimaryButton(title: "Start Exercise", enabled: !exercises.isEmpty, action: onStart)
                .padding(.horizontal, 24)
                .padding(.vertical, 20)
        }
        // Start fetching the demo videos now, so they are (partly) ready when Start is tapped.
        .preloadExerciseMedia(exercises)
        .trainingNameAlert(isPresented: $renaming, initial: title) { onRename?($0) }
        .confirmationDialog("Delete \(title)?", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("Delete", role: .destructive) { onDelete?() }
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Button {
                    router.pop()
                } label: {
                    AppIcon(name: "ic_back_chevron", size: 16, color: AppColor.titleDark)
                        .frame(width: 30, height: 30)
                        .background(RoundedRectangle(cornerRadius: 8, style: .continuous).fill(Color.white))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Back")
                Spacer()
                if onRename != nil || onEdit != nil || onDelete != nil {
                    Menu {
                        if onRename != nil {
                            Button { renaming = true } label: { Label("Rename", image: "edit_button") }
                        }
                        if let onEdit {
                            Button(action: onEdit) { Label("Edit", image: "ic_edit_square") }
                        }
                        if onDelete != nil {
                            Button(role: .destructive) { confirmDelete = true } label: { Label("Delete", image: "ic_trash") }
                        }
                    } label: {
                        AppIcon(name: "ic_more_vert", size: 24, color: .white)
                            .frame(width: 36, height: 36)
                            .contentShape(Rectangle())
                    }
                    .accessibilityLabel("More options")
                }
            }
            Text(exerciseCountTitle(exercises.count))
                .appFont(12)
                .padding(.top, 18)
            Text(title)
                .appFont(26, .bold)
                .lineLimit(1)
                .accessibilityAddTraits(.isHeader)
            HStack(spacing: 26) {
                HeaderStat(icon: "ic_clock", text: "\(workoutMinutes(exercises, sets: sets))min")
                HeaderStat(icon: "ic_drop", text: "\(workoutKcal(exercises, sets: sets))kcal")
            }
            .padding(.top, 4)
        }
        .foregroundStyle(.white)
        .padding(.leading, 20)
        .padding(.trailing, 12)
        .padding(.top, 10)
        .padding(.bottom, 22)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            LinearGradient(colors: [headerColor, headerColor.opacity(0.75)], startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea(edges: .top)
        )
    }
}

private struct HeaderStat: View {
    let icon: String
    let text: String

    var body: some View {
        HStack(spacing: 5) {
            AppIcon(name: icon, size: 12, color: .white)
            Text(text).appFont(12)
        }
    }
}

// MARK: - Instruction

struct InstructionView: View {
    let exercise: Exercise
    let onClose: () -> Void

    // Without a playable video the top area already shows the muscle map.
    @State private var mediaShowsMuscleMap = false
    @State private var otherAudio = WorkoutAudioSession.otherAudioPlaying

    var body: some View {
        let guide = ExerciseGuides.guide(for: exercise)
        WorkoutTopBar(title: "Instruction", onBack: onClose)
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                ExerciseMediaView(
                    exercise: exercise,
                    playing: true,
                    volume: otherAudio ? 0 : 1,
                    onShowingMuscleMap: { mediaShowsMuscleMap = $0 }
                )
                .frame(height: 230)

                VStack(alignment: .leading, spacing: 0) {
                    Text(exercise.name.uppercased())
                        .appFont(17, .bold)
                        .foregroundStyle(AppColor.titleDark)
                        .padding(.top, 20)
                        .padding(.bottom, 8)
                    if !mediaShowsMuscleMap {
                        // The exercise's own muscle picture; the drawn diagram for ones without one.
                        let hasPhoto = WorkoutCatalog.photo(for: exercise) != nil
                        ExerciseMuscleMap(exercise: exercise)
                            .frame(width: hasPhoto ? nil : 170, height: hasPhoto ? 220 : 125)
                            .frame(maxWidth: hasPhoto ? .infinity : nil)
                            .padding(hasPhoto ? 0 : 6)
                            .background(hasPhoto ? Color.clear : Color.white)
                            .frame(maxWidth: .infinity)
                    }
                    GuideHeading(text: "Instructions")
                    ForEach(guide.instructions, id: \.self) { Bullet(text: Text($0)) }
                    GuideHeading(text: "Focus Area")
                    ForEach(guide.muscles, id: \.self) { Bullet(text: Text($0)) }
                    if !guide.mistakes.isEmpty {
                        GuideHeading(text: "Common Mistakes")
                        ForEach(guide.mistakes.indices, id: \.self) { i in
                            Bullet(text: Text(guide.mistakes[i].0).font(AppFont.font(13, .bold)) + Text(": \(guide.mistakes[i].1)"))
                        }
                    }
                    GuideHeading(text: "Breathing Tips")
                    ForEach(guide.breathing, id: \.self) { Bullet(text: Text($0)) }
                }
                .padding(.horizontal, 24)
                .padding(.bottom, 16)
            }
        }
        WorkoutPrimaryButton(title: "Close", action: onClose)
            .frame(width: 168)
            .padding(.vertical, 16)
    }
}

private struct GuideHeading: View {
    let text: String

    var body: some View {
        Text(text.uppercased())
            .appFont(16, .bold)
            .foregroundStyle(AppColor.workoutAccent)
            .padding(.top, 16)
            .padding(.bottom, 4)
            .accessibilityAddTraits(.isHeader)
    }
}

private struct Bullet: View {
    let text: Text

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 8) {
            Text("•")
            text.fixedSize(horizontal: false, vertical: true)
        }
        .appFont(13)
        .foregroundStyle(AppColor.titleDark)
        .padding(.leading, 4)
        .padding(.bottom, 2)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - Workout setting

let restOptions = [0, 10, 15, 20, 30, 45, 60]
let countdownOptions = [3, 5, 10, 15, 20]

struct WorkoutSettingView: View {
    @Environment(Router.self) private var router

    var body: some View {
        WorkoutTopBar(title: "Workout Setting") { router.pop() }
        ScrollView {
            VStack(spacing: 14) {
                SettingCard { MuteRow() }
                SettingCard { BackgroundMusicSection() }
                SettingCard { WorkoutTimingRows() }
            }
            .padding(.horizontal, 24)
            .padding(.vertical, 10)
        }
    }
}

/// Auto Counting, Rest Timer and Countdown (also in the app Settings).
struct WorkoutTimingRows: View {
    @Environment(WorkoutFlow.self) private var flow

    var body: some View {
        let settings = flow.settings
        VStack(spacing: 0) {
            Button {
                var s = settings
                s.autoCounting.toggle()
                flow.updateSettings(s)
            } label: {
                SettingRowLabel(title: "Auto Counting", value: settings.autoCounting ? "on" : "off")
            }
            .buttonStyle(.plain)

            Menu {
                Picker("Rest Timer", selection: Binding(
                    get: { settings.restSeconds },
                    set: { value in
                        var s = flow.settings
                        s.restSeconds = value
                        flow.updateSettings(s)
                    }
                )) {
                    ForEach(restOptions, id: \.self) { Text(secondsLabel($0)).tag($0) }
                }
            } label: {
                SettingRowLabel(title: "Rest Timer", value: secondsLabel(settings.restSeconds))
            }

            Menu {
                Picker("Countdown", selection: Binding(
                    get: { settings.countdownSeconds },
                    set: { value in
                        var s = flow.settings
                        s.countdownSeconds = value
                        flow.updateSettings(s)
                    }
                )) {
                    ForEach(countdownOptions, id: \.self) { Text("\($0)s").tag($0) }
                }
            } label: {
                SettingRowLabel(title: "Countdown", subtitle: "Before Workout starts", value: "\(settings.countdownSeconds)s")
            }
        }
    }
}

struct SettingCard<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            content
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .fill(Color.white)
                .shadow(color: .black.opacity(0.12), radius: 4, y: 2)
        )
    }
}

struct SettingRowLabel: View {
    let title: String
    var subtitle: String?
    let value: String

    var body: some View {
        HStack(spacing: 4) {
            VStack(alignment: .leading, spacing: 0) {
                Text(title)
                    .appFont(16, .bold)
                    .foregroundStyle(AppColor.titleDark)
                if let subtitle {
                    Text(subtitle)
                        .appFont(9)
                        .foregroundStyle(AppColor.textSecondary)
                }
            }
            Spacer()
            Text(value)
                .appFont(13)
                .foregroundStyle(AppColor.textSecondary)
            AppIcon(name: "ic_arrow_forward", size: 18, color: AppColor.titleDark)
        }
        .padding(.vertical, 8)
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
    }
}

struct MuteRow: View {
    @Environment(WorkoutFlow.self) private var flow

    var body: some View {
        Toggle(isOn: Binding(
            get: { flow.settings.muted },
            set: { value in
                var s = flow.settings
                s.muted = value
                flow.updateSettings(s)
            }
        )) {
            Text("Mute")
                .appFont(16, .bold)
                .foregroundStyle(AppColor.titleDark)
        }
        .tint(AppColor.workoutAccent)
    }
}

/// Track card and the volume slider. The volume is used for the beeps, the voice and the demo videos.
struct BackgroundMusicSection: View {
    @Environment(WorkoutFlow.self) private var flow
    @State private var volume: Double?

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Background Music")
                .appFont(16, .bold)
                .foregroundStyle(AppColor.titleDark)
            HStack(spacing: 14) {
                AppIcon(name: "ic_music_note", size: 22, color: .white)
                    .frame(width: 48, height: 48)
                    .background(Circle().fill(Color(hex: 0xD9D9D9)))
                VStack(alignment: .leading, spacing: 6) {
                    Text("Bright Sunrise")
                        .appFont(12, .bold)
                    Text("02:18")
                        .appFont(11)
                }
                .foregroundStyle(AppColor.titleDark)
                Spacer()
                AppIcon(name: "ic_arrow_forward", size: 20, color: AppColor.titleDark)
            }
            HStack(spacing: 8) {
                AppIcon(name: "ic_volume_low", size: 16, color: Color(hex: 0x9A9AA2))
                Slider(
                    value: Binding(
                        get: { volume ?? flow.settings.volume },
                        set: { volume = $0 }
                    ),
                    in: 0...1,
                    onEditingChanged: { editing in
                        if !editing, let volume {
                            var s = flow.settings
                            s.volume = volume
                            flow.updateSettings(s)
                            self.volume = nil
                        }
                    }
                )
                .tint(AppColor.workoutAccent)
                .accessibilityLabel("Volume")
                AppIcon(name: "ic_volume_high", size: 18, color: Color(hex: 0x9A9AA2))
            }
        }
    }
}

/// Shown from the music button on the exercise page.
struct MusicSheet: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            BackgroundMusicSection()
            MuteRow()
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 16)
        .presentationDetents([.height(230)])
        .presentationCornerRadius(20)
        .presentationBackground(Color.white)
    }
}
