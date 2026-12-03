package com.ricq.app.ui

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.ricq.app.AppController
import com.ricq.app.data.MediaTools
import com.ricq.app.data.TgChat
import com.ricq.app.data.TgMessage
import com.ricq.app.data.TgStatus
import com.ricq.app.data.TelegramManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun TelegramTab(controller: AppController) {
    val manager = controller.telegram
    val status by manager.status.collectAsState()
    val error by manager.error.collectAsState()
    val me by manager.me.collectAsState()

    LaunchedEffect(Unit) {
        manager.start()
    }

    when (status) {
        TgStatus.NotConfigured -> {
            if (manager.hasCredentials()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = RicqGreen)
                }
            } else {
                TelegramSetup(controller)
            }
        }
        TgStatus.Starting -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = RicqGreen)
                Spacer(Modifier.height(14.dp))
                Text("Подключаемся к Telegram…", color = RicqMuted)
            }
        }
        TgStatus.WaitPhone, TgStatus.WaitCode, TgStatus.WaitPassword -> {
            TelegramAuth(controller, status, error)
        }
        TgStatus.Ready -> {
            TelegramChatList(controller, me)
        }
        TgStatus.Error -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                DaisyLogo(size = 70.dp)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Telegram не подключился",
                    style = MaterialTheme.typography.titleLarge,
                    color = RicqInk,
                )
                Spacer(Modifier.height(8.dp))
                ErrorText(error)
                Spacer(Modifier.height(14.dp))
                TextButton(onClick = { manager.restart() }) {
                    Text("Попробовать снова", color = RicqGreen)
                }
                TextButton(onClick = { controller.screen = com.ricq.app.Screen.Setup }) {
                    Text("Проверить API_ID и API_HASH", color = RicqMuted)
                }
            }
        }
    }
}

