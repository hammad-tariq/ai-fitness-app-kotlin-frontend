package com.pro.aifitnesstracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.ui.theme.AIFitnessTrackerTheme
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.BackButtonBg
import com.pro.aifitnesstracker.ui.theme.SourceSansPro

/**
 * Shown when the user presses back on the Home dashboard: nudges them to keep going
 * before actually leaving the app.
 */
@Composable
fun ExitScreen(
    weightState: WeightTrackerState,
    planCard: PlanCardState,
    onBackToHome: () -> Unit,
    onTakeAssessment: () -> Unit,
    onOpenSession: (Int) -> Unit,
    onOpenWeightProgress: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenSleepTracker: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val layout = HomeLayout(
        gap = 6.dp,
        clusterWidth = 0.dp,
        ringSize = 0.dp,
        miniTitle = 10.sp,
        miniValue = 13.sp,
        miniCaption = 10.sp,
        sectionTitle = 14.sp
    )
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFF4F2FE))))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onBackToHome)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(BackButtonBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back_chevron),
                        contentDescription = null,
                        tint = AssessmentTitleColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.back_to_home),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = AssessmentTitleColor
                )
            }

            Spacer(modifier = Modifier.height(48.dp))
            Text(
                text = stringResource(R.string.exit_title),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                color = ActionBlue,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.exit_subtitle),
                fontFamily = SourceSansPro,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                color = AssessmentTitleColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(36.dp))
            HeroWorkoutCard(
                card = planCard,
                onTakeAssessment = onTakeAssessment,
                onOpenSession = onOpenSession,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(165.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WeightProgressMiniCard(
                    layout = layout,
                    weightState = weightState,
                    onClick = onOpenWeightProgress,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                ActivityMiniCard(
                    layout = layout,
                    onClick = onOpenActivity,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                SleepMiniCard(
                    layout = layout,
                    onClick = onOpenSleepTracker,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Color(0xFFDADADA))
                .clickable(onClick = onLeave),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.tap_to_leave),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                color = AssessmentTitleColor
            )
        }
        Spacer(modifier = Modifier.height(40.dp))
    }
}

@Preview(showBackground = true, widthDp = 392, heightDp = 860)
@Composable
private fun ExitScreenPreview() {
    AIFitnessTrackerTheme(darkTheme = false, dynamicColor = false) {
        ExitScreen(
            weightState = WeightTrackerState(),
            planCard = PlanCardState(plan = null),
            onBackToHome = {},
            onTakeAssessment = {},
            onOpenSession = {},
            onOpenWeightProgress = {},
            onOpenActivity = {},
            onOpenSleepTracker = {},
            onLeave = {}
        )
    }
}
