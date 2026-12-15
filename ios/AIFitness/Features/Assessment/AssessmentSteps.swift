import SwiftUI

// MARK: - 1. Goal

struct GoalStepView: View {
    @Binding var selection: FitnessGoal
    let onBack: () -> Void
    let onContinue: () -> Void

    var body: some View {
        AssessmentScaffold(step: 1, onBack: onBack) {
            AssessmentTitle("What's your fitness\ngoal/target?")
                .padding(.top, 32)
            VStack(spacing: 14) {
                ForEach(FitnessGoal.allCases, id: \.self) { goal in
                    GoalRow(goal: goal, selected: goal == selection) { selection = goal }
                }
            }
            .padding(.top, 36)
            .animation(.easeInOut(duration: 0.2), value: selection)
            Spacer(minLength: 16)
            PrimaryButton(title: "Continue", trailingArrow: true, action: onContinue)
        }
    }
}

private struct GoalRow: View {
    let goal: FitnessGoal
    let selected: Bool
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 16) {
                AppIcon(name: goal.icon, size: 22, color: selected ? .white : AppColor.textSecondary)
                Text(goal.title)
                    .appFont(15, .semibold)
                    .foregroundStyle(selected ? .white : AppColor.titleDark)
                    .frame(maxWidth: .infinity, alignment: .leading)
                RadioIndicator(isSelected: selected)
            }
            .padding(.horizontal, 18)
            .frame(height: 60)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(selected ? AppColor.brandPrimary : AppColor.cardUnselected)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

// MARK: - 2. Gender

struct GenderStepView: View {
    @Binding var selection: Gender
    let onBack: () -> Void
    let onContinue: () -> Void

    var body: some View {
        AssessmentScaffold(
            step: 2,
            titleAtStart: true,
            background: LinearGradient(colors: [.white, Color(hex: 0xF3F0FF)], startPoint: .top, endPoint: .bottom),
            onBack: onBack
        ) {
            AssessmentTitle("What is your gender?")
                .padding(.top, 36)
            Spacer(minLength: 16)
            VStack(spacing: 16) {
                ForEach(Gender.allCases, id: \.self) { gender in
                    GenderCard(gender: gender, selected: gender == selection) { selection = gender }
                }
            }
            .animation(.easeInOut(duration: 0.2), value: selection)
            Spacer(minLength: 16)
            PrimaryButton(title: "Continue", trailingArrow: true, action: onContinue)
        }
    }
}

private struct GenderCard: View {
    let gender: Gender
    let selected: Bool
    let onTap: () -> Void

    private let height: CGFloat = 140

    var body: some View {
        Button(action: onTap) {
            ZStack(alignment: .topLeading) {
                RoundedRectangle(cornerRadius: 26, style: .continuous)
                    .fill(AppColor.cardUnselected)
                photo
                VStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 6) {
                        AppIcon(name: gender.icon, size: 20, color: AppColor.titleDark)
                        Text(gender.title)
                            .appFont(16, .bold)
                            .foregroundStyle(AppColor.titleDark)
                    }
                    Spacer(minLength: 0)
                    RadioIndicator(
                        isSelected: selected,
                        selectedColor: AppColor.titleDark,
                        unselectedColor: AppColor.titleDark
                    )
                }
                .padding(18)
            }
            .frame(height: height)
            .clipShape(RoundedRectangle(cornerRadius: 26, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 26, style: .continuous)
                    .stroke(selected ? AppColor.brandPrimary : .clear, lineWidth: 1)
            )
            .padding(4)
            .background(
                RoundedRectangle(cornerRadius: 30, style: .continuous)
                    .fill(selected ? AppColor.brandPrimary.opacity(0.14) : .clear)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(gender.title)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    @ViewBuilder
    private var photo: some View {
        switch gender {
        case .male:
            Image(gender.image)
                .resizable()
                .scaledToFit()
                .frame(height: height)
                .padding(.trailing, 20)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing)
        case .female:
            // Taller than the card and cropped by it, so only the upper body shows.
            Image(gender.image)
                .resizable()
                .scaledToFit()
                .frame(height: height * 2.15)
                .offset(x: -16, y: -26)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topTrailing)
        }
    }
}

