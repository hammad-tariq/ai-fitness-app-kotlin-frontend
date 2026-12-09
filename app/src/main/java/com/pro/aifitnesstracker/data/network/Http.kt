package com.pro.aifitnesstracker.data.network

import com.pro.aifitnesstracker.BuildConfig
import com.pro.aifitnesstracker.data.ApiConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * One HTTP client for the whole app, so every screen reuses the same connections and TLS
 * sessions. Clients with other timeouts are made with [OkHttpClient.newBuilder], which
 * keeps sharing the connection pool and threads.
 */
object Http {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            // Upper bound for a whole request, however the time is spent.
            .callTimeout(90, TimeUnit.SECONDS)
            .apply {
                // Request lines include the client id, so they are only logged in debug builds.
                if (BuildConfig.DEBUG) {
                    addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
                }
            }
            .build()
    }

    /** AI replies can take a while. */
    val slowClient: OkHttpClient by lazy {
        client.newBuilder()
            .readTimeout(90, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    val JsonMediaType = "application/json; charset=utf-8".toMediaType()
}

/** Status code and body of a finished request. */
internal class HttpResponse(val code: Int, val body: String) {
    val isSuccessful: Boolean get() = code in 200..299
}

/**
 * Runs [request] without blocking a thread. Cancelling the coroutine (e.g. the user left
 * the screen) cancels the HTTP call too, instead of letting it run to the end.
 */
internal suspend fun OkHttpClient.send(request: Request): HttpResponse =
    suspendCancellableCoroutine { continuation ->
        val call = newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                // Read the body here, on OkHttp's thread, so a cancel also stops the download.
                val result = runCatching {
                    response.use { HttpResponse(it.code, it.body?.string().orEmpty()) }
                }
                continuation.resumeWith(result)
            }
        })
    }

/** Sends [request] and returns the body, throwing an [IOException] with the server's message on errors. */
internal suspend fun OkHttpClient.sendForBody(request: Request): String {
    val response = send(request)
    if (!response.isSuccessful) throw IOException(parseErrorMessage(response.body, response.code))
    return response.body
}

/** Request to the fitness API with the API key and, when given, the client id. */
internal fun apiRequest(pathAndQuery: String, clientId: String? = null): Request.Builder =
    Request.Builder()
        .url("${ApiConfig.BASE_URL}$pathAndQuery")
        .header("X-API-Key", ApiConfig.API_KEY)
        .apply { if (clientId != null) header("X-Client-Id", clientId) }

/** The API's error text (`detail` or `message`), or a generic message. */
internal fun parseErrorMessage(raw: String, code: Int): String {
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

internal fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

internal fun JSONObject.optStringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key, "").trim().ifBlank { null }
}

internal fun JSONObject.optDoubleOrNull(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    return optDouble(key).takeUnless { it.isNaN() }
}

internal fun JSONObject.optIntOrNull(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    return optInt(key)
}
