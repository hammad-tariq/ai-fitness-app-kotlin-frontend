package com.pro.aifitnesstracker.data.nutrition

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.pro.aifitnesstracker.MainActivity
import com.pro.aifitnesstracker.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Schedules the "drink water" reminder every couple of hours while reminders are on. */
object WaterReminder {
    /** Hours between reminders; also shown to the user in the Edit Water sheet. */
    const val INTERVAL_HOURS = 2
    private const val INTERVAL_MS = INTERVAL_HOURS * AlarmManager.INTERVAL_HOUR
    private const val CHANNEL_ID = "water_reminder_channel"
    private const val NOTIFICATION_ID = 1201
    private const val REQUEST_CODE = 1201
    /** Reminders are only shown during the day, from FIRST_HOUR until LAST_HOUR. */
    const val FIRST_HOUR = 8
    const val LAST_HOUR = 22

    fun apply(context: Context, enabled: Boolean) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context)
        alarm.cancel(pending)
        if (enabled) {
            alarm.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + INTERVAL_MS,
                INTERVAL_MS,
                pending
            )
        }
    }

    internal fun showIfNeeded(context: Context) {
        val settings = WaterIntakeStore.settings(context)
        if (!settings.remindersOn) return
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour !in FIRST_HOUR until LAST_HOUR) return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val intake = WaterIntakeStore.intakeMl(context, today)
        if (intake >= settings.goalMl) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        createChannel(context)
        val openApp = PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_water)
            .setContentTitle(context.getString(R.string.water_reminder_title))
            .setContentText(
                context.getString(
                    R.string.water_reminder_text,
                    formatLiters(intake / 1000.0),
                    formatLiters(settings.goalMl / 1000.0)
                )
            )
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.water_reminder_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
    }

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, WaterReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}

/** Liters with up to two decimals, e.g. 0.75, 1.5, 2. */
fun formatLiters(liters: Double): String =
    String.format(Locale.US, "%.2f", liters).trimEnd('0').trimEnd('.')

/** Fires the reminder and re-arms it after a reboot. */
class WaterReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            WaterReminder.apply(context, WaterIntakeStore.settings(context).remindersOn)
        } else {
            WaterReminder.showIfNeeded(context)
        }
    }
}
