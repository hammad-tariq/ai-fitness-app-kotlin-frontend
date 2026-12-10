package com.pro.aifitnesstracker.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.pro.aifitnesstracker.R
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Muscle groups shown in the "Focus Area" row and as filter chips. */
enum class FocusArea(val label: String, @DrawableRes val imageRes: Int) {
    FullBody("Full Body", R.drawable.ful_body),
    Chest("Chest", R.drawable.chest),
    Back("Back", R.drawable.back),
    Shoulders("Shoulders", R.drawable.shoulders),
    Arms("Arms", R.drawable.arms),
    Abs("Abs & Core", R.drawable.abs),
    Legs("Legs", R.drawable.legs),
    Calves("Calves", R.drawable.calves)
}

/**
 * Body weight used for calorie estimates. HomeScreen sets it from the user's profile
 * (latest weight log, else the assessment answer); 70 kg until then.
 */
object UserBody {
    var weightKg by mutableFloatStateOf(70f)
}

data class Exercise(
    val id: String,
    val name: String,
    /** Work time for one set. */
    val seconds: Int,
    /** Metabolic equivalent (Compendium of Physical Activities). */
    val met: Float,
    val focusAreas: List<FocusArea>
) {
    /** Thumbnail = picture of the main muscle group the exercise works. */
    @get:DrawableRes
    val imageRes: Int get() = focusAreas.first().imageRes

    val durationLabel: String get() = "%02d : %02d".format(seconds / 60, seconds % 60)

    /** kcal for one set: MET x 3.5 x kg / 200 per minute of work. */
    fun kcalPerSet(weightKg: Float = UserBody.weightKg): Float = met * 3.5f * weightKg / 200f * seconds / 60f

    /** Rounded kcal for one set, for labels. */
    val kcal: Int get() = kcalPerSet().roundToInt().coerceAtLeast(1)
}

data class WorkoutProgram(
    val id: String,
    val title: String,
    @DrawableRes val imageRes: Int,
    val background: Color,
    val accent: Color,
    val exerciseIds: List<String>,
    val sets: Int = DefaultSets
) {
    val exercises: List<Exercise> get() = exerciseIds.mapNotNull { WorkoutCatalog.exercise(it) }
    val minutes: Int get() = workoutMinutes(exercises, sets)
    val kcal: Int get() = workoutKcal(exercises, sets)
}

/** Library workouts use 3 sets; rests (default 15 s) are included in the minute estimate. */
const val DefaultSets = 3
const val DefaultRestSeconds = 15

fun workoutMinutes(exercises: List<Exercise>, sets: Int = DefaultSets, restSeconds: Int = DefaultRestSeconds): Int =
    ceil(exercises.sumOf { (it.seconds + restSeconds) * sets } / 60f).toInt()

fun workoutKcal(exercises: List<Exercise>, sets: Int = DefaultSets): Int =
    (exercises.sumOf { it.kcalPerSet().toDouble() } * sets).roundToInt()

object WorkoutCatalog {
    private fun ex(id: String, name: String, seconds: Int, met: Float, vararg areas: FocusArea) =
        Exercise(id, name, seconds, met, areas.toList())