// MARK: - 3. Weight

struct WeightStepView: View {
    let initialKg: Int
    let onBack: () -> Void
    let onContinue: (Int) -> Void

    private static let kgRange = 30...250
    private static let lbsRange = 66...550
    private static let lbsPerKg = 2.2046226218

    @State private var isKg = true
    @State private var value: Int

    init(initialKg: Int, onBack: @escaping () -> Void, onContinue: @escaping (Int) -> Void) {
        self.initialKg = initialKg
        self.onBack = onBack
        self.onContinue = onContinue
        _value = State(initialValue: min(max(initialKg, Self.kgRange.lowerBound), Self.kgRange.upperBound))
    }

    private var weightKg: Int {
        let kg = isKg ? value : Int((Double(value) / Self.lbsPerKg).rounded())
        return min(max(kg, Self.kgRange.lowerBound), Self.kgRange.upperBound)
    }

    var body: some View {
        AssessmentScaffold(step: 3, onBack: onBack) {
            AssessmentTitle("What is your weight?")
                .padding(.top, 32)
            UnitToggle(isKg: Binding(get: { isKg }, set: { setUnit(kg: $0) }))
                .padding(.top, 32)
            HStack(alignment: .firstTextBaseline, spacing: 0) {
                Text("\(value)")
                    .font(.custom(AppFont.name(for: .heavy), fixedSize: 72))
                    .foregroundStyle(AppColor.titleDark)
                    .contentTransition(.numericText())
                Text(isKg ? "kg" : "lbs")
                    .font(.custom(AppFont.name(for: .medium), fixedSize: 28))
                    .foregroundStyle(AppColor.textSecondary)
            }
            .padding(.top, 44)
            .accessibilityElement(children: .combine)
            WeightRuler(value: $value, range: isKg ? Self.kgRange : Self.lbsRange)
                .id(isKg)
                .padding(.horizontal, -24)
                .padding(.top, 32)
            Spacer(minLength: 16)
            PrimaryButton(title: "Continue", trailingArrow: true) { onContinue(weightKg) }
        }
    }

    private func setUnit(kg: Bool) {
        guard kg != isKg else { return }
        if kg {
            value = min(max(Int((Double(value) / Self.lbsPerKg).rounded()), Self.kgRange.lowerBound), Self.kgRange.upperBound)
        } else {
            value = min(max(Int((Double(value) * Self.lbsPerKg).rounded()), Self.lbsRange.lowerBound), Self.lbsRange.upperBound)
        }
        isKg = kg
    }
}

private struct UnitToggle: View {
    @Binding var isKg: Bool

    var body: some View {
        HStack(spacing: 0) {
            option(label: "kg", kg: true)
            option(label: "lbs", kg: false)
        }
        .padding(4)
        .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(AppColor.cardUnselected))
    }

    private func option(label: String, kg: Bool) -> some View {
        let selected = kg == isKg
        return Button { isKg = kg } label: {
            Text(label)
                .appFont(15, .bold)
                .foregroundStyle(selected ? .white : AppColor.textSecondary)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 14)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(selected ? AppColor.brandPrimary : .clear)
                )
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

// MARK: - 4. Age

struct AgeStepView: View {
    @Binding var age: Int
    let onBack: () -> Void
    let onContinue: () -> Void

    var body: some View {
        AssessmentScaffold(
            step: 4,
            background: LinearGradient(colors: [AppColor.assessmentBg, Color(hex: 0xEEEAFF)], startPoint: .top, endPoint: .bottom),
            onBack: onBack
        ) {
            AssessmentTitle("What is your age?", size: 24)
                .padding(.top, 32)
            AgePicker(age: $age, range: 13...100)
                .frame(maxHeight: .infinity)
                .padding(.vertical, 32)
            PrimaryButton(title: "Continue", action: onContinue)
        }
    }
}

