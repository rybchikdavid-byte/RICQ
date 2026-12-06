package com.ricq.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ricq.app.AppController
import com.ricq.app.Screen
import com.ricq.app.data.TgStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun RicqRoot(controller: AppController) {
    LaunchedEffect(Unit) { controller.bootstrap() }
    val status by controller.telegram.status.collectAsState()
    val screen = controller.screen
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                if (!controller.animationsEnabled) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (
                        fadeIn(tween(300)) +
                            scaleIn(initialScale = 0.985f, animationSpec = tween(340))
                        ) togetherWith fadeOut(tween(180))
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "screens",
        ) { current ->
            MotionBlurIn(enabled = controller.motionBlurEnabled) {
                when (current) {
                    Screen.Loading -> SplashScreen()
                    Screen.Setup -> SetupScreen(controller)
                    Screen.Settings -> {
                        BackHandler { controller.screen = Screen.Home }
                        if (status == TgStatus.Ready) {
                            SettingsScreen(controller)
                        } else {
                            AuthGate(controller, status)
                        }
                    }
                    Screen.Home -> {
                        if (status == TgStatus.Ready) {
                            HomeScreen(controller)
                        } else {
                            AuthGate(controller, status)
                        }
                    }
                    is Screen.Chat -> {
                        BackHandler { controller.leaveChat() }
                        if (status == TgStatus.Ready) {
                            ChatScreen(controller, current)
                        } else {
                            AuthGate(controller, status)
                        }
                    }
                }
            }
        }
        CallOverlay(controller)
    }
}

@Composable
private fun AuthGate(controller: AppController, status: TgStatus) {
    when (status) {
        TgStatus.WaitPhone, TgStatus.WaitCode, TgStatus.WaitPassword ->
            LoginScreen(controller, status)
        TgStatus.NotConfigured -> SetupScreen(controller)
        TgStatus.Error -> TelegramErrorScreen(controller)
        else -> SplashScreen()
    }
}

@Composable
fun SplashScreen() {
    val transition = rememberInfiniteTransition(label = "splash")
    val scale by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "logoPulse",
    )
    GlowBackground(animated = true) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            ) {
                BrandLogo(size = 112.dp)
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "RICQ",
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                color = RicqInk,
                letterSpacing = 1.sp,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Telegram в стиле ICQ",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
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
private fun SetupScreen(controller: AppController) {
    var id by remember {
        mutableStateOf(
            controller.telegram.apiId().let { if (it == 0) "" else it.toString() },
        )
    }
    var hash by remember { mutableStateOf(controller.telegram.apiHash()) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { controller.error = null }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RicqBg)
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(16.dp))
        BrandLogo(size = 96.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Подключение к Telegram",
            style = MaterialTheme.typography.headlineMedium,
            color = RicqInk,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "RICQ — это клиент Telegram с интерфейсом и звуками ICQ. " +
                "Вход и все сообщения идут через ваш аккаунт Telegram.",
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))

        Text(
            text = "Ключи приложения",
            style = MaterialTheme.typography.titleMedium,
            color = RicqInk,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Откройте my.telegram.org → API development tools и скопируйте " +
                "App api_id и App api_hash. Это ключи приложения, а не токен бота.",
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))

        RicqTextField(
            value = id,
            onValueChange = { id = it.filter { ch -> ch.isDigit() } },
            label = "API_ID",
            placeholder = "12345678",
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        RicqTextField(
            value = hash,
            onValueChange = { hash = it },
            label = "API_HASH",
            placeholder = "0123456789abcdef…",
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(14.dp))
        ErrorText(localError)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = "Сохранить и войти",
            onClick = {
                localError = null
                val ok = controller.saveCredentials(id, hash)
                if (!ok) localError = controller.error
            },
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Ключи хранятся только на этом телефоне. " +
                "Номер и код Telegram вводятся на следующем экране.",
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LoginScreen(controller: AppController, status: TgStatus) {
    val manager = controller.telegram
    val remoteError by manager.error.collectAsState()
    val scope = rememberCoroutineScope()
    var value by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(status) {
        value = ""
        busy = false
        localError = null
        manager.clearError()
    }

    val title = when (status) {
        TgStatus.WaitPhone -> "Вход в Telegram"
        TgStatus.WaitCode -> "Код из Telegram"
        else -> "Облачный пароль"
    }
    val hint = when (status) {
        TgStatus.WaitPhone -> "Номер в формате +7 999 123-45-67"
        TgStatus.WaitCode -> "Код приходит в приложение Telegram, а не по SMS"
        else -> "Пароль двухэтапной проверки Telegram"
    }
    val label = when (status) {
        TgStatus.WaitPhone -> "Телефон"
        TgStatus.WaitCode -> "Код"
        else -> "Пароль"
    }
    val button = when (status) {
        TgStatus.WaitPhone -> "Получить код"
        TgStatus.WaitCode -> "Подтвердить код"
        else -> "Войти"
    }

    fun submit() {
        if (value.isBlank() || busy) return
        busy = true
        localError = null
        scope.launch {
            val ok = when (status) {
                TgStatus.WaitPhone -> manager.submitPhone(value)
                TgStatus.WaitCode -> manager.submitCode(value)
                else -> manager.submitPassword(value)
            }
            busy = false
            if (!ok) localError = manager.error.value
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RicqBg)
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(36.dp))
        DaisyLogo(size = 88.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = RicqInk,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        RicqTextField(
            value = value,
            onValueChange = { value = it.take(128) },
            label = label,
            singleLine = true,
            visualTransformation = if (status == TgStatus.WaitPassword) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = if (status == TgStatus.WaitPhone) {
                    KeyboardType.Phone
                } else if (status == TgStatus.WaitCode) {
                    KeyboardType.Number
                } else {
                    KeyboardType.Password
                },
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        ErrorText(localError ?: remoteError)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = button,
            loading = busy,
            onClick = { submit() },
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = when (status) {
                TgStatus.WaitPhone ->
                    "Telegram пришлёт код в приложение на других устройствах или по SMS, " +
                        "если это новый вход."
                TgStatus.WaitCode ->
                    "Если код не пришёл, подождите минуту и попробуйте снова."
                else ->
                    "Это пароль, который вы включили в настройках Telegram. " +
                        "Если пароля нет, экран не появится."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = { controller.screen = Screen.Setup }) {
            Text("Изменить API_ID и API_HASH", color = RicqGreen)
        }
    }
}

@Composable
private fun TelegramErrorScreen(controller: AppController) {
    val error by controller.telegram.error.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RicqBg)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        DaisyLogo(size = 84.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Telegram не подключился",
            style = MaterialTheme.typography.headlineMedium,
            color = RicqInk,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        ErrorText(error)
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            text = "Попробовать снова",
            onClick = { controller.restartTelegram() },
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { controller.screen = Screen.Setup }) {
            Text("Проверить ключи", color = RicqGreen)
        }
    }
}

