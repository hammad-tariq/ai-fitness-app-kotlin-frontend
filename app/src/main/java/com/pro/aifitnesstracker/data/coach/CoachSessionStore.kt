package com.pro.aifitnesstracker.data.coach

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob

/**
 * Holds the open AI Coach chat outside the screen, so the conversation is still there
 * after the user switches tabs or opens another feature. The conversation id is also
 * written to prefs so the chat is reloaded from the server after an app restart.
 *
 * [scope] outlives the screen: a reply that is in flight when the user leaves the tab
 * still lands in [messages].
 */
object CoachSessionStore {
    private const val Prefs = "coach_session_prefs"
    private const val KeyConversationId = "conversation_id"

    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val messages = mutableStateListOf<CoachMessage>()
    var home by mutableStateOf<CoachHome?>(null)
    var input by mutableStateOf("")
    var sending by mutableStateOf(false)

    /** The message being sent, cancelled when the user starts or opens another chat. */
    var sendJob: Job? = null

    /** Bumped for every send and every cancel; a finished send only resets state if it is still the latest. */
    var sendGeneration = 0

    private var loaded = false
    private var conversationIdState by mutableStateOf<Int?>(null)
    private var prefsContext: Context? = null

    /** Reads the saved conversation id once per process. */
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val app = context.applicationContext
        prefsContext = app
        val prefs = app.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        conversationIdState = if (prefs.contains(KeyConversationId)) prefs.getInt(KeyConversationId, 0) else null
    }

    var conversationId: Int?
        get() = conversationIdState
        set(value) {
            conversationIdState = value
            val prefs = prefsContext?.getSharedPreferences(Prefs, Context.MODE_PRIVATE) ?: return
            prefs.edit().apply {
                if (value == null) remove(KeyConversationId) else putInt(KeyConversationId, value)
            }.apply()
        }
}
