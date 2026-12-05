package com.ricq.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import com.ricq.app.R

class SoundPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val pool: SoundPool
    private val sounds = HashMap<String, Int>()
    private var startupPlayer: MediaPlayer? = null

    init {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        pool = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(attributes)
            .build()
        for (name in listOf("incoming", "send", "ring", "welcome")) {
            val id = runCatching {
                appContext.assets.openFd("sounds/$name.wav").use { descriptor ->
                    pool.load(descriptor, 1)
                }
            }.getOrDefault(0)
            if (id != 0) sounds[name] = id
        }
    }

    fun play(name: String, volume: Float = 1f) {
        val id = sounds[name] ?: return
        runCatching { pool.play(id, volume, volume, 1, 0, 1f) }
    }

    fun incoming() = play("incoming", 0.95f)

    fun sent() = play("send", 0.55f)

    fun welcome() = play("welcome", 0.7f)

    /** Samsung message chime, played once when RICQ opens. */
    fun startup() {
        runCatching {
            startupPlayer?.release()
            val player = MediaPlayer.create(appContext, R.raw.startup) ?: return
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            player.setAudioAttributes(attributes)
            player.setVolume(0.9f, 0.9f)
            player.setOnCompletionListener {
                it.release()
                if (startupPlayer === it) startupPlayer = null
            }
            player.start()
            startupPlayer = player
        }
    }

    fun release() {
        runCatching { startupPlayer?.release() }
        startupPlayer = null
        runCatching { pool.release() }
    }
}
