package com.pro.aifitnesstracker.data.coach

import com.pro.aifitnesstracker.data.ApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class CoachApi(
    private val client: OkHttpClient = defaultClient()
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
            .post(payload.toString().toRequestBody(JsonMediaType))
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
            ).post(payload.toString().toRequestBody(JsonMediaType)).build()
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
        ).post(payload.toString().toRequestBody(JsonMediaType)).build()
        execute(request) { parseMessage(JSONObject(it)) }
    }

    suspend fun listConversations(clientId: String): List<CoachConversationSummary> =
        withContext(Dispatchers.IO) {
            val url = "${ApiConfig.BASE_URL}/api/ai-coach/conversations" +
                "?client_id=${encode(clientId)}&limit=50"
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
                "?client_id=${encode(clientId)}"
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
                "?client_id=${encode(clientId)}"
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
            .header("X-API-Key", ApiConfig.API_KEY)
            .header("X-Client-Id", clientId)
            .header("Content-Type", "application/json")

    private inline fun <T> execute(request: Request, parse: (String) -> T): T =
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(parseErrorMessage(raw, response.code))
            }
            parse(raw)
        }

    private fun parseErrorMessage(raw: String, code: Int): String {
        if (raw.isBlank()) return "Request failed ($code)"
        return try {
            val json = JSONObject(raw)
            when {
                json.has("detail") -> when (val detail = json.get("detail")) {
                    is JSONArray -> detail.optJSONObject(0)?.optString("msg") ?: detail.toString()
                    else -> detail.toString()
                }
                json.has("message") -> json.getString("message")
                else -> raw
            }
        } catch (_: Exception) {
            raw
        }
    }

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, "").trim().ifBlank { null }
    }

    companion object {
        private val JsonMediaType = "application/json; charset=utf-8".toMediaType()

        private fun defaultClient(): OkHttpClient {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
            return OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                // AI replies can take a while.
                .readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()
        }
    }
}
