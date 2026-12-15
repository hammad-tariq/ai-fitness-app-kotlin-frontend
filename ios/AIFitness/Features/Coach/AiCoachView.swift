import SwiftUI

/// Accent of the coach module: the app's action blue.
private let coachAccent = AppColor.actionBlue
private let coachBubbleBg = Color(hex: 0xE6EFFE)
private let greetingBg = Color(hex: 0xEDEDEF)
private let hintColor = Color(hex: 0x9E9EA3)
private let bodyText = Color(hex: 0x3F3F46)
let coachScreenGradient = LinearGradient(colors: [.white, Color(hex: 0xF3F1FE)], startPoint: .top, endPoint: .bottom)

/// AI Coach tab: the greeting and suggestions until the first message is sent, then the chat.
/// The open conversation survives tab switches (see `CoachSession`).
struct AiCoachView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router

    @State private var speaker = CoachSpeaker()
    @State private var voice = CoachVoiceInput()
    @State private var share: SharePayload?
    @State private var toast: String?

    private var session: CoachSession { CoachSession.shared }

    var body: some View {
        VStack(spacing: 0) {
            header
            ZStack {
                if session.loadingConversation {
                    ProgressView().tint(coachAccent)
                } else if session.messages.isEmpty {
                    CoachWelcome(home: session.home, enabled: !session.sending) { suggestion in
                        send(suggestion.prompt, suggestion: suggestion)
                    }
                } else {
                    chat
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)

            CoachInputBar(
                text: Binding(get: { session.input }, set: { session.input = $0 }),
                placeholder: session.home?.inputPlaceholder ?? "Generate workout plan…",
                sending: session.sending,
                listening: voice.listening,
                onMic: toggleVoice,
                onSend: { send(session.input) }
            )
        }
        .background(coachScreenGradient.ignoresSafeArea())
        .onAppear { session.start(clientId: model.clientId) }
        .onDisappear {
            speaker.stop()
            voice.stop()
        }
        .onChange(of: session.notice) { _, notice in
            guard let notice else { return }
            toast = notice
            session.notice = nil
        }
        .overlay(alignment: .bottom) { ToastView(text: $toast).padding(.bottom, 70) }
        .shareSheet($share)
    }

    private var header: some View {
        HStack(spacing: 0) {
            Image("ai_fitness_icon")
                .resizable()
                .frame(width: 36, height: 36)
                .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                .accessibilityHidden(true)
            Text("AI Coach")
                .appFont(20, .bold)
                .foregroundStyle(AppColor.titleDark)
                .padding(.leading, 10)
                .accessibilityAddTraits(.isHeader)
            Spacer()
            if let id = session.conversationId {
                HeaderIconButton(icon: "ic_share", label: "Share chat") { shareConversation(id) }
            }
            if !session.messages.isEmpty {
                HeaderIconButton(icon: "ic_add_chat", label: "New chat") {
                    speaker.stop()
                    session.startNewChat()
                }
            }
            HeaderIconButton(icon: "ic_history", label: "Recent Chat") { router.push(.coachHistory) }
        }
        .padding(.leading, 20)
        .padding(.trailing, 12)
        .padding(.top, 10)
        .padding(.bottom, 6)
    }

    private var chat: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 20) {
                    ForEach(session.messages, id: \.listKey) { message in
                        if message.isUser {
                            UserBubble(text: message.content)
                        } else {
                            CoachBubble(
                                message: message,
                                busy: session.busyMessageId == message.id,
                                speaking: speaker.speakingId == message.id,
                                onRegenerate: {
                                    speaker.stop()
                                    session.regenerate(message, clientId: model.clientId)
                                },
                                onFeedback: { session.feedback(message, value: $0, clientId: model.clientId) },
                                onCopy: {
                                    UIPasteboard.general.string = CoachText.plain(message.content)
                                    toast = "Copied"
                                },
                                onSpeak: {
                                    if speaker.speakingId == message.id {
                                        speaker.stop()
                                    } else {
                                        speaker.speak(id: message.id, text: CoachText.plain(message.content))
                                    }
                                }
                            )
                        }
                    }
                    if session.sending {
                        TypingBubble().id("typing")
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 16)
            }
            .defaultScrollAnchor(.bottom)
            .scrollDismissesKeyboard(.interactively)
            .onChange(of: session.messages.count) { scrollToEnd(proxy) }
            .onChange(of: session.sending) { scrollToEnd(proxy) }
        }
    }

    private func scrollToEnd(_ proxy: ScrollViewProxy) {
        let target = session.sending ? "typing" : session.messages.last?.listKey
        guard let target else { return }
        withAnimation { proxy.scrollTo(target, anchor: .bottom) }
    }

    private func send(_ text: String, suggestion: CoachSuggestion? = nil) {
        voice.stop()
        // Every message tells the coach who it's talking to (goal, limitations, plan).
        let summary = CoachProfileNote.summary(profile: model.profile, plan: model.plan, week: model.weekNumber)
        session.send(text, suggestion: suggestion, clientId: model.clientId, profileSummary: summary)
    }

    private func toggleVoice() {
        if voice.listening {
            voice.stop()
            return
        }
        speaker.stop()
        let typed = session.input.trimmingCharacters(in: .whitespaces)
        Task {
            do {
                try await voice.start { heard in
                    session.input = typed.isEmpty ? heard : "\(typed) \(heard)"
                }
            } catch let failure as CoachVoiceInput.Failure where failure == .denied {
                toast = "Allow the microphone and speech recognition in Settings to talk to the coach."
            } catch {
                toast = "Voice input isn't available on this device"
            }
        }
    }

    private func shareConversation(_ id: Int) {
        Task {
            do {
                let shared = try await CoachApi().shareText(clientId: model.clientId, conversationId: id)
                share = SharePayload(text: shared.text, subject: shared.title)
            } catch {
                if !error.isCancellation { toast = ApiError.message(for: error) }
            }
        }
    }
}

