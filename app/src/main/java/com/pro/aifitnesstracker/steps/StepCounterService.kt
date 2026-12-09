package com.pro.aifitnesstracker.steps

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pro.aifitnesstracker.MainActivity
import com.pro.aifitnesstracker.R
import java.util.Calendar

/**
 * Counts steps in the background. Today's count is kept in memory: it is written to disk
 * in batches and the notification is refreshed at most every [NOTIFY_INTERVAL_MS], instead
 * of both on every sensor event (which wasted battery and could cause ANRs).
 */
class StepCounterService : Service(), SensorEventListener {

    private lateinit var prefs: StepPreferences
    private var sensorManager: SensorManager? = null
    private var stepCounterSensor: Sensor? = null
    private var stepDetectorSensor: Sensor? = null
    private var listening = false
    private val handler = Handler(Looper.getMainLooper())

    private var progress = DayProgress(day = "", steps = 0, baseline = null)
    private var nextMidnightMillis = 0L
    private var savedSteps = -1
    private var savedAt = 0L

    private var notifiedSteps = -1
    private var notifiedAt = 0L
    private var notificationPending = false
    private val notificationUpdate = Runnable {
        notificationPending = false
        showSteps(progress.steps)
    }

    override fun onCreate() {
        super.onCreate()
        prefs = StepPreferences(this)
        StepCounterTracker.init(this)
        createChannel()
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        stepCounterSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        stepDetectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        loadToday()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking()
            stopSelf()
            return START_NOT_STICKY
        }
        // A sticky restart can happen after the user revoked the permission; going
        // foreground with the "health" type would then throw.
        if (!hasActivityRecognitionPermission(this) || !goForeground()) {
            prefs.setTrackingEnabled(false)
            StepCounterTracker.setTracking(false)
            stopSelf()
            return START_NOT_STICKY
        }
        startTracking()
        return START_STICKY
    }

    private fun goForeground(): Boolean = try {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(progress.steps),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            } else {
                0
            }
        )
        notifiedSteps = progress.steps
        notifiedAt = SystemClock.elapsedRealtime()
        true
    } catch (e: RuntimeException) {
        // SecurityException (permission) or, on Android 12+, ForegroundServiceStartNotAllowedException.
        Log.w(TAG, "Could not start step counting in the foreground", e)
        false
    }

    private fun startTracking() {
        StepCounterTracker.setTracking(true)
        StepCounterTracker.updateSteps(progress.steps)

        val manager = sensorManager
        val sensor = stepCounterSensor ?: stepDetectorSensor
        if (manager == null || sensor == null) {
            StepCounterTracker.setSensorAvailable(false)
            return
        }
        StepCounterTracker.setSensorAvailable(true)
        // onStartCommand runs again on every start (e.g. a new goal): register only once.
        if (!listening) {
            listening = manager.registerListener(
                this,
                sensor,
                SensorManager.SENSOR_DELAY_NORMAL,
                MAX_REPORT_LATENCY_US
            )
        }
    }

    private fun stopTracking() {
        unregister()
        saveNow()
        prefs.setTrackingEnabled(false)
        StepCounterTracker.setTracking(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun unregister() {
        sensorManager?.unregisterListener(this)
        listening = false
        handler.removeCallbacks(notificationUpdate)
        notificationPending = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        rollOverIfNewDay()
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                val totalSinceBoot = event.values[0]
                var baseline = progress.baseline
                when {
                    // First reading today: continue from the saved count.
                    baseline == null -> baseline = totalSinceBoot - progress.steps
                    // The counter restarts at 0 after a reboot: keep today's steps and add
                    // the ones counted since the reboot.
                    totalSinceBoot < baseline -> baseline = -progress.steps.toFloat()
                }
                val steps = (totalSinceBoot - baseline).toInt().coerceAtLeast(0)
                val baselineChanged = baseline != progress.baseline
                progress = progress.copy(steps = steps, baseline = baseline)
                if (baselineChanged) saveNow()
            }
            // Fallback sensor: one event per step.
            Sensor.TYPE_STEP_DETECTOR -> progress = progress.copy(steps = progress.steps + 1)
            else -> return
        }
        publish()
    }

    private fun publish() {
        val steps = progress.steps
        StepCounterTracker.updateSteps(steps)

        val now = SystemClock.elapsedRealtime()
        if (steps - savedSteps >= SAVE_EVERY_STEPS || now - savedAt >= SAVE_INTERVAL_MS) saveNow()

        if (steps == notifiedSteps || notificationPending) return
        val wait = NOTIFY_INTERVAL_MS - (now - notifiedAt)
        if (wait <= 0) {
            showSteps(steps)
        } else {
            notificationPending = true
            handler.postDelayed(notificationUpdate, wait)
        }
    }

    private fun loadToday() {
        progress = prefs.today()
        savedSteps = progress.steps
        savedAt = SystemClock.elapsedRealtime()
        nextMidnightMillis = nextMidnight()
    }

    /** At midnight the count starts again from 0. */
    private fun rollOverIfNewDay() {
        if (System.currentTimeMillis() < nextMidnightMillis) return
        saveNow()
        loadToday()
    }

    private fun saveNow() {
        if (progress.day.isEmpty()) return
        prefs.saveProgress(progress)
        savedSteps = progress.steps
        savedAt = SystemClock.elapsedRealtime()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDestroy() {
        unregister()
        saveNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.step_notification_channel),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.step_notification_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(steps: Int): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val goal = prefs.getGoal()
        val title = getString(R.string.step_notification_title)
        val text = getString(R.string.step_notification_text, steps, goal)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_steps)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openApp)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun showSteps(steps: Int) {
        notifiedSteps = steps
        notifiedAt = SystemClock.elapsedRealtime()
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(steps))
    }

    companion object {
        const val ACTION_START = "com.pro.aifitnesstracker.steps.START"
        const val ACTION_STOP = "com.pro.aifitnesstracker.steps.STOP"
        private const val TAG = "StepCounterService"
        private const val CHANNEL_ID = "step_counter_channel"
        private const val NOTIFICATION_ID = 1101

        /** The notification shows the count, refreshed at most this often. */
        private const val NOTIFY_INTERVAL_MS = 30_000L
        /** Today's count is written to disk after this many steps or this much time. */
        private const val SAVE_EVERY_STEPS = 50
        private const val SAVE_INTERVAL_MS = 60_000L
        /** Lets the sensor hub group step events for up to 3 s, so the CPU wakes less often. */
        private const val MAX_REPORT_LATENCY_US = 3_000_000

        /** Android 10+ asks the user before an app may count steps. */
        fun hasActivityRecognitionPermission(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) ==
                PackageManager.PERMISSION_GRANTED

        private fun nextMidnight(): Long = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
