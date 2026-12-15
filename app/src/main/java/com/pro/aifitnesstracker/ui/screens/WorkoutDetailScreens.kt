package com.pro.aifitnesstracker.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.workout.WorkoutSettings
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.ui.theme.TextSecondary
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role

/** Lavender behind exercise photos (decorative, like the warm-up cards). */
internal val ExercisePhotoBg = Color(0xFFC4BCFF)

// ---------------- Training / program detail ----------------

@Composable
internal fun ColumnScope.ProgramDetailScreen(
    title: String,
    headerColor: Color,
    exercises: List<Exercise>,
    onBack: () -> Unit,
    sets: Int = DefaultSets,
    onOpenSettings: () -> Unit,
    onOpenExercise: (Exercise) -> Unit,
    onStart: () -> Unit,
    onRename: ((String) -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    var menuOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    // Start fetching the demo videos now, so they are (partly) ready when Start is tapped.
    PreloadExerciseMedia(exercises)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(headerColor, headerColor.copy(alpha = 0.75f))))
            .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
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
            Spacer(modifier = Modifier.weight(1f))
            if (onRename != null || onEdit != null || onDelete != null) {
                Box {
                    Icon(
                        painter = painterResource(R.drawable.ic_more_vert),
                        contentDescription = stringResource(R.string.more_options),
                        tint = Color.White,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { menuOpen = true }
                            .padding(6.dp)
                    )
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier.background(Color.White)
                    ) {
                        if (onRename != null) {
                            MenuItem(stringResource(R.string.rename), R.drawable.edit_button, WorkoutAccent) {
                                menuOpen = false
                                renaming = true
                            }
                        }
                        if (onEdit != null) {
                            MenuItem(stringResource(R.string.edit), R.drawable.ic_edit_square, WorkoutAccent) {
                                menuOpen = false
                                onEdit()
                            }
                        }
                        if (onDelete != null) {
                            MenuItem(stringResource(R.string.delete), R.drawable.ic_trash, WorkoutAccent) {
                                menuOpen = false
                                onDelete()
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = pluralStringResource(R.plurals.workout_exercise_count, exercises.size, exercises.size),
            fontFamily = SourceSansPro,
            fontSize = 12.sp,
            color = Color.White
        )
        Text(
            text = title,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 26.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeaderStat(R.drawable.ic_clock, "${workoutMinutes(exercises, sets)}min")
            Spacer(modifier = Modifier.width(26.dp))
            HeaderStat(R.drawable.ic_drop, "${workoutKcal(exercises, sets)}kcal")
        }
    }

    LazyColumn(modifier = Modifier.weight(1f)) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(start = 20.dp, end = 20.dp, top = 30.dp)
                    .fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(10.dp), ambientColor = Color(0x22000000), spotColor = Color(0x22000000))
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 10.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.workout_setting_card),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = AssessmentTitleColor
                    )
                    Text(
                        text = stringResource(R.string.workout_setting_sub),
                        fontFamily = SourceSansPro,
                        fontSize = 10.sp,
                        color = TextSecondary
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward),
                    contentDescription = null,
                    tint = AssessmentTitleColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 18.dp)
            ) {
                Text(
                    text = stringResource(R.string.exercise_label),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = AssessmentTitleColor,
                    modifier = Modifier.weight(1f)
                )
                if (onEdit != null) {
                    Text(
                        text = stringResource(R.string.edit),
                        fontFamily = SourceSansPro,
                        fontSize = 12.sp,
                        color = WorkoutAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onEdit)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        items(exercises, key = { it.id }) { exercise ->
            ExerciseRow(exercise = exercise, showKcal = false, onClick = { onOpenExercise(exercise) }) {
                ChevronBox()
            }
        }
    }
    WorkoutPrimaryButton(
        text = stringResource(R.string.start_exercise),
        enabled = exercises.isNotEmpty(),
        onClick = onStart,
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .fillMaxWidth()
    )

    if (renaming && onRename != null) {
        TrainingNameDialog(
            initial = title,
            onDismiss = { renaming = false },
            onConfirm = {
                renaming = false
                onRename(it)
            }
        )
    }
}

@Composable
private fun HeaderStat(@DrawableRes icon: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(text = text, fontFamily = SourceSansPro, fontSize = 12.sp, color = Color.White)
    }
}

@Composable
private fun MenuItem(text: String, @DrawableRes icon: Int, tint: Color, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(text = text, fontFamily = SourceSansPro, fontSize = 13.sp, color = AssessmentTitleColor)
        },
        leadingIcon = {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
        },
        onClick = onClick
    )
}

// ---------------- Instruction ----------------

