package com.pro.aifitnesstracker.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.ClientIdStore
import com.pro.aifitnesstracker.data.sleep.SleepApi
import com.pro.aifitnesstracker.data.sleep.SleepChartPoint
import com.pro.aifitnesstracker.data.sleep.SleepLog
import com.pro.aifitnesstracker.data.sleep.SleepOverview
import com.pro.aifitnesstracker.data.sleep.SleepSound
import com.pro.aifitnesstracker.ui.components.ChartRange
import com.pro.aifitnesstracker.ui.components.RangeDropdownPill
import com.pro.aifitnesstracker.data.sleep.SleepTrackingStore
import com.pro.aifitnesstracker.data.sleep.SleepAlarmScheduler
import com.pro.aifitnesstracker.ui.components.PrimaryButton
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.BackButtonBg
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.ui.theme.TextSecondary
import com.pro.aifitnesstracker.util.rethrowIfCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton

private val SleepPurple = ActionBlue
private val AnalyticsBg = Color(0xFFF1EDFF)
private val AnalyticsBorder = Color(0xFFD5CCFF)
private val BarLight = Color(0xFFC9BFFF)
private val BarDark = ActionBlue
private val TrendDown = Color(0xFFE55B5B)
private val TrendUp = Color(0xFF6DBF4A)
private val LogIconBg = Color(0xFFFFE4EC)

private enum class SleepDialog {
    None,
    BedTime,
    Alarm,
    Manual
}

