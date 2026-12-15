import SwiftUI

extension Color {
    /// A colour from a 0xRRGGBB value.
    init(hex: UInt32, alpha: Double = 1) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255,
            opacity: alpha
        )
    }
}

/// Brand colours, the same values as the Android app's `ui/theme/Color.kt`.
enum AppColor {
    static let brandPrimary = Color(hex: 0x4C5DFF)
    static let actionBlue = Color(hex: 0x0775F8)
    static let splashSubtitle = Color(hex: 0xD0D0D0)

    // Assessment (light screens)
    static let assessmentBg = Color(hex: 0xFCFCFF)
    static let cardUnselected = Color(hex: 0xF3F3F4)
    static let badgeBg = Color(hex: 0xEBE8FE)
    static let backButtonBg = Color(hex: 0xF1F1F4)
    static let titleDark = Color(hex: 0x141416)
    static let textSecondary = Color(hex: 0x71717A)
    static let radioBorder = Color(hex: 0x18181B)

    // Dark screens
    static let screenBg = Color.black
    static let surface = Color(hex: 0x121212)
    static let card = Color(hex: 0x1C1C1E)
    static let cardBorder = Color.white.opacity(0.08)
    static let mutedText = Color.white.opacity(0.6)
}

/// Source Sans Pro, the Android app's font. Weights without their own file use the
/// nearest one, as Android does (medium -> regular, semibold -> bold, heavy -> black).
enum AppFont {
    static func font(_ size: CGFloat, _ weight: Font.Weight = .regular) -> Font {
        Font.custom(name(for: weight), size: size)
    }

    static func name(for weight: Font.Weight) -> String {
        switch weight {
        case .ultraLight, .thin, .light:
            return "SourceSansPro-Light"
        case .semibold, .bold:
            return "SourceSansPro-Bold"
        case .heavy, .black:
            return "SourceSansPro-Black"
        default:
            return "SourceSansPro-Regular"
        }
    }
}

extension View {
    /// Shorthand for `.font(AppFont.font(size, weight))`.
    func appFont(_ size: CGFloat, _ weight: Font.Weight = .regular) -> some View {
        font(AppFont.font(size, weight))
    }
}

/// Colours of the light main screens (Home, Workout and their pages).
extension AppColor {
    /// The Workout module's accent (ActionBlue) and its light tint.
    static let workoutAccent = actionBlue
    static let workoutAccentTint = Color(hex: 0xE3EFFE)
    /// Lavender behind exercise pictures.
    static let exercisePhotoBg = Color(hex: 0xC4BCFF)
    /// Grey of chips, search fields and the paused-set button.
    static let chipBg = Color(hex: 0xEDEDEF)
    static let tabInactive = Color(hex: 0xB0B0B5)
    static let divider = Color(hex: 0xE6E6EA)
    static let errorRed = Color(hex: 0xEB5757)
}

enum AppGradient {
    /// White to pale lavender, behind every Workout page.
    static let workoutScreen = LinearGradient(
        colors: [.white, Color(hex: 0xF4F2FE)],
        startPoint: .top,
        endPoint: .bottom
    )
}
