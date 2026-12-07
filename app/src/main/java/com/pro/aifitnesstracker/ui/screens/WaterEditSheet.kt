package com.pro.aifitnesstracker.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.nutrition.WaterIntakeStore
import com.pro.aifitnesstracker.data.nutrition.WaterSettings
import com.pro.aifitnesstracker.data.nutrition.formatLiters
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.data.nutrition.WaterReminder
import java.text.DateFormat
import java.util.Calendar
import kotlin.math.ceil
import kotlin.math.roundToInt

private val WaterFieldBg = Color(0xFFEFEFF1)
private val WaterCancelGrey = Color(0xFFC4C4C7)
private val PresetServingsMl = listOf(250, 500)

private enum class WaterDialog { None, CustomServing, DailyGoal }

/** "Edit Water" bottom sheet: serving size, number of servings, daily goal and reminders. */
@Composable
fun EditWaterSheet(
    visible: Boolean,
    settings: WaterSettings,
    onDismiss: () -> Unit,
    onSave: (WaterSettings) -> Unit
) {
    val context = LocalContext.current

    // Draft values, reset every time the sheet opens.
    var servingMl by remember { mutableIntStateOf(settings.servingMl) }
    var goalMl by remember { mutableIntStateOf(settings.goalMl) }
    var servingsText by remember { mutableStateOf(settings.goalServings.toString()) }
    var remindersOn by remember { mutableStateOf(settings.remindersOn) }
    var dialog by remember { mutableStateOf(WaterDialog.None) }
    LaunchedEffect(visible) {
        if (visible) {
            servingMl = settings.servingMl
            goalMl = settings.goalMl
            servingsText = settings.goalServings.toString()
            remindersOn = settings.remindersOn
            dialog = WaterDialog.None
        }
    }

    fun syncServings() {
        servingsText = ceil(goalMl.toDouble() / servingMl).toInt().coerceAtLeast(1).toString()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        remindersOn = granted
        if (!granted) {
            Toast.makeText(context, R.string.water_notification_permission, Toast.LENGTH_LONG).show()
        }
    }

    fun toggleReminders(on: Boolean) {
        val needsPermission = on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            remindersOn = on
        }
    }

    fun save() {
        val servings = servingsText.toIntOrNull()
        if (servings == null || servings < 1) {
            Toast.makeText(context, R.string.water_servings_invalid, Toast.LENGTH_SHORT).show()
            return
        }
        onSave(WaterSettings(servingMl = servingMl, goalMl = goalMl, remindersOn = remindersOn))
    }

    if (visible && dialog == WaterDialog.None) BackHandler(onBack = onDismiss)

    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x66000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(Color.White)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.edit_water),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = AssessmentTitleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE4E4E7))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.close),
                            tint = Color(0xFF8A8A8F),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SheetLabel(stringResource(R.string.serving_size))
                Spacer(Modifier.height(8.dp))
                val isCustom = servingMl !in PresetServingsMl
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PresetServingsMl.forEach { ml ->
                        ServingTile(
                            label = stringResource(R.string.serving_ml, ml),
                            subLabel = null,
                            selected = servingMl == ml,
                            onClick = {
                                servingMl = ml
                                syncServings()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    ServingTile(
                        label = stringResource(R.string.serving_custom),
                        subLabel = if (isCustom) stringResource(R.string.serving_ml, servingMl) else null,
                        selected = isCustom,
                        onClick = { dialog = WaterDialog.CustomServing },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(16.dp))
                SheetLabel(stringResource(R.string.number_of_servings))
                Spacer(Modifier.height(8.dp))
                WaterTextField(
                    value = servingsText,
                    onValueChange = { text ->
                        val digits = text.filter(Char::isDigit).take(3)
                        servingsText = digits
                        digits.toIntOrNull()?.takeIf { it >= 1 }?.let { n ->
                            goalMl = (n * servingMl).coerceIn(
                                WaterIntakeStore.MIN_GOAL_ML,
                                WaterIntakeStore.MAX_GOAL_ML
                            )
                        }
                    },
                    placeholder = "",
                    keyboardType = KeyboardType.Number
                )

                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SheetLabel(stringResource(R.string.daily_goal), modifier = Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.daily_goal_liters, formatLiters(goalMl / 1000.0)),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = AssessmentTitleColor
                    )
                    Box(
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { dialog = WaterDialog.DailyGoal },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.edit_button),
                            contentDescription = stringResource(R.string.edit),
                            tint = ActionBlue,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        SheetLabel(stringResource(R.string.water_notification))
                        Text(
                            text = if (remindersOn) {
                                stringResource(
                                    R.string.water_notification_schedule,
                                    WaterReminder.INTERVAL_HOURS,
                                    formatHourOfDay(WaterReminder.FIRST_HOUR),
                                    formatHourOfDay(WaterReminder.LAST_HOUR)
                                )
                            } else {
                                stringResource(R.string.water_notification_off, WaterReminder.INTERVAL_HOURS)
                            },
                            fontFamily = SourceSansPro,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            color = Color(0xFF71717A)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = remindersOn,
                        onCheckedChange = ::toggleReminders,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ActionBlue,
                            checkedBorderColor = ActionBlue,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFFD4D4D8),
                            uncheckedBorderColor = Color(0xFFD4D4D8)
                        )
                    )
                }

                Spacer(Modifier.height(20.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ActionBlue)
                        .clickable(onClick = ::save),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.save_changes),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = Color.White
                    )
                }
            }
        }
    }

    when (dialog) {
        WaterDialog.CustomServing -> WaterValueDialog(
            title = stringResource(R.string.custom_water_intake),
            initialValue = if (servingMl !in PresetServingsMl) servingMl.toString() else "",
            placeholder = stringResource(R.string.custom_water_hint),
            unit = stringResource(R.string.unit_ml),
            keyboardType = KeyboardType.Number,
            onCancel = { dialog = WaterDialog.None },
            onSave = { text ->
                val ml = text.toIntOrNull()
                if (ml == null || ml !in WaterIntakeStore.MIN_SERVING_ML..WaterIntakeStore.MAX_SERVING_ML) {
                    Toast.makeText(
                        context,
                        context.getString(
                            R.string.water_serving_invalid,
                            WaterIntakeStore.MIN_SERVING_ML,
                            WaterIntakeStore.MAX_SERVING_ML
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    servingMl = ml
                    syncServings()
                    dialog = WaterDialog.None
                }
            }
        )

        WaterDialog.DailyGoal -> WaterValueDialog(
            title = stringResource(R.string.daily_goal),
            initialValue = formatLiters(goalMl / 1000.0),
            placeholder = stringResource(R.string.daily_goal_hint),
            unit = stringResource(R.string.unit_liter),
            keyboardType = KeyboardType.Decimal,
            onCancel = { dialog = WaterDialog.None },
            onSave = { text ->
                val ml = text.replace(',', '.').toDoubleOrNull()?.let { (it * 1000).roundToInt() }
                if (ml == null || ml !in WaterIntakeStore.MIN_GOAL_ML..WaterIntakeStore.MAX_GOAL_ML) {
                    Toast.makeText(
                        context,
                        context.getString(
                            R.string.water_goal_invalid,
                            formatLiters(WaterIntakeStore.MIN_GOAL_ML / 1000.0),
                            formatLiters(WaterIntakeStore.MAX_GOAL_ML / 1000.0)
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    goalMl = ml
                    syncServings()
                    dialog = WaterDialog.None
                }
            }
        )

        WaterDialog.None -> Unit
    }
}

@Composable
private fun SheetLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontFamily = SourceSansPro,
        fontSize = 13.sp,
        color = AssessmentTitleColor,
        modifier = modifier
    )
}

@Composable
private fun ServingTile(
    label: String,
    subLabel: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .height(88.dp)
            .clip(shape)
            .background(Color.White)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) ActionBlue else Color(0xFFBDBDC2),
                shape = shape
            )
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.water_glass),
            contentDescription = null,
            modifier = Modifier.size(30.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 12.sp,
            color = AssessmentTitleColor
        )
        if (subLabel != null) {
            Text(
                text = subLabel,
                fontFamily = SourceSansPro,
                fontSize = 10.sp,
                color = ActionBlue
            )
        }
    }
}

