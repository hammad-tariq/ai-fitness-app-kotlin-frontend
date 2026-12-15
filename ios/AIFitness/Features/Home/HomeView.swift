import SwiftUI

/// The Home tab: this week's plan session, the workout programs and the food scanner.
/// (Step counter, weight, activity, sleep and meal planner cards come with a later version.)
struct HomeView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router

    private struct HomeWorkout: Identifiable {
        let programId: String
        let buttonColor: Color
        /// Share of the card's width the picture takes.
        let imageFraction: CGFloat
        var id: String { programId }
        var program: WorkoutProgram? { WorkoutCatalog.program(programId) }
    }

    private let homeWorkouts: [HomeWorkout] = [
        HomeWorkout(programId: "full_body", buttonColor: Color(hex: 0x5F59A1), imageFraction: 0.52),
        HomeWorkout(programId: "upper_body", buttonColor: Color(hex: 0xBA6767), imageFraction: 0.54),
        HomeWorkout(programId: "lower_body", buttonColor: Color(hex: 0x63B49D), imageFraction: 0.46),
        HomeWorkout(programId: "abs_core", buttonColor: Color(hex: 0x1D79A7), imageFraction: 0.48),
        HomeWorkout(programId: "fat_loss", buttonColor: Color(hex: 0xE39345), imageFraction: 0.58),
        HomeWorkout(programId: "muscle_building", buttonColor: Color(hex: 0x9271CE), imageFraction: 0.50),
        HomeWorkout(programId: "recovery", buttonColor: Color(hex: 0x68B5DB), imageFraction: 0.66),
        HomeWorkout(programId: "yoga", buttonColor: Color(hex: 0x8AB585), imageFraction: 0.50),
    ]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                header
                    .padding(.top, 6)

                HeroWorkoutCard(
                    card: model.planCard,
                    onTakeAssessment: { router.showAssessment = true },
                    onOpenSession: { router.push(.planSession($0)) }
                )
                .frame(height: 168)

                Text("Work Out")
                    .appFont(14, .bold)
                    .foregroundStyle(AppColor.titleDark)
                    .padding(.top, 4)
                    .accessibilityAddTraits(.isHeader)
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(spacing: 8) {
                        ForEach(homeWorkouts) { workout in
                            if let program = workout.program {
                                WorkoutSeriesCard(
                                    program: program,
                                    buttonColor: workout.buttonColor,
                                    imageFraction: workout.imageFraction
                                ) {
                                    router.push(.program(program.id))
                                }
                                .containerRelativeFrame(.horizontal, count: 2, spacing: 8)
                            }
                        }
                    }
                }
                .frame(height: 150)

                FoodActionCard(
                    title: "Scan Your Food",
                    subtitle: "Instant nutrition facts from a single photo.",
                    button: "Scan Now",
                    buttonIcon: "scan_now",
                    image: "scan_food",
                    imageWidthFraction: 0.34
                ) {
                    router.push(.scanFood)
                }
                .frame(height: 132)
                .padding(.bottom, 10)
            }
            .padding(.horizontal, 14)
        }
        .scrollBounceBehavior(.basedOnSize)
    }

    private var header: some View {
        HStack(spacing: 8) {
            Image("ai_fitness_icon")
                .resizable()
                .frame(width: 36, height: 36)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                .accessibilityHidden(true)
            Text("RepWeave")
                .appFont(18, .bold)
                .foregroundStyle(AppColor.titleDark)
                .accessibilityAddTraits(.isHeader)
            Spacer()
            SettingsSquareButton { router.push(.settings) }
        }
    }
}

/// The lavender plan card: this week's next session and progress, or the assessment prompt.
struct HeroWorkoutCard: View {
    let card: PlanCardState
    let onTakeAssessment: () -> Void
    let onOpenSession: (Int) -> Void

