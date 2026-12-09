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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Lists recipes for a meal type and day. "Add" puts a recipe in that day's slot
 * (replacing whatever was there); "Remove" clears it.
 *
 * [onBack] receives the day index the user ended on so the planner can follow it.
 */
@Composable
fun ChooseRecipeScreen(
    initialMealType: MealType,
    initialDayIndex: Int,
    onBack: (dayIndex: Int) -> Unit,
    onCreateOwnMeal: (MealType, dayIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
    /** When set, called right after a recipe is added instead of staying on this screen. */
    onAdded: ((dayIndex: Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = remember { MealPlanApi() }
    val clientId = remember { ClientIdStore.getOrCreate(context) }
    val days = rememberPlannerDays()

    var mealType by remember { mutableStateOf(initialMealType) }
    var dayIndex by remember { mutableIntStateOf(initialDayIndex.coerceIn(days.indices)) }
    var recipes by remember { mutableStateOf<List<RecipeSummary>>(emptyList()) }
    var currentSlot by remember { mutableStateOf<MealPlanSlot?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busyRecipeId by remember { mutableStateOf<Int?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var detailRecipe by remember { mutableStateOf<RecipeSummary?>(null) }

    BackHandler { onBack(dayIndex) }
    LightStatusBarEffect()

    LaunchedEffect(mealType, dayIndex, refreshKey) {
        loading = true
        val date = days[dayIndex].apiDate
        try {
            coroutineScope {
                val recipesJob = async { api.listRecipes(clientId, mealType, date) }
                // The user's own saved meals of this type, in case the list leaves them out.
                val mineJob = async {
                    runCatchingCancellable { api.listMyRecipes(clientId).items }.getOrDefault(emptyList())
                }
                val dayJob = async { api.getDay(clientId, date) }
                val listed = recipesJob.await().items
                val mine = mineJob.await().filter { it.mealType == mealType }
                // Saved meals first (newest is what the user just built), then built-in ones.
                recipes = (mine + listed).distinctBy { it.id }
                    .sortedBy { if (it.isBuiltin) 1 else 0 }
                currentSlot = dayJob.await().slots[mealType]
            }
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            recipes = emptyList()
            currentSlot = null
            Toast.makeText(
                context,
                e.message ?: context.getString(R.string.meal_load_failed),
                Toast.LENGTH_LONG
            ).show()
        } finally {
            loading = false
        }
    }

    fun isAdded(recipe: RecipeSummary): Boolean =
        currentSlot?.recipeId?.let { it == recipe.id } ?: recipe.alreadyAdded

    fun toggle(recipe: RecipeSummary, onDone: () -> Unit = {}) {
        if (busyRecipeId != null) return
        val date = days[dayIndex].apiDate
        val type = mealType
        val slot = currentSlot
        busyRecipeId = recipe.id
        scope.launch {
            try {
                if (isAdded(recipe)) {
                    slot?.let { api.deleteEntry(clientId, it.entryId) }
                } else {
                    slot?.let { api.deleteEntry(clientId, it.entryId) }
                    api.addEntry(clientId, date, type, recipe.id)
                    if (onAdded != null) {
                        onAdded(days.indexOfFirst { it.apiDate == date }.coerceAtLeast(0))
                        return@launch
                    }
                }
                refreshKey++
                onDone()
            } catch (e: Exception) {
                e.rethrowIfCancellation()
                Toast.makeText(
                    context,
                    e.message ?: context.getString(R.string.meal_update_failed),
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                busyRecipeId = null
            }
        }
    }

    detailRecipe?.let { recipe ->
        val added = isAdded(recipe)
        RecipeDetailScreen(
            recipeId = recipe.id,
            onBack = { detailRecipe = null },
            modifier = modifier,
            action = RecipeDetailAction(
                label = stringResource(if (added) R.string.remove_from_plan else R.string.add_to_plan),
                destructive = added,
                busy = busyRecipeId == recipe.id,
                onClick = { toggle(recipe) { detailRecipe = null } }
            )
        )
        return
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
            MealHeader(
                title = stringResource(R.string.choose_a_recipe),
                onBack = { onBack(dayIndex) }
            )
        }
        Spacer(Modifier.height(24.dp))
        MealTypeTabs(selected = mealType, onSelect = { mealType = it })
        Spacer(Modifier.height(20.dp))
        MealDateStrip(
            days = days,
            selectedIndex = dayIndex,
            onSelect = { dayIndex = it }
        )

        when {
            loading && recipes.isEmpty() -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MealPurple)
            }

            recipes.isEmpty() -> Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 20.dp)
            ) {
                Spacer(Modifier.height(36.dp))
                CreateOwnMealCard(onClick = { onCreateOwnMeal(mealType, dayIndex) })
            }

            else -> LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                items(recipes, key = { it.id }) { recipe ->
                    MealRecipeCard(
                        title = recipe.title,
                        caloriesKcal = recipe.caloriesKcal,
                        ingredientCount = recipe.ingredientCount,
                        thumbnailUrl = recipe.thumbnailUrl,
                        onClick = { detailRecipe = recipe },
                        trailing = {
                            AddRemovePill(
                                added = isAdded(recipe),
                                busy = busyRecipeId == recipe.id,
                                onClick = { toggle(recipe) }
                            )
                        }
                    )
                }
                item(key = "create-own") {
                    CreateOwnMealCard(onClick = { onCreateOwnMeal(mealType, dayIndex) })
                }
            }
        }
    }
}

@Composable
private fun MealTypeTabs(selected: MealType, onSelect: (MealType) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MealType.entries.forEach { type ->
            val isSelected = type == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) MealPurple else MealChipBg)
                    .clickable { onSelect(type) }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                // "Breakfast" is the longest label: size it to fit a quarter-width tab, centred.
                Text(
                    text = stringResource(type.labelRes()),
                    fontFamily = SourceSansPro,
                    fontSize = 15.sp,
                    color = if (isSelected) Color.White else AssessmentTitleColor,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun AddRemovePill(added: Boolean, busy: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(if (added) 80.dp else 70.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (added) MealRemoveBg else MealPurpleLight)
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (busy) {
            CircularProgressIndicator(
                color = if (added) MealRemoveText else MealPurple,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
        } else {
            Text(
                text = stringResource(if (added) R.string.remove else R.string.add),
                fontFamily = SourceSansPro,
                fontSize = 16.sp,
                color = if (added) MealRemoveText else MealPurple
            )
        }
    }
}

@Composable
internal fun CreateOwnMealCard(onClick: () -> Unit) {
    val radius = 12.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius))
            .background(Color.White)
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    color = MealPurple,
                    topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(radius.toPx()),
                    style = Stroke(
                        width = stroke,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                    )
                )
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 36.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MealPurpleLight),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_chef_hat),
                contentDescription = null,
                tint = MealPurple,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.cant_find_it),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = AssessmentTitleColor
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.create_your_own_meal_short),
                fontFamily = SourceSansPro,
                fontSize = 15.sp,
                color = MealMutedText
            )
        }
        ChevronRight(tint = Color(0xFFC4DCFD))
    }
}
