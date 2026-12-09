package com.pro.aifitnesstracker

import android.app.Application
import android.content.Context
import android.os.StrictMode
import com.pro.aifitnesstracker.util.AppScope
import kotlinx.coroutines.launch

class FitnessApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) enableStrictMode()
        preloadPreferences()
    }

    /**
     * Debug builds log (but don't crash on) disk or network work on the main thread and
     * leaked closeables, so new ANR risks show up in Logcat under "StrictMode".
     */
    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()
                .build()
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedRegistrationObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build()
        )
    }

    /**
     * The first read of a SharedPreferences file loads it from disk. Loading the app's
     * files here, off the main thread, means screens read them from memory instead.
     */
    private fun preloadPreferences() {
        val app = applicationContext
        AppScope.io.launch {
            PreferenceFiles.forEach { app.getSharedPreferences(it, Context.MODE_PRIVATE).all }
        }
    }

    private companion object {
        val PreferenceFiles = listOf(
            "workout_plan",
            "step_counter_prefs",
            "fitness_client_prefs",
            "coach_session_prefs",
            "water_intake",
            "weight_tracker",
            "workout_settings",
            "workout_log",
            "custom_workouts",
            "sleep_tracking",
            "sleep_alarm"
        )
    }
}
