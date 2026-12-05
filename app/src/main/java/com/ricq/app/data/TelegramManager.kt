package com.ricq.app.data

import android.content.Context
import com.ricq.app.BuildConfig
import io.github.tdlibandroid.ktx.TdClient
import io.github.tdlibandroid.ktx.TdException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.concurrent.ConcurrentHashMap

enum class TgStatus {
    NotConfigured,
    Starting,
    WaitPhone,
    WaitCode,
    WaitPassword,
    Ready,
    Error,
}

class TelegramManager(
    private val context: Context,
    private val prefs: AppPrefs,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var client: TdClient? = null
    private var updatesJob: Job? = null
    private var errorsJob: Job? = null

    private val users = ConcurrentHashMap<Long, TdApi.User>()
    private val chatTitles = ConcurrentHashMap<Long, String>()
    private val downloaded = ConcurrentHashMap<Int, String>()

    private val _status = MutableStateFlow(TgStatus.NotConfigured)
    val status: StateFlow<TgStatus> = _status

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _connection = MutableStateFlow("")
    val connection: StateFlow<String> = _connection

    private val _me = MutableStateFlow<TgProfile?>(null)
    val me: StateFlow<TgProfile?> = _me

    private val _incoming = MutableSharedFlow<Long>(extraBufferCapacity = 32)
    val incoming: SharedFlow<Long> = _incoming

    private val _callUpdates = MutableSharedFlow<TdApi.Update>(extraBufferCapacity = 64)
    val callUpdates: SharedFlow<TdApi.Update> = _callUpdates

    fun apiId(): Int =
        (prefs.apiId.ifBlank { BuildConfig.TELEGRAM_API_ID })
            .trim()
            .toIntOrNull() ?: 0

    fun apiHash(): String =
        (prefs.apiHash.ifBlank { BuildConfig.TELEGRAM_API_HASH }).trim()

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
            errorsJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                td.errors.collect { throwable ->
                    _error.value = tgError(throwable)
                    if (_status.value == TgStatus.Starting) {
                        _status.value = TgStatus.Error
                    }
                }
            }
            td.init()
        } catch (t: Throwable) {
            _error.value = tgError(t)
            _status.value = TgStatus.Error
            runCatching { client?.close() }
            client = null
            updatesJob?.cancel()
            updatesJob = null
            errorsJob?.cancel()
            errorsJob = null
        }
    }

    fun restart() {
        close()
        _status.value = if (hasCredentials()) TgStatus.Starting else TgStatus.NotConfigured
        start()
    }

    fun clearData() {
        runCatching { File(context.filesDir, "tdlib").deleteRecursively() }
        downloaded.clear()
        users.clear()
        chatTitles.clear()
        _me.value = null
    }

    fun close() {
        updatesJob?.cancel()
        updatesJob = null
        errorsJob?.cancel()
        errorsJob = null
        runCatching { client?.close() }
        client = null
        users.clear()
        chatTitles.clear()
        downloaded.clear()
    }

    fun clearError() {
        _error.value = null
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
            is TdApi.UpdateUser -> {
                users[update.user.id] = update.user
                if (_me.value?.id == update.user.id) {
                    _me.value = toProfile(update.user)
                }
            }
            is TdApi.UpdateNewChat -> chatTitles[update.chat.id] = update.chat.title
            is TdApi.UpdateChatTitle -> chatTitles[update.chatId] = update.title
            is TdApi.UpdateNewMessage -> {
                val message = update.message
                if (!message.isOutgoing) {
                    _incoming.tryEmit(message.chatId)
                }
            }
            is TdApi.UpdateCall,
            is TdApi.UpdateNewCallSignalingData,
            -> _callUpdates.tryEmit(update)
            is TdApi.UpdateFile -> {
                val file = update.file
                if (file.local.isDownloadingCompleted && file.local.path.isNotBlank()) {
                    downloaded[file.id] = file.local.path
                }
            }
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
        try {
            val user = td.send(TdApi.GetMe())
            users[user.id] = user
            _me.value = toProfile(user)
        } catch (_: Exception) {
        }
    }

    suspend fun loadProfile(): TgProfile? {
        val td = client ?: return null
        return try {
            val user = td.send(TdApi.GetMe())
            users[user.id] = user
            toProfile(user).also { _me.value = it }
        } catch (e: Exception) {
            _error.value = tgError(e)
            null
        }
    }

    private fun toProfile(user: TdApi.User): TgProfile {
        val name = listOf(user.firstName, user.lastName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val username = user.usernames?.activeUsernames?.firstOrNull()
        return TgProfile(
            id = user.id,
            name = name.ifBlank { "Telegram" },
            username = username,
            phone = user.phoneNumber.takeIf { it.isNotBlank() },
            photoId = user.profilePhoto?.small?.id,
        )
    }

    suspend fun submitPhone(phone: String): Boolean {
        val td = client ?: return false
        val normalized = phone.trim()
            .replace(" ", "")
            .replace("-", "")
            .replace("(", "")
            .replace(")", "")
        if (normalized.length < 6) {
            _error.value = "Введите номер в формате +7 999 123-45-67."
            return false
        }
        return try {
            val settings = TdApi.PhoneNumberAuthenticationSettings()
            settings.allowFlashCall = false
            settings.allowMissedCall = false
            settings.isCurrentPhoneNumber = false
            settings.hasUnknownPhoneNumber = false
            settings.allowSmsRetrieverApi = false
            settings.authenticationTokens = emptyArray<String>()
            val request = TdApi.SetAuthenticationPhoneNumber()
            request.phoneNumber = normalized
            request.settings = settings
            td.send(request)
            _error.value = null
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun submitCode(code: String): Boolean {
        val td = client ?: return false
        if (code.isBlank()) return false
        return try {
            td.send(TdApi.CheckAuthenticationCode(code.trim()))
            _error.value = null
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun submitPassword(password: String): Boolean {
        val td = client ?: return false
        if (password.isBlank()) return false
        return try {
            td.send(TdApi.CheckAuthenticationPassword(password))
            _error.value = null
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun logout() {
        val td = client ?: return
        runCatching { td.send(TdApi.LogOut()) }
        _me.value = null
        _status.value = TgStatus.Starting
    }

    suspend fun loadChats(): List<TgChatItem> {
        val td = client ?: return emptyList()
        try {
            td.send(TdApi.LoadChats(TdApi.ChatListMain(), 100))
        } catch (_: Exception) {
        }
        val ids = try {
            td.send(TdApi.GetChats(TdApi.ChatListMain(), 100)).chatIds
        } catch (e: TdException) {
            if (e.code != 404) _error.value = tgError(e)
            return emptyList()
        } catch (e: Exception) {
            _error.value = tgError(e)
            return emptyList()
        }
        val result = ArrayList<TgChatItem>(ids.size)
        for (id in ids) {
            try {
                result.add(toChatItem(td.send(TdApi.GetChat(id))))
            } catch (_: Exception) {
            }
        }
        result.sortWith(
            compareByDescending<TgChatItem> { it.isPinned }.thenByDescending { it.date },
        )
        return result
    }

    private fun toChatItem(chat: TdApi.Chat): TgChatItem {
        val supergroup = chat.type as? TdApi.ChatTypeSupergroup
        val isGroup = chat.type is TdApi.ChatTypeBasicGroup || supergroup != null
        val last = chat.lastMessage
        val settings = chat.notificationSettings
        val isMuted = !settings.useDefaultMuteFor && settings.muteFor > 0
        val isPinned = chat.positions?.any { it.isPinned } == true
        return TgChatItem(
            id = chat.id,
            title = chat.title.ifBlank { "Чат" },
            preview = previewOf(last),
            date = last?.date ?: 0,
            unread = chat.unreadCount.coerceAtLeast(0),
            photoId = chat.photo?.small?.id,
            isGroup = isGroup,
            isChannel = supergroup?.isChannel == true,
            isMuted = isMuted,
            isPinned = isPinned,
        )
    }

    suspend fun loadMessages(
        chatId: Long,
        isGroup: Boolean = false,
        limit: Int = 60,
    ): List<TgMessageItem> {
        val td = client ?: return emptyList()
        return try {
            val history = td.send(TdApi.GetChatHistory(chatId, 0, 0, limit, false))
            val list = ArrayList<TgMessageItem>(history.messages.size)
            for (message in history.messages) {
                list.add(toMessage(td, message, isGroup))
            }
            list.reverse()
            list
        } catch (e: Exception) {
            _error.value = tgError(e)
            emptyList()
        }
    }

    private suspend fun toMessage(
        td: TdClient,
        message: TdApi.Message,
        withSender: Boolean,
    ): TgMessageItem {
        val sender = if (withSender) senderName(td, message.senderId) else ""
        val base = TgMessageItem(
            id = message.id,
            chatId = message.chatId,
            text = "",
            date = message.date,
            outgoing = message.isOutgoing,
            sender = sender,
            kind = "text",
            fileId = null,
            fileName = null,
            mime = null,
            duration = 0,
            width = 0,
            height = 0,
        )
        return when (val content = message.content) {
            is TdApi.MessageText -> base.copy(text = content.text.text)
            is TdApi.MessagePhoto -> {
                val size = content.photo.sizes.maxByOrNull {
                    it.width.toLong() * it.height.toLong()
                }
                base.copy(
                    text = content.caption?.text.orEmpty(),
                    kind = "photo",
                    fileId = size?.photo?.id,
                    fileName = "photo_${message.id}.jpg",
                    mime = "image/jpeg",
                    width = size?.width ?: 0,
                    height = size?.height ?: 0,
                )
            }
            is TdApi.MessageVideo -> base.copy(
                text = content.caption?.text.orEmpty(),
                kind = "video",
                fileId = content.video.video.id,
                fileName = content.video.fileName.ifBlank { "video_${message.id}.mp4" },
                mime = content.video.mimeType.ifBlank { "video/mp4" },
                duration = content.video.duration,
                width = content.video.width,
                height = content.video.height,
            )
            is TdApi.MessageVoiceNote -> base.copy(
                text = content.caption?.text.orEmpty(),
                kind = "voice",
                fileId = content.voiceNote.voice.id,
                fileName = "voice_${message.id}.ogg",
                mime = content.voiceNote.mimeType.ifBlank { "audio/ogg" },
                duration = content.voiceNote.duration,
            )
            is TdApi.MessageAudio -> base.copy(
                text = content.caption?.text.orEmpty(),
                kind = "audio",
                fileId = content.audio.audio.id,
                fileName = content.audio.fileName.ifBlank { "audio_${message.id}" },
                mime = content.audio.mimeType.ifBlank { "audio/mpeg" },
                duration = content.audio.duration,
            )
            is TdApi.MessageDocument -> base.copy(
                text = content.caption?.text.orEmpty(),
                kind = "file",
                fileId = content.document.document.id,
                fileName = content.document.fileName.ifBlank { "file_${message.id}" },
                mime = content.document.mimeType.ifBlank { "application/octet-stream" },
            )
            is TdApi.MessageSticker -> {
                val sticker = content.sticker
                val format = when (sticker.format) {
                    is TdApi.StickerFormatTgs -> "tgs"
                    is TdApi.StickerFormatWebm -> "webm"
                    else -> "webp"
                }
                base.copy(
                    kind = "sticker",
                    fileId = sticker.sticker.id,
                    stickerThumbId = sticker.thumbnail?.file?.id,
                    stickerFormat = format,
                    mime = when (format) {
                        "tgs" -> "application/x-tgsticker"
                        "webm" -> "video/webm"
                        else -> "image/webp"
                    },
                    width = sticker.width,
                    height = sticker.height,
                )
            }
            is TdApi.MessageAnimation -> base.copy(text = "GIF", kind = "animation")
            is TdApi.MessageLocation -> base.copy(text = "Геопозиция", kind = "location")
            else -> base.copy(text = "[сообщение]", kind = "other")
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
        users[userId]?.let { user ->
            val name = listOf(user.firstName, user.lastName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            if (name.isNotBlank()) return name
        }
        return try {
            val user = td.send(TdApi.GetUser(userId))
            users[userId] = user
            listOf(user.firstName, user.lastName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { "Пользователь" }
        } catch (_: Exception) {
            ""
        }
    }

    private suspend fun chatName(td: TdClient, chatId: Long): String {
        chatTitles[chatId]?.let { return it }
        return try {
            val chat = td.send(TdApi.GetChat(chatId))
            chatTitles[chatId] = chat.title
            chat.title
        } catch (_: Exception) {
            ""
        }
    }

    private fun previewOf(message: TdApi.Message?): String {
        if (message == null) return ""
        val body = when (val content = message.content) {
            is TdApi.MessageText -> content.text.text
            is TdApi.MessagePhoto -> content.caption?.text?.ifBlank { "Фото" } ?: "Фото"
            is TdApi.MessageVideo -> "Видео"
            is TdApi.MessageVoiceNote -> "Голосовое сообщение"
            is TdApi.MessageAudio -> "Аудио"
            is TdApi.MessageDocument -> content.document.fileName.ifBlank { "Файл" }
            is TdApi.MessageSticker -> "Стикер"
            is TdApi.MessageAnimation -> "GIF"
            is TdApi.MessageLocation -> "Геопозиция"
            else -> "Сообщение"
        }
        return if (message.isOutgoing) "Вы: $body" else body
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
            _error.value = null
            true
        } catch (e: Exception) {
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
        if (!file.exists() || file.length() == 0L) {
            _error.value = "Файл пустой или не создан."
            return false
        }
        return try {
            val input = TdApi.InputFileLocal(file.absolutePath)
            val content: TdApi.InputMessageContent = when {
                mime.startsWith("image/") -> {
                    val photo = TdApi.InputPhoto()
                    photo.photo = input
                    photo.thumbnail = null
                    photo.video = null
                    photo.addedStickerFileIds = IntArray(0)
                    val message = TdApi.InputMessagePhoto()
                    message.photo = photo
                    message.caption = TdApi.FormattedText(caption, emptyArray())
                    message.showCaptionAboveMedia = false
                    message.selfDestructType = null
                    message.hasSpoiler = false
                    message
                }
                mime.startsWith("video/") -> {
                    val video = TdApi.InputVideo()
                    video.video = input
                    video.thumbnail = null
                    video.cover = null
                    video.startTimestamp = 0
                    video.addedStickerFileIds = IntArray(0)
                    video.duration = duration
                    video.width = 0
                    video.height = 0
                    video.supportsStreaming = false
                    val message = TdApi.InputMessageVideo()
                    message.video = video
                    message.caption = TdApi.FormattedText(caption, emptyArray())
                    message.showCaptionAboveMedia = false
                    message.selfDestructType = null
                    message.hasSpoiler = false
                    message
                }
                mime.startsWith("audio/") -> {
                    val audio = TdApi.InputAudio()
                    audio.audio = input
                    audio.albumCoverThumbnail = null
                    audio.duration = duration
                    audio.title = if (file.name.contains("voice_")) {
                        "Голосовое сообщение"
                    } else {
                        file.nameWithoutExtension
                    }
                    audio.performer = ""
                    val message = TdApi.InputMessageAudio()
                    message.audio = audio
                    message.caption = TdApi.FormattedText(caption, emptyArray())
                    message
                }
                else -> {
                    val document = TdApi.InputDocument()
                    document.document = input
                    document.thumbnail = null
                    document.disableContentTypeDetection = false
                    val message = TdApi.InputMessageDocument()
                    message.document = document
                    message.caption = TdApi.FormattedText(caption, emptyArray())
                    message
                }
            }
            val request = TdApi.SendMessage()
            request.chatId = chatId
            request.inputMessageContent = content
            td.send(request)
            _error.value = null
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun markRead(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        val td = client ?: return
        try {
            val request = TdApi.ViewMessages()
            request.chatId = chatId
            request.messageIds = messageIds.toLongArray()
            request.source = TdApi.MessageSourceChatHistory()
            request.forceRead = true
            td.send(request)
        } catch (_: Exception) {
        }
    }

    suspend fun markChatRead(chatId: Long): Boolean {
        val td = client ?: return false
        return try {
            val chat = td.send(TdApi.GetChat(chatId))
            val lastId = chat.lastMessage?.id ?: return true
            val request = TdApi.ViewMessages()
            request.chatId = chatId
            request.messageIds = longArrayOf(lastId)
            request.source = TdApi.MessageSourceChatList()
            request.forceRead = true
            td.send(request)
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun setMuted(chatId: Long, muted: Boolean): Boolean {
        val td = client ?: return false
        return try {
            val chat = td.send(TdApi.GetChat(chatId))
            val s = chat.notificationSettings
            val updated = TdApi.ChatNotificationSettings(
                false,
                if (muted) 365 * 24 * 60 * 60 else 0,
                s.useDefaultSound,
                s.soundId,
                s.useDefaultShowPreview,
                s.showPreview,
                s.useDefaultMuteStories,
                s.muteStories,
                s.useDefaultStorySound,
                s.storySoundId,
                s.useDefaultShowStoryPoster,
                s.showStoryPoster,
                s.useDefaultDisablePinnedMessageNotifications,
                s.disablePinnedMessageNotifications,
                s.useDefaultDisableMentionNotifications,
                s.disableMentionNotifications,
            )
            td.send(TdApi.SetChatNotificationSettings(chatId, updated))
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun setPinned(chatId: Long, pinned: Boolean): Boolean {
        val td = client ?: return false
        return try {
            td.send(TdApi.ToggleChatIsPinned(TdApi.ChatListMain(), chatId, pinned))
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun clearHistory(chatId: Long): Boolean {
        val td = client ?: return false
        return try {
            td.send(TdApi.DeleteChatHistory(chatId, false, false))
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun deleteChat(chatId: Long, isGroup: Boolean): Boolean {
        val td = client ?: return false
        return try {
            if (isGroup) {
                td.send(TdApi.LeaveChat(chatId))
            } else {
                td.send(TdApi.DeleteChatHistory(chatId, true, false))
            }
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun localFile(fileId: Int): String? {
        downloaded[fileId]?.let { path ->
            if (File(path).exists()) return path
        }
        val td = client ?: return null
        val current = try {
            td.send(TdApi.GetFile(fileId))
        } catch (_: Exception) {
            return null
        }
        val local = current.local
        if (local.isDownloadingCompleted && local.path.isNotBlank()) {
            downloaded[fileId] = local.path
            return local.path
        }
        try {
            td.send(TdApi.DownloadFile(fileId, 32, 0, 0, false))
        } catch (_: Exception) {
        }
        repeat(300) {
            val file = try {
                td.send(TdApi.GetFile(fileId))
            } catch (_: Exception) {
                return null
            }
            val path = file.local.path
            if (file.local.isDownloadingCompleted && path.isNotBlank()) {
                downloaded[fileId] = path
                return path
            }
            if (!file.local.isDownloadingActive && !file.local.canBeDownloaded) {
                return null
            }
            delay(200)
        }
        return null
    }

    suspend fun searchChats(query: String): List<TgChatItem> {
        val td = client ?: return emptyList()
        val text = query.trim()
        if (text.isBlank()) return emptyList()
        val result = ArrayList<TgChatItem>()
        try {
            val found = td.send(
                TdApi.SearchChats().apply {
                    this.query = text
                    limit = 40
                },
            )
            for (id in found.chatIds) {
                try {
                    result.add(toChatItem(td.send(TdApi.GetChat(id))))
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
        if (result.isEmpty()) {
            val username = text
                .removePrefix("@")
                .substringAfterLast("t.me/")
                .substringAfterLast("telegram.me/")
                .substringBefore("/")
                .substringBefore("?")
            if (username.isNotBlank() && !username.contains(" ")) {
                try {
                    result.add(toChatItem(td.send(TdApi.SearchPublicChat(username))))
                } catch (_: Exception) {
                }
            }
        }
        result.sortWith(
            compareByDescending<TgChatItem> { it.isPinned }.thenByDescending { it.date },
        )
        return result
    }

    suspend fun peerProfile(userId: Long): TgProfile? {
        val td = client ?: return null
        return try {
            val user = td.send(TdApi.GetUser(userId))
            users[user.id] = user
            toProfile(user)
        } catch (e: Exception) {
            _error.value = tgError(e)
            null
        }
    }

    suspend fun privateUserId(chatId: Long): Long? {
        val td = client ?: return null
        return try {
            val chat = td.send(TdApi.GetChat(chatId))
            (chat.type as? TdApi.ChatTypePrivate)?.userId
        } catch (e: Exception) {
            _error.value = tgError(e)
            null
        }
    }

    suspend fun createCall(
        userId: Long,
        protocol: TdApi.CallProtocol,
        isVideo: Boolean,
    ): Int? {
        val td = client ?: return null
        return try {
            td.send(TdApi.CreateCall(userId, protocol, isVideo)).id
        } catch (e: Exception) {
            _error.value = tgError(e)
            null
        }
    }

    suspend fun acceptCall(callId: Int, protocol: TdApi.CallProtocol): Boolean {
        val td = client ?: return false
        return try {
            td.send(TdApi.AcceptCall(callId, protocol))
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun discardCall(
        callId: Int,
        isDisconnected: Boolean,
        duration: Int,
        isVideo: Boolean,
    ): Boolean {
        val td = client ?: return false
        return try {
            td.send(
                TdApi.DiscardCall(
                    callId,
                    isDisconnected,
                    "",
                    duration,
                    isVideo,
                    0L,
                ),
            )
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
        }
    }

    suspend fun sendCallSignaling(callId: Int, data: ByteArray): Boolean {
        val td = client ?: return false
        return try {
            td.send(TdApi.SendCallSignalingData(callId, data))
            true
        } catch (e: Exception) {
            _error.value = tgError(e)
            false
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
                message.contains("API_ID_INVALID") ->
                    "Неверный API_ID. Проверьте ключи с my.telegram.org."
                message.contains("API_ID_PUBLISHED_FLOOD") ->
                    "Этот API_ID уже используется слишком многими. Создайте своё приложение на my.telegram.org."
                message.contains("PHONE_NUMBER_INVALID") ->
                    "Неверный номер телефона. Укажите в формате +7…"
                message.contains("PHONE_NUMBER_UNOCCUPIED") ->
                    "На этот номер ещё нет аккаунта Telegram."
                message.contains("PHONE_CODE_INVALID") ->
                    "Неверный код из Telegram."
                message.contains("PHONE_CODE_EXPIRED") ->
                    "Код устарел. Запросите новый."
                message.contains("PASSWORD_HASH_INVALID") ->
                    "Неверный пароль Telegram."
                message.contains("PHONE_NUMBER_BANNED") ->
                    "Этот номер заблокирован в Telegram."
                message.contains("CHAT_WRITE_FORBIDDEN") ->
                    "В этом чате нельзя писать."
                message.contains("MESSAGE_TOO_LONG") ->
                    "Сообщение слишком длинное."
                message.contains("FILE_PART") ->
                    "Файл не загрузился. Попробуйте ещё раз."
                message.contains("USERNAME_NOT_OCCUPIED") ||
                    message.contains("USERNAME_INVALID") ->
                    "Такого пользователя нет в Telegram."
                else -> "Telegram: $message"
            }
        }
        if (error is UnsatisfiedLinkError) {
            return "TDLib не загрузился на этом устройстве."
        }
        return error.message ?: "Ошибка Telegram"
    }
}
