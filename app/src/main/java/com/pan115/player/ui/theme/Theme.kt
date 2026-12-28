package com.pan115.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Deep cinema liquid-glass palette
val ObsidianBg = Color(0xFF050811)
val DeepSapphire = Color(0xFF0B1528)
val SlateSurface = Color(0xFF0E1626)
val SlateCard = Color(0xFF141E30)

val GlassFillDark = Color(0x88111A2B)
val GlassFillElevated = Color(0xA6162238)
val GlassFillHud = Color(0x9E0A101D)
val GlassFillSubtle = Color(0x5218263E)

val GlassRimBright = Color(0x70FFFFFF)
val GlassRimCyan = Color(0x457DD3FC)
val GlassRimSubtle = Color(0x1AFFFFFF)
val GlassRimBottom = Color(0x30C4B5FD)

val SkyAccent = Color(0xFF56CCF2)
val IceCyan = Color(0xFF7DD3FC)
val LiquidViolet = Color(0xFF818CF8)
val VipAmber = Color(0xFFFBBF24)
val VipGlow = Color(0x55F59E0B)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)
val DangerRed = Color(0xFFFB7185)
val EmeraldOk = Color(0xFF34D399)

private val LiquidCinemaScheme = darkColorScheme(
    primary = SkyAccent,
    onPrimary = Color(0xFF041A27),
    secondary = VipAmber,
    onSecondary = Color(0xFF1F1200),
    tertiary = LiquidViolet,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCard,
    onSurfaceVariant = TextSecondary,
    error = DangerRed
)

private val LiquidTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 23.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun Pan115Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LiquidCinemaScheme,
        typography = LiquidTypography,
        content = content
    )
}
