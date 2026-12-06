package com.ricq.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ricq.app.AppController
import com.ricq.app.data.CallPhase
import com.ricq.app.data.CallUiState
import com.ricq.app.data.TelegramManager
import kotlinx.coroutines.delay

@Composable
fun CallOverlay(controller: AppController) {
    val call by controller.calls.state.collectAsState()
    val remote by controller.calls.remoteFrame.collectAsState()
    val local by controller.calls.localFrame.collectAsState()
    val current = call ?: return
    val context = LocalContext.current
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val mic = result[Manifest.permission.RECORD_AUDIO]
            ?: hasPermission(context, Manifest.permission.RECORD_AUDIO)
        val camera = result[Manifest.permission.CAMERA]
            ?: hasPermission(context, Manifest.permission.CAMERA)
        if (!mic) {
            Toast.makeText(
                context,
                "Без микрофона звонок невозможен",
                Toast.LENGTH_LONG,
            ).show()
            return@rememberLauncherForActivityResult
        }
        val state = controller.calls.state.value
        if (state != null && state.isVideo && !camera) {
            controller.calls.setVideoEnabled(false)
            Toast.makeText(
                context,
                "Камера недоступна — продолжаем со звуком",
                Toast.LENGTH_SHORT,
            ).show()
        }
        afterPermission?.invoke()
        afterPermission = null
    }

    fun acceptWithPermissions() {
        val state = controller.calls.state.value ?: return
        val needed = mutableListOf<String>()
        if (!hasPermission(context, Manifest.permission.RECORD_AUDIO)) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (state.isVideo && !hasPermission(context, Manifest.permission.CAMERA)) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            !hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isEmpty()) {
            controller.calls.accept()
        } else {
            afterPermission = { controller.calls.accept() }
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    BackHandler(enabled = true) { }

    CallScreen(
        manager = controller.telegram,
        call = current,
        remote = remote,
        local = local,
        onAccept = { acceptWithPermissions() },
        onDecline = { controller.calls.decline() },
        onHangup = { controller.calls.hangup() },
        onMute = { controller.calls.toggleMute() },
        onSpeaker = { controller.calls.toggleSpeaker() },
        onVideo = { controller.calls.setVideoEnabled(!current.videoEnabled) },
    )
}

@Composable
private fun CallScreen(
    manager: TelegramManager,
    call: CallUiState,
    remote: Bitmap?,
    local: Bitmap?,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onHangup: () -> Unit,
    onMute: () -> Unit,
    onSpeaker: () -> Unit,
    onVideo: () -> Unit,
) {
    val showRemote = call.phase == CallPhase.Active &&
        call.isVideo &&
        remote != null

    Box(Modifier.fillMaxSize().background(RicqBg)) {
        if (showRemote) {
            Image(
                bitmap = remote!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.55f),
                            0.28f to Color.Transparent,
                            0.66f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.72f),
                        ),
                    ),
            )
        } else {
            GlowBackground(animated = true) { }
        }

        Column(Modifier.fillMaxSize()) {
            CallHeader(call)
            Spacer(Modifier.weight(1f))
            if (call.phase == CallPhase.Ended) {
                EndedBlock(call)
            } else if (call.phase == CallPhase.Incoming) {
                IncomingControls(call, manager, onAccept, onDecline)
            } else {
                ActiveControls(call, manager, onMute, onSpeaker, onVideo, onHangup)
            }
            Spacer(Modifier.height(38.dp))
        }

        if (call.phase == CallPhase.Active && call.videoEnabled && local != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 82.dp, end = 14.dp)
                    .size(width = 106.dp, height = 148.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                        width = 1.dp,
                        color = RicqGreen.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(18.dp),
                    )
                    .graphicsLayer { scaleX = -1f },
            ) {
                Image(
                    bitmap = local.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun CallHeader(call: CallUiState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 26.dp, start = 22.dp, end = 22.dp),
    ) {
        Text(
            text = call.name,
            style = MaterialTheme.typography.headlineMedium,
            color = RicqInk,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        val subtitle = when {
            call.phase == CallPhase.Active -> callTimer(call.startedAt, call.phase)
            call.phase == CallPhase.Ended -> call.status
            call.phase == CallPhase.Incoming -> call.status
            else -> call.status.ifBlank { "Соединение…" }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (call.phase == CallPhase.Active) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(RicqGreen),
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = if (call.phase == CallPhase.Active) RicqGreen else RicqMuted,
            )
        }
        if (call.emojis.isNotEmpty() && call.phase == CallPhase.Active) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = call.emojis.joinToString("  "),
                fontSize = 20.sp,
                color = RicqInk,
            )
        }
    }
}

