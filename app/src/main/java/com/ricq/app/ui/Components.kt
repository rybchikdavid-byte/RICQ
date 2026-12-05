package com.ricq.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ricq.app.R
import com.ricq.app.data.TelegramManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

@Composable
fun DaisyLogo(size: Dp = 72.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ricq_daisy),
        contentDescription = "RICQ",
        modifier = modifier.size(size),
        contentScale = ContentScale.Fit,
    )
}

@Composable
fun BrandLogo(size: Dp = 88.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ricq_logo),
        contentDescription = "RICQ",
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f)),
        contentScale = ContentScale.Crop,
    )
}

/**
 * The dark green ambient backdrop used by every screen: a near-black canvas
 * with soft lime glows that breathe slowly when animations are enabled.
 */
@Composable
fun GlowBackground(
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "glow")
    val pulse by if (animated) {
        transition.animateFloat(
            initialValue = 0.72f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(5200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "glowPulse",
        )
    } else {
        remember { mutableStateOf(1f) }
    }

    Box(modifier.fillMaxSize().background(RicqBg)) {
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                RicqGlow.copy(alpha = 0.22f * pulse),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.12f, -size.height * 0.04f),
                            radius = size.width * 1.08f,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                RicqGreen.copy(alpha = 0.07f * pulse),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 1.04f, size.height * 0.40f),
                            radius = size.width * 0.82f,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                RicqGlow.copy(alpha = 0.05f * pulse),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.42f, size.height * 1.06f),
                            radius = size.width * 0.9f,
                        ),
                    )
                },
        )
        content()
    }
}

/** Dark glass card with a hairline border, like the reference design. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    color: Color = RicqSurface.copy(alpha = 0.88f),
    borderColor: Color = RicqLine,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = color,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(content = content)
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = RicqInk,
    filled: Boolean = false,
    containerColor: Color = RicqGreen,
    contentColor: Color = RicqOnGreen,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (filled) containerColor else RicqSurface.copy(alpha = 0.74f))
            .border(
                width = 1.dp,
                color = if (filled) Color.Transparent else RicqLine,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (filled) contentColor else tint,
            modifier = Modifier.size(size * 0.46f),
        )
    }
}

@Composable
fun RicqTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 5,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        enabled = enabled,
        maxLines = maxLines,
        shape = RoundedCornerShape(18.dp),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = RicqInk,
            unfocusedTextColor = RicqInk,
            disabledTextColor = RicqMuted,
            focusedContainerColor = RicqSurface.copy(alpha = 0.9f),
            unfocusedContainerColor = RicqSurface.copy(alpha = 0.9f),
            disabledContainerColor = RicqSurface.copy(alpha = 0.6f),
            cursorColor = RicqGreen,
            focusedBorderColor = RicqGreen.copy(alpha = 0.75f),
            unfocusedBorderColor = RicqLine,
            focusedLabelColor = RicqGreen,
            unfocusedLabelColor = RicqMuted,
            focusedPlaceholderColor = RicqMuted,
            unfocusedPlaceholderColor = RicqMuted,
        ),
    )
}

/**
 * Fades a freshly opened screen from a soft blur into focus. This is the
 * "motion blur" that can be switched off in Settings.
 */
@Composable
fun MotionBlurIn(enabled: Boolean, content: @Composable () -> Unit) {
    var radius by remember { mutableStateOf(if (enabled) 13f else 0f) }
    LaunchedEffect(Unit) {
        if (enabled && radius > 0f) {
            animate(
                initialValue = radius,
                targetValue = 0f,
                animationSpec = tween(430, easing = FastOutSlowInEasing),
            ) { value, _ -> radius = value }
        }
    }
    Box(Modifier.fillMaxSize().blur(radius.dp)) {
        content()
    }
}

@Composable
fun Avatar(
    url: String?,
    name: String,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
) {
    val palette = listOf(
        Color(0xFF2E7D4F),
        Color(0xFF2E6F8E),
        Color(0xFF7A6130),
        Color(0xFF5E4A7A),
        Color(0xFF7A3F4A),
        Color(0xFF2F6F6B),
    )
    val bg = palette[abs(name.hashCode()) % palette.size]
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape),
            )
        } else {
            Text(
                text = initials(name),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.36f).sp,
            )
        }
    }
}

@Composable
fun TgAvatar(
    manager: TelegramManager,
    photoId: Int?,
    name: String,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
) {
    val path = rememberLocalFile(manager, photoId)
    if (path != null) {
        AsyncImage(
            model = File(path),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape),
        )
    } else {
        Avatar(null, name, size, modifier)
    }
}

@Composable
fun rememberLocalFile(manager: TelegramManager, fileId: Int?): String? {
    val path by produceState<String?>(initialValue = null, fileId) {
        value = if (fileId == null) {
            null
        } else {
            withContext(Dispatchers.IO) { manager.localFile(fileId) }
        }
    }
    return path
}

fun initials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1).uppercase(Locale.getDefault())
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase(Locale.getDefault())
    }
}

@Composable
fun RicqTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            CircleIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Назад",
                onClick = onBack,
                size = 42.dp,
            )
            Spacer(Modifier.size(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = RicqInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = RicqMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions,
        )
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    loading: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = RicqGreen,
            contentColor = RicqOnGreen,
            disabledContainerColor = RicqSurfaceHi,
            disabledContentColor = RicqMuted,
        ),
    ) {
        Text(
            text = if (loading) "Подождите…" else text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun EmptyState(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        DaisyLogo(size = 76.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = RicqInk,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = RicqMuted,
        )
    }
}

@Composable
fun ErrorText(message: String?, modifier: Modifier = Modifier) {
    if (!message.isNullOrBlank()) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF2A1113),
            border = BorderStroke(1.dp, RicqRed.copy(alpha = 0.4f)),
        ) {
            Text(
                text = message,
                color = RicqRed,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

fun formatTgClock(epochSeconds: Int): String {
    if (epochSeconds <= 0) return ""
    return Instant.ofEpochSecond(epochSeconds.toLong())
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm"))
}

fun formatTgChatTime(epochSeconds: Int): String {
    if (epochSeconds <= 0) return ""
    val date = Instant.ofEpochSecond(epochSeconds.toLong())
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
    val today = LocalDate.now()
    return when {
        date == today -> formatTgClock(epochSeconds)
        date == today.minusDays(1) -> "вчера"
        else -> date.format(DateTimeFormatter.ofPattern("dd.MM.yy"))
    }
}

fun formatTgDay(epochSeconds: Int): String {
    if (epochSeconds <= 0) return ""
    val date = Instant.ofEpochSecond(epochSeconds.toLong())
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
    val today = LocalDate.now()
    return when (date) {
        today -> "Сегодня"
        today.minusDays(1) -> "Вчера"
        else -> date.format(
            DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ru")),
        )
    }
}
