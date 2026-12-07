package com.pro.aifitnesstracker.data.meal

enum class MealType(val apiValue: String) {
    Breakfast("breakfast"),
    Lunch("lunch"),
    Snack("snack"),
    Dinner("dinner");

    companion object {
        fun fromApi(value: String?): MealType? = entries.firstOrNull { it.apiValue == value }
    }
}

data class DayNutrition(
    val caloriesKcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val mealsWithData: Int,
    val mealsTotal: Int,
    val statusText: String
)

data class MealPlanSlot(
    val entryId: Int,
    val recipeId: Int?,
    val title: String,
    val caloriesKcal: Double,
    val ingredientCount: Int,
    val thumbnailUrl: String?,
    val mealType: MealType
)

data class MealPlanDay(
    val planDate: String,
    val nutrition: DayNutrition,
    val slots: Map<MealType, MealPlanSlot?>
)

data class RecipeSummary(
    val id: Int,
    val title: String,
    val mealType: MealType,
    val caloriesKcal: Double,
    val ingredientCount: Int,
    val thumbnailUrl: String?,
    val isBuiltin: Boolean,
    val alreadyAdded: Boolean
)

data class NewRecipe(
    val title: String,
    val description: String?,
    val mealType: MealType,
    val prepMinutes: Int?,
    val servings: Double,
    val caloriesKcal: Double,
    val proteinG: Double?,
    val carbsG: Double?,
    val fatG: Double?,
    val fiberG: Double?,
    val ingredients: List<String>
)

data class RecipeList(
    val total: Int,
    val items: List<RecipeSummary>,
    val emptyHint: String?
)

/** Full recipe from `GET /api/recipes/{id}`, shown when a recipe card is tapped. */
data class RecipeDetail(
    val id: Int,
    val title: String,
    val mealType: MealType?,
    val description: String?,
    val thumbnailUrl: String?,
    val prepMinutes: Int?,
    val servings: Double,
    val caloriesKcal: Double,
    val proteinG: Double?,
    val carbsG: Double?,
    val fatG: Double?,
    val fiberG: Double?,
    val ingredients: List<String>,
    val steps: List<String>
)
