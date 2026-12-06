package com.ricq.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.ricq.app.AppController
import com.ricq.app.Screen
import com.ricq.app.data.MediaTools
import com.ricq.app.data.TgMessageItem
import com.ricq.app.data.TelegramManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.GZIPInputStream

private sealed interface ChatEntry {
    data class Day(val label: String, val key: String) : ChatEntry
    data class Message(val item: TgMessageItem) : ChatEntry
}

private fun buildEntries(messages: List<TgMessageItem>): List<ChatEntry> {
    val result = ArrayList<ChatEntry>(messages.size + 4)
    var lastDay = ""
    for (message in messages) {
        val day = formatTgDay(message.date)
        if (day != lastDay) {
            result.add(ChatEntry.Day(day, "day_${message.date / 86400}"))
            lastDay = day
        }
        result.add(ChatEntry.Message(message))
    }
    return result
}

@Composable
fun ChatScreen(controller: AppController, target: Screen.Chat) {
    val manager = controller.telegram
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var messages by remember { mutableStateOf<List<TgMessageItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var showAttach by remember { mutableStateOf(false) }
    var showCall by remember { mutableStateOf(false) }
    var viewerPath by remember { mutableStateOf<String?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableStateOf(0) }
    var lastMarked by remember { mutableStateOf(0L) }
    var pendingVideo by remember { mutableStateOf<Boolean?>(null) }

    fun startCall(video: Boolean) {
        showCall = false
        scope.launch {
            val userId = manager.privateUserId(target.id)
            if (userId == null) {
                Toast.makeText(
                    context,
                    "Не удалось определить собеседника",
                    Toast.LENGTH_SHORT,
                ).show()
                return@launch
            }
            controller.calls.startOutgoing(
                userId = userId,
                peerName = target.title,
                peerPhotoId = target.photoId,
                video = video,
            )
        }
    }

    val callPermissions = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val video = pendingVideo ?: return@rememberLauncherForActivityResult
        pendingVideo = null
        val mic = result[Manifest.permission.RECORD_AUDIO]
            ?: hasCallPermission(context, Manifest.permission.RECORD_AUDIO)
        val camera = result[Manifest.permission.CAMERA]
            ?: hasCallPermission(context, Manifest.permission.CAMERA)
        if (!mic) {
            Toast.makeText(
                context,
                "Без микрофона звонок невозможен",
                Toast.LENGTH_LONG,
            ).show()
            return@rememberLauncherForActivityResult
        }
        if (video && !camera) {
            Toast.makeText(
                context,
                "Камера недоступна — звонок пойдёт со звуком",
                Toast.LENGTH_SHORT,
            ).show()
        }
        startCall(video && camera)
    }

    fun requestCall(video: Boolean) {
        val needed = mutableListOf<String>()
        if (!hasCallPermission(context, Manifest.permission.RECORD_AUDIO)) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (video && !hasCallPermission(context, Manifest.permission.CAMERA)) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasCallPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isEmpty()) {
            startCall(video)
        } else {
            pendingVideo = video
            callPermissions.launch(needed.toTypedArray())
        }
    }

    DisposableEffect(target.id) {
        controller.activeChatId = target.id
        onDispose {
            if (controller.activeChatId == target.id) controller.activeChatId = null
            controller.recorder.cancel()
        }
    }

    fun reload() {
        scope.launch {
            val fresh = manager.loadMessages(target.id, target.isGroup)
            if (fresh.isNotEmpty()) messages = fresh
            error = manager.error.value
        }
    }

    fun sendText() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        sending = true
        input = ""
        scope.launch {
            val ok = manager.sendText(target.id, text)
            sending = false
            if (ok) {
                controller.sounds.sent()
                reload()
            } else {
                error = manager.error.value
                if (input.isBlank()) input = text
            }
        }
    }

    fun uploadPhoto(uri: Uri) {
        if (sending) return
        scope.launch {
            sending = true
            try {
                val bytes = withContext(Dispatchers.IO) { MediaTools.chatImageBytes(context, uri) }
                    ?: throw IllegalStateException("Не удалось прочитать фото.")
                val file = withContext(Dispatchers.IO) {
                    MediaTools.tempFile(
                        context,
                        bytes,
                        "photo_${System.currentTimeMillis()}.jpg",
                    )
                }
                val ok = manager.sendFile(target.id, file, "image/jpeg")
                file.delete()
                if (ok) {
                    controller.sounds.sent()
                    reload()
                } else {
                    error = manager.error.value
                }
            } catch (e: Exception) {
                error = e.message ?: "Не удалось отправить фото"
            } finally {
                sending = false
            }
        }
    }

    fun uploadFile(uri: Uri) {
        if (sending) return
        scope.launch {
            sending = true
            try {
                val mime = withContext(Dispatchers.IO) { MediaTools.mime(context, uri) }
                val name = withContext(Dispatchers.IO) { MediaTools.fileName(context, uri) }
                val bytes = withContext(Dispatchers.IO) {
                    MediaTools.readBytes(context, uri, 25 * 1024 * 1024)
                } ?: throw IllegalStateException("Файл больше 25 МБ или не читается.")
                val file = withContext(Dispatchers.IO) { MediaTools.tempFile(context, bytes, name) }
                val ok = manager.sendFile(target.id, file, mime)
                file.delete()
                if (ok) {
                    controller.sounds.sent()
                    reload()
                } else {
                    error = manager.error.value
                }
            } catch (e: Exception) {
                error = e.message ?: "Не удалось отправить файл"
            } finally {
                sending = false
            }
        }
    }

    fun uploadVoice(file: File, seconds: Int) {
        scope.launch {
            sending = true
            try {
                val ok = manager.sendFile(target.id, file, "audio/mp4", duration = seconds)
                if (ok) {
                    controller.sounds.sent()
                    reload()
                } else {
                    error = manager.error.value
                }
            } catch (e: Exception) {
                error = e.message ?: "Не удалось отправить голосовое"
            } finally {
                sending = false
                file.delete()
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri -> if (uri != null) uploadPhoto(uri) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri -> if (uri != null) uploadFile(uri) }

    val micPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            if (controller.recorder.start()) {
                recording = true
                recordSeconds = 0
            } else {
                error = "Не удалось включить микрофон."
            }
        } else {
            error = "Разрешите доступ к микрофону в настройках Android."
        }
    }

    fun toggleRecording() {
        if (recording) {
            recording = false
            val result = controller.recorder.stop()
            if (result != null) uploadVoice(result.first, result.second)
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(target.id) {
        var first = true
        while (isActive) {
            val fresh = manager.loadMessages(target.id, target.isGroup)
            if (fresh.isNotEmpty()) {
                messages = fresh
            }
            if (first) {
                loading = false
                first = false
            }
            error = manager.error.value
            val newest = fresh.lastOrNull()?.id ?: 0L
            if (newest > lastMarked) {
                lastMarked = newest
                manager.markRead(target.id, fresh.takeLast(40).map { it.id })
            }
            delay(2000)
        }
    }

    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(0) }
        }
    }

    LaunchedEffect(recording) {
        while (recording) {
            delay(1000)
            recordSeconds += 1
        }
    }

    val entries = remember(messages) { buildEntries(messages) }

    Box(Modifier.fillMaxSize()) {
        GlowBackground(animated = controller.animationsEnabled) { }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Назад",
                onClick = { controller.leaveChat() },
                size = 42.dp,
            )
            Spacer(Modifier.width(8.dp))
            TgAvatar(manager, target.photoId, target.title, size = 42.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = target.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = RicqInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (target.isGroup) "Группа в Telegram" else "Telegram",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RicqMuted,
                    fontSize = 12.sp,
                )
            }
            if (!target.isGroup) {
                CircleIconButton(
                    icon = Icons.Default.Call,
                    contentDescription = "Позвонить",
                    onClick = { showCall = true },
                    size = 42.dp,
                    tint = RicqGreen,
                )
            }
        }

        Box(
            Modifier
                .weight(1f)
                .background(Color.Transparent),
        ) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                items(
                    items = entries.asReversed(),
                    key = { entry ->
                        when (entry) {
                            is ChatEntry.Day -> entry.key
                            is ChatEntry.Message -> "m_${entry.item.id}"
                        }
                    },
                ) { entry ->
                    Box(Modifier.animateItem()) {
                        when (entry) {
                            is ChatEntry.Day -> DayChip(entry.label)
                            is ChatEntry.Message -> MessageBubble(
                                controller = controller,
                                target = target,
                                message = entry.item,
                                onImage = { path -> viewerPath = path },
                            )
                        }
                    }
                }
            }

            if (loading && messages.isEmpty()) {
                CircularProgressIndicator(
                    color = RicqGreen,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            if (!loading && messages.isEmpty()) {
                EmptyState(
                    title = "Начните разговор",
                    text = "Сообщения, фото и голосовые идут через Telegram.",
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

        if (recording) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RicqRed.copy(alpha = 0.12f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(RicqRed),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Запись голосового… $recordSeconds сек",
                    color = RicqRed,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { toggleRecording() }) {
                    Text("Отправить", color = RicqRed)
                }
            }
        }

        Surface(
            color = RicqBg.copy(alpha = 0.96f),
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, RicqLine),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                CircleIconButton(
                    icon = Icons.Default.AttachFile,
                    contentDescription = "Прикрепить",
                    onClick = { showAttach = true },
                    size = 44.dp,
                )
                Spacer(Modifier.width(8.dp))
                RicqTextField(
                    value = input,
                    onValueChange = { input = it.take(4000) },
                    modifier = Modifier.weight(1f),
                    placeholder = if (recording) "Идёт запись…" else "Сообщение",
                    enabled = !recording,
                    singleLine = false,
                    maxLines = 5,
                )
                Spacer(Modifier.width(8.dp))
                val sendMode = input.isNotBlank() && !recording
                CircleIconButton(
                    icon = when {
                        recording -> Icons.Default.Stop
                        sendMode -> Icons.Default.Send
                        else -> Icons.Default.Mic
                    },
                    contentDescription = when {
                        recording -> "Отправить голосовое"
                        sendMode -> "Отправить"
                        else -> "Записать голосовое"
                    },
                    onClick = {
                        if (sendMode) sendText() else toggleRecording()
                    },
                    size = 46.dp,
                    filled = true,
                    containerColor = if (recording) RicqRed else RicqGreen,
                    contentColor = if (recording) Color.White else RicqOnGreen,
                )
            }
        }
        }
    }

    if (showAttach) {
        AlertDialog(
            onDismissRequest = { showAttach = false },
            title = { Text("Прикрепить") },
            text = {
                Column {
                    AttachOption(
                        title = "Фото",
                        subtitle = "Картинка из галереи",
                        icon = Icons.Default.Photo,
                    ) {
                        showAttach = false
                        photoPicker.launch("image/*")
                    }
                    AttachOption(
                        title = "Файл",
                        subtitle = "Документ, видео или аудио до 25 МБ",
                        icon = Icons.Default.InsertDriveFile,
                    ) {
                        showAttach = false
                        filePicker.launch("*/*")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAttach = false }) {
                    Text("Закрыть", color = RicqMuted)
                }
            },
        )
    }

    if (showCall) {
        Dialog(onDismissRequest = { showCall = false }) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = RicqSurface,
                border = BorderStroke(1.dp, RicqLine),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        text = "Позвонить",
                        style = MaterialTheme.typography.titleLarge,
                        color = RicqInk,
                    )
                    Text(
                        text = target.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqMuted,
                    )
                    Spacer(Modifier.height(18.dp))
                    CallOption(
                        title = "Аудиозвонок",
                        subtitle = "Голосовой звонок Telegram",
                        icon = Icons.Default.Call,
                        onClick = { requestCall(false) },
                    )
                    Spacer(Modifier.height(10.dp))
                    CallOption(
                        title = "Видеозвонок",
                        subtitle = "Со звуком и камерой",
                        icon = Icons.Default.Videocam,
                        onClick = { requestCall(true) },
                    )
                }
            }
        }
    }

    if (viewerPath != null) {
        Dialog(
            onDismissRequest = { viewerPath = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = File(viewerPath!!),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
                IconButton(
                    onClick = { viewerPath = null },
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun DayChip(label: String) {
    if (label.isBlank()) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RicqSurface.copy(alpha = 0.82f),
            border = BorderStroke(1.dp, RicqLine),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun AttachOption(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(RicqMint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = RicqGreen)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = RicqInk)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = RicqMuted)
        }
    }
}

@Composable
private fun CallOption(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(RicqMint.copy(alpha = 0.35f))
            .border(1.dp, RicqLine, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(RicqGreen.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = RicqGreen)
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = RicqInk)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = RicqMuted)
        }
    }
}

