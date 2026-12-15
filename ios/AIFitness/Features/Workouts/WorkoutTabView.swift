import SwiftUI

/// The Workout tab: focus areas, "Pick for you" programs, warm-ups and custom workouts.
struct WorkoutTabView: View {
    @Environment(Router.self) private var router
    @Environment(WorkoutFlow.self) private var flow

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                header
                    .padding(.top, 10)

                // Focus Area
                SectionHeader(title: "Focus Area") { router.push(.focusArea(nil)) }
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 14) {
                        ForEach(FocusArea.allCases, id: \.self) { area in
                            Button {
                                router.push(.focusArea(area))
                            } label: {
                                VStack(spacing: 4) {
                                    Image(area.image)
                                        .resizable()
                                        .scaledToFill()
                                        .frame(width: 64, height: 64)
                                        .clipShape(Circle())
                                    Text(area.label)
                                        .appFont(11)
                                        .foregroundStyle(AppColor.titleDark)
                                        .lineLimit(1)
                                }
                                .frame(width: 66)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 20)
                }

                // Pick for you: two rows scrolling sideways
                SectionHeader(title: "Pick for you") { router.push(.pickForYou) }
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHGrid(rows: [GridItem(.fixed(76), spacing: 12), GridItem(.fixed(76))], spacing: 12) {
                        ForEach(WorkoutCatalog.programs) { program in
                            Button {
                                router.push(.program(program.id))
                            } label: {
                                HStack(spacing: 8) {
                                    ProgramThumbnail(program: program)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(program.title)
                                            .appFont(16, .bold)
                                            .foregroundStyle(AppColor.titleDark)
                                            .lineLimit(2)
                                        // The card is narrow: wrap rather than cut off "exercises".
                                        Text(programStats(program))
                                            .appFont(11)
                                            .foregroundStyle(AppColor.titleDark)
                                            .lineLimit(2)
                                    }
                                    Spacer(minLength: 0)
                                }
                                .frame(width: 220, alignment: .leading)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 20)
                }
                .frame(height: 76 * 2 + 12)

                // Stretching & Warm Up
                SectionHeader(title: "Stretching & Warm Up") { router.push(.warmups) }
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 12) {
                        ForEach(WorkoutCatalog.warmups) { warmup in
                            WarmupCard(program: warmup, compact: true) { router.push(.program(warmup.id)) }
                                .frame(width: 220, height: 118)
                        }
                    }
                    .padding(.horizontal, 20)
                }

                // Custom Workout
                Text("Custom Workout")
                    .appFont(16, .bold)
                    .foregroundStyle(AppColor.titleDark)
                    .padding(.leading, 20)
                    .padding(.top, 20)
                    .padding(.bottom, 10)
                // Saved workouts first, so they can be started from the tab.
                VStack(spacing: 10) {
                    ForEach(flow.customWorkouts) { workout in
                        CustomWorkoutRow(workout: workout) { router.push(.customProgram(workout.id)) }
                    }
                    CustomWorkoutBanner { router.push(.createYourOwn) }
                        .frame(height: 128)
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 20)
            }
        }
        .background(AppGradient.workoutScreen.ignoresSafeArea(edges: .top))
    }

    private var header: some View {
        HStack(spacing: 10) {
            Image("ai_fitness_icon")
                .resizable()
                .frame(width: 36, height: 36)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                .accessibilityHidden(true)
            Text("Workout")
                .appFont(24, .bold)
                .foregroundStyle(AppColor.titleDark)
                .accessibilityAddTraits(.isHeader)
            Spacer()
            SettingsSquareButton(color: AppColor.workoutAccent) { router.push(.settings) }
        }
        .padding(.horizontal, 20)
    }
}

/// Square settings button at the top right of Home and Workout.
struct SettingsSquareButton: View {
    var color: Color = AppColor.brandPrimary
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            AppIcon(name: "ic_settings", size: 16, color: .white)
                .frame(width: 34, height: 34)
                .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(color))
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Settings")
    }
}

private struct SectionHeader: View {
    let title: String
    let onViewAll: () -> Void

    var body: some View {
        HStack {
            Text(title)
                .appFont(16, .bold)
                .foregroundStyle(AppColor.titleDark)
                .accessibilityAddTraits(.isHeader)
            Spacer()
            SmallTextAction(title: "View All", action: onViewAll)
                .accessibilityLabel("View all, \(title)")
        }
        .padding(.leading, 20)
        .padding(.trailing, 16)
        .padding(.top, 20)
        .padding(.bottom, 6)
    }
}

/// "Small steps. Stronger you." banner that opens the custom workout editor.
private struct CustomWorkoutBanner: View {
    let onCreate: () -> Void

    var body: some View {
        ZStack(alignment: .leading) {
            AssetImage(name: "custom_workout", maxPixelSize: 1500, contentMode: .fill)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .clipped()
            VStack(alignment: .leading, spacing: 0) {
                Text("Small steps.")
                Text("Stronger you.")
                // Hand-drawn style underline under "Stronger you."
                Canvas { context, size in
                    var path = Path()
                    path.move(to: CGPoint(x: 0, y: size.height * 0.6))
                    path.addCurve(
                        to: CGPoint(x: size.width, y: size.height * 0.3),
                        control1: CGPoint(x: size.width * 0.3, y: size.height * 0.1),
                        control2: CGPoint(x: size.width * 0.6, y: size.height * 0.9)
                    )
                    context.stroke(path, with: .color(AppColor.workoutAccent), style: StrokeStyle(lineWidth: 2.5, lineCap: .round))
                }
                .frame(width: 96, height: 6)
            }
            .appFont(17, .bold)
            .foregroundStyle(AppColor.titleDark)
            .padding(.leading, 22)
            HStack {
                Spacer()
                Button(action: onCreate) {
                    Text("Create Now")
                        .appFont(12, .bold)
                        .foregroundStyle(AppColor.titleDark)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 8)
                        .background(RoundedRectangle(cornerRadius: 8, style: .continuous).fill(Color.white))
                }
                .buttonStyle(.plain)
                .padding(.trailing, 28)
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .contentShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .onTapGesture(perform: onCreate)
    }
}
