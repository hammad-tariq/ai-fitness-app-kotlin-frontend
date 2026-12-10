package com.pro.aifitnesstracker.ui.screens

import android.content.Context
import java.util.Locale

/**
 * The setup answers in one line for the AI Coach, e.g. "goal: lose weight; male, 32 years
 * old, 78 kg; new to training; physical limitations: Back Pain; ...". Null before setup.
 * Sent with each message to the coach (see CoachProfileNote).
 */
internal fun coachProfileSummary(context: Context): String? {
    val profile = WorkoutPlanStore.loadProfile(context) ?: return null
    val weights = WeightStore.load(context)
    val weightKg = weights.logs.firstOrNull()?.weightKg ?: weights.currentWeightKg ?: profile.weightKg.toFloat()
    val plan = buildWorkoutPlan(profile)
    val parts = listOf(
        "goal: " + when (profile.goal) {
            FitnessGoal.LoseWeight -> "lose weight"
            FitnessGoal.Bulks -> "build muscle"
            FitnessGoal.Endurance -> "build endurance"
            FitnessGoal.AiCoach, FitnessGoal.JustTrying -> "general fitness"
        },
        (if (profile.gender == Gender.Male) "male" else "female") +
            ", ${profile.age} years old, ${String.format(Locale.US, "%.0f", weightKg)} kg",
        if (profile.experienced) "has trained before" else "new to training",
        "physical limitations: " + profile.limitations.joinToString(", ").ifBlank { "none" },
        "diet: " + when (profile.diet) {
            DietPreference.PlantBased -> "plant-based or vegan"
            DietPreference.Traditional -> "traditional"
            DietPreference.Specialized -> "paleo or keto"
            DietPreference.Carbo -> "carb-based"
        },
        "trains ${profile.daysPerWeek} days a week",
        "sleep: " + when (profile.sleep) {
            SleepQuality.Excellent -> "more than 8 hours"
            SleepQuality.Great -> "7-8 hours"
            SleepQuality.Normal -> "6-7 hours"
            SleepQuality.Bad -> "3-4 hours"
            SleepQuality.Insomniac -> "under 2 hours"
        },
        "plan in the app: ${plan.name} (${plan.level.label}), week ${WorkoutPlanStore.weekNumber(profile)}"
    )
    return parts.joinToString("; ") + ". Keep exercises safe for my limitations."
}
