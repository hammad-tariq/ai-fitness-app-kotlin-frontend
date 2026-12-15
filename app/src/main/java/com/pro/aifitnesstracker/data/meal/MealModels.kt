package com.pro.aifitnesstracker.data.meal

enum class MealType(val apiValue: String) {
    Breakfast("breakfast"),
    Lunch("lunch"),
    Snack("snack"),
    Dinner("dinner");

    companion object {
        fun fromApi(value: String?): MealType? = entries.firstOrNull { it.apiValue == value }

        /**
         * The meal for a time on the phone's clock: breakfast 5-11, lunch 11-16, dinner
         * 17-22, a snack otherwise. The server can't do this: it doesn't know the time zone.
         */
        fun at(millis: Long): MealType {
            val hour = java.util.Calendar.getInstance()
                .apply { timeInMillis = millis }
                .get(java.util.Calendar.HOUR_OF_DAY)
            return when (hour) {
                in 5..10 -> Breakfast
                in 11..15 -> Lunch
                in 17..21 -> Dinner
                else -> Snack
            }
        }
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
