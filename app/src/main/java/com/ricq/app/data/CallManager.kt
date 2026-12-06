package com.ricq.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.ricq.app.R
import io.github.pytgcalls.ConnectionState
import io.github.pytgcalls.NTgCalls
import io.github.pytgcalls.media.AudioDescription
import io.github.pytgcalls.media.MediaDescription
import io.github.pytgcalls.media.MediaSource
import io.github.pytgcalls.media.StreamDevice
import io.github.pytgcalls.media.StreamMode
import io.github.pytgcalls.media.VideoDescription
import io.github.pytgcalls.p2p.RTCServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

enum class CallPhase { Incoming, Outgoing, Connecting, Active, Ended }

data class CallUiState(
    val callId: Int,
    val userId: Long,
    val name: String,
    val photoId: Int?,
    val isVideo: Boolean,
    val isOutgoing: Boolean,
    val phase: CallPhase,
    val muted: Boolean = false,
    val speaker: Boolean = false,
    val videoEnabled: Boolean = false,
    val startedAt: Long = 0L,
    val status: String = "",
    val emojis: List<String> = emptyList(),
    val error: String? = null,
)

/**
 * Native Telegram 1:1 calls: TDLib does the signalling and the Diffie-Hellman
 * exchange, ntgcalls (libwebrtc) carries the audio and video. The two are
 * bridged through [TdApi.SendCallSignalingData] / [TdApi.UpdateNewCallSignalingData].
 */
