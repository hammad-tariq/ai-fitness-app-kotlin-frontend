package com.pro.aifitnesstracker.data.coach

import com.pro.aifitnesstracker.data.ApiConfig
import com.pro.aifitnesstracker.data.ApiHttp
import com.pro.aifitnesstracker.data.optStringOrNull
import com.pro.aifitnesstracker.data.parseApiError
import com.pro.aifitnesstracker.data.urlEncode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class CoachApi(
    private val client: OkHttpClient = ApiHttp.client(readTimeoutSeconds = 90)
) {
    suspend fun getHome(clientId: String): CoachHome = withContext(Dispatchers.IO) {
        val request = baseRequest("${ApiConfig.BASE_URL}/api/ai-coach/home", clientId).get().build()
        execute(request) { raw ->
            val json = JSONObject(raw)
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
    }

    /** Sends a message; pass [conversationId] = null to start a new conversation. */
    suspend fun chat(
        clientId: String,
        message: String,
        conversationId: Int?,
        suggestionId: String? = null
    ): CoachChatResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("message", message)
            conversationId?.let { put("conversation_id", it) }
            suggestionId?.let { put("suggestion_id", it) }
        }
        val request = baseRequest("${ApiConfig.BASE_URL}/api/ai-coach/chat", clientId)
            .post(payload.toString().toRequestBody(ApiHttp.JsonMediaType))
            .build()
        execute(request) { raw ->
            val json = JSONObject(raw)
            CoachChatResult(
                conversationId = json.getInt("conversation_id"),
                userMessage = parseMessage(json.getJSONObject("user_message")),
                assistantMessage = parseMessage(json.getJSONObject("assistant_message"))
            )
        }
    }

    suspend fun regenerate(clientId: String, messageId: Int): CoachMessage =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().put("client_id", clientId)
            val request = baseRequest(
                "${ApiConfig.BASE_URL}/api/ai-coach/messages/$messageId/regenerate",
                clientId
            ).post(payload.toString().toRequestBody(ApiHttp.JsonMediaType)).build()
            execute(request) { parseMessage(JSONObject(it)) }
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
        val request = baseRequest(
            "${ApiConfig.BASE_URL}/api/ai-coach/messages/$messageId/feedback",
            clientId
        ).post(payload.toString().toRequestBody(ApiHttp.JsonMediaType)).build()
        execute(request) { parseMessage(JSONObject(it)) }
    }

    suspend fun listConversations(clientId: String): List<CoachConversationSummary> =
        withContext(Dispatchers.IO) {
            val url = "${ApiConfig.BASE_URL}/api/ai-coach/conversations" +
                "?client_id=${urlEncode(clientId)}&limit=50"
            execute(baseRequest(url, clientId).get().build()) { raw ->
                val items = JSONObject(raw).optJSONArray("items") ?: JSONArray()
                (0 until items.length()).mapNotNull { i ->
                    val c = items.optJSONObject(i) ?: return@mapNotNull null
                    CoachConversationSummary(
                        id = c.getInt("id"),
                        title = c.optString("title", ""),
                        preview = c.optStringOrNull("preview"),
                        updatedAt = c.optString("updated_at", "")
                    )
                }
            }
        }

    suspend fun getConversation(clientId: String, conversationId: Int): CoachConversation =
        withContext(Dispatchers.IO) {
            val url = "${ApiConfig.BASE_URL}/api/ai-coach/conversations/$conversationId" +
                "?client_id=${urlEncode(clientId)}"
            execute(baseRequest(url, clientId).get().build()) { raw ->
                val json = JSONObject(raw)
                val list = json.optJSONArray("messages") ?: JSONArray()
                CoachConversation(
                    id = json.getInt("id"),
                    title = json.optString("title", ""),
                    shareText = json.optString("share_text", ""),
                    messages = (0 until list.length()).mapNotNull { i ->
                        list.optJSONObject(i)?.let(::parseMessage)
                    }
                )
            }
        }

    suspend fun deleteConversation(clientId: String, conversationId: Int): Unit =
        withContext(Dispatchers.IO) {
            val url = "${ApiConfig.BASE_URL}/api/ai-coach/conversations/$conversationId" +
                "?client_id=${urlEncode(clientId)}"
            execute(baseRequest(url, clientId).delete().build()) { }
        }

    private fun parseMessage(json: JSONObject): CoachMessage = CoachMessage(
        id = json.getInt("id"),
        isUser = json.optString("role") == "user",
        content = json.optString("content", ""),
        feedback = CoachFeedback.fromApi(json.optStringOrNull("feedback")),
        refused = json.optBoolean("refused", false)
    )

    private fun baseRequest(url: String, clientId: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("X-Client-Id", clientId)
            .header("Content-Type", "application/json")

    private inline fun <T> execute(request: Request, parse: (String) -> T): T =
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(parseApiError(raw, response.code))
            }
            parse(raw)
        }

}