    val exercises: List<Exercise> = listOf(
        ex("push_ups", "Push-ups", 30, 8.0f, FocusArea.Chest, FocusArea.Arms, FocusArea.Shoulders, FocusArea.FullBody),
        ex("squats", "Squats", 40, 5.0f, FocusArea.Legs, FocusArea.FullBody),
        ex("lunges", "Lunges", 40, 4.0f, FocusArea.Legs, FocusArea.Calves),
        ex("burpees", "Burpees", 30, 8.0f, FocusArea.FullBody, FocusArea.Legs, FocusArea.Chest),
        ex("planks", "Planks", 45, 3.8f, FocusArea.Abs, FocusArea.FullBody, FocusArea.Shoulders),
        ex("chest_press", "Chest Press", 40, 5.0f, FocusArea.Chest, FocusArea.Arms),
        ex("shoulder_press", "Shoulder Press", 40, 5.0f, FocusArea.Shoulders, FocusArea.Arms),
        ex("bicep_curls", "Bicep Curls", 35, 3.5f, FocusArea.Arms),
        ex("rows", "Rows", 40, 5.0f, FocusArea.Back, FocusArea.Arms),
        ex("glute_bridges", "Glute Bridges", 40, 3.5f, FocusArea.Legs, FocusArea.Abs),
        ex("calf_raises", "Calf Raises", 35, 3.0f, FocusArea.Calves, FocusArea.Legs),
        ex("step_ups", "Step-ups", 40, 6.0f, FocusArea.Legs, FocusArea.Calves),
        ex("crunches", "Crunches", 35, 3.8f, FocusArea.Abs),
        ex("leg_raises", "Leg Raises", 35, 3.8f, FocusArea.Abs, FocusArea.Legs),
        ex("bicycle_crunches", "Bicycle Crunches", 35, 4.0f, FocusArea.Abs),
        ex("dead_bugs", "Dead Bugs", 40, 3.0f, FocusArea.Abs, FocusArea.Back),
        ex("jumping_jacks", "Jumping Jacks", 30, 8.0f, FocusArea.FullBody, FocusArea.Calves),
        ex("mountain_climbers", "Mountain Climbers", 30, 8.0f, FocusArea.FullBody, FocusArea.Abs, FocusArea.Shoulders),
        ex("high_knees", "High Knees", 30, 8.0f, FocusArea.FullBody, FocusArea.Legs, FocusArea.Calves),
        ex("bench_press", "Barbell Bench Press", 40, 6.0f, FocusArea.Chest, FocusArea.Arms, FocusArea.Shoulders),
        ex("deadlifts", "Deadlifts", 40, 6.0f, FocusArea.Back, FocusArea.Legs, FocusArea.FullBody),
        ex("overhead_press", "Overhead Press", 40, 5.0f, FocusArea.Shoulders, FocusArea.Arms),
        ex("cat_cow", "Cat-Cow", 45, 2.5f, FocusArea.Back, FocusArea.Abs),
        ex("childs_pose", "Child's Pose", 45, 2.0f, FocusArea.Back, FocusArea.Shoulders),
        ex("downward_dog", "Downward Dog", 45, 2.5f, FocusArea.FullBody, FocusArea.Calves, FocusArea.Shoulders),
        ex("hip_stretches", "Hip Stretches", 45, 2.3f, FocusArea.Legs),
        ex("gentle_stretches", "Gentle Stretches", 45, 2.3f, FocusArea.FullBody),
        ex("mobility_drills", "Mobility Drills", 40, 2.8f, FocusArea.FullBody, FocusArea.Shoulders),
        ex("breathing", "Breathing Exercises", 60, 1.5f, FocusArea.FullBody)
    )

    private val byId = exercises.associateBy { it.id }

    /** Pose pictures ("*_statue") for the exercises that have one. */
    private val photos: Map<String, Int> = mapOf(
        "push_ups" to R.drawable.pushups_statue,
        "squats" to R.drawable.squats_statue,
        "lunges" to R.drawable.lunges_statue,
        "burpees" to R.drawable.burpees_statue,
        "planks" to R.drawable.planl_statue,
        "chest_press" to R.drawable.chestpress_statue,
        "shoulder_press" to R.drawable.shulderpress_statue,
        "overhead_press" to R.drawable.shulderpress_statue,
        "bicep_curls" to R.drawable.bicep_curls_statue,
        "step_ups" to R.drawable.step_ups_statue,
        "crunches" to R.drawable.crunshes_statue,
        "leg_raises" to R.drawable.legraises_statue,
        "bicycle_crunches" to R.drawable.bicycler_crunhes_statue,
        "dead_bugs" to R.drawable.dead_bugs_statue,
        "jumping_jacks" to R.drawable.jumpingjacks_statue,
        "mountain_climbers" to R.drawable.mountainclibers_statue,
        "high_knees" to R.drawable.highkness_statue,
        "bench_press" to R.drawable.bench_press_statue,
        "deadlifts" to R.drawable.deadlifts_statue
    )

