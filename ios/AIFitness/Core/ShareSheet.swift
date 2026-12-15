import SwiftUI
import UIKit

/// Text to hand to the system share sheet; `subject` is used by Mail and similar apps.
struct SharePayload: Identifiable {
    let id = UUID()
    let text: String
    var subject: String?
}

/// The system share sheet, for `.sheet(item:)`.
struct ShareSheet: UIViewControllerRepresentable {
    let payload: SharePayload

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: [ShareTextItem(payload)], applicationActivities: nil)
    }

    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}

private final class ShareTextItem: NSObject, UIActivityItemSource {
    private let payload: SharePayload

    init(_ payload: SharePayload) {
        self.payload = payload
    }

    func activityViewControllerPlaceholderItem(_ controller: UIActivityViewController) -> Any {
        payload.text
    }

    func activityViewController(_ controller: UIActivityViewController, itemForActivityType activityType: UIActivity.ActivityType?) -> Any? {
        payload.text
    }

    func activityViewController(_ controller: UIActivityViewController, subjectForActivityType activityType: UIActivity.ActivityType?) -> String {
        payload.subject ?? ""
    }
}

extension View {
    /// Presents the share sheet while `payload` is set.
    func shareSheet(_ payload: Binding<SharePayload?>) -> some View {
        sheet(item: payload) { item in
            ShareSheet(payload: item)
                .presentationDetents([.medium, .large])
                .ignoresSafeArea()
        }
    }
}
