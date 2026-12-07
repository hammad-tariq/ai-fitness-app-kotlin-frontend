package com.pro.aifitnesstracker.ui.screens

import androidx.annotation.DrawableRes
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.workout.WorkoutLog
import com.pro.aifitnesstracker.data.workout.WorkoutLogStore
import com.pro.aifitnesstracker.steps.StepCounterUiState
import com.pro.aifitnesstracker.ui.components.ChartRange
import com.pro.aifitnesstracker.ui.components.PrimaryButton
import com.pro.aifitnesstracker.ui.components.RangeDropdownPill
import com.pro.aifitnesstracker.ui.theme.AIFitnessTrackerTheme
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.BackButtonBg
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val ChartCardBg = Color(0xFFEAF8FD)
private val ChartCardBorder = Color(0xFFC8E8F5)
private val ChartBar = Color(0xFF6EC4E0)
private val WeekPill = Color(0xFF6EC4E0)
private val CaloriesTile = Color(0xFFF7E5FF)
private val TimeTile = Color(0xFFFFF0E5)
private val WorkoutsTile = Color(0xFFEBE5FF)
private val DoneGreen = Color(0xFF3DAA5C)
private val DoneGreenBg = Color(0xFFE3F6E8)
private val PartialOrange = Color(0xFFE38A1E)
private val PartialOrangeBg = Color(0xFFFFF1DE)
private val TrackGrey = Color(0xFFE9E9F0)

private val activityRanges = listOf(ChartRange.Week, ChartRange.Month)

/** One bar of the chart: workout minutes and kcal for a day (week view) or a week (month view). */
private data class ActivityBar(val label: String, val minutes: Int, val kcal: Int)

/**
 * Real activity: today's steps, workout time / kcal per day or week, and every workout
 * the user started — finished ones, and how far they got in the ones they left.
 */
@Composable
fun ActivityScreen(
    onBack: () -> Unit,
    stepState: StepCounterUiState,
    modifier: Modifier = Modifier,
    onStartWorkout: () -> Unit = {},
    /** Injected in previews; read from storage otherwise. */
    logsOverride: List<WorkoutLog>? = null,
    /** Shown as a tab inside Progress: no back header, and the range comes from the parent. */
    embedded: Boolean = false,
    rangeOverride: ChartRange? = null
) {
    val context = LocalContext.current
    var rangeState by remember { mutableStateOf(ChartRange.Week) }
    val range = rangeOverride ?: rangeState
    val allLogs = remember(logsOverride) { logsOverride ?: WorkoutLogStore.all(context) }
    val rangeStart = remember(range) { rangeStartMillis(range) }
    val rangeLogs = remember(allLogs, rangeStart) { allLogs.filter { it.startedAtMillis >= rangeStart } }
    val bars = remember(rangeLogs, range) { buildBars(rangeLogs, range) }

    LightStatusBarEffect()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFFCFCFF), Color(0xFFF4F2FE))))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        if (!embedded) Row(
            modifier = Modifier.padding(top = 8.dp),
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
                text = stringResource(R.string.activity),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = AssessmentTitleColor
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(if (embedded) 4.dp else 18.dp))
            // Inside Progress the Daily Step tab already shows today's steps.
            if (!embedded) {
                TodayStepsCard(stepState)
                Spacer(Modifier.height(16.dp))
            }
            ActivityChartCard(
                bars = bars,
                range = range,
                onRangeChange = { rangeState = it },
                showRangePill = rangeOverride == null
            )

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ActivityStatCard(
                    iconRes = R.drawable.fire,
                    label = stringResource(R.string.activity_workout_kcal),
                    value = stringResource(R.string.kcal_value, rangeLogs.sumOf { it.kcal }),
                    background = CaloriesTile,
                    modifier = Modifier.weight(1f)
                )
                ActivityStatCard(
                    iconRes = R.drawable.loading,
                    label = stringResource(R.string.activity_active_time),
                    value = formatMinutes(rangeLogs.sumOf { it.activeSeconds } / 60),
                    background = TimeTile,
                    modifier = Modifier.weight(1f)
                )
                ActivityStatCard(
                    iconRes = R.drawable.dumble_left,
                    label = stringResource(R.string.activity_workouts_done),
                    value = stringResource(
                        R.string.activity_done_of_started,
                        rangeLogs.count { it.completed },
                        rangeLogs.size
                    ),
                    background = WorkoutsTile,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.activity_workout_history),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AssessmentTitleColor
            )
            Spacer(Modifier.height(10.dp))
            if (allLogs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .border(1.dp, ChartCardBorder, RoundedCornerShape(18.dp))
                        .padding(vertical = 28.dp, horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.no_record_found),
                            fontFamily = SourceSansPro,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = AssessmentTitleColor
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.activity_empty_subtitle),
                            fontFamily = SourceSansPro,
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    allLogs.take(30).forEach { WorkoutLogCard(it) }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = stringResource(R.string.start_workout),
            onClick = onStartWorkout,
            backgroundColor = ActionBlue,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        )
    }
}

