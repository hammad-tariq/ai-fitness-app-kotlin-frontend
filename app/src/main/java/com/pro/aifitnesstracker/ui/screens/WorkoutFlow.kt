package com.pro.aifitnesstracker.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowInsetsControllerCompat
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.workout.WorkoutLog
import com.pro.aifitnesstracker.data.workout.WorkoutLogStore
import com.pro.aifitnesstracker.data.workout.CustomWorkout
import com.pro.aifitnesstracker.data.workout.CustomWorkoutStore
import com.pro.aifitnesstracker.data.workout.WorkoutSettings
import com.pro.aifitnesstracker.data.workout.WorkoutSettingsStore
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.ui.theme.TextSecondary
import java.util.UUID

/** Full-screen pages opened from the Workout tab. */
sealed interface WorkoutRoute {
    data class FocusAreaList(val area: FocusArea?) : WorkoutRoute
    data object PickForYou : WorkoutRoute
    data object Warmups : WorkoutRoute
    data class Program(val id: String) : WorkoutRoute
    data class CustomProgram(val id: String) : WorkoutRoute
    data object CreateYourOwn : WorkoutRoute
    data object SelectExercises : WorkoutRoute
    data object NewTraining : WorkoutRoute
    data class Instruction(val exerciseId: String) : WorkoutRoute
    data object Settings : WorkoutRoute
    data object Player : WorkoutRoute
    /** A session of the user's assessment-based plan. */
    data class PlanSession(val index: Int) : WorkoutRoute
}

/** The workout screens as text (e.g. "Program:full_body"), for saving across a background close. */
private fun WorkoutRoute.encode(): String = when (this) {
    is WorkoutRoute.FocusAreaList -> "FocusAreaList:${area?.name.orEmpty()}"
    WorkoutRoute.PickForYou -> "PickForYou"
    WorkoutRoute.Warmups -> "Warmups"
    is WorkoutRoute.Program -> "Program:$id"
    is WorkoutRoute.CustomProgram -> "CustomProgram:$id"
    WorkoutRoute.CreateYourOwn -> "CreateYourOwn"
    WorkoutRoute.SelectExercises -> "SelectExercises"
    WorkoutRoute.NewTraining -> "NewTraining"
    is WorkoutRoute.Instruction -> "Instruction:$exerciseId"
    WorkoutRoute.Settings -> "Settings"
    WorkoutRoute.Player -> "Player"
    is WorkoutRoute.PlanSession -> "PlanSession:$index"
}

private fun decodeWorkoutRoute(text: String): WorkoutRoute? {
    val arg = text.substringAfter(':', "")
    return when (text.substringBefore(':')) {
        "FocusAreaList" -> WorkoutRoute.FocusAreaList(FocusArea.entries.firstOrNull { it.name == arg })
        "PickForYou" -> WorkoutRoute.PickForYou
        "Warmups" -> WorkoutRoute.Warmups
        "Program" -> WorkoutRoute.Program(arg)
        "CustomProgram" -> WorkoutRoute.CustomProgram(arg)
        "CreateYourOwn" -> WorkoutRoute.CreateYourOwn
        "SelectExercises" -> WorkoutRoute.SelectExercises
        "NewTraining" -> WorkoutRoute.NewTraining
        "Instruction" -> WorkoutRoute.Instruction(arg)
        "Settings" -> WorkoutRoute.Settings
        "Player" -> WorkoutRoute.Player
        "PlanSession" -> arg.toIntOrNull()?.let { WorkoutRoute.PlanSession(it) }
        else -> null
    }
}

/** Saves the stack of workout screens with the rest of the app's screen state. */
internal val WorkoutStackSaver = Saver<List<WorkoutRoute>, ArrayList<String>>(
    save = { stack -> ArrayList(stack.map { it.encode() }) },
    restore = { saved -> saved.mapNotNull(::decodeWorkoutRoute) }
)

/** Training being built on the "Create your own" screens. */
private data class WorkoutDraft(
    val id: String? = null,
    val name: String = "New Training",
    val named: Boolean = false,
    val exerciseIds: List<String> = emptyList(),
    val unchecked: Set<String> = emptySet()
)

