package com.pro.aifitnesstracker.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.meal.MealType
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.BackButtonBg
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal val MealPurple = ActionBlue
internal val MealPurpleLight = Color(0xFFE3EFFE)
internal val MealChipBg = Color(0xFFEBEBEC)
internal val MealMutedText = Color(0xFF9E9EA3)
internal val MealRemoveBg = Color(0xFFFFD6D9)
internal val MealRemoveText = Color(0xFFF2545B)
internal val MealScreenGradient =
    Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3F1FE)))

private const val ApiDatePattern = "yyyy-MM-dd"

/** A day in the planner date strip. */
internal data class PlannerDay(val date: Date, val isToday: Boolean) {
    val apiDate: String get() = SimpleDateFormat(ApiDatePattern, Locale.US).format(date)
    val weekdayShort: String get() = SimpleDateFormat("EEE", Locale.getDefault()).format(date)
    val dayOfMonth: String get() = SimpleDateFormat("d", Locale.getDefault()).format(date)
    /** e.g. "Monday, October 26" */
    val longLabel: String get() = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(date)
    /** e.g. "Mon, Oct 26" */
    val shortLabel: String get() = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(date)
}

/** Today plus the following [count] - 1 days. */
internal fun upcomingPlannerDays(count: Int = 7): List<PlannerDay> {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return (0 until count).map { offset ->
        val day = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
        PlannerDay(day.time, isToday = offset == 0)
    }
}

internal fun MealType.labelRes(): Int = when (this) {
    MealType.Breakfast -> R.string.meal_breakfast
    MealType.Lunch -> R.string.meal_lunch
    MealType.Snack -> R.string.meal_snack
    MealType.Dinner -> R.string.meal_dinner
}

internal fun formatGrams(value: Double): String = "${value.toInt()}g"
internal fun formatKcal(value: Double): String = "${value.toInt()}kcal"

/** Forces dark status bar icons while the screen is shown. */
@Composable
internal fun LightStatusBarEffect() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        val previous = controller?.isAppearanceLightStatusBars ?: false
        controller?.isAppearanceLightStatusBars = true
        onDispose { controller?.isAppearanceLightStatusBars = previous }
    }
}

@Composable
internal fun MealHeader(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BackButtonBg)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_back_chevron),
                contentDescription = stringResource(R.string.back),
                tint = AssessmentTitleColor,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = AssessmentTitleColor,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

@Composable
internal fun MealDateStrip(
    days: List<PlannerDay>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp)
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(days) { index, day ->
            val selected = index == selectedIndex
            Column(
                modifier = Modifier
                    .width(64.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) MealPurpleLight else MealChipBg)
                    .clickable { onSelect(index) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (day.isToday) stringResource(R.string.today) else day.weekdayShort,
                    fontFamily = SourceSansPro,
                    fontSize = 13.sp,
                    color = AssessmentTitleColor
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = day.dayOfMonth,
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = AssessmentTitleColor
                )
            }
        }
    }
}

@Composable
internal fun RecipeThumbnail(url: String?, size: Dp = 76.dp) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(MealPurpleLight),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_diet_fork),
            contentDescription = null,
            tint = MealPurple,
            modifier = Modifier.size(size * 0.4f)
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(shape)
            )
        }
    }
}

/** White card with thumbnail, title, kcal and ingredient count; [trailing] is drawn on the right. */
@Composable
internal fun MealRecipeCard(
    title: String,
    caloriesKcal: Double,
    ingredientCount: Int,
    thumbnailUrl: String?,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x14000000))
            .clip(shape)
            .background(Color.White)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RecipeThumbnail(thumbnailUrl)
        Spacer(Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                color = AssessmentTitleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row {
                Text(
                    text = formatKcal(caloriesKcal),
                    fontFamily = SourceSansPro,
                    fontSize = 14.sp,
                    color = MealMutedText
                )
                Spacer(Modifier.width(28.dp))
                Text(
                    text = stringResource(R.string.ingredients_count, ingredientCount),
                    fontFamily = SourceSansPro,
                    fontSize = 14.sp,
                    color = MealMutedText
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

@Composable
internal fun ChevronRight(tint: Color = Color(0xFF8A8A8F)) {
    Icon(
        painter = painterResource(R.drawable.ic_back_chevron),
        contentDescription = null,
        tint = tint,
        modifier = Modifier
            .size(18.dp)
            .rotate(180f)
    )
}

@Composable
internal fun rememberPlannerDays(): List<PlannerDay> = remember { upcomingPlannerDays() }
