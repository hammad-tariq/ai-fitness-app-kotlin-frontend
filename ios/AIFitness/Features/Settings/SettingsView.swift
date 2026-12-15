import StoreKit
import SwiftUI

/// Links the app needs once it is published. Empty until then: the rows say so instead of
/// opening a wrong address.
enum AppLinks {
    /// The App Store page, e.g. https://apps.apple.com/app/id1234567890 (fill in after release).
    static let appStoreURL = ""
    /// The website's privacy policy page (Firebase Hosting). Change it if the site moves to its own domain.
    static let privacyPolicyURL = "https://repweave-app.web.app/privacy"
    static let supportEmail = "reachus@aimdigital.tech"
}

/// App settings: the workout settings, background music and app actions, and the app ID
/// that users quote when they ask for their data to be deleted.
struct SettingsView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router
    @Environment(WorkoutFlow.self) private var flow
    @Environment(\.requestReview) private var requestReview
    @Environment(\.openURL) private var openURL

    @State private var showLanguage = false
    @State private var share: SharePayload?
    @State private var toast: String?

    var body: some View {
        let settings = flow.settings
        WorkoutTopBar(title: "Settings") { router.pop() }
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                SectionLabel("Workout Setting")
                SettingsCard {
                    SettingsRow(icon: "ic_dumbbell", title: "Workout setting", subtitle: "Music, Coach & Timer etc.", trailing: "edit_button") {
                        router.push(.workoutSettings)
                    }
                    SettingsRow(icon: "ic_clock", title: "Auto Counting", value: settings.autoCounting ? "on" : "off") {
                        var s = settings
                        s.autoCounting.toggle()
                        flow.updateSettings(s)
                    }
                    Menu {
                        Picker("Rest Timer", selection: Binding(
                            get: { flow.settings.restSeconds },
                            set: { value in
                                var s = flow.settings
                                s.restSeconds = value
                                flow.updateSettings(s)
                            }
                        )) {
                            ForEach(restOptions, id: \.self) { Text(secondsLabel($0)).tag($0) }
                        }
                    } label: {
                        SettingsRowLabel(icon: "ic_timer", title: "Rest Timer", value: secondsLabel(settings.restSeconds))
                    }
                    Menu {
                        Picker("Countdown", selection: Binding(
                            get: { flow.settings.countdownSeconds },
                            set: { value in
                                var s = flow.settings
                                s.countdownSeconds = value
                                flow.updateSettings(s)
                            }
                        )) {
                            ForEach(countdownOptions, id: \.self) { Text("\($0)s").tag($0) }
                        }
                    } label: {
                        SettingsRowLabel(
                            icon: "ic_hourglass",
                            title: "Countdown",
                            subtitle: "Before Workout starts",
                            value: "\(settings.countdownSeconds)s",
                            divider: false
                        )
                    }
                }

                SectionLabel("Background Music")
                SettingCard { BackgroundMusicSection() }

                SectionLabel("App Setting")
                SettingsCard {
                    SettingsRow(icon: "ic_globe", title: "Language", value: "English") { showLanguage = true }
                    SettingsRow(icon: "ic_star_rate", title: "Rate Us") { rateApp() }
                    SettingsRow(icon: "ic_feedback", title: "Feedback") { sendFeedback() }
                    SettingsRow(icon: "ic_share", title: "Share") { shareApp() }
                    SettingsRow(icon: "ic_shield", title: "Privacy Policy") { openPrivacyPolicy() }
                    SettingsRow(icon: "ic_info", title: "App ID", subtitle: model.clientId, trailing: "ic_copy", divider: false) {
                        UIPasteboard.general.string = model.clientId
                        toast = "App ID copied"
                    }
                }
                Text("Your app ID links your coach chats and food scans on our servers. Tap to copy it, and include it if you ask us to delete your data.")
                    .appFont(11)
                    .foregroundStyle(AppColor.textSecondary)
                    .padding(.horizontal, 4)
                    .padding(.top, 8)
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 24)
        }
        .alert("Language", isPresented: $showLanguage) {
            Button("OK", role: .cancel) {}
        } message: {
            Text("English\n\nMore languages are coming soon.")
        }
        .overlay(alignment: .bottom) { ToastView(text: $toast) }
        .shareSheet($share)
    }

    private func rateApp() {
        // Apple's own rating prompt; it may decide not to show (it limits how often it appears).
        if let url = URL(string: AppLinks.appStoreURL + "?action=write-review"), !AppLinks.appStoreURL.isEmpty {
            openURL(url)
        } else {
            requestReview()
        }
    }

    private func sendFeedback() {
        let subject = "RepWeave feedback".addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        guard let url = URL(string: "mailto:\(AppLinks.supportEmail)?subject=\(subject)") else { return }
        openURL(url) { accepted in
            if !accepted { toast = "No e-mail app found" }
        }
    }

    private func shareApp() {
        let link = AppLinks.appStoreURL
        share = SharePayload(text: link.isEmpty ? "I'm training with RepWeave." : "I'm training with RepWeave. Try it: \(link)")
    }

    private func openPrivacyPolicy() {
        guard !AppLinks.privacyPolicyURL.isEmpty, let url = URL(string: AppLinks.privacyPolicyURL) else {
            toast = "Privacy policy is not available yet"
            return
        }
        openURL(url)
    }
}

private struct SectionLabel: View {
    let text: String

    init(_ text: String) {
        self.text = text
    }

    var body: some View {
        Text(text)
            .appFont(13, .bold)
            .foregroundStyle(AppColor.titleDark)
            .padding(.top, 18)
            .padding(.bottom, 8)
            .accessibilityAddTraits(.isHeader)
    }
}

private struct SettingsCard<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(spacing: 0) {
            content
        }
        .background(
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .fill(Color.white)
                .shadow(color: .black.opacity(0.12), radius: 4, y: 2)
        )
    }
}

private struct SettingsRow: View {
    let icon: String
    let title: String
    var subtitle: String?
    var value: String?
    var trailing = "ic_arrow_forward"
    var divider = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            SettingsRowLabel(icon: icon, title: title, subtitle: subtitle, value: value, trailing: trailing, divider: divider)
        }
        .buttonStyle(.plain)
    }
}

private struct SettingsRowLabel: View {
    let icon: String
    let title: String
    var subtitle: String?
    var value: String?
    var trailing = "ic_arrow_forward"
    var divider = true

    var body: some View {
        let isEdit = trailing == "edit_button"
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                AppIcon(name: icon, size: 18, color: AppColor.workoutAccent)
                    .frame(width: 32, height: 32)
                    .background(RoundedRectangle(cornerRadius: 6, style: .continuous).fill(AppColor.workoutAccentTint))
                VStack(alignment: .leading, spacing: 1) {
                    Text(title)
                        .appFont(15, .bold)
                        .foregroundStyle(AppColor.titleDark)
                    if let subtitle {
                        Text(subtitle)
                            .appFont(11)
                            .foregroundStyle(AppColor.textSecondary)
                            .lineLimit(1)
                            .truncationMode(.middle)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if let value {
                    Text(value)
                        .appFont(13, isEdit ? .bold : .regular)
                        .foregroundStyle(isEdit ? AppColor.titleDark : AppColor.textSecondary)
                }
                AppIcon(name: trailing, size: isEdit ? 13 : 18, color: AppColor.titleDark)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 9)
            .contentShape(Rectangle())
            if divider {
                Rectangle().fill(Color(hex: 0xEDEDEF)).frame(height: 1)
            }
        }
        .accessibilityElement(children: .combine)
    }
}
