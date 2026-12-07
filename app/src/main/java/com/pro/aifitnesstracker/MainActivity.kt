package com.pro.aifitnesstracker

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.pro.aifitnesstracker.ui.screens.AssessmentFlow
import com.pro.aifitnesstracker.ui.screens.HomeScreen
import com.pro.aifitnesstracker.ui.screens.IntroScreen
import com.pro.aifitnesstracker.ui.screens.SplashScreen
import com.pro.aifitnesstracker.ui.screens.WorkoutPlanStore
import com.pro.aifitnesstracker.ui.theme.AIFitnessTrackerTheme

/** First launch: splash → intro → assessment → home. Afterwards the app opens on Home. */
private enum class StartStep { Splash, Intro, Assessment, Home }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        val savedProfile = WorkoutPlanStore.loadProfile(this)
        val assessmentDone = savedProfile != null
        setContent {
            AIFitnessTrackerTheme(darkTheme = true, dynamicColor = false) {
                var step by rememberSaveable {
                    mutableStateOf(if (assessmentDone) StartStep.Home else StartStep.Splash)
                }
                when (step) {
                    StartStep.Splash -> SplashScreen(onGetStarted = { step = StartStep.Intro })
                    StartStep.Intro -> {
                        BackHandler { step = StartStep.Splash }
                        IntroScreen(onFinished = { step = StartStep.Assessment })
                    }
                    StartStep.Assessment -> AssessmentFlow(
                        onFinish = { answers ->
                            WorkoutPlanStore.saveProfile(this, answers)
                            step = StartStep.Home
                        },
                        onExit = { step = StartStep.Intro }
                    )
                    StartStep.Home -> HomeScreen(initialProfile = savedProfile)
                }
            }
        }
    }
}
