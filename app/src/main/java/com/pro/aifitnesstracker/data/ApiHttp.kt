package com.pro.aifitnesstracker.data

import com.pro.aifitnesstracker.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * The one HTTP client of the app. Every API class shares it, so they also share one
 * connection pool and thread pool instead of each opening its own connections.
 */
internal object ApiHttp {
    val JsonMediaType: MediaType = "application/json; charset=utf-8".toMediaType()

    private val apiHost: String? = ApiConfig.BASE_URL.toHttpUrlOrNull()?.host

    /** Built on first use (off the main thread, inside the first request), not at app start. */
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                // The key only ever goes to our own API host, never to another server.
                if (request.url.host == apiHost) {
                    chain.proceed(request.newBuilder().header("X-API-Key", ApiConfig.API_KEY).build())
                } else {
                    chain.proceed(request.newBuilder().removeHeader("X-API-Key").build())
                }
            }
            .apply {
                // Request logs contain client ids, so they are for debug builds only.
                if (BuildConfig.DEBUG) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
                    )
                }
            }
            .build()
    }

    /** Same client and connection pool, with a longer wait for slow (AI) answers. */
    fun client(readTimeoutSeconds: Long): OkHttpClient =
        client.newBuilder().readTimeout(readTimeoutSeconds, TimeUnit.SECONDS).build()
}

/** The message to show for a failed request: the server's own text when it sent one. */
internal fun parseApiError(raw: String, code: Int): String {
    val fallback = "Request failed ($code)"
    if (raw.isBlank()) return fallback
    return try {
        val json = JSONObject(raw)
        val message = when {
            json.has("detail") -> when (val detail = json.get("detail")) {
                is JSONArray -> detail.optJSONObject(0)?.optString("msg") ?: detail.toString()
                else -> detail.toString()
            }
            json.has("message") -> json.optString("message")
            else -> ""
        }
        message.ifBlank { fallback }
    } catch (_: Exception) {
        // Not JSON (e.g. an HTML error page from a proxy): never show that to the user.
        fallback
    }
}

internal fun urlEncode(value: String): String =
    java.net.URLEncoder.encode(value, Charsets.UTF_8.name())

internal fun JSONObject.optStringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key, "").trim().ifBlank { null }
}
