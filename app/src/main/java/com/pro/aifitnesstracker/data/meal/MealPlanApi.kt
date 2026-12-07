package com.pro.aifitnesstracker.data.meal

import com.pro.aifitnesstracker.data.ApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class MealPlanApi(
    private val client: OkHttpClient = defaultClient()
) {
    /** [date] is formatted as yyyy-MM-dd. */
    suspend fun getDay(clientId: String, date: String): MealPlanDay = withContext(Dispatchers.IO) {
        val url = "${ApiConfig.BASE_URL}/api/meal-plans/day" +
            "?client_id=${encode(clientId)}&date=${encode(date)}"
        execute(baseRequest(url, clientId).get().build()) { parseDay(JSONObject(it)) }
    }

    suspend fun listRecipes(
        clientId: String,
        mealType: MealType,
        planDate: String
    ): RecipeList = withContext(Dispatchers.IO) {
        val url = "${ApiConfig.BASE_URL}/api/recipes" +
            "?client_id=${encode(clientId)}" +
            "&meal_type=${encode(mealType.apiValue)}" +
            "&plan_date=${encode(planDate)}" +
            "&limit=100"
        execute(baseRequest(url, clientId).get().build()) { parseRecipeList(JSONObject(it)) }
    }

    suspend fun addEntry(
        clientId: String,
        planDate: String,
        mealType: MealType,
        recipeId: Int
    ): Unit = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("plan_date", planDate)
            put("meal_type", mealType.apiValue)
            put("recipe_id", recipeId)
        }
        val request = baseRequest("${ApiConfig.BASE_URL}/api/meal-plans/entries", clientId)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JsonMediaType))
            .build()
        execute(request) { }
    }

    /** Recipes the user created themselves ("Your Meals"). */
    suspend fun listMyRecipes(clientId: String): RecipeList = withContext(Dispatchers.IO) {
        val url = "${ApiConfig.BASE_URL}/api/recipes/mine?client_id=${encode(clientId)}&limit=100"
        execute(baseRequest(url, clientId).get().build()) { parseRecipeList(JSONObject(it)) }
    }

    /** Creates a user recipe and returns its id. */
    suspend fun createRecipe(clientId: String, draft: NewRecipe): Int = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("title", draft.title)
            draft.description?.takeIf { it.isNotBlank() }?.let { put("description", it) }
            put("meal_type", draft.mealType.apiValue)
            draft.prepMinutes?.let { put("prep_minutes", it) }
            put("servings", draft.servings)
            put("calories_kcal", draft.caloriesKcal)
            draft.proteinG?.let { put("protein_g", it) }
            draft.carbsG?.let { put("carbs_g", it) }
            draft.fatG?.let { put("fat_g", it) }
            draft.fiberG?.let { put("fiber_g", it) }
            put("ingredients", JSONArray().apply { draft.ingredients.forEach { put(it) } })
        }
        val request = baseRequest("${ApiConfig.BASE_URL}/api/recipes", clientId)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JsonMediaType))
            .build()
        execute(request) { JSONObject(it).getInt("id") }
    }

    suspend fun deleteRecipe(clientId: String, recipeId: Int): Unit = withContext(Dispatchers.IO) {
        val url = "${ApiConfig.BASE_URL}/api/recipes/$recipeId?client_id=${encode(clientId)}"
        execute(baseRequest(url, clientId).delete().build()) { }
    }

    /** "Add to meal" from a food-scan result. */
    suspend fun addEntryFromScan(
        clientId: String,
        planDate: String,
        mealType: MealType,
        title: String,
        caloriesKcal: Double,
        proteinG: Double?,
        carbsG: Double?,
        fatG: Double?,
        fiberG: Double?,
        ingredientCount: Int
    ): Unit = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("plan_date", planDate)
            put("meal_type", mealType.apiValue)
            put("title", title.take(200).ifBlank { "Scanned meal" })
            put("calories_kcal", caloriesKcal.coerceIn(0.0, 20000.0))
            proteinG?.let { put("protein_g", it) }
            carbsG?.let { put("carbs_g", it) }
            fatG?.let { put("fat_g", it) }
            fiberG?.let { put("fiber_g", it) }
            put("ingredient_count", ingredientCount.coerceIn(0, 100))
        }
        val request = baseRequest("${ApiConfig.BASE_URL}/api/meal-plans/entries/from-scan", clientId)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JsonMediaType))
            .build()
        execute(request) { }
    }

    suspend fun getRecipe(clientId: String, recipeId: Int): RecipeDetail = withContext(Dispatchers.IO) {
        val url = "${ApiConfig.BASE_URL}/api/recipes/$recipeId?client_id=${encode(clientId)}"
        execute(baseRequest(url, clientId).get().build()) { parseRecipeDetail(JSONObject(it)) }
    }

    suspend fun deleteEntry(clientId: String, entryId: Int): Unit = withContext(Dispatchers.IO) {
        val url = "${ApiConfig.BASE_URL}/api/meal-plans/entries/$entryId" +
            "?client_id=${encode(clientId)}"
        execute(baseRequest(url, clientId).delete().build()) { }
    }

    private fun baseRequest(url: String, clientId: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("X-API-Key", ApiConfig.API_KEY)
            .header("X-Client-Id", clientId)

    private inline fun <T> execute(request: Request, parse: (String) -> T): T =
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(parseErrorMessage(raw, response.code))
            }
            parse(raw)
        }

    private fun parseDay(json: JSONObject): MealPlanDay {
        val n = json.optJSONObject("nutrition") ?: JSONObject()
        val nutrition = DayNutrition(
            caloriesKcal = n.optDouble("calories_kcal", 0.0),
            proteinG = n.optDouble("protein_g", 0.0),
            carbsG = n.optDouble("carbs_g", 0.0),
            fatG = n.optDouble("fat_g", 0.0),
            mealsWithData = n.optInt("meals_with_data", 0),
            mealsTotal = n.optInt("meals_total", 4),
            statusText = n.optString("status_text", "")
        )
        val slotsJson = json.optJSONObject("slots") ?: JSONObject()
        val slots = MealType.entries.associateWith { type ->
            val slot = slotsJson.optJSONObject(type.apiValue)
            slot?.let { parseSlot(it, type) }
        }
        return MealPlanDay(
            planDate = json.optString("plan_date", ""),
            nutrition = nutrition,
            slots = slots
        )
    }

    private fun parseSlot(json: JSONObject, fallbackType: MealType): MealPlanSlot =
        MealPlanSlot(
            entryId = json.getInt("entry_id"),
            recipeId = if (json.isNull("recipe_id")) null else json.optInt("recipe_id"),
            title = json.optString("title", ""),
            caloriesKcal = json.optDouble("calories_kcal", 0.0),
            ingredientCount = json.optInt("ingredient_count", 0),
            thumbnailUrl = json.optStringOrNull("thumbnail_url"),
            mealType = MealType.fromApi(json.optString("meal_type")) ?: fallbackType
        )

    private fun parseRecipeDetail(json: JSONObject): RecipeDetail {
        fun strings(key: String): List<String> {
            val array = json.optJSONArray(key) ?: return emptyList()
            return (0 until array.length()).mapNotNull { array.optString(it).trim().ifBlank { null } }
        }
        fun optNumber(key: String): Double? = if (!json.has(key) || json.isNull(key)) null else json.optDouble(key)
        return RecipeDetail(
            id = json.getInt("id"),
            title = json.optString("title", ""),
            mealType = MealType.fromApi(json.optString("meal_type")),
            description = json.optStringOrNull("description"),
            thumbnailUrl = json.optStringOrNull("thumbnail_url"),
            prepMinutes = if (json.isNull("prep_minutes")) null else json.optInt("prep_minutes"),
            servings = json.optDouble("servings", 1.0),
            caloriesKcal = json.optDouble("calories_kcal", 0.0),
            proteinG = optNumber("protein_g"),
            carbsG = optNumber("carbs_g"),
            fatG = optNumber("fat_g"),
            fiberG = optNumber("fiber_g"),
            ingredients = strings("ingredients"),
            steps = strings("steps")
        )
    }

    private fun parseRecipeList(json: JSONObject): RecipeList {
        val itemsJson = json.optJSONArray("items") ?: JSONArray()
        val items = (0 until itemsJson.length()).mapNotNull { i ->
            val item = itemsJson.optJSONObject(i) ?: return@mapNotNull null
            val type = MealType.fromApi(item.optString("meal_type")) ?: return@mapNotNull null
            RecipeSummary(
                id = item.getInt("id"),
                title = item.optString("title", ""),
                mealType = type,
                caloriesKcal = item.optDouble("calories_kcal", 0.0),
                ingredientCount = item.optInt("ingredient_count", 0),
                thumbnailUrl = item.optStringOrNull("thumbnail_url"),
                isBuiltin = item.optBoolean("is_builtin", false),
                alreadyAdded = item.optBoolean("already_added", false)
            )
        }
        return RecipeList(
            total = json.optInt("total", items.size),
            items = items,
            emptyHint = json.optStringOrNull("empty_hint")
        )
    }

    private fun parseErrorMessage(raw: String, code: Int): String {
        if (raw.isBlank()) return "Request failed ($code)"
        return try {
            val json = JSONObject(raw)
            when {
                json.has("detail") -> when (val detail = json.get("detail")) {
                    is JSONArray -> detail.optJSONObject(0)?.optString("msg") ?: detail.toString()
                    else -> detail.toString()
                }
                json.has("message") -> json.getString("message")
                else -> raw
            }
        } catch (_: Exception) {
            raw
        }
    }

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, "").trim().ifBlank { null }
    }

    companion object {
        private val JsonMediaType = "application/json; charset=utf-8".toMediaType()

        private fun defaultClient(): OkHttpClient {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
            return OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()
        }
    }
}
