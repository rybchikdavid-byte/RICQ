package com.ricq.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Account(
    val id: String,
    val uin: Long,
    val nick: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val bio: String = "",
    @SerialName("last_seen") val lastSeen: String? = null,
)

@Serializable
data class ChatSummary(
    val id: String,
    val kind: String = "direct",
    val title: String? = null,
    val peer: Account? = null,
    @SerialName("last_text") val lastText: String? = null,
    @SerialName("last_kind") val lastKind: String? = null,
    @SerialName("last_at") val lastAt: String? = null,
    val unread: Int = 0,
) {
    val displayName: String
        get() = peer?.nick ?: title ?: "Чат"
}

@Serializable
data class Message(
    val id: String,
    @SerialName("chat_id") val chatId: String,
    @SerialName("sender_id") val senderId: String,
    val kind: String = "text",
    val text: String? = null,
    @SerialName("media_url") val mediaUrl: String? = null,
    @SerialName("media_name") val mediaName: String? = null,
    @SerialName("media_mime") val mediaMime: String? = null,
    @SerialName("media_duration") val mediaDuration: Int? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("sender_nick") val senderNick: String? = null,
    @SerialName("sender_avatar") val senderAvatar: String? = null,
    val mine: Boolean = false,
)

@Serializable
data class AuthResult(
    val token: String,
    val account: Account,
)

@Serializable
data class DirectResult(
    @SerialName("chat_id") val chatId: String,
    val peer: Account,
)

@Serializable
data class ProfileResult(
    val account: Account,
)

data class AppConfig(
    val supabaseUrl: String,
    val supabaseKey: String,
    val telegramApiId: String,
    val telegramApiHash: String,
    val gatewayUrl: String = "",
    val gatewayToken: String = "",
)

data class ChatTarget(
    val id: String,
    val title: String,
    val avatarUrl: String?,
    val uin: Long?,
)
