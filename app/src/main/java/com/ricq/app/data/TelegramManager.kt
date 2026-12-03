package com.ricq.app.data

import android.content.Context
import io.github.tdlibandroid.ktx.TdClient
import io.github.tdlibandroid.ktx.TdException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import java.io.File

enum class TgStatus {
    NotConfigured,
    Starting,
    WaitPhone,
    WaitCode,
    WaitPassword,
    Ready,
    Error,
}

data class TgChat(
    val id: Long,
    val title: String,
    val preview: String,
    val date: Int,
    val unread: Int,
    val photoModel: String?,
)

data class TgMessage(
    val id: Long,
    val text: String,
    val date: Int,
    val outgoing: Boolean,
    val sender: String,
    val kind: String,
    val mediaModel: String? = null,
    val fileName: String? = null,
    val mime: String? = null,
    val duration: Int? = null,
)

class TelegramManager(
    private val context: Context,
    private val prefs: AppPrefs,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var client: TdClient? = null
    private var updatesJob: Job? = null
    private val users = HashMap<Long, TdApi.User>()
    private val chatTitles = HashMap<Long, String>()
    private val downloaded = HashMap<Int, String>()

    private val _status = MutableStateFlow(TgStatus.NotConfigured)
    val status: StateFlow<TgStatus> = _status

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _me = MutableStateFlow("")
    val me: StateFlow<String> = _me

    private val _connection = MutableStateFlow("")
    val connection: StateFlow<String> = _connection

    private fun apiId(): Int =
        prefs.telegramApiId.ifBlank { com.ricq.app.BuildConfig.TELEGRAM_API_ID }
            .trim()
            .toIntOrNull() ?: 0

    private fun apiHash(): String =
        prefs.telegramApiHash.ifBlank { com.ricq.app.BuildConfig.TELEGRAM_API_HASH }.trim()

    fun hasCredentials(): Boolean = apiId() != 0 && apiHash().isNotBlank()

    fun start() {
        if (client != null) return
        if (!hasCredentials()) {
            _status.value = TgStatus.NotConfigured
            return
        }
        _error.value = null
        _status.value = TgStatus.Starting
        try {
            System.loadLibrary("tdjni")
            val dir = File(context.filesDir, "tdlib").apply { mkdirs() }
            val td = TdClient(
                filesDir = dir.absolutePath,
                verbosityLevel = 1,
                apiId = apiId(),
                apiHash = apiHash(),
            )
            client = td
            updatesJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                td.updates.collect { update -> handleUpdate(update) }
            }
            td.init()
        } catch (t: Throwable) {
            _error.value = "TDLib не запустился: ${t.message ?: t.javaClass.simpleName}"
            _status.value = TgStatus.Error
            runCatching { client?.close() }
            client = null
        }
    }

    fun restart() {
        close()
        _status.value = TgStatus.Starting
        start()
    }

    fun clearError() {
        _error.value = null
    }

    fun close() {
        updatesJob?.cancel()
        updatesJob = null
        runCatching { client?.close() }
        client = null
        users.clear()
        chatTitles.clear()
        downloaded.clear()
    }

    private fun handleUpdate(update: TdApi.Update) {
        when (update) {
            is TdApi.UpdateAuthorizationState -> onAuthState(update.authorizationState)
            is TdApi.UpdateConnectionState -> {
                _connection.value = when (update.state) {
                    is TdApi.ConnectionStateReady -> "online"
                    is TdApi.ConnectionStateConnecting -> "соединение…"
                    is TdApi.ConnectionStateUpdating -> "обновление…"
                    is TdApi.ConnectionStateWaitingForNetwork -> "нет сети"
                    else -> ""
                }
            }
            is TdApi.UpdateUser -> users[update.user.id] = update.user
            is TdApi.UpdateNewChat -> chatTitles[update.chat.id] = update.chat.title
            else -> Unit
        }
    }

    private fun onAuthState(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> _status.value = TgStatus.Starting
            is TdApi.AuthorizationStateWaitPhoneNumber -> _status.value = TgStatus.WaitPhone
            is TdApi.AuthorizationStateWaitCode -> _status.value = TgStatus.WaitCode
            is TdApi.AuthorizationStateWaitPassword -> {
                _status.value = TgStatus.WaitPassword
                val hint = state.passwordHint
                if (!hint.isNullOrBlank()) _error.value = "Подсказка: $hint"
            }
            is TdApi.AuthorizationStateReady -> {
                _status.value = TgStatus.Ready
                _error.value = null
                scope.launch { loadMe() }
            }
            is TdApi.AuthorizationStateLoggingOut -> _status.value = TgStatus.Starting
            is TdApi.AuthorizationStateClosed -> {
                if (_status.value != TgStatus.NotConfigured) _status.value = TgStatus.Starting
            }
            else -> Unit
        }
    }

    private suspend fun loadMe() {
        val td = client ?: return
        runCatching { td.send(TdApi.GetMe()) }.getOrNull()?.let { user ->
            val name = listOf(user.firstName, user.lastName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            _me.value = name.ifBlank { "Telegram" }
        }
    }

    suspend fun submitPhone(phone: String): Boolean {
        val td = client ?: return false
        return try {
            val request = TdApi.SetAuthenticationPhoneNumber()
            request.phoneNumber = phone.trim()
            request.settings = TdApi.PhoneNumberAuthenticationSettings().apply {
                authenticationTokens = emptyArray<String>()
            }
            td.send(request)
            true
        } catch (e: Throwable) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun submitCode(code: String): Boolean {
        val td = client ?: return false
        return try {
            td.send(TdApi.CheckAuthenticationCode(code.trim()))
            true
        } catch (e: Throwable) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun submitPassword(password: String): Boolean {
        val td = client ?: return false
        return try {
            td.send(TdApi.CheckAuthenticationPassword(password))
            true
        } catch (e: Throwable) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun logout() {
        val td = client ?: return
        runCatching { td.send(TdApi.LogOut()) }
    }

    suspend fun loadChats(): List<TgChat> {
        val td = client ?: return emptyList()
        return try {
            runCatching { td.send(TdApi.LoadChats(TdApi.ChatListMain(), 80)) }
            val chats = td.send(TdApi.GetChats(TdApi.ChatListMain(), 80))
            chats.chatIds.mapNotNull { id ->
                runCatching { td.send(TdApi.GetChat(id)) }.getOrNull()
            }.map { chat ->
                TgChat(
                    id = chat.id,
                    title = chat.title.ifBlank { "Без названия" },
                    preview = previewOf(chat.lastMessage),
                    date = chat.lastMessage?.date ?: 0,
                    unread = chat.unreadCount,
                    photoModel = chat.photo?.small?.id?.let { "tgfile:$it" },
                )
            }.sortedByDescending { it.date }
        } catch (e: Throwable) {
            _error.value = tgError(e)
            emptyList()
        }
    }

    suspend fun loadMessages(chatId: Long): List<TgMessage> {
        val td = client ?: return emptyList()
        return try {
            val history = td.send(TdApi.GetChatHistory(chatId, 0, 0, 60, false))
            history.messages.mapNotNull { toTgMessage(td, it) }.reversed()
        } catch (e: Throwable) {
            _error.value = tgError(e)
            emptyList()
        }
    }

    suspend fun sendText(chatId: Long, text: String): Boolean {
        val td = client ?: return false
        if (text.isBlank()) return false
        return try {
            val content = TdApi.InputMessageText()
            content.text = TdApi.FormattedText(text, emptyArray())
            content.clearDraft = true
            val request = TdApi.SendMessage()
            request.chatId = chatId
            request.inputMessageContent = content
            td.send(request)
            true
        } catch (e: Throwable) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun sendFile(
        chatId: Long,
        file: File,
        mime: String,
        caption: String = "",
        duration: Int = 0,
    ): Boolean {
        val td = client ?: return false
        return try {
            val content: TdApi.InputMessageContent = when {
                mime.startsWith("image/") -> {
                    val photo = TdApi.InputPhoto()
                    photo.photo = TdApi.InputFileLocal(file.absolutePath)
                    photo.thumbnail = null
                    photo.video = null
                    photo.addedStickerFileIds = LongArray(0)
                    photo.width = 0
                    photo.height = 0
                    TdApi.InputMessagePhoto().apply {
                        this.photo = photo
                        this.caption = TdApi.FormattedText(caption, emptyArray())
                        showCaptionAboveMedia = false
                        selfDestructType = null
                        hasSpoiler = false
                    }
                }
                mime.startsWith("video/") -> {
                    val video = TdApi.InputVideo()
                    video.video = TdApi.InputFileLocal(file.absolutePath)
                    video.thumbnail = null
                    video.cover = null
                    video.startTimestamp = 0
                    video.addedStickerFileIds = LongArray(0)
                    video.duration = 0
                    video.width = 0
                    video.height = 0
                    video.supportsStreaming = false
                    TdApi.InputMessageVideo().apply {
                        this.video = video
                        this.caption = TdApi.FormattedText(caption, emptyArray())
                        showCaptionAboveMedia = false
                        selfDestructType = null
                        hasSpoiler = false
                    }
                }
                mime.startsWith("audio/") -> {
                    val audio = TdApi.InputAudio()
                    audio.audio = TdApi.InputFileLocal(file.absolutePath)
                    audio.albumCoverThumbnail = null
                    audio.duration = duration
                    audio.title = file.name
                    audio.performer = ""
                    TdApi.InputMessageAudio().apply {
                        this.audio = audio
                        this.caption = TdApi.FormattedText(caption, emptyArray())
                    }
                }
                else -> {
                    val document = TdApi.InputDocument()
                    document.document = TdApi.InputFileLocal(file.absolutePath)
                    document.thumbnail = null
                    document.disableContentTypeDetection = false
                    TdApi.InputMessageDocument().apply {
                        this.document = document
                        this.caption = TdApi.FormattedText(caption, emptyArray())
                    }
                }
            }
            val request = TdApi.SendMessage()
            request.chatId = chatId
            request.inputMessageContent = content
            td.send(request)
            true
        } catch (e: Throwable) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun localFile(fileId: Int): String? {
        downloaded[fileId]?.let { path -> if (File(path).exists()) return path }
        val td = client ?: return null
        runCatching { td.send(TdApi.DownloadFile(fileId, 1, 0, 0, false)) }
        repeat(120) {
            val file = runCatching { td.send(TdApi.GetFile(fileId)) }.getOrNull() ?: return null
            val local = file.local
            if (local.isDownloadingCompleted && local.path.isNotBlank()) {
                downloaded[fileId] = local.path
                return local.path
            }
            delay(250)
        }
        return null
    }

    private suspend fun toTgMessage(td: TdClient, message: TdApi.Message): TgMessage? {
        val base = TgMessage(
            id = message.id,
            text = "",
            date = message.date,
            outgoing = message.isOutgoing,
            sender = senderName(td, message.senderId),
            kind = "text",
        )
        return when (val content = message.content) {
            is TdApi.MessageText -> base.copy(text = content.text.text)
            is TdApi.MessagePhoto -> {
                val photo = content.photo.sizes.maxByOrNull {
                    it.width.toLong() * it.height.toLong()
                }?.photo
                base.copy(
                    text = content.caption?.text.orEmpty(),
                    kind = "photo",
                    mediaModel = photo?.id?.let { "tgfile:$it" },
                    fileName = "photo.jpg",
                    mime = "image/jpeg",
                )
            }
            is TdApi.MessageVideo -> base.copy(
                text = content.caption?.text.orEmpty(),
                kind = "video",
                mediaModel = "tgfile:${content.video.video.id}",
                fileName = content.video.fileName,
                mime = content.video.mimeType,
                duration = content.video.duration,
            )
            is TdApi.MessageVoiceNote -> base.copy(
                text = content.caption?.text.orEmpty(),
                kind = "voice",
                mediaModel = "tgfile:${content.voiceNote.voice.id}",
                fileName = "voice.m4a",
                mime = content.voiceNote.mimeType,
                duration = content.voiceNote.duration,
            )
            is TdApi.MessageAudio -> base.copy(
                text = content.caption?.text.orEmpty(),
                kind = "audio",
                mediaModel = "tgfile:${content.audio.audio.id}",
                fileName = content.audio.fileName,
                mime = content.audio.mimeType,
                duration = content.audio.duration,
            )
            is TdApi.MessageDocument -> base.copy(
                text = content.caption?.text.orEmpty(),
                kind = "file",
                mediaModel = "tgfile:${content.document.document.id}",
                fileName = content.document.fileName,
                mime = content.document.mimeType,
            )
            is TdApi.MessageAnimation -> base.copy(text = "GIF", kind = "file")
            is TdApi.MessageSticker -> base.copy(text = "Стикер", kind = "sticker")
            else -> base.copy(text = "[сообщение]")
        }
    }

    private suspend fun senderName(td: TdClient, sender: TdApi.MessageSender): String {
        return when (sender) {
            is TdApi.MessageSenderUser -> userName(td, sender.userId)
            is TdApi.MessageSenderChat -> chatName(td, sender.chatId)
            else -> ""
        }
    }

    private suspend fun userName(td: TdClient, userId: Long): String {
        users[userId]?.let { return fullName(it) }
        val user = runCatching { td.send(TdApi.GetUser(userId)) }.getOrNull() ?: return "Пользователь"
        users[userId] = user
        return fullName(user)
    }

    private fun fullName(user: TdApi.User): String {
        val name = listOf(user.firstName, user.lastName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return name.ifBlank { "Пользователь" }
    }

    private suspend fun chatName(td: TdClient, chatId: Long): String {
        chatTitles[chatId]?.let { return it }
        val chat = runCatching { td.send(TdApi.GetChat(chatId)) }.getOrNull() ?: return "Чат"
        chatTitles[chatId] = chat.title
        return chat.title
    }

    private fun previewOf(message: TdApi.Message?): String {
        if (message == null) return ""
        return when (val content = message.content) {
            is TdApi.MessageText -> content.text.text
            is TdApi.MessagePhoto -> content.caption?.text?.ifBlank { "📷 Фото" } ?: "📷 Фото"
            is TdApi.MessageVideo -> "🎬 Видео"
            is TdApi.MessageVoiceNote -> "🎤 Голосовое"
            is TdApi.MessageAudio -> "🎵 Аудио"
            is TdApi.MessageDocument -> content.document.fileName.ifBlank { "📎 Файл" }
            is TdApi.MessageSticker -> "🌸 Стикер"
            is TdApi.MessageAnimation -> "🎞 GIF"
            else -> "Сообщение"
        }
    }

    private fun tgError(error: Throwable): String {
        if (error is TdException) {
            val message = error.message
            return when {
                message.startsWith("FLOOD_WAIT_") -> {
                    val seconds = message.removePrefix("FLOOD_WAIT_").trim().toLongOrNull() ?: 0
                    "Слишком много попыток. Подождите $seconds сек."
                }
                message.contains("PHONE_NUMBER_INVALID") -> "Неверный номер телефона. Укажите в формате +7…"
                message.contains("PHONE_CODE_INVALID") -> "Неверный код из Telegram."
                message.contains("PHONE_CODE_EXPIRED") -> "Код устарел. Запросите новый."
                message.contains("PASSWORD_HASH_INVALID") -> "Неверный пароль Telegram."
                message.contains("PHONE_NUMBER_BANNED") -> "Этот номер заблокирован в Telegram."
                else -> "Telegram: $message"
            }
        }
        return error.message ?: "Ошибка Telegram"
    }
}