@Composable
fun SleepTrackerScreen(
    onBack: () -> Unit,
    onViewAllLogs: () -> Unit = {},
    modifier: Modifier = Modifier,
    /** Shown as a tab inside Progress: no back header, and the range comes from the parent. */
    embedded: Boolean = false,
    rangeOverride: ChartRange? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = remember { SleepApi() }
    val clientId = remember { ClientIdStore.getOrCreate(context) }

    var overview by remember { mutableStateOf<SleepOverview?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }
    var dialog by remember { mutableStateOf(SleepDialog.None) }
    var sounds by remember { mutableStateOf<List<SleepSound>>(emptyList()) }
    var soundsLoading by remember { mutableStateOf(false) }
    var showTrackSleep by remember { mutableStateOf(false) }
    var showAllLogs by remember { mutableStateOf(false) }
    var rangeState by remember { mutableStateOf(ChartRange.Week) }
    val range = rangeOverride ?: rangeState
    /** Logs of the last 4 weeks, loaded when Month is picked (the overview only covers 7 days). */
    var monthLogs by remember { mutableStateOf<List<SleepLog>?>(null) }

    LaunchedEffect(range, refreshKey) {
        if (range != ChartRange.Month) return@LaunchedEffect
        try {
            monthLogs = api.listLogs(clientId)
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            Toast.makeText(
                context,
                e.message ?: context.getString(R.string.sleep_load_failed),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    if (showTrackSleep) {
        BackHandler { showTrackSleep = false }
        TrackSleepScreen(
            onBack = { showTrackSleep = false },
            onFinished = {
                showTrackSleep = false
                refreshKey++
            }
        )
        return
    }

    if (showAllLogs) {
        BackHandler { showAllLogs = false }
        SleepLogsScreen(
            onBack = { showAllLogs = false },
            onChanged = { refreshKey++ },
            modifier = modifier
        )
        return
    }

    fun loadSoundsIfNeeded() {
        if (sounds.isNotEmpty() || soundsLoading) return
        scope.launch {
            soundsLoading = true
            try {
                sounds = api.listSounds()
            } catch (e: Exception) {
                e.rethrowIfCancellation()
                // fallback handled in dialog
            } finally {
                soundsLoading = false
            }
        }
    }

    LaunchedEffect(refreshKey) {
        loading = true
        try {
            overview = api.getOverview(clientId)
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            Toast.makeText(
                context,
                e.message ?: context.getString(R.string.sleep_load_failed),
                Toast.LENGTH_LONG
            ).show()
        } finally {
            loading = false
        }
    }

    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        val previous = controller?.isAppearanceLightStatusBars ?: false
        controller?.isAppearanceLightStatusBars = true
        onDispose { controller?.isAppearanceLightStatusBars = previous }
    }

    // Re-read whenever we come back from the tracker or reload.
    val activeSleep = remember(showTrackSleep, refreshKey) { SleepTrackingStore.active(context) }

    val data = overview
    val settings = data?.settings
    val hasRecords = data?.hasRecords == true

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(Color(0xFFFCFCFF), Color(0xFFF4F2FE)))
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            if (!embedded) Spacer(Modifier.height(8.dp))
            SleepHeader(
                hasRecords = hasRecords,
                embedded = embedded,
                onBack = onBack,
                onEnterManually = { dialog = SleepDialog.Manual }
            )

            if (loading && data == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = SleepPurple)
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    Spacer(Modifier.height(16.dp))

                    activeSleep?.let { active ->
                        ActiveSleepBanner(
                            startedAtMillis = active.startedAtMillis,
                            onClick = { showTrackSleep = true }
                        )
                        Spacer(Modifier.height(16.dp))
                    }

                    if (hasRecords && data != null) {
                        val monthChart = remember(monthLogs) { monthLogs?.let(::buildMonthChart) }
                        SleepAnalyticsCard(
                            chart = if (range == ChartRange.Month) monthChart ?: emptyMonthChart() else data.chart,
                            avgDuration = if (range == ChartRange.Month) {
                                monthLogs?.let(::monthAverageDisplay) ?: "—"
                            } else {
                                averageDurationDisplay(data)
                            },
                            avgScore = data.sleepScore,
                            range = range,
                            onRangeChange = { rangeState = it },
                            showRangePill = rangeOverride == null
                        )
                    } else {
                        SleepEmptyAnalyticsCard(
                            onTrackSleep = { showTrackSleep = true },
                            onEnterManually = { dialog = SleepDialog.Manual }
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.set_sleep_timer),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = AssessmentTitleColor
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SleepTimerCard(
                            iconRes = R.drawable.bed_time,
                            label = stringResource(R.string.bed_time),
                            time = formatClockTime(settings?.bedTime ?: "22:00"),
                            onEdit = { dialog = SleepDialog.BedTime },
                            modifier = Modifier.weight(1f)
                        )
                        SleepTimerCard(
                            iconRes = R.drawable.alarm,
                            label = stringResource(R.string.alarm),
                            time = formatClockTime(settings?.alarmTime ?: "06:30"),
                            onEdit = {
                                loadSoundsIfNeeded()
                                dialog = SleepDialog.Alarm
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.sleep_log),
                            fontFamily = SourceSansPro,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = AssessmentTitleColor,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.view_all),
                            fontFamily = SourceSansPro,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = SleepPurple,
                            modifier = Modifier.clickable {
                                onViewAllLogs()
                                showAllLogs = true
                            }
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    val logs = data?.recentLogs.orEmpty()
                    if (logs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.no_record_found),
                                fontFamily = SourceSansPro,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = AssessmentTitleColor
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            logs.take(3).forEach { log ->
                                SleepLogCard(log = log)
                            }
                        }
                    }

                    if (hasRecords) {
                        Spacer(Modifier.height(20.dp))
                        PrimaryButton(
                            text = stringResource(R.string.track_sleep),
                            onClick = { showTrackSleep = true },
                            backgroundColor = SleepPurple,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        )
                    } else {
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }

        if (saving) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = SleepPurple)
            }
        }

        when (dialog) {
            SleepDialog.BedTime -> {
                BedTimePickerDialog(
                    title = stringResource(R.string.bed_time),
                    initialMinutes = parseHhMmToMinutes(settings?.bedTime ?: "22:00"),
                    onDismiss = { dialog = SleepDialog.None },
                    onSave = { minutes ->
                        scope.launch {
                            saving = true
                            try {
                                api.updateSettings(
                                    clientId = clientId,
                                    bedTime = minutesToHhMm(minutes),
                                    alarmTime = settings?.alarmTime ?: "06:30",
                                    repeat = settings?.repeat ?: "every_day",
                                    weekdays = settings?.weekdays.orEmpty(),
                                    soundId = settings?.soundId ?: "bright_sunrise"
                                )
                                dialog = SleepDialog.None
                                refreshKey++
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.sleep_saved),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } catch (e: Exception) {
                                e.rethrowIfCancellation()
                                Toast.makeText(
                                    context,
                                    e.message ?: context.getString(R.string.sleep_load_failed),
                                    Toast.LENGTH_LONG
                                ).show()
                            } finally {
                                saving = false
                            }
                        }
                    }
                )
            }

            SleepDialog.Alarm -> {
                SetAlarmDialog(
                    initialAlarmMinutes = parseHhMmToMinutes(settings?.alarmTime ?: "06:30"),
                    initialRepeat = settings?.repeat ?: "every_day",
                    initialWeekdays = settings?.weekdays.orEmpty(),
                    initialSoundId = settings?.soundId ?: "bright_sunrise",
                    initialSoundTitle = settings?.soundTitle.orEmpty().ifBlank { "Bright Sunrise" },
                    sounds = sounds,
                    soundsLoading = soundsLoading,
                    onDismiss = { dialog = SleepDialog.None },
                    onSave = { alarmMinutes, repeat, weekdays, soundId ->
                        // Ring on this phone first, so the alarm works even when the server
                        // can't be reached; the settings are then synced to the account.
                        SleepAlarmScheduler.save(context, alarmMinutes, repeat, weekdays)
                        dialog = SleepDialog.None
                        if (SleepAlarmScheduler.canRingOnTime(context)) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.sleep_alarm_set, minutesToDisplay(alarmMinutes)),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            // Android 12+: the user must allow "Alarms & reminders" for an on-time ring.
                            Toast.makeText(
                                context,
                                context.getString(R.string.sleep_alarm_allow_exact),
                                Toast.LENGTH_LONG
                            ).show()
                            SleepAlarmScheduler.exactAlarmSettingsIntent(context)?.let {
                                runCatching { context.startActivity(it) }
                            }
                        }
                        scope.launch {
                            saving = true
                            try {
                                api.updateSettings(
                                    clientId = clientId,
                                    bedTime = settings?.bedTime ?: "22:00",
                                    alarmTime = minutesToHhMm(alarmMinutes),
                                    repeat = repeat,
                                    weekdays = weekdays,
                                    soundId = soundId
                                )
                                refreshKey++
                            } catch (e: Exception) {
                                e.rethrowIfCancellation()
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.sleep_alarm_not_synced),
                                    Toast.LENGTH_LONG
                                ).show()
                            } finally {
                                saving = false
                            }
                        }
                    }
                )
            }

            SleepDialog.Manual -> {
                EnterManuallySleepDialog(
                    onDismiss = { dialog = SleepDialog.None },
                    onSave = { fellMinutes, wakeMinutes, dateMillis ->
                        var wakeDate = dateMillis
                        if (wakeMinutes <= fellMinutes) {
                            wakeDate += 24L * 60L * 60L * 1000L
                        }
                        // Caught here so the user gets a plain message, not the server's.
                        val wakeAt = startOfDayMillis(wakeDate) + wakeMinutes * 60_000L
                        if (wakeAt > System.currentTimeMillis()) {
                            Toast.makeText(context, context.getString(R.string.sleep_error_future), Toast.LENGTH_LONG).show()
                            return@EnterManuallySleepDialog
                        }
                        scope.launch {
                            saving = true
                            try {
                                api.createManualLog(
                                    clientId = clientId,
                                    bedAtIso = toIsoDateTime(dateMillis, fellMinutes),
                                    wakeAtIso = toIsoDateTime(wakeDate, wakeMinutes),
                                    sleepDate = formatDateApi(dateMillis)
                                )
                                dialog = SleepDialog.None
                                refreshKey++
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.sleep_saved),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } catch (e: Exception) {
                                e.rethrowIfCancellation()
                                Toast.makeText(
                                    context,
                                    sleepErrorMessage(context, e, R.string.sleep_save_failed),
                                    Toast.LENGTH_LONG
                                ).show()
                            } finally {
                                saving = false
                            }
                        }
                    }
                )
            }

            SleepDialog.None -> Unit
        }
    }
}