// MARK: - Pieces

private struct HeaderIconButton: View {
    let icon: String
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            AppIcon(name: icon, size: 24, color: AppColor.titleDark)
                .frame(width: 40, height: 40)
                .contentShape(Circle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

private struct CoachWelcome: View {
    let home: CoachHome?
    let enabled: Bool
    let onSuggestion: (CoachSuggestion) -> Void

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                Image("ai_chat_boat")
                    .resizable()
                    .scaledToFit()
                    .frame(width: 180, height: 180)
                    .padding(.top, 24)
                    .accessibilityHidden(true)
                HStack(spacing: 10) {
                    AppIcon(name: "ic_sparkle", size: 20, color: coachAccent)
                    Text(greeting)
                        .appFont(15)
                        .foregroundStyle(bodyText)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 14)
                .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(greetingBg))
                .padding(.top, 20)

                let suggestions = home?.suggestions ?? []
                if !suggestions.isEmpty {
                    VStack(alignment: .leading, spacing: 14) {
                        HStack(spacing: 8) {
                            AppIcon(name: "ic_sparkle", size: 20, color: coachAccent)
                            Text(suggestionsTitle)
                                .appFont(16)
                                .foregroundStyle(bodyText)
                        }
                        .padding(.horizontal, 16)
                        // Two rows that scroll sideways together, as in the design.
                        ScrollView(.horizontal, showsIndicators: false) {
                            VStack(alignment: .leading, spacing: 10) {
                                ForEach(0..<2, id: \.self) { row in
                                    HStack(spacing: 10) {
                                        ForEach(suggestions.indices.filter { $0 % 2 == row }, id: \.self) { index in
                                            SuggestionChip(label: suggestions[index].label, enabled: enabled) {
                                                onSuggestion(suggestions[index])
                                            }
                                        }
                                    }
                                }
                            }
                            .padding(.horizontal, 16)
                        }
                    }
                    .padding(.vertical, 16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(Color.white))
                    .padding(.top, 16)
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 16)
        }
        .scrollDismissesKeyboard(.interactively)
    }

    private var greeting: String {
        let text = home?.greeting ?? ""
        return text.isEmpty ? "Hey there! 👋 I'm Coach. What fitness goal are we working on today?" : text
    }

    private var suggestionsTitle: String {
        let text = home?.suggestionsTitle ?? ""
        return text.isEmpty ? "I suggest you workout Plan" : text
    }
}

private struct SuggestionChip: View {
    let label: String
    let enabled: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(label)
                .appFont(14)
                .foregroundStyle(bodyText)
                .lineLimit(1)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .overlay(Capsule().stroke(coachAccent, lineWidth: 1))
                .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}

private struct UserBubble: View {
    let text: String

