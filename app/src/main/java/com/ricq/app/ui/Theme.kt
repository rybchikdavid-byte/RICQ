package com.ricq.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// RICQ dark "night garden" palette: near-black green, lime accent, glass cards.
val RicqBg = Color(0xFF050A07)
val RicqBgDeep = Color(0xFF020504)
val RicqSurface = Color(0xFF0D1811)
val RicqSurfaceHi = Color(0xFF13251A)
val RicqLine = Color(0xFF20382A)
val RicqGreen = Color(0xFFA8F25C)
val RicqGreenDark = Color(0xFF8BDD45)
val RicqGreenSoft = Color(0xFF1D3B25)
val RicqMint = Color(0xFF14281B)
val RicqMintStrong = Color(0xFF1B3624)
val RicqRed = Color(0xFFFF6B6B)
val RicqInk = Color(0xFFF2FFF6)
val RicqMuted = Color(0xFF8CA598)
val RicqOnGreen = Color(0xFF07120A)
val RicqOnline = Color(0xFFA8F25C)
val RicqGlow = Color(0xFF38E06E)

@Composable
fun RicqTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = RicqGreen,
            onPrimary = RicqOnGreen,
            primaryContainer = RicqGreenSoft,
            onPrimaryContainer = RicqGreen,
            secondary = RicqGreenDark,
            onSecondary = RicqOnGreen,
            secondaryContainer = RicqMintStrong,
            onSecondaryContainer = RicqInk,
            background = RicqBg,
            onBackground = RicqInk,
            surface = RicqSurface,
            onSurface = RicqInk,
            surfaceVariant = RicqSurfaceHi,
            onSurfaceVariant = RicqMuted,
            outline = RicqLine,
            error = RicqRed,
            onError = Color(0xFF1A0505),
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
