package com.ricq.app.data

import android.content.Context
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AppPrefs(context: Context) {
    private val sp = context.getSharedPreferences("ricq_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    var supabaseUrl: String
        get() = sp.getString("supabase_url", "") ?: ""
        set(value) = sp.edit().putString("supabase_url", value).apply()

    var supabaseKey: String
        get() = sp.getString("supabase_key", "") ?: ""
        set(value) = sp.edit().putString("supabase_key", value).apply()

    var token: String?
        get() = sp.getString("token", null)
        set(value) {
            val editor = sp.edit()
            if (value.isNullOrBlank()) editor.remove("token") else editor.putString("token", value)
            editor.apply()
        }

    var cachedAccount: Account?
        get() = sp.getString("account", null)?.let {
            runCatching { json.decodeFromString<Account>(it) }.getOrNull()
        }
        set(value) {
            val editor = sp.edit()
            if (value == null) editor.remove("account")
            else editor.putString("account", json.encodeToString(value))
            editor.apply()
        }

    var telegramApiId: String
        get() = sp.getString("tg_api_id", "") ?: ""
        set(value) = sp.edit().putString("tg_api_id", value).apply()

    var telegramApiHash: String
        get() = sp.getString("tg_api_hash", "") ?: ""
        set(value) = sp.edit().putString("tg_api_hash", value).apply()

    var telegramMode: String
        get() = sp.getString("tg_mode", "tdlib") ?: "tdlib"
        set(value) = sp.edit().putString("tg_mode", value).apply()

    var gatewayUrl: String
        get() = sp.getString("gateway_url", "") ?: ""
        set(value) = sp.edit().putString("gateway_url", value).apply()

    var gatewayToken: String
        get() = sp.getString("gateway_token", "") ?: ""
        set(value) = sp.edit().putString("gateway_token", value).apply()

    var lastChatId: String
        get() = sp.getString("last_chat", "") ?: ""
        set(value) = sp.edit().putString("last_chat", value).apply()
}
