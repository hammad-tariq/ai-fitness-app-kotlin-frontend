package com.pro.aifitnesstracker.data.foodscan

import com.pro.aifitnesstracker.util.ServerTime
import java.text.SimpleDateFormat
import java.util.Locale

data class FoodScanAnalyzeResult(
    val title: String,
    val tag: String?,
    val servings: Double,
    val totalGrams: Double,
    val totalKcal: Double,
    val macros: FoodScanMacros,
    val items: List<FoodScanItem>,
    val predictedLabel: String?,
    val confidence: Double?,
    val suggestedMealType: String,
    val disclaimer: String?
) {
    /** False when no calories were found: such a result must not be logged as 0 kcal. */
    val hasNutrition: Boolean get() = totalKcal > 0.0
}

data class FoodScanMacros(
    val proteinG: Double?,
    val carbsG: Double?,
    val fatG: Double?,
    val fiberG: Double?,
    val sugarG: Double? = null
)

data class FoodScanItem(
    val name: String,
    val foodId: Int?,
    val label: String?,
    val confidence: Double?,
    val grams: Double,
    val kcal: Double,
    val proteinG: Double?,
    val carbsG: Double?,
    val fatG: Double?,
    val fiberG: Double?
)

data class FoodScanLogSummary(
    val id: Int,
    val title: String,
    val mealType: String,
    val mealTypeLabel: String,
    val loggedAt: String,
    val timeDisplay: String,
    val totalKcal: Double,
    val thumbnailUrl: String?
) {
    /** When it was logged, on the phone's clock (e.g. "9:36 PM"); the server's [timeDisplay] is UTC. */
    val localTime: String
        get() = ServerTime.parse(loggedAt)
            ?.let { SimpleDateFormat("h:mm a", Locale.US).format(it) }
            ?: timeDisplay
}

/** A logged scan with its macros and foods (GET /api/food-scans/logs/{id}). */
data class FoodScanLogDetail(
    val id: Int,
    val macros: FoodScanMacros,
    val items: List<FoodScanItem>
)

data class FoodScanLogList(
    val total: Int,
    val items: List<FoodScanLogSummary>
)

/** What the scans logged on one day add up to. Macros of a scan that couldn't be loaded count as 0. */
data class ScanDayTotals(
    val count: Int,
    val kcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double
)
