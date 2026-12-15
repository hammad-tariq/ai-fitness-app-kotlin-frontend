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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.ui.theme.AIFitnessTrackerTheme
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.BackButtonBg
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.ui.theme.TextSecondary
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.pro.aifitnesstracker.data.workout.CustomWorkoutStore
import androidx.compose.ui.res.pluralStringResource

/** Module accent (ActionBlue rather than the mockup purple) and its light tint. */
internal val WorkoutAccent = ActionBlue
internal val WorkoutAccentTint = Color(0xFFE3EFFE)
internal val WorkoutScreenBrush = Brush.verticalGradient(listOf(Color.White, Color(0xFFF4F2FE)))

/** Workout tab content (the bottom navigation bar is drawn by HomeScreen). */
@Composable
fun WorkoutScreen(
    onOpenFocusArea: (FocusArea?) -> Unit,
    onOpenPickForYou: () -> Unit,
    onOpenProgram: (String) -> Unit,
    onOpenWarmups: () -> Unit,
    onOpenCreateYourOwn: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
    onOpenCustomWorkout: (String) -> Unit = {}
) {
    val context = LocalContext.current
    // Read again whenever the tab comes back (it leaves composition while a workout page is open).
    val customWorkouts = remember { CustomWorkoutStore.load(context) }
    Column(
        modifier = modifier
            .background(WorkoutScreenBrush)
            .verticalScroll(rememberScrollState())
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.ai_fitness_icon),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.nav_workout),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = AssessmentTitleColor,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(WorkoutAccent)
                    .clickable(onClick = onOpenSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = stringResource(R.string.settings_title),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Focus Area
        SectionHeader(
            title = stringResource(R.string.focus_area),
            onViewAll = { onOpenFocusArea(null) }
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(FocusArea.entries) { area ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(66.dp)
                        .clickable { onOpenFocusArea(area) }
                ) {
                    Image(
                        painter = painterResource(area.imageRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = area.label,
                        fontFamily = SourceSansPro,
                        fontSize = 11.sp,
                        color = AssessmentTitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Pick for you
        SectionHeader(
            title = stringResource(R.string.pick_for_you),
            onViewAll = onOpenPickForYou
        )
        LazyHorizontalGrid(
            rows = GridCells.Fixed(2),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp * 2 + 12.dp)
        ) {
            items(WorkoutCatalog.programs, key = { it.id }) { program ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .width(220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenProgram(program.id) }
                ) {
                    ProgramThumbnail(program = program, size = 76.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = program.title,
                            fontFamily = SourceSansPro,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            lineHeight = 18.sp,
                            color = AssessmentTitleColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = programStats(program),
                            fontFamily = SourceSansPro,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            color = AssessmentTitleColor,
                            // The card is narrow: wrap rather than cut off "exercises".
                            maxLines = 2
                        )
                    }
                }
            }
        }

        // Stretching & Warm Up
        SectionHeader(
            title = stringResource(R.string.stretching_warm_up),
            onViewAll = onOpenWarmups
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(WorkoutCatalog.warmups, key = { it.id }) { warmup ->
                WarmupCard(
                    program = warmup,
                    compact = true,
                    onStart = { onOpenProgram(warmup.id) },
                    modifier = Modifier
                        .width(220.dp)
                        .height(118.dp)
                )
            }
        }

        // Custom Workout
        Text(
            text = stringResource(R.string.custom_workout),
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            color = AssessmentTitleColor,
            modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 10.dp)
        )
        // Saved workouts first, so they can be started from the tab.
        customWorkouts.forEach { workout ->
            CustomWorkoutRow(
                workout = workout,
                onClick = { onOpenCustomWorkout(workout.id) },
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
            )
        }
        CustomWorkoutBanner(
            onCreate = onOpenCreateYourOwn,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .height(128.dp)
        )
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
internal fun programStats(program: WorkoutProgram): String =
    workoutMeta(program.minutes, program.kcal, program.exercises.size)

/** "13 min | 69 kcal | 5 exercises", the same on every workout card. */
@Composable
internal fun workoutMeta(minutes: Int, kcal: Int, exerciseCount: Int): String = stringResource(
    R.string.workout_meta,
    minutes,
    kcal,
    pluralStringResource(R.plurals.exercise_count, exerciseCount, exerciseCount)
)

@Composable
private fun SectionHeader(title: String, onViewAll: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            color = AssessmentTitleColor,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.view_all),
            fontFamily = SourceSansPro,
            fontSize = 13.sp,
            color = WorkoutAccent,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onViewAll)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}

/** Program picture on its own colour, cropped to a rounded square. */
@Composable
internal fun ProgramThumbnail(program: WorkoutProgram, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(program.background),
        contentAlignment = Alignment.BottomCenter
    ) {
        Image(
            painter = painterResource(program.imageRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 4.dp)
        )
    }
}