private fun hasCallPermission(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) ==
        PackageManager.PERMISSION_GRANTED
}

@Composable
private fun MessageBubble(
    controller: AppController,
    target: Screen.Chat,
    message: TgMessageItem,
    onImage: (String) -> Unit,
) {
    val manager = controller.telegram
    val mine = message.outgoing
    val fg = if (mine) RicqOnGreen else RicqInk

    if (message.kind == "sticker") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        ) {
            Column(
                horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
            ) {
                if (!mine && target.isGroup && message.sender.isNotBlank()) {
                    Text(
                        text = message.sender,
                        fontSize = 12.sp,
                        color = RicqGreenDark,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
                StickerContent(manager, message)
                Text(
                    text = formatTgClock(message.date),
                    fontSize = 10.sp,
                    color = RicqMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 22.dp,
                topEnd = 22.dp,
                bottomStart = if (mine) 22.dp else 6.dp,
                bottomEnd = if (mine) 6.dp else 22.dp,
            ),
            color = if (mine) RicqGreen else RicqSurface.copy(alpha = 0.92f),
            border = if (mine) null else BorderStroke(1.dp, RicqLine),
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Column(Modifier.padding(8.dp)) {
                if (!mine && target.isGroup && message.sender.isNotBlank()) {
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
                    "photo" -> PhotoContent(manager, message, onImage)
                    "voice", "audio" -> AudioContent(manager, message)
                    "file", "video" -> FileContent(manager, message)
                    "sticker" -> Text(
                        text = "🌸 Стикер",
                        style = MaterialTheme.typography.bodyLarge,
                        color = fg,
                    )
                    "animation" -> Text(
                        text = "🎞 GIF",
                        style = MaterialTheme.typography.bodyLarge,
                        color = fg,
                    )
                    "location" -> Text(
                        text = "📍 Геопозиция",
                        style = MaterialTheme.typography.bodyLarge,
                        color = fg,
                    )
                }

                if (message.text.isNotBlank() && message.kind != "sticker") {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = fg,
                        modifier = Modifier.padding(
                            top = if (message.kind == "text") 2.dp else 6.dp,
                        ),
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatTgClock(message.date),
                        fontSize = 11.sp,
                        color = if (mine) RicqOnGreen.copy(alpha = 0.62f) else RicqMuted,
                    )
                    if (mine) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.Done,
                            contentDescription = null,
                            tint = RicqOnGreen.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StickerContent(manager: TelegramManager, message: TgMessageItem) {
    val ratio = if (message.width > 0 && message.height > 0) {
        message.width.toFloat() / message.height
    } else {
        1f
    }
    val width = 150.dp
    val height = if (ratio > 0f) (150f / ratio).dp.coerceIn(90.dp, 180.dp) else 150.dp

    if (message.stickerFormat == "webm") {
        val thumb = rememberLocalFile(manager, message.stickerThumbId)
        if (thumb == null) {
            StickerPlaceholder(width, height)
        } else {
            AsyncImage(
                model = File(thumb),
                contentDescription = "Стикер",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(width, height),
            )
        }
        return
    }

    val path = rememberLocalFile(manager, message.fileId)
    when {
        path == null -> StickerPlaceholder(width, height)
        message.stickerFormat == "tgs" -> TgsSticker(path, width, height)
        else -> AsyncImage(
            model = File(path),
            contentDescription = "Стикер",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(width, height),
        )
    }
}

@Composable
private fun StickerPlaceholder(width: Dp, height: Dp) {
    Box(
        modifier = Modifier.size(width, height),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = RicqGreen,
            strokeWidth = 2.dp,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun TgsSticker(path: String, width: Dp, height: Dp) {
    val json by produceState<String?>(null, path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                GZIPInputStream(File(path).inputStream()).bufferedReader().use { it.readText() }
            }.getOrNull()
        }
    }
    val composition by rememberLottieComposition(
        LottieCompositionSpec.JsonString(json ?: "{}"),
    )
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = LottieConstants.IterateForever,
    )
    LottieAnimation(
        composition = composition,
        progress = { progress },
        modifier = Modifier.size(width, height),
    )
}

@Composable
private fun PhotoContent(
    manager: TelegramManager,
    message: TgMessageItem,
    onImage: (String) -> Unit,
) {
    val path = rememberLocalFile(manager, message.fileId)
    if (path == null) {
        Box(
            modifier = Modifier
                .widthIn(max = 240.dp)
                .height(170.dp)
                .background(RicqSurface)
                .clip(RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                color = RicqGreen,
                strokeWidth = 2.dp,
                modifier = Modifier.size(24.dp),
            )
        }
    } else {
        AsyncImage(
            model = File(path),
            contentDescription = "Фото",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .widthIn(max = 260.dp)
                .heightIn(max = 340.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { onImage(path) },
        )
    }
}

@Composable
private fun AudioContent(manager: TelegramManager, message: TgMessageItem) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var loading by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    val mine = message.outgoing

    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (mine) RicqOnGreen.copy(alpha = 0.08f) else RicqSurface)
            .clickable {
                if (playing) {
                    runCatching { player?.stop() }
                    runCatching { player?.release() }
                    player = null
                    playing = false
                    return@clickable
                }
                scope.launch {
                    loading = true
                    val path = withContext(Dispatchers.IO) {
                        message.fileId?.let { manager.localFile(it) }
                    }
                    loading = false
                    if (path == null) {
                        Toast.makeText(context, "Не удалось скачать аудио", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    runCatching {
                        val mp = MediaPlayer()
                        mp.setDataSource(path)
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
                    }.onFailure {
                        Toast.makeText(context, "Не удалось включить", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (mine) RicqOnGreen.copy(alpha = 0.12f) else RicqMint),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = if (mine) RicqOnGreen else RicqGreen,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Icon(
                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = if (mine) RicqOnGreen else RicqGreen,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = if (message.kind == "voice") "Голосовое сообщение" else "Аудио",
                style = MaterialTheme.typography.bodyMedium,
                color = if (mine) RicqOnGreen else RicqInk,
            )
            Text(
                text = "${message.duration} сек",
                style = MaterialTheme.typography.bodyMedium,
                color = if (mine) RicqOnGreen.copy(alpha = 0.62f) else RicqMuted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun FileContent(manager: TelegramManager, message: TgMessageItem) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    val mine = message.outgoing

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (mine) RicqOnGreen.copy(alpha = 0.08f) else RicqSurface)
            .clickable {
                val fileId = message.fileId
                if (fileId == null) {
                    Toast.makeText(context, "Файл недоступен", Toast.LENGTH_SHORT).show()
                    return@clickable
                }
                scope.launch {
                    busy = true
                    val path = withContext(Dispatchers.IO) { manager.localFile(fileId) }
                    busy = false
                    if (path == null) {
                        Toast.makeText(context, "Не удалось скачать файл", Toast.LENGTH_SHORT).show()
                    } else {
                        openLocalFile(context, path, message.mime)
                    }
                }
            }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (message.kind == "video") Icons.Default.PlayArrow else Icons.Default.InsertDriveFile,
            contentDescription = null,
            tint = if (mine) RicqOnGreen else RicqGreen,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = message.fileName ?: if (message.kind == "video") "Видео" else "Файл",
                style = MaterialTheme.typography.bodyMedium,
                color = if (mine) RicqOnGreen else RicqInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (busy) {
                    "Загрузка…"
                } else if (message.kind == "video") {
                    "Открыть видео"
                } else {
                    "Открыть файл"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (mine) RicqOnGreen.copy(alpha = 0.62f) else RicqMuted,
                fontSize = 12.sp,
            )
        }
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
