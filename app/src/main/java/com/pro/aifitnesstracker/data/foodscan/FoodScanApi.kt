package com.pro.aifitnesstracker.data.foodscan

import com.pro.aifitnesstracker.data.NutritionCache
import com.pro.aifitnesstracker.data.meal.MealType
import com.pro.aifitnesstracker.data.network.Http
import com.pro.aifitnesstracker.data.network.apiRequest
import com.pro.aifitnesstracker.data.network.encode
import com.pro.aifitnesstracker.data.network.optDoubleOrNull
import com.pro.aifitnesstracker.data.network.optIntOrNull
import com.pro.aifitnesstracker.data.network.optStringOrNull
import com.pro.aifitnesstracker.data.network.send
import com.pro.aifitnesstracker.data.network.sendForBody
import com.pro.aifitnesstracker.util.ServerTime
import com.pro.aifitnesstracker.util.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class FoodScanApi(
    private val client: OkHttpClient = Http.client
) {
    suspend fun analyze(imageFile: File, clientId: String): FoodScanAnalyzeResult =
        withContext(Dispatchers.IO) {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    imageFile.name,
                    imageFile.asRequestBody(guessImageMediaType(imageFile.name))
                )
                .build()
            val request = apiRequest("/api/food-scans/analyze", clientId).post(body).build()
            val draft = parseAnalyzeResponse(JSONObject(client.sendForBody(request)))
            completeNutrition(draft)
        }

    /**
     * Looks up calories and macros when the server's analysis came back without them. Best
     * effort: after [EnrichTimeoutMs] the result is returned as it is, and the screen offers
     * to try again (check [FoodScanAnalyzeResult.hasNutrition]).
     */
    suspend fun completeNutrition(result: FoodScanAnalyzeResult): FoodScanAnalyzeResult =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(EnrichTimeoutMs) { enrichNutritionIfMissing(result) } ?: result
        }

    suspend fun listLogs(
        clientId: String,
        limit: Int? = null,
        offset: Int = 0
    ): FoodScanLogList = withContext(Dispatchers.IO) {
        val query = buildString {
            append("client_id=").append(encode(clientId))
            append("&offset=").append(offset)
            if (limit != null) append("&limit=").append(limit)
        }
        val request = apiRequest("/api/food-scans/logs?$query", clientId).get().build()
        parseLogList(JSONObject(client.sendForBody(request)))
    }

    /**
     * Calories and macros of the scans logged on [localDate] (yyyy-MM-dd on the phone's
     * calendar). The list only has calories, so that day's scans are fetched for their macros.
     */
    suspend fun dayTotals(clientId: String, localDate: String): ScanDayTotals =
        withContext(Dispatchers.IO) {
            val logs = listLogs(clientId, limit = DayTotalsPageSize).items.filter { log ->
                ServerTime.parse(log.loggedAt)?.let(ServerTime::localDate) == localDate
            }
            val macros = coroutineScope {
                logs.map { log -> async { logMacros(clientId, log.id) } }.awaitAll()
            }
            ScanDayTotals(
                count = logs.size,
                kcal = logs.sumOf { it.totalKcal },
                proteinG = macros.sumOf { it?.proteinG ?: 0.0 },
                carbsG = macros.sumOf { it?.carbsG ?: 0.0 },
                fatG = macros.sumOf { it?.fatG ?: 0.0 }
            ).also { NutritionCache.putScans(clientId, localDate, it) }
        }

    /** One logged scan with its macros and foods. */
    suspend fun getLog(clientId: String, logId: Int): FoodScanLogDetail = withContext(Dispatchers.IO) {
        val request = apiRequest(
            "/api/food-scans/logs/$logId?client_id=${encode(clientId)}",
            clientId
        ).get().build()
        val json = JSONObject(client.sendForBody(request))
        FoodScanLogDetail(
            id = json.optInt("id", logId),
            macros = parseMacros(json.optJSONObject("macros")),
            items = parseItems(json.optJSONArray("items"))
        )
    }

    /** One logged scan's macros; null when it can't be loaded. */
    private suspend fun logMacros(clientId: String, logId: Int): FoodScanMacros? = runCatchingCancellable {
        val request = apiRequest(
            "/api/food-scans/logs/$logId?client_id=${encode(clientId)}",
            clientId
        ).get().build()
        parseMacros(JSONObject(client.sendForBody(request)).optJSONObject("macros"))
    }.getOrNull()

    suspend fun deleteLogs(clientId: String, ids: Collection<Int>) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("ids", JSONArray().apply { ids.forEach { put(it) } })
        }
        val request = apiRequest("/api/food-scans/logs", clientId)
            .delete(payload.toString().toRequestBody(Http.JsonMediaType))
            .build()
        try {
            client.sendForBody(request)
        } finally {
            NutritionCache.clear()
        }
    }

    suspend fun addToLog(result: FoodScanAnalyzeResult, clientId: String) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("title", result.title)
            if (!result.tag.isNullOrBlank()) put("tag", result.tag)
            // From the phone's clock: the server's suggestion is based on UTC.
            put("meal_type", MealType.at(System.currentTimeMillis()).apiValue)
            put("servings", result.servings)
            put("total_grams", result.totalGrams)
            put("total_kcal", result.totalKcal)
            put(
                "macros",
                JSONObject().apply {
                    result.macros.proteinG?.let { put("protein_g", it) }
                    result.macros.carbsG?.let { put("carbs_g", it) }
                    result.macros.fatG?.let { put("fat_g", it) }
                    result.macros.fiberG?.let { put("fiber_g", it) }
                    result.macros.sugarG?.let { put("sugar_g", it) }
                }
            )
            put(
                "items",
                JSONArray().apply {
                    result.items.forEach { item ->
                        put(
                            JSONObject().apply {
                                put("name", item.name)
                                item.foodId?.let { put("food_id", it) }
                                item.label?.let { put("label", it) }
                                item.confidence?.let { put("confidence", it) }
                                put("grams", item.grams)
                                put("kcal", item.kcal)
                                item.proteinG?.let { put("protein_g", it) }
                                item.carbsG?.let { put("carbs_g", it) }
                                item.fatG?.let { put("fat_g", it) }
                                item.fiberG?.let { put("fiber_g", it) }
                            }
                        )
                    }
                }
            )
            result.predictedLabel?.let { put("predicted_label", it) }
            result.confidence?.let { put("confidence", it) }
        }
        val request = apiRequest("/api/food-scans/logs", clientId)
            .post(payload.toString().toRequestBody(Http.JsonMediaType))
            .build()
        try {
            client.sendForBody(request)
        } finally {
            NutritionCache.clear()
        }
    }

    /**
     * Backend often returns title/label with food_id=null and macros/kcal all null/0
     * when the classifier label is not mapped in DB. Enrich via foods/search + nutrition/calculate.
     * The searches for one seed run in parallel; the caller limits the total time.
     */
    private suspend fun enrichNutritionIfMissing(draft: FoodScanAnalyzeResult): FoodScanAnalyzeResult {
        val macrosMissing = draft.macros.proteinG == null &&
            draft.macros.carbsG == null &&
            draft.macros.fatG == null &&
            draft.macros.fiberG == null
        val kcalMissing = draft.totalKcal <= 0.0
        if (!macrosMissing && !kcalMissing) return draft

        val querySeeds = buildList {
            draft.predictedLabel
                ?.replace('_', ' ')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.let { add(it) }
            draft.title.trim().takeIf { it.isNotBlank() }?.let { add(it) }
            draft.items.firstOrNull()?.label
                ?.replace('_', ' ')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.let { add(it) }
            draft.items.firstOrNull()?.name?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.distinctBy { it.lowercase() }

        if (querySeeds.isEmpty()) return draft

        val grams = draft.totalGrams.takeIf { it > 0 } ?: 300.0
        var bestMatch: FoodSearchHit? = null
        var bestScore = 0
        for (seed in querySeeds) {
            val matcher = SeedMatcher(seed)
            val hits = coroutineScope {
                queryVariants(seed).map { variant -> async { searchFoods(variant) } }.awaitAll()
            }.flatten()
            val top = hits
                .filter { it.caloriesPer100g != null && it.caloriesPer100g > 0 }
                .map { it to matcher.score(it.name) }
                .filter { it.second > 0 }
                .sortedWith(
                    compareByDescending<Pair<FoodSearchHit, Int>> { it.second }
                        .thenBy { it.first.name.length }
                )
                .firstOrNull()
            if (top != null && top.second > bestScore) {
                bestScore = top.second
                bestMatch = top.first
            }
            if (bestScore >= 300) break
        }

        val match = bestMatch ?: return draft
        val nutrition = calculateNutrition(
            foodId = match.id,
            servingGrams = grams,
            predictedLabel = draft.predictedLabel,
            confidence = draft.confidence
        ) ?: return draft

        val enrichedItem = (draft.items.firstOrNull() ?: FoodScanItem(
            name = nutrition.foodName,
            foodId = nutrition.foodId,
            label = draft.predictedLabel,
            confidence = draft.confidence,
            grams = grams,
            kcal = 0.0,
            proteinG = null,
            carbsG = null,
            fatG = null,
            fiberG = null
        )).copy(
            name = nutrition.foodName.ifBlank { draft.title },
            foodId = nutrition.foodId,
            grams = grams,
            kcal = nutrition.caloriesKcal ?: 0.0,
            proteinG = nutrition.proteinG,
            carbsG = nutrition.carbsG,
            fatG = nutrition.fatG,
            fiberG = nutrition.fiberG
        )

        val tag = draft.tag?.takeIf { it.isNotBlank() }
            ?: if (nutrition.isApproximate) {
                "Approximate; estimated from food database"
            } else {
                "Estimated from food database"
            }

        return draft.copy(
            title = draft.title.ifBlank { nutrition.foodName },
            tag = tag,
            totalGrams = grams,
            totalKcal = nutrition.caloriesKcal ?: 0.0,
            macros = FoodScanMacros(
                proteinG = nutrition.proteinG,
                carbsG = nutrition.carbsG,
                fatG = nutrition.fatG,
                fiberG = nutrition.fiberG,
                sugarG = nutrition.sugarG
            ),
            items = listOf(enrichedItem)
        )
    }

    /** Search hits for [query]; empty on any failure (this lookup is optional). */
    private suspend fun searchFoods(query: String): List<FoodSearchHit> = runCatchingCancellable {
        val request = apiRequest("/api/foods/search?q=${encode(query)}&limit=20").get().build()
        val response = client.send(request)
        if (!response.isSuccessful) return@runCatchingCancellable emptyList()
        val arr = JSONArray(response.body)
        (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            FoodSearchHit(
                id = obj.getInt("id"),
                name = obj.getString("name"),
                caloriesPer100g = obj.optDoubleOrNull("calories_per_100g")
            )
        }
    }.getOrDefault(emptyList())

    private suspend fun calculateNutrition(
        foodId: Int,
        servingGrams: Double,
        predictedLabel: String?,
        confidence: Double?
    ): NutritionCalcHit? = runCatchingCancellable {
        val payload = JSONObject().apply {
            put("food_id", foodId)
            put("serving_weight_grams", servingGrams)
            put("serving_count", 1.0)
            put("save_history", false)
            predictedLabel?.let { put("predicted_label", it) }
            confidence?.let { put("confidence", it) }
        }
        val request = apiRequest("/api/nutrition/calculate")
            .post(payload.toString().toRequestBody(Http.JsonMediaType))
            .build()
        val response = client.send(request)
        if (!response.isSuccessful) return@runCatchingCancellable null
        val json = JSONObject(response.body)
        NutritionCalcHit(
            foodId = json.getInt("food_id"),
            foodName = json.getString("food_name"),
            isApproximate = json.optBoolean("is_approximate", false),
            caloriesKcal = json.optDoubleOrNull("calories_kcal"),
            proteinG = json.optDoubleOrNull("protein_g"),
            carbsG = json.optDoubleOrNull("carbohydrates_g"),
            fatG = json.optDoubleOrNull("fat_g"),
            fiberG = json.optDoubleOrNull("fiber_g"),
            sugarG = json.optDoubleOrNull("sugar_g")
        )
    }.getOrNull()

    private fun queryVariants(seed: String): List<String> {
        val base = seed.trim()
        if (base.isBlank()) return emptyList()
        val variants = linkedSetOf(base)
        if (!base.contains(' ')) {
            variants += "$base cheese"
            variants += "cheese $base"
            variants += "$base chicken"
            variants += "homemade $base"
        }
        return variants.toList()
    }

    /** Scores food names against one search seed; the seed's regex and tokens are built once. */
    private class SeedMatcher(query: String) {
        private val q = query.lowercase().trim()
        private val wordRegex = Regex("""\b${Regex.escape(q)}\b""")
        private val qTokens = q.split(Whitespace).filter { it.length > 2 }
        private val qWords = q.split(' ')
        private val queryIsJunk = JunkWords.any { q == it || q.endsWith(" $it") }

        fun score(name: String): Int {
            val n = name.lowercase().trim()
            if (q.isBlank() || n.isBlank()) return 0

            // Heavily penalize obvious non-meals unless the query itself is that word.
            if (JunkWords.any { n.contains(it) } && !qWords.any { it.length > 3 && n == it } && !queryIsJunk) {
                return 0
            }

            var score = 0
            if (n == q) score += 1000
            if (n.startsWith(q)) score += 400
            if (wordRegex.containsMatchIn(n)) score += 300
            if (n.contains(q)) score += 120

            // Prefer compact product names
            score += (120 - n.length).coerceIn(-80, 80)

            // Prefer names whose tokens overlap query tokens
            val nTokens = n.split(NonAlphanumeric).filter { it.length > 2 }
            score += qTokens.count { token -> nTokens.any { it == token || it.startsWith(token) } } * 60
            return score
        }
    }

    private fun parseLogList(json: JSONObject): FoodScanLogList {
        val itemsJson = json.optJSONArray("items") ?: JSONArray()
        val items = (0 until itemsJson.length()).map { i ->
            val item = itemsJson.getJSONObject(i)
            FoodScanLogSummary(
                id = item.getInt("id"),
                title = item.getString("title"),
                mealType = item.optString("meal_type", "snack"),
                mealTypeLabel = item.optString("meal_type_label", "Snack"),
                loggedAt = item.optString("logged_at", ""),
                timeDisplay = item.optString("time_display", ""),
                totalKcal = item.optDouble("total_kcal", 0.0),
                thumbnailUrl = item.optStringOrNull("thumbnail_url")
            )
        }
        return FoodScanLogList(
            total = json.optInt("total", items.size),
            items = items
        )
    }

    private fun parseItems(itemsJson: JSONArray?): List<FoodScanItem> {
        val array = itemsJson ?: return emptyList()
        return (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            FoodScanItem(
                name = item.getString("name"),
                foodId = item.optIntOrNull("food_id"),
                label = item.optStringOrNull("label"),
                confidence = item.optDoubleOrNull("confidence"),
                grams = item.optDouble("grams", 0.0),
                kcal = item.optDouble("kcal", 0.0),
                proteinG = item.optDoubleOrNull("protein_g"),
                carbsG = item.optDoubleOrNull("carbs_g"),
                fatG = item.optDoubleOrNull("fat_g"),
                fiberG = item.optDoubleOrNull("fiber_g")
            )
        }
    }

    private fun parseAnalyzeResponse(json: JSONObject): FoodScanAnalyzeResult {
        val macrosJson = json.optJSONObject("macros") ?: JSONObject()
        val items = parseItems(json.optJSONArray("items"))
        return FoodScanAnalyzeResult(
            title = json.getString("title"),
            tag = json.optStringOrNull("tag"),
            servings = json.optDouble("servings", 1.0),
            totalGrams = json.getDouble("total_grams"),
            totalKcal = json.getDouble("total_kcal"),
            macros = parseMacros(macrosJson),
            items = items,
            predictedLabel = json.optStringOrNull("predicted_label"),
            confidence = json.optDoubleOrNull("confidence"),
            suggestedMealType = json.optString("suggested_meal_type", "snack"),
            disclaimer = json.optStringOrNull("disclaimer")
        )
    }

    private fun parseMacros(json: JSONObject?): FoodScanMacros {
        val macros = json ?: JSONObject()
        return FoodScanMacros(
            proteinG = macros.optDoubleOrNull("protein_g"),
            carbsG = macros.optDoubleOrNull("carbs_g"),
            fatG = macros.optDoubleOrNull("fat_g"),
            fiberG = macros.optDoubleOrNull("fiber_g"),
            sugarG = macros.optDoubleOrNull("sugar_g")
        )
    }

    private fun guessImageMediaType(name: String) = when {
        name.endsWith(".png", true) -> "image/png".toMediaType()
        name.endsWith(".webp", true) -> "image/webp".toMediaType()
        name.endsWith(".heic", true) || name.endsWith(".heif", true) -> "image/heic".toMediaType()
        else -> "image/jpeg".toMediaType()
    }

    private data class FoodSearchHit(
        val id: Int,
        val name: String,
        val caloriesPer100g: Double?
    )

    private data class NutritionCalcHit(
        val foodId: Int,
        val foodName: String,
        val isApproximate: Boolean,
        val caloriesKcal: Double?,
        val proteinG: Double?,
        val carbsG: Double?,
        val fatG: Double?,
        val fiberG: Double?,
        val sugarG: Double?
    )

    private companion object {
        /** Longest the food-database lookup may add to a scan (each search can take ~6 s). */
        const val EnrichTimeoutMs = 20_000L
        /** Newest scans checked for one day's totals; far more than anyone logs in a day. */
        const val DayTotalsPageSize = 50
        val Whitespace = Regex("\\s+")
        val NonAlphanumeric = Regex("[^a-z0-9]+")
        val JunkWords = listOf(
            "flour", "mix", "cracker", "sauce", "seasoning", "spice",
            "dough", "crust mix", "cheese blend", "supplement"
        )
    }
}
