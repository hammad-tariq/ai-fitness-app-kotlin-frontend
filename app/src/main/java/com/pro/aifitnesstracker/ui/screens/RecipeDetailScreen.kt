package com.pro.aifitnesstracker.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.ClientIdStore
import com.pro.aifitnesstracker.data.meal.MealPlanApi
import com.pro.aifitnesstracker.data.meal.RecipeDetail
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.util.rethrowIfCancellation

/** The bottom button of the recipe detail screen (Add / Remove / Change meal). */
internal data class RecipeDetailAction(
    val label: String,
    val destructive: Boolean = false,
    val busy: Boolean = false,
    val onClick: () -> Unit
)

/**
 * Full view of one recipe: photo, calories, prep time, servings, macros, ingredients and
 * steps. Opened by tapping a recipe card in the meal planner or in Choose a Recipe.
 */
@Composable
internal fun RecipeDetailScreen(
    recipeId: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    action: RecipeDetailAction? = null
) {
    val context = LocalContext.current
    val api = remember { MealPlanApi() }
    val clientId = remember { ClientIdStore.getOrCreate(context) }
    var recipe by remember(recipeId) { mutableStateOf<RecipeDetail?>(null) }
    var failed by remember(recipeId) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    BackHandler(onBack = onBack)
    LightStatusBarEffect()

    LaunchedEffect(recipeId, attempt) {
        failed = false
        try {
            recipe = api.getRecipe(clientId, recipeId)
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            failed = true
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MealScreenGradient)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Spacer(Modifier.height(8.dp))
        Box(Modifier.padding(horizontal = 20.dp)) {
            MealHeader(title = stringResource(R.string.recipe_details), onBack = onBack)
        }
        val current = recipe
        when {
            current != null -> RecipeBody(current, Modifier.weight(1f))
            failed -> Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.recipe_load_failed),
                    fontFamily = SourceSansPro,
                    fontSize = 15.sp,
                    color = MealMutedText,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.retry),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = MealPurple,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MealPurpleLight)
                        .clickable { attempt++ }
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                )
            }

            else -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MealPurple)
            }
        }
        if (action != null) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (action.destructive) MealRemoveBg else MealPurple)
                    .clickable(enabled = !action.busy, onClick = action.onClick),
                contentAlignment = Alignment.Center
            ) {
                val textColor = if (action.destructive) MealRemoveText else Color.White
                if (action.busy) {
                    CircularProgressIndicator(color = textColor, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Text(
                        text = action.label,
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = textColor
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipeBody(recipe: RecipeDetail, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        val shape = RoundedCornerShape(18.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(shape)
                .background(MealPurpleLight),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_diet_fork),
                contentDescription = null,
                tint = MealPurple,
                modifier = Modifier.size(56.dp)
            )
            if (!recipe.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = recipe.thumbnailUrl,
                    contentDescription = recipe.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = recipe.title,
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            color = AssessmentTitleColor
        )
        Spacer(Modifier.height(6.dp))
        val facts = buildList {
            recipe.mealType?.let { add(stringResource(it.labelRes())) }
            add(formatKcal(recipe.caloriesKcal))
            recipe.prepMinutes?.takeIf { it > 0 }?.let { add(stringResource(R.string.recipe_prep_minutes, it)) }
            add(stringResource(R.string.recipe_servings, formatServings(recipe.servings)))
        }
        Text(
            text = facts.joinToString("  •  "),
            fontFamily = SourceSansPro,
            fontSize = 14.sp,
            color = MealMutedText
        )
        recipe.description?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                text = it,
                fontFamily = SourceSansPro,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                color = AssessmentTitleColor
            )
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MacroTile(stringResource(R.string.protein), recipe.proteinG, Modifier.weight(1f))
            MacroTile(stringResource(R.string.carbs), recipe.carbsG, Modifier.weight(1f))
            MacroTile(stringResource(R.string.fat), recipe.fatG, Modifier.weight(1f))
            MacroTile(stringResource(R.string.fiber), recipe.fiberG, Modifier.weight(1f))
        }

        if (recipe.ingredients.isEmpty() && recipe.steps.isEmpty()) {
            Spacer(Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.recipe_no_details),
                fontFamily = SourceSansPro,
                fontSize = 14.sp,
                color = MealMutedText
            )
        }
        if (recipe.ingredients.isNotEmpty()) {
            SectionHeading(stringResource(R.string.recipe_ingredients))
            recipe.ingredients.forEach { ingredient ->
                Row(
                    modifier = Modifier.padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MealPurple)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = ingredient,
                        fontFamily = SourceSansPro,
                        fontSize = 15.sp,
                        color = AssessmentTitleColor
                    )
                }
            }
        }
        if (recipe.steps.isNotEmpty()) {
            SectionHeading(stringResource(R.string.recipe_steps))
            recipe.steps.forEachIndexed { index, step ->
                Row(modifier = Modifier.padding(vertical = 6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MealPurpleLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${index + 1}",
                            fontFamily = SourceSansPro,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MealPurple
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = step,
                        fontFamily = SourceSansPro,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        color = AssessmentTitleColor,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        fontFamily = SourceSansPro,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        color = AssessmentTitleColor,
        modifier = Modifier.padding(top = 22.dp, bottom = 6.dp)
    )
}

@Composable
private fun MacroTile(label: String, grams: Double?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = grams?.let { formatGrams(it) } ?: "–",
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = AssessmentTitleColor
        )
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontSize = 12.sp,
            color = MealMutedText
        )
    }
}

private fun formatServings(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
