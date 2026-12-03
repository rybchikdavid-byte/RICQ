package com.ricq.app

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ricq.app.data.Account
import com.ricq.app.data.AppConfig
import com.ricq.app.data.AppPrefs
import com.ricq.app.data.AudioRecorder
import com.ricq.app.data.ChatTarget
import com.ricq.app.data.MediaTools
import com.ricq.app.data.RicqApi
import com.ricq.app.data.RicqException
import com.ricq.app.data.SoundPlayer
import com.ricq.app.data.SupabaseApi
import com.ricq.app.data.TelegramManager
import com.ricq.app.data.userMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed interface Screen {
    data object Loading : Screen
    data object Setup : Screen
    data object Auth : Screen
    data object Home : Screen
    data class Chat(val target: ChatTarget) : Screen
    data class TelegramChat(val id: Long, val title: String) : Screen
}

class AppController(val app: Application) {
    val prefs = AppPrefs(app)
    val sounds = SoundPlayer(app)
    val recorder = AudioRecorder(app)
    val telegram = TelegramManager(app, prefs)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()

    var config by mutableStateOf(
        AppConfig(
            supabaseUrl = prefs.supabaseUrl.ifBlank { BuildConfig.SUPABASE_URL },
            supabaseKey = prefs.supabaseKey.ifBlank { BuildConfig.SUPABASE_ANON_KEY },
            telegramApiId = prefs.telegramApiId.ifBlank { BuildConfig.TELEGRAM_API_ID },
            telegramApiHash = prefs.telegramApiHash.ifBlank { BuildConfig.TELEGRAM_API_HASH },
            gatewayUrl = prefs.gatewayUrl,
            gatewayToken = prefs.gatewayToken,
        ),
    )

    var screen by mutableStateOf<Screen>(Screen.Loading)
    var account by mutableStateOf<Account?>(null)
    var token by mutableStateOf<String?>(prefs.token)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var bootstrapError by mutableStateOf<String?>(null)

    val api: SupabaseApi
        get() = SupabaseApi(config.supabaseUrl, config.supabaseKey, http)

    val ricq: RicqApi?
        get() = token?.let { RicqApi(api, it) }

    suspend fun bootstrap() {
        screen = Screen.Loading
        error = null
        if (config.supabaseUrl.isBlank() || config.supabaseKey.isBlank()) {
            screen = Screen.Setup
            return
        }
        val saved = prefs.token
        if (saved.isNullOrBlank()) {
            screen = Screen.Auth
            return
        }
        try {
            val me = api.me(saved)
            token = saved
            account = me
            prefs.cachedAccount = me
            screen = Screen.Home
        } catch (e: Exception) {
            if (e is RicqException && e.code == "auth_failed") {
                token = null
                prefs.token = null
                screen = Screen.Auth
                error = userMessage(e)
                return
            }
            val cached = prefs.cachedAccount
            if (cached != null) {
                token = saved
                account = cached
                bootstrapError = userMessage(e)
                screen = Screen.Home
            } else {
                token = null
                prefs.token = null
                error = userMessage(e)
                screen = Screen.Auth
            }
        }
    }

