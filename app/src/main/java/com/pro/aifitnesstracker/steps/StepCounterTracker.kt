package com.pro.aifitnesstracker.steps

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

data class StepCounterUiState(
    val steps: Int = 0,
    val goal: Int = StepPreferences.DEFAULT_GOAL,
    val isTracking: Boolean = false,
    val sensorAvailable: Boolean = true
) {
    val progress: Float
        get() = if (goal <= 0) 0f else (steps.toFloat() / goal).coerceIn(0f, 1f)

    val calories: Int
        get() = StepMath.calories(steps)

    val distanceKm: Float
        get() = StepMath.distanceKm(steps)

    val activeMinutes: Int
        get() = (steps / 100f).roundToInt()
}

/** One place for step conversions so the tracker and the goal screen always agree. */
object StepMath {
    /**
     * Average adult walking stride is ~0.75 m, so 6,000 steps ≈ 4.5 km
     * (the commonly quoted range is 4.3–4.6 km).
     */
    const val KM_PER_STEP = 0.00075f
    /** Rough walking burn of ~0.04 kcal per step (≈ 240 kcal for 6,000 steps). */
    const val KCAL_PER_STEP = 0.04f

    fun distanceKm(steps: Int): Float = steps * KM_PER_STEP
    fun calories(steps: Int): Int = (steps * KCAL_PER_STEP).roundToInt()
}

object StepCounterTracker {
    private val _state = MutableStateFlow(StepCounterUiState())
    val state: StateFlow<StepCounterUiState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val prefs = StepPreferences(context.applicationContext)
        _state.value = StepCounterUiState(
            steps = prefs.getSteps(),
            goal = prefs.getGoal(),
            isTracking = prefs.isTrackingEnabled()
        )
        initialized = true
    }

    fun updateSteps(steps: Int) {
        _state.value = _state.value.copy(steps = steps.coerceAtLeast(0))
    }

    fun updateGoal(context: Context, goal: Int) {
        val prefs = StepPreferences(context.applicationContext)
        prefs.setGoal(goal)
        _state.value = _state.value.copy(goal = prefs.getGoal())
        if (_state.value.isTracking) {
            // Refresh notification with new goal context
            start(context.applicationContext)
        }
    }

    fun setSensorAvailable(available: Boolean) {
        _state.value = _state.value.copy(sensorAvailable = available)
    }

    fun setTracking(tracking: Boolean) {
        _state.value = _state.value.copy(isTracking = tracking)
    }

    /** Step counting needs the "physical activity" permission on Android 10+. */
    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) ==
            PackageManager.PERMISSION_GRANTED

    fun start(context: Context) {
        val app = context.applicationContext
        init(app)
        // Without the permission Android 14+ refuses the step service outright, so it is not
        // started at all (the user may have switched the permission off in system settings).
        if (!hasPermission(app)) {
            setTracking(false)
            return
        }
        StepPreferences(app).setTrackingEnabled(true)
        setTracking(true)
        val intent = Intent(app, StepCounterService::class.java).apply {
            action = StepCounterService.ACTION_START
        }
        // Not allowed while the app is in the background: tracking resumes on the next open.
        try {
            ContextCompat.startForegroundService(app, intent)
        } catch (_: Exception) {
            setTracking(false)
        }
    }

    fun stop(context: Context) {
        val app = context.applicationContext
        StepPreferences(app).setTrackingEnabled(false)
        setTracking(false)
        val intent = Intent(app, StepCounterService::class.java).apply {
            action = StepCounterService.ACTION_STOP
        }
        // Fails when the app is in the background and the service is not running: then
        // there is nothing to stop.
        runCatching { app.startService(intent) }
    }

    fun ensureRunningIfEnabled(context: Context) {
        init(context)
        if (StepPreferences(context.applicationContext).isTrackingEnabled()) {
            start(context)
        }
    }
}
