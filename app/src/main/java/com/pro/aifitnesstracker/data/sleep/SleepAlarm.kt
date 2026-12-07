package com.pro.aifitnesstracker.data.sleep

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.pro.aifitnesstracker.MainActivity
import com.pro.aifitnesstracker.R
import java.util.Calendar

/** The wake-up alarm as saved on the phone (the server only stores the settings). */
data class SleepAlarmConfig(
    val enabled: Boolean,
    /** Minutes after midnight. */
    val minutes: Int,
    /** "only_once", "every_day" or "every_week". */
    val repeat: String,
    /** For "every_week": 0 = Monday … 6 = Sunday. */
    val weekdays: Set<Int>
)

/** Schedules the wake-up alarm with AlarmManager; the ring itself is [SleepAlarmService]. */
object SleepAlarmScheduler {
    private const val PREFS = "sleep_alarm"
    private const val REQUEST_CODE = 1401
    private const val SNOOZE_MINUTES = 5

    fun config(context: Context): SleepAlarmConfig {
        val p = prefs(context)
        return SleepAlarmConfig(
            enabled = p.getBoolean("enabled", false),
            minutes = p.getInt("minutes", 6 * 60 + 30),
            repeat = p.getString("repeat", "every_day") ?: "every_day",
            weekdays = p.getStringSet("weekdays", emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
        )
    }

    /** Saves the alarm the user set and schedules its next ring. */
    fun save(context: Context, minutes: Int, repeat: String, weekdays: List<Int>) {
        prefs(context).edit()
            .putBoolean("enabled", true)
            .putInt("minutes", minutes)
            .putString("repeat", repeat)
            .putStringSet("weekdays", weekdays.map { it.toString() }.toSet())
            .apply()
        schedule(context)
    }

    /** True when Android lets us ring at the exact minute (Android 12+ asks the user). */
    fun canRingOnTime(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    /** Settings screen where the user allows "Alarms & reminders" for the app. */
    fun exactAlarmSettingsIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(android.net.Uri.parse("package:${context.packageName}"))
        } else {
            null
        }

    /** (Re)schedules the next ring from the saved config; cancels it when disabled. */
    fun schedule(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = ringIntent(context)
        alarm.cancel(pending)
        val config = config(context)
        if (!config.enabled) return
        val trigger = nextTrigger(config, System.currentTimeMillis()) ?: return
        setAt(context, trigger)
    }

    fun snooze(context: Context) {
        setAt(context, System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L)
    }

    /** After a ring: a one-off alarm switches off, a repeating one moves to its next day. */
    internal fun afterRing(context: Context) {
        if (config(context).repeat == "only_once") {
            prefs(context).edit().putBoolean("enabled", false).apply()
        }
        schedule(context)
    }

    private fun setAt(context: Context, triggerMillis: Long) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = ringIntent(context)
        if (canRingOnTime(context)) {
            // Shows in the status bar like a clock alarm and fires even in Doze.
            val show = PendingIntent.getActivity(
                context, REQUEST_CODE, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                alarm.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMillis, show), pending)
            } catch (_: SecurityException) {
                // The permission was taken away between the check and the call.
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
            }
        } else {
            // Without the exact-alarm permission Android may deliver this a few minutes late.
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
        }
    }

    internal fun nextTrigger(config: SleepAlarmConfig, nowMillis: Long): Long? {
        val base = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, config.minutes / 60)
            set(Calendar.MINUTE, config.minutes % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        for (dayOffset in 0..7) {
            val candidate = (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, dayOffset) }
            if (candidate.timeInMillis <= nowMillis) continue
            if (config.repeat == "every_week") {
                // Calendar: SUNDAY=1 … SATURDAY=7  →  0 = Monday … 6 = Sunday
                val index = (candidate.get(Calendar.DAY_OF_WEEK) + 5) % 7
                if (config.weekdays.isNotEmpty() && index !in config.weekdays) continue
            }
            return candidate.timeInMillis
        }
        return null
    }

    private fun ringIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, SleepAlarmReceiver::class.java).setAction(SleepAlarmReceiver.ACTION_RING),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Starts the ringing at alarm time, and re-schedules the alarm after a reboot. */
class SleepAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_RING -> {
                val service = Intent(context, SleepAlarmService::class.java)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(service)
                    } else {
                        context.startService(service)
                    }
                } catch (_: Exception) {
                    // Android can refuse a background start (e.g. the alarm was delivered late
                    // without the exact-alarm permission). Keep the next ring scheduled.
                    SleepAlarmScheduler.afterRing(context)
                }
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                SleepAlarmScheduler.schedule(context)
        }
    }

    companion object {
        const val ACTION_RING = "com.pro.aifitnesstracker.SLEEP_ALARM_RING"
    }
}

/** Plays the alarm sound (looping) and vibrates until the user taps Stop or Snooze. */
class SleepAlarmService : Service() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                finish()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                SleepAlarmScheduler.snooze(this)
                finish(reschedule = false)
                return START_NOT_STICKY
            }
        }
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    0
                }
            )
        } catch (_: Exception) {
            // The system refused the foreground start: move on to the next alarm, don't crash.
            SleepAlarmScheduler.afterRing(this)
            stopSelf()
            return START_NOT_STICKY
        }
        startRinging()
        // Don't ring forever if nobody is there.
        handler.postDelayed({ finish() }, MAX_RING_MS)
        return START_NOT_STICKY
    }

    private fun startRinging() {
        if (player != null) return
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val mediaPlayer = MediaPlayer()
        player = runCatching {
            mediaPlayer.apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@SleepAlarmService, uri)
                isLooping = true
                prepare()
                start()
            }
        }.getOrElse {
            // No usable alarm sound on this phone: free the player, vibration still rings.
            mediaPlayer.release()
            null
        }
        vibrator()?.let { v ->
            val pattern = longArrayOf(0, 800, 600)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(pattern, 0)
            }
        }
    }

    private fun finish(reschedule: Boolean = true) {
        handler.removeCallbacksAndMessages(null)
        player?.run { runCatching { stop() }; release() }
        player = null
        vibrator()?.cancel()
        if (reschedule) SleepAlarmScheduler.afterRing(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        vibrator()?.cancel()
        super.onDestroy()
    }

    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.sleep_alarm_channel),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { setSound(null, null) } // the service plays the sound itself
            )
        }
        fun action(action: String, code: Int) = PendingIntent.getService(
            this, code,
            Intent(this, SleepAlarmService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val time = android.text.format.DateFormat.getTimeFormat(this).format(System.currentTimeMillis())
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_moon_stars)
            .setContentTitle(getString(R.string.sleep_alarm_title))
            .setContentText(getString(R.string.sleep_alarm_text, time))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .addAction(0, getString(R.string.sleep_alarm_stop), action(ACTION_STOP, 2))
            .addAction(0, getString(R.string.sleep_alarm_snooze), action(ACTION_SNOOZE, 3))
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "sleep_alarm_channel"
        private const val NOTIFICATION_ID = 1402
        private const val ACTION_STOP = "stop"
        private const val ACTION_SNOOZE = "snooze"
        private const val MAX_RING_MS = 5 * 60_000L
    }
}
