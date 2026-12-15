import SwiftUI

/// Bottom fade over the full-screen photos of the splash and intro screens.
struct PhotoBottomFade: View {
    var heightFraction: CGFloat = 0.55

    var body: some View {
        GeometryReader { geo in
            VStack(spacing: 0) {
                Spacer(minLength: 0)
                LinearGradient(
                    stops: [
                        .init(color: .clear, location: 0),
                        .init(color: .black.opacity(0.55), location: 0.35),
                        .init(color: .black, location: 1),
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
                .frame(height: geo.size.height * heightFraction)
            }
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
    }
}

/// Full-screen photo filling the screen, like `ContentScale.Crop`.
struct FullScreenPhoto: View {
    let name: String
    var alignment: Alignment = .center

    var body: some View {
        GeometryReader { geo in
            Image(name)
                .resizable()
                .scaledToFill()
                .frame(width: geo.size.width, height: geo.size.height, alignment: alignment)
                .clipped()
        }
        .ignoresSafeArea()
        .accessibilityHidden(true)
    }
}

/// First launch: the welcome screen with "Get Started".
struct SplashView: View {
    let onGetStarted: () -> Void

    var body: some View {
        ZStack(alignment: .bottom) {
            Color.black.ignoresSafeArea()
            FullScreenPhoto(name: "splash_ing", alignment: .top)
            PhotoBottomFade(heightFraction: 0.55)

            VStack(spacing: 0) {
                Text("RepWeave")
                    .appFont(34, .black)
                    .foregroundStyle(.white)
                    .multilineTextAlignment(.center)
                    .accessibilityAddTraits(.isHeader)
                Text("Meet Your Smart Fitness Companion 💪")
                    .appFont(16)
                    .foregroundStyle(AppColor.splashSubtitle)
                    .multilineTextAlignment(.center)
                    .padding(.top, 8)
                PrimaryButton(title: "Get Started", action: onGetStarted)
                    .padding(.top, 28)
            }
            .padding(.horizontal, 40)
            .padding(.bottom, 40)
        }
    }
}

#Preview {
    SplashView(onGetStarted: {})
}
