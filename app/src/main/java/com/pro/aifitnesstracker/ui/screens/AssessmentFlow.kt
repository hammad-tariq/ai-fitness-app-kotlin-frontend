package com.pro.aifitnesstracker.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * Runs the 10 assessment screens in order (goal → gender → weight → age → experience →
 * limitations → diet → days → sleep → "we create your plan") and returns the answers.
 */
@Composable
fun AssessmentFlow(
    onFinish: (AssessmentProfile) -> Unit,
    onExit: () -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    var goal by rememberSaveable { mutableStateOf(FitnessGoal.AiCoach) }
    var gender by rememberSaveable { mutableStateOf(Gender.Female) }
    var weightKg by rememberSaveable { mutableIntStateOf(70) }
    var age by rememberSaveable { mutableIntStateOf(30) }
    var experienced by rememberSaveable { mutableStateOf(false) }
    var limitations by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var diet by rememberSaveable { mutableStateOf(DietPreference.Traditional) }
    var days by rememberSaveable { mutableIntStateOf(3) }
    var sleep by rememberSaveable { mutableStateOf(SleepQuality.Normal) }

    fun back() {
        if (step == 1) onExit() else step--
    }
    BackHandler { back() }

    when (step) {
        1 -> GoalAssessmentScreen(onBack = ::back, onContinue = { goal = it; step++ })
        2 -> GenderAssessmentScreen(onBack = ::back, onContinue = { gender = it; step++ })
        3 -> WeightAssessmentScreen(
            onBack = ::back,
            onContinue = { weightKg = it; step++ },
            initialKg = if (gender == Gender.Male) 75 else 62
        )
        4 -> AgeAssessmentScreen(onBack = ::back, onContinue = { age = it; step++ })
        5 -> FitnessExperienceScreen(onBack = ::back, onContinue = { experienced = it; step++ })
        6 -> PhysicalLimitationsScreen(onBack = ::back, onContinue = { limitations = it; step++ })
        7 -> DietPreferenceScreen(onBack = ::back, onContinue = { diet = it; step++ })
        8 -> DaysCommitmentScreen(onBack = ::back, onContinue = { days = it; step++ })
        9 -> SleepQualityScreen(onBack = ::back, onContinue = { sleep = it; step++ })
        else -> TrainingPlanScreen(
            onBack = ::back,
            onStartTraining = {
                onFinish(
                    AssessmentProfile(
                        goal = goal,
                        gender = gender,
                        age = age,
                        weightKg = weightKg,
                        experienced = experienced,
                        limitations = limitations,
                        diet = diet,
                        daysPerWeek = days,
                        sleep = sleep
                    )
                )
            }
        )
    }
}
