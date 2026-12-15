package com.pro.aifitnesstracker.util

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Times as the server sends them, e.g. 2026-11-30T13:43:10.176690Z (microseconds, UTC). */
object ServerTime {
    private val FractionalSeconds = Regex("\\.\\d+")
    private val Patterns =
        listOf("yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss")

    /** Epoch millis, or null when [raw] is blank or not a time. A time without a zone is read as UTC. */
    fun parse(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        // Drop fractional seconds: SimpleDateFormat would read 176690 as milliseconds.
        val trimmed = raw.replace(FractionalSeconds, "")
        for (pattern in Patterns) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                if (!pattern.endsWith("XXX")) sdf.timeZone = TimeZone.getTimeZone("UTC")
                sdf.parse(trimmed)?.time
            }.getOrNull()?.let { return it }
        }
        return null
    }

    /** The phone's own calendar date of [millis], as yyyy-MM-dd. */
    fun localDate(millis: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(millis)
}
