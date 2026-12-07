package com.pro.aifitnesstracker.data.sleep

data class SleepOverview(
    val hasRecords: Boolean,
    val weekTotal: SleepWeekTotal,
    val sleepScore: Int?,
    val chart: List<SleepChartPoint>,
    val settings: SleepSettings,
    val recentLogs: List<SleepLog>
)

data class SleepWeekTotal(
    val hours: Int,
    val minutes: Int,
    val totalMinutes: Int,
    val display: String
)

data class SleepChartPoint(
    val date: String,
    val weekday: String,
    val hours: Double,
    val minutes: Int
)

data class SleepSettings(
    val bedTime: String,
    val alarmTime: String,
    val repeat: String,
    val weekdays: List<Int>,
    val soundId: String,
    val soundTitle: String
)

data class SleepLog(
    val id: Int,
    val sleepDate: String,
    val bedAt: String,
    val wakeAt: String,
    val durationMinutes: Int,
    val durationDisplay: String,
    val qualityLabel: String?
)

data class SleepSound(
    val id: String,
    val title: String,
    val durationSeconds: Int,
    val durationDisplay: String
)

data class SleepSession(
    val id: Int,
    val status: String,
    val startedAt: String,
    val endedAt: String?,
    val durationSeconds: Int?,
    val durationDisplay: String?,
    val quality: String?,
    val qualityLabel: String?,
    val logId: Int?
)