@Composable
private fun SleepHeader(
    hasRecords: Boolean,
    onBack: () -> Unit,
    onEnterManually: () -> Unit,
    embedded: Boolean = false
) {
    // Embedded in Progress there is no back/title; only the "Enter manually" action stays.
    if (embedded) {
        if (hasRecords) Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            EnterManuallyButton(onEnterManually)
        }
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BackButtonBg)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_back_chevron),
                contentDescription = stringResource(R.string.back),
                tint = AssessmentTitleColor,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.sleep_tracker),
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = AssessmentTitleColor,
            modifier = Modifier.weight(1f)
        )
        if (hasRecords) EnterManuallyButton(onEnterManually)
    }
}

@Composable
private fun EnterManuallyButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SleepPurple)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = stringResource(R.string.enter_manually_track),
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun SleepEmptyAnalyticsCard(
    onTrackSleep: () -> Unit,
    onEnterManually: () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, AnalyticsBorder, shape)
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(Color(0xFFF6F3FF), Color(0xFFEEE8FF)))
            )
            .padding(16.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .blur(10.dp)
        ) {
            val bars = floatArrayOf(0.35f, 0.55f, 0.45f, 0.8f, 0.5f, 0.7f, 0.4f)
            val gap = size.width / bars.size
            val stroke = 16.dp.toPx()
            bars.forEachIndexed { index, value ->
                val x = gap * index + gap / 2f
                drawLine(
                    color = if (index == 3 || index == 5) BarDark.copy(alpha = 0.55f)
                    else BarLight.copy(alpha = 0.7f),
                    start = Offset(x, size.height * 0.92f),
                    end = Offset(x, size.height * (1f - value)),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.no_record_found),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = AssessmentTitleColor,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.sleep_empty_subtitle),
                fontFamily = SourceSansPro,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = stringResource(R.string.track_sleep),
                onClick = onTrackSleep,
                backgroundColor = SleepPurple,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(0.88f)
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .height(52.dp)
                    .border(1.5.dp, SleepPurple, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .clickable(onClick = onEnterManually),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.enter_manually_track),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = SleepPurple
                )
            }
        }
    }
}

