package com.dskmusic.ritmia.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dskmusic.ritmia.RitmiaApp

/** Tema Material 3 derivado del acento (como en Eliminai), con tipografía ligera de juego minimalista. */
@Composable
fun RitmiaTheme(content: @Composable () -> Unit) {
    val p = RitmiaApp.prefs
    val dark = when (p.theme) { 1 -> false; 2, 3 -> true; else -> isSystemInDarkTheme() }
    val oled = p.theme == 3
    val accent = Color(p.accent)
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
    val scheme = if (dark) {
        val bg = if (oled) Color.Black else Color(0xFF0D0D12)
        val surf = if (oled) Color(0xFF0A0A0C) else Color(0xFF17171E)
        darkColorScheme(
            primary = accent, onPrimary = onAccent, secondary = accent, onSecondary = onAccent,
            primaryContainer = accent.copy(alpha = 0.28f).compositeOver(surf), onPrimaryContainer = Color.White,
            secondaryContainer = accent.copy(alpha = 0.22f).compositeOver(surf), onSecondaryContainer = Color.White,
            background = bg, onBackground = Color(0xFFEDEDF2),
            surface = bg, onSurface = Color(0xFFEDEDF2),
            surfaceVariant = surf, onSurfaceVariant = Color(0xFFB8B8C4),
            surfaceContainer = surf, surfaceContainerHigh = Color(0xFF22222B), surfaceContainerHighest = Color(0xFF2A2A34),
            surfaceContainerLow = surf, outline = Color(0xFF555562),
        )
    } else {
        val surf = Color(0xFFF0F0F5)
        lightColorScheme(
            primary = accent, onPrimary = onAccent, secondary = accent, onSecondary = onAccent,
            primaryContainer = accent.copy(alpha = 0.22f).compositeOver(Color.White), onPrimaryContainer = Color.Black,
            secondaryContainer = accent.copy(alpha = 0.18f).compositeOver(Color.White), onSecondaryContainer = Color.Black,
            background = Color(0xFFFAFAFD), surface = Color(0xFFFAFAFD),
            surfaceVariant = surf, surfaceContainer = surf, surfaceContainerHigh = Color(0xFFE8E8EF), surfaceContainerHighest = Color(0xFFDFDFE8),
            surfaceContainerLow = surf,
        )
    }
    // Tipografía ligera, estilo juego minimalista: títulos finos y etiquetas contracking amplio.
    val type = Typography(
        displayLarge = TextStyle(fontWeight = FontWeight.Light, fontSize = 57.sp, letterSpacing = (-0.5).sp),
        displayMedium = TextStyle(fontWeight = FontWeight.Light, fontSize = 45.sp),
        headlineLarge = TextStyle(fontWeight = FontWeight.Light, fontSize = 32.sp, letterSpacing = 0.5.sp),
        headlineMedium = TextStyle(fontWeight = FontWeight.Light, fontSize = 28.sp, letterSpacing = 0.5.sp),
        headlineSmall = TextStyle(fontWeight = FontWeight.Light, fontSize = 24.sp, letterSpacing = 0.5.sp),
        titleLarge = TextStyle(fontWeight = FontWeight.Light, fontSize = 22.sp, letterSpacing = 0.8.sp),
        titleMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, letterSpacing = 0.4.sp),
        titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, letterSpacing = 1.2.sp),
        bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp),
        bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp),
        bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp),
        labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, letterSpacing = 1.sp),
        labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 1.2.sp),
        labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 1.4.sp),
    )
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
