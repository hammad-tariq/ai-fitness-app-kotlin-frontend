package com.pro.aifitnesstracker.data.workout

import android.content.Context

/** Options on the "Workout Setting" screen. */
data class WorkoutSettings(
    val muted: Boolean = false,
    /** Volume for beeps and voice, 0f..1f. */
    val volume: Float = 0.75f,
    /** Voice announces each exercise and counts down the last seconds. */
    val autoCounting: Boolean = false,
    /** Rest between sets, 0 = no rest. */
    val restSeconds: Int = 15,
    /** "Ready to go" countdown before the workout starts. */
    val countdownSeconds: Int = 10
)

object WorkoutSettingsStore {
    private const val Prefs = "workout_settings"

    fun load(context: Context): WorkoutSettings {
        val p = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        val d = WorkoutSettings()
        return WorkoutSettings(
            muted = p.getBoolean("muted", d.muted),
            volume = p.getFloat("volume", d.volume),
            autoCounting = p.getBoolean("auto_counting", d.autoCounting),
            restSeconds = p.getInt("rest_seconds", d.restSeconds),
            countdownSeconds = p.getInt("countdown_seconds", d.countdownSeconds)
        )
    }

    fun save(context: Context, settings: WorkoutSettings): WorkoutSettings {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit()
            .putBoolean("muted", settings.muted)
            .putFloat("volume", settings.volume)
            .putBoolean("auto_counting", settings.autoCounting)
            .putInt("rest_seconds", settings.restSeconds)
            .putInt("countdown_seconds", settings.countdownSeconds)
            .apply()
        return settings
    }
}
