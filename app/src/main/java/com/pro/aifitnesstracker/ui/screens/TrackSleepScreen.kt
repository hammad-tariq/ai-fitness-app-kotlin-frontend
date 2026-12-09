package com.pro.aifitnesstracker.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowInsetsControllerCompat
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.ClientIdStore
import com.pro.aifitnesstracker.data.sleep.SleepApi
import com.pro.aifitnesstracker.data.sleep.SleepSession
import com.pro.aifitnesstracker.data.sleep.SleepTrackingStore
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.BackButtonBg
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.util.rethrowIfCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private val SleepPurpleTop = ActionBlue
private val SleepPurpleBottom = Color(0xFF044A9E)
private val SleepRing = Color(0xFFB3D4FF)
private val WakeRed = Color(0xFFE55644)
private val WakeRing = Color(0xFFFFD0C8)

/** The server only accepts sleep logs of at least this length. */
private const val MinLoggableSleepMinutes = 5

private enum class TrackPhase {
    Ready,
    Active
}

@Composable
fun TrackSleepScreen(
    onBack: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = remember { SleepApi() }
    val clientId = remember { ClientIdStore.getOrCreate(context) }

    // Start from what the phone remembers, so coming back never shows "Start" while tracking.
    val remembered = remember { SleepTrackingStore.active(context) }
    var phase by remember { mutableStateOf(if (remembered != null) TrackPhase.Active else TrackPhase.Ready) }
    var session by remember { mutableStateOf<SleepSession?>(null) }
    var startedAtMillis by remember { mutableLongStateOf(remembered?.startedAtMillis ?: 0L) }
    var busy by remember { mutableStateOf(false) }
    var showRate by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }

    /** Wakes the session and makes sure it ends up in the sleep log. */
    suspend fun wakeAndLog(sessionId: Int) {
        val ended = api.wakeSession(clientId, sessionId)
        session = ended
        SleepTrackingStore.clear(context)
        val start = SleepTrackingStore.parseServerTime(ended.startedAt) ?: startedAtMillis
        val end = SleepTrackingStore.parseServerTime(ended.endedAt) ?: System.currentTimeMillis()
        val minutes = (end - start) / 60_000L
        if (ended.logId == null) {
            if (minutes >= MinLoggableSleepMinutes) {
                // The server ends the session but doesn't add it to the log; add it ourselves.
                api.createManualLog(
                    clientId = clientId,
                    bedAtIso = SleepTrackingStore.toServerTime(start),
                    wakeAtIso = SleepTrackingStore.toServerTime(end),
                    sleepDate = null
                )
            } else {
                Toast.makeText(
                    context,
                    context.getString(R.string.sleep_too_short, MinLoggableSleepMinutes),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        val previous = controller?.isAppearanceLightStatusBars ?: false
        controller?.isAppearanceLightStatusBars = true
        onDispose { controller?.isAppearanceLightStatusBars = previous }
    }

    LaunchedEffect(Unit) {
        try {
            val active = api.getActiveSession(clientId)
            if (active != null && active.status == "active") {
                session = active
                SleepTrackingStore.start(context, active)
                startedAtMillis = SleepTrackingStore.active(context)?.startedAtMillis ?: startedAtMillis
                phase = TrackPhase.Active
            } else if (remembered != null) {
                // Ended elsewhere: forget it locally too.
                SleepTrackingStore.clear(context)
                phase = TrackPhase.Ready
            }
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            // Offline: keep what the phone remembers.
        }
    }

    LaunchedEffect(phase, startedAtMillis) {
        if (phase != TrackPhase.Active) return@LaunchedEffect
        val startedMs = startedAtMillis.takeIf { it > 0 } ?: System.currentTimeMillis()
        while (isActive && phase == TrackPhase.Active) {
            elapsedSeconds = ((System.currentTimeMillis() - startedMs) / 1000L).coerceAtLeast(0L)
            delay(1000)
        }
    }

    BackHandler {
        if (showRate) {
            // rating is required-ish; allow dismiss and finish
            showRate = false
            onFinished()
        } else {
            onBack()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFFFCFCFF), Color(0xFFF5F2FE)))
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BackButtonBg)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back_chevron),
                        contentDescription = stringResource(R.string.back),
                        tint = AssessmentTitleColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = greetingTitle(),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = AssessmentTitleColor
                    )
                    Text(
                        text = stringResource(R.string.ready_to_wind_down),
                        fontFamily = SourceSansPro,
                        fontSize = 14.sp,
                        color = AssessmentTitleColor
                    )
                }
            }

            Spacer(Modifier.weight(0.28f))

            Text(
                text = stringResource(
                    if (phase == TrackPhase.Active) R.string.sleep_tracking_active_msg
                    else R.string.sleep_ready_msg
                ),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                color = AssessmentTitleColor,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
            )

            Spacer(Modifier.weight(0.22f))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (phase == TrackPhase.Ready) {
                    StartSleepButton(
                        enabled = !busy,
                        onClick = {
                            if (busy) return@StartSleepButton
                            scope.launch {
                                busy = true
                                try {
                                    val started = api.startSession(clientId)
                                    session = started
                                    SleepTrackingStore.start(context, started)
                                    startedAtMillis = SleepTrackingStore.active(context)?.startedAtMillis
                                        ?: System.currentTimeMillis()
                                    phase = TrackPhase.Active
                                } catch (e: Exception) {
                                    e.rethrowIfCancellation()
                                    Toast.makeText(
                                        context,
                                        e.message ?: context.getString(R.string.sleep_load_failed),
                                        Toast.LENGTH_LONG
                                    ).show()
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    )
                } else {
                    WakeUpButton(
                        enabled = !busy,
                        onClick = {
                            val sessionId = session?.id ?: remembered?.sessionId ?: return@WakeUpButton
                            if (busy) return@WakeUpButton
                            scope.launch {
                                busy = true
                                try {
                                    wakeAndLog(sessionId)
                                    showRate = true
                                } catch (e: Exception) {
                                    e.rethrowIfCancellation()
                                    Toast.makeText(
                                        context,
                                        e.message ?: context.getString(R.string.sleep_load_failed),
                                        Toast.LENGTH_LONG
                                    ).show()
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    )
                }
            }

            if (phase == TrackPhase.Active) {
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.tracking_active),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = WakeRed,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = formatElapsed(elapsedSeconds),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 34.sp,
                    color = AssessmentTitleColor,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.weight(0.35f))
        }

        if (busy && !showRate) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = SleepPurpleTop)
            }
        }

        if (showRate) {
            SleepRatingDialog(
                onSelect = { quality ->
                    val current = session
                    if (current == null) {
                        showRate = false
                        onFinished()
                        return@SleepRatingDialog
                    }
                    scope.launch {
                        busy = true
                        try {
                            api.rateSession(clientId, current.id, quality)
                            showRate = false
                            onFinished()
                        } catch (e: Exception) {
                            e.rethrowIfCancellation()
                            Toast.makeText(
                                context,
                                e.message ?: context.getString(R.string.sleep_load_failed),
                                Toast.LENGTH_LONG
                            ).show()
                        } finally {
                            busy = false
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun StartSleepButton(
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(220.dp)
            .border(10.dp, SleepRing, CircleShape)
            .padding(10.dp)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(listOf(SleepPurpleTop, SleepPurpleBottom))
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(R.drawable.ic_moon_stars),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(42.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.start_sleep),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = Color.White
            )
        }
    }
}

@Composable
private fun WakeUpButton(
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(220.dp)
            .border(10.dp, WakeRing, CircleShape)
            .padding(10.dp)
            .clip(CircleShape)
            .background(WakeRed)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.wake_up),
                contentDescription = null,
                modifier = Modifier.size(42.dp),
                contentScale = ContentScale.Fit
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.wake_up_cta),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = Color.White
            )
        }
    }
}