private val WorkoutDraftSaver = listSaver<WorkoutDraft, Any>(
    save = { listOf(it.id.orEmpty(), it.name, it.named, ArrayList(it.exerciseIds), ArrayList(it.unchecked)) },
    restore = { saved ->
        @Suppress("UNCHECKED_CAST")
        WorkoutDraft(
            id = (saved[0] as String).ifEmpty { null },
            name = saved[1] as String,
            named = saved[2] as Boolean,
            exerciseIds = saved[3] as List<String>,
            unchecked = (saved[4] as List<String>).toSet()
        )
    }
)

/** Header colour of plan sessions, same lavender as the Home plan card. */
private val PlanSessionHeader = Color(0xFFB7A4FF)

/** Header colour for user-made trainings (light ActionBlue). */
private val CustomWorkoutHeader = Color(0xFF8DBAFB)

/**
 * Shows the top page of [stack]. HomeScreen owns the stack so the tab bar is hidden
 * while any of these pages is open; [onStackChange] replaces it (empty = back to the tab).
 */
@Composable
fun WorkoutFlowHost(
    stack: List<WorkoutRoute>,
    onStackChange: (List<WorkoutRoute>) -> Unit,
    modifier: Modifier = Modifier
) {
    val route = stack.lastOrNull() ?: return
    val context = LocalContext.current
    var customWorkouts by remember { mutableStateOf(CustomWorkoutStore.load(context)) }
    // The training being built and the workout being played survive a background close.
    var draft by rememberSaveable(stateSaver = WorkoutDraftSaver) { mutableStateOf(WorkoutDraft()) }
    var settings by remember { mutableStateOf(WorkoutSettingsStore.load(context)) }
    var player by rememberSaveable(stateSaver = PlayerStateSaver) { mutableStateOf<PlayerState?>(null) }

    fun push(r: WorkoutRoute) = onStackChange(stack + r)
    fun pop() = onStackChange(stack.dropLast(1))
    fun replaceTop(r: WorkoutRoute) = onStackChange(stack.dropLast(1) + r)
    fun updateSettings(s: WorkoutSettings) {
        settings = WorkoutSettingsStore.save(context, s)
    }
    fun startWorkout(
        title: String,
        exercises: List<Exercise>,
        sets: Int = DefaultSets,
        planSessionIndex: Int? = null
    ) {
        player = PlayerState.start(title, exercises, settings, sets, planSessionIndex)
        push(WorkoutRoute.Player)
    }
    fun editCustom(workout: CustomWorkout) {
        draft = WorkoutDraft(
            id = workout.id,
            name = workout.name,
            named = true,
            exerciseIds = workout.exerciseIds
        )
        push(WorkoutRoute.NewTraining)
    }

    BackHandler { pop() }

    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        val previous = controller?.isAppearanceLightStatusBars ?: false
        controller?.isAppearanceLightStatusBars = true
        onDispose { controller?.isAppearanceLightStatusBars = previous }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WorkoutScreenBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        when (route) {
            is WorkoutRoute.FocusAreaList -> FocusAreaScreen(
                area = route.area,
                onSelect = { replaceTop(WorkoutRoute.FocusAreaList(it)) },
                onOpenExercise = { push(WorkoutRoute.Instruction(it.id)) },
                onBack = ::pop
            )

            WorkoutRoute.PickForYou -> PickForYouScreen(
                onBack = ::pop,
                onOpenProgram = { push(WorkoutRoute.Program(it)) }
            )

            WorkoutRoute.Warmups -> WarmupsScreen(
                onBack = ::pop,
                onOpenProgram = { push(WorkoutRoute.Program(it)) }
            )

            is WorkoutRoute.Program -> {
                val program = WorkoutCatalog.program(route.id)
                if (program == null) {
                    LaunchedEffect(route) { pop() }
                } else {
                    ProgramDetailScreen(
                        title = program.title,
                        headerColor = program.background,
                        exercises = program.exercises,
                        sets = program.sets,
                        onBack = ::pop,
                        onOpenSettings = { push(WorkoutRoute.Settings) },
                        onOpenExercise = { push(WorkoutRoute.Instruction(it.id)) },
                        onStart = { startWorkout(program.title, program.exercises, program.sets) }
                    )
                }
            }

            is WorkoutRoute.CustomProgram -> {
                val workout = customWorkouts.firstOrNull { it.id == route.id }
                if (workout == null) {
                    LaunchedEffect(route) { pop() }
                } else {
                    val exercises = workout.exerciseIds.mapNotNull { WorkoutCatalog.exercise(it) }
                    ProgramDetailScreen(
                        title = workout.name,
                        headerColor = CustomWorkoutHeader,
                        exercises = exercises,
                        onBack = ::pop,
                        onOpenSettings = { push(WorkoutRoute.Settings) },
                        onOpenExercise = { push(WorkoutRoute.Instruction(it.id)) },
                        onStart = { startWorkout(workout.name, exercises) },
                        onRename = { name ->
                            customWorkouts = CustomWorkoutStore.save(context, workout.copy(name = name))
                        },
                        onEdit = { editCustom(workout) },
                        onDelete = {
                            customWorkouts = CustomWorkoutStore.delete(context, workout.id)
                            pop()
                        }
                    )
                }
            }

            is WorkoutRoute.PlanSession -> {
                val session = remember(route.index) {
                    WorkoutPlanStore.loadProfile(context)?.let { buildWorkoutPlan(it) }
                        ?.sessions?.getOrNull(route.index)
                }
                if (session == null) {
                    LaunchedEffect(route) { pop() }
                } else {
                    ProgramDetailScreen(
                        title = session.title,
                        headerColor = PlanSessionHeader,
                        exercises = session.exercises,
                        sets = session.sets,
                        onBack = ::pop,
                        onOpenSettings = { push(WorkoutRoute.Settings) },
                        onOpenExercise = { push(WorkoutRoute.Instruction(it.id)) },
                        onStart = { startWorkout(session.title, session.exercises, session.sets, session.index) }
                    )
                }
            }

            is WorkoutRoute.Instruction -> {
                val exercise = WorkoutCatalog.exercise(route.exerciseId)
                if (exercise == null) {
                    LaunchedEffect(route) { pop() }
                } else {
                    InstructionScreen(exercise = exercise, onClose = ::pop)
                }
            }

            WorkoutRoute.Settings -> WorkoutSettingScreen(
                settings = settings,
                onChange = ::updateSettings,
                onBack = ::pop
            )

            WorkoutRoute.Player -> {
                val state = player
                if (state == null) {
                    LaunchedEffect(route) { pop() }
                } else {
                    WorkoutPlayerScreen(
                        state = state,
                        settings = settings,
                        onStateChange = { next ->
                            val index = next.planSessionIndex
                            // Ticked off the plan only when most sets were really done.
                            if (index != null && next.phase == PlayerPhase.Done && state.phase != PlayerPhase.Done &&
                                next.countsAsDone
                            ) {
                                WorkoutPlanStore.markCompleted(context, index)
                            }
                            // Log progress once the user has really started, on every set change.
                            if (next.phase != PlayerPhase.Ready &&
                                (next.doneSteps != state.doneSteps || next.step != state.step ||
                                    state.phase == PlayerPhase.Ready)
                            ) {
                                WorkoutLogStore.save(context, next.toLog())
                            }
                            player = next
                        },
                        onSettingsChange = ::updateSettings,
                        onOpenSettings = { push(WorkoutRoute.Settings) },
                        onOpenInstruction = { push(WorkoutRoute.Instruction(it.id)) },
                        onBack = {
                            player = null
                            pop()
                        }
                    )
                }
            }

            WorkoutRoute.CreateYourOwn -> CreateYourOwnScreen(
                saved = customWorkouts,
                onBack = ::pop,
                onOpenSaved = { push(WorkoutRoute.CustomProgram(it)) },
                onCreate = {
                    draft = WorkoutDraft()
                    push(WorkoutRoute.SelectExercises)
                }
            )

            WorkoutRoute.SelectExercises -> SelectExercisesScreen(
                selectedIds = draft.exerciseIds.filterNot { it in draft.unchecked },
                onToggle = { id ->
                    draft = if (id in draft.exerciseIds && id !in draft.unchecked) {
                        draft.copy(exerciseIds = draft.exerciseIds - id)
                    } else {
                        draft.copy(
                            exerciseIds = if (id in draft.exerciseIds) draft.exerciseIds else draft.exerciseIds + id,
                            unchecked = draft.unchecked - id
                        )
                    }
                },
                onBack = ::pop,
                onDone = {
                    // Came from "Add" on the New Training page → just go back to it.
                    val previous = stack.getOrNull(stack.size - 2)
                    if (previous == WorkoutRoute.NewTraining) {
                        pop()
                    } else {
                        replaceTop(WorkoutRoute.NewTraining)
                    }
                }
            )

            WorkoutRoute.NewTraining -> NewTrainingScreen(
                name = draft.name,
                named = draft.named,
                exerciseIds = draft.exerciseIds,
                unchecked = draft.unchecked,
                onToggle = { id ->
                    draft = draft.copy(
                        unchecked = if (id in draft.unchecked) draft.unchecked - id else draft.unchecked + id
                    )
                },
                onRename = { draft = draft.copy(name = it, named = true) },
                onAdd = { push(WorkoutRoute.SelectExercises) },
                onBack = ::pop,
                onSave = { name ->
                    val workout = CustomWorkout(
                        id = draft.id ?: UUID.randomUUID().toString(),
                        name = name,
                        exerciseIds = draft.exerciseIds.filterNot { it in draft.unchecked }
                    )
                    customWorkouts = CustomWorkoutStore.save(context, workout)
                    draft = WorkoutDraft()
                    // Editing → back to that training; new → back to the "Create your own" list.
                    val detailIndex = stack.indexOf(WorkoutRoute.CustomProgram(workout.id))
                    val createIndex = stack.indexOf(WorkoutRoute.CreateYourOwn)
                    onStackChange(
                        when {
                            detailIndex >= 0 -> stack.take(detailIndex + 1)
                            createIndex >= 0 -> stack.take(createIndex + 1)
                            else -> listOf(WorkoutRoute.CreateYourOwn)
                        }
                    )
                }
            )
        }
    }
}