/** Purple / pink "Before Workout Warmup" card with dotted background and athlete on the right. */
@Composable
internal fun WarmupCard(
    program: WorkoutProgram,
    compact: Boolean,
    onStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val light = program.background
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(light, light.copy(alpha = 0.82f))))
            .clickable(onClick = onStart)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val spacing = 8.dp.toPx()
            val radius = 1.2.dp.toPx()
            var y = spacing / 2f
            while (y < size.height * 0.8f) {
                var x = size.width * 0.45f
                while (x < size.width) {
                    // Dots fade in from left to right.
                    val alpha = ((x / size.width) - 0.45f).coerceIn(0f, 0.5f)
                    drawCircle(Color.White.copy(alpha = alpha), radius, Offset(x, y))
                    x += spacing
                }
                y += spacing
            }
        }
        Image(
            painter = painterResource(program.imageRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxHeight()
                .width(if (compact) 80.dp else 130.dp)
                .offset(x = 6.dp)
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = if (compact) 12.dp else 18.dp, end = if (compact) 80.dp else 120.dp)
        ) {
            Text(
                text = program.title,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 13.sp else 19.sp,
                color = Color.White,
                // Two lines, so "Before Workout Warmup" isn't cut off.
                maxLines = 2,
                lineHeight = if (compact) 15.sp else 22.sp,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = programStats(program),
                fontFamily = SourceSansPro,
                fontSize = if (compact) 10.sp else 14.sp,
                color = Color.White.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(if (compact) 12.dp else 16.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(if (compact) 8.dp else 12.dp))
                    .background(program.accent.copy(alpha = 0.85f))
                    .clickable(onClick = onStart)
                    .padding(
                        horizontal = if (compact) 18.dp else 30.dp,
                        vertical = if (compact) 3.dp else 5.dp
                    )
            ) {
                Text(
                    text = stringResource(R.string.start),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (compact) 12.sp else 17.sp,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun CustomWorkoutBanner(onCreate: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onCreate)
    ) {
        Image(
            painter = painterResource(R.drawable.custom_workout),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 22.dp)
        ) {
            Text(
                text = stringResource(R.string.small_steps),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = AssessmentTitleColor
            )
            Text(
                text = stringResource(R.string.stronger_you),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = AssessmentTitleColor
            )
            // Hand-drawn style underline under "Stronger you."
            Canvas(
                modifier = Modifier
                    .width(96.dp)
                    .height(6.dp)
            ) {
                val path = Path().apply {
                    moveTo(0f, size.height * 0.6f)
                    cubicTo(
                        size.width * 0.3f, size.height * 0.1f,
                        size.width * 0.6f, size.height * 0.9f,
                        size.width, size.height * 0.3f
                    )
                }
                drawPath(path, WorkoutAccent, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White)
                .clickable(onClick = onCreate)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.create_now),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = AssessmentTitleColor
            )
        }
    }
}

// ---------- Shared pieces used by all workout sub-screens ----------

@Composable
internal fun WorkoutTopBar(title: String, onBack: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(BackButtonBg)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_back_chevron),
                contentDescription = stringResource(R.string.back),
                tint = AssessmentTitleColor,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            color = AssessmentTitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** One exercise line: thumbnail, name, "00 : 40   9kcal", optional trailing control and divider. */
@Composable
internal fun ExerciseRow(
    exercise: Exercise,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    showKcal: Boolean = true,
    trailing: @Composable () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 10.dp)
        ) {
            Image(
                painter = painterResource(exercise.imageRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = exercise.name,
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = AssessmentTitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row {
                    Text(
                        text = exercise.durationLabel,
                        fontFamily = SourceSansPro,
                        fontSize = 10.sp,
                        color = TextSecondary
                    )
                    if (showKcal) Spacer(modifier = Modifier.width(30.dp))
                    if (showKcal) Text(
                        text = "${exercise.kcal}kcal",
                        fontFamily = SourceSansPro,
                        fontSize = 10.sp,
                        color = TextSecondary
                    )
                }
            }
            trailing()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(listOf(Color(0xFFE6E6EA), Color(0x00E6E6EA)))
                )
        )
    }
}

/** White rounded box with a chevron, used as the trailing "open" affordance. */
@Composable
internal fun ChevronBox() {
    Box(
        modifier = Modifier
            .size(30.dp)
            .shadow(4.dp, RoundedCornerShape(8.dp), ambientColor = Color(0x14000000), spotColor = Color(0x14000000))
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_arrow_forward),
            contentDescription = null,
            tint = AssessmentTitleColor,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
internal fun WorkoutCheckbox(checked: Boolean, onToggle: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .then(
                    if (checked) {
                        Modifier.background(WorkoutAccent)
                    } else {
                        Modifier.border(1.5.dp, AssessmentTitleColor, RoundedCornerShape(4.dp))
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

/** Full-width bottom action button ("Save", "+ Add exercise", "+ Create Now"). */
@Composable
internal fun WorkoutPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) WorkoutAccent else WorkoutAccent.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            color = Color.White
        )
    }
}

@Preview(showBackground = true, widthDp = 392, heightDp = 860)
@Composable
private fun WorkoutScreenPreview() {
    AIFitnessTrackerTheme(darkTheme = false, dynamicColor = false) {
        WorkoutScreen(
            onOpenFocusArea = {},
            onOpenPickForYou = {},
            onOpenProgram = {},
            onOpenWarmups = {},
            onOpenCreateYourOwn = {},
            modifier = Modifier.fillMaxSize()
        )
    }
}