@Composable
private fun SleepAnalyticsCard(
    chart: List<SleepChartPoint>,
    avgDuration: String,
    avgScore: Int?,
    range: ChartRange,
    onRangeChange: (ChartRange) -> Unit,
    showRangePill: Boolean = true
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, AnalyticsBorder, shape)
            .clip(shape)
            .background(AnalyticsBg)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.your_analytics),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = AssessmentTitleColor,
                modifier = Modifier.weight(1f)
            )
            if (showRangePill) RangeDropdownPill(
                selected = range,
                onSelect = onRangeChange,
                background = SleepPurple,
                contentColor = Color.White,
                options = SleepRanges
            )
        }

        Spacer(Modifier.height(14.dp))
        SleepWeekChart(
            chart = chart,
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnalyticsMetricCard(
                label = stringResource(R.string.avg_duration),
                value = avgDuration,
                trendUp = false,
                trendText = null,
                modifier = Modifier.weight(1f)
            )
            AnalyticsMetricCard(
                label = stringResource(R.string.avg_score),
                value = avgScore?.toString() ?: "—",
                trendUp = true,
                trendText = null,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SleepWeekChart(
    chart: List<SleepChartPoint>,
    modifier: Modifier = Modifier
) {
    val days = remember(chart) { if (chart.any { it.weekday.length > 1 }) chart else normalizeWeekChart(chart) }
    val maxHours = days.maxOfOrNull { it.hours }?.coerceAtLeast(1.0) ?: 10.0
    val yMax = ((maxHours / 2.0).toInt() + 1) * 2.0
    val yLabels = listOf(0, (yMax / 2).roundToInt(), yMax.roundToInt())

    Row(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(end = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            yLabels.reversed().forEach { h ->
                Text(
                    text = "${h}h",
                    fontFamily = SourceSansPro,
                    fontSize = 10.sp,
                    color = TextSecondary
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val gap = size.width / days.size
                val barWidth = gap * 0.42f
                days.forEachIndexed { index, day ->
                    val fraction = (day.hours / yMax).coerceIn(0.0, 1.0).toFloat()
                    val barHeight = size.height * fraction
                    val left = gap * index + (gap - barWidth) / 2f
                    val top = size.height - barHeight
                    drawRoundRect(
                        color = if (index == 3 || index == 5) BarDark else BarLight,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight.coerceAtLeast(4.dp.toPx())),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                days.forEach { day ->
                    Text(
                        text = if (day.weekday.length > 1) day.weekday else day.weekday.take(1).uppercase(Locale.US),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = AssessmentTitleColor,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalyticsMetricCard(
    label: String,
    value: String,
    trendUp: Boolean,
    trendText: String?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontSize = 11.sp,
            color = TextSecondary
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = value,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = AssessmentTitleColor,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!trendText.isNullOrBlank()) {
                Icon(
                    painter = painterResource(
                        if (trendUp) R.drawable.ic_trend_up else R.drawable.ic_trend_down
                    ),
                    contentDescription = null,
                    tint = if (trendUp) TrendUp else TrendDown,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = trendText,
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = if (trendUp) TrendUp else TrendDown
                )
            }
        }
    }
}

@Composable
private fun SleepTimerCard(
    @androidx.annotation.DrawableRes iconRes: Int,
    label: String,
    time: String,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .shadow(8.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x10000000))
            .clip(shape)
            .background(Color.White)
            .padding(12.dp)
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
            contentScale = ContentScale.Fit
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontSize = 12.sp,
            color = TextSecondary
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = time,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AssessmentTitleColor,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                painter = painterResource(R.drawable.edit_button),
                contentDescription = stringResource(R.string.edit),
                tint = SleepPurple,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onEdit)
            )
        }
    }
}

@Composable
private fun SleepLogCard(log: SleepLog, onDelete: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x10000000))
            .clip(shape)
            .background(Color.White)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(LogIconBg),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.start_sleep),
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                contentScale = ContentScale.Fit
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatSleepDate(log.sleepDate),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = AssessmentTitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(
                    R.string.sleep_time_range,
                    formatIsoTime(log.bedAt),
                    formatIsoTime(log.wakeAt)
                ),
                fontFamily = SourceSansPro,
                fontSize = 12.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = log.durationDisplay.ifBlank { formatDuration(log.durationMinutes) },
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = AssessmentTitleColor
        )
        if (onDelete != null) {
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_trash),
                    contentDescription = stringResource(R.string.sleep_delete_entry),
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** "View All": every saved night, newest first, each with a delete button. */
@Composable
private fun SleepLogsScreen(
    onBack: () -> Unit,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = remember { SleepApi() }
    val clientId = remember { ClientIdStore.getOrCreate(context) }
    var logs by remember { mutableStateOf<List<SleepLog>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<SleepLog?>(null) }
    var deleting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            logs = api.listLogs(clientId)
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            failed = true
            Toast.makeText(context, sleepErrorMessage(context, e, R.string.sleep_load_failed), Toast.LENGTH_LONG).show()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFFFCFCFF), Color(0xFFF4F2FE))))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BackButtonBg)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back_chevron),
                        contentDescription = stringResource(R.string.back),
                        tint = AssessmentTitleColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.sleep_log),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = AssessmentTitleColor
                )
            }
            Spacer(Modifier.height(16.dp))
            val items = logs
            when {
                items == null && !failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = SleepPurple)
                }
                items.isNullOrEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.no_record_found),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = AssessmentTitleColor
                    )
                }
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp)
                ) {
                    items(items, key = { it.id }) { log ->
                        SleepLogCard(log = log, onDelete = { pendingDelete = log })
                    }
                }
            }
        }
        if (deleting) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = SleepPurple)
            }
        }
    }

    pendingDelete?.let { log ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = Color.White,
            // The theme's onSurface is white, which would hide the text on a white dialog.
            titleContentColor = AssessmentTitleColor,
            textContentColor = AssessmentTitleColor,
            title = {
                Text(stringResource(R.string.sleep_delete_entry), fontFamily = SourceSansPro, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    stringResource(R.string.sleep_delete_confirm, formatSleepDate(log.sleepDate)),
                    fontFamily = SourceSansPro
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        deleting = true
                        try {
                            api.deleteLog(clientId, log.id)
                            logs = logs?.filterNot { it.id == log.id }
                            onChanged()
                        } catch (e: Exception) {
                            e.rethrowIfCancellation()
                            Toast.makeText(
                                context,
                                sleepErrorMessage(context, e, R.string.sleep_delete_failed),
                                Toast.LENGTH_LONG
                            ).show()
                        } finally {
                            deleting = false
                        }
                    }
                }) {
                    Text(stringResource(R.string.delete), color = Color(0xFFEB5757), fontFamily = SourceSansPro)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.cancel), color = AssessmentTitleColor, fontFamily = SourceSansPro)
                }
            }
        )
    }
}

