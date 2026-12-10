package com.pro.aifitnesstracker.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.ClientIdStore
import com.pro.aifitnesstracker.data.coach.CoachApi
import com.pro.aifitnesstracker.data.coach.CoachConversationSummary
import com.pro.aifitnesstracker.data.coach.CoachFeedback
import com.pro.aifitnesstracker.data.coach.CoachHome
import com.pro.aifitnesstracker.data.coach.CoachMessage
import com.pro.aifitnesstracker.data.coach.CoachSessionStore
import com.pro.aifitnesstracker.data.coach.CoachSuggestion
import com.pro.aifitnesstracker.ui.theme.ActionBlue
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.util.rethrowIfCancellation
import kotlinx.coroutines.launch
import java.util.Locale

/** Accent for the coach module — same blue as the app's action buttons. */
private val CoachAccent = ActionBlue
private val CoachBubbleBg = Color(0xFFE6EFFE)
private val GreetingBg = Color(0xFFEDEDEF)
private val HintColor = Color(0xFF9E9EA3)

/** Placeholder ids for the optimistic user message / pending reply. */
private const val PendingUserId = -1

/**
 * AI Coach tab. Shows the greeting + suggestions until the first message is sent,
 * then the chat. The open conversation survives tab switches (its id is saved and
 * reloaded from the server).
 */