    var body: some View {
        HStack {
            Spacer(minLength: 60)
            ZStack(alignment: .topLeading) {
                Text(text)
                    .appFont(16)
                    .foregroundStyle(.white)
                    .textSelection(.enabled)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 14)
                    .background(
                        UnevenRoundedRectangle(
                            topLeadingRadius: 20,
                            bottomLeadingRadius: 20,
                            bottomTrailingRadius: 20,
                            topTrailingRadius: 6,
                            style: .continuous
                        )
                        .fill(coachAccent)
                    )
                    .padding(.top, 18)
                Image("ai_chat_boat")
                    .resizable()
                    .scaledToFit()
                    .frame(width: 36, height: 36)
                    .offset(x: -8)
                    .accessibilityHidden(true)
            }
            .frame(maxWidth: 260, alignment: .trailing)
        }
    }
}

private struct CoachBubble: View {
    let message: CoachMessage
    let busy: Bool
    let speaking: Bool
    let onRegenerate: () -> Void
    let onFeedback: (CoachFeedback) -> Void
    let onCopy: () -> Void
    let onSpeak: () -> Void

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 10) {
                if busy {
                    ProgressView().tint(coachAccent).padding(.vertical, 8)
                } else {
                    Text(CoachText.formatted(message.content, size: 16))
                        .appFont(16)
                        .foregroundStyle(AppColor.titleDark)
                        .textSelection(.enabled)
                }
                HStack(spacing: 6) {
                    BubbleAction(icon: "ic_refresh", label: "Regenerate", enabled: !busy, action: onRegenerate)
                    BubbleAction(
                        icon: message.feedback == .up ? "ic_thumb_up_filled" : "ic_thumb_up_outline",
                        label: "Good response"
                    ) { onFeedback(.up) }
                    BubbleAction(
                        icon: message.feedback == .down ? "ic_thumb_up_filled" : "ic_thumb_up_outline",
                        label: "Bad response",
                        rotation: 180
                    ) { onFeedback(.down) }
                    BubbleAction(icon: "ic_copy", label: "Copy", action: onCopy)
                    BubbleAction(icon: speaking ? "ic_stop" : "ic_speaker", label: "Read aloud", action: onSpeak)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 14)
            .padding(.bottom, 10)
            .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(coachBubbleBg))
            Spacer(minLength: 40)
        }
    }
}

private struct BubbleAction: View {
    let icon: String
    let label: String
    var enabled = true
    var rotation: Double = 0
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            AppIcon(name: icon, size: 20, color: coachAccent)
                .rotationEffect(.degrees(rotation))
                .frame(width: 34, height: 34)
                .contentShape(Circle())
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
        .accessibilityLabel(label)
    }
}

private struct TypingBubble: View {
    var body: some View {
        HStack(spacing: 10) {
            ProgressView().tint(coachAccent).controlSize(.small)
            Text("Coach is typing…")
                .appFont(15)
                .foregroundStyle(Color(hex: 0x52525B))
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 14)
        .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(coachBubbleBg))
    }
}

private struct CoachInputBar: View {
    @Binding var text: String
    let placeholder: String
    let sending: Bool
    let listening: Bool
    let onMic: () -> Void
    let onSend: () -> Void

    var body: some View {
        let canSend = !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && !sending
        HStack(spacing: 10) {
            HStack(spacing: 0) {
                TextField("", text: $text, prompt: Text(placeholder).foregroundStyle(hintColor), axis: .vertical)
                    .appFont(16)
                    .foregroundStyle(AppColor.titleDark)
                    .tint(coachAccent)
                    .lineLimit(1...4)
                    .padding(.vertical, 14)
                Button(action: onMic) {
                    AppIcon(name: listening ? "ic_stop" : "ic_mic", size: 20, color: listening ? AppColor.errorRed : coachAccent)
                        .frame(width: 36, height: 36)
                        .contentShape(Circle())
                }
                .buttonStyle(.plain)
                .disabled(sending)
                .accessibilityLabel(listening ? "Stop voice input" : "Voice input")
            }
            .padding(.leading, 16)
            .padding(.trailing, 6)
            .background(
                RoundedRectangle(cornerRadius: 24, style: .continuous)
                    .fill(Color.white)
                    .shadow(color: .black.opacity(0.1), radius: 8, y: 2)
            )
            Button(action: onSend) {
                ZStack {
                    Circle().fill(canSend ? coachAccent : coachAccent.opacity(0.5))
                    if sending {
                        ProgressView().tint(.white)
                    } else {
                        AppIcon(name: "ic_send", size: 20, color: .white)
                    }
                }
                .frame(width: 46, height: 46)
            }
            .buttonStyle(.plain)
            .disabled(!canSend)
            .accessibilityLabel("Send")
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 12)
    }
}