// ---------------- Focus area ----------------

@Composable
private fun ColumnScope.FocusAreaScreen(
    area: FocusArea?,
    onSelect: (FocusArea?) -> Unit,
    onOpenExercise: (Exercise) -> Unit,
    onBack: () -> Unit
) {
    val selected = area
    val exercises = WorkoutCatalog.exercisesFor(selected)
    WorkoutTopBar(title = stringResource(R.string.focus_area_title), onBack = onBack)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(bottom = 10.dp)
    ) {
        item {
            FilterChip(
                label = stringResource(R.string.filter_all),
                selected = selected == null,
                onClick = { onSelect(null) }
            )
        }
        items(FocusArea.entries) { chip ->
            FilterChip(label = chip.label, selected = selected == chip, onClick = { onSelect(chip) })
        }
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(exercises, key = { it.id }) { exercise ->
            ExerciseRow(exercise = exercise, onClick = { onOpenExercise(exercise) }) { ChevronBox() }
        }
        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        fontFamily = SourceSansPro,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        fontSize = 14.sp,
        color = if (selected) WorkoutAccent else TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) WorkoutAccentTint else Color(0xFFEDEDEF))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 3.dp)
    )
}

// ---------------- Pick for you ----------------

@Composable
private fun ColumnScope.PickForYouScreen(onBack: () -> Unit, onOpenProgram: (String) -> Unit) {
    WorkoutTopBar(title = stringResource(R.string.pick_for_you), onBack = onBack)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        items(WorkoutCatalog.programs, key = { it.id }) { program ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenProgram(program.id) }
            ) {
                ProgramThumbnail(program = program, size = 76.dp)
                Spacer(modifier = Modifier.width(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = program.title,
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = AssessmentTitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = programStats(program),
                        fontFamily = SourceSansPro,
                        fontSize = 11.sp,
                        color = AssessmentTitleColor
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward),
                    contentDescription = null,
                    tint = AssessmentTitleColor,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// ---------------- Stretching & warm up ----------------

@Composable
private fun ColumnScope.WarmupsScreen(onBack: () -> Unit, onOpenProgram: (String) -> Unit) {
    WorkoutTopBar(title = stringResource(R.string.stretching_and_warm_up), onBack = onBack)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        items(WorkoutCatalog.warmups, key = { it.id }) { warmup ->
            WarmupCard(
                program = warmup,
                compact = false,
                onStart = { onOpenProgram(warmup.id) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(194.dp)
            )
        }
    }
}

@Composable
private fun SmallTextAction(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text = text,
        fontFamily = SourceSansPro,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

/** A saved custom workout: name, length, calories and exercise count. */
@Composable
internal fun CustomWorkoutRow(workout: CustomWorkout, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val exercises = workout.exerciseIds.mapNotNull { WorkoutCatalog.exercise(it) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(WorkoutAccentTint)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        CustomWorkoutBadge(size = 56)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = workout.name,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                color = AssessmentTitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${workoutMinutes(exercises)} min | ${workoutKcal(exercises)}kcal | ${exercises.size} exercise",
                fontFamily = SourceSansPro,
                fontSize = 11.sp,
                color = AssessmentTitleColor
            )
        }
        ChevronBox()
    }
}

@Composable
private fun CustomWorkoutBadge(size: Int) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_dumbbell),
            contentDescription = null,
            tint = WorkoutAccent,
            modifier = Modifier.size((size / 2).dp)
        )
    }
}

