import SwiftUI

struct CoachSuggestion: Identifiable, Equatable {
    let id: String
    let label: String
    let prompt: String
}

struct CoachHome: Equatable {
    let greeting: String
    let suggestionsTitle: String
    let suggestions: [CoachSuggestion]
    let inputPlaceholder: String?
}

enum CoachFeedback: String {
    case up, down
}

struct CoachMessage: Identifiable, Equatable {
    let id: Int
    let isUser: Bool
    var content: String
    var feedback: CoachFeedback?
    var refused: Bool

    /// List identity: the optimistic user message and a real one can briefly share an id.
    var listKey: String { "\(id)-\(isUser)" }
}

struct CoachChatResult {
    let conversationId: Int
    let userMessage: CoachMessage
    let assistantMessage: CoachMessage
}

struct CoachConversationSummary: Identifiable, Equatable {
    let id: Int
    let title: String
    let preview: String?
    let updatedAt: String
}

struct CoachConversation {
    let id: Int
    let title: String
    let shareText: String
    let messages: [CoachMessage]
}

/// The AI Coach API (`/api/ai-coach/...`). Replies can take a while, so requests use the slow timeouts.
struct CoachApi {
    private let client = ApiClient.shared

    func getHome(clientId: String) async throws -> CoachHome {
        let json = try await client.sendJSON(try client.request("/api/ai-coach/home", clientId: clientId), slow: true)
        return CoachHome(
            greeting: json.string("greeting") ?? "",
            suggestionsTitle: json.string("suggestions_title") ?? "",
            suggestions: json.array("suggestions").map { s in
                let label = s.string("label") ?? ""
                return CoachSuggestion(id: s.string("id") ?? "", label: label, prompt: s.string("prompt") ?? label)
            },
            inputPlaceholder: json.string("input_placeholder")
        )
    }

    /// Sends a message; pass `conversationId` nil to start a new conversation. With
    /// `profileSummary` the message carries a `CoachProfileNote` for the coach.
    func chat(
        clientId: String,
        message: String,
        conversationId: Int?,
        suggestionId: String? = nil,
        profileSummary: String? = nil
    ) async throws -> CoachChatResult {
        var payload: [String: Any] = [
            "client_id": clientId,
            "message": profileSummary.map { CoachProfileNote.attach(message, summary: $0) } ?? message,
        ]
        if let conversationId { payload["conversation_id"] = conversationId }
        if let suggestionId { payload["suggestion_id"] = suggestionId }
        var request = try client.request("/api/ai-coach/chat", method: "POST", clientId: clientId, json: payload)
        // The coach can then talk about "today", "tonight" and so on in the user's own time.
        request.setValue(TimeZone.current.identifier, forHTTPHeaderField: "X-Timezone")
        let json = try await client.sendJSON(request, slow: true)
        guard let id = json.int("conversation_id"),
              let user = json.object("user_message").flatMap(Self.parseMessage),
              let assistant = json.object("assistant_message").flatMap(Self.parseMessage)
        else { throw ApiError(message: "Something went wrong. Please try again.") }
        return CoachChatResult(conversationId: id, userMessage: user, assistantMessage: assistant)
    }

    func regenerate(clientId: String, messageId: Int) async throws -> CoachMessage {
        let request = try client.request(
            "/api/ai-coach/messages/\(messageId)/regenerate",
            method: "POST",
            clientId: clientId,
            json: ["client_id": clientId]
        )
        return try Self.requireMessage(try await client.sendJSON(request, slow: true))
    }

    func sendFeedback(clientId: String, messageId: Int, feedback: CoachFeedback) async throws -> CoachMessage {
        let request = try client.request(
            "/api/ai-coach/messages/\(messageId)/feedback",
            method: "POST",
            clientId: clientId,
            json: ["client_id": clientId, "feedback": feedback.rawValue]
        )
        return try Self.requireMessage(try await client.sendJSON(request, slow: true))
    }

    func listConversations(clientId: String) async throws -> [CoachConversationSummary] {
        let path = "/api/ai-coach/conversations?client_id=\(encodeQuery(clientId))&limit=50"
        let json = try await client.sendJSON(try client.request(path, clientId: clientId), slow: true)
        return json.array("items").compactMap { c in
            guard let id = c.int("id") else { return nil }
            return CoachConversationSummary(
                id: id,
                title: CoachProfileNote.strip(c.string("title") ?? ""),
                preview: c.string("preview").map(CoachProfileNote.strip),
                updatedAt: c.string("updated_at") ?? ""
            )
        }
    }

    func getConversation(clientId: String, conversationId: Int) async throws -> CoachConversation {
        let path = "/api/ai-coach/conversations/\(conversationId)?client_id=\(encodeQuery(clientId))"
        let json = try await client.sendJSON(try client.request(path, clientId: clientId), slow: true)
        return CoachConversation(
            id: json.int("id") ?? conversationId,
            title: CoachProfileNote.strip(json.string("title") ?? ""),
            shareText: CoachProfileNote.strip(json.string("share_text") ?? ""),
            messages: json.array("messages").compactMap(Self.parseMessage)
        )
    }

    func deleteConversation(clientId: String, conversationId: Int) async throws {
        let path = "/api/ai-coach/conversations/\(conversationId)?client_id=\(encodeQuery(clientId))"
        _ = try await client.send(try client.request(path, method: "DELETE", clientId: clientId), slow: true)
    }

