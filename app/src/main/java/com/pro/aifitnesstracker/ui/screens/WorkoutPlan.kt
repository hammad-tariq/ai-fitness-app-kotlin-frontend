package com.pro.aifitnesstracker.ui.screens

import android.content.Context
import org.json.JSONArray
import java.util.Calendar

/** Today as days since 1970-01-01 in the phone's time zone (java.time needs API 26). */
fun todayEpochDay(): Long {
    val c = Calendar.getInstance()
    val local = c.timeInMillis + c.get(Calendar.ZONE_OFFSET) + c.get(Calendar.DST_OFFSET)
    return Math.floorDiv(local, 86_400_000L)
}

/** Monday on or before [epochDay] (1970-01-01 was a Thursday). */
fun mondayOf(epochDay: Long): Long = epochDay - Math.floorMod(epochDay + 3, 7L)

/** Answers from the assessment screens. */
data class AssessmentProfile(
    val goal: FitnessGoal,
    val gender: Gender,
    val age: Int,
    val weightKg: Int,
    val experienced: Boolean,
    val limitations: List<String>,
    val diet: DietPreference,
    val daysPerWeek: Int,
    val sleep: SleepQuality,
    /** Day the plan was created (epoch day), used for the week number. */
    val createdEpochDay: Long = todayEpochDay()
)

enum class PlanLevel(val label: String) { Beginner("Beginner"), Intermediate("Intermediate") }

data class PlanSession(
    val index: Int,
    val title: String,
    val exercises: List<Exercise>,
    val sets: Int
) {
    val minutes: Int get() = workoutMinutes(exercises, sets)
    val kcal: Int get() = workoutKcal(exercises, sets)
}

/** One week of sessions, repeated every week. */
data class WorkoutPlan(
    val name: String,
    val level: PlanLevel,
    val sessions: List<PlanSession>
)

private enum class SessionType(val title: String, val pool: List<String>) {
    FatBurn("Fat Burn", listOf("jumping_jacks", "high_knees", "squats", "mountain_climbers", "push_ups", "burpees", "bicycle_crunches", "lunges", "planks", "step_ups")),
    FullBody("Full Body", listOf("squats", "push_ups", "rows", "lunges", "glute_bridges", "planks", "shoulder_press", "dead_bugs")),
    Upper("Upper Strength", listOf("push_ups", "rows", "chest_press", "shoulder_press", "bicep_curls", "overhead_press", "planks")),
    Lower("Lower Strength", listOf("squats", "lunges", "glute_bridges", "step_ups", "deadlifts", "calf_raises", "leg_raises")),
    Push("Push Day", listOf("bench_press", "push_ups", "chest_press", "overhead_press", "shoulder_press", "planks")),
    Pull("Pull Day", listOf("deadlifts", "rows", "bicep_curls", "dead_bugs", "leg_raises", "glute_bridges")),
    Legs("Leg Day", listOf("squats", "lunges", "glute_bridges", "step_ups", "calf_raises", "deadlifts")),
    Core("Core", listOf("planks", "crunches", "dead_bugs", "bicycle_crunches", "leg_raises", "mountain_climbers")),
    Cardio("Cardio Endurance", listOf("jumping_jacks", "step_ups", "high_knees", "squats", "mountain_climbers", "lunges", "burpees")),
    Mobility("Mobility & Recovery", listOf("cat_cow", "downward_dog", "hip_stretches", "childs_pose", "mobility_drills", "breathing", "gentle_stretches"))
}

/** Gentle exercises used to fill a session when limitations remove too many. */
private val lowImpactFallback = listOf(
    "glute_bridges", "dead_bugs", "planks", "calf_raises", "crunches",
    "cat_cow", "mobility_drills", "hip_stretches", "gentle_stretches", "breathing"
)

/** Heavy barbell lifts kept out of beginner plans, with a beginner-friendly swap. */
private val beginnerSwaps = mapOf(
    "bench_press" to "chest_press",
    "deadlifts" to "glute_bridges",
    "overhead_press" to "shoulder_press",
    "burpees" to "squats"
)

