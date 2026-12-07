package com.pro.aifitnesstracker.data.workout

import com.pro.aifitnesstracker.data.ApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** A demo video uploaded for an exercise in the admin panel (any focus category). */
data class ExerciseVideo(
    val name: String,
    val focus: String,
    val videoUrl: String,
    val thumbnailUrl: String?
)

/**
 * Exercise demo videos from `/api/exercises`. The list is fetched once per app run and
 * matched to the app's built-in exercises by name, so "Push ups" on the server plays for
 * the app's "Push-ups" and "Plank" for "Planks", whatever category it was uploaded under.
 */
object ExerciseVideoRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val mutex = Mutex()
    private var byName: Map<String, ExerciseVideo>? = null

    /** The video for an exercise called [exerciseName], or null when none was uploaded. */
    suspend fun videoFor(exerciseName: String): ExerciseVideo? =
        load()[normalize(exerciseName)]

    /** Videos for [exerciseNames], in order, skipping exercises without one. */
    suspend fun videosFor(exerciseNames: List<String>): List<ExerciseVideo> {
        val all = load()
        return exerciseNames.mapNotNull { all[normalize(it)] }.distinctBy { it.videoUrl }
    }

    private suspend fun load(): Map<String, ExerciseVideo> = mutex.withLock {
        byName?.let { return it }
        val loaded = runCatching { fetchAll() }.getOrNull() ?: return emptyMap()
        // Several entries can share a name (e.g. "Push Ups" under Chest without a video):
        // only entries with a video are kept, the first one wins.
        val map = loaded.groupBy { normalize(it.name) }.mapValues { it.value.first() }
        byName = map
        map
    }

    private suspend fun fetchAll(): List<ExerciseVideo> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${ApiConfig.BASE_URL}/api/exercises?limit=500")
            .header("X-API-Key", ApiConfig.API_KEY)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("Exercises request failed (${response.code})")
            val items = JSONObject(raw).optJSONArray("items") ?: return@use emptyList()
            (0 until items.length()).mapNotNull { i ->
                val item = items.optJSONObject(i) ?: return@mapNotNull null
                val video = item.optNullableString("video_url") ?: return@mapNotNull null
                ExerciseVideo(
                    name = item.optString("name"),
                    focus = item.optString("focus"),
                    videoUrl = video,
                    thumbnailUrl = item.optNullableString("thumbnail_url")
                )
            }
        }
    }

    /** "Push-ups", "Push ups" and "push up" all become "pushup". */
    private fun normalize(name: String): String =
        name.lowercase().filter { it.isLetterOrDigit() }.removeSuffix("s")

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key)) null else optString(key).trim().ifBlank { null }
}