/** Steps walked today vs the goal, with distance, kcal and how many steps are left. */
@Composable
private fun TodayStepsCard(state: StepCounterUiState) {
    val shape = RoundedCornerShape(20.dp)
    val left = (state.goal - state.steps).coerceAtLeast(0)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x1F000000))
            .clip(shape)
            .background(Color.White)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.steps),
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.activity_todays_steps),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AssessmentTitleColor,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.activity_steps_of_goal, state.steps, state.goal),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = AssessmentTitleColor
            )
        }
        Spacer(Modifier.height(10.dp))
        ProgressTrack(progress = state.progress, color = ActionBlue)
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (left > 0) {
                stringResource(R.string.activity_steps_left, left)
            } else {
                stringResource(R.string.activity_step_goal_reached)
            },
            fontFamily = SourceSansPro,
            fontSize = 13.sp,
            color = if (left > 0) TextSecondary else DoneGreen
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat(R.drawable.pin, stringResource(R.string.km_value, state.distanceKm), Modifier.weight(1f))
            MiniStat(R.drawable.fire, stringResource(R.string.kcal_value, state.calories), Modifier.weight(1f))
            MiniStat(
                R.drawable.loading,
                formatMinutes(state.activeMinutes),
                Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MiniStat(@DrawableRes iconRes: Int, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFF4F4F8))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Image(painter = painterResource(iconRes), contentDescription = null, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = value,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = AssessmentTitleColor,
            maxLines = 1
        )
    }
}

/** One started workout: finished, or where the user stopped and what's left. */
@Composable
private fun WorkoutLogCard(log: WorkoutLog) {
    val shape = RoundedCornerShape(18.dp)
    val accent = if (log.completed) DoneGreen else PartialOrange
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, shape, ambientColor = Color(0x10000000), spotColor = Color(0x1A000000))
            .clip(shape)
            .background(Color.White)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.title,
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = AssessmentTitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatLogWhen(log.startedAtMillis),
                    fontFamily = SourceSansPro,
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (log.completed) DoneGreenBg else PartialOrangeBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(
                        if (log.completed) R.string.activity_completed else R.string.activity_not_finished
                    ),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = accent
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ProgressTrack(progress = log.progress, color = accent) }
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.activity_percent, (log.progress * 100).toInt()),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = accent
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.activity_sets_done, log.doneSteps, log.totalSteps),
            fontFamily = SourceSansPro,
            fontSize = 13.sp,
            color = AssessmentTitleColor
        )

        if (!log.completed) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.activity_stopped_at,
                    log.currentExercise,
                    log.currentExerciseNumber,
                    log.exerciseCount,
                    log.currentSet,
                    log.sets
                ),
                fontFamily = SourceSansPro,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                color = AssessmentTitleColor
            )
            Text(
                text = stringResource(R.string.activity_sets_left, log.remainingSteps),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = PartialOrange
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                R.string.activity_log_totals,
                formatMinutes(log.activeSeconds / 60),
                log.kcal
            ),
            fontFamily = SourceSansPro,
            fontSize = 12.sp,
            color = TextSecondary
        )
    }
}

@Composable
private fun ProgressTrack(progress: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(50))
            .background(TrackGrey)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(color)
        )
    }
}

