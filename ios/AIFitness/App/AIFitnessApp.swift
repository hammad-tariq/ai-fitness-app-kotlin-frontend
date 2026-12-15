import SwiftUI

@main
struct AIFitnessApp: App {
    @State private var model = AppModel()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(model)
        }
    }
}

/// First launch: splash, intro, assessment, home. Afterwards the app opens on Home.
struct RootView: View {
    @Environment(AppModel.self) private var model

    private enum StartStep {
        case splash, intro, assessment, home
    }

    @State private var step: StartStep?

    private var current: StartStep {
        step ?? (model.profile == nil ? .splash : .home)
    }

    var body: some View {
        Group {
            switch current {
            case .splash:
                SplashView { step = .intro }
            case .intro:
                IntroView { step = .assessment }
            case .assessment:
                AssessmentFlowView(
                    onFinish: { profile in
                        model.saveProfile(profile)
                        step = .home
                    },
                    onExit: { step = .intro }
                )
            case .home:
                MainTabView()
            }
        }
        .animation(.easeInOut(duration: 0.25), value: current)
        // Splash and intro sit on dark photos; the assessment and the app itself are light.
        .preferredColorScheme(current == .splash || current == .intro ? .dark : .light)
        .onChange(of: model.profile == nil) { _, isEmpty in
            // "Reset" in Settings clears the profile: start again from the splash.
            if isEmpty { step = .splash }
        }
    }
}