@Composable
fun SettingsScreen(controller: AppController) {
    var id by remember {
        mutableStateOf(
            controller.telegram.apiId().let { if (it == 0) "" else it.toString() },
        )
    }
    var hash by remember { mutableStateOf(controller.telegram.apiHash()) }
    var sound by remember { mutableStateOf(controller.prefs.soundEnabled) }
    var localError by remember { mutableStateOf<String?>(null) }
    val connection by controller.telegram.connection.collectAsState()
    val status by controller.telegram.status.collectAsState()

    Column(Modifier.fillMaxSize().background(RicqBg)) {
        RicqTopBar(
            title = "Настройки",
            onBack = { controller.screen = Screen.Home },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(20.dp),
        ) {
            Text(
                text = "Telegram API",
                style = MaterialTheme.typography.titleMedium,
                color = RicqInk,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Ключи приложения с my.telegram.org. Если поменять их, " +
                    "сессия Telegram будет сброшена.",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
            )
            Spacer(Modifier.height(12.dp))
            RicqTextField(
                value = id,
                onValueChange = { id = it.filter { ch -> ch.isDigit() } },
                label = "API_ID",
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                )
            Spacer(Modifier.height(10.dp))
            RicqTextField(
                value = hash,
                onValueChange = { hash = it },
                label = "API_HASH",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                )
            Spacer(Modifier.height(12.dp))
            ErrorText(localError)
            Spacer(Modifier.height(8.dp))
            PrimaryButton(
                text = "Сохранить и перезапустить",
                onClick = {
                    localError = null
                    val ok = controller.saveCredentials(id, hash)
                    if (!ok) localError = controller.error
                },
            )

            Spacer(Modifier.height(24.dp))
            Text(
                text = "Звуки",
                style = MaterialTheme.typography.titleMedium,
                color = RicqInk,
            )
            Spacer(Modifier.height(6.dp))
            SettingSwitch(
                title = "Звуки ICQ",
                subtitle = "Входящее «о-оу», отправка «тук» и приветствие",
                checked = sound,
            ) {
                sound = it
                controller.prefs.soundEnabled = it
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = "Интерфейс",
                style = MaterialTheme.typography.titleMedium,
                color = RicqInk,
            )
            Spacer(Modifier.height(6.dp))
            SettingSwitch(
                title = "Плавные анимации",
                subtitle = "Переходы, появление карточек и живой фон",
                checked = controller.animationsEnabled,
            ) {
                controller.updateAnimationsEnabled(it)
            }
            SettingSwitch(
                title = "Motion blur",
                subtitle = "Мягкое размытие при открытии экранов",
                checked = controller.motionBlurEnabled,
                enabled = controller.animationsEnabled,
            ) {
                controller.updateMotionBlurEnabled(it)
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = "Состояние",
                style = MaterialTheme.typography.titleMedium,
                color = RicqInk,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when (status) {
                    TgStatus.Ready -> "Подключено · ${if (connection.isBlank()) "online" else connection}"
                    TgStatus.Starting -> "Подключение…"
                    TgStatus.WaitPhone, TgStatus.WaitCode, TgStatus.WaitPassword -> "Ожидает входа"
                    TgStatus.Error -> "Ошибка подключения"
                    TgStatus.NotConfigured -> "Ключи не заданы"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
            )
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = { controller.restartTelegram() }) {
                Text("Перезапустить Telegram", color = RicqGreen)
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = "О приложении",
                style = MaterialTheme.typography.titleMedium,
                color = RicqInk,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "RICQ ${com.ricq.app.BuildConfig.VERSION_NAME} — кастомный клиент " +
                    "Telegram в стиле ICQ New: тёмно-зелёный интерфейс, неоновые акценты, " +
                    "ромашка и звуки. Сообщения, фото, файлы и голосовые идут через ваш " +
                    "аккаунт Telegram.",
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) RicqInk else RicqMuted,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = RicqMuted,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = RicqOnGreen,
                checkedTrackColor = RicqGreen,
                uncheckedThumbColor = RicqMuted,
                uncheckedTrackColor = RicqSurfaceHi,
                uncheckedBorderColor = RicqLine,
            ),
        )
    }
}
