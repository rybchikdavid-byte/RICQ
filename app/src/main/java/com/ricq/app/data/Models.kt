package com.ricq.app.data

data class TgChatItem(
    val id: Long,
    val title: String,
    val preview: String,
    val date: Int,
    val unread: Int,
    val photoId: Int?,
    val isGroup: Boolean,
)

data class TgMessageItem(
    val id: Long,
    val chatId: Long,
    val text: String,
    val date: Int,
    val outgoing: Boolean,
    val sender: String,
    val kind: String,
    val fileId: Int?,
    val fileName: String?,
    val mime: String?,
    val duration: Int,
    val width: Int,
    val height: Int,
)

data class TgProfile(
    val id: Long,
    val name: String,
    val username: String?,
    val phone: String?,
    val photoId: Int?,
)