@Composable
fun AiCoachScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Replies can land after the user left the screen; don't hold on to the Activity for them.
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val api = remember { CoachApi() }
    val clientId = remember { ClientIdStore.getOrCreate(context) }

    // Chat state lives in CoachSessionStore so it survives tab switches and other screens.
    remember { CoachSessionStore.init(context) }
    var home by CoachSessionStore::home
    var conversationId by CoachSessionStore::conversationId
    val messages = CoachSessionStore.messages
    var input by CoachSessionStore::input
    var sending by CoachSessionStore::sending
    var loadingConversation by remember { mutableStateOf(false) }
    var busyMessageId by remember { mutableStateOf<Int?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val tts = rememberTextToSpeech()

    fun toast(message: String?) {
        Toast.makeText(
            appContext,
            message ?: appContext.getString(R.string.coach_error),
            Toast.LENGTH_SHORT
        ).show()
    }

    LaunchedEffect(Unit) {
        if (home != null) return@LaunchedEffect
        try {
            home = api.getHome(clientId)
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            // Fallback strings are used when the home payload is unavailable.
        }
    }

    // Reload the saved conversation when coming back to the tab.
    LaunchedEffect(conversationId) {
        val id = conversationId ?: return@LaunchedEffect
        if (messages.isNotEmpty()) return@LaunchedEffect
        loadingConversation = true
        try {
            messages.addAll(api.getConversation(clientId, id).messages)
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            toast(e.message)
        } finally {
            loadingConversation = false
        }
    }

    LaunchedEffect(messages.size, sending) {
        val count = messages.size + if (sending) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    fun send(text: String, suggestion: CoachSuggestion? = null) {
        val message = text.trim()
        if (message.isEmpty() || sending) return
        input = ""
        sending = true
        messages.add(CoachMessage(PendingUserId, isUser = true, content = suggestion?.label ?: message, feedback = null, refused = false))
        // Every message tells the coach who it's talking to (goal, limitations, plan), so older
        // and long conversations get it too.
        val profileSummary = coachProfileSummary(context)
        // Store scope, not the screen's: the reply still arrives if the user leaves the tab.
        val generation = ++CoachSessionStore.sendGeneration
        CoachSessionStore.sendJob = CoachSessionStore.scope.launch {
            try {
                val result = api.chat(clientId, message, conversationId, suggestion?.id, profileSummary)
                conversationId = result.conversationId
                messages.removeAll { it.id == PendingUserId }
                messages.add(result.userMessage)
                messages.add(result.assistantMessage)
            } catch (e: Exception) {
                e.rethrowIfCancellation()
                messages.removeAll { it.id == PendingUserId }
                input = message
                toast(e.message)
            } finally {
                if (CoachSessionStore.sendGeneration == generation) {
                    sending = false
                    CoachSessionStore.sendJob = null
                }
            }
        }
    }

    fun replace(updated: CoachMessage) {
        val index = messages.indexOfFirst { it.id == updated.id }
        if (index >= 0) messages[index] = updated
    }

    fun regenerate(message: CoachMessage) {
        if (busyMessageId != null) return
        busyMessageId = message.id
        tts.stop()
        scope.launch {
            try {
                val updated = api.regenerate(clientId, message.id)
                val index = messages.indexOfFirst { it.id == message.id }
                if (index >= 0) messages[index] = updated
            } catch (e: Exception) {
                e.rethrowIfCancellation()
                toast(e.message)
            } finally {
                busyMessageId = null
            }
        }
    }

    fun feedback(message: CoachMessage, value: CoachFeedback) {
        if (message.feedback == value) return
        val previous = message
        replace(message.copy(feedback = value))
        scope.launch {
            try {
                replace(api.sendFeedback(clientId, message.id, value))
            } catch (e: Exception) {
                e.rethrowIfCancellation()
                replace(previous)
                toast(e.message)
            }
        }
    }

    fun shareConversation() {
        val id = conversationId ?: return
        scope.launch {
            try {
                shareCoachConversation(context, api, clientId, id)
            } catch (e: Exception) {
                e.rethrowIfCancellation()
                toast(e.message)
            }
        }
    }

    /** Drops a reply still on its way, so it can't land in the chat opened next. */
    fun cancelPendingSend() {
        CoachSessionStore.sendGeneration++
        CoachSessionStore.sendJob?.cancel()
        CoachSessionStore.sendJob = null
        sending = false
    }

    fun startNewChat() {
        tts.stop()
        cancelPendingSend()
        conversationId = null
        messages.clear()
        input = ""
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            .orEmpty()
        if (spoken.isNotBlank()) {
            input = if (input.isBlank()) spoken else "${input.trimEnd()} $spoken"
        }
    }

    fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.coach_speak_now))
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            toast(context.getString(R.string.coach_voice_unavailable))
        }
    }

    if (showHistory) {
        CoachHistoryScreen(
            api = api,
            clientId = clientId,
            activeConversationId = conversationId,
            onBack = { showHistory = false },
            onOpen = { id ->
                showHistory = false
                if (id != conversationId) {
                    tts.stop()
                    cancelPendingSend()
                    messages.clear()
                    conversationId = id
                }
            },
            onDeletedActive = { startNewChat() },
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MealScreenGradient)
            .imePadding()
    ) {
        CoachHeader(
            showNewChat = messages.isNotEmpty(),
            showShare = conversationId != null,
            onShare = ::shareConversation,
            onNewChat = ::startNewChat,
            onHistory = { showHistory = true }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                loadingConversation -> CircularProgressIndicator(
                    color = CoachAccent,
                    modifier = Modifier.align(Alignment.Center)
                )

                messages.isEmpty() -> CoachWelcome(
                    home = home,
                    enabled = !sending,
                    onSuggestion = { send(it.prompt, it) }
                )

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    items(messages, key = { "${it.id}-${it.isUser}" }) { message ->
                        if (message.isUser) {
                            UserBubble(message.content)
                        } else {
                            CoachBubble(
                                message = message,
                                busy = busyMessageId == message.id,
                                speaking = tts.speakingId == message.id,
                                onRegenerate = { regenerate(message) },
                                onFeedback = { feedback(message, it) },
                                onCopy = {
                                    copyToClipboard(context, message.content)
                                    toast(context.getString(R.string.coach_copied))
                                },
                                onSpeak = {
                                    if (tts.speakingId == message.id) tts.stop()
                                    else if (!tts.speak(message.id, plainText(message.content))) {
                                        toast(context.getString(R.string.coach_tts_unavailable))
                                    }
                                }
                            )
                        }
                    }
                    if (sending) {
                        item(key = "typing") { TypingBubble() }
                    }
                }
            }
        }

        CoachInputBar(
            value = input,
            onValueChange = { input = it },
            placeholder = home?.inputPlaceholder ?: stringResource(R.string.coach_input_hint),
            sending = sending,
            onMic = ::startVoiceInput,
            onSend = { send(input) }
        )
    }
}

