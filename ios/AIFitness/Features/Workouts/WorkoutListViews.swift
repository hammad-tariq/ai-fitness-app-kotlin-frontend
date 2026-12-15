import SwiftUI

// MARK: - Focus area

struct FocusAreaView: View {
    @Environment(Router.self) private var router
    @State private var area: FocusArea?

    init(initialArea: FocusArea?) {
        _area = State(initialValue: initialArea)
    }

    var body: some View {
        WorkoutTopBar(title: "Focus area") { router.pop() }
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 10) {
                FilterChip(label: "All", selected: area == nil) { area = nil }
                ForEach(FocusArea.allCases, id: \.self) { chip in
                    FilterChip(label: chip.label, selected: area == chip) { area = chip }
                }
            }
            .padding(.horizontal, 20)
        }
        .padding(.bottom, 10)
        ScrollView {
            LazyVStack(spacing: 0) {
                ForEach(WorkoutCatalog.exercises(for: area)) { exercise in
                    ExerciseRow(exercise: exercise, onTap: { router.push(.instruction(exercise.id)) }) {
                        ChevronBox()
                    }
                }
            }
            .padding(.bottom, 20)
        }
    }
}

private struct FilterChip: View {
    let label: String
    let selected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(label)
                .appFont(14, selected ? .bold : .regular)
                .foregroundStyle(selected ? AppColor.workoutAccent : AppColor.textSecondary)
                .padding(.horizontal, 12)
                .padding(.vertical, 3)
                .background(Capsule().fill(selected ? AppColor.workoutAccentTint : AppColor.chipBg))
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

// MARK: - Pick for you

struct PickForYouView: View {
    @Environment(Router.self) private var router

