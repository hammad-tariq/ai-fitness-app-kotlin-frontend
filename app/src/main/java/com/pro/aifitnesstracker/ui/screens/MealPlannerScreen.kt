package com.pro.aifitnesstracker.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.ClientIdStore
import com.pro.aifitnesstracker.data.meal.MealPlanApi
import com.pro.aifitnesstracker.data.meal.MealPlanDay
import com.pro.aifitnesstracker.data.meal.MealPlanSlot
import com.pro.aifitnesstracker.data.meal.MealType
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.util.rethrowIfCancellation
import java.util.Calendar

internal enum class AddMealOption { ChooseRecipe, CreateOwn }

/** Opens the planner straight on a sub-screen; leaving that sub-screen closes the planner. */
internal data class MealPlannerEntry(val option: AddMealOption, val mealType: MealType)

/** Saves a [MealPlannerEntry] as "ChooseRecipe|Lunch". */
internal val MealPlannerEntrySaver = Saver<MealPlannerEntry?, String>(
    save = { entry -> entry?.let { "${it.option.name}|${it.mealType.name}" } },
    restore = { saved ->
        val option = AddMealOption.entries.firstOrNull { it.name == saved.substringBefore('|') }
        val type = MealType.entries.firstOrNull { it.name == saved.substringAfter('|') }
        if (option != null && type != null) MealPlannerEntry(option, type) else null
    }
)

@Composable
fun MealPlannerScreen(
    onBack: () -> Unit,
    initialDayIndex: Int = 0,
    modifier: Modifier = Modifier,
    /**
     * When set, the planner is closed right after a meal is added (recipe, own meal or scan) and
     * this is called with the strip index of the day it was added to, or null if outside the strip.
     */
    onMealAdded: ((dayIndex: Int?) -> Unit)? = null
) = MealPlannerContent(onBack, initialDayIndex, modifier, onMealAdded, entry = null)

