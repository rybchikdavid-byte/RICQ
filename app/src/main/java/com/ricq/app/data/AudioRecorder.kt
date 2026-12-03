package com.ricq.app.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class AudioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    val isRecording: Boolean
        get() = recorder != null

    fun start(): Boolean {
        cancel()
        val dir = File(context.cacheDir, "voice").apply { mkdirs() }
        val target = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        return try {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(64000)
            recorder.setAudioSamplingRate(44100)
            recorder.setOutputFile(target.absolutePath)
            recorder.prepare()
            recorder.start()
            this.recorder = recorder
            this.file = target
            this.startedAt = System.currentTimeMillis()
            true
        } catch (_: Exception) {
            runCatching { recorder?.release() }
            recorder = null
            file = null
            false
        }
    }

    fun stop(): Pair<File, Int>? {
        val active = recorder ?: return null
        return try {
            active.stop()
            active.release()
            recorder = null
            val result = file
            file = null
            val seconds = ((System.currentTimeMillis() - startedAt) / 1000L)
                .toInt()
                .coerceIn(1, 600)
            if (result != null && result.length() > 0) result to seconds else null
        } catch (_: Exception) {
            runCatching { active.release() }
            recorder = null
            file = null
            null
        }
    }

    fun cancel() {
        val active = recorder ?: return
        runCatching { active.stop() }
        runCatching { active.release() }
        recorder = null
        file?.delete()
        file = null
    }
}
