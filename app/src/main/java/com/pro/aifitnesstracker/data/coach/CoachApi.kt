package com.pro.aifitnesstracker.data.coach

import com.pro.aifitnesstracker.data.network.Http
import com.pro.aifitnesstracker.data.network.apiRequest
import com.pro.aifitnesstracker.data.network.encode
import com.pro.aifitnesstracker.data.network.optStringOrNull
import com.pro.aifitnesstracker.data.network.sendForBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

class CoachApi(
    private val client: OkHttpClient = Http.slowClient
) {
    suspend fun getHome(clientId: String): CoachHome = withContext(Dispatchers.IO) {
        val json = JSONObject(execute(apiRequest("/api/ai-coach/home", clientId).get().build()))
        val list = json.optJSONArray("suggestions") ?: JSONArray()
        CoachHome(
            greeting = json.optString("greeting", ""),
            suggestionsTitle = json.optString("suggestions_title", ""),
            suggestions = (0 until list.length()).mapNotNull { i ->
                val s = list.optJSONObject(i) ?: return@mapNotNull null
                CoachSuggestion(
                    id = s.optString("id", ""),
                    label = s.optString("label", ""),
                    prompt = s.optString("prompt", s.optString("label", ""))
                )
            },
            inputPlaceholder = json.optStringOrNull("input_placeholder")
        )
    }

    /**
     * Sends a message; pass [conversationId] = null to start a new conversation. With
     * [profileSummary] the message carries a [CoachProfileNote] for the coach.
     */
    suspend fun chat(
        clientId: String,
        message: String,
        conversationId: Int?,
        suggestionId: String? = null,
        profileSummary: String? = null
    ): CoachChatResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("message", profileSummary?.let { CoachProfileNote.attach(message, it) } ?: message)
            conversationId?.let { put("conversation_id", it) }
            suggestionId?.let { put("suggestion_id", it) }
        }
        // The coach can then talk about "today", "tonight" and so on in the user's own time.
        val request = apiRequest("/api/ai-coach/chat", clientId)
            .header("X-Timezone", TimeZone.getDefault().id)
            .post(payload.toString().toRequestBody(Http.JsonMediaType))
            .build()
        val json = JSONObject(execute(request))
        CoachChatResult(
            conversationId = json.getInt("conversation_id"),
            userMessage = parseMessage(json.getJSONObject("user_message")),
            assistantMessage = parseMessage(json.getJSONObject("assistant_message"))
        )
    }

    suspend fun regenerate(clientId: String, messageId: Int): CoachMessage =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().put("client_id", clientId)
            parseMessage(JSONObject(execute(post("/api/ai-coach/messages/$messageId/regenerate", clientId, payload))))
        }

    suspend fun sendFeedback(
        clientId: String,
        messageId: Int,
        feedback: CoachFeedback
    ): CoachMessage = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("feedback", feedback.apiValue)
        }
        parseMessage(JSONObject(execute(post("/api/ai-coach/messages/$messageId/feedback", clientId, payload))))
    }

    suspend fun listConversations(clientId: String): List<CoachConversationSummary> =
        withContext(Dispatchers.IO) {
            val path = "/api/ai-coach/conversations?client_id=${encode(clientId)}&limit=50"
            val items = JSONObject(execute(apiRequest(path, clientId).get().build())).optJSONArray("items")
                ?: JSONArray()
            (0 until items.length()).mapNotNull { i ->
                val c = items.optJSONObject(i) ?: return@mapNotNull null
                CoachConversationSummary(
                    id = c.getInt("id"),
                    title = CoachProfileNote.strip(c.optString("title", "")),
                    preview = c.optStringOrNull("preview")?.let(CoachProfileNote::strip),
                    updatedAt = c.optString("updated_at", "")
                )
            }
        }

    suspend fun getConversation(clientId: String, conversationId: Int): CoachConversation =
        withContext(Dispatchers.IO) {
            val path = "/api/ai-coach/conversations/$conversationId?client_id=${encode(clientId)}"
            val json = JSONObject(execute(apiRequest(path, clientId).get().build()))
            val list = json.optJSONArray("messages") ?: JSONArray()
            CoachConversation(
                id = json.getInt("id"),
                title = CoachProfileNote.strip(json.optString("title", "")),
                shareText = CoachProfileNote.strip(json.optString("share_text", "")),
                messages = (0 until list.length()).mapNotNull { i ->
                    list.optJSONObject(i)?.let(::parseMessage)
                }
            )
        }

    suspend fun deleteConversation(clientId: String, conversationId: Int) {
        val path = "/api/ai-coach/conversations/$conversationId?client_id=${encode(clientId)}"
        execute(apiRequest(path, clientId).delete().build())
    }

    private fun parseMessage(json: JSONObject): CoachMessage = CoachMessage(
        id = json.getInt("id"),
        isUser = json.optString("role") == "user",
        content = CoachProfileNote.strip(json.optString("content", "")),
        feedback = CoachFeedback.fromApi(json.optStringOrNull("feedback")),
        refused = json.optBoolean("refused", false)
    )

    private fun post(path: String, clientId: String, payload: JSONObject): Request =
        apiRequest(path, clientId)
            .post(payload.toString().toRequestBody(Http.JsonMediaType))
            .build()

    private suspend fun execute(request: Request): String = client.sendForBody(request)
}
