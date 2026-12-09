package com.pro.aifitnesstracker.ui.screens

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

/**
 * Keeps the weight tracker (current and target weight, logged weights) on the device, so
 * it is still there after the app is closed. Before this, it lived only in memory.
 */
internal object WeightStore {
    private const val TAG = "WeightStore"
    private const val PrefsName = "weight_tracker"
    private const val KeyState = "state"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PrefsName, Context.MODE_PRIVATE)

    fun load(context: Context): WeightTrackerState {
        val raw = prefs(context).getString(KeyState, null) ?: return WeightTrackerState()
        return try {
            val json = JSONObject(raw)
            val logs = json.optJSONArray("logs")?.let { array ->
                (0 until array.length()).mapNotNull { i ->
                    val log = array.optJSONObject(i) ?: return@mapNotNull null
                    WeightLogEntry(
                        id = log.optLong("id"),
                        weightKg = log.optDouble("kg").toFloat(),
                        loggedAtMillis = log.optLong("at")
                    ).takeIf { !it.weightKg.isNaN() }
                }
            }.orEmpty()
            WeightTrackerState(
                currentWeightKg = json.optFloatOrNull("current"),
                targetWeightKg = json.optFloatOrNull("target"),
                logs = logs.sortedByDescending { it.loggedAtMillis }
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the saved weight tracker", e)
            WeightTrackerState()
        }
    }

    /** Writes in the background ([android.content.SharedPreferences.Editor.apply]). */
    fun save(context: Context, state: WeightTrackerState) {
        val json = JSONObject().apply {
            state.currentWeightKg?.let { put("current", it.toDouble()) }
            state.targetWeightKg?.let { put("target", it.toDouble()) }
            put("logs", JSONArray().apply {
                state.logs.forEach { log ->
                    put(JSONObject().apply {
                        put("id", log.id)
                        put("kg", log.weightKg.toDouble())
                        put("at", log.loggedAtMillis)
                    })
                }
            })
        }
        prefs(context).edit { putString(KeyState, json.toString()) }
    }

    private fun JSONObject.optFloatOrNull(name: String): Float? =
        if (isNull(name)) null else optDouble(name).takeIf { !it.isNaN() }?.toFloat()
}