/** A plain message for a failed sleep request; the server's text names its fields. */
private fun sleepErrorMessage(context: Context, e: Exception, @StringRes fallback: Int): String = when {
    "future" in e.message.orEmpty().lowercase() -> context.getString(R.string.sleep_error_future)
    e is java.net.UnknownHostException || e is java.net.ConnectException ||
        e is java.net.SocketTimeoutException -> context.getString(R.string.sleep_error_offline)
    else -> context.getString(fallback)
}

private fun averageDurationDisplay(overview: SleepOverview): String {
    val points = overview.chart.filter { it.hours > 0 || it.minutes > 0 }
    if (points.isNotEmpty()) {
        val avgMinutes = points.map { (it.hours * 60).roundToInt() }
            .average()
            .roundToInt()
        return formatDuration(avgMinutes)
    }
    if (overview.weekTotal.totalMinutes > 0) {
        return overview.weekTotal.display.ifBlank {
            formatDuration(overview.weekTotal.totalMinutes)
        }
    }
    return "—"
}

private fun normalizeWeekChart(chart: List<SleepChartPoint>): List<SleepChartPoint> {
    if (chart.size >= 7) return chart.take(7)
    val labels = listOf("M", "T", "W", "T", "F", "S", "S")
    if (chart.isEmpty()) {
        return labels.mapIndexed { index, label ->
            SleepChartPoint(date = "", weekday = label, hours = 0.0, minutes = 0)
        }
    }
    val byWeekday = chart.associateBy { it.weekday.take(1).uppercase(Locale.US) }
    return labels.map { label ->
        byWeekday[label] ?: SleepChartPoint(date = "", weekday = label, hours = 0.0, minutes = 0)
    }
}

