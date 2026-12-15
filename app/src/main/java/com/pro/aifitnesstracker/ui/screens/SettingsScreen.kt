package com.pro.aifitnesstracker.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowInsetsControllerCompat
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.ClientIdStore
import com.pro.aifitnesstracker.data.workout.WorkoutSettings
import com.pro.aifitnesstracker.data.workout.WorkoutSettingsStore
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.ui.theme.TextSecondary
import java.text.NumberFormat

/** The Feedback row opens an e-mail to this address. */
private const val SupportEmail = "reachus@aimdigital.tech"

/**
 * The website's privacy page (Firebase Hosting). Change it if the site moves to its own
 * domain; while empty, the Privacy Policy row shows a "not available yet" message.
 */
private const val PrivacyPolicyUrl = "https://repweave-app.web.app/privacy"

/** App settings, opened from the gear button on Home and Workout. */
@Composable
fun SettingsScreen(
    stepGoal: Int,
    onEditStepGoal: () -> Unit,
    onOpenWorkoutSetting: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(WorkoutSettingsStore.load(context)) }
    var picker by remember { mutableStateOf<String?>(null) }
    var showLanguage by remember { mutableStateOf(false) }
    // The random ID that links this install's coach chats, scans, meal plans and sleep logs
    // on the server. Users need it to ask for their server data to be deleted.
    val appId = remember { ClientIdStore.getOrCreate(context) }
    fun update(s: WorkoutSettings) {
        settings = WorkoutSettingsStore.save(context, s)
    }

    BackHandler(onBack = onBack)
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        val previous = controller?.isAppearanceLightStatusBars ?: false
        controller?.isAppearanceLightStatusBars = true
        onDispose { controller?.isAppearanceLightStatusBars = previous }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WorkoutScreenBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        WorkoutTopBar(title = stringResource(R.string.settings_title), onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            SectionLabel(stringResource(R.string.settings_workout_section))
            SettingsCard {
                SettingsRow(
                    icon = R.drawable.ic_dumbbell,
                    title = stringResource(R.string.workout_setting_card),
                    subtitle = stringResource(R.string.workout_setting_sub),
                    trailingIcon = R.drawable.edit_button,
                    onClick = onOpenWorkoutSetting
                )
                SettingsRow(
                    icon = R.drawable.ic_footsteps,
                    title = stringResource(R.string.settings_daily_step),
                    value = NumberFormat.getIntegerInstance().format(stepGoal),
                    trailingIcon = R.drawable.edit_button,
                    onClick = onEditStepGoal
                )
                SettingsRow(
                    icon = R.drawable.ic_clock,
                    title = stringResource(R.string.auto_counting),
                    value = stringResource(if (settings.autoCounting) R.string.on else R.string.off),
                    onClick = { update(settings.copy(autoCounting = !settings.autoCounting)) }
                )
                SettingsRow(
                    icon = R.drawable.ic_timer,
                    title = stringResource(R.string.rest_timer),
                    value = secondsLabel(settings.restSeconds),
                    onClick = { picker = "rest" }
                )
                SettingsRow(
                    icon = R.drawable.ic_hourglass,
                    title = stringResource(R.string.countdown),
                    subtitle = stringResource(R.string.before_workout_starts),
                    value = "${settings.countdownSeconds}s",
                    divider = false,
                    onClick = { picker = "countdown" }
                )
            }

            SectionLabel(stringResource(R.string.background_music))
            SettingsCard(padded = true) { MuteRow(settings, ::update) }
            Spacer(modifier = Modifier.height(14.dp))
            SettingsCard(padded = true) { BackgroundMusicSection(settings, ::update) }

            SectionLabel(stringResource(R.string.settings_app_section))
            SettingsCard {
                SettingsRow(
                    icon = R.drawable.ic_globe,
                    title = stringResource(R.string.settings_language),
                    onClick = { showLanguage = true }
                )
                SettingsRow(
                    icon = R.drawable.ic_star_rate,
                    title = stringResource(R.string.settings_rate_us),
                    onClick = { openStoreListing(context) }
                )
                SettingsRow(
                    icon = R.drawable.ic_feedback,
                    title = stringResource(R.string.settings_feedback),
                    onClick = { sendFeedback(context) }
                )
                SettingsRow(
                    icon = R.drawable.ic_share,
                    title = stringResource(R.string.settings_share),
                    onClick = { shareApp(context) }
                )
                SettingsRow(
                    icon = R.drawable.ic_shield,
                    title = stringResource(R.string.settings_privacy_policy),
                    onClick = { openPrivacyPolicy(context) }
                )
                SettingsRow(
                    icon = R.drawable.ic_info,
                    title = stringResource(R.string.settings_app_id),
                    subtitle = appId,
                    trailingIcon = R.drawable.ic_copy,
                    divider = false,
                    onClick = { copyAppId(context, appId) }
                )
            }
            Text(
                text = stringResource(R.string.settings_app_id_hint),
                fontFamily = SourceSansPro,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = TextSecondary,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp)
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    when (picker) {
        "rest" -> OptionPickerDialog(
            title = stringResource(R.string.rest_timer),
            options = restOptions,
            label = ::secondsLabel,
            selected = settings.restSeconds,
            onSelect = {
                picker = null
                update(settings.copy(restSeconds = it))
            },
            onDismiss = { picker = null }
        )
        "countdown" -> OptionPickerDialog(
            title = stringResource(R.string.countdown),
            options = countdownOptions,
            label = { "${it}s" },
            selected = settings.countdownSeconds,
            onSelect = {
                picker = null
                update(settings.copy(countdownSeconds = it))
            },
            onDismiss = { picker = null }
        )
    }
    if (showLanguage) LanguageDialog(onDismiss = { showLanguage = false })
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontFamily = SourceSansPro,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        color = AssessmentTitleColor,
        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsCard(padded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(5.dp, RoundedCornerShape(10.dp), ambientColor = Color(0x1F000000), spotColor = Color(0x1F000000))
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White)
            .then(if (padded) Modifier.padding(horizontal = 16.dp, vertical = 12.dp) else Modifier),
        content = content
    )
}

