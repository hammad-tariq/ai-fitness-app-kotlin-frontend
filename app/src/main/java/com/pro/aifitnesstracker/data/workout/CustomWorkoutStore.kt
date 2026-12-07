package com.pro.aifitnesstracker.data.workout

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A training plan the user built on the "Create your own" screens. */
data class CustomWorkout(
    val id: String,
    val name: String,
    val exerciseIds: List<String>
)

/** Keeps the user's own training plans in SharedPreferences. */
object CustomWorkoutStore {
    private const val Prefs = "custom_workouts"
    private const val KeyItems = "items"

    fun load(context: Context): List<CustomWorkout> {
        val raw = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
            .getString(KeyItems, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { i ->
                val obj = array.getJSONObject(i)
                val ids = obj.getJSONArray("exercises")
                CustomWorkout(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    exerciseIds = List(ids.length()) { ids.getString(it) }
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Inserts [workout], or replaces the saved one with the same id. Returns the new list. */
    fun save(context: Context, workout: CustomWorkout): List<CustomWorkout> {
        val current = load(context)
        val updated = if (current.any { it.id == workout.id }) {
            current.map { if (it.id == workout.id) workout else it }
        } else {
            current + workout
        }
        write(context, updated)
        return updated
    }

    fun delete(context: Context, id: String): List<CustomWorkout> {
        val updated = load(context).filterNot { it.id == id }
        write(context, updated)
        return updated
    }

    private fun write(context: Context, items: List<CustomWorkout>) {
        val array = JSONArray()
        items.forEach { w ->
            array.put(
                JSONObject()
                    .put("id", w.id)
                    .put("name", w.name)
                    .put("exercises", JSONArray(w.exerciseIds))
            )
        }
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
            .edit()
            .putString(KeyItems, array.toString())
            .apply()
    }
}