@Composable
private fun TelegramSetup(controller: AppController) {
    var id by remember { mutableStateOf(controller.config.telegramApiId) }
    var hash by remember { mutableStateOf(controller.config.telegramApiHash) }
    var localError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        DaisyLogo(size = 76.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Telegram",
            style = MaterialTheme.typography.headlineMedium,
            color = RicqInk,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Введите API_ID и API_HASH с my.telegram.org. Это ключи приложения, а не токен бота.",
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = id,
            onValueChange = { id = it.filter { ch -> ch.isDigit() } },
            label = { Text("API_ID") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = hash,
            onValueChange = { hash = it },
            label = { Text("API_HASH") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(12.dp))
        ErrorText(localError)
        Spacer(Modifier.height(10.dp))
        PrimaryButton(
            text = "Подключить Telegram",
            onClick = {
                localError = null
                if (!controller.saveTelegramCredentials(id, hash)) {
                    localError = controller.error
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Можно подключить позже: RICQ работает и без Telegram.",
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TelegramAuth(
    controller: AppController,
    status: TgStatus,
    error: String?,
) {
    val manager = controller.telegram
    val scope = rememberCoroutineScope()
    var value by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(status) {
        value = ""
        localError = null
        manager.clearError()
    }

    val title = when (status) {
        TgStatus.WaitPhone -> "Вход в Telegram"
        TgStatus.WaitCode -> "Код из Telegram"
        else -> "Пароль Telegram"
    }
    val hint = when (status) {
        TgStatus.WaitPhone -> "Номер в формате +7 999 123-45-67"
        TgStatus.WaitCode -> "Введите код, который пришёл в Telegram"
        else -> "Введите пароль двухэтапной проверки"
    }
    val button = when (status) {
        TgStatus.WaitPhone -> "Получить код"
        TgStatus.WaitCode -> "Подтвердить код"
        else -> "Войти"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        DaisyLogo(size = 72.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = RicqInk,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = {
                Text(
                    when (status) {
                        TgStatus.WaitPhone -> "Телефон"
                        TgStatus.WaitCode -> "Код"
                        else -> "Пароль"
                    },
                )
            },
            singleLine = true,
            visualTransformation = if (status == TgStatus.WaitPassword) {
                PasswordVisualTransformation()
            } else {
                androidx.compose.ui.text.input.VisualTransformation.None
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = if (status == TgStatus.WaitPhone) KeyboardType.Phone else KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = {
                if (value.isNotBlank() && !busy) {
                    busy = true
                    scope.launch {
                        val ok = when (status) {
                            TgStatus.WaitPhone -> manager.submitPhone(value)
                            TgStatus.WaitCode -> manager.submitCode(value)
                            else -> manager.submitPassword(value)
                        }
                        busy = false
                        if (!ok) localError = manager.error.value
                    }
                }
            }),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(12.dp))
        ErrorText(localError ?: error)
        Spacer(Modifier.height(10.dp))
        PrimaryButton(
            text = button,
            loading = busy,
            onClick = {
                if (value.isBlank() || busy) return@PrimaryButton
                busy = true
                scope.launch {
                    val ok = when (status) {
                        TgStatus.WaitPhone -> manager.submitPhone(value)
                        TgStatus.WaitCode -> manager.submitCode(value)
                        else -> manager.submitPassword(value)
                    }
                    busy = false
                    if (!ok) localError = manager.error.value
                }
            },
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = when (status) {
                TgStatus.WaitPhone -> "Telegram пришлёт код в приложение Telegram. SMS может не быть."
                TgStatus.WaitCode -> "Если код не пришёл, проверьте Telegram на другом устройстве."
                else -> "Это пароль, который вы включили в настройках Telegram."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TelegramChatList(controller: AppController, me: String) {
    val manager = controller.telegram
    val scope = rememberCoroutineScope()
    var chats by remember { mutableStateOf<List<TgChat>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showLogout by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (isActive) {
            val fresh = manager.loadChats()
            if (fresh.isNotEmpty()) chats = fresh
            error = manager.error.value
            loading = false
            delay(5000)
        }
    }

    Column(Modifier.fillMaxSize()) {
        RicqTopBar(
            title = "Telegram",
            subtitle = if (me.isBlank()) "подключено" else me,
            actions = {
                IconButton(onClick = {
                    scope.launch {
                        val fresh = manager.loadChats()
                        if (fresh.isNotEmpty()) chats = fresh
                        error = manager.error.value
                    }
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = RicqGreen)
                }
                IconButton(onClick = { showLogout = true }) {
                    Icon(Icons.Default.Logout, contentDescription = "Выйти", tint = RicqMuted)
                }
            },
        )

        Box(Modifier.fillMaxSize()) {
            when {
                loading && chats.isEmpty() -> CircularProgressIndicator(
                    color = RicqGreen,
                    modifier = Modifier.align(Alignment.Center),
                )
                chats.isEmpty() -> EmptyState(
                    title = "В Telegram пусто",
                    text = error ?: "Здесь появятся ваши диалоги из Telegram.",
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    if (error != null) {
                        item {
                            ErrorText(error, modifier = Modifier.padding(12.dp))
                        }
                    }
                    items(chats, key = { it.id }) { chat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { controller.setTelegramChat(chat.id, chat.title) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TgAvatar(manager, chat.photoModel, chat.title, 52.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = chat.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = RicqInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = formatTgChatTime(chat.date),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RicqMuted,
                                        fontSize = 12.sp,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = chat.preview,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RicqMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (chat.unread > 0) {
                                        Box(
                                            modifier = Modifier
                                                .padding(start = 8.dp)
                                                .size(21.dp)
                                                .clip(CircleShape)
                                                .background(RicqGreen),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = if (chat.unread > 99) "99" else chat.unread.toString(),
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = RicqLine)
                    }
                }
            }
        }
    }

    if (showLogout) {
        AlertDialog(
            onDismissRequest = { showLogout = false },
            title = { Text("Выйти из Telegram?") },
            text = { Text("Сессия Telegram на этом телефоне будет закрыта. Аккаунт RICQ останется.") },
            confirmButton = {
                TextButton(onClick = {
                    showLogout = false
                    scope.launch { manager.logout() }
                }) {
                    Text("Выйти", color = RicqRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogout = false }) {
                    Text("Отмена", color = RicqMuted)
                }
            },
        )
    }
}

@Composable
fun TelegramChatScreen(controller: AppController, chatId: Long, title: String) {
    val manager = controller.telegram
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var messages by remember { mutableStateOf<List<TgMessage>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            val fresh = manager.loadMessages(chatId)
            if (fresh.isNotEmpty()) messages = fresh
            error = manager.error.value
            loading = false
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                sending = true
                try {
                    val mime = withContext(Dispatchers.IO) { MediaTools.mime(context, uri) }
                    val name = withContext(Dispatchers.IO) { MediaTools.fileName(context, uri) }
                    val bytes = withContext(Dispatchers.IO) { MediaTools.readBytes(context, uri) }
                        ?: throw IllegalStateException("Файл больше 25 МБ или не читается.")
                    val file = withContext(Dispatchers.IO) { MediaTools.tempFile(context, bytes, name) }
                    val ok = manager.sendFile(chatId, file, mime)
                    if (ok) {
                        controller.sounds.sent()
                        refresh()
                    } else {
                        error = manager.error.value
                    }
                    file.delete()
                } catch (e: Exception) {
                    error = e.message ?: "Не удалось отправить файл"
                } finally {
                    sending = false
                }
            }
        }
    }

    LaunchedEffect(chatId) {
        var firstLoad = true
        while (isActive) {
            val fresh = manager.loadMessages(chatId)
            val known = messages.map { it.id }.toSet()
            val incoming = !firstLoad && fresh.any { it.id !in known && !it.outgoing }
            if (fresh.isNotEmpty()) messages = fresh
            if (incoming) controller.sounds.incoming()
            firstLoad = false
            error = manager.error.value
            loading = false
            delay(3000)
        }
    }

    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .imePadding(),
    ) {
        RicqTopBar(
            title = title,
            subtitle = "Telegram",
            onBack = { controller.screen = com.ricq.app.Screen.Home },
            actions = {
                IconButton(onClick = { refresh() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = RicqGreen)
                }
            },
        )

        Box(Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
            ) {
                items(messages.asReversed(), key = { it.id }) { message ->
                    TgMessageBubble(manager, message)
                }
            }
            if (loading && messages.isEmpty()) {
                CircularProgressIndicator(
                    color = RicqGreen,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            if (!error.isNullOrBlank()) {
                ErrorText(
                    message = error,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(10.dp),
                )
            }
        }

        Surface(color = Color.White, shadowElevation = 8.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                IconButton(onClick = { filePicker.launch("*/*") }, enabled = !sending) {
                    Icon(Icons.Default.AttachFile, contentDescription = "Прикрепить", tint = RicqGreen)
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(4000) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Сообщение в Telegram") },
                    maxLines = 5,
                    shape = RoundedCornerShape(24.dp),
                )
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        val text = input.trim()
                        if (text.isEmpty() || sending) return@IconButton
                        sending = true
                        input = ""
                        scope.launch {
                            val ok = manager.sendText(chatId, text)
                            sending = false
                            if (ok) {
                                controller.sounds.sent()
                                refresh()
                            } else {
                                error = manager.error.value
                                if (input.isBlank()) input = text
                            }
                        }
                    },
                    enabled = !sending,
                ) {
                    Icon(
                        Icons.Default.Send,
                        contentDescription = "Отправить",
                        tint = if (sending) RicqMuted else RicqGreen,
                    )
                }
            }
        }
    }
}

@Composable
private fun TgMessageBubble(manager: TelegramManager, message: TgMessage) {
    val mine = message.outgoing
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (mine) 18.dp else 4.dp,
                bottomEnd = if (mine) 4.dp else 18.dp,
            ),
            color = if (mine) RicqMint else Color.White,
            border = if (mine) null else BorderStroke(1.dp, RicqLine),
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Column(Modifier.padding(10.dp)) {
                if (!mine && message.sender.isNotBlank()) {
                    Text(
                        text = message.sender,
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqGreenDark,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(3.dp))
                }
                when (message.kind) {
                    "photo" -> TgPhoto(
                        manager = manager,
                        model = message.mediaModel,
                        modifier = Modifier
                            .widthIn(max = 250.dp)
                            .heightIn(max = 320.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    "voice", "audio" -> TgAudioBubble(manager, message)
                    "file", "video", "sticker" -> TgFileBubble(manager, message)
                }
                if (message.text.isNotBlank() && message.kind != "sticker") {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = RicqInk,
                        modifier = Modifier.padding(
                            top = if (message.kind == "text") 0.dp else 6.dp,
                        ),
                    )
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatTgClock(message.date),
                        fontSize = 11.sp,
                        color = RicqMuted,
                    )
                    if (mine) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.Done,
                            contentDescription = null,
                            tint = RicqGreen,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TgAudioBubble(manager: TelegramManager, message: TgMessage) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (message.outgoing) Color.White.copy(alpha = 0.65f) else RicqSurface)
            .clickable {
                if (playing) {
                    runCatching { player?.stop() }
                    runCatching { player?.release() }
                    player = null
                    playing = false
                    return@clickable
                }
                val model = message.mediaModel ?: return@clickable
                scope.launch {
                    loading = true
                    val source = resolveTgMedia(manager, model)
                    loading = false
                    if (source != null) {
                        runCatching {
                            val mp = MediaPlayer()
                            mp.setDataSource(source)
                            mp.setOnPreparedListener {
                                it.start()
                                playing = true
                            }
                            mp.setOnCompletionListener {
                                playing = false
                                it.release()
                                player = null
                            }
                            mp.prepareAsync()
                            player = mp
                        }
                    }
                }
            }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(RicqGreen),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Icon(
                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = if (message.kind == "voice") "Голосовое сообщение" else "Аудио",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqInk,
            )
            Text(
                text = "${message.duration ?: 0} сек",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun TgFileBubble(manager: TelegramManager, message: TgMessage) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (message.outgoing) Color.White.copy(alpha = 0.65f) else RicqSurface)
            .clickable {
                val model = message.mediaModel
                if (model == null) {
                    Toast.makeText(context, "Файл недоступен", Toast.LENGTH_SHORT).show()
                    return@clickable
                }
                scope.launch {
                    busy = true
                    val source = resolveTgMedia(manager, model)
                    busy = false
                    if (source == null) {
                        Toast.makeText(context, "Не удалось скачать файл", Toast.LENGTH_SHORT).show()
                    } else if (source.startsWith("http")) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source)))
                        }
                    } else {
                        openLocalFile(context, source, message.mime)
                    }
                }
            }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (message.kind == "video") Icons.Default.PlayArrow else Icons.Default.InsertDriveFile,
            contentDescription = null,
            tint = RicqGreen,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = message.fileName ?: if (message.kind == "video") "Видео" else "Файл",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (busy) "Загрузка…" else if (message.kind == "video") "Открыть видео" else "Открыть файл",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun TgAvatar(
    manager: TelegramManager,
    model: String?,
    name: String,
    size: Dp,
) {
    val path = rememberTgPath(manager, model)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(RicqMint),
        contentAlignment = Alignment.Center,
    ) {
        if (path != null) {
            AsyncImage(
                model = tgModel(path),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape),
            )
        } else {
            Text(
                text = initials(name),
                color = RicqGreenDark,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.36f).sp,
            )
        }
    }
}

@Composable
private fun TgPhoto(
    manager: TelegramManager,
    model: String?,
    modifier: Modifier,
) {
    val path = rememberTgPath(manager, model)
    if (path != null) {
        AsyncImage(
            model = tgModel(path),
            contentDescription = "Фото",
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier
                .widthIn(min = 150.dp)
                .heightIn(min = 110.dp)
                .background(RicqSurface),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                color = RicqGreen,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun rememberTgPath(manager: TelegramManager, model: String?): String? {
    val path by produceState<String?>(initialValue = null, model) {
        value = when {
            model == null -> null
            model.startsWith("tgfile:") -> {
                val id = model.removePrefix("tgfile:").toIntOrNull()
                if (id == null) null else manager.localFile(id)
            }
            else -> model
        }
    }
    return path
}

private fun tgModel(path: String): Any = if (path.startsWith("http")) path else File(path)

private suspend fun resolveTgMedia(manager: TelegramManager, model: String): String? {
    return if (model.startsWith("tgfile:")) {
        val id = model.removePrefix("tgfile:").toIntOrNull()
        if (id == null) null else manager.localFile(id)
    } else {
        model
    }
}

private fun openLocalFile(context: Context, path: String, mime: String?) {
    runCatching {
        val file = File(path)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Нет приложения для этого файла", Toast.LENGTH_SHORT).show()
    }
}

private fun formatTgClock(epochSeconds: Int): String {
    if (epochSeconds <= 0) return ""
    return Instant.ofEpochSecond(epochSeconds.toLong())
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm"))
}

private fun formatTgChatTime(epochSeconds: Int): String {
    if (epochSeconds <= 0) return ""
    val date = Instant.ofEpochSecond(epochSeconds.toLong())
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
    val today = LocalDate.now()
    return when {
        date == today -> formatTgClock(epochSeconds)
        date == today.minusDays(1) -> "вчера"
        else -> date.format(DateTimeFormatter.ofPattern("dd.MM.yy"))
    }
}