// MARK: - 5. Experience

struct ExperienceStepView: View {
    let onBack: () -> Void
    let onAnswer: (Bool) -> Void

    var body: some View {
        AssessmentScaffold(step: 5, onBack: onBack) {
            AssessmentTitle("Do you have previous\nfitness experience?")
                .padding(.top, 32)
            Spacer(minLength: 12)
            Image("fitness_exp")
                .resizable()
                .scaledToFit()
                .frame(maxWidth: .infinity, maxHeight: 340)
                .accessibilityHidden(true)
            Spacer(minLength: 12)
            HStack(spacing: 12) {
                PrimaryButton(
                    title: "No",
                    background: Color(hex: 0xD4D4D8),
                    foreground: AppColor.titleDark,
                    cornerRadius: 14
                ) { onAnswer(false) }
                PrimaryButton(title: "Yes", cornerRadius: 14) { onAnswer(true) }
            }
        }
    }
}

// MARK: - 6. Limitations

struct LimitationsStepView: View {
    @Binding var selected: [String]
    let onBack: () -> Void
    let onContinue: () -> Void

    private static let suggestions = ["Arthritis", "Back Pain", "Asthma", "Obesity"]
    private static let maxCount = 10

    @State private var input = ""
    @FocusState private var inputFocused: Bool

    private var extras: [String] {
        selected.filter { custom in
            !Self.suggestions.contains { $0.caseInsensitiveCompare(custom) == .orderedSame }
        }
    }

    var body: some View {
        AssessmentScaffold(step: 6, onBack: onBack) {
            AssessmentTitle("Do you have any physical\nlimitations?", size: 26)
                .padding(.top, 28)
            Image("phy_limitiation")
                .resizable()
                .scaledToFit()
                .frame(maxWidth: .infinity, maxHeight: 260)
                .padding(.top, 12)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 12) {
                FlowLayout(spacing: 8, lineSpacing: 8) {
                    ForEach(Self.suggestions, id: \.self) { chip in
                        LimitationChip(text: chip, selected: isSelected(chip)) { toggle(chip) }
                    }
                    ForEach(extras, id: \.self) { chip in
                        LimitationChip(text: chip, selected: true) { remove(chip) }
                    }
                }
                TextField("", text: $input, prompt: Text("Type a limitation").foregroundStyle(AppColor.textSecondary.opacity(0.6)))
                    .appFont(16)
                    .foregroundStyle(AppColor.titleDark)
                    .tint(AppColor.brandPrimary)
                    .focused($inputFocused)
                    .submitLabel(.done)
                    .onSubmit(addCustom)
                    .onChange(of: input) { _, newValue in
                        if newValue.count > 40 { input = String(newValue.prefix(40)) }
                    }
                HStack(spacing: 2) {
                    Spacer()
                    AppIcon(name: "ic_document", size: 14, color: AppColor.textSecondary)
                    Text("\(selected.count)/\(Self.maxCount)")
                        .appFont(13)
                        .foregroundStyle(AppColor.textSecondary)
                }
            }
            .padding(16)
            .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(Color.white))
            .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(AppColor.brandPrimary, lineWidth: 1.5))
            .padding(.top, 8)
            Spacer(minLength: 16)
            PrimaryButton(title: "Continue", trailingArrow: true) {
                addCustom()
                onContinue()
            }
        }
    }

    private func isSelected(_ chip: String) -> Bool {
        selected.contains { $0.caseInsensitiveCompare(chip) == .orderedSame }
    }

    private func toggle(_ chip: String) {
        if isSelected(chip) {
            selected.removeAll { $0.caseInsensitiveCompare(chip) == .orderedSame }
        } else if selected.count < Self.maxCount {
            selected.append(chip)
        }
    }

    private func remove(_ chip: String) {
        selected.removeAll { $0 == chip }
    }

    private func addCustom() {
        let value = input.trimmingCharacters(in: .whitespacesAndNewlines)
        if !value.isEmpty && selected.count < Self.maxCount && !isSelected(value) {
            selected.append(value)
        }
        input = ""
        inputFocused = false
    }
}

