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

val GlassFillDark = Color(0x9610192A)
val GlassFillElevated = Color(0xB8152238)
val GlassFillHud = Color(0xB309101E)
val GlassFillSubtle = Color(0x5E18263E)

val GlassRimBright = Color(0x78FFFFFF)
val GlassRimCyan = Color(0x4D7DD3FC)
val GlassRimSubtle = Color(0x1EFFFFFF)
val GlassRimBottom = Color(0x36C4B5FD)

val SkyAccent = Color(0xFF56CCF2)
val IceCyan = Color(0xFF7DD3FC)
val LiquidViolet = Color(0xFF818CF8)
val VipAmber = Color(0xFFFBBF24)
val VipGlow = Color(0x55F59E0B)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFFA5B4C8)
val TextTertiary = Color(0xFF7B8CA3)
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
        fontSize = 22.sp,
        lineHeight = 29.sp,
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
        lineHeight = 17.sp,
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
        fontSize = 11.sp,
        lineHeight = 15.sp,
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
