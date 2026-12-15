import SwiftUI

/// Back button and title at the top of the Workout pages.
struct WorkoutTopBar: View {
    let title: String
    let onBack: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            Button(action: onBack) {
                AppIcon(name: "ic_back_chevron", size: 16, color: AppColor.titleDark)
                    .frame(width: 32, height: 32)
                    .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(AppColor.backButtonBg))
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Back")

            Text(title)
                .appFont(18, .bold)
                .foregroundStyle(AppColor.titleDark)
                .lineLimit(1)
                .accessibilityAddTraits(.isHeader)
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 10)
    }
}

/// One exercise line: thumbnail, name, "00 : 40   9kcal", trailing control and a fading divider.
struct ExerciseRow<Trailing: View>: View {
    let exercise: Exercise
    var showKcal = true
    var onTap: (() -> Void)?
    @ViewBuilder var trailing: Trailing

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 14) {
                Image(exercise.image)
                    .resizable()
                    .scaledToFill()
                    .frame(width: 52, height: 52)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    Text(exercise.name)
                        .appFont(16, .bold)
                        .foregroundStyle(AppColor.titleDark)
                        .lineLimit(1)
                    HStack(spacing: 30) {
                        Text(exercise.durationLabel)
                        if showKcal {
                            Text("\(exercise.kcal)kcal")
                        }
                    }
                    .appFont(10)
                    .foregroundStyle(AppColor.textSecondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                trailing
            }
            .padding(.vertical, 10)
            LinearGradient(colors: [AppColor.divider, AppColor.divider.opacity(0)], startPoint: .leading, endPoint: .trailing)
                .frame(height: 1)
        }
        .padding(.horizontal, 20)
        .contentShape(Rectangle())
        .onTapGesture { onTap?() }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(onTap == nil ? [] : .isButton)
    }
}

/// White rounded box with a chevron, the "open" sign at the end of a row.
struct ChevronBox: View {
    var body: some View {
        AppIcon(name: "ic_arrow_forward", size: 16, color: AppColor.titleDark)
            .frame(width: 30, height: 30)
            .background(
                RoundedRectangle(cornerRadius: 8, style: .continuous)
                    .fill(Color.white)
                    .shadow(color: .black.opacity(0.08), radius: 3, y: 1)
            )
    }
}

struct WorkoutCheckbox: View {
    let checked: Bool
    let onToggle: () -> Void

    var body: some View {
        Button(action: onToggle) {
            ZStack {
                if checked {
                    RoundedRectangle(cornerRadius: 4, style: .continuous)
                        .fill(AppColor.workoutAccent)
                    AppIcon(name: "ic_check", size: 12, color: .white)
                } else {
                    RoundedRectangle(cornerRadius: 4, style: .continuous)
                        .stroke(AppColor.titleDark, lineWidth: 1.5)
                }
            }
            .frame(width: 16, height: 16)
            .frame(width: 36, height: 36)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(checked ? "Selected" : "Not selected")
    }
}

/// Full-width bottom action button ("Save", "+ Add exercise", "+ Create Now").
struct WorkoutPrimaryButton: View {
    let title: String
    var icon: String?
    var enabled = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let icon {
                    AppIcon(name: icon, size: 22, color: .white)
                }
                Text(title)
                    .appFont(17, .bold)
                    .foregroundStyle(.white)
            }
            .frame(maxWidth: .infinity)
            .frame(height: 56)
            .background(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(enabled ? AppColor.workoutAccent : AppColor.workoutAccent.opacity(0.4))
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}

/// Program picture on its own colour, in a rounded square.
struct ProgramThumbnail: View {
    let program: WorkoutProgram
    var size: CGFloat = 76

    var body: some View {
        ZStack(alignment: .bottom) {
            program.background
            Image(program.image)
                .resizable()
                .scaledToFit()
                .padding(.top, 4)
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        .accessibilityHidden(true)
    }
}

/// Small white dots, as on the workout cards. `fadeFrom` makes them appear from that share
/// of the width, growing more opaque to the right.
struct DotPattern: View {
    var spacing: CGFloat = 9
    var radius: CGFloat = 1.15
    var opacity: Double = 0.28
    var fadeFrom: CGFloat?
    /// Share of the height covered by dots.
    var heightFraction: CGFloat = 1
    var bottomInset: CGFloat = 0

