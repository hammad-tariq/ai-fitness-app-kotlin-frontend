import Foundation
import Observation

/// The open AI Coach chat, kept outside the screen so the conversation is still there after
/// the user switches tabs or opens another page. The conversation id is also saved, so the
/// chat is reloaded from the server after an app restart. A reply that is in flight when the
/// user leaves the tab still lands in `messages`. Used from the main thread only; its tasks
/// run on the main actor.
@Observable
final class CoachSession {
    static let shared = CoachSession()

    /// Placeholder id of the user's message until the server has stored it.
    static let pendingUserId = -1
    private static let conversationKey = "coach_conversation_id"

    var messages: [CoachMessage] = []
    var home: CoachHome?
    var input = ""
    private(set) var sending = false
    private(set) var loadingConversation = false
    /// Message whose reply is being regenerated.
    private(set) var busyMessageId: Int?
    /// Set when something failed; the screen shows it and clears it.
    var notice: String?

    private(set) var conversationId: Int?

    @ObservationIgnored private let api = CoachApi()
    @ObservationIgnored private var sendTask: Task<Void, Never>?
    @ObservationIgnored private var loadTask: Task<Void, Never>?
    /// Bumped for every send and every cancel; a finished send only changes state if it is still the latest.
    @ObservationIgnored private var sendGeneration = 0

    private init() {
        conversationId = UserDefaults.standard.object(forKey: Self.conversationKey) as? Int
    }

    /// Sets and saves the open conversation.
    private func setConversation(_ id: Int?) {
        conversationId = id
        if let id {
            UserDefaults.standard.set(id, forKey: Self.conversationKey)
        } else {
            UserDefaults.standard.removeObject(forKey: Self.conversationKey)
        }
    }

    /// Loads the greeting and, after a restart, the saved conversation.
    func start(clientId: String) {
        if home == nil {
            Task { @MainActor in
                // The screen has its own greeting when this fails.
                if let loaded = try? await api.getHome(clientId: clientId) { home = loaded }
            }
        }
        loadConversationIfNeeded(clientId: clientId)
    }

    private func loadConversationIfNeeded(clientId: String) {
        guard let id = conversationId, messages.isEmpty, !loadingConversation else { return }
        loadingConversation = true
        loadTask = Task { @MainActor in
            do {
                let conversation = try await api.getConversation(clientId: clientId, conversationId: id)
                // A cancelled load belongs to a chat the user has left.
                guard !Task.isCancelled else { return }
                if conversationId == id && messages.isEmpty {
                    messages = conversation.messages
                }
            } catch {
                guard !Task.isCancelled else { return }
                if !error.isCancellation { notice = ApiError.message(for: error) }
            }
            loadingConversation = false
        }
    }

    func send(_ text: String, suggestion: CoachSuggestion? = nil, clientId: String, profileSummary: String?) {
        let message = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !message.isEmpty, !sending else { return }
        input = ""
        sending = true
        messages.append(CoachMessage(id: Self.pendingUserId, isUser: true, content: suggestion?.label ?? message, feedback: nil, refused: false))
        sendGeneration += 1
        let generation = sendGeneration
        let conversation = conversationId
        sendTask = Task { @MainActor in
            do {
                let result = try await api.chat(
                    clientId: clientId,
                    message: message,
                    conversationId: conversation,
                    suggestionId: suggestion?.id,
                    profileSummary: profileSummary
                )
                guard generation == sendGeneration else { return }
                setConversation(result.conversationId)
                messages.removeAll { $0.id == Self.pendingUserId && $0.isUser }
                messages.append(result.userMessage)
                messages.append(result.assistantMessage)
            } catch {
                guard generation == sendGeneration, !error.isCancellation else { return }
                messages.removeAll { $0.id == Self.pendingUserId && $0.isUser }
                input = message
                notice = ApiError.message(for: error)
            }
            if generation == sendGeneration {
                sending = false
                sendTask = nil
            }
        }
    }

    func regenerate(_ message: CoachMessage, clientId: String) {
        guard busyMessageId == nil else { return }
        busyMessageId = message.id
        Task { @MainActor in
            defer { busyMessageId = nil }
            do {
                replace(try await api.regenerate(clientId: clientId, messageId: message.id))
            } catch {
                if !error.isCancellation { notice = ApiError.message(for: error) }
            }
        }
    }

    func feedback(_ message: CoachMessage, value: CoachFeedback, clientId: String) {
        guard message.feedback != value else { return }
        var updated = message
        updated.feedback = value
        replace(updated)
        Task { @MainActor in
            do {
                replace(try await api.sendFeedback(clientId: clientId, messageId: message.id, feedback: value))
            } catch {
                replace(message)
                if !error.isCancellation { notice = ApiError.message(for: error) }
            }
        }
    }

    func startNewChat() {
        cancelPending()
        setConversation(nil)
        messages = []
        input = ""
    }

    /// Opens a conversation from Recent Chat.
    func open(_ id: Int, clientId: String) {
        guard id != conversationId else { return }
        cancelPending()
        messages = []
        setConversation(id)
        loadConversationIfNeeded(clientId: clientId)
    }

    /// After a conversation was deleted in Recent Chat.
    func deleted(_ id: Int) {
        if id == conversationId { startNewChat() }
    }

    /// Drops a reply still on its way, so it can't land in the chat opened next.
    private func cancelPending() {
        sendGeneration += 1
        sendTask?.cancel()
        sendTask = nil
        loadTask?.cancel()
        loadTask = nil
        loadingConversation = false
        sending = false
    }

    private func replace(_ updated: CoachMessage) {
        if let index = messages.firstIndex(where: { $0.id == updated.id && !$0.isUser }) {
            messages[index] = updated
        }
    }
}