/** Exercises to avoid for limitations typed or picked on the assessment. */
private fun excludedFor(limitations: List<String>): Set<String> {
    val text = limitations.joinToString(" ").lowercase()
    val out = mutableSetOf<String>()
    if ("back" in text || "spine" in text) {
        out += listOf("deadlifts", "burpees", "rows", "leg_raises", "bicycle_crunches", "overhead_press")
    }
    if ("arthritis" in text || "knee" in text || "joint" in text) {
        out += listOf("burpees", "jumping_jacks", "high_knees", "mountain_climbers", "lunges", "step_ups")
    }
    if ("asthma" in text) {
        out += listOf("burpees", "high_knees", "mountain_climbers", "jumping_jacks")
    }
    if ("obes" in text) {
        out += listOf("burpees", "jumping_jacks", "high_knees", "mountain_climbers")
    }
    if ("shoulder" in text) {
        out += listOf("overhead_press", "shoulder_press", "bench_press")
    }
    if ("wrist" in text) {
        out += listOf("push_ups", "mountain_climbers", "burpees")
    }
    return out
}

private fun rotationFor(goal: FitnessGoal, days: Int): List<SessionType> = when (goal) {
    FitnessGoal.LoseWeight -> listOf(
        SessionType.FatBurn, SessionType.FullBody, SessionType.Core, SessionType.Cardio,
        SessionType.FatBurn, SessionType.Lower, SessionType.Mobility
    )
    FitnessGoal.Bulks -> when {
        days <= 3 -> listOf(SessionType.FullBody, SessionType.Upper, SessionType.Lower)
        days == 4 -> listOf(SessionType.Upper, SessionType.Lower, SessionType.Upper, SessionType.Lower)
        else -> listOf(
            SessionType.Push, SessionType.Pull, SessionType.Legs,
            SessionType.Push, SessionType.Pull, SessionType.Legs, SessionType.Mobility
        )
    }
    FitnessGoal.Endurance -> listOf(
        SessionType.Cardio, SessionType.Lower, SessionType.Core, SessionType.FullBody,
        SessionType.Cardio, SessionType.Upper, SessionType.Mobility
    )
    FitnessGoal.AiCoach, FitnessGoal.JustTrying -> listOf(
        SessionType.FullBody, SessionType.Upper, SessionType.Lower, SessionType.Core,
        SessionType.Cardio, SessionType.FullBody, SessionType.Mobility
    )
}.take(days.coerceIn(1, 7))

private fun planName(goal: FitnessGoal) = when (goal) {
    FitnessGoal.LoseWeight -> "Fat Loss Plan"
    FitnessGoal.Bulks -> "Muscle Building Plan"
    FitnessGoal.Endurance -> "Endurance Plan"
    FitnessGoal.AiCoach, FitnessGoal.JustTrying -> "Balanced Fitness Plan"
}

/** Builds the weekly plan from the assessment answers. Same answers always give the same plan. */
fun buildWorkoutPlan(profile: AssessmentProfile): WorkoutPlan {
    val level = if (profile.experienced && profile.age < 60) PlanLevel.Intermediate else PlanLevel.Beginner
    val poorSleep = profile.sleep == SleepQuality.Bad || profile.sleep == SleepQuality.Insomniac
    val excluded = excludedFor(profile.limitations)

    var types = rotationFor(profile.goal, profile.daysPerWeek)
    // Poor sleep: make the last session of a 4+ day week a recovery day.
    if (poorSleep && types.size >= 4 && SessionType.Mobility !in types) {
        types = types.dropLast(1) + SessionType.Mobility
    }

    var perSession = if (level == PlanLevel.Intermediate) 7 else 6
    if (profile.age >= 50) perSession--
    if (poorSleep) perSession--
    perSession = perSession.coerceAtLeast(5)

    // 3 sets for everyone; 60+ gets 2 to keep sessions manageable.
    val sets = if (profile.age >= 60) 2 else 3
    val workSeconds = if (level == PlanLevel.Intermediate) 45 else 30

    val seen = mutableMapOf<SessionType, Int>()
    val sessions = types.mapIndexed { index, type ->
        val occurrence = seen.getOrDefault(type, 0)
        seen[type] = occurrence + 1

        var pool = type.pool
        if (level == PlanLevel.Beginner) pool = pool.map { beginnerSwaps[it] ?: it }
        pool = pool.distinct().filterNot { it in excluded }
        // Second "Upper Strength" etc. starts further into the pool for variety.
        val shift = if (pool.isEmpty()) 0 else (occurrence * 2) % pool.size
        pool = pool.drop(shift) + pool.take(shift)
        val count = if (type == SessionType.Mobility) 5 else perSession
        val ids = (pool + lowImpactFallback.filterNot { it in excluded || it in pool }).take(count)

        val exercises = ids.mapNotNull { WorkoutCatalog.exercise(it) }.map { ex ->
            // Stretches / holds keep their own length; everything else uses the level's work time.
            if (ex.met < 3f) ex else ex.copy(seconds = workSeconds)
        }
        val total = types.count { it == type }
        PlanSession(
            index = index,
            title = if (total > 1) "${type.title} ${occurrence + 1}" else type.title,
            exercises = exercises,
            sets = sets
        )
    }
    return WorkoutPlan(name = planName(profile.goal), level = level, sessions = sessions)
}