@Composable
internal fun ColumnScope.InstructionScreen(exercise: Exercise, onClose: () -> Unit) {
    val guide = ExerciseGuides.guideFor(exercise)
    WorkoutTopBar(title = stringResource(R.string.instruction), onBack = onClose)
    Column(
        modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
    ) {
        // Without a playable video the top area already shows the muscle map.
        var mediaShowsMuscleMap by remember(exercise.id) { mutableStateOf(false) }
        ExerciseMedia(
            exercise = exercise,
            playing = true,
            volume = if (rememberOtherAudioPlaying()) 0f else 1f,
            onShowingMuscleMap = { mediaShowsMuscleMap = it },
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
        )
        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
            Text(
                text = exercise.name.uppercase(),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = AssessmentTitleColor,
                modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
            )
            if (!mediaShowsMuscleMap) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    // The exercise's own muscle picture; the drawn diagram for ones without an image.
                    val hasPhoto = WorkoutCatalog.photoFor(exercise) != null
                    ExerciseMuscleMap(
                        exercise = exercise,
                        modifier = if (hasPhoto) {
                            Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        } else {
                            Modifier
                                .width(170.dp)
                                .height(125.dp)
                                .background(Color.White)
                                .padding(6.dp)
                        }
                    )
                }
            }
            GuideHeading(stringResource(R.string.instructions_heading))
            guide.instructions.forEach { Bullet(it) }
            GuideHeading(stringResource(R.string.focus_area_heading))
            guide.muscles.forEach { Bullet(it) }
            if (guide.mistakes.isNotEmpty()) {
                GuideHeading(stringResource(R.string.common_mistakes_heading))
                guide.mistakes.forEach { (title, text) ->
                    Bullet(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(title) }
                            append(": ")
                            append(text)
                        }
                    )
                }
            }
            GuideHeading(stringResource(R.string.breathing_tips_heading))
            guide.breathing.forEach { Bullet(it) }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        WorkoutPrimaryButton(
            text = stringResource(R.string.close),
            onClick = onClose,
            modifier = Modifier.width(168.dp)
        )
    }
}

@Composable
private fun GuideHeading(text: String) {
    Text(
        text = text.uppercase(),
        fontFamily = SourceSansPro,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = WorkoutAccent,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun Bullet(text: String) = Bullet(buildAnnotatedString { append(text) })

@Composable
private fun Bullet(text: androidx.compose.ui.text.AnnotatedString) {
    Row(modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)) {
        Text("•", fontFamily = SourceSansPro, fontSize = 13.sp, color = AssessmentTitleColor)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            fontFamily = SourceSansPro,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            color = AssessmentTitleColor
        )
    }
}

// ---------------- Workout setting ----------------

internal val restOptions = listOf(0, 10, 15, 20, 30, 45, 60)
internal val countdownOptions = listOf(3, 5, 10, 15, 20)

@Composable
internal fun ColumnScope.WorkoutSettingScreen(
    settings: WorkoutSettings,
    onChange: (WorkoutSettings) -> Unit,
    onBack: () -> Unit
) {
    var picker by remember { mutableStateOf<String?>(null) }
    WorkoutTopBar(title = stringResource(R.string.workout_setting), onBack = onBack)
    Column(
        modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingCard {
            MuteRow(settings, onChange)
        }
        SettingCard {
            BackgroundMusicSection(settings, onChange)
        }
        SettingCard {
            SettingRow(
                title = stringResource(R.string.auto_counting),
                value = stringResource(if (settings.autoCounting) R.string.on else R.string.off),
                onClick = { onChange(settings.copy(autoCounting = !settings.autoCounting)) }
            )
            SettingRow(
                title = stringResource(R.string.rest_timer),
                value = secondsLabel(settings.restSeconds),
                onClick = { picker = "rest" }
            )
            SettingRow(
                title = stringResource(R.string.countdown),
                subtitle = stringResource(R.string.before_workout_starts),
                value = "${settings.countdownSeconds}s",
                onClick = { picker = "countdown" }
            )
        }
    }

    when (picker) {
        "rest" -> OptionPickerDialog(
            title = stringResource(R.string.rest_timer),
            options = restOptions,
            label = ::secondsLabel,
            selected = settings.restSeconds,
            onSelect = {
                picker = null
                onChange(settings.copy(restSeconds = it))
            },
            onDismiss = { picker = null }
        )
        "countdown" -> OptionPickerDialog(
            title = stringResource(R.string.countdown),
            options = countdownOptions,
            label = { "${it}s" },
            selected = settings.countdownSeconds,
            onSelect = {
                picker = null
                onChange(settings.copy(countdownSeconds = it))
            },
            onDismiss = { picker = null }
        )
    }
}

