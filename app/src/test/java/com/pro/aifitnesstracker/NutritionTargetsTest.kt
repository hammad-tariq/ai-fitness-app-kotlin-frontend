package com.pro.aifitnesstracker.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionTargetsTest {

    private fun profile(
        goal: FitnessGoal = FitnessGoal.LoseWeight,
        gender: Gender = Gender.Male,
        age: Int = 28,
        days: Int = 4,
        diet: DietPreference = DietPreference.Traditional
    ) = AssessmentProfile(
        goal = goal,
        gender = gender,
        age = age,
        weightKg = 80,
        experienced = false,
        limitations = emptyList(),
        diet = diet,
        daysPerWeek = days,
        sleep = SleepQuality.Normal,
        createdEpochDay = 0
    )

    @Test
    fun weightLossTargetsForAnAdultMan() {
        // Resting 15.057 × 80 + 692.2 = 1,897; × 1.4 for 4 days = 2,655; minus 20% = 2,124.
        val t = nutritionTargets(profile(), 80f, null)
        assertEquals(2120, t.kcal)
        assertEquals(128, t.proteinG) // 1.6 g per kg
        assertEquals(71, t.fatG) // 30% of calories
        assertEquals(243, t.carbsG) // the rest
    }

    @Test
    fun deficitNeverGoesBelowTheFloor() {
        val t = nutritionTargets(profile(gender = Gender.Female, age = 65, days = 2), 50f, null)
        assertEquals(1200, t.kcal)
    }

    @Test
    fun underEighteenGetsMaintenanceOnly() {
        val lose = nutritionTargets(profile(goal = FitnessGoal.LoseWeight, age = 15), 70f, 60f)
        val bulk = nutritionTargets(profile(goal = FitnessGoal.Bulks, age = 15), 70f, null)
        assertEquals(lose.kcal, bulk.kcal)
    }

    @Test
    fun targetWeightDecidesTheDirection() {
        val maintain = nutritionTargets(profile(goal = FitnessGoal.JustTrying), 80f, null)
        val gain = nutritionTargets(profile(goal = FitnessGoal.LoseWeight), 80f, 85f)
        val lose = nutritionTargets(profile(goal = FitnessGoal.Bulks), 80f, 72f)
        assertTrue(gain.kcal > maintain.kcal)
        assertTrue(lose.kcal < maintain.kcal)
        // Protein is counted on the lower, target weight: 1.6 × 72.
        assertEquals(115, lose.proteinG)
    }

    @Test
    fun dietChangesTheSplit() {
        val keto = nutritionTargets(profile(diet = DietPreference.Specialized), 80f, null)
        val carbs = nutritionTargets(profile(diet = DietPreference.Carbo), 80f, null)
        assertTrue(keto.fatG > carbs.fatG)
        assertTrue(keto.carbsG < carbs.carbsG)
    }
}
