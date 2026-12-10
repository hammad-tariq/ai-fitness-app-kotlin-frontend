package com.pro.aifitnesstracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.sleep.SleepSound
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.ui.theme.TextSecondary
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val SleepPurple = ActionBlue
private val DialogCancelBg = Color(0xFFC8C8C8)
private val OptionBg = Color(0xFFF4F4F6)
private val FieldBg = Color(0xFFEBE8FE)

private val DayLabels = listOf("M", "T", "W", "T", "F", "S", "S")

@Composable
fun BedTimePickerDialog(
    title: String,
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var selected by remember { mutableIntStateOf(initialMinutes.coerceIn(0, 1439)) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
                .shadow(24.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Text(
                text = title,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AssessmentTitleColor
            )
            Spacer(Modifier.height(12.dp))
            SleepTimeWheel(
                selectedMinutes = selected,
                onSelected = { selected = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            )
            Spacer(Modifier.height(10.dp))
            ManualTimeEntry(minutes = selected, onChange = { selected = it })
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SleepDialogButton(
                    text = stringResource(R.string.cancel),
                    background = DialogCancelBg,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                SleepDialogButton(
                    text = stringResource(R.string.save),
                    background = SleepPurple,
                    onClick = { onSave(selected) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun SetAlarmDialog(
    initialAlarmMinutes: Int,
    initialRepeat: String,
    initialWeekdays: List<Int>,
    initialSoundId: String,
    initialSoundTitle: String,
    sounds: List<SleepSound>,
    soundsLoading: Boolean,
    onDismiss: () -> Unit,
    onSave: (alarmMinutes: Int, repeat: String, weekdays: List<Int>, soundId: String) -> Unit
) {
    var alarmMinutes by remember { mutableIntStateOf(initialAlarmMinutes.coerceIn(0, 1439)) }
    var repeat by remember { mutableStateOf(initialRepeat.ifBlank { "every_day" }) }
    var weekdays by remember { mutableStateOf(initialWeekdays.toSet()) }
    var soundId by remember { mutableStateOf(initialSoundId.ifBlank { "bright_sunrise" }) }
    var soundTitle by remember {
        mutableStateOf(initialSoundTitle.ifBlank { "Bright Sunrise" })
    }
    var showRepeat by remember { mutableStateOf(false) }
    var showSound by remember { mutableStateOf(false) }

    if (showRepeat) {
        AlarmRepeatDialog(
            selectedRepeat = repeat,
            selectedWeekdays = weekdays,
            onDismiss = { showRepeat = false },
            onSave = { nextRepeat, nextDays ->
                repeat = nextRepeat
                weekdays = nextDays
                showRepeat = false
            }
        )
        return
    }

    if (showSound) {
        AlarmSoundDialog(
            sounds = sounds,
            loading = soundsLoading,
            selectedSoundId = soundId,
            onDismiss = { showSound = false },
            onSave = { id, title ->
                soundId = id
                soundTitle = title
                showSound = false
            }
        )
        return
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
                .shadow(24.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.set_alarm),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = AssessmentTitleColor,
                    modifier = Modifier.weight(1f)
                )
                CloseChip(onClick = onDismiss)
            }
            Spacer(Modifier.height(10.dp))
            SleepTimeWheel(
                selectedMinutes = alarmMinutes,
                onSelected = { alarmMinutes = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            )
            Spacer(Modifier.height(10.dp))
            ManualTimeEntry(minutes = alarmMinutes, onChange = { alarmMinutes = it })
            Spacer(Modifier.height(14.dp))
            AlarmSettingRow(
                label = stringResource(R.string.repeat),
                value = repeatLabel(repeat),
                onClick = { showRepeat = true }
            )
            Spacer(Modifier.height(10.dp))
            AlarmSettingRow(
                label = stringResource(R.string.sound),
                value = soundTitle,
                onClick = { showSound = true }
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SleepDialogButton(
                    text = stringResource(R.string.cancel),
                    background = DialogCancelBg,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                SleepDialogButton(
                    text = stringResource(R.string.save),
                    background = SleepPurple,
                    onClick = {
                        onSave(alarmMinutes, repeat, weekdays.toList().sorted(), soundId)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun AlarmRepeatDialog(
    selectedRepeat: String,
    selectedWeekdays: Set<Int>,
    onDismiss: () -> Unit,
    onSave: (repeat: String, weekdays: Set<Int>) -> Unit
) {
    var repeat by remember { mutableStateOf(selectedRepeat) }
    var days by remember { mutableStateOf(selectedWeekdays) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
                .shadow(24.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.set_alarm),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = AssessmentTitleColor,
                    modifier = Modifier.weight(1f)
                )
                CloseChip(onClick = onDismiss)
            }
            Spacer(Modifier.height(14.dp))

            RepeatOptionRow(
                label = stringResource(R.string.repeat_only_once),
                selected = repeat == "only_once",
                onClick = { repeat = "only_once" }
            )
            Spacer(Modifier.height(10.dp))
            RepeatOptionRow(
                label = stringResource(R.string.repeat_every_day),
                selected = repeat == "every_day",
                onClick = { repeat = "every_day" }
            )
            Spacer(Modifier.height(10.dp))
            RepeatOptionRow(
                label = stringResource(R.string.repeat_every_week),
                selected = repeat == "every_week",
                onClick = { repeat = "every_week" }
            )

            if (repeat == "every_week") {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DayLabels.forEachIndexed { index, label ->
                        val selected = index in days
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (selected) SleepPurple else OptionBg)
                                .clickable {
                                    days = if (selected) days - index else days + index
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontFamily = SourceSansPro,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (selected) Color.White else AssessmentTitleColor
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            SleepDialogButton(
                text = stringResource(R.string.save),
                background = SleepPurple,
                onClick = { onSave(repeat, days) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun AlarmSoundDialog(
    sounds: List<SleepSound>,
    loading: Boolean,
    selectedSoundId: String,
    onDismiss: () -> Unit,
    onSave: (id: String, title: String) -> Unit
) {
    var selectedId by remember { mutableStateOf(selectedSoundId) }
    val fallback = listOf(
        SleepSound("bright_sunrise", "Bright Sunrise", 138, "02:18")
    )
    val items = sounds.ifEmpty { fallback }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
                .shadow(24.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.alarm_sound),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = AssessmentTitleColor,
                    modifier = Modifier.weight(1f)
                )
                CloseChip(onClick = onDismiss)
            }
            Spacer(Modifier.height(14.dp))

            if (loading && sounds.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = SleepPurple)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.forEach { sound ->
                        val selected = sound.id == selectedId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(OptionBg)
                                .clickable { selectedId = sound.id }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFE0E0E4))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sound.title,
                                    fontFamily = SourceSansPro,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (selected) SleepPurple else AssessmentTitleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = sound.durationDisplay.ifBlank {
                                        formatSoundDuration(sound.durationSeconds)
                                    },
                                    fontFamily = SourceSansPro,
                                    fontSize = 12.sp,
                                    color = if (selected) SleepPurple else TextSecondary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .then(
                                        if (selected) Modifier.border(
                                            1.5.dp,
                                            SleepPurple,
                                            RoundedCornerShape(50)
                                        ) else Modifier.background(Color(0xFFD8D8DC))
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = stringResource(if (selected) R.string.applied else R.string.apply),
                                    fontFamily = SourceSansPro,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (selected) SleepPurple else Color.White
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            SleepDialogButton(
                text = stringResource(R.string.save),
                background = SleepPurple,
                onClick = {
                    val chosen = items.firstOrNull { it.id == selectedId } ?: items.first()
                    onSave(chosen.id, chosen.title)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun EnterManuallySleepDialog(
    onDismiss: () -> Unit,
    onSave: (fellMinutes: Int, wakeMinutes: Int, dateMillis: Long) -> Unit
) {
    val now = remember { Calendar.getInstance() }
    // Starts at the latest night that has ended: 23:00 to 07:00, dated the day the user went
    // to bed (yesterday, or the day before when it isn't 7 am yet).
    var fellMinutes by remember { mutableIntStateOf(23 * 60) }
    var wakeMinutes by remember { mutableIntStateOf(7 * 60) }
    var dateMillis by remember {
        val daysBack = if (now.get(Calendar.HOUR_OF_DAY) < 7) -2 else -1
        val bedDay = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, daysBack) }
        mutableStateOf(startOfDayMillis(bedDay.timeInMillis))
    }
    var editing by remember { mutableStateOf<ManualField?>(null) }

    when (val field = editing) {
        ManualField.FellSleep -> {
            BedTimePickerDialog(
                title = stringResource(R.string.fell_sleep),
                initialMinutes = fellMinutes,
                onDismiss = { editing = null },
                onSave = {
                    fellMinutes = it
                    editing = null
                }
            )
        }
        ManualField.WakeUp -> {
            BedTimePickerDialog(
                title = stringResource(R.string.wake_up),
                initialMinutes = wakeMinutes,
                onDismiss = { editing = null },
                onSave = {
                    wakeMinutes = it
                    editing = null
                }
            )
        }
        ManualField.Date -> {
            // Simple ± day stepper dialog style reuse: cycle nearby days via time wheel not needed.
            // Use a compact date chooser with prev/next.
            DateStepperDialog(
                initialMillis = dateMillis,
                onDismiss = { editing = null },
                onSave = {
                    dateMillis = it
                    editing = null
                }
            )
        }
        null -> Unit
    }

    if (editing != null) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .shadow(24.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .padding(horizontal = 18.dp, vertical = 22.dp)
        ) {
            Text(
                text = stringResource(R.string.enter_manually),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = AssessmentTitleColor
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ManualFieldColumn(
                    label = stringResource(R.string.fell_sleep),
                    value = minutesToDisplay(fellMinutes),
                    onClick = { editing = ManualField.FellSleep },
                    modifier = Modifier.weight(1f)
                )
                ManualFieldColumn(
                    label = stringResource(R.string.wake_up),
                    value = minutesToDisplay(wakeMinutes),
                    onClick = { editing = ManualField.WakeUp },
                    modifier = Modifier.weight(1f)
                )
                ManualFieldColumn(
                    label = stringResource(R.string.date),
                    value = formatDateShort(dateMillis),
                    onClick = { editing = ManualField.Date },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SleepDialogButton(
                    text = stringResource(R.string.cancel),
                    background = DialogCancelBg,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                SleepDialogButton(
                    text = stringResource(R.string.save),
                    background = SleepPurple,
                    onClick = { onSave(fellMinutes, wakeMinutes, dateMillis) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private enum class ManualField { FellSleep, WakeUp, Date }

@Composable
private fun DateStepperDialog(
    initialMillis: Long,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    var millis by remember { mutableStateOf(startOfDayMillis(initialMillis)) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 36.dp)
                .fillMaxWidth()
                .shadow(24.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.date),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AssessmentTitleColor
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(OptionBg)
                        .clickable { millis -= 24L * 60L * 60L * 1000L },
                    contentAlignment = Alignment.Center
                ) {
                    Text("<", fontWeight = FontWeight.Bold, color = AssessmentTitleColor)
                }
                Text(
                    text = formatDateShort(millis),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = SleepPurple,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(OptionBg)
                        .clickable { millis += 24L * 60L * 60L * 1000L },
                    contentAlignment = Alignment.Center
                ) {
                    Text(">", fontWeight = FontWeight.Bold, color = AssessmentTitleColor)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SleepDialogButton(
                    text = stringResource(R.string.cancel),
                    background = DialogCancelBg,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                SleepDialogButton(
                    text = stringResource(R.string.save),
                    background = SleepPurple,
                    onClick = { onSave(millis) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ManualFieldColumn(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = AssessmentTitleColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .border(1.5.dp, SleepPurple, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(FieldBg)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = value,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = AssessmentTitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SleepTimeWheel(
    selectedMinutes: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val itemHeight = 44.dp
    val visible = 3
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = selectedMinutes.coerceIn(0, 1439)
    )
    val fling = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()

    LaunchedEffect(listState) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val center = layout.viewportStartOffset +
                (layout.viewportEndOffset - layout.viewportStartOffset) / 2
            layout.visibleItemsInfo.minByOrNull {
                kotlin.math.abs((it.offset + it.size / 2) - center)
            }?.index
        }
            .distinctUntilChanged()
            .collect { index ->
                if (index != null) onSelected(index.coerceIn(0, 1439))
            }
    }

    LaunchedEffect(Unit) {
        scope.launch {
            listState.scrollToItem(selectedMinutes.coerceIn(0, 1439))
        }
    }

    // Follow a time typed in the boxes below (only while the user isn't scrolling).
    LaunchedEffect(selectedMinutes) {
        if (!listState.isScrollInProgress && listState.firstVisibleItemIndex != selectedMinutes) {
            listState.scrollToItem(selectedMinutes.coerceIn(0, 1439))
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        LazyColumn(
            state = listState,
            flingBehavior = fling,
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                vertical = itemHeight * ((visible - 1) / 2)
            )
        ) {
            items(1440) { minutes ->
                val selected = minutes == selectedMinutes
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = minutesToWheelLabel(minutes),
                        fontFamily = SourceSansPro,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        fontSize = if (selected) 28.sp else 16.sp,
                        color = if (selected) SleepPurple else TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun AlarmSettingRow(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, SleepPurple.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF7F5FF))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label  $value",
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = AssessmentTitleColor,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            painter = painterResource(R.drawable.ic_arrow_forward),
            contentDescription = null,
            tint = AssessmentTitleColor,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun RepeatOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected) Modifier.border(1.5.dp, SleepPurple, RoundedCornerShape(14.dp))
                else Modifier
            )
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color.White else OptionBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = if (selected) SleepPurple else AssessmentTitleColor,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (selected) SleepPurple else Color.Transparent)
                .border(
                    1.5.dp,
                    if (selected) SleepPurple else Color(0xFFC5C5C8),
                    RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }
    }
}

@Composable
private fun CloseChip(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(OptionBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_close),
            contentDescription = stringResource(R.string.cancel),
            tint = AssessmentTitleColor,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun SleepDialogButton(
    text: String,
    background: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = Color.White
        )
    }
}

@Composable
private fun repeatLabel(repeat: String): String = when (repeat) {
    "only_once" -> stringResource(R.string.repeat_only_once)
    "every_week" -> stringResource(R.string.repeat_every_week)
    else -> stringResource(R.string.repeat_every_day)
}

fun minutesToHhMm(minutes: Int): String {
    val m = ((minutes % 1440) + 1440) % 1440
    val h = m / 60
    val min = m % 60
    return "%02d:%02d".format(Locale.US, h, min)
}

fun minutesToDisplay(minutes: Int): String {
    val m = ((minutes % 1440) + 1440) % 1440
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, m / 60)
        set(Calendar.MINUTE, m % 60)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return SimpleDateFormat("h:mm a", Locale.US).format(cal.time).uppercase(Locale.US)
}

private fun minutesToWheelLabel(minutes: Int): String {
    val m = ((minutes % 1440) + 1440) % 1440
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, m / 60)
        set(Calendar.MINUTE, m % 60)
    }
    return SimpleDateFormat("hh : mm a", Locale.US).format(cal.time).lowercase(Locale.US)
}

fun parseHhMmToMinutes(raw: String): Int {
    return try {
        val cleaned = raw.trim().take(5)
        val parts = cleaned.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        (h.coerceIn(0, 23) * 60 + m.coerceIn(0, 59))
    } catch (_: Exception) {
        22 * 60
    }
}

fun startOfDayMillis(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

fun formatDateShort(millis: Long): String =
    SimpleDateFormat("MM/dd/yy", Locale.US).format(millis)

fun formatDateApi(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(millis)

fun toIsoDateTime(dateMillis: Long, minutesOfDay: Int): String {
    val cal = Calendar.getInstance().apply {
        timeInMillis = startOfDayMillis(dateMillis)
        add(Calendar.MINUTE, minutesOfDay)
    }
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
    return sdf.format(cal.time)
}

private fun formatSoundDuration(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(Locale.US, m, s)
}

/**
 * Type the time instead of scrolling: hour (1–12), minute (0–59) and AM/PM.
 * Valid input updates [minutes] right away and the wheel above follows it.
 */
@Composable
private fun ManualTimeEntry(minutes: Int, onChange: (Int) -> Unit) {
    val hour24 = minutes / 60
    val minute = minutes % 60
    val isPm = hour24 >= 12
    val hour12 = (hour24 % 12).let { if (it == 0) 12 else it }

    var hourText by remember { mutableStateOf(hour12.toString()) }
    var minuteText by remember { mutableStateOf("%02d".format(minute)) }
    var hourFocused by remember { mutableStateOf(false) }
    var minuteFocused by remember { mutableStateOf(false) }

    // Keep the boxes in step with the wheel, except while the user is typing in them.
    LaunchedEffect(minutes) {
        if (!hourFocused) hourText = hour12.toString()
        if (!minuteFocused) minuteText = "%02d".format(minute)
    }

    fun commit(h12: Int, m: Int, pm: Boolean) {
        val h24 = (h12 % 12) + if (pm) 12 else 0
        onChange(h24 * 60 + m)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.type_time),
            fontFamily = SourceSansPro,
            fontSize = 13.sp,
            color = TextSecondary
        )
        Spacer(Modifier.width(10.dp))
        TimeNumberBox(
            value = hourText,
            onValueChange = { text ->
                val digits = text.filter(Char::isDigit).take(2)
                hourText = digits
                digits.toIntOrNull()?.takeIf { it in 1..12 }?.let { commit(it, minute, isPm) }
            },
            onFocusChange = { focused ->
                hourFocused = focused
                if (!focused) hourText = hour12.toString()
            }
        )
        Text(
            text = ":",
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = AssessmentTitleColor,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        TimeNumberBox(
            value = minuteText,
            onValueChange = { text ->
                val digits = text.filter(Char::isDigit).take(2)
                minuteText = digits
                digits.toIntOrNull()?.takeIf { it in 0..59 }?.let { commit(hour12, it, isPm) }
            },
            onFocusChange = { focused ->
                minuteFocused = focused
                if (!focused) minuteText = "%02d".format(minute)
            }
        )
        Spacer(Modifier.width(8.dp))
        listOf(false to "AM", true to "PM").forEach { (pm, label) ->
            val selected = pm == isPm
            Box(
                modifier = Modifier
                    .padding(start = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) SleepPurple else OptionBg)
                    .clickable { if (!selected) commit(hour12, minute, pm) }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = label,
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (selected) Color.White else AssessmentTitleColor
                )
            }
        }
    }
}

@Composable
private fun TimeNumberBox(
    value: String,
    onValueChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit
) {
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
            imeAction = androidx.compose.ui.text.input.ImeAction.Done
        ),
        textStyle = androidx.compose.ui.text.TextStyle(
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = AssessmentTitleColor,
            textAlign = TextAlign.Center
        ),
        modifier = Modifier
            .width(48.dp)
            .height(40.dp)
            .border(1.5.dp, SleepPurple, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(FieldBg)
            .onFocusChanged { onFocusChange(it.isFocused) }
            .padding(top = 8.dp),
    )
}