@Composable
private fun CoachHeader(
    showNewChat: Boolean,
    showShare: Boolean,
    onShare: () -> Unit,
    onNewChat: () -> Unit,
    onHistory: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.ai_fitness_icon),
            contentDescription = null,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.nav_ai_coach_title),
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = AssessmentTitleColor,
            modifier = Modifier.weight(1f)
        )
        if (showShare) {
            HeaderIcon(R.drawable.ic_share, stringResource(R.string.coach_share), onShare)
        }
        if (showNewChat) {
            HeaderIcon(R.drawable.ic_add_chat, stringResource(R.string.coach_new_chat), onNewChat)
        }
        HeaderIcon(R.drawable.ic_history, stringResource(R.string.coach_history), onHistory)
    }
}

@Composable
private fun HeaderIcon(iconRes: Int, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = description,
            tint = AssessmentTitleColor,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun CoachWelcome(
    home: CoachHome?,
    enabled: Boolean,
    onSuggestion: (CoachSuggestion) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Image(
            painter = painterResource(R.drawable.ai_chat_boat),
            contentDescription = null,
            modifier = Modifier.size(180.dp)
        )
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(GreetingBg)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sparkle),
                contentDescription = null,
                tint = CoachAccent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = home?.greeting ?: stringResource(R.string.coach_greeting),
                fontFamily = SourceSansPro,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = Color(0xFF3F3F46)
            )
        }
        val suggestions = home?.suggestions.orEmpty()
        if (suggestions.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .padding(vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sparkle),
                        contentDescription = null,
                        tint = CoachAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = home?.suggestionsTitle?.ifBlank { null }
                            ?: stringResource(R.string.coach_suggestions_title),
                        fontFamily = SourceSansPro,
                        fontSize = 16.sp,
                        color = Color(0xFF3F3F46)
                    )
                }
                Spacer(Modifier.height(14.dp))
                // Two rows that scroll horizontally together, as in the design.
                val rows = suggestions.withIndex().groupBy({ it.index % 2 }, { it.value })
                Column(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rows.values.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { suggestion ->
                                SuggestionChip(
                                    label = suggestion.label,
                                    enabled = enabled,
                                    onClick = { onSuggestion(suggestion) }
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SuggestionChip(label: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .border(1.dp, CoachAccent, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontSize = 14.sp,
            color = Color(0xFF3F3F46),
            maxLines = 1
        )
    }
}

@Composable
private fun UserBubble(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd
    ) {
        Box(modifier = Modifier.widthIn(max = 260.dp)) {
            Text(
                text = text,
                fontFamily = SourceSansPro,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                color = Color.White,
                modifier = Modifier
                    .padding(top = 18.dp)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp))
                    .background(CoachAccent)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            )
            Image(
                painter = painterResource(R.drawable.ai_chat_boat),
                contentDescription = null,
                modifier = Modifier
                    .size(36.dp)
                    .offset(x = (-8).dp)
            )
        }
    }
}

@Composable
private fun CoachBubble(
    message: CoachMessage,
    busy: Boolean,
    speaking: Boolean,
    onRegenerate: () -> Unit,
    onFeedback: (CoachFeedback) -> Unit,
    onCopy: () -> Unit,
    onSpeak: () -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth(0.82f)) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(CoachBubbleBg)
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)
        ) {
            if (busy) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    CircularProgressIndicator(
                        color = CoachAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Text(
                    text = formatCoachText(message.content),
                    fontFamily = SourceSansPro,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    color = AssessmentTitleColor
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BubbleAction(R.drawable.ic_refresh, R.string.coach_regenerate, enabled = !busy, onClick = onRegenerate)
                BubbleAction(
                    iconRes = if (message.feedback == CoachFeedback.Up) R.drawable.ic_thumb_up_filled else R.drawable.ic_thumb_up_outline,
                    descriptionRes = R.string.coach_like,
                    onClick = { onFeedback(CoachFeedback.Up) }
                )
                BubbleAction(
                    iconRes = if (message.feedback == CoachFeedback.Down) R.drawable.ic_thumb_up_filled else R.drawable.ic_thumb_up_outline,
                    descriptionRes = R.string.coach_dislike,
                    rotation = 180f,
                    onClick = { onFeedback(CoachFeedback.Down) }
                )
                BubbleAction(R.drawable.ic_copy, R.string.coach_copy, onClick = onCopy)
                BubbleAction(
                    iconRes = if (speaking) R.drawable.ic_stop else R.drawable.ic_speaker,
                    descriptionRes = R.string.coach_read_aloud,
                    onClick = onSpeak
                )
            }
        }
    }
}

