package com.pro.aifitnesstracker.ui.screens

import com.pro.aifitnesstracker.data.NutritionCache
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.ClientIdStore
import com.pro.aifitnesstracker.data.foodscan.FoodScanApi
import com.pro.aifitnesstracker.data.foodscan.ScanDayTotals
import com.pro.aifitnesstracker.data.meal.DayNutrition
import com.pro.aifitnesstracker.data.meal.MealPlanApi
import com.pro.aifitnesstracker.data.meal.MealPlanDay
import com.pro.aifitnesstracker.data.meal.MealType
import com.pro.aifitnesstracker.data.nutrition.WaterIntakeStore
import com.pro.aifitnesstracker.data.nutrition.WaterSettings
import com.pro.aifitnesstracker.data.nutrition.formatLiters
import androidx.compose.ui.draw.rotate
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.BrandPrimary
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.ui.theme.TextSecondary
import com.pro.aifitnesstracker.util.rethrowIfCancellation
import com.pro.aifitnesstracker.util.runCatchingCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.Locale

/** Nutrition tab content. The daily-nutrition sheet is drawn by the host so it can cover the tab bar. */
@Composable
fun NutritionScreen(
    selectedDayIndex: Int,
    onSelectDay: (Int) -> Unit,
    onOpenScanFood: () -> Unit,
    onOpenMealPlanner: (dayIndex: Int) -> Unit,
    onEditDailyNutrition: (plan: MealPlanDay?) -> Unit,
    waterSettings: WaterSettings,
    onEditWater: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val api = remember { MealPlanApi() }
    val scanApi = remember { FoodScanApi() }
    val clientId = remember { ClientIdStore.getOrCreate(context) }
    val days = rememberPlannerDays()
    val selectedDay = days[selectedDayIndex.coerceIn(days.indices)]
    // From the setup answers and weight; the tab is rebuilt when the user comes back to it.
    val targets = remember { nutritionTargets(context) }

    // The last result for the day shows at once; the request below refreshes it.
    var dayPlan by remember { mutableStateOf(NutritionCache.day(clientId, selectedDay.apiDate)) }
    // Food scanned and logged today; it counts toward the day on top of the day's meals.
    var scanTotals by remember(selectedDay.apiDate) {
        mutableStateOf(if (selectedDay.isToday) NutritionCache.scans(clientId, selectedDay.apiDate) else null)
    }
    var loading by remember { mutableStateOf(true) }
    var waterMl by remember(selectedDay.apiDate) {
        mutableIntStateOf(WaterIntakeStore.intakeMl(context, selectedDay.apiDate))
    }

    LaunchedEffect(selectedDay.apiDate) {
        NutritionCache.day(clientId, selectedDay.apiDate)?.let { dayPlan = it }
        loading = true
        try {
            coroutineScope {
                // Scans are logged as they're eaten, so only today can have any.
                val scans = async {
                    if (!selectedDay.isToday) return@async null
                    runCatchingCancellable { scanApi.dayTotals(clientId, selectedDay.apiDate) }.getOrNull()
                        ?: scanTotals
                }
                try {
                    dayPlan = api.getDay(clientId, selectedDay.apiDate)
                } catch (e: Exception) {
                    e.rethrowIfCancellation()
                    Toast.makeText(
                        context,
                        e.message ?: context.getString(R.string.meal_load_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                scanTotals = scans.await()
            }
        } finally {
            loading = false
        }
    }

    val plan = dayPlan?.takeIf { it.planDate.isBlank() || it.planDate == selectedDay.apiDate }

    Column(
        modifier = modifier
            .background(MealScreenGradient)
            .verticalScroll(rememberScrollState())
    ) {
        Spacer(Modifier.height(8.dp))
        NutritionHeader(onOpenSettings = onOpenSettings, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(16.dp))
        MealDateStrip(
            days = days,
            selectedIndex = selectedDayIndex,
            onSelect = onSelectDay,
            contentPadding = PaddingValues(horizontal = 20.dp)
        )

        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.your_daily_nutrition),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = AssessmentTitleColor,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onEditDailyNutrition(plan) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.edit_button),
                        contentDescription = stringResource(R.string.edit_daily_nutrition),
                        tint = ActionBlue,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            DailyNutritionCard(
                dateLabel = selectedDay.longLabel,
                isToday = selectedDay.isToday,
                nutrition = plan?.nutrition,
                scans = scanTotals,
                targets = targets,
                loading = loading && plan == null
            )

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FoodActionCard(
                    title = stringResource(R.string.scan_your_food),
                    subtitle = stringResource(R.string.scan_food_sub),
                    button = stringResource(R.string.scan_now),
                    buttonIconRes = R.drawable.scan_now,
                    imageRes = R.drawable.scan_food,
                    imageWidthFraction = 0.42f,
                    onClick = onOpenScanFood,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                FoodActionCard(
                    title = stringResource(R.string.meal_planer),
                    subtitle = stringResource(R.string.meal_planer_sub),
                    button = stringResource(R.string.plan_now),
                    buttonIconRes = R.drawable.plan_now,
                    imageRes = R.drawable.meal_planner,
                    imageWidthFraction = 0.49f,
                    onClick = { onOpenMealPlanner(selectedDayIndex) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Spacer(Modifier.height(16.dp))
            WaterCard(
                intakeMl = waterMl,
                settings = waterSettings,
                onChange = { waterMl = WaterIntakeStore.setIntakeMl(context, selectedDay.apiDate, it) },
                onEdit = onEditWater
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun NutritionHeader(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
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
            text = stringResource(R.string.nav_nutrition),
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            color = AssessmentTitleColor,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(BrandPrimary)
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
}

@Composable
private fun DailyNutritionCard(
    dateLabel: String,
    isToday: Boolean,
    nutrition: DayNutrition?,
    scans: ScanDayTotals?,
    targets: NutritionTargets,
    loading: Boolean
) {
    // The day's meals plus anything scanned and logged today.
    val kcal = ((nutrition?.caloriesKcal ?: 0.0) + (scans?.kcal ?: 0.0)).toInt()
    val proteinG = (nutrition?.proteinG ?: 0.0) + (scans?.proteinG ?: 0.0)
    val carbsG = (nutrition?.carbsG ?: 0.0) + (scans?.carbsG ?: 0.0)
    val fatG = (nutrition?.fatG ?: 0.0) + (scans?.fatG ?: 0.0)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MealPurple)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Text(
            text = dateLabel,
            fontFamily = SourceSansPro,
            fontSize = 13.sp,
            color = Color.White.copy(alpha = 0.85f)
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(if (isToday) R.string.today_nutrition else R.string.day_nutrition),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            // What's left of the day's calorie goal, e.g. "1,450 kcal left to eat".
            val leftKcal = targets.kcal - kcal
            Text(
                text = when {
                    loading -> ""
                    leftKcal > 0 && !isToday -> stringResource(R.string.kcal_left_to_plan, leftKcal)
                    leftKcal > 0 -> stringResource(R.string.kcal_left_to_eat, leftKcal)
                    leftKcal == 0 -> stringResource(R.string.kcal_goal_reached)
                    else -> stringResource(R.string.kcal_over_goal, -leftKcal)
                },
                fontFamily = SourceSansPro,
                fontSize = 12.sp,
                color = Color.White,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CalorieRing(
                kcal = kcal,
                goal = targets.kcal,
                // Later days only have planned meals; today also counts logged scans.
                caption = stringResource(if (isToday) R.string.kcal_today else R.string.kcal_planned),
                loading = loading
            )
            Spacer(Modifier.width(18.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                MacroBar(stringResource(R.string.macro_protein), proteinG, targets.proteinG)
                MacroBar(stringResource(R.string.macro_carbs), carbsG, targets.carbsG)
                MacroBar(stringResource(R.string.macro_fats), fatG, targets.fatG)
            }
        }
        if (targets != NutritionTargets.Default) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.nutrition_targets_note),
                fontFamily = SourceSansPro,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.8f)
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun CalorieRing(kcal: Int, goal: Int, caption: String, loading: Boolean) {
    val progress = (kcal.toFloat() / goal).coerceIn(0f, 1f)
    Box(modifier = Modifier.size(136.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2
            val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(
                color = Color.White.copy(alpha = 0.3f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke)
            )
            if (progress > 0f) {
                drawArc(
                    color = Color.White,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        if (loading) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.kcal_progress, kcal, goal),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = caption,
                    fontFamily = SourceSansPro,
                    fontSize = 13.sp,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun MacroBar(label: String, valueG: Double, goalG: Int) {
    val progress = (valueG / goalG).toFloat().coerceIn(0f, 1f)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.macro_progress, valueG.toInt(), goalG),
                fontFamily = SourceSansPro,
                fontSize = 12.sp,
                color = Color.White
            )
        }
        Spacer(Modifier.height(6.dp))
        ProgressTrack(
            progress = progress,
            track = Color.White.copy(alpha = 0.3f),
            fill = Color.White,
            height = 6
        )
    }
}

@Composable
private fun ProgressTrack(progress: Float, track: Color, fill: Color, height: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(50))
            .background(track)
    ) {
        if (progress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(fill)
            )
        }
    }
}

@Composable
private fun WaterCard(
    intakeMl: Int,
    settings: WaterSettings,
    onChange: (Int) -> Unit,
    onEdit: () -> Unit
) {
    val serving = settings.servingMl
    val servingsDone = intakeMl / serving
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White)
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    color = ActionBlue,
                    topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(14.dp.toPx()),
                    style = Stroke(
                        width = stroke,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                    )
                )
            }
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onEdit)
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.water),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AssessmentTitleColor,
                modifier = Modifier.weight(1f)
            )
            Icon(
                painter = painterResource(R.drawable.ic_back_chevron),
                contentDescription = stringResource(R.string.edit_water),
                tint = Color(0xFF8A8A8F),
                modifier = Modifier
                    .size(16.dp)
                    .rotate(180f)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.water_glass),
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(6.dp))
            val current = formatLiters(intakeMl / 1000.0)
            val total = formatLiters(settings.goalMl / 1000.0)
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AssessmentTitleColor)) {
                        append(current)
                    }
                    append(" / ${total}L")
                },
                fontFamily = SourceSansPro,
                fontSize = 12.sp,
                color = TextSecondary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.water_glasses, servingsDone, settings.goalServings),
                fontFamily = SourceSansPro,
                fontSize = 12.sp,
                color = AssessmentTitleColor
            )
        }
        Spacer(Modifier.height(8.dp))
        ProgressTrack(
            progress = (intakeMl.toFloat() / settings.goalMl).coerceIn(0f, 1f),
            track = Color(0xFFE4E4E7),
            fill = ActionBlue,
            height = 7
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            WaterButton(
                iconRes = R.drawable.ic_minus,
                description = stringResource(R.string.water_remove_glass),
                enabled = intakeMl > 0,
                onClick = { onChange((intakeMl - serving).coerceAtLeast(0)) },
                modifier = Modifier.weight(1f)
            )
            WaterButton(
                iconRes = R.drawable.ic_plus,
                description = stringResource(R.string.water_add_glass),
                enabled = true,
                onClick = { onChange(intakeMl + serving) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun WaterButton(
    iconRes: Int,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0xFFEFEFF1))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = description,
            tint = if (enabled) AssessmentTitleColor else Color(0xFFB0B0B5),
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Bottom sheet listing the day's meal plan. Empty slots / "Add Meal" start the add-a-meal flow,
 * filled slots open Choose a Recipe for that meal; "Save Changes" closes the sheet.
 */
@Composable
fun DailyNutritionSheet(
    visible: Boolean,
    plan: MealPlanDay?,
    onDismiss: () -> Unit,
    onAddMeal: (MealType) -> Unit,
    onOpenMeal: (MealType) -> Unit
) {
    if (visible) BackHandler(onBack = onDismiss)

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
    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val maxSheetHeight = maxHeight * 0.88f
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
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
                        text = stringResource(R.string.daily_nutrition),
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
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.your_meal_plan),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = AssessmentTitleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MealPurpleLight)
                            .clickable {
                                val firstEmpty = MealType.entries.firstOrNull { plan?.slots?.get(it) == null }
                                onAddMeal(firstEmpty ?: MealType.Breakfast)
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.add_meal),
                            fontFamily = SourceSansPro,
                            fontSize = 13.sp,
                            color = MealPurple
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    MealType.entries.forEach { type ->
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(type.labelRes()),
                            fontFamily = SourceSansPro,
                            fontSize = 13.sp,
                            color = AssessmentTitleColor
                        )
                        Spacer(Modifier.height(8.dp))
                        val slot = plan?.slots?.get(type)
                        if (slot != null) {
                            MealRecipeCard(
                                title = slot.title,
                                caloriesKcal = slot.caloriesKcal,
                                ingredientCount = slot.ingredientCount,
                                thumbnailUrl = slot.thumbnailUrl,
                                onClick = { onOpenMeal(type) },
                                trailing = { ChevronRight() }
                            )
                        } else {
                            EmptyMealSlotCard(mealType = type, onClick = { onAddMeal(type) })
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }

                Spacer(Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MealPurple)
                        .clickable(onClick = onDismiss),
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
}
