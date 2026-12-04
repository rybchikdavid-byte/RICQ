package com.ricq.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

class SoundPlayer(context: Context) {
    private val pool: SoundPool
    private val sounds = HashMap<String, Int>()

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
                context.assets.openFd("sounds/$name.wav").use { descriptor ->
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
}
