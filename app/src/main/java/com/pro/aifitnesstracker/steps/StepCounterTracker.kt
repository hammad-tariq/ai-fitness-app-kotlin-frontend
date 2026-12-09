package com.pro.aifitnesstracker.steps

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
        _state.update { it.copy(steps = steps.coerceAtLeast(0)) }
    }

    fun updateGoal(context: Context, goal: Int) {
        val prefs = StepPreferences(context.applicationContext)
        prefs.setGoal(goal)
        _state.update { it.copy(goal = prefs.getGoal()) }
        if (_state.value.isTracking) {
            // Refresh notification with new goal context
            start(context.applicationContext)
        }
    }

    fun setSensorAvailable(available: Boolean) {
        _state.update { it.copy(sensorAvailable = available) }
    }

    fun setTracking(tracking: Boolean) {
        _state.update { it.copy(isTracking = tracking) }
    }

    /** Starts the counting service; call it while the app is on screen. */
    fun start(context: Context) {
        val app = context.applicationContext
        init(app)
        // Without the permission the service could not go foreground and the app would crash.
        if (!StepCounterService.hasActivityRecognitionPermission(app)) {
            setTracking(false)
            return
        }
        val intent = Intent(app, StepCounterService::class.java).apply {
            action = StepCounterService.ACTION_START
        }
        try {
            ContextCompat.startForegroundService(app, intent)
        } catch (e: IllegalStateException) {
            // Android 12+ refuses foreground starts while the app is in the background.
            Log.w("StepCounterTracker", "Step counting could not start now", e)
            return
        }
        StepPreferences(app).setTrackingEnabled(true)
        setTracking(true)
    }

    fun stop(context: Context) {
        val app = context.applicationContext
        StepPreferences(app).setTrackingEnabled(false)
        setTracking(false)
        // stopService (unlike startService) is allowed from the background and never starts it.
        app.stopService(Intent(app, StepCounterService::class.java))
    }

    fun ensureRunningIfEnabled(context: Context) {
        init(context)
        if (StepPreferences(context.applicationContext).isTrackingEnabled()) {
            start(context)
        }
    }
}