private struct LimitationChip: View {
    let text: String
    let selected: Bool
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            Text(text)
                .appFont(13, .semibold)
                .foregroundStyle(selected ? AppColor.brandPrimary : AppColor.textSecondary)
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(Capsule().fill(selected ? AppColor.badgeBg : Color(hex: 0xF4F4F6)))
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

// MARK: - 7. Diet

struct DietStepView: View {
    @Binding var selection: DietPreference
    let onBack: () -> Void
    let onContinue: () -> Void

    var body: some View {
        AssessmentScaffold(step: 7, onBack: onBack) {
            AssessmentTitle("Do you have a specific diet\npreference?", size: 26)
                .padding(.top, 28)
            Grid(horizontalSpacing: 14, verticalSpacing: 14) {
                GridRow {
                    card(.plantBased)
                    card(.traditional)
                }
                GridRow {
                    card(.specialized)
                    card(.carbo)
                }
            }
            .padding(.top, 28)
            .animation(.easeInOut(duration: 0.2), value: selection)
            Spacer(minLength: 16)
            PrimaryButton(title: "Continue", trailingArrow: true, action: onContinue)
        }
    }

    private func card(_ diet: DietPreference) -> some View {
        DietCard(diet: diet, selected: diet == selection) { selection = diet }
    }
}

private struct DietCard: View {
    let diet: DietPreference
    let selected: Bool
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            ZStack(alignment: .bottomTrailing) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(diet.title)
                        .appFont(16, .bold)
                        .foregroundStyle(selected ? .white : AppColor.titleDark)
                    Text(diet.subtitle)
                        .appFont(13)
                        .foregroundStyle(selected ? Color.white.opacity(0.85) : AppColor.textSecondary)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                AppIcon(
                    name: diet.icon,
                    size: 28,
                    color: selected ? Color.white.opacity(0.7) : AppColor.textSecondary.opacity(0.45)
                )
            }
            .padding(16)
            .frame(maxWidth: .infinity)
            .frame(height: 148)
            .background(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .fill(selected ? AppColor.brandPrimary : AppColor.cardUnselected)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

// MARK: - 8. Days per week

struct DaysStepView: View {
    @Binding var days: Int
    let onBack: () -> Void
    let onContinue: () -> Void

    var body: some View {
        AssessmentScaffold(step: 8, onBack: onBack) {
            AssessmentTitle("How many days/wk will\nyou commit?")
                .padding(.top, 36)
            Text("\(days) Days")
                .font(.custom(AppFont.name(for: .heavy), fixedSize: 56))
                .foregroundStyle(AppColor.titleDark)
                .contentTransition(.numericText())
                .padding(.top, 36)
            HStack(spacing: 0) {
                ForEach(1...7, id: \.self) { value in
                    let selected = value == days
                    Button { days = value } label: {
                        Text("\(value)")
                            .appFont(16, .bold)
                            .foregroundStyle(selected ? .white : AppColor.textSecondary)
                            .frame(width: 44, height: 44)
                            .background(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .fill(selected ? AppColor.brandPrimary : .clear)
                            )
                    }
                    .buttonStyle(.plain)
                    .frame(maxWidth: .infinity)
                    .accessibilityLabel("\(value) days")
                    .accessibilityAddTraits(selected ? .isSelected : [])
                }
            }
            .padding(6)
            .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(AppColor.cardUnselected))
            .padding(.top, 28)
            .animation(.easeInOut(duration: 0.18), value: days)
            Text("I'm committed to exercising \(days)x weekly")
                .appFont(15, .medium)
                .foregroundStyle(AppColor.titleDark)
                .multilineTextAlignment(.center)
                .padding(.top, 20)
            Spacer(minLength: 16)
            PrimaryButton(title: "Continue", trailingArrow: true, action: onContinue)
        }
    }
}

// MARK: - 9. Sleep quality

struct SleepStepView: View {
    @Binding var selection: SleepQuality
    let onBack: () -> Void
    let onContinue: () -> Void