@Composable
private fun SleepRatingDialog(
    onSelect: (String) -> Unit
) {
    val options = listOf(
        SleepRateOption("great", R.string.sleep_rate_great, R.drawable.excelent, Color(0xFFFFB74D)),
        SleepRateOption("good", R.string.sleep_rate_good, R.drawable.great, Color(0xFFBDBDBD)),
        SleepRateOption("okay", R.string.sleep_rate_okay, R.drawable.normal, Color(0xFFBDBDBD)),
        SleepRateOption("not_good", R.string.sleep_rate_not_good, R.drawable.bad, Color(0xFFBDBDBD)),
        SleepRateOption("bad", R.string.sleep_rate_bad, R.drawable.insomniac, Color(0xFFBDBDBD))
    )

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .shadow(24.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.how_was_your_sleep),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = AssessmentTitleColor,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                options.forEach { option ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelect(option.apiValue) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(option.tint.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(option.iconRes),
                                contentDescription = stringResource(option.labelRes),
                                tint = if (option.apiValue == "great") Color(0xFFFF8A00) else Color(0xFF757575),
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(option.labelRes),
                            fontFamily = SourceSansPro,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = AssessmentTitleColor,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

private data class SleepRateOption(
    val apiValue: String,
    val labelRes: Int,
    @DrawableRes val iconRes: Int,
    val tint: Color
)

private fun greetingTitle(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Good Morning"
        in 12..16 -> "Good Afternoon"
        else -> "Good Evening"
    }
}

private fun formatElapsed(totalSeconds: Long): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return "%02d : %02d : %02d".format(Locale.US, h, m, s)
}