// ---------------- Create your own ----------------

@Composable
private fun ColumnScope.CreateYourOwnScreen(
    saved: List<CustomWorkout>,
    onBack: () -> Unit,
    onOpenSaved: (String) -> Unit,
    onCreate: () -> Unit
) {
    WorkoutTopBar(title = stringResource(R.string.create_your_own), onBack = onBack)
    if (saved.isEmpty()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 40.dp)
                .padding(bottom = 120.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE6E3FD)),
                contentAlignment = Alignment.BottomCenter
            ) {
                Image(
                    painter = painterResource(R.drawable.create_own),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.create_your_own_hint),
                fontFamily = SourceSansPro,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                color = AssessmentTitleColor,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            WorkoutPrimaryButton(
                text = stringResource(R.string.create_now),
                iconRes = R.drawable.ic_plus,
                onClick = onCreate,
                modifier = Modifier.fillMaxWidth()
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(saved, key = { it.id }) { workout ->
                CustomWorkoutRow(workout = workout, onClick = { onOpenSaved(workout.id) })
            }
        }
        WorkoutPrimaryButton(
            text = stringResource(R.string.create_now),
            iconRes = R.drawable.ic_plus,
            onClick = onCreate,
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 24.dp)
                .fillMaxWidth()
        )
    }
}

