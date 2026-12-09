package com.pro.aifitnesstracker.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.ClientIdStore
import com.pro.aifitnesstracker.data.meal.MealPlanApi
import com.pro.aifitnesstracker.data.meal.MealPlanSlot
import com.pro.aifitnesstracker.data.meal.MealType
import com.pro.aifitnesstracker.data.meal.RecipeSummary
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.util.rethrowIfCancellation
import com.pro.aifitnesstracker.util.runCatchingCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val DeleteRed = Color(0xFFEB5757)
private val DeleteRedLight = Color(0xFFFFD6D6)
private val CancelGrey = Color(0xFFBDBDBD)

/** The user's own recipes, with delete. */
@Composable
fun YourMealsScreen(
    onBack: () -> Unit,
    onCreateOwnMeal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = remember { MealPlanApi() }
    val clientId = remember { ClientIdStore.getOrCreate(context) }

    val days = rememberPlannerDays()
    var recipes by remember { mutableStateOf<List<RecipeSummary>>(emptyList()) }
    var planned by remember { mutableStateOf<List<PlannedMeal>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<RecipeSummary?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var removingEntryId by remember { mutableStateOf<Int?>(null) }

    BackHandler(onBack = onBack)
    LightStatusBarEffect()

    LaunchedEffect(refreshKey) {
        loading = true
        try {
            coroutineScope {
                val mineJob = async { api.listMyRecipes(clientId).items }
                // Recipes the user picked for the days in the planner strip.
                val dayJobs = days.map { day ->
                    async { day to runCatchingCancellable { api.getDay(clientId, day.apiDate) }.getOrNull() }
                }
                recipes = mineJob.await()
                planned = dayJobs.awaitAll().flatMap { (day, plan) ->
                    MealType.entries.mapNotNull { type ->
                        plan?.slots?.get(type)
                            ?.takeIf { it.recipeId != null }
                            ?.let { PlannedMeal(day, type, it) }
                    }
                }
            }
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            Toast.makeText(
                context,
                e.message ?: context.getString(R.string.meal_load_failed),
                Toast.LENGTH_LONG
            ).show()
        } finally {
            loading = false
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
            MealHeader(title = stringResource(R.string.your_meals), onBack = onBack)
        }

        fun removeFromPlan(meal: PlannedMeal) {
            if (removingEntryId != null) return
            removingEntryId = meal.slot.entryId
            scope.launch {
                try {
                    api.deleteEntry(clientId, meal.slot.entryId)
                    planned = planned.filterNot { it.slot.entryId == meal.slot.entryId }
                } catch (e: Exception) {
                    e.rethrowIfCancellation()
                    Toast.makeText(
                        context,
                        e.message ?: context.getString(R.string.meal_update_failed),
                        Toast.LENGTH_LONG
                    ).show()
                } finally {
                    removingEntryId = null
                }
            }
        }

        if (loading && recipes.isEmpty() && planned.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MealPurple)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (planned.isNotEmpty()) {
                    item(key = "planned-header") { SectionTitle(stringResource(R.string.added_to_your_plan)) }
                    items(planned, key = { "entry-${it.slot.entryId}" }) { meal ->
                        Column {
                            Text(
                                text = stringResource(
                                    R.string.planned_meal_label,
                                    meal.day.shortLabel,
                                    stringResource(meal.type.labelRes())
                                ),
                                fontFamily = SourceSansPro,
                                fontSize = 14.sp,
                                color = MealMutedText
                            )
                            Spacer(Modifier.height(6.dp))
                            MealRecipeCard(
                                title = meal.slot.title,
                                caloriesKcal = meal.slot.caloriesKcal,
                                ingredientCount = meal.slot.ingredientCount,
                                thumbnailUrl = meal.slot.thumbnailUrl,
                                trailing = {
                                    RemoveFromPlanPill(
                                        busy = removingEntryId == meal.slot.entryId,
                                        onClick = { removeFromPlan(meal) }
                                    )
                                }
                            )
                        }
                    }
                    item(key = "mine-header") {
                        Spacer(Modifier.height(4.dp))
                        SectionTitle(stringResource(R.string.your_saved_meals))
                    }
                }
                if (recipes.isEmpty()) {
                    item(key = "create-own") { CreateOwnMealCard(onClick = onCreateOwnMeal) }
                }
                items(recipes, key = { it.id }) { recipe ->
                    MealRecipeCard(
                        title = recipe.title,
                        caloriesKcal = recipe.caloriesKcal,
                        ingredientCount = recipe.ingredientCount,
                        thumbnailUrl = recipe.thumbnailUrl,
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { pendingDelete = recipe },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_trash),
                                    contentDescription = stringResource(R.string.delete),
                                    tint = DeleteRed,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    pendingDelete?.let { recipe ->
        DeleteMealDialog(
            deleting = deleting,
            onCancel = { if (!deleting) pendingDelete = null },
            onConfirm = {
                if (deleting) return@DeleteMealDialog
                deleting = true
                scope.launch {
                    try {
                        api.deleteRecipe(clientId, recipe.id)
                        recipes = recipes.filterNot { it.id == recipe.id }
                        pendingDelete = null
                    } catch (e: Exception) {
                        e.rethrowIfCancellation()
                        Toast.makeText(
                            context,
                            e.message ?: context.getString(R.string.meal_update_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    } finally {
                        deleting = false
                    }
                }
            }
        )
    }
}

/** A recipe the user put in their plan for [day] / [type]. */
private data class PlannedMeal(val day: PlannerDay, val type: MealType, val slot: MealPlanSlot)

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontFamily = SourceSansPro,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        color = AssessmentTitleColor
    )
}

@Composable
private fun RemoveFromPlanPill(busy: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(80.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MealRemoveBg)
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (busy) {
            CircularProgressIndicator(
                color = MealRemoveText,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
        } else {
            Text(
                text = stringResource(R.string.remove),
                fontFamily = SourceSansPro,
                fontSize = 16.sp,
                color = MealRemoveText
            )
        }
    }
}

@Composable
private fun DeleteMealDialog(
    deleting: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .padding(horizontal = 36.dp, vertical = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(DeleteRedLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_trash),
                    contentDescription = null,
                    tint = DeleteRed,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.delete_meals),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AssessmentTitleColor
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.delete_meal_confirm),
                fontFamily = SourceSansPro,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = Color(0xFF8A8A8F),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                DialogButton(
                    text = stringResource(R.string.cancel),
                    color = CancelGrey,
                    onClick = onCancel,
                    modifier = Modifier.weight(1f)
                )
                DialogButton(
                    text = stringResource(R.string.delete),
                    color = DeleteRed,
                    loading = deleting,
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DialogButton(
    text: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(color)
            .clickable(enabled = !loading, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Text(
                text = text,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = Color.White
            )
        }
    }
}
