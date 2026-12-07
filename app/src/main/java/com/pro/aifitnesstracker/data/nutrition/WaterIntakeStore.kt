package com.pro.aifitnesstracker.data.nutrition

import android.content.Context
import kotlin.math.ceil

/** Water tracking preferences. */
data class WaterSettings(
    val servingMl: Int = WaterIntakeStore.DEFAULT_SERVING_ML,
    val goalMl: Int = WaterIntakeStore.DEFAULT_GOAL_ML,
    val remindersOn: Boolean = false
) {
    /** Number of servings needed to reach the goal. */
    val goalServings: Int get() = ceil(goalMl.toDouble() / servingMl).toInt().coerceAtLeast(1)
}

/** Local water tracking: per-day intake in ml (keyed by yyyy-MM-dd) plus [WaterSettings]. */
object WaterIntakeStore {
    const val DEFAULT_SERVING_ML = 250
    const val DEFAULT_GOAL_ML = 2250
    const val MIN_SERVING_ML = 50
    const val MAX_SERVING_ML = 2000
    const val MIN_GOAL_ML = 250
    const val MAX_GOAL_ML = 10_000
    private const val MAX_DAY_ML = 20_000
    private const val PREFS = "water_intake"
    private const val KEY_SERVING = "setting_serving_ml"
    private const val KEY_GOAL = "setting_goal_ml"
    private const val KEY_REMINDERS = "setting_reminders"
    /** Older builds stored a glass count (250 ml each) under the bare date key. */
    private const val LEGACY_GLASS_ML = 250

    fun intakeMl(context: Context, apiDate: String): Int {
        val prefs = prefs(context)
        return when {
            prefs.contains(mlKey(apiDate)) -> prefs.getInt(mlKey(apiDate), 0)
            prefs.contains(apiDate) -> prefs.getInt(apiDate, 0) * LEGACY_GLASS_ML
            else -> 0
        }
    }

    fun setIntakeMl(context: Context, apiDate: String, ml: Int): Int {
        val value = ml.coerceIn(0, MAX_DAY_ML)
        prefs(context).edit().putInt(mlKey(apiDate), value).remove(apiDate).apply()
        return value
    }

    fun settings(context: Context): WaterSettings {
        val prefs = prefs(context)
        return WaterSettings(
            servingMl = prefs.getInt(KEY_SERVING, DEFAULT_SERVING_ML),
            goalMl = prefs.getInt(KEY_GOAL, DEFAULT_GOAL_ML),
            remindersOn = prefs.getBoolean(KEY_REMINDERS, false)
        )
    }

    fun saveSettings(context: Context, settings: WaterSettings): WaterSettings {
        val clean = settings.copy(
            servingMl = settings.servingMl.coerceIn(MIN_SERVING_ML, MAX_SERVING_ML),
            goalMl = settings.goalMl.coerceIn(MIN_GOAL_ML, MAX_GOAL_ML)
        )
        prefs(context).edit()
            .putInt(KEY_SERVING, clean.servingMl)
            .putInt(KEY_GOAL, clean.goalMl)
            .putBoolean(KEY_REMINDERS, clean.remindersOn)
            .apply()
        return clean
    }

    private fun mlKey(apiDate: String) = "ml_$apiDate"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
