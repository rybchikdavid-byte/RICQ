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
            sounds[name] = pool.load(context.applicationContext, "sounds/$name.wav", 1)
        }
    }

    fun play(name: String, volume: Float = 1f) {
        val id = sounds[name] ?: return
        runCatching { pool.play(id, volume, volume, 1, 0, 1f) }
    }

    fun incoming() = play("incoming", 0.95f)

    fun sent() = play("send", 0.55f)

    fun ring() = play("ring", 0.9f)
}
