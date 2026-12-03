package com.ricq.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricq.app.AppController
import com.ricq.app.data.Account
import com.ricq.app.data.ChatSummary
import com.ricq.app.data.ChatTarget
import com.ricq.app.data.userMessage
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
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Outlined.PersonSearch, contentDescription = null) },
                    label = { Text("Люди") },
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                    label = { Text("Профиль") },
                )
                NavigationBarItem(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    icon = { Icon(Icons.Outlined.Send, contentDescription = null) },
                    label = { Text("Telegram") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> ChatsTab(controller)
                1 -> ContactsTab(controller)
                2 -> ProfileTab(controller)
                else -> TelegramTab(controller)
            }
        }
    }
}

@Composable
private fun ChatsTab(controller: AppController) {
    val scope = rememberCoroutineScope()
    var chats by remember { mutableStateOf<List<ChatSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (isActive) {
            try {
                val fresh = controller.ricq?.chats().orEmpty()
                chats = fresh
                error = null
            } catch (e: Exception) {
                error = userMessage(e)
            }
            loading = false
            delay(4000)
        }
    }

    Column(Modifier.fillMaxSize()) {
        RicqTopBar(
            title = "RICQ",
            subtitle = if (chats.isEmpty()) "облако подключено" else "${chats.size} чатов",
            actions = {
                IconButton(onClick = {
                    scope.launch {
                        try {
                            chats = controller.ricq?.chats().orEmpty()
                            error = null
                        } catch (e: Exception) {
                            error = userMessage(e)
                        }
                    }
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = RicqGreen)
                }
                IconButton(onClick = { showAdd = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Новый чат", tint = RicqGreen)
                }
            },
        )

        Box(Modifier.fillMaxSize()) {
            when {
                loading && chats.isEmpty() -> {
                    CircularProgressIndicator(
                        color = RicqGreen,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                chats.isEmpty() -> {
                    EmptyState(
                        title = "Пока тихо",
                        text = "Найдите человека по UIN и начните первый разговор.",
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                else -> {
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (error != null) {
                            item {
                                ErrorText(
                                    message = error,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        items(chats, key = { it.id }) { chat ->
                            ChatRow(chat) {
                                controller.openChat(
                                    ChatTarget(
                                        id = chat.id,
                                        title = chat.displayName,
                                        avatarUrl = chat.peer?.avatarUrl,
                                        uin = chat.peer?.uin,
                                    ),
                                )
                            }
                            HorizontalDivider(color = RicqLine)
                        }
                        item { Spacer(Modifier.height(88.dp)) }
                    }
                }
            }

            FloatingActionButton(
                onClick = { showAdd = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp),
                containerColor = RicqGreen,
                contentColor = Color.White,
                shape = CircleShape,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Новый чат")
            }
        }
    }

    if (showAdd) {
        AddChatDialog(
            controller = controller,
            onDismiss = { showAdd = false },
            onOpened = { showAdd = false },
        )
    }
}

@Composable
private fun ChatRow(chat: ChatSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(chat.peer?.avatarUrl, chat.displayName, size = 54.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chat.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = RicqInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatChatTime(chat.lastAt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = RicqMuted,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = previewText(chat.lastKind, chat.lastText),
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
                            .background(RicqGreen),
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

@Composable
private fun AddChatDialog(
    controller: AppController,
    onDismiss: () -> Unit,
    onOpened: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var uin by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый чат") },
        text = {
            Column {
                Text(
                    text = "Введите 9-значный UIN человека.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RicqMuted,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = uin,
                    onValueChange = { uin = it.filter { ch -> ch.isDigit() }.take(9) },
                    label = { Text("UIN") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(8.dp))
                ErrorText(localError)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !searching,
                onClick = {
                    localError = null
                    val number = uin.toLongOrNull()
                    if (number == null || uin.length != 9) {
                        localError = "UIN состоит из 9 цифр."
                        return@TextButton
                    }
                    searching = true
                    scope.launch {
                        val ok = controller.openDirect(number)
                        searching = false
                        if (ok) onOpened() else localError = controller.error
                    }
                },
            ) {
                Text(if (searching) "Ищем…" else "Открыть", color = RicqGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = RicqMuted)
            }
        },
    )
}

@Composable
private fun ContactsTab(controller: AppController) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val account = controller.account
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Account>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
            searching = true
            error = null
            try {
                results = controller.ricq?.search(q).orEmpty()
                searched = true
            } catch (e: Exception) {
                error = userMessage(e)
            } finally {
                searching = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        RicqTopBar(
            title = "Люди",
            subtitle = "поиск по UIN или нику",
        )

        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            if (account != null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = RicqMint,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(account.avatarUrl, account.nick, size = 52.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = account.nick,
                                style = MaterialTheme.typography.titleMedium,
                                color = RicqInk,
                            )
                            Text(
                                text = "Ваш UIN: ${account.uin}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = RicqGreenDark,
                            )
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(account.uin.toString()))
                        }) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "Скопировать UIN",
                                tint = RicqGreenDark,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("UIN или ник") },
                placeholder = { Text("123456789") },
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

        if (results.isEmpty() && searched && !searching) {
            EmptyState(
                title = "Никого не нашли",
                text = "Проверьте UIN или попробуйте другой ник.",
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(results, key = { it.id }) { person ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch { controller.openDirect(person.uin) }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(person.avatarUrl, person.nick, size = 50.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = person.nick,
                                style = MaterialTheme.typography.titleMedium,
                                color = RicqInk,
                            )
                            Text(
                                text = "UIN ${person.uin}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = RicqMuted,
                            )
                        }
                        Text(
                            text = "Написать",
                            style = MaterialTheme.typography.labelLarge,
                            color = RicqGreen,
                        )
                    }
                    HorizontalDivider(color = RicqLine)
                }
            }
        }
    }
}

@Composable
private fun ProfileTab(controller: AppController) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val account = controller.account
    var showLogout by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val avatarPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = controller.updateAvatar(uri)
                if (!ok) localError = controller.error
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        RicqTopBar(title = "Профиль", subtitle = "ваш аккаунт RICQ")

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                Avatar(account?.avatarUrl, account?.nick ?: "RICQ", size = 108.dp)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(RicqGreen)
                        .clickable { avatarPicker.launch("image/*") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.PhotoCamera,
                        contentDescription = "Сменить аватар",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = account?.nick ?: "—",
                style = MaterialTheme.typography.headlineMedium,
                color = RicqInk,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "UIN ${account?.uin ?: "—"}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = RicqGreenDark,
                )
                IconButton(onClick = {
                    account?.let { clipboard.setText(AnnotatedString(it.uin.toString())) }
                }) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "Скопировать UIN",
                        tint = RicqGreenDark,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            ErrorText(localError)
            Spacer(Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = RicqSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = "Аккаунт в облаке",
                        style = MaterialTheme.typography.titleMedium,
                        color = RicqInk,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Ник, пароль, UIN и аватар хранятся в Supabase. На этом телефоне остаётся только сессия.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqMuted,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = RicqSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = "Telegram",
                        style = MaterialTheme.typography.titleMedium,
                        color = RicqInk,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when (controller.telegram.status.value) {
                            com.ricq.app.data.TgStatus.Ready -> "Подключён как ${controller.telegram.me.value}"
                            com.ricq.app.data.TgStatus.NotConfigured -> "Ключи API_ID и API_HASH не заданы"
                            com.ricq.app.data.TgStatus.Error -> "Ошибка подключения"
                            else -> "Ожидает входа"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = RicqMuted,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))

            TextButton(onClick = { controller.screen = com.ricq.app.Screen.Setup }) {
                Text("Настройки облака и ключей", color = RicqGreen)
            }
            TextButton(onClick = { showLogout = true }) {
                Icon(
                    Icons.Default.Logout,
                    contentDescription = null,
                    tint = RicqRed,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Выйти из аккаунта", color = RicqRed)
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "RICQ 0.1.0",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
            )
        }
    }

    if (showLogout) {
        AlertDialog(
            onDismissRequest = { showLogout = false },
            title = { Text("Выйти?") },
            text = { Text("Сессия на этом телефоне будет удалена. Аккаунт останется в облаке.") },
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
