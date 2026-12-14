package com.wusper.floatpet.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class WusperPalette(
    val isDark: Boolean,
    val paper: Color,
    val ink: Color,
    val mute: Color,
    val line: Color,
    val wash: Color,
    val surface: Color,
    val pillBg: Color,
    val pillInk: Color,
)

val LightWusperPalette = WusperPalette(
    isDark = false,
    paper = Color(0xFFFFFFFF),
    ink = Color(0xFF0B0B0C),
    mute = Color(0xFF6E6E73),
    line = Color(0xFFE4E4E7),
    wash = Color(0xFFF5F5F7),
    surface = Color(0xFFECECF0),
    pillBg = Color(0xFF0B0B0C),
    pillInk = Color(0xFFFFFFFF),
)

val DarkWusperPalette = WusperPalette(
    isDark = true,
    paper = Color(0xFF0B0B0C),
    ink = Color(0xFFFFFFFF),
    mute = Color(0xFF8E8E93),
    line = Color(0xFF27272A),
    wash = Color(0xFF161618),
    surface = Color(0xFF222226),
    pillBg = Color(0xFFFFFFFF),
    pillInk = Color(0xFF0B0B0C),
)

val LocalWusperPalette = staticCompositionLocalOf { LightWusperPalette }

private val WusperTypography = Typography(
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun WusperFloatTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkWusperPalette else LightWusperPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.ink,
            onPrimary = palette.paper,
            secondary = palette.mute,
            background = palette.paper,
            onBackground = palette.ink,
            surface = palette.wash,
            onSurface = palette.ink,
            surfaceVariant = palette.surface,
            onSurfaceVariant = palette.mute,
            outline = palette.line,
        )
    } else {
        lightColorScheme(
            primary = palette.ink,
            onPrimary = palette.paper,
            secondary = palette.mute,
            background = palette.paper,
            onBackground = palette.ink,
            surface = palette.wash,
            onSurface = palette.ink,
            surfaceVariant = palette.surface,
            onSurfaceVariant = palette.mute,
            outline = palette.line,
        )
    }

    CompositionLocalProvider(LocalWusperPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WusperTypography,
            content = content,
        )
    }
}