@Composable
private fun WaterTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    unit: String? = null,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(WaterFieldBg)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    fontFamily = SourceSansPro,
                    fontSize = 14.sp,
                    color = Color(0xFFA1A1AA)
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = SourceSansPro,
                    fontSize = 14.sp,
                    color = AssessmentTitleColor
                ),
                cursorBrush = SolidColor(ActionBlue),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            )
        }
        if (unit != null) {
            Text(
                text = unit,
                fontFamily = SourceSansPro,
                fontSize = 14.sp,
                color = AssessmentTitleColor
            )
        }
    }
}

/** Small centered card with one input and Cancel / Save, used for custom serving and daily goal. */
@Composable
private fun WaterValueDialog(
    title: String,
    initialValue: String,
    placeholder: String,
    unit: String,
    keyboardType: KeyboardType,
    onCancel: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Text(
                text = title,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AssessmentTitleColor
            )
            Spacer(Modifier.height(14.dp))
            WaterTextField(
                value = text,
                onValueChange = { input ->
                    text = input.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                },
                placeholder = placeholder,
                keyboardType = keyboardType,
                unit = unit,
                focusRequester = focusRequester
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End)
            ) {
                DialogPill(stringResource(R.string.cancel), WaterCancelGrey, onCancel)
                DialogPill(stringResource(R.string.save), ActionBlue) { onSave(text.trim()) }
            }
        }
    }
}

@Composable
private fun DialogPill(text: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(88.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(color)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = Color.White
        )
    }
}

/** 8 -> "8:00 AM" (or "08:00" on 24-hour locales). */
private fun formatHourOfDay(hour: Int): String {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
    }
    return DateFormat.getTimeInstance(DateFormat.SHORT).format(cal.time)
}