    /** The exercise's own pose picture, or null when there isn't one yet. */
    @DrawableRes
    fun photoFor(exercise: Exercise): Int? = photos[exercise.id]

    fun exercise(id: String): Exercise? = byId[id]

    fun exercisesFor(area: FocusArea?): List<Exercise> =
        if (area == null) exercises else exercises.filter { area in it.focusAreas }

    /** "Pick for you" programs — same 8 workouts as the Home screen cards. */
    val programs: List<WorkoutProgram> = listOf(
        WorkoutProgram(
            "full_body", "Full Body Workout", R.drawable.full_body_workout,
            Color(0xFFA29BF0), Color(0xFF5F59A1),
            listOf("push_ups", "squats", "lunges", "burpees", "planks")
        ),
        WorkoutProgram(
            "upper_body", "Upper Body Workout", R.drawable.upper_body_workout,
            Color(0xFFF59494), Color(0xFFBA6767),
            listOf("push_ups", "chest_press", "shoulder_press", "bicep_curls", "rows")
        ),
        WorkoutProgram(
            "lower_body", "Lower Body Workout", R.drawable.lower_body_workout,
            Color(0xFF82C9B5), Color(0xFF63B49D),
            listOf("squats", "lunges", "glute_bridges", "calf_raises", "step_ups")
        ),
        WorkoutProgram(
            "abs_core", "Abs & Core Workout", R.drawable.abs_work_out,
            Color(0xFF48A7D6), Color(0xFF1D79A7),
            listOf("planks", "crunches", "leg_raises", "bicycle_crunches", "dead_bugs")
        ),
        WorkoutProgram(
            "fat_loss", "Fat Loss & HIIT", R.drawable.fat_loss,
            Color(0xFFF3B477), Color(0xFFE39345),
            listOf("jumping_jacks", "mountain_climbers", "high_knees", "burpees")
        ),
        WorkoutProgram(
            "muscle_building", "Muscle Building", R.drawable.muscle_building,
            Color(0xFFB69AE8), Color(0xFF9271CE),
            listOf("bench_press", "deadlifts", "squats", "rows", "overhead_press")
        ),
        WorkoutProgram(
            "yoga", "Yoga & Flexibility", R.drawable.yoga,
            Color(0xFFA4C6A0), Color(0xFF8AB585),
            listOf("cat_cow", "childs_pose", "downward_dog", "hip_stretches")
        ),
        WorkoutProgram(
            "recovery", "Recovery & Stretching", R.drawable.recovery_exe,
            Color(0xFF85C7E8), Color(0xFF68B5DB),
            listOf("gentle_stretches", "mobility_drills", "breathing")
        )
    )

    /** "Stretching & Warm Up" cards (alternating purple / pink like the design). */
    val warmups: List<WorkoutProgram> = listOf(
        WorkoutProgram(
            "warmup_before", "Before Workout Warmup", R.drawable.main_screen_work,
            Color(0xFFA29BF0), Color(0xFF5F59A1),
            listOf(
                "jumping_jacks", "high_knees", "mobility_drills", "hip_stretches",
                "cat_cow", "downward_dog", "gentle_stretches", "breathing"
            ),
            // One round: a warm-up should take minutes (about 7), not most of a workout.
            sets = 1
        ),
        WorkoutProgram(
            "warmup_flexibility", "Yoga & Flexibility", R.drawable.main_screen_work,
            Color(0xFFF59494), Color(0xFFBA6767),
            listOf("cat_cow", "childs_pose", "downward_dog", "hip_stretches")
        ),
        WorkoutProgram(
            "warmup_recovery", "Recovery & Stretching", R.drawable.main_screen_work,
            Color(0xFFA29BF0), Color(0xFF5F59A1),
            listOf("gentle_stretches", "mobility_drills", "breathing")
        )
    )

    fun program(id: String): WorkoutProgram? =
        (programs + warmups).firstOrNull { it.id == id }
}
