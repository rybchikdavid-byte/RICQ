package com.ricq.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.graphicsLayer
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

    GlowBackground(animated = controller.animationsEnabled) {
        Box(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    if (!controller.animationsEnabled) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (
                            fadeIn(tween(280)) +
                                scaleIn(initialScale = 0.985f, animationSpec = tween(320))
                            ) togetherWith fadeOut(tween(160))
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "homeTabs",
            ) { current ->
                when (current) {
                    0 -> ChatsTab(controller, onOpenSearch = { tab = 1 })
                    1 -> SearchTab(controller)
                    else -> ProfileTab(controller)
                }
            }

            FloatingNavBar(
                selected = tab,
                onSelect = { tab = it },
                onPlus = { tab = 1 },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun FloatingNavBar(
    selected: Int,
    onSelect: (Int) -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = RicqBgDeep.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, RicqLine),
            modifier = Modifier
                .weight(1f)
                .height(64.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavItem(Icons.Outlined.ChatBubbleOutline, "Чаты", selected == 0) {
                    onSelect(0)
                }
                NavItem(Icons.Outlined.Search, "Поиск", selected == 1) {
                    onSelect(1)
                }
                NavItem(Icons.Outlined.Person, "Профиль", selected == 2) {
                    onSelect(2)
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(RicqGreen)
                .clickable(onClick = onPlus),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = "Новый чат",
                tint = RicqOnGreen,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun RowScope.NavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tint by animateColorAsState(
        targetValue = if (selected) RicqGreen else RicqMuted,
        animationSpec = tween(220),
        label = "navTint",
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = tween(220),
        label = "navScale",
    )
    Row(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = 3.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) RicqGreen.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
        if (selected) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = tint,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ChatsTab(controller: AppController, onOpenSearch: () -> Unit) {
    val manager = controller.telegram
    val me by manager.me.collectAsState()
    val scope = rememberCoroutineScope()
    var chats by remember { mutableStateOf<List<TgChatItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var menuChat by remember { mutableStateOf<TgChatItem?>(null) }

    LaunchedEffect(Unit) {
        if (manager.me.value == null) manager.loadProfile()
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

    val firstName = me?.name
        ?.trim()
        ?.split(Regex("\\s+"))
        ?.firstOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: "друг"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 14.dp,
            bottom = 108.dp,
        ),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, RicqGreen.copy(alpha = 0.65f), CircleShape)
                        .padding(3.dp),
                ) {
                    TgAvatar(
                        manager = manager,
                        photoId = me?.photoId,
                        name = me?.name ?: "RICQ",
                        size = 48.dp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Привет, $firstName",
                        color = RicqMuted,
                        fontSize = 13.sp,
                    )
                    Text(
                        text = "Что нового?",
                        style = MaterialTheme.typography.titleLarge,
                        color = RicqInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                CircleIconButton(
                    icon = Icons.Default.Search,
                    contentDescription = "Поиск",
                    onClick = onOpenSearch,
                    size = 44.dp,
                )
                Spacer(Modifier.width(8.dp))
                CircleIconButton(
                    icon = Icons.Default.Settings,
                    contentDescription = "Настройки",
                    onClick = { controller.screen = Screen.Settings },
                    size = 44.dp,
                )
            }
        }

        item { Spacer(Modifier.height(18.dp)) }

        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSearch),
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(RicqGreen.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = RicqGreen,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Найти в Telegram",
                            style = MaterialTheme.typography.titleMedium,
                            color = RicqInk,
                        )
                        Text(
                            text = "Люди, каналы и группы",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RicqMuted,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = RicqMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .padding(start = 18.dp, end = 18.dp, bottom = 18.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(RicqBgDeep.copy(alpha = 0.7f))
                        .border(1.dp, RicqLine, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Поиск…",
                        color = RicqMuted,
                        modifier = Modifier.weight(1f),
                        fontSize = 14.sp,
                    )
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = RicqGreen,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        item { Spacer(Modifier.height(22.dp)) }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Недавние чаты",
                    style = MaterialTheme.typography.titleMedium,
                    color = RicqInk,
                    modifier = Modifier.weight(1f),
                )
                if (chats.isNotEmpty()) {
                    Text(
                        text = chats.size.toString(),
                        color = RicqMuted,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                CircleIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Обновить",
                    onClick = { reload() },
                    size = 34.dp,
                )
            }
        }

        item { Spacer(Modifier.height(8.dp)) }

        if (!error.isNullOrBlank()) {
            item {
                ErrorText(
                    message = error,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }

        if (loading && chats.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = RicqGreen,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }

        items(chats, key = { it.id }) { chat ->
            ChatCard(
                manager = manager,
                chat = chat,
                onClick = { controller.openChat(chat) },
                onLongClick = { menuChat = chat },
                modifier = Modifier.animateItem(),
            )
        }

        if (!loading && chats.isEmpty()) {
            item {
                EmptyState(
                    title = "Пока тихо",
                    text = error ?: "Здесь появятся диалоги из вашего Telegram.",
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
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
private fun ChatCard(
    manager: TelegramManager,
    chat: TgChatItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasUnread = chat.unread > 0
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(22.dp),
        color = RicqSurface.copy(alpha = 0.82f),
        border = BorderStroke(
            1.dp,
            if (hasUnread) RicqGreen.copy(alpha = 0.30f) else RicqLine,
        ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(RicqBgDeep)
                    .then(
                        if (hasUnread) {
                            Modifier.border(1.5.dp, RicqGreen.copy(alpha = 0.65f), CircleShape)
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                TgAvatar(manager, chat.photoId, chat.title, size = 46.dp)
            }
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
                    if (chat.isPinned) {
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = "Закреплён",
                            tint = RicqGreen,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = formatTgChatTime(chat.date),
                        color = RicqMuted,
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = chat.preview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (chat.isMuted) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Default.NotificationsOff,
                            contentDescription = "Без звука",
                            tint = RicqMuted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (hasUnread) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(if (chat.isMuted) RicqMuted else RicqGreen),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (chat.unread > 99) "99" else chat.unread.toString(),
                                color = if (chat.isMuted) RicqBgDeep else RicqOnGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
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
        containerColor = RicqSurface,
        scrimColor = Color.Black.copy(alpha = 0.55f),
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
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (danger) RicqRed.copy(alpha = 0.12f) else RicqGreen.copy(alpha = 0.10f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (danger) RicqRed else RicqGreen,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 14.dp,
            bottom = 108.dp,
        ),
    ) {
        item {
            RicqTopBar(
                title = "Поиск",
                subtitle = "чаты, люди и @username",
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RicqTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    placeholder = "Ник, название или @username",
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                )
                Spacer(Modifier.width(10.dp))
                CircleIconButton(
                    icon = Icons.Default.Search,
                    contentDescription = "Найти",
                    onClick = { search() },
                    filled = true,
                    size = 52.dp,
                )
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
        if (error != null) {
            item { ErrorText(error) }
        }
        if (searching) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = RicqGreen,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        if (results.isNotEmpty()) {
            items(results, key = { it.id }) { chat ->
                ChatCard(
                    manager = manager,
                    chat = chat,
                    onClick = { controller.openChat(chat) },
                    onLongClick = {},
                    modifier = Modifier.animateItem(),
                )
            }
        } else if (searched && !searching) {
            item {
                EmptyState(
                    title = "Никого не нашли",
                    text = "Попробуйте @username, название чата или имя человека.",
                    modifier = Modifier.padding(top = 20.dp),
                )
            }
        } else if (!searching) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Можно найти человека по @username или открыть публичный канал.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqMuted,
                        modifier = Modifier.padding(18.dp),
                    )
                }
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 14.dp,
            bottom = 108.dp,
        ),
    ) {
        item {
            RicqTopBar(
                title = "Профиль",
                subtitle = "ваш аккаунт Telegram",
                actions = {
                    CircleIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = "Настройки",
                        onClick = { controller.screen = Screen.Settings },
                        size = 42.dp,
                    )
                },
            )
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .size(122.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, RicqGreen.copy(alpha = 0.55f), CircleShape)
                        .padding(4.dp),
                ) {
                    TgAvatar(
                        manager = manager,
                        photoId = me?.photoId,
                        name = me?.name ?: "RICQ",
                        size = 114.dp,
                    )
                }
                Spacer(Modifier.height(16.dp))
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
                        color = RicqGreen,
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
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "Скопировать номер",
                            tint = RicqMuted,
                            modifier = Modifier
                                .size(17.dp)
                                .clickable { clipboard.setText(AnnotatedString(phone)) },
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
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
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(RicqGreen),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Соединение: ${if (connection.isBlank()) "online" else connection}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RicqGreen,
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { controller.screen = Screen.Settings },
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = null,
                            tint = RicqGreen,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Настройки", color = RicqInk, fontSize = 14.sp)
                    }
                }
                GlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showLogout = true },
                    borderColor = RicqRed.copy(alpha = 0.25f),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Logout,
                            contentDescription = null,
                            tint = RicqRed,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Выйти", color = RicqRed, fontSize = 14.sp)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
        item {
            Text(
                text = "RICQ ${com.ricq.app.BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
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