@Composable
internal fun MealPlannerContent(
    onBack: () -> Unit,
    initialDayIndex: Int,
    modifier: Modifier = Modifier,
    onMealAdded: ((dayIndex: Int?) -> Unit)?,
    entry: MealPlannerEntry?
) {
    val context = LocalContext.current
    val api = remember { MealPlanApi() }
    val clientId = remember { ClientIdStore.getOrCreate(context) }
    val days = rememberPlannerDays()

    var selectedDayIndex by remember { mutableIntStateOf(initialDayIndex.coerceIn(days.indices)) }
    var dayPlan by remember { mutableStateOf<MealPlanDay?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var sheetMealType by remember { mutableStateOf<MealType?>(null) }
    var chooseRecipeFor by remember {
        mutableStateOf(entry?.takeIf { it.option == AddMealOption.ChooseRecipe }?.mealType)
    }
    var createMealFor by remember {
        mutableStateOf(
            entry?.takeIf { it.option == AddMealOption.CreateOwn }?.let {
                it.mealType to Calendar.getInstance().apply { time = days[selectedDayIndex].date }
            }
        )
    }
    var scanFor by remember { mutableStateOf<Pair<MealType, String>?>(null) }
    var showYourMeals by remember { mutableStateOf(false) }
    var scanAdded by remember { mutableStateOf(false) }
    var detailSlot by remember { mutableStateOf<MealPlanSlot?>(null) }

    val selectedDay = days[selectedDayIndex]

    fun calendarFor(dayIndex: Int): Calendar =
        Calendar.getInstance().apply { time = days[dayIndex].date }

    /** Closes every sub-screen and reloads the plan, following [planDate] if it's in the strip. */
    fun finishAdding(planDate: String?) {
        scanFor = null
        createMealFor = null
        chooseRecipeFor = null
        val addedDayIndex = days.indexOfFirst { it.apiDate == planDate }.takeIf { it >= 0 }
        if (onMealAdded != null) {
            onMealAdded(addedDayIndex)
            return
        }
        addedDayIndex?.let { selectedDayIndex = it }
        refreshKey++
    }

    // Sub-screens, top-most first.
    scanFor?.let { (type, planDate) ->
        BackHandler { scanFor = null }
        ScanFoodScreen(
            onBack = {
                // ScanFoodScreen calls onBack both after a successful add and on plain back.
                if (scanAdded) finishAdding(planDate) else scanFor = null
                scanAdded = false
            },
            onAddToMeal = { result ->
                api.addEntryFromScan(
                    clientId = clientId,
                    planDate = planDate,
                    mealType = type,
                    title = result.title,
                    caloriesKcal = result.totalKcal,
                    proteinG = result.macros.proteinG,
                    carbsG = result.macros.carbsG,
                    fatG = result.macros.fatG,
                    fiberG = result.macros.fiberG,
                    ingredientCount = result.items.size
                )
                scanAdded = true
            }
        )
        return
    }

    createMealFor?.let { (type, date) ->
        CreateMealScreen(
            initialMealType = type,
            initialDate = date,
            onBack = {
                // Opened directly (not via Choose a Recipe): leaving it closes the planner.
                if (entry != null && chooseRecipeFor == null) onBack() else createMealFor = null
            },
            onSaved = { planDate, savedType ->
                // Nothing is planned yet: show the recipe list (built-in + saved) so the user picks.
                createMealFor = null
                days.indexOfFirst { it.apiDate == planDate }.takeIf { it >= 0 }
                    ?.let { selectedDayIndex = it }
                chooseRecipeFor = savedType
            },
            onScanFood = { scanType, planDate -> scanFor = scanType to planDate }
        )
        return
    }

    if (showYourMeals) {
        YourMealsScreen(
            onBack = {
                showYourMeals = false
                refreshKey++
            },
            onCreateOwnMeal = {
                showYourMeals = false
                createMealFor = MealType.Breakfast to calendarFor(selectedDayIndex)
            }
        )
        return
    }

    detailSlot?.let { slot ->
        RecipeDetailScreen(
            recipeId = slot.recipeId ?: return@let,
            onBack = { detailSlot = null },
            modifier = modifier,
            action = RecipeDetailAction(
                label = stringResource(R.string.change_meal),
                onClick = {
                    detailSlot = null
                    chooseRecipeFor = slot.mealType
                }
            )
        )
        return
    }

    chooseRecipeFor?.let { type ->
        ChooseRecipeScreen(
            initialMealType = type,
            initialDayIndex = selectedDayIndex,
            onBack = { dayIndex ->
                if (entry != null) {
                    onBack()
                } else {
                    chooseRecipeFor = null
                    selectedDayIndex = dayIndex
                    refreshKey++
                }
            },
            onCreateOwnMeal = { mealType, dayIndex ->
                createMealFor = mealType to calendarFor(dayIndex)
            },
            onAdded = onMealAdded?.let { callback ->
                { dayIndex: Int ->
                    chooseRecipeFor = null
                    callback(dayIndex)
                }
            }
        )
        return
    }

    LaunchedEffect(selectedDayIndex, refreshKey) {
        loading = true
        try {
            dayPlan = api.getDay(clientId, days[selectedDayIndex].apiDate)
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            Toast.makeText(
                context,
                e.message ?: context.getString(R.string.meal_load_failed),
                Toast.LENGTH_LONG
            ).show()
        } finally {
            loading = false
        }
    }

    LightStatusBarEffect()

    val plan = dayPlan?.takeIf { it.planDate.isBlank() || it.planDate == selectedDay.apiDate }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MealScreenGradient)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                MealHeader(
                    title = stringResource(R.string.meal_planner),
                    onBack = onBack,
                    trailing = {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MealPurple)
                                .clickable { showYourMeals = true }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.your_meals),
                                fontFamily = SourceSansPro,
                                fontSize = 14.sp,
                                color = Color.White
                            )
                        }
                    }
                )
            }
            Spacer(Modifier.height(20.dp))
            MealDateStrip(
                days = days,
                selectedIndex = selectedDayIndex,
                onSelect = { selectedDayIndex = it }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                Spacer(Modifier.height(20.dp))
                NutritionSummaryCard(
                    dateLabel = selectedDay.longLabel,
                    isToday = selectedDay.isToday,
                    plan = plan,
                    loading = loading && plan == null
                )
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            if (selectedDay.isToday) R.string.todays_meal_plan else R.string.meal_plan
                        ),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = AssessmentTitleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MealPurpleLight)
                            .clickable {
                                val firstEmpty = MealType.entries.firstOrNull { plan?.slots?.get(it) == null }
                                sheetMealType = firstEmpty ?: MealType.Breakfast
                            }
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.add_meal),
                            fontFamily = SourceSansPro,
                            fontSize = 14.sp,
                            color = MealPurple
                        )
                    }
                }

                if (plan == null && loading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MealPurple)
                    }
                } else {
                    MealType.entries.forEach { type ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(type.labelRes()),
                            fontFamily = SourceSansPro,
                            fontSize = 15.sp,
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
                                // Recipes open their full details; scanned meals have no recipe to show.
                                onClick = {
                                    if (slot.recipeId != null) detailSlot = slot else chooseRecipeFor = type
                                },
                                trailing = { ChevronRight() }
                            )
                        } else {
                            EmptyMealSlotCard(
                                mealType = type,
                                onClick = { sheetMealType = type }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        AddMealSheet(
            mealType = sheetMealType,
            dayLabel = selectedDay.shortLabel,
            onDismiss = { sheetMealType = null },
            onContinue = { option, type ->
                sheetMealType = null
                when (option) {
                    AddMealOption.ChooseRecipe -> chooseRecipeFor = type
                    AddMealOption.CreateOwn -> createMealFor = type to calendarFor(selectedDayIndex)
                }
            }
        )
    }
}

