package com.pro.aifitnesstracker.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pro.aifitnesstracker.data.ClientIdStore
import com.pro.aifitnesstracker.data.sleep.SleepApi
import com.pro.aifitnesstracker.data.sleep.SleepOverview
import com.pro.aifitnesstracker.data.workout.WorkoutLog
import com.pro.aifitnesstracker.data.workout.WorkoutLogStore
import com.pro.aifitnesstracker.util.ServerTime
import com.pro.aifitnesstracker.util.rethrowIfCancellation
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** This week's workouts (Monday first), read from the workout log on the phone. */
internal data class WeekActivitySummary(
    val minutesPerDay: List<Int>,
    val activeMinutes: Int,
    val kcal: Int
)

internal fun weekActivity(
    logs: List<WorkoutLog>,
    now: Calendar = Calendar.getInstance()
): WeekActivitySummary {
    val monday = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, -((get(Calendar.DAY_OF_WEEK) + 5) % 7))
    }
    val bounds = (0..7).map { day ->
        (monday.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, day) }.timeInMillis
    }
    val days = (0 until 7).map { d -> logs.filter { it.startedAtMillis in bounds[d] until bounds[d + 1] } }
    val week = days.flatten()
    return WeekActivitySummary(
        minutesPerDay = days.map { day -> day.sumOf { it.activeSeconds } / 60 },
        activeMinutes = week.sumOf { it.activeSeconds } / 60,
        kcal = week.sumOf { it.kcal }
    )
}

/** Re-reads the workout log each time the screen is shown or the app comes back. */
@Composable
internal fun rememberWeekActivity(): WeekActivitySummary {
    val context = LocalContext.current
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    return remember(resumes) { weekActivity(WorkoutLogStore.all(context)) }
}

/** What the Home sleep card shows. */
internal data class SleepCardSummary(
    val hasRecords: Boolean,
    val lastDurationMinutes: Int?,
    /** True when the latest sleep ended in the last 20 hours. */
    val lastWasLastNight: Boolean,
    val lastSleepDate: String?,
    /** Hours slept on each day of this week's chart. */
    val hoursPerDay: List<Double>
)

internal fun SleepOverview.toCardSummary(nowMillis: Long = System.currentTimeMillis()): SleepCardSummary {
    val latest = recentLogs.maxByOrNull {
        ServerTime.parse(it.wakeAt) ?: Long.MIN_VALUE
    }
    val wokeAt = latest?.let { ServerTime.parse(it.wakeAt) }
    return SleepCardSummary(
        hasRecords = hasRecords,
        lastDurationMinutes = latest?.durationMinutes,
        lastWasLastNight = wokeAt != null && nowMillis - wokeAt in 0..TimeUnit.HOURS.toMillis(20),
        lastSleepDate = latest?.sleepDate,
        hoursPerDay = chart.map { it.hours }
    )
}

/** Last answer, so the card doesn't flash empty every time Home is shown. */
private object SleepCardCache {
    @Volatile
    var value: SleepCardSummary? = null
}

/** Sleep lives on the server; fetched when the screen is shown or the app comes back. Null until known. */
@Composable
internal fun rememberSleepCard(): SleepCardSummary? {
    val context = LocalContext.current
    var summary by remember { mutableStateOf(SleepCardCache.value) }
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    LaunchedEffect(resumes) {
        if (resumes == 0) return@LaunchedEffect
        try {
            val loaded = SleepApi().getOverview(ClientIdStore.getOrCreate(context)).toCardSummary()
            SleepCardCache.value = loaded
            summary = loaded
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            // Keep showing the last known values; the Sleep screen reports errors.
        }
    }
    return summary
}