@Composable
private fun BubbleAction(
    iconRes: Int,
    descriptionRes: Int,
    onClick: () -> Unit,
    enabled: Boolean = true,
    rotation: Float = 0f
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = stringResource(descriptionRes),
            tint = CoachAccent,
            modifier = Modifier
                .size(20.dp)
                .rotate(rotation)
        )
    }
}

@Composable
private fun TypingBubble() {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(CoachBubbleBg)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            color = CoachAccent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.coach_typing),
            fontFamily = SourceSansPro,
            fontSize = 15.sp,
            color = Color(0xFF52525B)
        )
    }
}

@Composable
private fun CoachInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    sending: Boolean,
    onMic: () -> Unit,
    onSend: () -> Unit
) {
    val canSend = value.isNotBlank() && !sending
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val pill = RoundedCornerShape(24.dp)
        Row(
            modifier = Modifier
                .weight(1f)
                .shadow(8.dp, pill, ambientColor = Color(0x1A000000), spotColor = Color(0x1A000000))
                .clip(pill)
                .background(Color.White)
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val style = TextStyle(fontFamily = SourceSansPro, fontSize = 15.sp, color = AssessmentTitleColor)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = style,
                maxLines = 4,
                cursorBrush = SolidColor(CoachAccent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 14.dp),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = style.copy(color = HintColor),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                }
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !sending, onClick = onMic),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mic),
                    contentDescription = stringResource(R.string.coach_voice_input),
                    tint = CoachAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(if (canSend) CoachAccent else CoachAccent.copy(alpha = 0.5f))
                .clickable(enabled = canSend, onClick = onSend),
            contentAlignment = Alignment.Center
        ) {
            if (sending) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_send),
                    contentDescription = stringResource(R.string.coach_send),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun CoachHistoryScreen(
    api: CoachApi,
    clientId: String,
    activeConversationId: Int?,
    onBack: () -> Unit,
    onOpen: (Int) -> Unit,
    onDeletedActive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<CoachConversationSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var pendingDelete by remember { mutableStateOf<CoachConversationSummary?>(null) }

    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        try {
            items = api.listConversations(clientId)
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            Toast.makeText(context, e.message ?: context.getString(R.string.coach_error), Toast.LENGTH_SHORT).show()
        } finally {
            loading = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MealScreenGradient)
            .padding(top = 10.dp)
    ) {
        Box(Modifier.padding(horizontal = 20.dp)) {
            MealHeader(title = stringResource(R.string.coach_history), onBack = onBack)
        }
        when {
            loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CoachAccent)
            }

            items.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.coach_history_empty),
                    fontFamily = SourceSansPro,
                    fontSize = 15.sp,
                    color = HintColor
                )
            }

            else -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    RecentChatCard(
                        item = item,
                        active = item.id == activeConversationId,
                        onOpen = { onOpen(item.id) },
                        onShare = {
                            scope.launch {
                                try {
                                    shareCoachConversation(context, api, clientId, item.id)
                                } catch (e: Exception) {
                                    e.rethrowIfCancellation()
                                    Toast.makeText(context, e.message ?: context.getString(R.string.coach_error), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onDelete = { pendingDelete = item }
                    )
                }
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = Color.White,
            // The theme's onSurface is white, which would hide the text on a white dialog.
            titleContentColor = AssessmentTitleColor,
            textContentColor = AssessmentTitleColor,
            title = { Text(stringResource(R.string.coach_delete_chat), fontFamily = SourceSansPro, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.coach_delete_chat_confirm), fontFamily = SourceSansPro) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        try {
                            api.deleteConversation(clientId, item.id)
                            items = items.filterNot { it.id == item.id }
                            if (item.id == activeConversationId) onDeletedActive()
                        } catch (e: Exception) {
                            e.rethrowIfCancellation()
                            Toast.makeText(context, e.message ?: context.getString(R.string.coach_error), Toast.LENGTH_SHORT).show()
                        }
                    }
                }) {
                    Text(stringResource(R.string.delete), color = Color(0xFFEB5757), fontFamily = SourceSansPro)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.cancel), color = AssessmentTitleColor, fontFamily = SourceSansPro)
                }
            }
        )
    }
}

