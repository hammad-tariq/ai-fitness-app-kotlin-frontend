package com.pro.aifitnesstracker

import com.pro.aifitnesstracker.ui.screens.AssessmentProfile
import com.pro.aifitnesstracker.ui.screens.DietPreference
import com.pro.aifitnesstracker.ui.screens.FitnessGoal
import com.pro.aifitnesstracker.ui.screens.FocusArea
import com.pro.aifitnesstracker.ui.screens.Gender
import com.pro.aifitnesstracker.ui.screens.PlanLevel
import com.pro.aifitnesstracker.ui.screens.SleepQuality
import com.pro.aifitnesstracker.ui.screens.buildWorkoutPlan
import com.pro.aifitnesstracker.ui.screens.mondayOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutPlanTest {

    private fun profile(
        goal: FitnessGoal = FitnessGoal.LoseWeight,
        age: Int = 28,
        experienced: Boolean = false,
        limitations: List<String> = emptyList(),
        days: Int = 4,
        sleep: SleepQuality = SleepQuality.Normal
    ) = AssessmentProfile(
        goal = goal,
        gender = Gender.Male,
        age = age,
        weightKg = 80,
        experienced = experienced,
        limitations = limitations,
        diet = DietPreference.Traditional,
        daysPerWeek = days,
        sleep = sleep,
        createdEpochDay = 0
    )

    @Test
    fun sessionCountMatchesCommittedDays() {
        for (days in 1..7) {
            for (goal in FitnessGoal.entries) {
                val plan = buildWorkoutPlan(profile(goal = goal, days = days))
                assertEquals("$goal / $days days", days, plan.sessions.size)
                plan.sessions.forEach { assertTrue(it.exercises.size >= 4) }
            }
        }
    }

    @Test
    fun levelFollowsExperienceAndAge() {
        val beginner = buildWorkoutPlan(profile(experienced = false))
        val intermediate = buildWorkoutPlan(profile(experienced = true))
        val senior = buildWorkoutPlan(profile(experienced = true, age = 65))
        assertEquals(PlanLevel.Beginner, beginner.level)
        assertEquals(PlanLevel.Intermediate, intermediate.level)
        assertEquals(PlanLevel.Beginner, senior.level)
        assertEquals(3, beginner.sessions.first().sets)
        assertEquals(2, senior.sessions.first().sets)
        assertEquals(30, beginner.sessions.first().exercises.first().seconds)
        assertEquals(45, intermediate.sessions.first().exercises.first().seconds)
        // Beginners never get heavy barbell lifts.
        val bulkBeginner = buildWorkoutPlan(profile(goal = FitnessGoal.Bulks, days = 5))
        val ids = bulkBeginner.sessions.flatMap { s -> s.exercises.map { it.id } }
        assertTrue(ids.none { it in setOf("bench_press", "deadlifts", "overhead_press") })
    }

    @Test
    fun limitationsRemoveRiskyExercises() {
        val plan = buildWorkoutPlan(
            profile(experienced = true, limitations = listOf("Back Pain", "Arthritis"), days = 6)
        )
        val ids = plan.sessions.flatMap { s -> s.exercises.map { it.id } }.toSet()
        val risky = setOf("deadlifts", "burpees", "rows", "jumping_jacks", "high_knees", "lunges", "mountain_climbers")
        assertTrue("found ${ids intersect risky}", (ids intersect risky).isEmpty())
    }

    @Test
    fun fillersStayOnTheSessionFocus() {
        // Back pain and knee pain remove most core and cardio moves; the gaps are filled with
        // moves for the same body area, never with stretches.
        val limits = listOf(emptyList(), listOf("Back Pain"), listOf("Back Pain", "Knee Pain", "Asthma"))
        for (goal in FitnessGoal.entries) for (lim in limits) for (experienced in listOf(false, true)) {
            val plan = buildWorkoutPlan(profile(goal = goal, days = 6, limitations = lim, experienced = experienced))
            plan.sessions.forEach { s ->
                val ids = s.exercises.map { it.id }
                assertTrue("${s.title} $lim: $ids", s.exercises.size >= 4)
                if (s.title.startsWith("Core")) {
                    assertTrue("${s.title} $lim: $ids", s.exercises.all { FocusArea.Abs in it.focusAreas })
                }
                if (s.title.startsWith("Pull")) {
                    assertTrue("${s.title} $lim: $ids", s.exercises.none { FocusArea.Chest in it.focusAreas })
                }
                if (!s.title.startsWith("Mobility")) {
                    assertTrue("${s.title} $lim: $ids", s.exercises.none { it.met < 3f })
                }
            }
        }
    }

    @Test
    fun poorSleepAddsRecoveryDay() {
        val plan = buildWorkoutPlan(profile(goal = FitnessGoal.Bulks, days = 4, sleep = SleepQuality.Insomniac))
        assertEquals("Mobility & Recovery", plan.sessions.last().title)
    }

    @Test
    fun repeatedSessionsAreNumbered() {
        val plan = buildWorkoutPlan(profile(goal = FitnessGoal.Bulks, days = 4, experienced = true))
        assertEquals(listOf("Upper Strength 1", "Lower Strength 1", "Upper Strength 2", "Lower Strength 2"), plan.sessions.map { it.title })
        // Second upper day is not a copy of the first.
        assertTrue(plan.sessions[0].exercises != plan.sessions[2].exercises)
    }

    @Test
    fun mondayMath() {
        // 1970-01-01 (day 0) was a Thursday; Monday before it is day -3.
        assertEquals(-3L, mondayOf(0))
        assertEquals(4L, mondayOf(4)) // 1970-01-05 Monday
        assertEquals(4L, mondayOf(10)) // following Sunday
    }

    @Test
    fun printSamplePlans() {
        listOf(
            profile(goal = FitnessGoal.LoseWeight, days = 4),
            profile(goal = FitnessGoal.Bulks, experienced = true, days = 5),
            profile(goal = FitnessGoal.Endurance, age = 55, limitations = listOf("Asthma"), days = 3)
        ).forEach { p ->
            val plan = buildWorkoutPlan(p)
            println("== ${plan.name} (${plan.level}) ${p.goal} ${p.daysPerWeek}d")
            plan.sessions.forEach { s ->
                println("  ${s.title}: ${s.minutes}min ${s.kcal}kcal x${s.sets} -> ${s.exercises.joinToString { "${it.name}(${it.seconds}s)" }}")
            }
        }
    }
}