private fun formatClockTime(raw: String): String {
    val value = raw.trim()
    if (value.isBlank()) return "10:00 pm"
    return try {
        when {
            value.contains("T") -> {
                val parsed = parseFlexibleDate(value) ?: return value
                SimpleDateFormat("h:mm a", Locale.US).format(parsed).lowercase(Locale.US)
            }
            else -> {
                val parser = SimpleDateFormat("HH:mm", Locale.US)
                val date = parser.parse(value.take(5)) ?: return value
                SimpleDateFormat("h:mm a", Locale.US).format(date).lowercase(Locale.US)
            }
        }
    } catch (_: Exception) {
        value
    }
}

private fun formatIsoTime(raw: String): String {
    return try {
        val parsed = parseFlexibleDate(raw) ?: return formatClockTime(raw)
        SimpleDateFormat("hh : mm a", Locale.US).format(parsed).lowercase(Locale.US)
    } catch (_: Exception) {
        formatClockTime(raw)
    }
}

private fun formatSleepDate(raw: String): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val date = parser.parse(raw.take(10)) ?: return raw
        SimpleDateFormat("EEE MMM d", Locale.US).format(date)
    } catch (_: Exception) {
        raw
    }
}

private fun parseFlexibleDate(raw: String): java.util.Date? {
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss"
    )
    for (pattern in patterns) {
        try {
            val sdf = SimpleDateFormat(pattern, Locale.US)
            if (pattern.endsWith("'Z'")) sdf.timeZone = TimeZone.getTimeZone("UTC")
            val parsed = sdf.parse(raw)
            if (parsed != null) return parsed
        } catch (_: Exception) {
            // try next
        }
    }
    return null
}