@Composable
private fun ActivityChartCard(
    bars: List<ActivityBar>,
    range: ChartRange,
    onRangeChange: (ChartRange) -> Unit,
    showRangePill: Boolean = true
) {
    val shape = RoundedCornerShape(24.dp)
    val maxKcal = (bars.maxOfOrNull { it.kcal } ?: 0).coerceAtLeast(1)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, ChartCardBorder, shape)
            .clip(shape)
            .background(ChartCardBg)
            .padding(horizontal = 14.dp, vertical = 16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatMinutes(bars.sumOf { it.minutes }),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = AssessmentTitleColor
                )
                Text(
                    text = stringResource(
                        if (range == ChartRange.Month) R.string.activity_workout_last_4_weeks
                        else R.string.activity_workout_this_week,
                        bars.sumOf { it.kcal }
                    ),
                    fontFamily = SourceSansPro,
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            }
            if (showRangePill) RangeDropdownPill(
                selected = range,
                onSelect = onRangeChange,
                background = WeekPill,
                contentColor = Color.White,
                options = activityRanges
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            bars.forEach { bar ->
                ActivityBarColumn(
                    bar = bar,
                    fraction = bar.kcal / maxKcal.toFloat(),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun ActivityBarColumn(bar: ActivityBar, fraction: Float, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (bar.kcal > 0) stringResource(R.string.activity_bar_kcal, bar.kcal) else "",
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            color = AssessmentTitleColor,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .width(18.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val barWidth = size.width
                // Empty days show a small grey stub so the day is still visible.
                val barHeight = if (bar.kcal > 0) {
                    size.height * fraction.coerceIn(0.12f, 1f)
                } else {
                    barWidth
                }
                drawRoundRect(
                    color = if (bar.kcal > 0) ChartBar else Color(0xFFD5E9F1),
                    topLeft = Offset(0f, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (bar.minutes > 0) stringResource(R.string.activity_bar_min, bar.minutes) else "",
            fontFamily = SourceSansPro,
            fontSize = 10.sp,
            color = TextSecondary,
            maxLines = 1
        )
        Text(
            text = bar.label,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = AssessmentTitleColor
        )
    }
}

@Composable
private fun ActivityStatCard(
    @DrawableRes iconRes: Int,
    label: String,
    value: String,
    background: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                contentScale = ContentScale.Fit
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = AssessmentTitleColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = AssessmentTitleColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Week = Monday of this week; Month = Monday three weeks before that (4 full weeks). */
private fun rangeStartMillis(range: ChartRange): Long {
    val cal = startOfToday()
    val daysSinceMonday = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    cal.add(Calendar.DAY_OF_YEAR, -daysSinceMonday)
    if (range == ChartRange.Month) cal.add(Calendar.WEEK_OF_YEAR, -3)
    return cal.timeInMillis
}

private fun buildBars(logs: List<WorkoutLog>, range: ChartRange): List<ActivityBar> {
    val start = rangeStartMillis(range)
    val dayMs = 24L * 60 * 60 * 1000
    return if (range == ChartRange.Month) {
        (0 until 4).map { week ->
            val from = start + week * 7 * dayMs
            val inWeek = logs.filter { it.startedAtMillis in from until from + 7 * dayMs }
            ActivityBar("W${week + 1}", inWeek.sumOf { it.activeSeconds } / 60, inWeek.sumOf { it.kcal })
        }
    } else {
        val labels = listOf("M", "T", "W", "T", "F", "S", "S")
        labels.mapIndexed { day, label ->
            val from = Calendar.getInstance().apply {
                timeInMillis = start
                add(Calendar.DAY_OF_YEAR, day)
            }.timeInMillis
            val to = Calendar.getInstance().apply {
                timeInMillis = from
                add(Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
            val inDay = logs.filter { it.startedAtMillis in from until to }
            ActivityBar(label, inDay.sumOf { it.activeSeconds } / 60, inDay.sumOf { it.kcal })
        }
    }
}

private fun startOfToday(): Calendar = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}

@Composable
private fun formatMinutes(minutes: Int): String =
    if (minutes >= 60) stringResource(R.string.activity_hours_minutes, minutes / 60, minutes % 60)
    else stringResource(R.string.activity_minutes, minutes)

@Composable
private fun formatLogWhen(millis: Long): String {
    val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
    val today = startOfToday().timeInMillis
    return when {
        millis >= today -> stringResource(R.string.activity_today_at, time)
        millis >= today - 24L * 60 * 60 * 1000 -> stringResource(R.string.activity_yesterday_at, time)
        else -> SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(Date(millis))
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 780)
@Composable
private fun ActivityScreenPreview() {
    val now = System.currentTimeMillis()
    AIFitnessTrackerTheme {
        ActivityScreen(
            onBack = {},
            stepState = StepCounterUiState(steps = 4_200, goal = 6_000),
            logsOverride = listOf(
                WorkoutLog(now, "Upper Body Strength", 6, 2, 7, 12, "Push-ups", 2, 4, 420, 48, false),
                WorkoutLog(now - 86_400_000, "Fat Loss HIIT", 5, 2, 10, 10, "Burpees", 2, 5, 600, 95, true)
            )
        )
    }
}
