package com.pro.aifitnesstracker.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.meal.MealPlanDay
import com.pro.aifitnesstracker.data.meal.MealType
import com.pro.aifitnesstracker.data.nutrition.WaterIntakeStore
import com.pro.aifitnesstracker.data.nutrition.WaterReminder
import com.pro.aifitnesstracker.steps.StepCounterTracker
import com.pro.aifitnesstracker.steps.StepCounterUiState
import com.pro.aifitnesstracker.ui.components.ChartRange
import com.pro.aifitnesstracker.ui.theme.AIFitnessTrackerTheme
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentBg
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.BrandPrimary
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.ui.theme.TextSecondary
import kotlinx.coroutines.flow.drop
import androidx.compose.ui.res.pluralStringResource

private enum class WeightSetupStep {
    None,
    Current,
    Target
}

private const val WorkoutTabIndex = 1
private const val NutritionTabIndex = 2
private const val ProgressTabIndex = 3
private const val AiCoachTabIndex = 4

/** Heights of the Home dashboard sections, worked out for this screen and font size. */
internal data class DashboardSizes(
    val hero: Dp,
    val steps: Dp,
    val miniCards: Dp,
    val workouts: Dp,
    val food: Dp,
    /** Everything stacked, including headers and gaps. */
    val total: Dp
)

/**
 * Each section first gets what its text and buttons need (from the real font sizes, so a
 * larger system font gets more room), then the space left on screen is shared out by weight.
 * Pictures and charts stretch into that extra space; the food cards get the smallest share.
 */
internal fun dashboardSizes(available: Dp, layout: HomeLayout, density: Density): DashboardSizes =
    with(density) {
        /** Height of one line of text at [size] sp, following the system font scale. */
        fun line(size: Float, lineHeight: Float = 1.3f): Float = (size * lineHeight).sp.toDp().value

        val hero = 20f + line(13f) + line(16f) + 6f + 4f + 4f + line(12f) + 8f + (line(12f, 1.2f) + 12f) + 2f
        val stepsLeft = maxOf(42f, line(14f) + line(12f)) + 8f + line(11f) + 10f
        val stepsRight = layout.ringSize.value * 1.85f + line(11f, 1.2f)
        val steps = 20f + maxOf(stepsLeft, stepsRight)
        val mini = 10f + line(layout.miniTitle.value, 1f) + 4f + 8f + 18f +
            line(layout.miniValue.value, 1f) + line(layout.miniCaption.value, 1f)
        val workouts = 20f + line(12f, 1.17f) * 2 + line(12f) + 4f + maxOf(18f, line(10f, 1f) + 6f)
        val food = 18f + line(12f) + line(11f, 1.27f) * 2 + 6f + (line(12f) + 12f) + 20f + 6f
        val mins = listOf(hero, steps, mini, workouts, food)
        val weights = listOf(1.2f, 0.9f, 1.3f, 1.1f, 0.5f)

        val sectionTitle = line(layout.sectionTitle.value, 1.35f) + 4f
        val fixed = layout.gap.value * 6 + 36f + sectionTitle * 2 + 10f
        val extra = (available.value - fixed - mins.sum()).coerceAtLeast(0f)
        val heights = mins.mapIndexed { i, min -> min + extra * weights[i] / weights.sum() }
        DashboardSizes(
            hero = heights[0].dp,
            steps = heights[1].dp,
            miniCards = heights[2].dp,
            workouts = heights[3].dp,
            food = heights[4].dp,
            total = (fixed + heights.sum()).dp
        )
    }

private data class HomeTab(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int
)

internal data class HomeLayout(
    val gap: Dp,
    val clusterWidth: Dp,
    val ringSize: Dp,
    val miniTitle: TextUnit,
    val miniValue: TextUnit,
    val miniCaption: TextUnit,
    val sectionTitle: TextUnit
)

private data class HomeWorkout(
    @StringRes val titleRes: Int,
    /** The program the card opens; its exercise count is shown on the card. */
    val programId: String,
    @DrawableRes val imageRes: Int,
    val background: Color,
    val buttonColor: Color,
    val imageFraction: Float
)

