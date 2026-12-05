package com.ricq.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ricq.app.data.AppPrefs
import com.ricq.app.data.AudioRecorder
import com.ricq.app.data.SoundPlayer
import com.ricq.app.data.TelegramManager
import com.ricq.app.data.TgChatItem
import com.ricq.app.data.TgStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Loading : Screen
    data object Setup : Screen
    data object Home : Screen
    data object Settings : Screen
    data class Chat(
        val id: Long,
        val title: String,
        val isGroup: Boolean,
        val photoId: Int?,
    ) : Screen
}

class AppController(val app: Application) {
    val prefs = AppPrefs(app)
    val sounds = SoundPlayer(app)
    val recorder = AudioRecorder(app)
    val telegram = TelegramManager(app, prefs)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var screen by mutableStateOf<Screen>(Screen.Loading)
    var error by mutableStateOf<String?>(null)
    var activeChatId: Long? = null

    var animationsEnabled by mutableStateOf(prefs.animationsEnabled)
        private set
    var motionBlurEnabled by mutableStateOf(prefs.motionBlurEnabled && prefs.animationsEnabled)
        private set

    fun updateAnimationsEnabled(value: Boolean) {
        animationsEnabled = value
        prefs.animationsEnabled = value
        if (!value) updateMotionBlurEnabled(false)
    }

    fun updateMotionBlurEnabled(value: Boolean) {
        val allowed = value && animationsEnabled
        motionBlurEnabled = allowed
        prefs.motionBlurEnabled = allowed
    }

    init {
        scope.launch {
            telegram.status.collect { status ->
                if (status == TgStatus.Ready && prefs.soundEnabled) {
                    sounds.welcome()
                }
            }
        }
        scope.launch {
            telegram.incoming.collect { chatId ->
                if (prefs.soundEnabled && chatId != activeChatId) {
                    sounds.incoming()
                }
            }
        }
    }

    fun bootstrap() {
        if (!telegram.hasCredentials()) {
            screen = Screen.Setup
            return
        }
        telegram.start()
        screen = Screen.Home
    }

    fun saveCredentials(rawId: String, rawHash: String): Boolean {
        val id = rawId.filter { it.isDigit() }.trim()
        val hash = rawHash.trim()
        if (id.toIntOrNull() == null) {
            error = "API_ID — это число из my.telegram.org."
            return false
        }
        if (hash.isBlank()) {
            error = "Вставьте API_HASH с my.telegram.org."
            return false
        }
        val changed = id != telegram.apiId().toString() || hash != telegram.apiHash()
        prefs.apiId = id
        prefs.apiHash = hash
        error = null
        screen = Screen.Loading
        telegram.close()
        scope.launch {
            delay(700)
            if (changed) telegram.clearData()
            telegram.start()
            withContext(Dispatchers.Main) {
                screen = Screen.Home
            }
        }
        return true
    }

    fun restartTelegram() {
        scope.launch {
            telegram.close()
            delay(700)
            telegram.start()
        }
    }

    fun openChat(item: TgChatItem) {
        prefs.lastChatId = item.id
        screen = Screen.Chat(
            id = item.id,
            title = item.title,
            isGroup = item.isGroup,
            photoId = item.photoId,
        )
    }

    fun openChat(id: Long, title: String, isGroup: Boolean, photoId: Int?) {
        prefs.lastChatId = id
        screen = Screen.Chat(id, title, isGroup, photoId)
    }

    fun leaveChat() {
        activeChatId = null
        screen = Screen.Home
    }

    fun logout() {
        activeChatId = null
        screen = Screen.Home
        scope.launch {
            telegram.logout()
            delay(2000)
            telegram.close()
            telegram.clearData()
            delay(300)
            telegram.start()
        }
    }
}