internal fun secondsLabel(seconds: Int): String = if (seconds == 0) "off" else "${seconds}s"

@Composable
private fun SettingCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(5.dp, RoundedCornerShape(10.dp), ambientColor = Color(0x1F000000), spotColor = Color(0x1F000000))
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        content = content
    )
}

@Composable
internal fun MuteRow(settings: WorkoutSettings, onChange: (WorkoutSettings) -> Unit) {
    // One control with its label, so a screen reader says "Mute, switch, off".
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.toggleable(
            value = settings.muted,
            role = Role.Switch,
            onValueChange = { onChange(settings.copy(muted = it)) }
        )
    ) {
        Text(
            text = stringResource(R.string.mute),
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            color = AssessmentTitleColor,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = settings.muted,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = WorkoutAccent,
                uncheckedThumbColor = Color(0xFF7A7A80),
                uncheckedTrackColor = Color(0xFFEDEDEF),
                uncheckedBorderColor = Color(0xFFEDEDEF)
            )
        )
    }
}

@Composable
internal fun BackgroundMusicSection(settings: WorkoutSettings, onChange: (WorkoutSettings) -> Unit) {
    var volume by remember(settings.volume) { mutableFloatStateOf(settings.volume) }
    Text(
        text = stringResource(R.string.background_music),
        fontFamily = SourceSansPro,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = AssessmentTitleColor
    )
    Spacer(modifier = Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color(0xFFD9D9D9)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_music_note),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.music_track_name),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = AssessmentTitleColor
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.music_track_length),
                fontFamily = SourceSansPro,
                fontSize = 11.sp,
                color = AssessmentTitleColor
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_arrow_forward),
            contentDescription = null,
            tint = AssessmentTitleColor,
            modifier = Modifier.size(20.dp)
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_volume_low),
            contentDescription = null,
            tint = Color(0xFF9A9AA2),
            modifier = Modifier.size(16.dp)
        )
        ThinSlider(
            value = volume,
            onValueChange = { volume = it },
            onValueChangeFinished = { onChange(settings.copy(volume = volume)) },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        )
        Icon(
            painter = painterResource(R.drawable.ic_volume_high),
            contentDescription = null,
            tint = Color(0xFF9A9AA2),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SettingRow(title: String, value: String, onClick: () -> Unit, subtitle: String? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                color = AssessmentTitleColor
            )
            if (subtitle != null) {
                Text(text = subtitle, fontFamily = SourceSansPro, fontSize = 9.sp, color = TextSecondary)
            }
        }
        Text(text = value, fontFamily = SourceSansPro, fontSize = 13.sp, color = TextSecondary)
        Icon(
            painter = painterResource(R.drawable.ic_arrow_forward),
            contentDescription = null,
            tint = AssessmentTitleColor,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun OptionPickerDialog(
    title: String,
    options: List<Int>,
    label: (Int) -> String,
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(vertical = 18.dp)
        ) {
            Text(
                text = title,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = AssessmentTitleColor,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
            )
            options.forEach { option ->
                val isSelected = option == selected
                Text(
                    text = label(option),
                    fontFamily = SourceSansPro,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 15.sp,
                    color = if (isSelected) WorkoutAccent else AssessmentTitleColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isSelected) WorkoutAccentTint else Color.Transparent)
                        .clickable { onSelect(option) }
                        .padding(horizontal = 24.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/** Shown from the music icon on the exercise screen. */
@Composable
internal fun MusicDialog(
    settings: WorkoutSettings,
    onChange: (WorkoutSettings) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            BackgroundMusicSection(settings, onChange)
            Spacer(modifier = Modifier.height(6.dp))
            MuteRow(settings, onChange)
        }
    }
}

/** Thin 4dp track with a round thumb, as in the design (Material3's Slider is a thick bar). */
@Composable
private fun ThinSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val change by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)
    Canvas(
        modifier = modifier
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    change((pos.x / size.width).coerceIn(0f, 1f))
                    finished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { finished() },
                    onDragCancel = { finished() }
                ) { pointer, _ ->
                    change((pointer.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        val y = size.height / 2f
        val stroke = 4.dp.toPx()
        val radius = 7.dp.toPx()
        val start = radius
        val end = size.width - radius
        val x = start + (end - start) * value.coerceIn(0f, 1f)
        drawLine(Color(0xFFE8E6F5), Offset(start, y), Offset(end, y), stroke, StrokeCap.Round)
        drawLine(WorkoutAccent, Offset(start, y), Offset(x, y), stroke, StrokeCap.Round)
        drawCircle(WorkoutAccent, radius, Offset(x, y))
    }
}