package com.pro.aifitnesstracker.ui.screens

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.workout.WorkoutLog
import com.pro.aifitnesstracker.data.workout.WorkoutLogStore
import com.pro.aifitnesstracker.data.workout.WorkoutSettings
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton

enum class PlayerPhase { Ready, Work, Rest, Done }

/** Progress through a workout; kept by the flow host so it survives opening Instruction / Setting. */
data class PlayerState(
    val title: String,
    val exercises: List<Exercise>,
    val sets: Int = DefaultSets,
    /** Plan session being played, recorded as done when the workout finishes. */
    val planSessionIndex: Int? = null,
    val step: Int = 0,
    val phase: PlayerPhase = PlayerPhase.Ready,
    val remaining: Int,
    val phaseLength: Int,
    val paused: Boolean = false,
    /** Identifies this run in the workout log (Activity screen). */
    val startedAtMillis: Long = System.currentTimeMillis(),
    /** Time actually spent in work sets, and the calories for it. */
    val workedSeconds: Int = 0,
    val workedKcal: Float = 0f,
    /** Sets left with Skip before half their time; a set finished later is removed again. */
    val skippedSteps: Set<Int> = emptySet()
) {
    /** One step = one set of one exercise. */
    val stepCount: Int get() = exercises.size * sets
    val exercise: Exercise? get() = exercises.getOrNull((step / sets).coerceIn(exercises.indices))
    val set: Int get() = step % sets + 1

    /** Sets fully finished: the current one counts once its work time is over. */
    val doneSteps: Int get() = when (phase) {
        PlayerPhase.Ready -> 0
        PlayerPhase.Work -> step
        PlayerPhase.Rest -> step + 1
        PlayerPhase.Done -> stepCount
    }

    /** Finished with most sets really done: only then does it count as a completed workout. */
    val countsAsDone: Boolean get() = phase == PlayerPhase.Done && skippedSteps.size * 2 <= stepCount

    /** Snapshot for the Activity screen's workout history. */
    fun toLog(): WorkoutLog {
        return WorkoutLog(
            startedAtMillis = startedAtMillis,
            title = title,
            exerciseCount = exercises.size,
            sets = sets,
            doneSteps = doneSteps,
            totalSteps = stepCount,
            currentExercise = exercise?.name.orEmpty(),
            currentSet = set,
            currentExerciseNumber = (step / sets).coerceIn(exercises.indices) + 1,
            activeSeconds = workedSeconds,
            kcal = workedKcal.roundToInt(),
            completed = countsAsDone
        )
    }

    companion object {
        fun start(
            title: String,
            exercises: List<Exercise>,
            settings: WorkoutSettings,
            sets: Int = DefaultSets,
            planSessionIndex: Int? = null
        ) = PlayerState(
            title = title,
            exercises = exercises,
            sets = sets,
            planSessionIndex = planSessionIndex,
            remaining = settings.countdownSeconds,
            phaseLength = settings.countdownSeconds
        )
    }
}

/**
 * Saves a running workout so it can carry on after Android closed the app in the background.
 * Exercises are saved by id with their set length (plan sessions shorten some of them).
 */