    fun saveConfig(
        url: String,
        key: String,
        telegramId: String,
        telegramHash: String,
        gatewayUrl: String = config.gatewayUrl,
        gatewayToken: String = config.gatewayToken,
    ): Boolean {
        val cleanUrl = url.trim().trimEnd('/')
        val cleanKey = key.trim()
        if (cleanUrl.isBlank() || cleanKey.isBlank()) {
            error = "Нужны Supabase URL и anon key."
            return false
        }
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            error = "Supabase URL должен начинаться с https://"
            return false
        }
        prefs.supabaseUrl = cleanUrl
        prefs.supabaseKey = cleanKey
        prefs.telegramApiId = telegramId.trim()
        prefs.telegramApiHash = telegramHash.trim()
        prefs.gatewayUrl = gatewayUrl.trim().trimEnd('/')
        prefs.gatewayToken = gatewayToken.trim()
        config = AppConfig(
            supabaseUrl = cleanUrl,
            supabaseKey = cleanKey,
            telegramApiId = telegramId.trim(),
            telegramApiHash = telegramHash.trim(),
            gatewayUrl = gatewayUrl.trim().trimEnd('/'),
            gatewayToken = gatewayToken.trim(),
        )
        error = null
        if (telegram.hasCredentials()) telegram.restart()
        screen = Screen.Auth
        return true
    }

    fun saveTelegramCredentials(id: String, hash: String): Boolean {
        if (id.trim().toIntOrNull() == null || hash.trim().isBlank()) {
            error = "Нужны Telegram API_ID и API_HASH с my.telegram.org."
            return false
        }
        prefs.telegramApiId = id.trim()
        prefs.telegramApiHash = hash.trim()
        config = config.copy(telegramApiId = id.trim(), telegramApiHash = hash.trim())
        error = null
        telegram.restart()
        return true
    }

    suspend fun register(nick: String, password: String, avatarUri: Uri?): Boolean {
        busy = true
        error = null
        return try {
            val supabase = api
            var avatarUrl: String? = null
            if (avatarUri != null) {
                val bytes = MediaTools.avatarBytes(app, avatarUri)
                    ?: throw RicqException("avatar", "Не удалось прочитать аватар. Выберите другое фото.")
                avatarUrl = supabase.upload(
                    "avatars",
                    "avatar_${UUID.randomUUID()}.jpg",
                    bytes,
                    "image/jpeg",
                )
            }
            val result = RicqApi.register(supabase, nick.trim(), password, avatarUrl)
            token = result.token
            prefs.token = result.token
            account = result.account
            prefs.cachedAccount = result.account
            screen = Screen.Home
            sounds.play("welcome")
            true
        } catch (e: Exception) {
            error = userMessage(e)
            false
        } finally {
            busy = false
        }
    }

    suspend fun login(nick: String, password: String): Boolean {
        busy = true
        error = null
        return try {
            val result = RicqApi.login(api, nick.trim(), password)
            token = result.token
            prefs.token = result.token
            account = result.account
            prefs.cachedAccount = result.account
            screen = Screen.Home
            sounds.play("welcome")
            true
        } catch (e: Exception) {
            error = userMessage(e)
            false
        } finally {
            busy = false
        }
    }

    suspend fun openDirect(uin: Long): Boolean {
        val api = ricq ?: return false
        return try {
            val result = api.openDirect(uin)
            openChat(
                ChatTarget(
                    id = result.chatId,
                    title = result.peer.nick,
                    avatarUrl = result.peer.avatarUrl,
                    uin = result.peer.uin,
                ),
            )
            true
        } catch (e: Exception) {
            error = userMessage(e)
            false
        }
    }

    fun openChat(target: ChatTarget) {
        prefs.lastChatId = target.id
        screen = Screen.Chat(target)
    }

    suspend fun updateAvatar(uri: Uri): Boolean {
        val api = ricq ?: return false
        busy = true
        error = null
        return try {
            val bytes = MediaTools.avatarBytes(app, uri)
                ?: throw RicqException("avatar", "Не удалось прочитать фото.")
            val url = api.upload(
                "avatars",
                "avatar_${UUID.randomUUID()}.jpg",
                bytes,
                "image/jpeg",
            )
            val updated = api.updateProfile(avatarUrl = url)
            account = updated
            prefs.cachedAccount = updated
            true
        } catch (e: Exception) {
            error = userMessage(e)
            false
        } finally {
            busy = false
        }
    }

    fun logout() {
        val currentToken = token
        val currentApi = api
        token = null
        account = null
        prefs.token = null
        prefs.cachedAccount = null
        screen = Screen.Auth
        if (currentToken != null) {
            scope.launch { runCatching { RicqApi(currentApi, currentToken).logout() } }
        }
    }

    fun clearError() {
        error = null
    }

    fun startTelegram() {
        telegram.start()
    }

    fun setTelegramChat(id: Long, title: String) {
        screen = Screen.TelegramChat(id, title)
    }
}