    var body: some View {
        Canvas { context, size in
            let limit = size.height * heightFraction - bottomInset
            var y = spacing / 2
            while y < limit {
                var x = fadeFrom.map { size.width * $0 } ?? spacing / 2
                while x < size.width {
                    var alpha = opacity
                    if let fadeFrom {
                        alpha = min(max(Double(x / size.width - fadeFrom), 0), 0.5)
                    }
                    let dot = CGRect(x: x - radius, y: y - radius, width: radius * 2, height: radius * 2)
                    context.fill(Path(ellipseIn: dot), with: .color(.white.opacity(alpha)))
                    x += spacing
                }
                y += spacing
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// Purple / pink "Before Workout Warmup" card with dots and the athlete on the right.
struct WarmupCard: View {
    let program: WorkoutProgram
    let compact: Bool
    let onStart: () -> Void

    var body: some View {
        ZStack(alignment: .leading) {
            LinearGradient(
                colors: [program.background, program.background.opacity(0.82)],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            DotPattern(spacing: 8, radius: 1.2, fadeFrom: 0.45, heightFraction: 0.8)
            HStack {
                Spacer(minLength: 0)
                AssetImage(name: program.image, maxPixelSize: 700, contentMode: .fill)
                    .frame(width: compact ? 80 : 130)
                    .frame(maxHeight: .infinity, alignment: .top)
                    .clipped()
                    .offset(x: 6)
            }
            VStack(alignment: .leading, spacing: 0) {
                Text(program.title)
                    .appFont(compact ? 13 : 19, .bold)
                    .foregroundStyle(.white)
                    .lineLimit(2)
                Text(programStats(program))
                    .appFont(compact ? 10 : 14)
                    .foregroundStyle(.white.opacity(0.9))
                    .lineLimit(1)
                Button(action: onStart) {
                    Text("Start")
                        .appFont(compact ? 12 : 17, .bold)
                        .foregroundStyle(.white)
                        .padding(.horizontal, compact ? 18 : 30)
                        .padding(.vertical, compact ? 3 : 5)
                        .background(
                            RoundedRectangle(cornerRadius: compact ? 8 : 12, style: .continuous)
                                .fill(program.accent.opacity(0.85))
                        )
                }
                .buttonStyle(.plain)
                .padding(.top, compact ? 12 : 16)
            }
            .padding(.leading, compact ? 12 : 18)
            .padding(.trailing, compact ? 80 : 120)
        }
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .contentShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .onTapGesture(perform: onStart)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
    }
}

/// A saved custom workout: name, length, calories and exercise count.
struct CustomWorkoutRow: View {
    let workout: CustomWorkout
    let onTap: () -> Void

    var body: some View {
        let exercises = workout.exercises
        Button(action: onTap) {
            HStack(spacing: 14) {
                AppIcon(name: "ic_dumbbell", size: 28, color: AppColor.workoutAccent)
                    .frame(width: 56, height: 56)
                    .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color.white))
                VStack(alignment: .leading, spacing: 0) {
                    Text(workout.name)
                        .appFont(16, .bold)
                        .foregroundStyle(AppColor.titleDark)
                        .lineLimit(1)
                    Text(workoutMeta(minutes: workoutMinutes(exercises), kcal: workoutKcal(exercises), exerciseCount: exercises.count))
                        .appFont(11)
                        .foregroundStyle(AppColor.titleDark)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                ChevronBox()
            }
            .padding(12)
            .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(AppColor.workoutAccentTint))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// "View All" style text button.
struct SmallTextAction: View {
    let title: String
    var size: CGFloat = 13
    var color: Color = AppColor.workoutAccent
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .appFont(size, .bold)
                .foregroundStyle(color)
                .padding(.horizontal, 8)
                .padding(.vertical, 4)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// Alert that asks for a training's name (at most 40 characters).
struct TrainingNameAlert: ViewModifier {
    @Binding var isPresented: Bool
    let initial: String
    let onConfirm: (String) -> Void

    @State private var text = ""

    func body(content: Content) -> some View {
        content
            .alert("Please Enter a name", isPresented: $isPresented) {
                TextField("Name", text: $text)
                Button("Cancel", role: .cancel) {}
                Button("Save") {
                    let name = text.trimmingCharacters(in: .whitespacesAndNewlines)
                    if !name.isEmpty { onConfirm(name) }
                }
            }
            .onChange(of: isPresented) { _, shown in
                if shown { text = initial }
            }
            .onChange(of: text) { _, new in
                if new.count > 40 { text = String(new.prefix(40)) }
            }
    }
}

extension View {
    func trainingNameAlert(isPresented: Binding<Bool>, initial: String, onConfirm: @escaping (String) -> Void) -> some View {
        modifier(TrainingNameAlert(isPresented: isPresented, initial: initial, onConfirm: onConfirm))
    }
}