private val homeWorkouts = listOf(
    HomeWorkout(R.string.full_body_workout, "full_body", R.drawable.full_body_workout, Color(0xFFA29BF0), Color(0xFF5F59A1), 0.52f),
    HomeWorkout(R.string.upper_body_workout, "upper_body", R.drawable.upper_body_workout, Color(0xFFF59494), Color(0xFFBA6767), 0.54f),
    HomeWorkout(R.string.lower_body_workout, "lower_body", R.drawable.lower_body_workout, Color(0xFF82C9B5), Color(0xFF63B49D), 0.46f),
    HomeWorkout(R.string.abs_core_workout, "abs_core", R.drawable.abs_work_out, Color(0xFF48A7D6), Color(0xFF1D79A7), 0.48f),
    HomeWorkout(R.string.fat_loss_hiit, "fat_loss", R.drawable.fat_loss, Color(0xFFF3B477), Color(0xFFE39345), 0.58f),
    HomeWorkout(R.string.muscle_building, "muscle_building", R.drawable.muscle_building, Color(0xFFB69AE8), Color(0xFF9271CE), 0.50f),
    HomeWorkout(R.string.recovery_stretching, "recovery", R.drawable.recovery_exe, Color(0xFF85C7E8), Color(0xFF68B5DB), 0.66f),
    HomeWorkout(R.string.yoga_flexibility, "yoga", R.drawable.yoga, Color(0xFFA4C6A0), Color(0xFF8AB585), 0.50f)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Where the user is in the app is saved, so coming back after Android closed the app in
    // the background (or after a rotation) reopens the same screen instead of Home.
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showStepsDaily by rememberSaveable { mutableStateOf(false) }
    var showWeightProgress by rememberSaveable { mutableStateOf(false) }
    var showActivity by rememberSaveable { mutableStateOf(false) }
    var showScanFood by rememberSaveable { mutableStateOf(false) }
    var showSleepTracker by rememberSaveable { mutableStateOf(false) }
    var showMealPlanner by rememberSaveable { mutableStateOf(false) }
    var mealPlannerDayIndex by rememberSaveable { mutableIntStateOf(0) }
    var nutritionDayIndex by rememberSaveable { mutableIntStateOf(0) }
    // The daily nutrition sheet shows a plan loaded from the server, so it is not restored.
    var showNutritionSheet by remember { mutableStateOf(false) }
    var nutritionSheetPlan by remember { mutableStateOf<MealPlanDay?>(null) }
    var addMealSheetType by rememberSaveable { mutableStateOf<MealType?>(null) }
    var mealPlannerEntry by rememberSaveable(stateSaver = MealPlannerEntrySaver) {
        mutableStateOf<MealPlannerEntry?>(null)
    }
    val nutritionDays = rememberPlannerDays()
    var waterSettings by remember { mutableStateOf(WaterIntakeStore.settings(context)) }
    var showEditWater by remember { mutableStateOf(false) }
    var showExitScreen by rememberSaveable { mutableStateOf(false) }
    var workoutStack by rememberSaveable(stateSaver = WorkoutStackSaver) {
        mutableStateOf(emptyList<WorkoutRoute>())
    }
    var showAssessment by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var profile by remember { mutableStateOf(WorkoutPlanStore.loadProfile(context)) }

    /** Opens the meal planner straight on [entry] for the day selected in the Nutrition tab. */
    fun openMealPlannerFrom(entry: MealPlannerEntry) {
        showNutritionSheet = false
        mealPlannerEntry = entry
        mealPlannerDayIndex = nutritionDayIndex
        showMealPlanner = true
    }
    var weightSetupStep by rememberSaveable { mutableStateOf(WeightSetupStep.None) }
    var pendingCurrentWeight by rememberSaveable { mutableStateOf<Float?>(null) }
    var weightState by remember { mutableStateOf(WeightStore.load(context)) }
    // Every change to the weight tracker is written to the device.
    LaunchedEffect(Unit) {
        snapshotFlow { weightState }.drop(1).collect { WeightStore.save(context, it) }
    }
    val stepState by StepCounterTracker.state.collectAsStateWithLifecycle()
    // Ask for the step permissions once, not again after every rotation or return to Home.
    var askedStepPermissions by rememberSaveable { mutableStateOf(false) }

    fun startStepTracking() {
        StepCounterTracker.start(context)
    }

    fun hasStepPermissions(): Boolean {
        val recognitionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED
        val notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        return recognitionGranted && notificationsGranted
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val denied = result.filterValues { granted -> !granted }.keys
        if (denied.isEmpty()) {
            startStepTracking()
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.step_permission_needed),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    LaunchedEffect(Unit) {
        StepCounterTracker.init(context)
        if (hasStepPermissions()) {
            startStepTracking()
        } else if (!askedStepPermissions) {
            askedStepPermissions = true
            val needed = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(Manifest.permission.ACTIVITY_RECOGNITION)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (needed.isNotEmpty()) {
                permissionLauncher.launch(needed.toTypedArray())
            } else {
                startStepTracking()
            }
        }
    }

    LaunchedEffect(stepState.sensorAvailable) {
        if (!stepState.sensorAvailable && stepState.isTracking) {
            Toast.makeText(
                context,
                context.getString(R.string.step_sensor_unavailable),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun openWeightActivity() {
        val needsSetup = weightState.currentWeightKg == null || weightState.targetWeightKg == null
        if (needsSetup) {
            pendingCurrentWeight = null
            weightSetupStep = WeightSetupStep.Current
        } else {
            showWeightProgress = true
        }
    }

    if (showStepsDaily) {
        BackHandler { showStepsDaily = false }
        StepsDailyScreen(
            initialGoal = stepState.goal,
            onBack = { showStepsDaily = false },
            onSetGoal = { goal ->
                StepCounterTracker.updateGoal(context, goal)
                showStepsDaily = false
            }
        )
        return
    }
    if (showWeightProgress) {
        BackHandler { showWeightProgress = false }
        WeightProgressScreen(
            state = weightState,
            onStateChange = { weightState = it },
            onBack = { showWeightProgress = false }
        )
        return
    }
    if (showActivity) {
        BackHandler { showActivity = false }
        ActivityScreen(
            onBack = { showActivity = false },
            stepState = stepState,
            // Start Workout jumps to the Workout tab to pick a session.
            onStartWorkout = {
                showActivity = false
                selectedTab = WorkoutTabIndex
            }
        )
        return
    }
    if (showScanFood) {
        BackHandler { showScanFood = false }
        ScanFoodHomeScreen(onBack = { showScanFood = false })
        return
    }
    if (showSleepTracker) {
        BackHandler { showSleepTracker = false }
        SleepTrackerScreen(onBack = { showSleepTracker = false })
        return
    }
    if (showMealPlanner) {
        fun closeMealPlanner() {
            showMealPlanner = false
            mealPlannerEntry = null
        }
        BackHandler { closeMealPlanner() }
        MealPlannerContent(
            onBack = { closeMealPlanner() },
            initialDayIndex = mealPlannerDayIndex,
            // Opened from the Nutrition tab: go straight back there once a meal is added.
            onMealAdded = if (selectedTab == NutritionTabIndex) {
                { dayIndex ->
                    dayIndex?.let { nutritionDayIndex = it }
                    closeMealPlanner()
                }
            } else {
                null
            },
            entry = mealPlannerEntry
        )
        return
    }
    val workoutPlan = remember(profile) { profile?.let { buildWorkoutPlan(it) } }
    // Re-read finished sessions whenever a workout flow closes.
    val planCard = remember(profile, workoutStack.isEmpty()) {
        PlanCardState(
            plan = workoutPlan,
            week = profile?.let { WorkoutPlanStore.weekNumber(it) } ?: 1,
            completed = WorkoutPlanStore.completedThisWeek(context)
        )
    }
    // Calories use the real body weight: latest log, else the tracker value, else the assessment answer.
    LaunchedEffect(profile, weightState) {
        val kg = weightState.logs.firstOrNull()?.weightKg
            ?: weightState.currentWeightKg
            ?: profile?.weightKg?.toFloat()
        if (kg != null) UserBody.weightKg = kg
    }
    fun openPlanSession(index: Int) {
        workoutStack = listOf(WorkoutRoute.PlanSession(index))
    }
    if (showAssessment) {
        AssessmentFlow(
            onFinish = { answers ->
                WorkoutPlanStore.saveProfile(context, answers)
                profile = answers
                showAssessment = false
            },
            onExit = { showAssessment = false }
        )
        return
    }
    if (workoutStack.isNotEmpty()) {
        WorkoutFlowHost(
            stack = workoutStack,
            onStackChange = { workoutStack = it }
        )
        return
    }
    if (showSettings) {
        SettingsScreen(
            stepGoal = stepState.goal,
            onEditStepGoal = { showStepsDaily = true },
            onOpenWorkoutSetting = { workoutStack = listOf(WorkoutRoute.Settings) },
            onBack = { showSettings = false }
        )
        return
    }
    if (showExitScreen) {
        BackHandler { showExitScreen = false }
        ExitScreen(
            weightState = weightState,
            planCard = planCard,
            onBackToHome = { showExitScreen = false },
            onTakeAssessment = {
                showExitScreen = false
                showAssessment = true
            },
            onOpenSession = {
                showExitScreen = false
                openPlanSession(it)
            },
            onOpenWeightProgress = {
                showExitScreen = false
                openWeightActivity()
            },
            onOpenActivity = {
                showExitScreen = false
                showActivity = true
            },
            onOpenSleepTracker = {
                showExitScreen = false
                showSleepTracker = true
            },
            onLeave = { (context as? Activity)?.finish() }
        )
        return
    }
    // Back on another tab returns to Home; back on Home asks before leaving the app.
    BackHandler {
        if (selectedTab != 0) selectedTab = 0 else showExitScreen = true
    }
    val tabs = listOf(
        HomeTab(R.string.nav_home, R.drawable.home),
        HomeTab(R.string.nav_workout, R.drawable.workout),
        HomeTab(R.string.nav_nutrition, R.drawable.nutrition),
        HomeTab(R.string.nav_progress, R.drawable.progress),
        HomeTab(R.string.nav_ai_coach, R.drawable.ai_coach)
    )

    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        val previous = controller?.isAppearanceLightStatusBars ?: false
        controller?.isAppearanceLightStatusBars = true
        onDispose { controller?.isAppearanceLightStatusBars = previous }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AssessmentBg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (selectedTab == AiCoachTabIndex) {
                AiCoachScreen(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else if (selectedTab == WorkoutTabIndex) {
                WorkoutScreen(
                    onOpenFocusArea = { workoutStack = listOf(WorkoutRoute.FocusAreaList(it)) },
                    onOpenPickForYou = { workoutStack = listOf(WorkoutRoute.PickForYou) },
                    onOpenProgram = { workoutStack = listOf(WorkoutRoute.Program(it)) },
                    onOpenWarmups = { workoutStack = listOf(WorkoutRoute.Warmups) },
                    onOpenCreateYourOwn = { workoutStack = listOf(WorkoutRoute.CreateYourOwn) },
                    onOpenSettings = { showSettings = true },
                    onOpenCustomWorkout = { workoutStack = listOf(WorkoutRoute.CustomProgram(it)) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else if (selectedTab == ProgressTabIndex) {
                ProgressScreen(
                    weightState = weightState,
                    onWeightStateChange = { weightState = it },
                    stepState = stepState,
                    onStartWorkout = { selectedTab = WorkoutTabIndex },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else if (selectedTab == NutritionTabIndex) {
                NutritionScreen(
                    selectedDayIndex = nutritionDayIndex,
                    onSelectDay = { nutritionDayIndex = it },
                    onOpenScanFood = { showScanFood = true },
                    onOpenMealPlanner = { dayIndex ->
                        mealPlannerDayIndex = dayIndex
                        showMealPlanner = true
                    },
                    onEditDailyNutrition = { plan ->
                        nutritionSheetPlan = plan
                        showNutritionSheet = true
                    },
                    onOpenSettings = { showSettings = true },
                    waterSettings = waterSettings,
                    onEditWater = { showEditWater = true },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                HomeDashboard(
                    onSetDailyGoal = { showStepsDaily = true },
                    onOpenWeightProgress = { openWeightActivity() },
                    onOpenActivity = { showActivity = true },
                    onOpenScanFood = { showScanFood = true },
                    onOpenSleepTracker = { showSleepTracker = true },
                    onOpenProgram = { workoutStack = listOf(WorkoutRoute.Program(it)) },
                    planCard = planCard,
                    onTakeAssessment = { showAssessment = true },
                    onOpenSession = ::openPlanSession,
                    onOpenSettings = { showSettings = true },
                    onOpenMealPlanner = {
                        mealPlannerDayIndex = 0
                        showMealPlanner = true
                    },
                    weightState = weightState,
                    stepState = stepState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                )
            }
            // Hide the tab bar while typing so the coach input sits right above the keyboard.
            if (!WindowInsets.isImeVisible) Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(top = 6.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val selected = index == selectedTab
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable { selectedTab = index }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = stringResource(tab.labelRes),
                            tint = if (selected) BrandPrimary else Color(0xFFB0B0B5),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(tab.labelRes),
                            fontFamily = SourceSansPro,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 10.sp,
                            color = if (selected) BrandPrimary else Color(0xFFB0B0B5)
                        )
                    }
                }
            }
        }

        DailyNutritionSheet(
            visible = showNutritionSheet && selectedTab == NutritionTabIndex,
            plan = nutritionSheetPlan,
            onDismiss = { showNutritionSheet = false },
            onAddMeal = { type ->
                showNutritionSheet = false
                addMealSheetType = type
            },
            onOpenMeal = { type -> openMealPlannerFrom(MealPlannerEntry(AddMealOption.ChooseRecipe, type)) }
        )

        EditWaterSheet(
            visible = showEditWater && selectedTab == NutritionTabIndex,
            settings = waterSettings,
            onDismiss = { showEditWater = false },
            onSave = { updated ->
                waterSettings = WaterIntakeStore.saveSettings(context, updated)
                WaterReminder.apply(context, waterSettings.remindersOn)
                showEditWater = false
            }
        )

        // Nutrition → Add a meal → Choose a Recipe / Create Your Own Meal.
        AddMealSheet(
            mealType = addMealSheetType.takeIf { selectedTab == NutritionTabIndex },
            dayLabel = nutritionDays[nutritionDayIndex.coerceIn(nutritionDays.indices)].shortLabel,
            onDismiss = { addMealSheetType = null },
            onContinue = { option, type ->
                addMealSheetType = null
                openMealPlannerFrom(MealPlannerEntry(option, type))
            }
        )

        if (weightSetupStep != WeightSetupStep.None) {
            WeightPickerDialog(
                mode = if (weightSetupStep == WeightSetupStep.Current) {
                    WeightPickerMode.Current
                } else {
                    WeightPickerMode.Target
                },
                initialWeightKg = if (weightSetupStep == WeightSetupStep.Current) {
                    weightState.currentWeightKg
                } else {
                    weightState.targetWeightKg
                },
                onDismiss = {
                    pendingCurrentWeight = null
                    weightSetupStep = WeightSetupStep.None
                },
                onConfirm = { kg ->
                    if (weightSetupStep == WeightSetupStep.Current) {
                        pendingCurrentWeight = kg
                        weightSetupStep = WeightSetupStep.Target
                    } else {
                        weightState = weightState.copy(
                            currentWeightKg = pendingCurrentWeight ?: weightState.currentWeightKg,
                            targetWeightKg = kg
                        )
                        pendingCurrentWeight = null
                        weightSetupStep = WeightSetupStep.None
                        showWeightProgress = true
                    }
                }
            )
        }
    }
}

@Composable
private fun HomeDashboard(
    onSetDailyGoal: () -> Unit,
    onOpenWeightProgress: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenScanFood: () -> Unit,
    onOpenSleepTracker: () -> Unit,
    onOpenMealPlanner: () -> Unit,
    onOpenProgram: (String) -> Unit,
    planCard: PlanCardState,
    onTakeAssessment: () -> Unit,
    onOpenSession: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    weightState: WeightTrackerState,
    stepState: StepCounterUiState,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val contentWidth = maxWidth
        val layout = remember(maxWidth, maxHeight) {
            val h = maxHeight.value
            val w = maxWidth.value
            val scale = ((h / 720f) * (w / 392f)).coerceIn(0.88f, 1.2f)
            HomeLayout(
                gap = (6f * scale).dp,
                clusterWidth = (w * 0.38f).coerceIn(118f, 156f).dp,
                ringSize = (34f * scale).coerceIn(30f, 40f).dp,
                miniTitle = (10f * scale).sp,
                miniValue = (13f * scale).sp,
                miniCaption = (10f * scale).sp,
                sectionTitle = (14f * scale).sp
            )
        }
        val density = LocalDensity.current
        val sizes = remember(maxHeight, layout, density) {
            dashboardSizes(available = maxHeight, layout = layout, density = density)
        }
        // Normally everything fits and this does not scroll. Only on a very small screen with a
        // very large system font is the page allowed to scroll instead of cutting buttons off.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .height(maxOf(maxHeight, sizes.total))
        ) {
            Spacer(modifier = Modifier.height(layout.gap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.ai_fitness_icon),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.brand_name),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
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

            Spacer(modifier = Modifier.height(layout.gap))
            HeroWorkoutCard(
                card = planCard,
                onTakeAssessment = onTakeAssessment,
                onOpenSession = onOpenSession,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sizes.hero)
            )

            Spacer(modifier = Modifier.height(layout.gap))
            Text(
                text = stringResource(R.string.step_counter),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = layout.sectionTitle,
                color = AssessmentTitleColor
            )
            Spacer(modifier = Modifier.height(4.dp))
            StepCounterCard(
                clusterWidth = layout.clusterWidth,
                ringSize = layout.ringSize,
                stepState = stepState,
                onSetDailyGoal = onSetDailyGoal,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sizes.steps)
            )

            Spacer(modifier = Modifier.height(layout.gap))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sizes.miniCards),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WeightProgressMiniCard(
                    layout = layout,
                    weightState = weightState,
                    onClick = onOpenWeightProgress,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                ActivityMiniCard(
                    layout = layout,
                    onClick = onOpenActivity,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                SleepMiniCard(
                    layout = layout,
                    onClick = onOpenSleepTracker,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Spacer(modifier = Modifier.height(layout.gap))
            Text(
                text = stringResource(R.string.work_out),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = layout.sectionTitle,
                color = AssessmentTitleColor
            )
            Spacer(modifier = Modifier.height(4.dp))
            val workoutGap = 8.dp
            val workoutCardWidth = (contentWidth - workoutGap) / 2
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sizes.workouts),
                horizontalArrangement = Arrangement.spacedBy(workoutGap)
            ) {
                items(homeWorkouts, key = { it.programId }) { workout ->
                    val count = WorkoutCatalog.program(workout.programId)?.exerciseIds?.size ?: 0
                    WorkoutSeriesCard(
                        title = stringResource(workout.titleRes),
                        subtitle = pluralStringResource(R.plurals.workout_exercise_count, count, count),
                        background = workout.background,
                        buttonColor = workout.buttonColor,
                        imageRes = workout.imageRes,
                        imageFraction = workout.imageFraction,
                        onStart = { onOpenProgram(workout.programId) },
                        modifier = Modifier
                            .fillParentMaxHeight()
                            .width(workoutCardWidth)
                    )
                }
            }

            Spacer(modifier = Modifier.height(layout.gap))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sizes.food)
                    .padding(bottom = 6.dp),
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
                    onClick = onOpenMealPlanner,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
internal fun HeroWorkoutCard(
    card: PlanCardState,
    onTakeAssessment: () -> Unit,
    onOpenSession: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val plan = card.plan
    val next = card.next
    val total = plan?.sessions?.size ?: 0
    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFFD4C8FF), Color(0xFFB7A4FF)))
            )
            .clickable {
                when {
                    plan == null -> onTakeAssessment()
                    else -> onOpenSession(next?.index ?: 0)
                }
            }
    ) {
        // Picture takes about a third of the card on any screen width; text stays clear of it.
        val imageWidth = maxWidth * 0.34f
        Image(
            painter = painterResource(R.drawable.main_screen_work),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxHeight()
                .width(imageWidth)
                .offset(x = 8.dp),
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)
        ) {
            Column(modifier = Modifier.padding(end = imageWidth * 0.83f)) {
                Text(
                    text = if (plan == null) {
                        stringResource(R.string.plan_card_label_empty)
                    } else {
                        stringResource(R.string.plan_card_label, plan.name, card.week)
                    },
                    fontFamily = SourceSansPro,
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.95f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        plan == null -> stringResource(R.string.plan_card_title_empty)
                        next == null -> stringResource(R.string.plan_card_week_done)
                        else -> next.title
                    },
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (plan == null) {
                    Text(
                        text = stringResource(R.string.plan_card_sub_empty),
                        fontFamily = SourceSansPro,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        color = Color.White
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.35f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (total > 0) card.done / total.toFloat() else 0f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(Color.White)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row {
                        if (next != null) {
                            Text("${next.minutes}min", fontFamily = SourceSansPro, fontSize = 12.sp, color = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("${next.kcal}kcal", fontFamily = SourceSansPro, fontSize = 12.sp, color = Color.White)
                        } else {
                            Text(
                                stringResource(R.string.plan_card_sessions_done, total),
                                fontFamily = SourceSansPro,
                                fontSize = 12.sp,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        // Sessions finished this week, e.g. "1/4".
                        Text("${card.done}/$total", fontFamily = SourceSansPro, fontSize = 12.sp, color = Color.White)
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .padding(bottom = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ActionBlue)
                    .clickable {
                        when {
                            plan == null -> onTakeAssessment()
                            else -> onOpenSession(next?.index ?: 0)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = stringResource(
                        when {
                            plan == null -> R.string.take_assessment
                            next == null -> R.string.train_again
                            card.done == 0 -> R.string.start_workout
                            else -> R.string.continue_workout
                        }
                    ),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun StepCounterCard(
    clusterWidth: Dp,
    ringSize: Dp,
    stepState: StepCounterUiState,
    onSetDailyGoal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = cardShape,
                ambientColor = Color(0x26000000),
                spotColor = Color(0x1A000000)
            )
            .clip(cardShape)
            .background(Color.White)
            .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RingIcon(
                    iconRes = R.drawable.steps,
                    progress = stepState.progress,
                    ringColor = ActionBlue,
                    trackColor = Color(0xFFD6E8FF),
                    size = 42.dp,
                    iconSize = 16.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = stringResource(
                            R.string.steps_progress_value,
                            stepState.steps,
                            stepState.goal
                        ),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = AssessmentTitleColor
                    )
                    Text(
                        text = stringResource(R.string.steps_daily),
                        fontFamily = SourceSansPro,
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ActionBlue)
                    .clickable(onClick = onSetDailyGoal)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = stringResource(R.string.set_daily_goal),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = Color.White
                )
            }
        }
        StepStatsCluster(ringSize = ringSize, stepState = stepState)

    }
}

@Composable
private fun StepStatsCluster(
    ringSize: Dp,
    stepState: StepCounterUiState,
    modifier: Modifier = Modifier
) {
    val minutesProgress = (stepState.activeMinutes / 60f).coerceIn(0f, 1f)
    val calorieProgress = (stepState.calories / 400f).coerceIn(0f, 1f)
    val distanceProgress = (stepState.distanceKm / 5f).coerceIn(0f, 1f)
    // Tight triangle like the design: kcal ring in the middle and raised,
    // minutes ring bottom-left and distance ring bottom-right, labels under each ring.
    val column = ringSize + 12.dp
    val step = ringSize * 1.15f
    // The side rings start below the middle ring's label, so "314 kcal" can't touch them.
    val rise = ringSize + 14.dp
    Box(
        modifier = modifier.size(
            width = column + step * 2,
            height = ringSize + rise + 14.dp
        )
    ) {
        StatRing(
            iconRes = R.drawable.loading,
            progress = minutesProgress,
            ringColor = Color(0xFF8FB339),
            trackColor = Color(0xFFE8F1D6),
            ringSize = ringSize,
            label = stringResource(R.string.step_active_minutes, stepState.activeMinutes),
            modifier = Modifier
                .width(column)
                .offset(y = rise)
        )
        StatRing(
            iconRes = R.drawable.fire,
            progress = calorieProgress,
            ringColor = Color(0xFFE36BE0),
            trackColor = Color(0xFFF8DDF7),
            ringSize = ringSize,
            label = stringResource(R.string.step_kcal_short, stepState.calories),
            modifier = Modifier
                .width(column)
                .offset(x = step)
        )
        StatRing(
            iconRes = R.drawable.pin,
            progress = distanceProgress,
            ringColor = Color(0xFFFF8A4C),
            trackColor = Color(0xFFFFE4D4),
            ringSize = ringSize,
            label = stringResource(R.string.step_km_short, stepState.distanceKm),
            modifier = Modifier
                .width(column)
                .offset(x = step * 2, y = rise)
        )
    }
}

@Composable
private fun StatRing(
    @DrawableRes iconRes: Int,
    progress: Float,
    ringColor: Color,
    trackColor: Color,
    ringSize: Dp,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        RingIcon(
            iconRes = iconRes,
            progress = progress,
            ringColor = ringColor,
            trackColor = trackColor,
            size = ringSize,
            iconSize = ringSize * 0.42f
        )
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            color = AssessmentTitleColor,
            maxLines = 1
        )
    }
}
@Composable
private fun RingIcon(
    @DrawableRes iconRes: Int,
    progress: Float,
    ringColor: Color,
    trackColor: Color,
    size: Dp,
    iconSize: Dp
) {
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                style = stroke
            )
        }
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun MiniStatCard(
    title: String,
    @DrawableRes iconRes: Int,
    panelColor: Color,
    layout: HomeLayout,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardShape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .shadow(
                elevation = 8.dp,
                shape = cardShape,
                ambientColor = Color(0x1A000000),
                spotColor = Color(0x14000000)
            )
            .clip(cardShape)
            .background(Color.White)
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = title,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = layout.miniTitle,
                lineHeight = layout.miniTitle,
                color = AssessmentTitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(panelColor)
                .padding(horizontal = 5.dp, vertical = 4.dp),
            content = content
        )
    }
}

@Composable
internal fun WeightProgressMiniCard(
    layout: HomeLayout,
    weightState: WeightTrackerState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latest = weightState.logs.firstOrNull()?.weightKg ?: weightState.currentWeightKg
    // Change over the last 30 days, the same as the Weight screen's Month view (logs are
    // newest first). Logs only from before that mean no change this month.
    val monthStart = System.currentTimeMillis() - ChartRange.Month.days * 86_400_000L
    val monthLogs = weightState.logs.filter { it.loggedAtMillis >= monthStart }
    val delta = when {
        weightState.logs.isEmpty() -> null
        monthLogs.isEmpty() -> 0f
        else -> monthLogs.first().weightKg - monthLogs.last().weightKg
    }
    MiniStatCard(
        title = stringResource(R.string.weight_progress),
        iconRes = R.drawable.footsteps_weight_progress,
        panelColor = Color(0xFFE7F8C9),
        layout = layout,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            if (weightState.logs.isEmpty()) return@Canvas
            val values = weightState.logs.asReversed().map { it.weightKg }
            val minW = values.minOrNull() ?: return@Canvas
            val maxW = values.maxOrNull() ?: return@Canvas
            val span = (maxW - minW).coerceAtLeast(1f)
            val line = Path()
            values.forEachIndexed { index, value ->
                val x = if (values.size == 1) w / 2f else w * (index / (values.size - 1).toFloat())
                val y = h * (0.75f - ((value - minW) / span) * 0.55f)
                if (index == 0) line.moveTo(x, y) else line.lineTo(x, y)
            }
            val fill = Path().apply {
                addPath(line)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(fill, Color(0xFFD4F08A).copy(alpha = 0.55f))
            drawPath(line, Color(0xFF7BC67A), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        Text(
            text = if (latest != null) {
                stringResource(R.string.weight_value_kg, latest)
            } else {
                stringResource(R.string.no_record_found)
            },
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = layout.miniValue,
            lineHeight = layout.miniValue,
            color = AssessmentTitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = when {
                delta == null -> stringResource(R.string.weight_unset)
                else -> stringResource(
                    R.string.weight_change_this_month,
                    String.format(java.util.Locale.US, "%+.1fkg", delta)
                )
            },
            fontFamily = SourceSansPro,
            fontSize = layout.miniCaption,
            lineHeight = layout.miniCaption,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun ActivityMiniCard(
    layout: HomeLayout,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activity: WeekActivitySummary = rememberWeekActivity()
) {
    MiniStatCard(
        title = stringResource(R.string.activity),
        iconRes = R.drawable.activity,
        panelColor = Color(0xFFD8F4FB),
        layout = layout,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        val maxMinutes = (activity.minutesPerDay.maxOrNull() ?: 0).coerceAtLeast(1)
        MiniBars(
            fractions = activity.minutesPerDay.map { it / maxMinutes.toFloat() },
            color = Color(0xFF5EC8E0),
            strokeWidth = 5.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
        Text(
            text = formatMiniMinutes(activity.activeMinutes),
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = layout.miniValue,
            lineHeight = layout.miniValue,
            color = AssessmentTitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(R.string.activity_mini_week_kcal, activity.kcal),
            fontFamily = SourceSansPro,
            fontSize = layout.miniCaption,
            lineHeight = layout.miniCaption,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun SleepMiniCard(
    layout: HomeLayout,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sleep: SleepCardSummary? = rememberSleepCard()
) {
    val lastMinutes = sleep?.lastDurationMinutes?.takeIf { sleep.hasRecords }
    MiniStatCard(
        title = stringResource(R.string.sleep_tracker),
        iconRes = R.drawable.sleep_tracker,
        panelColor = Color(0xFFDDF6F0),
        layout = layout,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = when {
                sleep == null -> stringResource(R.string.weight_unset)
                lastMinutes == null -> stringResource(R.string.sleep_mini_empty)
                else -> formatMiniMinutes(lastMinutes)
            },
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = layout.miniValue,
            lineHeight = layout.miniValue,
            color = AssessmentTitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = when {
                sleep == null -> ""
                lastMinutes == null -> stringResource(R.string.sleep_mini_empty_hint)
                sleep.lastWasLastNight -> stringResource(R.string.sleep_mini_last_night)
                else -> formatMiniDate(sleep.lastSleepDate)
            },
            fontFamily = SourceSansPro,
            fontSize = layout.miniCaption,
            lineHeight = layout.miniCaption,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val hours = sleep?.hoursPerDay.orEmpty().ifEmpty { List(7) { 0.0 } }
        val maxHours = (hours.maxOrNull() ?: 0.0).coerceAtLeast(8.0)
        MiniBars(
            fractions = hours.map { (it / maxHours).toFloat() },
            color = BrandPrimary,
            strokeWidth = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

/** One rounded bar per day; days with nothing get a faint stub so the week still reads as a week. */
@Composable
private fun MiniBars(
    fractions: List<Float>,
    color: Color,
    strokeWidth: Dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f || fractions.isEmpty()) return@Canvas
        val gap = size.width / fractions.size
        val stroke = strokeWidth.toPx()
        // Leave room for the round caps so full and empty bars stay inside the panel.
        val usable = (size.height - stroke).coerceAtLeast(0f)
        fractions.forEachIndexed { i, raw ->
            val v = raw.coerceIn(0f, 1f)
            val x = gap * i + gap / 2f
            val bottom = size.height - stroke / 2f
            drawLine(
                color = if (v > 0f) color else color.copy(alpha = 0.25f),
                start = Offset(x, bottom),
                end = Offset(x, bottom - usable * v),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun formatMiniMinutes(minutes: Int): String =
    if (minutes >= 60) stringResource(R.string.activity_hours_minutes, minutes / 60, minutes % 60)
    else stringResource(R.string.activity_minutes, minutes)

/** "2026-12-08" -> "Dec 8". */
private fun formatMiniDate(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return runCatching {
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(raw.take(10))
        java.text.SimpleDateFormat("MMM d", java.util.Locale.US).format(date!!)
    }.getOrDefault(raw)
}

@Composable
private fun WorkoutSeriesCard(
    title: String,
    subtitle: String,
    background: Color,
    buttonColor: Color,
    @DrawableRes imageRes: Int,
    imageFraction: Float,
    onStart: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(background)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val spacing = 9.dp.toPx()
            val radius = 1.15.dp.toPx()
            val dot = Color.White.copy(alpha = 0.28f)
            val dotLimit = size.height - 34.dp.toPx()
            var y = spacing * 0.5f
            while (y < dotLimit) {
                var x = spacing * 0.5f
                while (x < size.width) {
                    drawCircle(color = dot, radius = radius, center = Offset(x, y))
                    x += spacing
                }
                y += spacing
            }
        }
        Image(
            painter = painterResource(imageRes),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxHeight()
                .fillMaxWidth(imageFraction),
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomEnd
        )
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.64f)
                .padding(start = 10.dp, top = 8.dp, bottom = 12.dp, end = 2.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = title,
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontFamily = SourceSansPro,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.95f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    // Grows with the system font size instead of clipping the label.
                    .heightIn(min = 18.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(buttonColor)
                    .clickable(onClick = onStart)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.start),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    lineHeight = 10.sp,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
internal fun FoodActionCard(
    title: String,
    subtitle: String,
    button: String,
    @DrawableRes buttonIconRes: Int,
    @DrawableRes imageRes: Int,
    modifier: Modifier = Modifier,
    /** Image width as a share of the card; height follows the picture's own aspect ratio. */
    imageWidthFraction: Float = 0.45f,
    onClick: (() -> Unit)? = null
) {
    val cardShape = RoundedCornerShape(16.dp)
    Layout(
        modifier = modifier
            // A clearer lift plus a hairline outline so the white card stands off the light page.
            .shadow(
                elevation = 12.dp,
                shape = cardShape,
                ambientColor = Color(0x40000000),
                spotColor = Color(0x59000000)
            )
            .clip(cardShape)
            .background(Color.White)
            .border(1.dp, Color(0xFFE4E4EC), cardShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = {
            // The PNGs are already cut to sit in the card's top-right corner, so show them whole.
            Image(
                painter = painterResource(imageRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alignment = Alignment.TopEnd
            )
            Text(
                title,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = AssessmentTitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            FoodCardBody(subtitle = subtitle, button = button, buttonIconRes = buttonIconRes, onClick = onClick)
        }
    ) { measurables, constraints ->
        val (imageM, titleM, bodyM) = measurables
        val padH = 10.dp.roundToPx()
        val padBottom = 12.dp.roundToPx()
        val padTop = 6.dp.roundToPx()
        val width = constraints.maxWidth
        val textConstraints = Constraints(maxWidth = (width - padH * 2).coerceAtLeast(0))
        val body = bodyM.measure(textConstraints)
        val titleP = titleM.measure(textConstraints)
        val height = if (constraints.hasBoundedHeight) {
            constraints.maxHeight
        } else {
            body.height + titleP.height + padBottom + padTop
        }
        // The picture may sit beside the short title, but stops above the subtitle so it
        // never covers it; on a short card it shrinks (keeping its shape) instead.
        val imageMaxHeight = (height - body.height - padBottom).coerceAtLeast(0)
        val image = imageM.measure(
            Constraints(
                maxWidth = (width * imageWidthFraction).toInt(),
                maxHeight = imageMaxHeight
            )
        )
        layout(width, height) {
            image.placeRelative(width - image.width, 0)
            val bodyY = height - padBottom - body.height
            body.placeRelative(padH, bodyY)
            titleP.placeRelative(padH, bodyY - titleP.height)
        }
    }
}

/** Subtitle and action button at the bottom of a [FoodActionCard]. */
@Composable
private fun FoodCardBody(
    subtitle: String,
    button: String,
    @DrawableRes buttonIconRes: Int,
    onClick: (() -> Unit)?
) {
        Column {
            Text(
                subtitle,
                fontFamily = SourceSansPro,
                fontSize = 11.sp,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 14.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .shadow(
                        elevation = 6.dp,
                        shape = RoundedCornerShape(10.dp),
                        ambientColor = ActionBlue,
                        spotColor = ActionBlue
                    )
                    .clip(RoundedCornerShape(10.dp))
                    .background(ActionBlue)
                    .clickable(enabled = onClick != null) { onClick?.invoke() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(buttonIconRes),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = button,
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun HomeScreenPreview() {
    AIFitnessTrackerTheme {
        HomeScreen()
    }
}
