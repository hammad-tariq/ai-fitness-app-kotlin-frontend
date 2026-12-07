package com.pro.aifitnesstracker.data.weight

import android.content.Context
import com.pro.aifitnesstracker.ui.screens.WeightLogEntry
import com.pro.aifitnesstracker.ui.screens.WeightTrackerState
import org.json.JSONArray
import org.json.JSONObject

/** Keeps the weight tracker (current weight, target and logs) on the phone between app runs. */
object WeightStore {
    private const val PREFS = "weight_tracker"
    private const val KEY_STATE = "state"

    fun load(context: Context): WeightTrackerState {
        val raw = prefs(context).getString(KEY_STATE, null) ?: return WeightTrackerState()
        return runCatching {
            val json = JSONObject(raw)
            val logs = json.optJSONArray("logs") ?: JSONArray()
            WeightTrackerState(
                currentWeightKg = json.optFloatOrNull("current"),
                targetWeightKg = json.optFloatOrNull("target"),
                logs = (0 until logs.length()).mapNotNull { i ->
                    val entry = logs.optJSONObject(i) ?: return@mapNotNull null
                    val kg = entry.optFloatOrNull("kg") ?: return@mapNotNull null
                    val at = entry.optLong("at", 0L)
                    WeightLogEntry(id = entry.optLong("id", at), weightKg = kg, loggedAtMillis = at)
                }.sortedByDescending { it.loggedAtMillis }
            )
        }.getOrDefault(WeightTrackerState())
    }

    fun save(context: Context, state: WeightTrackerState) {
        val json = JSONObject().apply {
            state.currentWeightKg?.let { put("current", it.toDouble()) }
            state.targetWeightKg?.let { put("target", it.toDouble()) }
            put(
                "logs",
                JSONArray().apply {
                    state.logs.forEach { log ->
                        put(
                            JSONObject()
                                .put("id", log.id)
                                .put("kg", log.weightKg.toDouble())
                                .put("at", log.loggedAtMillis)
                        )
                    }
                }
            )
        }
        prefs(context).edit().putString(KEY_STATE, json.toString()).apply()
    }

    private fun JSONObject.optFloatOrNull(key: String): Float? {
        if (!has(key) || isNull(key)) return null
        return optDouble(key).takeUnless { it.isNaN() }?.toFloat()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