    /// The whole conversation as text to share: the server's share text, or the messages.
    func shareText(clientId: String, conversationId: Int) async throws -> (title: String, text: String) {
        let conversation = try await getConversation(clientId: clientId, conversationId: conversationId)
        var text = conversation.shareText
        if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            text = conversation.messages
                .map { ($0.isUser ? "Me: " : "Coach: ") + CoachText.plain($0.content) }
                .joined(separator: "\n\n")
        }
        return (conversation.title, text)
    }

    private static func parseMessage(_ json: JSONObject) -> CoachMessage? {
        guard let id = json.int("id") else { return nil }
        return CoachMessage(
            id: id,
            isUser: json.string("role") == "user",
            content: CoachProfileNote.strip(json.string("content") ?? ""),
            feedback: json.string("feedback").flatMap(CoachFeedback.init(rawValue:)),
            refused: json.bool("refused") ?? false
        )
    }

    private static func requireMessage(_ json: JSONObject) throws -> CoachMessage {
        guard let message = parseMessage(json) else {
            throw ApiError(message: "Something went wrong. Please try again.")
        }
        return message
    }
}

/// A short summary of the user's profile, added to each message sent to the coach so
/// replies fit the user's goal and physical limitations. The chat API has no field for it,
/// so it travels in the message text and is stored with it on the server; `strip` removes
/// it again from everything the app shows or shares.
enum CoachProfileNote {
    private static let opening = "[My profile, for tailoring your answers: "
    /// The whole note; one cut off inside its text (in a shortened title) has no "]".
    private static let note = try! NSRegularExpression(pattern: #"\s*\[My profile, for tailoring your answers: [^\]]*(\]|$)"#)

    static func attach(_ message: String, summary: String) -> String {
        // Brackets in typed limitations would end the note early.
        let safe = summary.replacingOccurrences(of: "[", with: "(").replacingOccurrences(of: "]", with: ")")
        return "\(message)\n\n\(opening)\(safe)]"
    }

    static func strip(_ text: String) -> String {
        let cleaned = note.stringByReplacingMatches(
            in: text,
            range: NSRange(text.startIndex..., in: text),
            withTemplate: ""
        )
        // A title shortened inside the opening itself: "...for my goal [My profile, for tail…".
        guard let start = cleaned.lastIndex(of: "[") else { return cleaned }
        var tail = String(cleaned[start...])
        while let last = tail.last, last == "…" || last == "." || last == " " { tail.removeLast() }
        if opening.hasPrefix(tail) {
            var head = String(cleaned[..<start])
            while let last = head.last, last.isWhitespace { head.removeLast() }
            return head
        }
        return cleaned
    }

    /// The assessment answers in one line, e.g. "goal: lose weight; male, 32 years old, 78 kg;
    /// new to training; physical limitations: Back Pain; ...". Nil before the assessment.
    static func summary(profile: AssessmentProfile?, plan: WorkoutPlan?, week: Int) -> String? {
        guard let profile else { return nil }
        let goal: String
        switch profile.goal {
        case .loseWeight: goal = "lose weight"
        case .bulks: goal = "build muscle"
        case .endurance: goal = "build endurance"
        case .aiCoach, .justTrying: goal = "general fitness"
        }
        let diet: String
        switch profile.diet {
        case .plantBased: diet = "plant-based or vegan"
        case .traditional: diet = "traditional"
        case .specialized: diet = "paleo or keto"
        case .carbo: diet = "carb-based"
        }
        let sleep: String
        switch profile.sleep {
        case .excellent: sleep = "more than 8 hours"
        case .great: sleep = "7-8 hours"
        case .normal: sleep = "6-7 hours"
        case .bad: sleep = "4-6 hours"
        case .insomniac: sleep = "under 4 hours"
        }
        let limitations = profile.limitations.joined(separator: ", ")
        var parts = [
            "goal: \(goal)",
            "\(profile.gender == .male ? "male" : "female"), \(profile.age) years old, \(profile.weightKg) kg",
            profile.experienced ? "has trained before" : "new to training",
            "physical limitations: \(limitations.isEmpty ? "none" : limitations)",
            "diet: \(diet)",
            "trains \(profile.daysPerWeek) days a week",
            "sleep: \(sleep)",
        ]
        if let plan {
            parts.append("plan in the app: \(plan.name) (\(plan.level.label)), week \(week)")
        }
        return parts.joined(separator: "; ") + ". Keep exercises safe for my limitations."
    }
}

/// The coach writes a little markdown: **bold**, "#" headings and "* " / "- " bullets.
enum CoachText {
    private static let heading = try! NSRegularExpression(pattern: #"(?m)^\s*#+\s*"#)
    private static let bullet = try! NSRegularExpression(pattern: #"(?m)^\s*[*-] "#)

    /// For copying, sharing and reading aloud.
    static func plain(_ raw: String) -> String {
        var text = raw.replacingOccurrences(of: "**", with: "")
        for regex in [heading, bullet] {
            text = regex.stringByReplacingMatches(in: text, range: NSRange(text.startIndex..., in: text), withTemplate: "")
        }
        return text
    }

    /// Headings and **bold** parts in bold, bullets as "•".
    static func formatted(_ raw: String, size: CGFloat) -> AttributedString {
        var result = AttributedString()
        let lines = raw.trimmingCharacters(in: .whitespacesAndNewlines).components(separatedBy: "\n")
        for (index, original) in lines.enumerated() {
            if index > 0 { result += AttributedString("\n") }
            let trimmed = original.drop(while: { $0 == " " || $0 == "\t" })
            let isHeading = trimmed.hasPrefix("#")
            var line = isHeading ? String(trimmed.drop(while: { $0 == "#" }).drop(while: { $0 == " " })) : original
            line = line.replacingOccurrences(of: #"^(\s*)[*-] "#, with: "$1• ", options: .regularExpression)
            for (i, part) in line.components(separatedBy: "**").enumerated() {
                var piece = AttributedString(part)
                if i % 2 == 1 || isHeading {
                    piece.font = AppFont.font(size, .bold)
                }
                result += piece
            }
        }
        return result
    }
}
