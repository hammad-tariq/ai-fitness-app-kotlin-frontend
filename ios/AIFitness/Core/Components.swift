import SwiftUI

/// A one-colour icon from the asset catalog (the Android vector drawables), tinted like
/// Compose's `Icon(tint = ...)`.
struct AppIcon: View {
    let name: String
    var size: CGFloat = 20
    var color: Color = .white

    var body: some View {
        Image(name)
            .renderingMode(.template)
            .resizable()
            .scaledToFit()
            .frame(width: size, height: size)
            .foregroundStyle(color)
            .accessibilityHidden(true)
    }
}

/// The large rounded call-to-action button used on most screens.
struct PrimaryButton: View {
    let title: String
    var background: Color = AppColor.brandPrimary
    var foreground: Color = .white
    var cornerRadius: CGFloat = 12
    var enabled: Bool = true
    var trailingArrow: Bool = false
    var height: CGFloat = 56
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Text(title)
                    .appFont(16, .bold)
                if trailingArrow {
                    AppIcon(name: "ic_arrow_forward", size: 16, color: foreground)
                }
            }
            .foregroundStyle(foreground)
            .frame(maxWidth: .infinity)
            .frame(height: height)
            .background(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .fill(enabled ? background : background.opacity(0.5))
            )
            .contentShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}

/// Square radio mark used by the assessment cards.
struct RadioIndicator: View {
    let isSelected: Bool
    var selectedColor: Color = .white
    var unselectedColor: Color = AppColor.radioBorder

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 6, style: .continuous)
                .stroke(isSelected ? selectedColor : unselectedColor, lineWidth: 1.5)
                .frame(width: 20, height: 20)
            if isSelected {
                RoundedRectangle(cornerRadius: 2.5, style: .continuous)
                    .fill(selectedColor)
                    .frame(width: 8, height: 8)
            }
        }
        .frame(width: 20, height: 20)
        .accessibilityHidden(true)
    }
}

/// Back button, "Assessment" title and "n of 10" badge at the top of each assessment step.
struct AssessmentHeader: View {
    let step: Int
    var titleAtStart: Bool = false
    let onBack: () -> Void

    var body: some View {
        ZStack {
            HStack(spacing: 12) {
                Button(action: onBack) {
                    AppIcon(name: "ic_back_chevron", size: 18, color: AppColor.titleDark)
                        .frame(width: 40, height: 40)
                        .background(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .fill(AppColor.backButtonBg)
                        )
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Back")

                if titleAtStart {
                    title
                }
                Spacer(minLength: 0)
                Text("\(step) of 10")
                    .appFont(13, .bold)
                    .foregroundStyle(AppColor.brandPrimary)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                    .background(
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .fill(AppColor.badgeBg)
                    )
                    .accessibilityLabel("Step \(step) of 10")
            }
            if !titleAtStart {
                title
            }
        }
        .frame(height: 48)
    }

    private var title: some View {
        Text("Assessment")
            .appFont(17, .bold)
            .foregroundStyle(AppColor.titleDark)
            .accessibilityAddTraits(.isHeader)
    }
}

/// Black screen with a centred spinner, for content that is still loading.
struct LoadingView: View {
    var body: some View {
        ProgressView()
            .tint(.white)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

/// Error text with a retry button.
struct ErrorRetryView: View {
    let message: String
    let onRetry: () -> Void

    var body: some View {
        VStack(spacing: 14) {
            Text(message)
                .appFont(15)
                .foregroundStyle(AppColor.mutedText)
                .multilineTextAlignment(.center)
            Button("Try again", action: onRetry)
                .appFont(15, .bold)
                .foregroundStyle(AppColor.brandPrimary)
        }
        .padding(24)
        .frame(maxWidth: .infinity)
    }
}

extension View {
    /// Rounded dark card background used across the dark screens.
    func cardBackground(_ color: Color = AppColor.card, radius: CGFloat = 18) -> some View {
        background(
            RoundedRectangle(cornerRadius: radius, style: .continuous)
                .fill(color)
        )
    }
}