class CallManager(
    private val context: Context,
    private val prefs: AppPrefs,
    private val telegram: TelegramManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(AudioManager::class.java)

    private val _state = MutableStateFlow<CallUiState?>(null)
    val state: StateFlow<CallUiState?> = _state

    private val _remoteFrame = MutableStateFlow<Bitmap?>(null)
    val remoteFrame: StateFlow<Bitmap?> = _remoteFrame

    private val _localFrame = MutableStateFlow<Bitmap?>(null)
    val localFrame: StateFlow<Bitmap?> = _localFrame

    private var engine: NTgCalls? = null
    private var engineFailed = false
    private var callId = 0
    private var peerId = 0L
    private var isOutgoing = false
    private var isVideo = false
    private var connected = false
    private var readyHandled = false
    private var startedAt = 0L
    private var muted = false
    private var speaker = false
    private var videoEnabled = false
    private var name = ""
    private var photoId: Int? = null

    private var ringtone: MediaPlayer? = null
    private var outgoingRing: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var focusRequest: AudioFocusRequest? = null
    private var endJob: Job? = null

    private val ignoredCalls = HashSet<Int>()
    private val frameBusy = AtomicBoolean(false)
    private var remoteA: Bitmap? = null
    private var remoteB: Bitmap? = null
    private var remoteUseA = true
    private var localA: Bitmap? = null
    private var localB: Bitmap? = null
    private var localUseA = true
    private var lastRemoteAt = 0L
    private var lastLocalAt = 0L

    private var notificationKey: String? = null

    init {
        // libwebrtc needs the Android application context before any audio or
        // camera device is opened; ntgcalls does not set it itself.
        runCatching {
            val utils = Class.forName("org.webrtc.ContextUtils")
            utils.getMethod("initialize", Context::class.java)
                .invoke(null, context.applicationContext)
        }.onFailure { Log.w(TAG, "webrtc context init failed", it) }
        scope.launch {
            telegram.callUpdates.collect { update -> handleUpdate(update) }
        }
        scope.launch {
            _state.collect { syncNotification(it) }
        }
    }

    private fun syncNotification(state: CallUiState?) {
        val key = when {
            state == null -> "none"
            state.phase == CallPhase.Ended -> "ended"
            state.phase == CallPhase.Incoming -> "in:${state.userId}:${state.isVideo}:${state.name}"
            else -> "call:${state.userId}:${state.isVideo}:${state.name}"
        }
        if (key == notificationKey) return
        notificationKey = key
        when {
            state == null || state.phase == CallPhase.Ended -> CallService.stop(context)
            state.phase == CallPhase.Incoming ->
                CallService.incoming(context, state.name, state.isVideo)
            else -> CallService.start(context, state.name, state.isVideo)
        }
    }

    private fun handleUpdate(update: TdApi.Update) {
        when (update) {
            is TdApi.UpdateCall -> onCall(update.call)
            is TdApi.UpdateNewCallSignalingData -> {
                if (update.callId == callId && callId != 0) {
                    val data = update.data
                    val e = engine ?: return
                    val key = peerId
                    scope.launch {
                        runCatching { e.sendSignalingData(key, data) }
                            .onFailure { Log.w(TAG, "signaling in failed", it) }
                    }
                }
            }
            else -> Unit
        }
    }

    private fun onCall(call: TdApi.Call) {
        if (call.id in ignoredCalls) {
            if (call.state is TdApi.CallStateDiscarded || call.state is TdApi.CallStateError) {
                ignoredCalls.remove(call.id)
            }
            return
        }
        if (_state.value?.phase == CallPhase.Ended) return

        val current = _state.value
        if (current == null) {
            if (callId != 0) return
            if (call.state is TdApi.CallStateDiscarded || call.state is TdApi.CallStateError) return
            adopt(call)
        } else if (call.userId != current.userId) {
            if (!call.isOutgoing && call.state is TdApi.CallStatePending) {
                scope.launch { telegram.discardCall(call.id, false, 0, call.isVideo) }
            }
            return
        } else if (callId == 0) {
            callId = call.id
            updateState { it.copy(callId = call.id) }
        } else if (call.id != callId) {
            return
        }

        when (val s = call.state) {
            is TdApi.CallStatePending -> {
                if (call.isOutgoing) {
                    updateState {
                        it.copy(phase = CallPhase.Outgoing, status = "Гудки…")
                    }
                    startOutgoingRing()
                } else {
                    if (current?.phase != CallPhase.Incoming) {
                        _state.value = CallUiState(
                            callId = call.id,
                            userId = call.userId,
                            name = name.ifBlank { "Telegram" },
                            photoId = photoId,
                            isVideo = call.isVideo,
                            isOutgoing = false,
                            phase = CallPhase.Incoming,
                            speaker = call.isVideo,
                            videoEnabled = call.isVideo,
                            status = if (call.isVideo) {
                                "Входящий видеозвонок"
                            } else {
                                "Входящий звонок"
                            },
                        )
                    }
                    startRingtone()
                }
            }
            is TdApi.CallStateExchangingKeys -> {
                stopRingtones()
                updateState { it.copy(phase = CallPhase.Connecting, status = "Соединение…") }
            }
            is TdApi.CallStateReady -> {
                stopRingtones()
                updateState {
                    it.copy(
                        phase = CallPhase.Connecting,
                        status = "Соединение…",
                        emojis = s.emojis?.toList().orEmpty(),
                    )
                }
                connect(s)
            }
            is TdApi.CallStateHangingUp -> {
                updateState { it.copy(status = "Завершение…") }
            }
            is TdApi.CallStateDiscarded -> {
                finish(reasonText(s.reason))
            }
            is TdApi.CallStateError -> {
                finish("Ошибка звонка: ${s.error?.message ?: "неизвестно"}")
            }
            else -> Unit
        }
    }

    private fun adopt(call: TdApi.Call) {
        callId = call.id
        peerId = call.userId
        isOutgoing = call.isOutgoing
        isVideo = call.isVideo
        videoEnabled = call.isVideo
        connected = false
        readyHandled = false
        startedAt = 0L
        muted = false
        speaker = call.isVideo
        _state.value = CallUiState(
            callId = call.id,
            userId = call.userId,
            name = name.ifBlank { "Telegram" },
            photoId = photoId,
            isVideo = call.isVideo,
            isOutgoing = call.isOutgoing,
            phase = if (call.isOutgoing) CallPhase.Outgoing else CallPhase.Incoming,
            speaker = call.isVideo,
            videoEnabled = call.isVideo,
            status = if (call.isOutgoing) "Соединение…" else {
                if (call.isVideo) "Входящий видеозвонок" else "Входящий звонок"
            },
        )
        scope.launch { fillPeer(call.userId) }
    }

    private suspend fun fillPeer(userId: Long) {
        val profile = telegram.peerProfile(userId) ?: return
        name = profile.name
        photoId = profile.photoId
        updateState {
            if (it.userId == userId) {
                it.copy(name = profile.name, photoId = profile.photoId)
            } else {
                it
            }
        }
    }

    fun startOutgoing(userId: Long, peerName: String, peerPhotoId: Int?, video: Boolean) {
        if (_state.value != null) return
        callId = 0
        peerId = userId
        name = peerName
        photoId = peerPhotoId
        isOutgoing = true
        isVideo = video
        videoEnabled = video
        connected = false
        readyHandled = false
        startedAt = 0L
        muted = false
        speaker = video
        ignoredCalls.clear()
        _state.value = CallUiState(
            callId = 0,
            userId = userId,
            name = peerName,
            photoId = peerPhotoId,
            isVideo = video,
            isOutgoing = true,
            phase = CallPhase.Outgoing,
            speaker = video,
            videoEnabled = video,
            status = "Соединение…",
        )
        startAudio()
        startOutgoingRing()
        scope.launch {
            val protocol = callProtocol()
            if (protocol == null) {
                finish("Звонки недоступны на этом устройстве")
                return@launch
            }
            val id = telegram.createCall(userId, protocol, video)
            if (id == null) {
                finish("Не удалось начать звонок")
                return@launch
            }
            callId = id
            updateState { it.copy(callId = id) }
        }
    }

    fun accept() {
        val s = _state.value ?: return
        if (s.phase != CallPhase.Incoming) return
        stopRingtones()
        startAudio()
        speaker = s.isVideo
        applySpeaker()
        updateState {
            it.copy(
                phase = CallPhase.Connecting,
                status = "Соединение…",
                speaker = s.isVideo,
                videoEnabled = s.isVideo && s.videoEnabled,
            )
        }
        scope.launch {
            val protocol = callProtocol()
            if (protocol == null) {
                finish("Звонки недоступны на этом устройстве")
                return@launch
            }
            val accepted = telegram.acceptCall(callId, protocol)
            if (!accepted) {
                finish("Не удалось принять звонок")
            }
        }
    }

    fun decline() {
        if (callId == 0) {
            clearNow()
            return
        }
        stopRingtones()
        ignoredCalls.add(callId)
        scope.launch { telegram.discardCall(callId, false, 0, isVideo) }
        endSession("Звонок отклонён", showEnded = false)
    }

    fun hangup() {
        val duration = if (startedAt > 0) {
            ((System.currentTimeMillis() - startedAt) / 1000L).toInt()
        } else {
            0
        }
        if (callId != 0) {
            ignoredCalls.add(callId)
            scope.launch { telegram.discardCall(callId, true, duration, isVideo) }
        }
        endSession("Звонок завершён", showEnded = true)
    }

    fun toggleMute() {
        if (callId == 0) return
        muted = !muted
        updateState { it.copy(muted = muted) }
        val e = engine ?: return
        val key = peerId
        scope.launch {
            runCatching {
                if (muted) e.mute(key) else e.unmute(key)
            }.onFailure { Log.w(TAG, "mute failed", it) }
        }
    }

    fun toggleSpeaker() {
        speaker = !speaker
        applySpeaker()
        updateState { it.copy(speaker = speaker) }
    }

    fun setVideoEnabled(enabled: Boolean) {
        if (!isVideo) return
        videoEnabled = enabled
        updateState { it.copy(videoEnabled = enabled) }
        if (!enabled) _localFrame.value = null
        val e = engine ?: return
        val key = peerId
        scope.launch {
            runCatching { setCapture(e, key) }
                .onFailure { Log.w(TAG, "video toggle failed", it) }
        }
    }

    private fun connect(ready: TdApi.CallStateReady) {
        if (readyHandled || connected) return
        readyHandled = true
        val e = ensureEngine()
        if (e == null) {
            finish("Звонки недоступны на этом устройстве")
            return
        }
        val key = peerId
        val outgoing = isOutgoing
        scope.launch {
            try {
                e.createP2pCall(key)
                setCapture(e, key)
                e.skipExchange(key, ready.encryptionKey, outgoing)
                val servers = ready.servers?.mapNotNull { toRtc(it) }.orEmpty()
                if (servers.isEmpty()) {
                    finish("Нет серверов для звонка")
                    return@launch
                }
                e.connectP2p(
                    key,
                    servers,
                    negotiate(ready.protocol),
                    ready.allowP2p,
                    normalizeCustom(ready.customParameters),
                )
                setPlayback(e, key)
            } catch (t: Throwable) {
                Log.e(TAG, "connect failed", t)
                finish("Не удалось соединить звонок")
            }
        }
    }

    private fun ensureEngine(): NTgCalls? {
        engine?.let { return it }
        if (engineFailed) return null
        return try {
            val e = NTgCalls()
            e.onSignalingData { id, data ->
                if (id == peerId && callId != 0) {
                    val cid = callId
                    scope.launch { telegram.sendCallSignaling(cid, data) }
                }
            }
            e.onConnectionChange { id, info ->
                if (id == peerId) onConnection(info.state)
            }
            e.onFrames { id, mode, device, frames ->
                if (id == peerId) onFrames(mode, device, frames)
            }
            engine = e
            e
        } catch (t: Throwable) {
            engineFailed = true
            Log.e(TAG, "ntgcalls init failed", t)
            null
        }
    }

    private fun onConnection(state: ConnectionState) {
        when (state) {
            ConnectionState.CONNECTED -> {
                if (connected) return
                connected = true
                startedAt = System.currentTimeMillis()
                updateState {
                    it.copy(
                        phase = CallPhase.Active,
                        startedAt = startedAt,
                        status = "В сети",
                        speaker = speaker,
                    )
                }
                val e = engine
                val key = peerId
                if (e != null) {
                    scope.launch {
                        runCatching { e.unmute(key) }
                        runCatching { e.resume(key) }
                    }
                }
                applySpeaker()
            }
            ConnectionState.CONNECTING -> {
                updateState {
                    if (it.phase == CallPhase.Active) it else it.copy(status = "Соединение…")
                }
            }
            ConnectionState.FAILED,
            ConnectionState.TIMEOUT,
            ConnectionState.CLOSED,
            -> {
                if (connected) {
                    finish("Соединение потеряно")
                } else if (_state.value != null) {
                    finish("Не удалось соединиться")
                }
            }
        }
    }

    private fun onFrames(mode: StreamMode, device: StreamDevice, frames: List<io.github.pytgcalls.models.Frame>) {
        if (frames.isEmpty()) return
        if (device != StreamDevice.CAMERA && device != StreamDevice.SCREEN) return
        val frame = frames.lastOrNull() ?: return
        val data = frame.data ?: return
        val info = frame.frame_data ?: return
        val width = info.width
        val height = info.height
        if (width < 2 || height < 2) return
        val local = mode == StreamMode.CAPTURE
        val now = System.currentTimeMillis()
        if (local && now - lastLocalAt < 90) return
        if (!local && now - lastRemoteAt < 55) return
        if (local) lastLocalAt = now else lastRemoteAt = now
        if (!frameBusy.compareAndSet(false, true)) return
        try {
            val argb = i420ToArgb(data, width, height) ?: return
            val rotation = info.rotation?.ordinal ?: 0
            if (local) {
                publishLocal(argb, width, height, rotation)
            } else {
                publishRemote(argb, width, height, rotation)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "frame failed", t)
        } finally {
            frameBusy.set(false)
        }
    }

    private fun i420ToArgb(data: ByteArray, width: Int, height: Int): IntArray? {
        val ySize = width * height
        val uvSize = ySize / 4
        if (data.size < ySize + uvSize * 2) return null
        val out = IntArray(ySize)
        val vOffset = ySize + uvSize
        var index = 0
        for (y in 0 until height) {
            val yRow = y * width
            val uvRow = (y / 2) * (width / 2)
            for (x in 0 until width) {
                val yv = data[yRow + x].toInt() and 0xFF
                val uvIndex = uvRow + (x / 2)
                val u = (data[ySize + uvIndex].toInt() and 0xFF) - 128
                val v = (data[vOffset + uvIndex].toInt() and 0xFF) - 128
                val r = (yv + 1.402f * v).roundToInt().coerceIn(0, 255)
                val g = (yv - 0.344136f * u - 0.714136f * v).roundToInt().coerceIn(0, 255)
                val b = (yv + 1.772f * u).roundToInt().coerceIn(0, 255)
                out[index++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }

    private fun publishRemote(argb: IntArray, width: Int, height: Int, rotation: Int) {
        if (rotation != 0) {
            val base = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            base.setPixels(argb, 0, width, 0, 0, width, height)
            val matrix = Matrix().apply { postRotate(rotation * 90f) }
            val rotated = Bitmap.createBitmap(base, 0, 0, width, height, matrix, true)
            base.recycle()
            _remoteFrame.value = rotated
            return
        }
        var bitmap = if (remoteUseA) remoteA else remoteB
        if (bitmap == null || bitmap.width != width || bitmap.height != height) {
            bitmap?.recycle()
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            if (remoteUseA) remoteA = bitmap else remoteB = bitmap
        }
        bitmap.setPixels(argb, 0, width, 0, 0, width, height)
        remoteUseA = !remoteUseA
        _remoteFrame.value = bitmap
    }

    private fun publishLocal(argb: IntArray, width: Int, height: Int, rotation: Int) {
        if (rotation != 0) {
            val base = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            base.setPixels(argb, 0, width, 0, 0, width, height)
            val matrix = Matrix().apply { postRotate(rotation * 90f) }
            val rotated = Bitmap.createBitmap(base, 0, 0, width, height, matrix, true)
            base.recycle()
            _localFrame.value = rotated
            return
        }
        var bitmap = if (localUseA) localA else localB
        if (bitmap == null || bitmap.width != width || bitmap.height != height) {
            bitmap?.recycle()
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            if (localUseA) localA = bitmap else localB = bitmap
        }
        bitmap.setPixels(argb, 0, width, 0, 0, width, height)
        localUseA = !localUseA
        _localFrame.value = bitmap
    }

    private fun setCapture(e: NTgCalls, key: Long) {
        val mic = AudioDescription(MediaSource.DEVICE, 48000, 2, "", false)
        val camera = if (videoEnabled) {
            VideoDescription(MediaSource.DEVICE, 640, 480, 30, "", false)
        } else {
            null
        }
        e.setStreamSources(
            key,
            StreamMode.CAPTURE,
            MediaDescription(mic, null, camera, null),
        )
    }

    private fun setPlayback(e: NTgCalls, key: Long) {
        val speakerDescription = AudioDescription(MediaSource.DEVICE, 48000, 2, "", false)
        val camera = if (isVideo) {
            VideoDescription(MediaSource.EXTERNAL, 640, 480, 30, "", true)
        } else {
            null
        }
        e.setStreamSources(
            key,
            StreamMode.PLAYBACK,
            MediaDescription(null, speakerDescription, camera, null),
        )
    }

    private fun toRtc(server: TdApi.CallServer): RTCServer? {
        return when (val type = server.type) {
            is TdApi.CallServerTypeTelegramReflector -> RTCServer(
                server.id,
                server.ipAddress,
                server.ipv6Address,
                server.port,
                "",
                "",
                true,
                false,
                type.isTcp,
                type.peerTag,
            )
            is TdApi.CallServerTypeWebrtc -> RTCServer(
                server.id,
                server.ipAddress,
                server.ipv6Address,
                server.port,
                type.username,
                type.password,
                type.supportsTurn,
                type.supportsStun,
                false,
                byteArrayOf(),
            )
            else -> null
        }
    }

    private fun negotiate(protocol: TdApi.CallProtocol?): List<String> {
        val ours = runCatching { NTgCalls.getProtocol().library_versions }
            .getOrNull()
            .orEmpty()
            .ifEmpty { listOf("13.0.0", "12.0.0", "9.0.0", "8.0.0") }
        val theirs = protocol?.libraryVersions
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val overlap = ours.filter { theirs.contains(it) }
        return overlap.ifEmpty { ours }
    }

    private fun normalizeCustom(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return "{}"
        return if (text.startsWith("{") && text.endsWith("}")) text else "{}"
    }

    private fun callProtocol(): TdApi.CallProtocol? {
        return try {
            val protocol = NTgCalls.getProtocol()
            TdApi.CallProtocol(
                protocol.udp_p2p,
                protocol.udp_reflector,
                protocol.min_layer,
                protocol.max_layer,
                protocol.library_versions.toTypedArray(),
            )
        } catch (t: Throwable) {
            Log.e(TAG, "protocol failed", t)
            null
        }
    }

    private fun reasonText(reason: TdApi.CallDiscardReason?): String {
        return when (reason) {
            is TdApi.CallDiscardReasonMissed -> "Пропущенный звонок"
            is TdApi.CallDiscardReasonDeclined -> "Звонок отклонён"
            is TdApi.CallDiscardReasonDisconnected -> "Соединение прервано"
            is TdApi.CallDiscardReasonHungUp -> "Звонок завершён"
            is TdApi.CallDiscardReasonUpgradeToGroupCall -> "Звонок перешёл в групповой"
            else -> "Звонок завершён"
        }
    }

    private fun finish(message: String) {
        if (_state.value == null) return
        if (callId != 0) ignoredCalls.add(callId)
        endSession(message, showEnded = true)
    }

    private fun endSession(message: String, showEnded: Boolean) {
        stopRingtones()
        stopVibration()
        if (callId != 0) {
            val key = peerId
            val e = engine
            if (e != null) {
                scope.launch { runCatching { e.stop(key) } }
            }
        }
        stopAudio()
        connected = false
        readyHandled = false
        val current = _state.value
        if (current == null) {
            clearNow()
            return
        }
        if (!showEnded) {
            clearNow()
            return
        }
        _state.value = current.copy(
            phase = CallPhase.Ended,
            status = message,
            error = null,
            startedAt = current.startedAt,
        )
        endJob?.cancel()
        endJob = scope.launch {
            delay(2400)
            if (_state.value?.callId == current.callId) clearNow()
        }
    }

    private fun clearNow() {
        _state.value = null
        _remoteFrame.value = null
        _localFrame.value = null
        remoteA?.recycle()
        remoteB?.recycle()
        localA?.recycle()
        localB?.recycle()
        remoteA = null
        remoteB = null
        localA = null
        localB = null
        callId = 0
        peerId = 0L
        startedAt = 0L
        connected = false
        readyHandled = false
        muted = false
        videoEnabled = false
        name = ""
        photoId = null
        isOutgoing = false
        isVideo = false
    }

    private fun updateState(block: (CallUiState) -> CallUiState) {
        val current = _state.value ?: return
        _state.value = block(current)
    }

    private fun startAudio() {
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener { }
                .build()
            focusRequest = request
            audioManager.requestAudioFocus(request)
            applySpeaker()
        }.onFailure { Log.w(TAG, "audio start failed", it) }
    }

    private fun stopAudio() {
        runCatching {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        }
        focusRequest = null
        runCatching {
            audioManager.isSpeakerphoneOn = false
            audioManager.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun applySpeaker() {
        runCatching { audioManager.isSpeakerphoneOn = speaker }
    }

    private fun startRingtone() {
        if (!prefs.soundEnabled) return
        if (ringtone != null) return
        runCatching {
            val player = MediaPlayer.create(context, R.raw.ringtone) ?: return
            player.isLooping = true
            player.setVolume(1f, 1f)
            player.start()
            ringtone = player
            startVibration()
        }.onFailure { Log.w(TAG, "ringtone failed", it) }
    }

    private fun startOutgoingRing() {
        if (!prefs.soundEnabled) return
        if (outgoingRing != null) return
        runCatching {
            val player = MediaPlayer()
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            player.setAudioAttributes(attributes)
            context.resources.openRawResourceFd(R.raw.ringback).use { descriptor ->
                player.setDataSource(
                    descriptor.fileDescriptor,
                    descriptor.startOffset,
                    descriptor.length,
                )
            }
            player.isLooping = true
            player.setVolume(0.85f, 0.85f)
            player.prepare()
            player.start()
            outgoingRing = player
        }.onFailure { Log.w(TAG, "outgoing ring failed", it) }
    }

    private fun stopRingtones() {
        runCatching { ringtone?.stop() }
        runCatching { ringtone?.release() }
        ringtone = null
        runCatching { outgoingRing?.stop() }
        runCatching { outgoingRing?.release() }
        outgoingRing = null
        stopVibration()
    }

    private fun startVibration() {
        runCatching {
            val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
            vibrator = v
            if (v != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 600), 0))
            }
        }
    }

    private fun stopVibration() {
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    companion object {
        private const val TAG = "RICQCall"
    }
}