@Composable
private fun SettingsRow(
    @DrawableRes icon: Int,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    value: String? = null,
    @DrawableRes trailingIcon: Int = R.drawable.ic_arrow_forward,
    divider: Boolean = true
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(WorkoutAccentTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = WorkoutAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = AssessmentTitleColor
                )
                if (subtitle != null) {
                    Text(text = subtitle, fontFamily = SourceSansPro, fontSize = 9.sp, color = TextSecondary)
                }
            }
            if (value != null) {
                Text(
                    text = value,
                    fontFamily = SourceSansPro,
                    fontWeight = if (trailingIcon == R.drawable.edit_button) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 13.sp,
                    color = if (trailingIcon == R.drawable.edit_button) AssessmentTitleColor else TextSecondary
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Icon(
                painter = painterResource(trailingIcon),
                contentDescription = null,
                tint = AssessmentTitleColor,
                modifier = Modifier.size(if (trailingIcon == R.drawable.edit_button) 13.dp else 18.dp)
            )
        }
        if (divider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0xFFEDEDEF))
            )
        }
    }
}

@Composable
private fun LanguageDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(vertical = 18.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_language),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = AssessmentTitleColor,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
            )
            // The app currently ships English text only.
            Text(
                text = "English",
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = WorkoutAccent,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WorkoutAccentTint)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 24.dp, vertical = 10.dp)
            )
            Text(
                text = stringResource(R.string.settings_more_languages),
                fontFamily = SourceSansPro,
                fontSize = 12.sp,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
        }
    }
}

private fun storeUrl(context: Context) = "https://play.google.com/store/apps/details?id=${context.packageName}"

private fun openStoreListing(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${context.packageName}")))
    } catch (_: ActivityNotFoundException) {
        openUrl(context, storeUrl(context))
    }
}

private fun sendFeedback(context: Context) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$SupportEmail")).apply {
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.settings_feedback_subject))
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.settings_no_email_app, Toast.LENGTH_SHORT).show()
    }
}

private fun shareApp(context: Context) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.settings_share_text, storeUrl(context)))
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.settings_share)))
}

private fun openPrivacyPolicy(context: Context) {
    if (PrivacyPolicyUrl.isBlank()) {
        Toast.makeText(context, R.string.settings_privacy_unavailable, Toast.LENGTH_SHORT).show()
    } else {
        openUrl(context, PrivacyPolicyUrl)
    }
}

private fun copyAppId(context: Context, appId: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.settings_app_id), appId))
    // Android 13 and later show their own confirmation when something is copied.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.settings_app_id_copied, Toast.LENGTH_SHORT).show()
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.settings_no_browser, Toast.LENGTH_SHORT).show()
    }
}
