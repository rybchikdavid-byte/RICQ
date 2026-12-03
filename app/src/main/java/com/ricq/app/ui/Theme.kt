package com.ricq.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val RicqGreen = Color(0xFF12B34A)
val RicqGreenDark = Color(0xFF0A8F3A)
val RicqMint = Color(0xFFE6F8EB)
val RicqMintStrong = Color(0xFFD2F3DC)
val RicqRed = Color(0xFFD62034)
val RicqInk = Color(0xFF111714)
val RicqMuted = Color(0xFF7B8781)
val RicqSurface = Color(0xFFF4F7F5)
val RicqLine = Color(0xFFE3E9E5)
val RicqOnline = Color(0xFF21C45D)

@Composable
fun RicqTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = RicqGreen,
            onPrimary = Color.White,
            primaryContainer = RicqMint,
            onPrimaryContainer = RicqInk,
            secondary = RicqGreenDark,
            onSecondary = Color.White,
            secondaryContainer = RicqMintStrong,
            onSecondaryContainer = RicqInk,
            background = Color.White,
            onBackground = RicqInk,
            surface = Color.White,
            onSurface = RicqInk,
            surfaceVariant = RicqSurface,
            onSurfaceVariant = RicqMuted,
            outline = RicqLine,
            error = RicqRed,
            onError = Color.White,
        ),
        typography = Typography(
            headlineLarge = TextStyle(
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
            ),
            headlineMedium = TextStyle(
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
            ),
            titleLarge = TextStyle(
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            ),
            titleMedium = TextStyle(
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
            labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        ),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(30.dp),
        ),
        content = content,
    )
}
