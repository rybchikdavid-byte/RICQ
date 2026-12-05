package com.ricq.app.data

import android.content.Context

class AppPrefs(context: Context) {
    private val sp = context.getSharedPreferences("ricq_prefs", Context.MODE_PRIVATE)

    var apiId: String
        get() = sp.getString("tg_api_id", "") ?: ""
        set(value) = sp.edit().putString("tg_api_id", value.trim()).apply()

    var apiHash: String
        get() = sp.getString("tg_api_hash", "") ?: ""
        set(value) = sp.edit().putString("tg_api_hash", value.trim()).apply()

    var lastChatId: Long
        get() = sp.getLong("last_chat", 0L)
        set(value) = sp.edit().putLong("last_chat", value).apply()

    var soundEnabled: Boolean
        get() = sp.getBoolean("sounds", true)
        set(value) = sp.edit().putBoolean("sounds", value).apply()

    var animationsEnabled: Boolean
        get() = sp.getBoolean("animations", true)
        set(value) = sp.edit().putBoolean("animations", value).apply()

    var motionBlurEnabled: Boolean
        get() = sp.getBoolean("motion_blur", true)
        set(value) = sp.edit().putBoolean("motion_blur", value).apply()
}
