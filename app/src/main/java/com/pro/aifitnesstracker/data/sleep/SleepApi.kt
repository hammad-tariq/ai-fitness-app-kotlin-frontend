package com.pro.aifitnesstracker.data.sleep

import com.pro.aifitnesstracker.data.network.Http
import com.pro.aifitnesstracker.data.network.apiRequest
import com.pro.aifitnesstracker.data.network.encode
import com.pro.aifitnesstracker.data.network.optStringOrNull
import com.pro.aifitnesstracker.data.network.parseErrorMessage
import com.pro.aifitnesstracker.data.network.send
import com.pro.aifitnesstracker.data.network.sendForBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class SleepApi(
    private val client: OkHttpClient = Http.client
) {
    suspend fun getOverview(clientId: String): SleepOverview = withContext(Dispatchers.IO) {
        val url = "/api/sleep/overview?client_id=${encode(clientId)}"
        val request = apiRequest(url, clientId)
            .get()
            .build()
        client.sendForBody(request).let { raw ->
            parseOverview(JSONObject(raw))
        }
    }

    suspend fun listSounds(): List<SleepSound> = withContext(Dispatchers.IO) {
        val request = apiRequest("/api/sleep/sounds")
            .get()
            .build()
        client.sendForBody(request).let { raw ->
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        SleepSound(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            durationSeconds = obj.optInt("duration_seconds", 0),
                            durationDisplay = obj.optString("duration_display", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun updateSettings(
        clientId: String,
        bedTime: String,
        alarmTime: String,
        repeat: String,
        weekdays: List<Int>,
        soundId: String
    ): SleepSettings = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("bed_time", bedTime)
            put("alarm_time", alarmTime)
            put("repeat", repeat)
            put("weekdays", JSONArray().apply { weekdays.forEach { put(it) } })
            put("sound_id", soundId)
        }
        val request = apiRequest("/api/sleep/settings", clientId)
            .put(payload.toString().toRequestBody(Http.JsonMediaType))
            .build()
        client.sendForBody(request).let { raw ->
            parseSettings(JSONObject(raw))
        }
    }

    suspend fun createManualLog(
        clientId: String,
        bedAtIso: String,
        wakeAtIso: String,
        sleepDate: String?
    ): Unit = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("bed_at", bedAtIso)
            put("wake_at", wakeAtIso)
            if (!sleepDate.isNullOrBlank()) put("sleep_date", sleepDate)
        }
        val request = apiRequest("/api/sleep/logs", clientId)
            .post(payload.toString().toRequestBody(Http.JsonMediaType))
            .build()
        client.sendForBody(request)
        Unit
    }

    /** Every saved sleep log (manual and tracked), newest first; used for the Month chart. */
    suspend fun listLogs(clientId: String, limit: Int = 100): List<SleepLog> = withContext(Dispatchers.IO) {
        val request = apiRequest("/api/sleep/logs?client_id=${encode(clientId)}&limit=$limit", clientId)
            .get()
            .build()
        client.sendForBody(request).let { raw ->
            val items = JSONObject(raw).optJSONArray("items") ?: JSONArray()
            (0 until items.length()).map { i ->
                val log = items.getJSONObject(i)
                SleepLog(
                    id = log.getInt("id"),
                    sleepDate = log.getString("sleep_date"),
                    bedAt = log.getString("bed_at"),
                    wakeAt = log.getString("wake_at"),
                    durationMinutes = log.getInt("duration_minutes"),
                    durationDisplay = log.getString("duration_display"),
                    qualityLabel = log.optStringOrNull("quality_label")
                )
            }
        }
    }

    /** Removes one sleep log (manual or tracked). */
    suspend fun deleteLog(clientId: String, logId: Int): Unit = withContext(Dispatchers.IO) {
        val request = apiRequest("/api/sleep/logs/$logId?client_id=${encode(clientId)}", clientId)
            .delete()
            .build()
        client.sendForBody(request)
        Unit
    }

    suspend fun getActiveSession(clientId: String): SleepSession? = withContext(Dispatchers.IO) {
        val url = "/api/sleep/sessions/active?client_id=${encode(clientId)}"
        val request = apiRequest(url, clientId)
            .get()
            .build()
        val response = client.send(request)
        val raw = response.body
        when {
            response.code == 404 -> null
            // Some APIs return 200 with null body when no active session
            raw.isBlank() || raw == "null" -> null
            !response.isSuccessful -> throw IOException(parseErrorMessage(raw, response.code))
            else -> parseSession(JSONObject(raw))
        }
    }

    suspend fun startSession(clientId: String): SleepSession = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply { put("client_id", clientId) }
        val request = apiRequest("/api/sleep/sessions/start", clientId)
            .post(payload.toString().toRequestBody(Http.JsonMediaType))
            .build()
        client.sendForBody(request).let { raw ->
            parseSession(JSONObject(raw))
        }
    }

    suspend fun wakeSession(clientId: String, sessionId: Int): SleepSession =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().apply { put("client_id", clientId) }
            val request = apiRequest("/api/sleep/sessions/$sessionId/wake", clientId)
                .post(payload.toString().toRequestBody(Http.JsonMediaType))
                .build()
            client.sendForBody(request).let { raw ->
                parseSession(JSONObject(raw))
            }
        }

    suspend fun rateSession(
        clientId: String,
        sessionId: Int,
        quality: String
    ): SleepSession = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("quality", quality)
        }
        val request = apiRequest("/api/sleep/sessions/$sessionId/rate", clientId)
            .post(payload.toString().toRequestBody(Http.JsonMediaType))
            .build()
        client.sendForBody(request).let { raw ->
            parseSession(JSONObject(raw))
        }
    }

    private fun parseSession(json: JSONObject): SleepSession = SleepSession(
        id = json.getInt("id"),
        status = json.getString("status"),
        startedAt = json.getString("started_at"),
        endedAt = json.optStringOrNull("ended_at"),
        durationSeconds = if (json.isNull("duration_seconds")) null else json.optInt("duration_seconds"),
        durationDisplay = json.optStringOrNull("duration_display"),
        quality = json.optStringOrNull("quality"),
        qualityLabel = json.optStringOrNull("quality_label"),
        logId = if (json.isNull("log_id")) null else json.optInt("log_id")
    )

    private fun parseOverview(json: JSONObject): SleepOverview {
        val week = json.getJSONObject("week_total")
        val settings = json.getJSONObject("settings")
        val chartJson = json.optJSONArray("chart") ?: JSONArray()
        val logsJson = json.optJSONArray("recent_logs") ?: JSONArray()

        val chart = buildList {
            for (i in 0 until chartJson.length()) {
                val p = chartJson.getJSONObject(i)
                add(
                    SleepChartPoint(
                        date = p.getString("date"),
                        weekday = p.getString("weekday"),
                        hours = p.optDouble("hours", 0.0),
                        minutes = p.optInt("minutes", 0)
                    )
                )
            }
        }
        val logs = buildList {
            for (i in 0 until logsJson.length()) {
                val log = logsJson.getJSONObject(i)
                add(
                    SleepLog(
                        id = log.getInt("id"),
                        sleepDate = log.getString("sleep_date"),
                        bedAt = log.getString("bed_at"),
                        wakeAt = log.getString("wake_at"),
                        durationMinutes = log.getInt("duration_minutes"),
                        durationDisplay = log.getString("duration_display"),
                        qualityLabel = log.optStringOrNull("quality_label")
                    )
                )
            }
        }

        return SleepOverview(
            hasRecords = json.optBoolean("has_records", logs.isNotEmpty() || chart.any { it.hours > 0 }),
            weekTotal = SleepWeekTotal(
                hours = week.getInt("hours"),
                minutes = week.getInt("minutes"),
                totalMinutes = week.getInt("total_minutes"),
                display = week.getString("display")
            ),
            sleepScore = if (json.isNull("sleep_score")) null else json.optInt("sleep_score"),
            chart = chart,
            settings = parseSettings(settings),
            recentLogs = logs
        )
    }

    private fun parseSettings(settings: JSONObject): SleepSettings {
        val weekdaysJson = settings.optJSONArray("weekdays") ?: JSONArray()
        val weekdays = buildList {
            for (i in 0 until weekdaysJson.length()) add(weekdaysJson.getInt(i))
        }
        return SleepSettings(
            bedTime = settings.getString("bed_time"),
            alarmTime = settings.getString("alarm_time"),
            repeat = settings.optString("repeat", "every_day"),
            weekdays = weekdays,
            soundId = settings.optString("sound_id", "bright_sunrise"),
            soundTitle = settings.optString("sound_title", "")
        )
    }
}
