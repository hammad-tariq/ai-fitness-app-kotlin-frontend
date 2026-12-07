package com.pro.aifitnesstracker.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.steps.StepCounterTracker
import com.pro.aifitnesstracker.steps.StepCounterUiState
import com.pro.aifitnesstracker.ui.components.ChartRange
import com.pro.aifitnesstracker.ui.components.RangeDropdownPill
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro

private val ChipIdle = Color(0xFFD9D9D9)
private val ChipIdleText = Color(0xFF4A4A4A)

/** The four sections of the Progress tab, each with the chart ranges it can show. */
private enum class ProgressSection(@StringRes val labelRes: Int, val ranges: List<ChartRange>) {
    Workout(R.string.nav_workout, listOf(ChartRange.Week, ChartRange.Month)),
    DailyStep(R.string.progress_tab_daily_step, emptyList()),
    Weight(R.string.weight_progress, ChartRange.entries),
    Sleep(R.string.sleep_tracker, listOf(ChartRange.Week, ChartRange.Month))
}

/**
 * Progress tab: header with a range picker, a row of section chips (Workout, Daily Step,
 * Weight Progress, Sleep Tracker) and the selected section below, reusing each full screen
 * in its embedded form.
 */
@Composable
fun ProgressScreen(
    weightState: WeightTrackerState,
    onWeightStateChange: (WeightTrackerState) -> Unit,
    stepState: StepCounterUiState,
    onStartWorkout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var section by rememberSaveable { mutableStateOf(ProgressSection.Workout) }
    var range by rememberSaveable { mutableStateOf(ChartRange.Week) }
    // Keep the shared range valid for the section on screen (e.g. Year only exists for weight).
    val sectionRange = if (range in section.ranges) range else ChartRange.Week

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFFCFCFF), Color(0xFFF4F2FE))))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.ai_fitness_icon),
                contentDescription = null,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.nav_progress),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = AssessmentTitleColor,
                modifier = Modifier.weight(1f)
            )
            if (section.ranges.isNotEmpty()) {
                RangeDropdownPill(
                    selected = sectionRange,
                    onSelect = { range = it },
                    background = ActionBlue,
                    contentColor = Color.White,
                    options = section.ranges
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProgressSection.entries.forEach { item ->
                SectionChip(
                    label = stringResource(item.labelRes),
                    selected = item == section,
                    onClick = { section = item }
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (section) {
                ProgressSection.Workout -> ActivityScreen(
                    onBack = {},
                    stepState = stepState,
                    onStartWorkout = onStartWorkout,
                    embedded = true,
                    rangeOverride = sectionRange
                )
                ProgressSection.DailyStep -> StepsDailyScreen(
                    initialGoal = stepState.goal,
                    onBack = {},
                    onSetGoal = { goal -> StepCounterTracker.updateGoal(context, goal) },
                    embedded = true,
                    todaySteps = stepState.steps
                )
                ProgressSection.Weight -> WeightProgressScreen(
                    state = weightState,
                    onStateChange = onWeightStateChange,
                    onBack = {},
                    embedded = true,
                    rangeOverride = sectionRange
                )
                ProgressSection.Sleep -> SleepTrackerScreen(
                    onBack = {},
                    embedded = true,
                    rangeOverride = sectionRange
                )
            }
        }
    }
}

@Composable
private fun SectionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) ActionBlue else ChipIdle)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 14.sp,
            color = if (selected) Color.White else ChipIdleText,
            maxLines = 1
        )
    }
}