// MARK: - Recent Chat

/// The user's past conversations: open, share or delete one.
struct CoachHistoryView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router

    @State private var items: [CoachConversationSummary] = []
    @State private var loading = true
    @State private var pendingDelete: CoachConversationSummary?
    @State private var share: SharePayload?
    @State private var toast: String?

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                ScanBackButton { router.pop() }
                Text("Recent Chat")
                    .appFont(18, .bold)
                    .foregroundStyle(AppColor.titleDark)
                    .accessibilityAddTraits(.isHeader)
                Spacer()
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 10)

            if loading && items.isEmpty {
                ProgressView().tint(coachAccent).frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if items.isEmpty {
                Text("No conversations yet")
                    .appFont(15)
                    .foregroundStyle(hintColor)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ScrollView {
                    LazyVStack(spacing: 12) {
                        ForEach(items) { item in
                            RecentChatCard(
                                item: item,
                                active: item.id == CoachSession.shared.conversationId,
                                onOpen: { open(item.id) },
                                onShare: { shareConversation(item.id) },
                                onDelete: { pendingDelete = item }
                            )
                        }
                    }
                    .padding(20)
                }
                .refreshable { await load() }
            }
        }
        .background(coachScreenGradient.ignoresSafeArea())
        .task { await load() }
        .alert(
            "Delete chat",
            isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } }),
            presenting: pendingDelete
        ) { item in
            Button("Delete", role: .destructive) { delete(item) }
            Button("Cancel", role: .cancel) {}
        } message: { _ in
            Text("Are you sure you want to delete this conversation?")
        }
        .overlay(alignment: .bottom) { ToastView(text: $toast) }
        .shareSheet($share)
    }

    private func load() async {
        loading = true
        defer { loading = false }
        do {
            items = try await CoachApi().listConversations(clientId: model.clientId)
        } catch {
            if !error.isCancellation { toast = ApiError.message(for: error) }
        }
    }

    private func open(_ id: Int) {
        CoachSession.shared.open(id, clientId: model.clientId)
        router.pop()
    }

    private func delete(_ item: CoachConversationSummary) {
        Task {
            do {
                try await CoachApi().deleteConversation(clientId: model.clientId, conversationId: item.id)
                items.removeAll { $0.id == item.id }
                CoachSession.shared.deleted(item.id)
            } catch {
                if !error.isCancellation { toast = ApiError.message(for: error) }
            }
        }
    }

    private func shareConversation(_ id: Int) {
        Task {
            do {
                let shared = try await CoachApi().shareText(clientId: model.clientId, conversationId: id)
                share = SharePayload(text: shared.text, subject: shared.title)
            } catch {
                if !error.isCancellation { toast = ApiError.message(for: error) }
            }
        }
    }
}

/// One conversation: title, first line of the reply, and a ⋮ menu.
private struct RecentChatCard: View {
    let item: CoachConversationSummary
    let active: Bool
    let onOpen: () -> Void
    let onShare: () -> Void
    let onDelete: () -> Void

    var body: some View {
        HStack(spacing: 0) {
            Button(action: onOpen) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(item.title)
                        .appFont(16, .bold)
                        .foregroundStyle(AppColor.titleDark)
                        .lineLimit(1)
                    if let preview = item.preview {
                        Text(preview)
                            .appFont(12)
                            .foregroundStyle(hintColor)
                            .lineLimit(1)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.vertical, 16)
                .padding(.leading, 14)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            Menu {
                Button(action: onOpen) { Label("Preview", image: "ic_eye") }
                Button(action: onShare) { Label("Share", image: "ic_share") }
                Button(role: .destructive, action: onDelete) { Label("Delete", image: "ic_trash") }
            } label: {
                AppIcon(name: "ic_more_vert", size: 20, color: AppColor.titleDark)
                    .frame(width: 40, height: 40)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel("Chat options")
            .padding(.trailing, 4)
        }
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(Color.white)
                .shadow(color: .black.opacity(0.08), radius: 4, y: 2)
        )
        .overlay {
            if active {
                RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(coachAccent, lineWidth: 1)
            }
        }
    }
}
