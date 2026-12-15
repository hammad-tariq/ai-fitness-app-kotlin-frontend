import SwiftUI

private struct IntroPage {
    let image: String
    let title: String
    let subtitle: String
    let alignment: Alignment
}

private let introPages: [IntroPage] = [
    IntroPage(image: "intro_1", title: "Your Goals. Your AI Plan.",
              subtitle: "Let AI create a fitness journey designed just for you.", alignment: .top),
    IntroPage(image: "intro_2", title: "Workouts for every goal.",
              subtitle: "Find exercises tailored to your fitness goals, all in one place.", alignment: .center),
    IntroPage(image: "intro_3", title: "Health Metrics",
              subtitle: "Turn every workout and milestone into measurable progress.", alignment: .center),
    IntroPage(image: "intro_4", title: "Smart Nutrition",
              subtitle: "Discover smarter food choices to nourish your body and power your progress.", alignment: .center),
    IntroPage(image: "intro_5", title: "Intelligent Fitness Coach",
              subtitle: "Your virtual fitness coach helps you stay focused, motivated, and on track.", alignment: .center),
]

/// Five swipeable intro pages with Skip, a progress bar and Next / Continue.
struct IntroView: View {
    let onFinished: () -> Void

    @State private var page = 0

    private var isLastPage: Bool { page == introPages.count - 1 }

    var body: some View {
        ZStack(alignment: .bottom) {
            Color.black.ignoresSafeArea()

            TabView(selection: $page) {
                ForEach(introPages.indices, id: \.self) { index in
                    FullScreenPhoto(name: introPages[index].image, alignment: introPages[index].alignment)
                        .tag(index)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            .ignoresSafeArea()

            PhotoBottomFade(heightFraction: 0.5)

            VStack(spacing: 0) {
                Text(introPages[page].title)
                    .appFont(26, .bold)
                    .foregroundStyle(.white)
                    .multilineTextAlignment(.center)
                    .accessibilityAddTraits(.isHeader)
                Text(introPages[page].subtitle)
                    .appFont(15)
                    .foregroundStyle(AppColor.splashSubtitle)
                    .multilineTextAlignment(.center)
                    .lineSpacing(4)
                    .padding(.top, 8)
                IntroProgressBar(progress: CGFloat(page + 1) / CGFloat(introPages.count))
                    .padding(.top, 28)
                PrimaryButton(title: isLastPage ? "Continue" : "Next") {
                    if isLastPage {
                        onFinished()
                    } else {
                        withAnimation { page += 1 }
                    }
                }
                .padding(.top, 24)
            }
            .padding(.horizontal, 40)
            .padding(.bottom, 36)
            .animation(.easeInOut(duration: 0.2), value: page)
        }
        .overlay(alignment: .topTrailing) {
            Button("Skip", action: onFinished)
                .appFont(15)
                .foregroundStyle(.white)
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .padding(.top, 8)
                .padding(.trailing, 12)
        }
    }
}

private struct IntroProgressBar: View {
    let progress: CGFloat

    var body: some View {
        ZStack(alignment: .leading) {
            Capsule().fill(Color.white.opacity(0.28))
            Capsule().fill(Color.white)
                .frame(width: 148 * min(max(progress, 0), 1))
        }
        .frame(width: 148, height: 5)
        .animation(.easeInOut, value: progress)
        .accessibilityHidden(true)
    }
}

#Preview {
    IntroView(onFinished: {})
}