@Composable
private fun ColumnScope.SelectExercisesScreen(
    selectedIds: List<String>,
    onToggle: (String) -> Unit,
    onBack: () -> Unit,
    onDone: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val results = WorkoutCatalog.exercises.filter { it.name.contains(query.trim(), ignoreCase = true) }
    WorkoutTopBar(title = stringResource(R.string.create_your_own), onBack = onBack)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFEDEDEF))
            .padding(horizontal = 18.dp)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_exercise),
                    fontFamily = SourceSansPro,
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(fontFamily = SourceSansPro, fontSize = 14.sp, color = AssessmentTitleColor),
                cursorBrush = SolidColor(WorkoutAccent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = AssessmentTitleColor,
            modifier = Modifier.size(20.dp)
        )
    }
    Text(
        text = stringResource(R.string.exercises_label),
        fontFamily = SourceSansPro,
        fontSize = 13.sp,
        color = AssessmentTitleColor,
        modifier = Modifier.padding(start = 20.dp, top = 8.dp)
    )
    LazyColumn(modifier = Modifier.weight(1f)) {
        items(results, key = { it.id }) { exercise ->
            ExerciseRow(exercise = exercise, onClick = { onToggle(exercise.id) }) {
                WorkoutCheckbox(checked = exercise.id in selectedIds, onToggle = { onToggle(exercise.id) })
            }
        }
    }
    WorkoutPrimaryButton(
        text = stringResource(R.string.add_exercise),
        iconRes = R.drawable.ic_plus,
        enabled = selectedIds.isNotEmpty(),
        onClick = onDone,
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 24.dp)
            .fillMaxWidth()
    )
}

