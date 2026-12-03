package com.ricq.app.data

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put

class RicqApi(
    private val api: SupabaseApi,
    private val token: String,
) {
    private val json = api.json

    private fun authBody() = buildJsonObject {
        put("p_token", token)
    }

    suspend fun me(): Account {
        val element = api.rpc("ricq_me", authBody())
        return json.decodeFromJsonElement(element)
    }

    suspend fun chats(): List<ChatSummary> {
        val element = api.rpc("ricq_chats", authBody())
        return json.decodeFromJsonElement(element)
    }

    suspend fun messages(
        chatId: String,
        before: String? = null,
        limit: Int = 60,
    ): List<Message> {
        val body = buildJsonObject {
            put("p_token", token)
            put("p_chat_id", chatId)
            if (before == null) put("p_before", JsonNull) else put("p_before", before)
            put("p_limit", limit)
        }
        val element = api.rpc("ricq_messages", body)
        return json.decodeFromJsonElement(element)
    }

    suspend fun send(
        chatId: String,
        kind: String,
        text: String? = null,
        mediaUrl: String? = null,
        mediaName: String? = null,
        mediaMime: String? = null,
        mediaDuration: Int? = null,
    ): Message {
        val body = buildJsonObject {
            put("p_token", token)
            put("p_chat_id", chatId)
            put("p_kind", kind)
            if (text == null) put("p_text", JsonNull) else put("p_text", text)
            if (mediaUrl == null) put("p_media_url", JsonNull) else put("p_media_url", mediaUrl)
            if (mediaName == null) put("p_media_name", JsonNull) else put("p_media_name", mediaName)
            if (mediaMime == null) put("p_media_mime", JsonNull) else put("p_media_mime", mediaMime)
            if (mediaDuration == null) put("p_media_duration", JsonNull) else put("p_media_duration", mediaDuration)
        }
        val element = api.rpc("ricq_send", body)
        return json.decodeFromJsonElement(element)
    }

    suspend fun search(query: String): List<Account> {
        val body = buildJsonObject {
            put("p_token", token)
            put("p_query", query)
        }
        val element = api.rpc("ricq_search", body)
        return json.decodeFromJsonElement(element)
    }

    suspend fun openDirect(uin: Long): DirectResult {
        val body = buildJsonObject {
            put("p_token", token)
            put("p_peer_uin", uin)
        }
        val element = api.rpc("ricq_open_direct", body)
        return json.decodeFromJsonElement(element)
    }

    suspend fun markRead(chatId: String) {
        val body = buildJsonObject {
            put("p_token", token)
            put("p_chat_id", chatId)
        }
        api.rpc("ricq_read", body)
    }

    suspend fun updateProfile(
        nick: String? = null,
        avatarUrl: String? = null,
        bio: String? = null,
    ): Account {
        val body = buildJsonObject {
            put("p_token", token)
            if (nick == null) put("p_nick", JsonNull) else put("p_nick", nick)
            if (avatarUrl == null) put("p_avatar", JsonNull) else put("p_avatar", avatarUrl)
            if (bio == null) put("p_bio", JsonNull) else put("p_bio", bio)
        }
        val element = api.rpc("ricq_update_profile", body)
        return json.decodeFromJsonElement<ProfileResult>(element).account
    }

    suspend fun logout() {
        runCatching { api.rpc("ricq_logout", authBody()) }
    }

    companion object {
        suspend fun register(
            api: SupabaseApi,
            nick: String,
            password: String,
            avatarUrl: String?,
        ): AuthResult {
            val body = buildJsonObject {
                put("p_nick", nick)
                put("p_password", password)
                if (avatarUrl == null) put("p_avatar", JsonNull) else put("p_avatar", avatarUrl)
            }
            val element = api.rpc("ricq_register", body)
            return api.json.decodeFromJsonElement(element)
        }

        suspend fun login(
            api: SupabaseApi,
            nick: String,
            password: String,
        ): AuthResult {
            val body = buildJsonObject {
                put("p_nick", nick)
                put("p_password", password)
            }
            val element = api.rpc("ricq_login", body)
            return api.json.decodeFromJsonElement(element)
        }
    }
}

fun userMessage(error: Throwable): String = when (error) {
    is RicqException -> error.message
    is java.net.UnknownHostException -> "Нет интернета. Проверьте подключение."
    is java.net.SocketTimeoutException -> "Сервер не отвечает. Попробуйте ещё раз."
    is java.net.ConnectException -> "Не удалось подключиться к серверу."
    else -> error.message ?: "Неизвестная ошибка"
}
