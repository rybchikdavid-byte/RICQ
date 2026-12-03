package com.ricq.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import coil.compose.AsyncImage
import com.ricq.app.AppController
import com.ricq.app.Screen
import kotlinx.coroutines.launch

@Composable
fun RicqRoot(controller: AppController) {
    LaunchedEffect(Unit) {
        controller.bootstrap()
    }

    when (val screen = controller.screen) {
        Screen.Loading -> SplashScreen()
        Screen.Setup -> SetupScreen(controller)
        Screen.Auth -> AuthScreen(controller)
        Screen.Home -> HomeScreen(controller)
        is Screen.Chat -> {
            BackHandler { controller.screen = Screen.Home }
            ChatScreen(controller, screen.target)
        }
        is Screen.TelegramChat -> {
            BackHandler { controller.screen = Screen.Home }
            TelegramChatScreen(controller, screen.id, screen.title)
        }
    }
}

@Composable
fun SplashScreen() {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandLogo(size = 112.dp)
            Spacer(Modifier.height(20.dp))
            Text(
                text = "RICQ",
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                color = RicqInk,
                letterSpacing = 1.sp,
            )
            Spacer(Modifier.height(28.dp))
            CircularProgressIndicator(
                color = RicqGreen,
                strokeWidth = 3.dp,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
fun SetupScreen(controller: AppController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(controller.config.supabaseUrl) }
    var key by remember { mutableStateOf(controller.config.supabaseKey) }
    var tgId by remember { mutableStateOf(controller.config.telegramApiId) }
    var tgHash by remember { mutableStateOf(controller.config.telegramApiHash) }
    var gatewayUrl by remember { mutableStateOf(controller.config.gatewayUrl) }
    var gatewayToken by remember { mutableStateOf(controller.config.gatewayToken) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { controller.clearError() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        BrandLogo(size = 92.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Подключение RICQ",
            style = MaterialTheme.typography.headlineMedium,
            color = RicqInk,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Аккаунты и чаты живут в Supabase. Telegram работает через TDLib или шлюз. Ключи хранятся только на этом телефоне.",
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))

        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Supabase URL") },
            placeholder = { Text("https://xxxx.supabase.co") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("Supabase anon key") },
            placeholder = { Text("eyJhbGciOi…") },
            minLines = 1,
            maxLines = 3,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )

        Spacer(Modifier.height(22.dp))
        Text(
            text = "Telegram (можно заполнить позже)",
            style = MaterialTheme.typography.titleMedium,
            color = RicqInk,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = tgId,
            onValueChange = { tgId = it.filter { ch -> ch.isDigit() } },
            label = { Text("API_ID") },
            placeholder = { Text("12345678") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = tgHash,
            onValueChange = { tgHash = it },
            label = { Text("API_HASH") },
            placeholder = { Text("0123456789abcdef…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )

        Spacer(Modifier.height(22.dp))
        Text(
            text = "Шлюз (необязательно)",
            style = MaterialTheme.typography.titleMedium,
            color = RicqInk,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = gatewayUrl,
            onValueChange = { gatewayUrl = it },
            label = { Text("URL шлюза") },
            placeholder = { Text("https://gateway.example.com") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = gatewayToken,
            onValueChange = { gatewayToken = it },
            label = { Text("Токен шлюза") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )

        Spacer(Modifier.height(18.dp))
        ErrorText(localError ?: controller.error)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = "Сохранить и продолжить",
            onClick = {
                localError = null
                if (url.isBlank() || key.isBlank()) {
                    localError = "Заполните Supabase URL и anon key."
                    return@PrimaryButton
                }
                val ok = controller.saveConfig(url, key, tgId, tgHash, gatewayUrl, gatewayToken)
                if (ok) {
                    scope.launch { controller.bootstrap() }
                }
            },
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "SQL-схема лежит в папке supabase/schema.sql. Выполните её в Supabase → SQL Editor.",
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun AuthScreen(controller: AppController) {
    val scope = rememberCoroutineScope()
    var registerMode by remember { mutableStateOf(false) }
    var nick by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var avatarUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri -> if (uri != null) avatarUri = uri }

    LaunchedEffect(registerMode) {
        localError = null
        controller.clearError()
    }

    fun submit() {
        localError = null
        if (nick.trim().length < 2) {
            localError = "Ник должен быть от 2 до 24 символов."
            return
        }
        if (password.length < 4) {
            localError = "Пароль должен быть не короче 4 символов."
            return
        }
        scope.launch {
            if (registerMode) {
                controller.register(nick, password, avatarUri)
            } else {
                controller.login(nick, password)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(18.dp))
        BrandLogo(size = 96.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = "RICQ",
            fontSize = 36.sp,
            fontWeight = FontWeight.ExtraBold,
            color = RicqInk,
            letterSpacing = 1.sp,
        )
        Text(
            text = "Просто мессенджер. Без SMS.",
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
        )
        Spacer(Modifier.height(24.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(RicqSurface)
                .padding(4.dp),
        ) {
            ModePill(
                text = "Вход",
                selected = !registerMode,
                modifier = Modifier.weight(1f),
                onClick = { registerMode = false },
            )
            ModePill(
                text = "Регистрация",
                selected = registerMode,
                modifier = Modifier.weight(1f),
                onClick = { registerMode = true },
            )
        }
        Spacer(Modifier.height(18.dp))

        if (registerMode) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(RicqSurface)
                    .clickable { avatarPicker.launch("image/*") },
                contentAlignment = Alignment.Center,
            ) {
                if (avatarUri != null) {
                    AsyncImage(
                        model = avatarUri,
                        contentDescription = "Аватар",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.PhotoCamera,
                            contentDescription = null,
                            tint = RicqGreen,
                        )
                        Text(
                            text = "Аватар",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RicqMuted,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        OutlinedTextField(
            value = nick,
            onValueChange = { nick = it.take(24) },
            label = { Text("Ник") },
            placeholder = { Text("например, ricq_user") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it.take(64) },
            label = { Text("Пароль") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )

        Spacer(Modifier.height(14.dp))
        ErrorText(localError ?: controller.error)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (registerMode) "Создать аккаунт" else "Войти",
            onClick = { submit() },
            loading = controller.busy,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = if (registerMode) {
                "UIN из 9 цифр выдаётся автоматически. Подтверждение почты и SMS не нужно."
            } else {
                "Введите ник и пароль, которые указали при регистрации."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { controller.screen = Screen.Setup }) {
            Text("Настройки облака", color = RicqGreen)
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ModePill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) RicqInk else RicqMuted,
        )
    }
}