@Composable
private fun IncomingControls(
    call: CallUiState,
    manager: TelegramManager,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IncomingAvatar(call, manager)
        Spacer(Modifier.height(30.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(RicqRed)
                        .clickable(onClick = onDecline),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.CallEnd,
                        contentDescription = "Отклонить",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("Отклонить", color = RicqMuted, fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AcceptPulse {
                    Box(
                        modifier = Modifier
                            .size(82.dp)
                            .clip(CircleShape)
                            .background(RicqGreen)
                            .clickable(onClick = onAccept),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Call,
                            contentDescription = "Принять",
                            tint = RicqOnGreen,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Принять", color = RicqGreen, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (call.isVideo) "Видеозвонок Telegram" else "Аудиозвонок Telegram",
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun IncomingAvatar(call: CallUiState, manager: TelegramManager) {
    val transition = rememberInfiniteTransition(label = "incoming")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "incomingPulse",
    )
    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(196.dp)
                .graphicsLayer {
                    scaleX = pulse
                    scaleY = pulse
                    alpha = 0.5f
                }
                .clip(CircleShape)
                .background(RicqGreen.copy(alpha = 0.10f))
                .border(1.dp, RicqGreen.copy(alpha = 0.25f), CircleShape),
        )
        Box(
            modifier = Modifier
                .size(148.dp)
                .clip(CircleShape)
                .border(2.dp, RicqGreen.copy(alpha = 0.65f), CircleShape)
                .padding(5.dp),
        ) {
            TgAvatar(manager, call.photoId, call.name, size = 138.dp)
        }
    }
}

@Composable
private fun AcceptPulse(content: @Composable () -> Unit) {
    val transition = rememberInfiniteTransition(label = "accept")
    val glow by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "acceptGlow",
    )
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(112.dp)
                .clip(CircleShape)
                .background(RicqGreen.copy(alpha = 0.12f * glow)),
        )
        content()
    }
}

@Composable
private fun ActiveControls(
    call: CallUiState,
    manager: TelegramManager,
    onMute: () -> Unit,
    onSpeaker: () -> Unit,
    onVideo: () -> Unit,
    onHangup: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (call.phase != CallPhase.Active) {
            AvatarBlock(call, manager)
            Spacer(Modifier.height(26.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CallControl(
                icon = if (call.muted) Icons.Default.MicOff else Icons.Default.Mic,
                label = if (call.muted) "Без звука" else "Микрофон",
                active = call.muted,
                onClick = onMute,
            )
            Spacer(Modifier.width(22.dp))
            CallControl(
                icon = if (call.speaker) Icons.Default.VolumeUp else Icons.Default.VolumeDown,
                label = "Динамик",
                active = call.speaker,
                onClick = onSpeaker,
            )
            if (call.isVideo) {
                Spacer(Modifier.width(22.dp))
                CallControl(
                    icon = if (call.videoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                    label = "Видео",
                    active = call.videoEnabled,
                    onClick = onVideo,
                )
            }
        }
        Spacer(Modifier.height(26.dp))
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(RicqRed)
                .clickable(onClick = onHangup),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.CallEnd,
                contentDescription = "Завершить",
                tint = Color.White,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (call.phase == CallPhase.Outgoing) "Отменить" else "Завершить",
            color = RicqMuted,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun AvatarBlock(call: CallUiState, manager: TelegramManager) {
    val transition = rememberInfiniteTransition(label = "callAvatar")
    val scale by transition.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "avatarScale",
    )
    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(170.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(RicqGreen.copy(alpha = 0.07f))
                .border(1.dp, RicqGreen.copy(alpha = 0.22f), CircleShape),
        )
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(CircleShape)
                .border(1.5.dp, RicqGreen.copy(alpha = 0.55f), CircleShape)
                .padding(4.dp),
        ) {
            TgAvatar(manager, call.photoId, call.name, size = 124.dp)
        }
    }
}

@Composable
private fun EndedBlock(call: CallUiState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = call.status.ifBlank { "Звонок завершён" },
            style = MaterialTheme.typography.headlineMedium,
            color = RicqInk,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "RICQ · Telegram",
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
        )
    }
}

@Composable
private fun CallControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(
                    if (active) RicqGreen else RicqSurface.copy(alpha = 0.82f),
                )
                .border(
                    width = 1.dp,
                    color = if (active) Color.Transparent else RicqLine,
                    shape = CircleShape,
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (active) RicqOnGreen else RicqInk,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            color = if (active) RicqGreen else RicqMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun callTimer(startedAt: Long, phase: CallPhase): String {
    val seconds by produceState(0L, startedAt, phase) {
        if (startedAt <= 0 || phase != CallPhase.Active) {
            value = 0L
            return@produceState
        }
        while (true) {
            value = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }
    return formatCallDuration(seconds)
}

private fun formatCallDuration(total: Long): String {
    val seconds = total % 60
    val minutes = (total / 60) % 60
    val hours = total / 3600
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private fun hasPermission(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) ==
        PackageManager.PERMISSION_GRANTED
}