private fun formatDuration(totalMinutes: Int): String {
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> if (hours == 1) "1 hour" else "$hours hours"
        else -> "${minutes}m"
    }
}

/** Shown while a tracked sleep is running, so it's clear tracking continues in the background. */
@Composable
private fun ActiveSleepBanner(startedAtMillis: Long, onClick: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAtMillis) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val total = ((now - startedAtMillis) / 1000L).coerceAtLeast(0L)
    val elapsed = "%02d:%02d:%02d".format(total / 3600, (total % 3600) / 60, total % 60)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SleepPurple)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_moon_stars),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(28.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.sleep_tracking_in_progress),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = Color.White
            )
            Text(
                text = stringResource(R.string.sleep_tracking_tap_to_wake),
                fontFamily = SourceSansPro,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.85f)
            )
        }
        Text(
            text = elapsed,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = Color.White
        )
    }
}

private val SleepRanges = listOf(ChartRange.Week, ChartRange.Month)

/** Start of the 4-week window: 27 days before today, at midnight. */
private fun monthWindowStart(): Calendar = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    add(Calendar.DAY_OF_YEAR, -27)
}

private fun logDayMillis(log: SleepLog): Long? = runCatching {
    SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(log.sleepDate)?.time
}.getOrNull()

/** 4 bars (W1 = oldest … W4 = this week), each the average sleep per logged night. */
private fun buildMonthChart(logs: List<SleepLog>): List<SleepChartPoint> {
    val start = monthWindowStart().timeInMillis
    val week = 7L * 24 * 60 * 60 * 1000
    return (0 until 4).map { i ->
        val from = start + i * week
        val nights = logs.filter { log -> logDayMillis(log)?.let { it >= from && it < from + week } == true }
        val avgMinutes = if (nights.isEmpty()) 0 else nights.sumOf { it.durationMinutes } / nights.size
        SleepChartPoint(date = "", weekday = "W${i + 1}", hours = avgMinutes / 60.0, minutes = avgMinutes)
    }
}

private fun emptyMonthChart(): List<SleepChartPoint> =
    (1..4).map { SleepChartPoint(date = "", weekday = "W$it", hours = 0.0, minutes = 0) }

/** Average sleep per logged night over the last 4 weeks. */
private fun monthAverageDisplay(logs: List<SleepLog>): String {
    val start = monthWindowStart().timeInMillis
    val nights = logs.filter { log -> logDayMillis(log)?.let { it >= start } == true }
    if (nights.isEmpty()) return "—"
    return formatDuration(nights.sumOf { it.durationMinutes } / nights.size)
}