internal val PlayerStateSaver = Saver<PlayerState?, Bundle>(
    save = { state ->
        state?.let { s ->
            Bundle().apply {
                putString("title", s.title)
                putStringArrayList("ids", ArrayList(s.exercises.map { it.id }))
                putIntArray("seconds", s.exercises.map { it.seconds }.toIntArray())
                putInt("sets", s.sets)
                putInt("plan", s.planSessionIndex ?: -1)
                putInt("step", s.step)
                putString("phase", s.phase.name)
                putInt("remaining", s.remaining)
                putInt("phaseLength", s.phaseLength)
                putBoolean("paused", s.paused)
                putLong("startedAt", s.startedAtMillis)
                putInt("worked", s.workedSeconds)
                putFloat("workedKcal", s.workedKcal)
                putIntArray("skipped", s.skippedSteps.toIntArray())
            }
        }
    },
    restore = { b ->
        val ids = b.getStringArrayList("ids").orEmpty()
        val seconds = b.getIntArray("seconds") ?: IntArray(0)
        val exercises = ids.mapIndexedNotNull { i, id ->
            WorkoutCatalog.exercise(id)?.let { ex -> seconds.getOrNull(i)?.let { ex.copy(seconds = it) } ?: ex }
        }
        val phase = PlayerPhase.entries.firstOrNull { it.name == b.getString("phase") }
        if (exercises.isEmpty() || phase == null) {
            null
        } else {
            val sets = b.getInt("sets").coerceAtLeast(1)
            PlayerState(
                title = b.getString("title").orEmpty(),
                exercises = exercises,
                sets = sets,
                planSessionIndex = b.getInt("plan").takeIf { it >= 0 },
                step = b.getInt("step").coerceIn(0, exercises.size * sets - 1),
                phase = phase,
                remaining = b.getInt("remaining"),
                phaseLength = b.getInt("phaseLength"),
                paused = b.getBoolean("paused"),
                startedAtMillis = b.getLong("startedAt"),
                workedSeconds = b.getInt("worked"),
                workedKcal = b.getFloat("workedKcal"),
                skippedSteps = b.getIntArray("skipped")?.toSet().orEmpty()
            )
        }
    }
)

private fun PlayerState.work(step: Int): PlayerState {
    val s = copy(step = step, phase = PlayerPhase.Work, paused = false)
    val seconds = s.exercise?.seconds ?: 30
    return s.copy(remaining = seconds, phaseLength = seconds)
}

/** Moves to the next phase (also used by Skip). */
private fun PlayerState.advance(settings: WorkoutSettings): PlayerState = when (phase) {
    PlayerPhase.Ready -> work(0)
    PlayerPhase.Work -> when {
        step >= stepCount - 1 -> copy(phase = PlayerPhase.Done, remaining = 0, paused = false)
        settings.restSeconds > 0 -> copy(
            phase = PlayerPhase.Rest,
            remaining = settings.restSeconds,
            phaseLength = settings.restSeconds,
            paused = false
        )
        else -> work(step + 1)
    }
    PlayerPhase.Rest -> work(step + 1)
    PlayerPhase.Done -> this
}

/** One second of the current work set done. */
private fun PlayerState.workedOneSecond(): PlayerState {
    val ex = exercise ?: return this
    return copy(
        workedSeconds = workedSeconds + 1,
        workedKcal = workedKcal + ex.kcalPerSet() / ex.seconds.coerceAtLeast(1)
    )
}

/** The timer ran out: a work set that ran to the end is done, even if it was skipped before. */
private fun PlayerState.timeUp(settings: WorkoutSettings): PlayerState =
    (if (phase == PlayerPhase.Work) copy(skippedSteps = skippedSteps - step) else this).advance(settings)

/** Skip during a set: leaving before half its time counts the set as skipped. */
private fun PlayerState.skip(settings: WorkoutSettings): PlayerState =
    if (phase == PlayerPhase.Work && (phaseLength - remaining) * 2 < phaseLength) {
        copy(skippedSteps = skippedSteps + step).advance(settings)
    } else {
        advance(settings)
    }

private fun PlayerState.previous(): PlayerState = when (phase) {
    PlayerPhase.Rest -> work(step)
    else -> work((step - 1).coerceAtLeast(0))
}

private fun formatClock(seconds: Int) = "%02d:%02d".format(seconds / 60, seconds % 60)

/** Beeps and optional spoken counting, respecting Mute / volume / Auto Counting. */
private class WorkoutCues(context: Context) {
    private var ttsReady = false
    private val tts = TextToSpeech(context.applicationContext) { status ->
        ttsReady = status == TextToSpeech.SUCCESS
    }.also { it.language = Locale.getDefault() }
    private var tone: ToneGenerator? = null
    private var toneVolume = -1

