package com.jadefairbanks.tracktikhelper.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F4C81),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E6F7),
    onPrimaryContainer = Color(0xFF07243F),
    secondary = Color(0xFF3E6373),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD4E8F1),
    onSecondaryContainer = Color(0xFF102A35),
    surface = Color(0xFFF8FAFC),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE7EEF5),
    onSurfaceVariant = Color(0xFF475569),
    error = Color(0xFFB91C1C),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8CC5F8),
    onPrimary = Color(0xFF072B4A),
    primaryContainer = Color(0xFF0D3E69),
    onPrimaryContainer = Color(0xFFD6E6F7),
    secondary = Color(0xFFA7CADA),
    onSecondary = Color(0xFF12303D),
    secondaryContainer = Color(0xFF284856),
    onSecondaryContainer = Color(0xFFD4E8F1),
    surface = Color(0xFF0F172A),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA)
)

object StatusColors {
    val SuccessBg = Color(0xFFDCFCE7)
    val SuccessFg = Color(0xFF166534)
    val WarningBg = Color(0xFFFEF3C7)
    val WarningFg = Color(0xFF92400E)
    val ErrorBg = Color(0xFFFEE2E2)
    val ErrorFg = Color(0xFF991B1B)
    val InfoBg = Color(0xFFE0E7FF)
    val InfoFg = Color(0xFF3730A3)
    val NeutralBg = Color(0xFFE2E8F0)
    val NeutralFg = Color(0xFF334155)
}

@Composable
fun TrackTikForwarderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
