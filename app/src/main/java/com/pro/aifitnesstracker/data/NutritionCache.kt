package com.pro.aifitnesstracker.data

import com.pro.aifitnesstracker.data.foodscan.ScanDayTotals
import com.pro.aifitnesstracker.data.meal.MealPlanDay
import java.util.concurrent.ConcurrentHashMap

/**
 * The last loaded meal day and scan totals per date, kept for this run of the app. The
 * Nutrition tab shows them at once and refreshes in the background, so a slow server
 * doesn't leave it on a spinner. Any meal or scan change clears it, so nothing stale shows.
 */
object NutritionCache {
    private val days = ConcurrentHashMap<String, MealPlanDay>()
    private val scans = ConcurrentHashMap<String, ScanDayTotals>()

    fun day(clientId: String, date: String): MealPlanDay? = days["$clientId|$date"]
    fun putDay(clientId: String, date: String, day: MealPlanDay) { days["$clientId|$date"] = day }

    fun scans(clientId: String, date: String): ScanDayTotals? = scans["$clientId|$date"]
    fun putScans(clientId: String, date: String, totals: ScanDayTotals) { scans["$clientId|$date"] = totals }

    fun clear() {
        days.clear()
        scans.clear()
    }
}