    private fun toneFor(volume: Float): ToneGenerator? {
        val v = (volume * 100).toInt().coerceIn(0, 100)
        if (v != toneVolume) {
            tone?.release()
            tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, v) }.getOrNull()
            toneVolume = v
        }
        return tone
    }

    fun countdown(settings: WorkoutSettings, secondsLeft: Int) {
        if (settings.muted) return
        if (settings.autoCounting && ttsReady) speak(settings, secondsLeft.toString())
        else toneFor(settings.volume)?.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
    }

    fun phaseStart(settings: WorkoutSettings, text: String) {
        if (settings.muted) return
        if (settings.autoCounting && ttsReady) speak(settings, text)
        else toneFor(settings.volume)?.startTone(ToneGenerator.TONE_PROP_BEEP2, 400)
    }

    private fun speak(settings: WorkoutSettings, text: String) {
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, settings.volume) }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, text)
    }

    fun release() {
        tts.stop()
        tts.shutdown()
        tone?.release()
    }
}

@Composable
internal fun ColumnScope.WorkoutPlayerScreen(
    state: PlayerState,
    settings: WorkoutSettings,
    onStateChange: (PlayerState) -> Unit,
    onSettingsChange: (WorkoutSettings) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInstruction: (Exercise) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val otherAudioPlaying = rememberOtherAudioPlaying()
    val cues = remember { WorkoutCues(context) }
    DisposableEffect(Unit) { onDispose { cues.release() } }
    var showMusic by remember { mutableStateOf(false) }
    val exercise = state.exercise

    // Keep fetching the coming exercises' videos (paused while the player itself is loading).
    val upcoming = remember(state.step / state.sets) {
        state.exercises.drop((state.step / state.sets).coerceAtLeast(0))
    }
    PreloadExerciseMedia(upcoming)

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestState by rememberUpdatedState(state)
    val latestSettings by rememberUpdatedState(settings)
    val latestOnStateChange by rememberUpdatedState(onStateChange)

    // One tick per second while running, timed against the clock so it doesn't drift, and
    // only while the app is on screen: in the background the timer waits for the user.
    // Skip / Previous / Pause restart it, so a new phase always gets a full first second.
    LaunchedEffect(state.phase, state.step, state.paused) {
        if (state.paused || state.phase == PlayerPhase.Done) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var nextTick = SystemClock.elapsedRealtime() + 1000
            while (true) {
                delay((nextTick - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
                nextTick += 1000
                // On screen, so this is up to date (it is redrawn many times a second).
                val current = latestState
                if (current.paused || current.phase == PlayerPhase.Done) break
                val s = if (current.phase == PlayerPhase.Work) current.workedOneSecond() else current
                latestOnStateChange(
                    if (s.remaining > 1) s.copy(remaining = s.remaining - 1) else s.timeUp(latestSettings)
                )
            }
        }
    }
    // Leaving the app mid-exercise pauses it, so the user comes back to a paused set.
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            val s = latestState
            if (event == Lifecycle.Event.ON_STOP && s.phase == PlayerPhase.Work && !s.paused) {
                latestOnStateChange(s.copy(paused = true))
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    // Sounds: count the last three seconds, announce each new phase.
    LaunchedEffect(state.phase, state.step, state.remaining) {
        if (!state.paused && state.phase != PlayerPhase.Done && state.remaining in 1..3 && state.remaining < state.phaseLength) {
            cues.countdown(settings, state.remaining)
        }
    }
    LaunchedEffect(state.phase, state.step) {
        val text = when (state.phase) {
            PlayerPhase.Ready -> context.getString(R.string.ready_to_go)
            PlayerPhase.Work -> exercise?.name.orEmpty()
            PlayerPhase.Rest -> context.getString(R.string.rest)
            PlayerPhase.Done -> context.getString(R.string.well_done)
        }
        cues.phaseStart(settings, text)
    }

    fun pauseThen(action: () -> Unit) {
        if (state.phase == PlayerPhase.Work && !state.paused) onStateChange(state.copy(paused = true))
        action()
    }

    // Leaving ends the workout (only the sets done so far stay in the history), so once it
    // has started, Back pauses and asks first.
    var confirmLeave by remember { mutableStateOf(false) }
    var resumeAfterDialog by remember { mutableStateOf(false) }
    val inProgress = state.phase == PlayerPhase.Work || state.phase == PlayerPhase.Rest
    fun requestLeave() {
        if (!inProgress) {
            onBack()
            return
        }
        resumeAfterDialog = !state.paused
        if (!state.paused) onStateChange(state.copy(paused = true))
        confirmLeave = true
    }
    BackHandler(enabled = inProgress) { requestLeave() }
    if (confirmLeave) {
        val keepGoing = {
            confirmLeave = false
            if (resumeAfterDialog) latestOnStateChange(latestState.copy(paused = false))
        }
        AlertDialog(
            onDismissRequest = keepGoing,
            containerColor = Color.White,
            titleContentColor = AssessmentTitleColor,
            textContentColor = AssessmentTitleColor,
            title = {
                Text(stringResource(R.string.leave_workout_title), fontFamily = SourceSansPro, fontWeight = FontWeight.Bold)
            },
            text = { Text(stringResource(R.string.leave_workout_body), fontFamily = SourceSansPro) },
            confirmButton = {
                TextButton(onClick = keepGoing) {
                    Text(stringResource(R.string.keep_going), color = WorkoutAccent, fontFamily = SourceSansPro, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    onBack()
                }) {
                    Text(stringResource(R.string.leave_workout), color = Color(0xFFEB5757), fontFamily = SourceSansPro)
                }
            }
        )
    }

    WorkoutTopBar(title = stringResource(R.string.exercise_title), onBack = ::requestLeave)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
    ) {
        // Demo video for the current exercise; it follows Pause / Resume.
        ExerciseMedia(
            exercise = exercise,
            playing = state.phase == PlayerPhase.Work && !state.paused,
            // Same Mute / volume as the beeps and voice in Workout setting.
            volume = if (settings.muted || otherAudioPlaying) 0f else settings.volume,
            modifier = Modifier.fillMaxSize()
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            HeaderIcon(R.drawable.ic_hexagon_settings, R.string.workout_setting) { pauseThen(onOpenSettings) }
            HeaderIcon(R.drawable.ic_music_note, R.string.background_music) { showMusic = true }
            HeaderIcon(R.drawable.ic_info, R.string.instruction) {
                exercise?.let { pauseThen { onOpenInstruction(it) } }
            }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        when (state.phase) {
            PlayerPhase.Ready, PlayerPhase.Rest -> {
                Text(
                    text = stringResource(if (state.phase == PlayerPhase.Ready) R.string.ready_to_go else R.string.rest),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Black,
                    fontSize = 24.sp,
                    color = WorkoutAccent
                )
                val next = if (state.phase == PlayerPhase.Rest) {
                    state.copy(step = state.step + 1).let {
                        stringResource(R.string.next_exercise_set, it.exercise?.name.orEmpty(), it.set, state.sets)
                    }
                } else {
                    exercise?.name.orEmpty()
                }
                Text(text = next, fontFamily = SourceSansPro, fontSize = 15.sp, color = TextSecondary, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(10.dp))
                BigClock(state.remaining)
            }

            PlayerPhase.Work -> {
                Text(
                    text = exercise?.name.orEmpty(),
                    fontFamily = SourceSansPro,
                    fontSize = 19.sp,
                    color = AssessmentTitleColor,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.set_of, state.set, state.sets),
                    fontFamily = SourceSansPro,
                    fontSize = 13.sp,
                    color = TextSecondary
                )
                BigClock(state.remaining)
            }

            PlayerPhase.Done -> {
                Text(
                    text = stringResource(R.string.well_done),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Black,
                    fontSize = 26.sp,
                    color = WorkoutAccent
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        if (state.countsAsDone) R.string.workout_completed else R.string.workout_ended_early,
                        state.title
                    ),
                    fontFamily = SourceSansPro,
                    fontSize = 15.sp,
                    color = AssessmentTitleColor,
                    textAlign = TextAlign.Center
                )
                // What was actually done, not the planned length.
                Text(
                    text = stringResource(
                        R.string.workout_result_stats,
                        (state.workedSeconds + 30) / 60,
                        state.workedKcal.roundToInt(),
                        state.stepCount - state.skippedSteps.size,
                        state.stepCount
                    ),
                    fontFamily = SourceSansPro,
                    fontSize = 13.sp,
                    color = TextSecondary
                )
                if (state.planSessionIndex != null && !state.countsAsDone) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.workout_not_counted),
                        fontFamily = SourceSansPro,
                        fontSize = 13.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    when (state.phase) {
        PlayerPhase.Ready, PlayerPhase.Rest -> CenteredButton(stringResource(R.string.skip)) {
            onStateChange(state.advance(settings))
        }

        PlayerPhase.Done -> CenteredButton(stringResource(R.string.finish), onClick = onBack)

        PlayerPhase.Work -> {
            val fraction by animateFloatAsState(
                targetValue = if (state.phaseLength > 0) 1f - state.remaining / state.phaseLength.toFloat() else 0f,
                label = "exerciseProgress"
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 44.dp)
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFEDEDEF))
                    .clickable { onStateChange(state.copy(paused = !state.paused)) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(10.dp))
                        .background(WorkoutAccent)
                )
                Text(
                    text = stringResource(if (state.paused) R.string.resume else R.string.pause),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = AssessmentTitleColor,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 44.dp, vertical = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StepButton(
                    text = stringResource(R.string.previous),
                    iconRes = R.drawable.ic_skip_previous,
                    iconFirst = true,
                    enabled = state.step > 0,
                    onClick = { onStateChange(state.previous()) }
                )
                StepButton(
                    text = stringResource(R.string.skip),
                    iconRes = R.drawable.ic_skip_next,
                    iconFirst = false,
                    onClick = { onStateChange(state.skip(settings)) }
                )
            }
        }
    }

    if (showMusic) {
        MusicDialog(settings = settings, onChange = onSettingsChange, onDismiss = { showMusic = false })
    }
}

@Composable
private fun BigClock(seconds: Int) {
    Text(
        text = formatClock(seconds),
        fontFamily = SourceSansPro,
        fontWeight = FontWeight.Black,
        fontSize = 52.sp,
        color = Color.Black
    )
}

@Composable
private fun HeaderIcon(@DrawableRes icon: Int, label: Int, onClick: () -> Unit) {
    Icon(
        painter = painterResource(icon),
        contentDescription = stringResource(label),
        tint = Color.White,
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(6.dp)
    )
}

@Composable
private fun CenteredButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 50.dp),
        contentAlignment = Alignment.Center
    ) {
        WorkoutPrimaryButton(text = text, onClick = onClick, modifier = Modifier.width(168.dp))
    }
}

@Composable
private fun StepButton(
    text: String,
    @DrawableRes iconRes: Int,
    iconFirst: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp)
    ) {
        val color = if (enabled) AssessmentTitleColor else AssessmentTitleColor.copy(alpha = 0.35f)
        @Composable
        fun icon() = Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp)
        )
        if (iconFirst) {
            icon()
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(text = text, fontFamily = SourceSansPro, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = color)
        if (!iconFirst) {
            Spacer(modifier = Modifier.width(4.dp))
            icon()
        }
    }
}