@Composable
private fun ColumnScope.NewTrainingScreen(
    name: String,
    named: Boolean,
    exerciseIds: List<String>,
    unchecked: Set<String>,
    onToggle: (String) -> Unit,
    onRename: (String) -> Unit,
    onAdd: () -> Unit,
    onBack: () -> Unit,
    onSave: (String) -> Unit
) {
    // null = closed; false = renaming only; true = naming then saving.
    var dialogSaves by remember { mutableStateOf<Boolean?>(null) }
    val exercises = exerciseIds.mapNotNull { WorkoutCatalog.exercise(it) }
    val canSave = exercises.any { it.id !in unchecked }

    WorkoutTopBar(title = stringResource(R.string.create_your_own), onBack = onBack)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(WorkoutAccentTint)
            .clickable { dialogSaves = false }
            .padding(start = 24.dp, end = 18.dp)
    ) {
        Text(
            text = name,
            fontFamily = SourceSansPro,
            fontSize = 17.sp,
            color = AssessmentTitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            painter = painterResource(R.drawable.edit_button),
            contentDescription = stringResource(R.string.edit),
            tint = WorkoutAccent,
            modifier = Modifier.size(18.dp)
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 4.dp)
    ) {
        Text(
            text = stringResource(R.string.exercises_label),
            fontFamily = SourceSansPro,
            fontSize = 13.sp,
            color = AssessmentTitleColor,
            modifier = Modifier.weight(1f)
        )
        SmallTextAction(stringResource(R.string.add), WorkoutAccent, onAdd)
    }
    LazyColumn(modifier = Modifier.weight(1f)) {
        items(exercises, key = { it.id }) { exercise ->
            ExerciseRow(exercise = exercise, onClick = { onToggle(exercise.id) }) {
                WorkoutCheckbox(checked = exercise.id !in unchecked, onToggle = { onToggle(exercise.id) })
            }
        }
    }
    WorkoutPrimaryButton(
        text = stringResource(R.string.save),
        enabled = canSave,
        onClick = { if (named) onSave(name) else dialogSaves = true },
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 24.dp)
            .fillMaxWidth()
    )

    dialogSaves?.let { saveAfter ->
        TrainingNameDialog(
            initial = name,
            onDismiss = { dialogSaves = null },
            onConfirm = { newName ->
                dialogSaves = null
                onRename(newName)
                if (saveAfter) onSave(newName)
            }
        )
    }
}

@Composable
internal fun TrainingNameDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(horizontal = 26.dp, vertical = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.please_enter_name),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = AssessmentTitleColor
            )
            Spacer(modifier = Modifier.height(12.dp))
            BasicTextField(
                value = text,
                onValueChange = { text = it.take(40) },
                singleLine = true,
                textStyle = TextStyle(fontFamily = SourceSansPro, fontSize = 13.sp, color = AssessmentTitleColor),
                cursorBrush = SolidColor(WorkoutAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFEDEDEF))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                DialogButton(
                    text = stringResource(R.string.cancel),
                    background = Color(0xFFC4C4C4),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                DialogButton(
                    text = stringResource(R.string.save),
                    background = if (text.isNotBlank()) WorkoutAccent else WorkoutAccent.copy(alpha = 0.4f),
                    onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DialogButton(text: String, background: Color, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier = modifier
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = SourceSansPro,
            fontSize = 13.sp,
            color = Color.White
        )
    }
}
