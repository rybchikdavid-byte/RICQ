package com.ricq.app.ui

import android.Manifest
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.ricq.app.AppController
import com.ricq.app.Screen
import com.ricq.app.data.ChatTarget
import com.ricq.app.data.MediaTools
import com.ricq.app.data.Message
import com.ricq.app.data.RicqException
import com.ricq.app.data.userMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun ChatScreen(controller: AppController, target: ChatTarget) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var messages by remember { mutableStateOf<List<Message>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var showAttach by remember { mutableStateOf(false) }
    var showCall by remember { mutableStateOf(false) }
    var viewerUrl by remember { mutableStateOf<String?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableStateOf(0) }

    fun sendText() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        sending = true
        input = ""
        scope.launch {
            try {
                val message = controller.ricq?.send(target.id, "text", text = text)
                if (message != null) {
                    messages = (messages + message)
                        .distinctBy { it.id }
                        .sortedBy { it.createdAt }
                    controller.sounds.sent()
                    error = null
                }
            } catch (e: Exception) {
                error = userMessage(e)
                if (input.isBlank()) input = text
            } finally {
                sending = false
            }
        }
    }

    fun uploadImage(uri: Uri) {
        scope.launch {
            sending = true
            try {
                val bytes = withContext(Dispatchers.IO) {
                    MediaTools.chatImageBytes(context, uri)
                } ?: throw RicqException("image", "Не удалось прочитать фото.")
                val name = withContext(Dispatchers.IO) { MediaTools.fileName(context, uri) }
                val url = controller.api.upload(
                    "ricq-media",
                    "media_${UUID.randomUUID()}.jpg",
                    bytes,
                    "image/jpeg",
                )
                val message = controller.ricq?.send(
                    target.id,
                    "image",
                    mediaUrl = url,
                    mediaName = name,
                    mediaMime = "image/jpeg",
                )
                if (message != null) {
                    messages = (messages + message).distinctBy { it.id }.sortedBy { it.createdAt }
                    controller.sounds.sent()
                }
                error = null
            } catch (e: Exception) {
                error = userMessage(e)
            } finally {
                sending = false
            }
        }
    }

    fun uploadFile(uri: Uri) {
        scope.launch {
            sending = true
            try {
                val mime = withContext(Dispatchers.IO) { MediaTools.mime(context, uri) }
                val name = withContext(Dispatchers.IO) { MediaTools.fileName(context, uri) }
                val bytes = withContext(Dispatchers.IO) { MediaTools.readBytes(context, uri) }
                    ?: throw RicqException("file", "Файл больше 25 МБ или не читается.")
                val extension = name.substringAfterLast('.', "").take(8)
                val objectName = "media_${UUID.randomUUID()}" + if (extension.isBlank()) "" else ".$extension"
                val url = controller.api.upload("ricq-media", objectName, bytes, mime)
                val kind = when {
                    mime.startsWith("video/") -> "video"
                    mime.startsWith("audio/") -> "audio"
                    else -> "file"
                }
                val message = controller.ricq?.send(
                    target.id,
                    kind,
                    mediaUrl = url,
                    mediaName = name,
                    mediaMime = mime,
                )
                if (message != null) {
                    messages = (messages + message).distinctBy { it.id }.sortedBy { it.createdAt }
                    controller.sounds.sent()
                }
                error = null
            } catch (e: Exception) {
                error = userMessage(e)
            } finally {
                sending = false
            }
        }
    }

    fun uploadVoice(file: java.io.File, seconds: Int) {
        scope.launch {
            sending = true
            try {
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                val url = controller.api.upload(
                    "ricq-media",
                    "voice_${UUID.randomUUID()}.m4a",
                    bytes,
                    "audio/mp4",
                )
                val message = controller.ricq?.send(
                    target.id,
                    "audio",
                    mediaUrl = url,
                    mediaName = "voice.m4a",
                    mediaMime = "audio/mp4",
                    mediaDuration = seconds,
                )
                if (message != null) {
                    messages = (messages + message).distinctBy { it.id }.sortedBy { it.createdAt }
                    controller.sounds.sent()
                }
                error = null
            } catch (e: Exception) {
                error = userMessage(e)
            } finally {
                sending = false
                file.delete()
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri -> if (uri != null) uploadImage(uri) }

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
        controller.ricq?.let { runCatching { it.markRead(target.id) } }
        var firstLoad = true
        while (isActive) {
            try {
                val fresh = controller.ricq?.messages(target.id).orEmpty()
                val known = messages.map { it.id }.toSet()
                val incoming = !firstLoad && fresh.any { it.id !in known && !it.mine }
                if (fresh.isNotEmpty()) {
                    val merged = (messages + fresh)
                        .distinctBy { it.id }
                        .sortedBy { it.createdAt }
                    if (merged != messages) messages = merged
                    if (incoming) controller.sounds.incoming()
                }
                firstLoad = false
                loading = false
                error = null
                runCatching { controller.ricq?.markRead(target.id) }
            } catch (e: Exception) {
                if (messages.isEmpty()) error = userMessage(e)
            }
            delay(2000)
        }
    }

    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    LaunchedEffect(recording) {
        while (recording) {
            delay(1000)
            recordSeconds += 1
        }
    }

    DisposableEffect(Unit) {
        onDispose { controller.recorder.cancel() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .imePadding(),
    ) {
        RicqTopBar(
            title = target.title,
            subtitle = target.uin?.let { "UIN $it" } ?: "личный чат",
            onBack = { controller.screen = Screen.Home },
            actions = {
                IconButton(onClick = { showCall = true }) {
                    Icon(Icons.Default.Call, contentDescription = "Позвонить", tint = RicqGreen)
                }
            },
        )

        Box(Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                items(messages.asReversed(), key = { it.id }) { message ->
                    MessageBubble(message) { url -> viewerUrl = url }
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

        if (recording) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFFFEEF0))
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
                Text(
                    text = "Нажмите ■ чтобы отправить",
                    color = RicqMuted,
                    fontSize = 11.sp,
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
                IconButton(onClick = { showAttach = true }) {
                    Icon(Icons.Default.AttachFile, contentDescription = "Прикрепить", tint = RicqGreen)
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(4000) },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(if (recording) "Идёт запись…" else "Сообщение")
                    },
                    enabled = !recording,
                    maxLines = 5,
                    shape = RoundedCornerShape(24.dp),
                )
                Spacer(Modifier.width(6.dp))
                if (input.isNotBlank() && !recording) {
                    IconButton(
                        onClick = { sendText() },
                        enabled = !sending,
                    ) {
                        Icon(
                            Icons.Default.Send,
                            contentDescription = "Отправить",
                            tint = if (sending) RicqMuted else RicqGreen,
                        )
                    }
                } else {
                    IconButton(onClick = { toggleRecording() }) {
                        Icon(
                            if (recording) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (recording) "Отправить голосовое" else "Записать голосовое",
                            tint = if (recording) RicqRed else RicqGreen,
                        )
                    }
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
                    AttachOption("Фото", "Картинка из галереи") {
                        showAttach = false
                        photoPicker.launch("image/*")
                    }
                    AttachOption("Файл", "Документ, видео или аудио до 25 МБ") {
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
        AlertDialog(
            onDismissRequest = { showCall = false },
            title = { Text("Звонки в RICQ") },
            text = {
                Text(
                    "Аудио- и видеозвонки появятся в следующем обновлении: " +
                        "мы делаем их через Telegram (tgcalls). " +
                        "Сообщения, фото, файлы и голосовые уже работают.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showCall = false }) {
                    Text("Понятно", color = RicqGreen)
                }
            },
        )
    }

    if (viewerUrl != null) {
        Dialog(
            onDismissRequest = { viewerUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { viewerUrl = null },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = viewerUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun AttachOption(title: String, subtitle: String, onClick: () -> Unit) {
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
            Icon(
                if (title == "Фото") Icons.Default.Photo else Icons.Default.InsertDriveFile,
                contentDescription = null,
                tint = RicqGreen,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = RicqInk)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = RicqMuted)
        }
    }
}

@Composable
private fun MessageBubble(message: Message, onImage: (String) -> Unit) {
    val mine = message.mine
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
                if (message.kind == "image" && !message.mediaUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = message.mediaUrl,
                        contentDescription = "Фото",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .widthIn(max = 250.dp)
                            .heightIn(max = 320.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onImage(message.mediaUrl) },
                    )
                }
                if (message.kind == "audio") {
                    AudioBubble(message)
                }
                if (message.kind == "file" || message.kind == "video") {
                    FileBubble(message)
                }
                if (!message.text.isNullOrBlank()) {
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
                        text = formatClock(message.createdAt),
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
private fun FileBubble(message: Message) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (message.mine) Color.White.copy(alpha = 0.65f) else RicqSurface)
            .clickable {
                message.mediaUrl?.let { url ->
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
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
                text = message.mediaName ?: if (message.kind == "video") "Видео" else "Файл",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (message.kind == "video") "Открыть видео" else "Открыть файл",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun AudioBubble(message: Message) {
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
            .background(if (message.mine) Color.White.copy(alpha = 0.65f) else RicqSurface)
            .clickable {
                if (playing) {
                    runCatching { player?.stop() }
                    runCatching { player?.release() }
                    player = null
                    playing = false
                } else {
                    val url = message.mediaUrl ?: return@clickable
                    runCatching {
                        val mp = MediaPlayer()
                        mp.setDataSource(url)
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
                        playing = false
                        player = null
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
            Icon(
                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (playing) "Пауза" else "Слушать",
                tint = Color.White,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = "Голосовое сообщение",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqInk,
            )
            Text(
                text = "${message.mediaDuration ?: 0} сек",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
                fontSize = 12.sp,
            )
        }
    }
}