/** One conversation in Recent Chat: title, first line of the reply, and a ⋮ menu. */
@Composable
private fun RecentChatCard(
    item: CoachConversationSummary,
    active: Boolean,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x14000000))
            .clip(shape)
            .background(Color.White)
            .then(if (active) Modifier.border(1.dp, CoachAccent, shape) else Modifier)
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, top = 16.dp, bottom = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                color = AssessmentTitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            item.preview?.let {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = it,
                    fontFamily = SourceSansPro,
                    fontSize = 12.sp,
                    color = HintColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable { menuOpen = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_more_vert),
                    contentDescription = stringResource(R.string.coach_chat_options),
                    tint = AssessmentTitleColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = CoachAccent,
                shape = RoundedCornerShape(12.dp)
            ) {
                ChatMenuItem(R.drawable.ic_eye, stringResource(R.string.coach_preview)) {
                    menuOpen = false
                    onOpen()
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 10.dp))
                ChatMenuItem(R.drawable.ic_share, stringResource(R.string.coach_share_short)) {
                    menuOpen = false
                    onShare()
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 10.dp))
                ChatMenuItem(R.drawable.ic_trash, stringResource(R.string.delete)) {
                    menuOpen = false
                    onDelete()
                }
            }
        }
    }
}

@Composable
private fun ChatMenuItem(iconRes: Int, label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(label, fontFamily = SourceSansPro, fontSize = 14.sp, color = Color.White)
        },
        leadingIcon = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        },
        onClick = onClick,
        modifier = Modifier.height(40.dp)
    )
}

/** Loads the whole conversation and opens the system share sheet with it as text. */
private suspend fun shareCoachConversation(context: Context, api: CoachApi, clientId: String, id: Int) {
    val conversation = api.getConversation(clientId, id)
    val text = conversation.shareText.ifBlank {
        conversation.messages.joinToString("\n\n") {
            (if (it.isUser) "Me: " else "Coach: ") + plainText(it.content)
        }
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, conversation.title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.coach_share)))
}

/** Minimal markdown: **bold**, leading "#" headings and "* " / "- " bullets. */
private fun formatCoachText(raw: String): AnnotatedString = buildAnnotatedString {
    raw.trim().lines().forEachIndexed { index, original ->
        if (index > 0) append("\n")
        var line = original
        val heading = line.trimStart().startsWith("#")
        line = line.trimStart().trimStart('#').trimStart().let { if (heading) it else original }
        line = line.replace(Regex("^(\\s*)[*-] "), "$1• ")
        val parts = line.split("**")
        parts.forEachIndexed { i, part ->
            if (i % 2 == 1 || heading) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) }
            } else {
                append(part)
            }
        }
    }
}

private val MarkdownHeading = Regex("(?m)^\\s*#+\\s*")
private val MarkdownBullet = Regex("(?m)^\\s*[*-] ")

private fun plainText(raw: String): String =
    raw.replace("**", "").replace(MarkdownHeading, "").replace(MarkdownBullet, "")

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("AI Coach", plainText(text)))
}

/** Text-to-speech wrapper that tracks which message is being read. */
private class CoachSpeaker(context: Context) {
    var speakingId by mutableStateOf<Int?>(null)
        private set
    private var ready = false
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = clear(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = clear(utteranceId)
        })
    }

    private fun clear(utteranceId: String?) {
        mainHandler.post { if (speakingId?.toString() == utteranceId) speakingId = null }
    }

    fun speak(id: Int, text: String): Boolean {
        if (!ready) return false
        tts.language = Locale.getDefault()
        speakingId = id
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id.toString())
        return true
    }

    fun stop() {
        speakingId = null
        if (ready) tts.stop()
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}

@Composable
private fun rememberTextToSpeech(): CoachSpeaker {
    val context = LocalContext.current
    val speaker = remember { CoachSpeaker(context) }
    DisposableEffect(Unit) {
        onDispose { speaker.shutdown() }
    }
    return speaker
}