    var body: some View {
        AssessmentScaffold(step: 9, onBack: onBack) {
            AssessmentTitle("What's your sleep\nquality like?")
                .padding(.top, 28)
            VStack(spacing: 12) {
                ForEach(SleepQuality.allCases, id: \.self) { option in
                    SleepRow(option: option, selected: option == selection) { selection = option }
                }
            }
            .padding(.top, 28)
            .animation(.easeInOut(duration: 0.2), value: selection)
            Spacer(minLength: 16)
            PrimaryButton(title: "Continue", trailingArrow: true, action: onContinue)
        }
    }
}

private struct SleepRow: View {
    let option: SleepQuality
    let selected: Bool
    let onTap: () -> Void

    var body: some View {
        let content: Color = selected ? .white : AppColor.titleDark
        let muted: Color = selected ? Color.white.opacity(0.85) : AppColor.textSecondary
        Button(action: onTap) {
            HStack(spacing: 0) {
                AppIcon(name: option.icon, size: 32, color: content)
                Text(option.title)
                    .appFont(16, .semibold)
                    .foregroundStyle(content)
                    .padding(.leading, 12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                AppIcon(name: "ic_clock", size: 14, color: muted)
                Text(option.hours)
                    .appFont(13, .medium)
                    .foregroundStyle(muted)
                    .padding(.leading, 4)
            }
            .padding(.horizontal, 16)
            .frame(height: 64)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(selected ? AppColor.brandPrimary : AppColor.cardUnselected)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

// MARK: - 10. "We create your training plan"

struct TrainingPlanStepView: View {
    let onBack: () -> Void
    let onStart: () -> Void

    @State private var progress: Double = 0
    @State private var isComplete = false

    var body: some View {
        AssessmentScaffold(step: 10, onBack: onBack) {
            AssessmentTitle("We create your training\nplan")
                .padding(.top, 36)
            Spacer(minLength: 16)
            PlanProgressRing(progress: progress)
                .frame(width: 220, height: 220)
            Text("We create a workout according to\ndemographic profile, activity level and\ninterests")
                .appFont(15, .medium)
                .foregroundStyle(AppColor.textSecondary)
                .multilineTextAlignment(.center)
                .lineSpacing(4)
                .padding(.horizontal, 12)
                .padding(.top, 36)
            Spacer(minLength: 16)
            PrimaryButton(title: "Start Training", enabled: isComplete, action: onStart)
        }
        .onAppear {
            progress = 0
            isComplete = false
            withAnimation(.linear(duration: 2.8)) {
                progress = 1
            } completion: {
                isComplete = true
            }
        }
    }
}

/// Ring and percentage that count up together while the plan is "created".
private struct PlanProgressRing: View, Animatable {
    var progress: Double

    var animatableData: Double {
        get { progress }
        set { progress = newValue }
    }

    var body: some View {
        ZStack {
            Circle()
                .stroke(Color(hex: 0xE8E6F2), style: StrokeStyle(lineWidth: 22, lineCap: .round))
            Circle()
                .trim(from: 0, to: progress)
                .stroke(AppColor.brandPrimary, style: StrokeStyle(lineWidth: 22, lineCap: .round))
                .rotationEffect(.degrees(-90))
            Text("\(Int((progress * 100).rounded()))%")
                .font(.custom(AppFont.name(for: .heavy), fixedSize: 48))
                .foregroundStyle(AppColor.titleDark)
        }
        .padding(11)
        .accessibilityElement()
        .accessibilityLabel("Creating your plan")
        .accessibilityValue("\(Int((progress * 100).rounded())) percent")
    }
}
