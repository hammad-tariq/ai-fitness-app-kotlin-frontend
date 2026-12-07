package com.pro.aifitnesstracker.data.coach

data class CoachSuggestion(
    val id: String,
    val label: String,
    val prompt: String
)

data class CoachHome(
    val greeting: String,
    val suggestionsTitle: String,
    val suggestions: List<CoachSuggestion>,
    val inputPlaceholder: String?
)

enum class CoachFeedback(val apiValue: String) {
    Up("up"),
    Down("down");

    companion object {
        fun fromApi(value: String?): CoachFeedback? = entries.firstOrNull { it.apiValue == value }
    }
}

data class CoachMessage(
    val id: Int,
    val isUser: Boolean,
    val content: String,
    val feedback: CoachFeedback?,
    val refused: Boolean
)

data class CoachChatResult(
    val conversationId: Int,
    val userMessage: CoachMessage,
    val assistantMessage: CoachMessage
)

data class CoachConversationSummary(
    val id: Int,
    val title: String,
    val preview: String?,
    val updatedAt: String
)

data class CoachConversation(
    val id: Int,
    val title: String,
    val shareText: String,
    val messages: List<CoachMessage>
)
