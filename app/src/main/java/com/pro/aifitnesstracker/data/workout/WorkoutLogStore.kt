package com.pro.aifitnesstracker.data.workout

import android.content.Context
import com.pro.aifitnesstracker.util.AppScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * One workout the user started, saved as they go so a half-finished workout still shows
 * where they stopped (exercise, set) and how much is left.
 */
data class WorkoutLog(
    /** When the workout was started; also its id. */
    val startedAtMillis: Long,
    val title: String,
    val exerciseCount: Int,
    val sets: Int,
    /** Sets finished so far, out of [totalSteps] (= exercises x sets). */
    val doneSteps: Int,
    val totalSteps: Int,
    /** Exercise the user was on when they last left (or the last one, when finished). */
    val currentExercise: String,
    /** 1-based set of [currentExercise]. */
    val currentSet: Int,
    /** 1-based position of [currentExercise] in the workout. */
    val currentExerciseNumber: Int,
    val activeSeconds: Int,
    val kcal: Int,
    val completed: Boolean
) {
    val progress: Float get() = if (totalSteps <= 0) 0f else doneSteps.toFloat() / totalSteps
    val remainingSteps: Int get() = (totalSteps - doneSteps).coerceAtLeast(0)
}

object WorkoutLogStore {
    private const val PREFS = "workout_log"
    private const val KEY = "logs"
    private val KeepFor = TimeUnit.DAYS.toMillis(60)

    /** Newest first. */
    fun all(context: Context): List<WorkoutLog> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.toLog() }
        }.getOrDefault(emptyList()).sortedByDescending { it.startedAtMillis }
    }

    fun since(context: Context, fromMillis: Long): List<WorkoutLog> =
        all(context).filter { it.startedAtMillis >= fromMillis }

    /**
     * Inserts or replaces the log with the same [WorkoutLog.startedAtMillis]. The workout
     * player saves on every set, so this runs off the main thread, one save at a time in order.
     */
    fun save(context: Context, log: WorkoutLog) {
        val app = context.applicationContext
        AppScope.io.launch(AppScope.serialIo) { write(app, log) }
    }

    private fun write(context: Context, log: WorkoutLog) {
        val cutoff = System.currentTimeMillis() - KeepFor
        val updated = (all(context).filter {
            it.startedAtMillis != log.startedAtMillis && it.startedAtMillis >= cutoff
        } + log).sortedByDescending { it.startedAtMillis }
        val array = JSONArray().apply { updated.forEach { put(it.toJson()) } }
        prefs(context).edit().putString(KEY, array.toString()).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun WorkoutLog.toJson() = JSONObject().apply {
        put("started", startedAtMillis)
        put("title", title)
        put("exercises", exerciseCount)
        put("sets", sets)
        put("done", doneSteps)
        put("total", totalSteps)
        put("current", currentExercise)
        put("currentSet", currentSet)
        put("currentNo", currentExerciseNumber)
        put("seconds", activeSeconds)
        put("kcal", kcal)
        put("completed", completed)
    }

    private fun JSONObject.toLog() = WorkoutLog(
        startedAtMillis = getLong("started"),
        title = optString("title"),
        exerciseCount = optInt("exercises"),
        sets = optInt("sets", 1),
        doneSteps = optInt("done"),
        totalSteps = optInt("total"),
        currentExercise = optString("current"),
        currentSet = optInt("currentSet", 1),
        currentExerciseNumber = optInt("currentNo", 1),
        activeSeconds = optInt("seconds"),
        kcal = optInt("kcal"),
        completed = optBoolean("completed")
    )
}