    var body: some View {
        let plan = card.plan
        let next = card.next
        let total = plan?.sessions.count ?? 0

        GeometryReader { proxy in
            // The picture takes about a third of the card; the text stays clear of it.
            let imageWidth = proxy.size.width * 0.34
            ZStack(alignment: .topLeading) {
                LinearGradient(
                    colors: [Color(hex: 0xD4C8FF), Color(hex: 0xB7A4FF)],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
                AssetImage(name: "main_screen_work", maxPixelSize: 700, contentMode: .fill)
                    .frame(width: imageWidth, height: proxy.size.height, alignment: .top)
                    .clipped()
                    .offset(x: proxy.size.width - imageWidth + 8)

                VStack(alignment: .leading, spacing: 0) {
                    VStack(alignment: .leading, spacing: 0) {
                        let subtitle: String = plan.map { "\($0.name) · Week \(card.week)" } ?? "Personal Workout Plan"
                        Text(subtitle)
                            .appFont(13)
                            .foregroundStyle(.white.opacity(0.95))
                            .lineLimit(1)
                        Text(plan == nil ? "Get your workout plan" : next?.title ?? "Week complete!")
                            .appFont(16, .bold)
                            .foregroundStyle(.white)
                            .lineLimit(1)
                            .padding(.bottom, 6)
                        if plan == nil {
                            Text("Answer 10 quick questions and we build a plan for your goal, level and schedule.")
                                .appFont(12)
                                .foregroundStyle(.white)
                        } else {
                            ProgressBar(fraction: total > 0 ? Double(card.done) / Double(total) : 0)
                                .padding(.bottom, 4)
                            HStack(spacing: 8) {
                                if let next {
                                    Text("\(next.minutes)min")
                                    Text("\(next.kcal)kcal")
                                } else {
                                    Text("All \(total) sessions done")
                                }
                                Spacer()
                                // Sessions finished this week, e.g. "1/4".
                                Text("\(card.done)/\(total)")
                                    .accessibilityLabel("\(card.done) of \(total) sessions done")
                            }
                            .appFont(12)
                            .foregroundStyle(.white)
                        }
                    }
                    .padding(.trailing, imageWidth * 0.83)

                    Spacer(minLength: 8)

                    Button(action: action) {
                        Text(buttonTitle)
                            .appFont(12, .bold)
                            .foregroundStyle(.white)
                            .lineLimit(1)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 6)
                            .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(AppColor.actionBlue))
                    }
                    .buttonStyle(.plain)
                    .padding(.bottom, 2)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .contentShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .onTapGesture(perform: action)
    }

    private var buttonTitle: String {
        if card.plan == nil { return "Take assessment" }
        if card.next == nil { return "Train again" }
        return card.done == 0 ? "Start Workout" : "Continue workout"
    }

    private func action() {
        if card.plan == nil {
            onTakeAssessment()
        } else {
            onOpenSession(card.next?.index ?? 0)
        }
    }
}

private struct ProgressBar: View {
    let fraction: Double

    var body: some View {
        GeometryReader { proxy in
            ZStack(alignment: .leading) {
                Capsule().fill(Color.white.opacity(0.35))
                Capsule()
                    .fill(Color.white)
                    .frame(width: proxy.size.width * min(max(fraction, 0), 1))
            }
        }
        .frame(height: 4)
        .accessibilityHidden(true)
    }
}

/// Coloured program card with dots, the athlete on the right and a Start button.
private struct WorkoutSeriesCard: View {
    let program: WorkoutProgram
    let buttonColor: Color
    let imageFraction: CGFloat
    let onStart: () -> Void

    var body: some View {
        GeometryReader { proxy in
            ZStack(alignment: .topLeading) {
                program.background
                DotPattern(bottomInset: 34)
                Image(program.image)
                    .resizable()
                    .scaledToFit()
                    .frame(width: proxy.size.width * imageFraction, height: proxy.size.height, alignment: .bottomTrailing)
                    .offset(x: proxy.size.width * (1 - imageFraction))
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 0) {
                    Text(program.title)
                        .appFont(12, .bold)
                        .foregroundStyle(.white)
                        .lineLimit(2)
                    Text(exerciseCountTitle(program.exerciseIds.count))
                        .appFont(12)
                        .foregroundStyle(.white.opacity(0.95))
                        .lineLimit(1)
                    Spacer(minLength: 4)
                    Button(action: onStart) {
                        Text("Start")
                            .appFont(10, .bold)
                            .foregroundStyle(.white)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 3)
                            .frame(minHeight: 18)
                            .background(RoundedRectangle(cornerRadius: 6, style: .continuous).fill(buttonColor))
                    }
                    .buttonStyle(.plain)
                }
                .frame(width: proxy.size.width * 0.64, alignment: .leading)
                .padding(.leading, 10)
                .padding(.top, 8)
                .padding(.bottom, 12)
                .frame(maxHeight: .infinity, alignment: .top)
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .contentShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .onTapGesture(perform: onStart)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
    }
}

/// White card with a picture in the top-right corner, a title, a line of text and a button.
struct FoodActionCard: View {
    let title: String
    let subtitle: String
    let button: String
    let buttonIcon: String
    let image: String
    var imageWidthFraction: CGFloat = 0.45
    let onTap: () -> Void

    var body: some View {
        GeometryReader { proxy in
            ZStack(alignment: .bottomLeading) {
                Color.white
                // The pictures are already cut to sit in the card's top-right corner.
                Image(image)
                    .resizable()
                    .scaledToFit()
                    .frame(width: proxy.size.width * imageWidthFraction, height: proxy.size.height * 0.6, alignment: .topTrailing)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topTrailing)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 0) {
                    Text(title)
                        .appFont(12, .bold)
                        .foregroundStyle(AppColor.titleDark)
                        .lineLimit(1)
                    Text(subtitle)
                        .appFont(11)
                        .foregroundStyle(AppColor.textSecondary)
                        .lineLimit(2)
                        .padding(.trailing, proxy.size.width * imageWidthFraction * 0.5)
                    Button(action: onTap) {
                        HStack(spacing: 6) {
                            AppIcon(name: buttonIcon, size: 14, color: .white)
                            Text(button)
                                .appFont(12, .bold)
                                .foregroundStyle(.white)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(AppColor.actionBlue)
                                .shadow(color: AppColor.actionBlue.opacity(0.35), radius: 4, y: 2)
                        )
                    }
                    .buttonStyle(.plain)
                    .padding(.top, 6)
                }
                .padding(.horizontal, 10)
                .padding(.bottom, 12)
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(Color(hex: 0xE4E4EC), lineWidth: 1))
        .background(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(Color.white)
                .shadow(color: .black.opacity(0.18), radius: 8, y: 4)
        )
        .contentShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .onTapGesture(perform: onTap)
    }
}
