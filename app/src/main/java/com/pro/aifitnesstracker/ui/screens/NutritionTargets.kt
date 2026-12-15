package com.pro.aifitnesstracker.ui.screens

import android.content.Context
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Daily calorie and macro targets for the Nutrition tab. */
internal data class NutritionTargets(
    val kcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int
) {
    companion object {
        /** Before setup is done. */
        val Default = NutritionTargets(kcal = 2000, proteinG = 120, carbsG = 250, fatG = 65)
    }
}

/** Targets from the setup answers, the latest logged weight and the target weight, if set. */
internal fun nutritionTargets(context: Context): NutritionTargets {
    val profile = WorkoutPlanStore.loadProfile(context) ?: return NutritionTargets.Default
    val weights = WeightStore.load(context)
    val weightKg = weights.logs.firstOrNull()?.weightKg ?: weights.currentWeightKg ?: profile.weightKg.toFloat()
    return nutritionTargets(profile, weightKg, weights.targetWeightKg)
}

/**
 * Resting energy from the Schofield (WHO/FAO/UNU) equations, which need weight, age and sex
 * but not height (the app doesn't ask for it). Daily energy adds activity for the training
 * days; the app's sessions are short (15–25 min), so each day adds 5% on top of a lightly
 * active 1.2. Weight loss takes 20% off (at most 750 kcal), muscle gain adds 10%, and under
 * 18s get maintenance only.
 */
internal fun nutritionTargets(
    profile: AssessmentProfile,
    weightKg: Float,
    targetWeightKg: Float?
): NutritionTargets {
    val w = weightKg.toDouble().coerceIn(30.0, 250.0)
    val male = profile.gender == Gender.Male
    val age = profile.age
    val restingKcal = when {
        age < 18 -> if (male) 17.686 * w + 658.2 else 13.384 * w + 692.6
        age < 30 -> if (male) 15.057 * w + 692.2 else 14.818 * w + 486.6
        age < 60 -> if (male) 11.472 * w + 873.1 else 8.126 * w + 845.6
        else -> if (male) 11.711 * w + 587.7 else 9.082 * w + 658.5
    }
    val maintenance = restingKcal * (1.2 + 0.05 * profile.daysPerWeek.coerceIn(0, 7))

    // A target weight, once set, decides the direction; otherwise the goal does.
    val direction = when {
        age < 18 -> 0
        targetWeightKg != null && targetWeightKg < weightKg - 0.5f -> -1
        targetWeightKg != null && targetWeightKg > weightKg + 0.5f -> 1
        targetWeightKg != null -> 0
        profile.goal == FitnessGoal.LoseWeight -> -1
        profile.goal == FitnessGoal.Bulks -> 1
        else -> 0
    }
    val floor = if (male) 1500.0 else 1200.0
    val kcalRaw = when (direction) {
        -1 -> max(maintenance - min(maintenance * 0.2, 750.0), min(floor, maintenance))
        1 -> maintenance * 1.1
        else -> maintenance
    }
    val kcal = (kcalRaw / 10).roundToInt() * 10

    // Protein per kg, counted on the target weight when that is lower (heavier bodies
    // don't need protein for all of their weight).
    val proteinPerKg = when {
        direction == -1 -> 1.6
        profile.goal == FitnessGoal.Bulks -> 1.8
        profile.goal == FitnessGoal.Endurance -> 1.4
        else -> 1.2
    }
    val proteinWeight = min(w, targetWeightKg?.toDouble() ?: w)
    val proteinG = min(proteinPerKg * proteinWeight, kcal * 0.35 / 4)
    val fatShare = when (profile.diet) {
        DietPreference.Specialized -> 0.40 // paleo or keto: more fat, fewer carbs
        DietPreference.Carbo -> 0.25
        DietPreference.PlantBased, DietPreference.Traditional -> 0.30
    }
    val fatG = kcal * fatShare / 9
    val carbsG = max((kcal - proteinG * 4 - fatG * 9) / 4, 50.0)
    return NutritionTargets(
        kcal = kcal,
        proteinG = proteinG.roundToInt(),
        carbsG = carbsG.roundToInt(),
        fatG = fatG.roundToInt()
    )
}
