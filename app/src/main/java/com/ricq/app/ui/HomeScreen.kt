package com.ricq.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricq.app.AppController
import com.ricq.app.Screen
import com.ricq.app.data.TelegramManager
import com.ricq.app.data.TgChatItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(controller: AppController) {
    var tab by remember { mutableStateOf(0) }

    Scaffold(
        containerColor = Color.White,
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null) },
                    label = { Text("Чаты") },
                    colors = navColors(),
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    label = { Text("Поиск") },
                    colors = navColors(),
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                    label = { Text("Профиль") },
                    colors = navColors(),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> ChatsTab(controller)
                1 -> SearchTab(controller)
                else -> ProfileTab(controller)
            }
        }
    }
}

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = RicqGreen,
    selectedTextColor = RicqGreen,
    indicatorColor = RicqMint,
    unselectedIconColor = RicqMuted,
    unselectedTextColor = RicqMuted,
)

@Composable
private fun ChatsTab(controller: AppController) {
    val manager = controller.telegram
    val scope = rememberCoroutineScope()
    var chats by remember { mutableStateOf<List<TgChatItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var menuChat by remember { mutableStateOf<TgChatItem?>(null) }

    LaunchedEffect(Unit) {
        while (isActive) {
            try {
                val fresh = manager.loadChats()
                if (fresh.isNotEmpty() || chats.isEmpty()) chats = fresh
                error = manager.error.value
            } catch (e: Exception) {
                error = e.message
            }
            loading = false
            delay(2500)
        }
    }

    fun reload() {
        scope.launch {
            val fresh = manager.loadChats()
            if (fresh.isNotEmpty() || chats.isEmpty()) chats = fresh
            error = manager.error.value
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Surface(color = Color.White, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DaisyLogo(40.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "RICQ",
                        style = MaterialTheme.typography.titleLarge,
                        color = RicqInk,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = if (chats.isEmpty()) "Telegram" else "Telegram · ${chats.size} чатов",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqMuted,
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = { reload() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = RicqGreen)
                }
                IconButton(onClick = { controller.screen = Screen.Settings }) {
                    Icon(Icons.Default.Settings, contentDescription = "Настройки", tint = RicqMuted)
                }
            }
        }

        Box(Modifier.fillMaxSize()) {
            when {
                loading && chats.isEmpty() -> CircularProgressIndicator(
                    color = RicqGreen,
                    modifier = Modifier.align(Alignment.Center),
                )
                chats.isEmpty() -> EmptyState(
                    title = "Пока тихо",
                    text = error ?: "Здесь появятся диалоги из вашего Telegram.",
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    if (!error.isNullOrBlank()) {
                        item {
                            ErrorText(error, modifier = Modifier.padding(12.dp))
                        }
                    }
                    items(chats, key = { it.id }) { chat ->
                        ChatRow(
                            manager = manager,
                            chat = chat,
                            onClick = { controller.openChat(chat) },
                            onLongClick = { menuChat = chat },
                        )
                        HorizontalDivider(color = RicqLine)
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    menuChat?.let { chat ->
        ChatActionsSheet(
            manager = manager,
            chat = chat,
            onDismiss = { menuChat = null },
            onChanged = { reload() },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(
    manager: TelegramManager,
    chat: TgChatItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TgAvatar(manager, chat.photoId, chat.title, size = 56.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chat.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = RicqInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (chat.isMuted) {
                        Icon(
                            Icons.Default.NotificationsOff,
                            contentDescription = "Без звука",
                            tint = RicqMuted,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                    }
                    Text(
                        text = formatTgChatTime(chat.date),
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqMuted,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chat.preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = RicqMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (chat.unread > 0) {
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(21.dp)
                            .clip(CircleShape)
                            .background(if (chat.isMuted) RicqMuted else RicqGreen),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (chat.unread > 99) "99" else chat.unread.toString(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatActionsSheet(
    manager: TelegramManager,
    chat: TgChatItem,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmClear by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    fun perform(action: suspend () -> Unit) {
        scope.launch {
            action()
            onChanged()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        scrimColor = Color.Black.copy(alpha = 0.32f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TgAvatar(manager, chat.photoId, chat.title, size = 52.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = chat.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = RicqInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            chat.isChannel -> "Канал в Telegram"
                            chat.isGroup -> "Группа в Telegram"
                            else -> "Чат в Telegram"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqMuted,
                    )
                }
            }
            HorizontalDivider(color = RicqLine)
            Spacer(Modifier.height(6.dp))
            SheetAction(
                icon = if (chat.isMuted) {
                    Icons.Default.Notifications
                } else {
                    Icons.Default.NotificationsOff
                },
                title = if (chat.isMuted) {
                    "Включить уведомления"
                } else {
                    "Отключить уведомления"
                },
            ) {
                perform { manager.setMuted(chat.id, !chat.isMuted) }
            }
            SheetAction(Icons.Default.DoneAll, "Отметить прочитанным") {
                perform { manager.markChatRead(chat.id) }
            }
            SheetAction(
                icon = Icons.Default.PushPin,
                title = if (chat.isPinned) "Открепить" else "Закрепить",
            ) {
                perform { manager.setPinned(chat.id, !chat.isPinned) }
            }
            SheetAction(Icons.Default.DeleteSweep, "Очистить историю") {
                confirmClear = true
            }
            SheetAction(
                icon = if (chat.isGroup) Icons.Default.ExitToApp else Icons.Default.Delete,
                title = when {
                    chat.isChannel -> "Покинуть канал"
                    chat.isGroup -> "Покинуть чат"
                    else -> "Удалить чат"
                },
                danger = true,
            ) {
                confirmLeave = true
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Очистить историю?") },
            text = { Text("Сообщения этого чата исчезнут из RICQ. В Telegram они тоже удалятся у вас.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    perform { manager.clearHistory(chat.id) }
                }) {
                    Text("Очистить", color = RicqRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("Отмена", color = RicqMuted)
                }
            },
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = {
                Text(
                    when {
                        chat.isChannel -> "Покинуть канал?"
                        chat.isGroup -> "Покинуть чат?"
                        else -> "Удалить чат?"
                    },
                )
            },
            text = {
                Text(
                    when {
                        chat.isChannel || chat.isGroup ->
                            "Вы выйдете из этого чата в Telegram."
                        else ->
                            "Чат и его сообщения исчезнут из списка. Вернуть его можно будет только новым сообщением."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    perform { manager.deleteChat(chat.id, chat.isGroup) }
                }) {
                    Text(if (chat.isGroup) "Выйти" else "Удалить", color = RicqRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) {
                    Text("Отмена", color = RicqMuted)
                }
            },
        )
    }
}

@Composable
private fun SheetAction(
    icon: ImageVector,
    title: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (danger) RicqRed else RicqGreenDark,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (danger) RicqRed else RicqInk,
        )
    }
}

@Composable
private fun SearchTab(controller: AppController) {
    val manager = controller.telegram
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TgChatItem>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun search() {
        val text = query.trim()
        if (text.isEmpty() || searching) return
        scope.launch {
            searching = true
            error = null
            try {
                results = manager.searchChats(text)
                searched = true
            } catch (e: Exception) {
                error = e.message
            } finally {
                searching = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        RicqTopBar(title = "Поиск", subtitle = "чаты, люди и @username")
        Column(Modifier.padding(16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Ник, название или @username") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                trailingIcon = {
                    IconButton(onClick = { search() }) {
                        Icon(Icons.Default.Search, contentDescription = "Найти", tint = RicqGreen)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(10.dp))
            ErrorText(error)
            if (searching) {
                CircularProgressIndicator(
                    color = RicqGreen,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .size(24.dp),
                )
            }
        }

        when {
            results.isNotEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                items(results, key = { it.id }) { chat ->
                    ChatRow(
                        manager = manager,
                        chat = chat,
                        onClick = { controller.openChat(chat) },
                    )
                    HorizontalDivider(color = RicqLine)
                }
            }
            searched && !searching -> EmptyState(
                title = "Никого не нашли",
                text = "Попробуйте @username, название чата или имя человека.",
                modifier = Modifier.weight(1f),
            )
            else -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Можно найти человека по @username или открыть публичный канал.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RicqMuted,
                )
            }
        }
    }
}

@Composable
private fun ProfileTab(controller: AppController) {
    val manager = controller.telegram
    val me by manager.me.collectAsState()
    val connection by manager.connection.collectAsState()
    val clipboard = LocalClipboardManager.current
    var showLogout by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (me == null) manager.loadProfile()
    }

    Column(Modifier.fillMaxSize()) {
        RicqTopBar(
            title = "Профиль",
            subtitle = "ваш аккаунт Telegram",
            actions = {
                IconButton(onClick = { controller.screen = Screen.Settings }) {
                    Icon(Icons.Default.Settings, contentDescription = "Настройки", tint = RicqMuted)
                }
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TgAvatar(
                manager = manager,
                photoId = me?.photoId,
                name = me?.name ?: "RICQ",
                size = 110.dp,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = me?.name ?: "Загрузка…",
                style = MaterialTheme.typography.headlineMedium,
                color = RicqInk,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            val username = me?.username
            if (!username.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "@$username",
                    style = MaterialTheme.typography.bodyLarge,
                    color = RicqGreenDark,
                )
            }
            val phone = me?.phone
            if (!phone.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = phone,
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqMuted,
                    )
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(phone))
                    }) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "Скопировать номер",
                            tint = RicqMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = RicqSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = "Аккаунт Telegram",
                        style = MaterialTheme.typography.titleMedium,
                        color = RicqInk,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Вход по номеру и коду Telegram. Пароль RICQ не нужен: " +
                            "аккаунт и переписка хранятся в Telegram.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqMuted,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Соединение: ${if (connection.isBlank()) "online" else connection}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqGreenDark,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            TextButton(onClick = { controller.screen = Screen.Settings }) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = null,
                    tint = RicqGreen,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Настройки", color = RicqGreen)
            }
            TextButton(onClick = { showLogout = true }) {
                Icon(
                    Icons.Default.Logout,
                    contentDescription = null,
                    tint = RicqRed,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Выйти из Telegram", color = RicqRed)
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "RICQ ${com.ricq.app.BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
            )
        }
    }

    if (showLogout) {
        AlertDialog(
            onDismissRequest = { showLogout = false },
            title = { Text("Выйти из Telegram?") },
            text = {
                Text(
                    "Сессия Telegram на этом телефоне закроется. " +
                        "Чтобы вернуться, снова введите номер и код.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLogout = false
                    controller.logout()
                }) {
                    Text("Выйти", color = RicqRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogout = false }) {
                    Text("Отмена", color = RicqMuted)
                }
            },
        )
    }
}