@Composable
private fun NutritionSummaryCard(
    dateLabel: String,
    isToday: Boolean,
    plan: MealPlanDay?,
    loading: Boolean
) {
    val nutrition = plan?.nutrition
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MealPurple)
            .padding(horizontal = 28.dp, vertical = 22.dp)
    ) {
        Text(
            text = dateLabel,
            fontFamily = SourceSansPro,
            fontSize = 14.sp,
            color = Color.White
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(if (isToday) R.string.today_nutrition else R.string.day_nutrition),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = when {
                    nutrition == null -> ""
                    // The server's own status_text reads "meals have Data.", so the app words it.
                    else -> stringResource(
                        R.string.meals_have_data,
                        nutrition.mealsWithData,
                        nutrition.mealsTotal
                    )
                },
                fontFamily = SourceSansPro,
                fontSize = 13.sp,
                color = Color.White
            )
        }
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val placeholder = if (loading) "…" else "0"
            NutritionTile(
                value = nutrition?.let { "${it.caloriesKcal.toInt()}Kcal" } ?: placeholder,
                label = stringResource(R.string.meal_calories),
                modifier = Modifier.weight(1f)
            )
            NutritionTile(
                value = nutrition?.let { formatGrams(it.proteinG) } ?: placeholder,
                label = stringResource(R.string.meal_protein),
                modifier = Modifier.weight(1f)
            )
            NutritionTile(
                value = nutrition?.let { formatGrams(it.carbsG) } ?: placeholder,
                label = stringResource(R.string.meal_carbs),
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun NutritionTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .height(108.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = value,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = AssessmentTitleColor,
            maxLines = 1
        )
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontSize = 14.sp,
            color = AssessmentTitleColor
        )
    }
}

@Composable
internal fun EmptyMealSlotCard(mealType: MealType, onClick: () -> Unit) {
    val mealName = stringResource(mealType.labelRes())
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x14000000))
            .clip(shape)
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MealPurpleLight),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_plus),
                contentDescription = null,
                tint = MealPurple,
                modifier = Modifier.size(52.dp)
            )
        }
        Spacer(Modifier.width(18.dp))
        Text(
            text = buildAnnotatedString {
                append(stringResource(R.string.nothing_planned))
                append(" ")
                withStyle(SpanStyle(color = MealPurple, fontWeight = FontWeight.Bold, fontSize = 18.sp)) {
                    append(stringResource(R.string.add_meal_type, mealName))
                }
            },
            fontFamily = SourceSansPro,
            fontSize = 14.sp,
            color = AssessmentTitleColor,
            modifier = Modifier.weight(1f)
        )
        ChevronRight()
    }
}

@Composable
internal fun AddMealSheet(
    mealType: MealType?,
    dayLabel: String,
    onDismiss: () -> Unit,
    onContinue: (AddMealOption, MealType) -> Unit
) {
    // Remember the last non-null type so the exit animation keeps its content.
    var lastType by remember { mutableStateOf(MealType.Breakfast) }
    if (mealType != null) lastType = mealType
    var option by remember(mealType) { mutableStateOf(AddMealOption.ChooseRecipe) }

    if (mealType != null) BackHandler(onBack = onDismiss)

    AnimatedVisibility(visible = mealType != null, enter = fadeIn(), exit = fadeOut()) {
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
            visible = mealType != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Color.White)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE4E4E7))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.close),
                            tint = Color(0xFF8A8A8F),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.add_a_meal),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = AssessmentTitleColor
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.add_meal_for, dayLabel, stringResource(lastType.labelRes())),
                    fontFamily = SourceSansPro,
                    fontSize = 16.sp,
                    color = AssessmentTitleColor
                )
                Spacer(Modifier.height(24.dp))
                AddMealOptionRow(
                    iconRes = R.drawable.ic_document,
                    title = stringResource(R.string.choose_a_recipe),
                    subtitle = stringResource(R.string.choose_a_recipe_sub),
                    selected = option == AddMealOption.ChooseRecipe,
                    onClick = { option = AddMealOption.ChooseRecipe }
                )
                Spacer(Modifier.height(14.dp))
                AddMealOptionRow(
                    iconRes = R.drawable.ic_diet_fork,
                    title = stringResource(R.string.create_your_own_meal),
                    subtitle = stringResource(R.string.create_your_own_meal_sub),
                    selected = option == AddMealOption.CreateOwn,
                    onClick = { option = AddMealOption.CreateOwn }
                )
                Spacer(Modifier.height(48.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MealPurple)
                        .clickable { onContinue(option, lastType) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.continue_text),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun AddMealOptionRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val content = if (selected) AssessmentTitleColor else Color(0xFF8A8A8F)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Color(0xFFF0F6FF) else Color(0xFFE4E4E7))
            .then(if (selected) Modifier.border(1.dp, MealPurple, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (selected) MealPurple else Color(0xFF8A8A8F),
            modifier = Modifier.size(52.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column {
            Text(
                text = title,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = content
            )
            Text(
                text = subtitle,
                fontFamily = SourceSansPro,
                fontSize = 14.sp,
                color = if (selected) Color(0xFF52525B) else Color(0xFFA1A1AA)
            )
        }
    }
}
