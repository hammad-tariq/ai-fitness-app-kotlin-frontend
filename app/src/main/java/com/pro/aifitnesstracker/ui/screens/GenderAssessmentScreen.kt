package com.pro.aifitnesstracker.ui.screens

import android.app.Activity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.ui.components.AssessmentHeader
import com.pro.aifitnesstracker.ui.components.CustomRadioIndicator
import com.pro.aifitnesstracker.ui.components.PrimaryButton
import com.pro.aifitnesstracker.ui.theme.AIFitnessTrackerTheme
import com.pro.aifitnesstracker.ui.theme.AssessmentBg
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.BrandPrimary
import com.pro.aifitnesstracker.ui.theme.CardUnselectedBg
import com.pro.aifitnesstracker.ui.theme.RadioBorderUnselected
import com.pro.aifitnesstracker.ui.theme.SourceSansPro

enum class Gender(
    @StringRes val titleRes: Int,
    @DrawableRes val iconRes: Int,
    @DrawableRes val imageRes: Int
) {
    Male(R.string.gender_male, R.drawable.ic_male, R.drawable.male),
    Female(R.string.gender_female, R.drawable.ic_female, R.drawable.female)
}

@Composable
fun GenderAssessmentScreen(
    onBack: () -> Unit,
    onContinue: (Gender) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedGender by remember { mutableStateOf(Gender.Female) }

    // Ensure dark status bar icons on light background
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        val previous = controller?.isAppearanceLightStatusBars ?: false
        controller?.isAppearanceLightStatusBars = true
        onDispose {
            controller?.isAppearanceLightStatusBars = previous
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFF3F0FF))))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            AssessmentHeader(
                stepText = stringResource(R.string.assessment_step_2),
                onBackClick = onBack,
                titleAtStart = true
            )

            Spacer(modifier = Modifier.height(36.dp))

            Text(
                text = stringResource(R.string.assessment_2_title),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                color = AssessmentTitleColor,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.weight(0.6f))

            Gender.entries.forEach { gender ->
                GenderCard(
                    gender = gender,
                    selected = selectedGender == gender,
                    onClick = { selectedGender = gender }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            Spacer(modifier = Modifier.weight(1f))

            PrimaryButton(
                text = stringResource(R.string.continue_cta),
                onClick = { onContinue(selectedGender) },
                hasTrailingArrow = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp)
            )
        }
    }
}

private val GenderCardHeight = 140.dp

@Composable
private fun GenderCard(gender: Gender, selected: Boolean, onClick: () -> Unit) {
    val cardShape = RoundedCornerShape(26.dp)
    val haloShape = RoundedCornerShape(30.dp)
    val halo by animateColorAsState(
        targetValue = if (selected) BrandPrimary.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "genderHalo"
    )
    // Soft outer glow + thin border on the chosen card, like the design.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(haloShape)
            .background(halo)
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(GenderCardHeight)
                .clip(cardShape)
                .background(CardUnselectedBg)
                .then(if (selected) Modifier.border(1.dp, BrandPrimary, cardShape) else Modifier)
                .clickable(onClick = onClick)
        ) {
            when (gender) {
                // Upper-body cut-out: full card height, a little in from the edge.
                Gender.Male -> Image(
                    painter = painterResource(gender.imageRes),
                    contentDescription = stringResource(gender.titleRes),
                    contentScale = ContentScale.FillHeight,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp)
                        .fillMaxHeight()
                )
                // Full-length photo: zoomed so only head to waist shows, like the design.
                Gender.Female -> Image(
                    painter = painterResource(gender.imageRes),
                    contentDescription = stringResource(gender.titleRes),
                    contentScale = ContentScale.FillHeight,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-16).dp, y = (-26).dp)
                        .wrapContentHeight(align = Alignment.Top, unbounded = true)
                        .height(GenderCardHeight * 2.15f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = 18.dp, top = 18.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(gender.iconRes),
                        contentDescription = null,
                        tint = AssessmentTitleColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(gender.titleRes),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = AssessmentTitleColor
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                CustomRadioIndicator(
                    isSelected = selected,
                    selectedColor = AssessmentTitleColor,
                    unselectedBorderColor = AssessmentTitleColor
                )
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun GenderAssessmentScreenPreview() {
    AIFitnessTrackerTheme {
        GenderAssessmentScreen(
            onBack = {},
            onContinue = {}
        )
    }
}