    var body: some View {
        WorkoutTopBar(title: "Pick for you") { router.pop() }
        ScrollView {
            VStack(spacing: 18) {
                ForEach(WorkoutCatalog.programs) { program in
                    Button {
                        router.push(.program(program.id))
                    } label: {
                        HStack(spacing: 20) {
                            ProgramThumbnail(program: program)
                            VStack(alignment: .leading, spacing: 0) {
                                Text(program.title)
                                    .appFont(16, .bold)
                                    .lineLimit(1)
                                Text(programStats(program))
                                    .appFont(11)
                            }
                            .foregroundStyle(AppColor.titleDark)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            AppIcon(name: "ic_arrow_forward", size: 22, color: AppColor.titleDark)
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 6)
        }
    }
}

// MARK: - Stretching & warm up

struct WarmupsView: View {
    @Environment(Router.self) private var router

    var body: some View {
        WorkoutTopBar(title: "Stretching and warm up") { router.pop() }
        ScrollView {
            VStack(spacing: 20) {
                ForEach(WorkoutCatalog.warmups) { warmup in
                    WarmupCard(program: warmup, compact: false) { router.push(.program(warmup.id)) }
                        .frame(height: 194)
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 6)
        }
    }
}

// MARK: - Create your own

struct CreateYourOwnView: View {
    @Environment(Router.self) private var router
    @Environment(WorkoutFlow.self) private var flow

    var body: some View {
        WorkoutTopBar(title: "Create your own") { router.pop() }
        if flow.customWorkouts.isEmpty {
            VStack(spacing: 0) {
                Spacer()
                ZStack {
                    Circle().fill(Color(hex: 0xE6E3FD))
                    Image("create_own")
                        .resizable()
                        .scaledToFill()
                }
                .frame(width: 140, height: 140)
                .clipShape(Circle())
                .accessibilityHidden(true)
                Text("You can customize your own training plans as you need")
                    .appFont(17)
                    .foregroundStyle(AppColor.titleDark)
                    .multilineTextAlignment(.center)
                    .padding(.top, 10)
                WorkoutPrimaryButton(title: "Create Now", icon: "ic_plus", action: create)
                    .padding(.top, 18)
                Spacer()
                Spacer()
            }
            .padding(.horizontal, 40)
        } else {
            ScrollView {
                VStack(spacing: 12) {
                    ForEach(flow.customWorkouts) { workout in
                        CustomWorkoutRow(workout: workout) { router.push(.customProgram(workout.id)) }
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 6)
            }
            WorkoutPrimaryButton(title: "Create Now", icon: "ic_plus", action: create)
                .padding(24)
        }
    }

    private func create() {
        flow.draft = WorkoutDraft()
        router.push(.selectExercises)
    }
}

struct SelectExercisesView: View {
    @Environment(Router.self) private var router
    @Environment(WorkoutFlow.self) private var flow
    @State private var query = ""

    var body: some View {
        let selected = Set(flow.draft.checkedIds)
        let trimmed = query.trimmingCharacters(in: .whitespaces)
        let results = WorkoutCatalog.exercises.filter {
            trimmed.isEmpty || $0.name.localizedCaseInsensitiveContains(trimmed)
        }

        WorkoutTopBar(title: "Create your own") { router.pop() }
        HStack {
            TextField("", text: $query, prompt: Text("Search exercise").foregroundStyle(AppColor.textSecondary))
                .appFont(14)
                .foregroundStyle(AppColor.titleDark)
                .tint(AppColor.workoutAccent)
                .autocorrectionDisabled()
                .submitLabel(.search)
            AppIcon(name: "ic_search", size: 20, color: AppColor.titleDark)
        }
        .padding(.horizontal, 18)
        .frame(height: 44)
        .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(AppColor.chipBg))
        .padding(.horizontal, 20)
        .padding(.vertical, 8)

        Text("Exercises")
            .appFont(13)
            .foregroundStyle(AppColor.titleDark)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.leading, 20)
            .padding(.top, 8)
        ScrollView {
            LazyVStack(spacing: 0) {
                ForEach(results) { exercise in
                    ExerciseRow(exercise: exercise, onTap: { flow.toggleInSelection(exercise.id) }) {
                        WorkoutCheckbox(checked: selected.contains(exercise.id)) {
                            flow.toggleInSelection(exercise.id)
                        }
                    }
                }
            }
        }
        .scrollDismissesKeyboard(.immediately)
        WorkoutPrimaryButton(title: "Add exercise", icon: "ic_plus", enabled: !selected.isEmpty) {
            // Came from "Add" on the New Training page: just go back to it.
            let previous = router.path.dropLast().last
            if previous == .newTraining {
                router.pop()
            } else {
                router.replaceTop(with: .newTraining)
            }
        }
        .padding(24)
    }
}

struct NewTrainingView: View {
    @Environment(Router.self) private var router
    @Environment(WorkoutFlow.self) private var flow
    @State private var renaming = false
    @State private var namingToSave = false

    var body: some View {
        let draft = flow.draft
        let exercises = draft.exerciseIds.compactMap(WorkoutCatalog.exercise)
        let canSave = exercises.contains { !draft.unchecked.contains($0.id) }

        WorkoutTopBar(title: "Create your own") { router.pop() }
        Button {
            renaming = true
        } label: {
            HStack {
                Text(draft.name)
                    .appFont(17)
                    .foregroundStyle(AppColor.titleDark)
                    .lineLimit(1)
                Spacer()
                AppIcon(name: "edit_button", size: 18, color: AppColor.workoutAccent)
            }
            .padding(.leading, 24)
            .padding(.trailing, 18)
            .frame(height: 48)
            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(AppColor.workoutAccentTint))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Training name, \(draft.name). Edit")
        .padding(.horizontal, 20)
        .padding(.vertical, 8)

        HStack {
            Text("Exercises")
                .appFont(13)
                .foregroundStyle(AppColor.titleDark)
            Spacer()
            SmallTextAction(title: "Add") { router.push(.selectExercises) }
        }
        .padding(.leading, 20)
        .padding(.trailing, 12)
        .padding(.top, 4)

        ScrollView {
            LazyVStack(spacing: 0) {
                ForEach(exercises) { exercise in
                    ExerciseRow(exercise: exercise, onTap: { flow.toggleChecked(exercise.id) }) {
                        WorkoutCheckbox(checked: !draft.unchecked.contains(exercise.id)) {
                            flow.toggleChecked(exercise.id)
                        }
                    }
                }
            }
        }
        WorkoutPrimaryButton(title: "Save", enabled: canSave) {
            if draft.named {
                save(named: draft.name)
            } else {
                namingToSave = true
            }
        }
        .padding(24)
        .trainingNameAlert(isPresented: $renaming, initial: draft.name) { name in
            flow.draft.name = name
            flow.draft.named = true
        }
        .trainingNameAlert(isPresented: $namingToSave, initial: draft.name) { name in
            flow.draft.name = name
            flow.draft.named = true
            save(named: name)
        }
    }

    private func save(named name: String) {
        let workout = flow.saveDraft(named: name)
        // Editing: back to that training. New: back to the "Create your own" list.
        if !router.popTo(.customProgram(workout.id)) && !router.popTo(.createYourOwn) {
            router.path = [.createYourOwn]
        }
    }
}
