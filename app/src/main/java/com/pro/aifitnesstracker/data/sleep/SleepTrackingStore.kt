package com.pro.aifitnesstracker.data.sleep

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.pro.aifitnesstracker.MainActivity
import com.pro.aifitnesstracker.R
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** A sleep session that is being tracked right now. */
data class ActiveSleep(val sessionId: Int, val startedAtMillis: Long)

/**
 * Remembers the running sleep session on the phone, so leaving the screen (or the app)
 * never makes it look like tracking stopped, and shows an ongoing notification with a timer.
 */
object SleepTrackingStore {
    private const val PREFS = "sleep_tracking"
    private const val KEY_ID = "session_id"
    private const val KEY_STARTED = "started_at"
    private const val CHANNEL_ID = "sleep_tracking_channel"
    private const val NOTIFICATION_ID = 1301

    fun active(context: Context): ActiveSleep? {
        val prefs = prefs(context)
        val id = prefs.getInt(KEY_ID, -1)
        val started = prefs.getLong(KEY_STARTED, -1L)
        return if (id >= 0 && started > 0) ActiveSleep(id, started) else null
    }

    fun start(context: Context, session: SleepSession) {
        val started = parseServerTime(session.startedAt) ?: System.currentTimeMillis()
        prefs(context).edit().putInt(KEY_ID, session.id).putLong(KEY_STARTED, started).apply()
        showNotification(context, started)
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_ID).remove(KEY_STARTED).apply()
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun showNotification(context: Context, startedAtMillis: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.sleep_tracking_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_moon_stars)
            .setContentTitle(context.getString(R.string.sleep_tracking_notification_title))
            .setContentText(context.getString(R.string.sleep_tracking_notification_text))
            .setWhen(startedAtMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    private val FractionalSeconds = Regex("\\.\\d+")
    private val ServerTimePatterns =
        listOf("yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss")

    /** Server times look like 2026-11-30T13:43:10.176690Z (microseconds, UTC). */
    fun parseServerTime(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        // Drop fractional seconds: SimpleDateFormat would read 176690 as milliseconds.
        val trimmed = raw.replace(FractionalSeconds, "")
        for (pattern in ServerTimePatterns) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                if (!pattern.endsWith("XXX")) sdf.timeZone = TimeZone.getTimeZone("UTC")
                sdf.parse(trimmed)?.time
            }.getOrNull()?.let { return it }
        }
        return null
    }

    /** UTC ISO string the logs endpoint accepts. */
    fun toServerTime(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(millis)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