/** Saves the assessment answers and which plan sessions were finished each week. */
object WorkoutPlanStore {
    private const val Prefs = "workout_plan"

    fun loadProfile(context: Context): AssessmentProfile? {
        val p = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        if (!p.contains("goal")) return null
        return runCatching {
            AssessmentProfile(
                goal = FitnessGoal.valueOf(p.getString("goal", null)!!),
                gender = Gender.valueOf(p.getString("gender", null)!!),
                age = p.getInt("age", 30),
                weightKg = p.getInt("weight_kg", 70),
                experienced = p.getBoolean("experienced", false),
                limitations = JSONArray(p.getString("limitations", "[]")).let { a ->
                    List(a.length()) { a.getString(it) }
                },
                diet = DietPreference.valueOf(p.getString("diet", null)!!),
                daysPerWeek = p.getInt("days", 3),
                sleep = SleepQuality.valueOf(p.getString("sleep", null)!!),
                createdEpochDay = p.getLong("created", todayEpochDay())
            )
        }.getOrNull()
    }

    fun saveProfile(context: Context, profile: AssessmentProfile) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit()
            .putString("goal", profile.goal.name)
            .putString("gender", profile.gender.name)
            .putInt("age", profile.age)
            .putInt("weight_kg", profile.weightKg)
            .putBoolean("experienced", profile.experienced)
            .putString("limitations", JSONArray(profile.limitations).toString())
            .putString("diet", profile.diet.name)
            .putInt("days", profile.daysPerWeek)
            .putString("sleep", profile.sleep.name)
            .putLong("created", profile.createdEpochDay)
            // A new plan starts with a clean week.
            .remove("completed")
            .apply()
    }

    /** Monday of the current week, as epoch day. */
    fun currentWeekStart(): Long = mondayOf(todayEpochDay())

    /** Plan week number, 1 = the week the assessment was done. */
    fun weekNumber(profile: AssessmentProfile): Int =
        ((currentWeekStart() - mondayOf(profile.createdEpochDay)) / 7 + 1).toInt().coerceAtLeast(1)

    /** Session indexes finished in the current week. */
    fun completedThisWeek(context: Context): Set<Int> {
        val prefix = "${currentWeekStart()}:"
        return completed(context).filter { it.startsWith(prefix) }
            .mapNotNull { it.removePrefix(prefix).toIntOrNull() }
            .toSet()
    }

    fun markCompleted(context: Context, sessionIndex: Int): Set<Int> {
        val week = currentWeekStart()
        // Keep only the last few weeks.
        val kept = completed(context).filter { (it.substringBefore(':').toLongOrNull() ?: 0) >= week - 28 }
        val updated = (kept + "$week:$sessionIndex").toSet()
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit()
            .putStringSet("completed", updated)
            .apply()
        return completedThisWeek(context)
    }

    private fun completed(context: Context): Set<String> =
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
            .getStringSet("completed", emptySet())
            .orEmpty()
}

/** What the Home plan card shows. */
data class PlanCardState(
    val plan: WorkoutPlan?,
    val week: Int = 1,
    val completed: Set<Int> = emptySet()
) {
    /** First session of this week not finished yet; null when the week is done. */
    val next: PlanSession? get() = plan?.sessions?.firstOrNull { it.index !in completed }
    val done: Int get() = plan?.sessions?.count { it.index in completed } ?: 0
}
