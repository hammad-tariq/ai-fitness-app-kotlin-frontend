import SwiftUI

/// Runs the 10 assessment screens in order (goal, gender, weight, age, experience,
/// limitations, diet, days, sleep, "we create your plan") and returns the answers.
/// Going back keeps the answer already given on that screen.
struct AssessmentFlowView: View {
    let onFinish: (AssessmentProfile) -> Void
    let onExit: () -> Void

    @State private var step = 1
    @State private var goal: FitnessGoal = .aiCoach
    @State private var gender: Gender = .female
    @State private var weightKg: Int?
    @State private var age = 18
    @State private var experienced = false
    @State private var limitations: [String] = []
    @State private var diet: DietPreference = .carbo
    @State private var days = 5
    @State private var sleep: SleepQuality = .great

    var body: some View {
        Group {
            switch step {
            case 1:
                GoalStepView(selection: $goal, onBack: back, onContinue: next)
            case 2:
                GenderStepView(selection: $gender, onBack: back, onContinue: next)
            case 3:
                // Starts at a typical adult weight for the chosen gender.
                WeightStepView(
                    initialKg: weightKg ?? (gender == .male ? 75 : 62),
                    onBack: back,
                    onContinue: { weightKg = $0; next() }
                )
            case 4:
                AgeStepView(age: $age, onBack: back, onContinue: next)
            case 5:
                ExperienceStepView(onBack: back, onAnswer: { experienced = $0; next() })
            case 6:
                LimitationsStepView(selected: $limitations, onBack: back, onContinue: next)
            case 7:
                DietStepView(selection: $diet, onBack: back, onContinue: next)
            case 8:
                DaysStepView(days: $days, onBack: back, onContinue: next)
            case 9:
                SleepStepView(selection: $sleep, onBack: back, onContinue: next)
            default:
                TrainingPlanStepView(onBack: back, onStart: finish)
            }
        }
        .transition(.opacity)
        .animation(.easeInOut(duration: 0.2), value: step)
    }

    private func next() {
        step += 1
    }

    private func back() {
        if step == 1 { onExit() } else { step -= 1 }
    }

    private func finish() {
        onFinish(
            AssessmentProfile(
                goal: goal,
                gender: gender,
                age: age,
                weightKg: weightKg ?? (gender == .male ? 75 : 62),
                experienced: experienced,
                limitations: limitations,
                diet: diet,
                daysPerWeek: days,
                sleep: sleep
            )
        )
    }
}

/// Light background, header and bottom padding shared by every assessment step.
struct AssessmentScaffold<Content: View>: View {
    let step: Int
    var titleAtStart: Bool = false
    var background: LinearGradient = LinearGradient(
        colors: [AppColor.assessmentBg, AppColor.assessmentBg], startPoint: .top, endPoint: .bottom
    )
    let onBack: () -> Void
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(spacing: 0) {
            AssessmentHeader(step: step, titleAtStart: titleAtStart, onBack: onBack)
                .padding(.top, 8)
            content()
        }
        .padding(.horizontal, 24)
        .padding(.bottom, 20)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .background(background.ignoresSafeArea())
    }
}

/// Large centred question title.
struct AssessmentTitle: View {
    let text: String
    var size: CGFloat = 28

    init(_ text: String, size: CGFloat = 28) {
        self.text = text
        self.size = size
    }

    var body: some View {
        Text(text)
            .appFont(size, .bold)
            .foregroundStyle(AppColor.titleDark)
            .multilineTextAlignment(.center)
            .lineSpacing(4)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityAddTraits(.isHeader)
    }
}
