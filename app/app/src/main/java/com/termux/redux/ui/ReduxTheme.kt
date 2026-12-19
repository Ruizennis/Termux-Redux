package com.termux.redux.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val AccentPresets: List<Pair<String, Color>> = listOf(
    "teal" to Color(0xFF0E637B),
    "indigo" to Color(0xFF3F51B5),
    "emerald" to Color(0xFF0F766E),
    "amber" to Color(0xFFB45309),
    "rose" to Color(0xFFBE123C),
    "slate" to Color(0xFF475569),
)

private fun presetColor(key: String): Color =
    AccentPresets.firstOrNull { it.first == key }?.second ?: Color(0xFF0E637B)

private fun buildLightScheme(accent: Color): ColorScheme = lightColorScheme(
    primary = accent, onPrimary = Color.White,
    primaryContainer = accent.copy(alpha = 0.16f), onPrimaryContainer = accent,
    secondary = accent, surface = Color(0xFFF6F9FC),
    surfaceVariant = Color(0xFFE8EEF3), background = Color(0xFFF8FAFC),
)

private fun buildDarkScheme(accent: Color): ColorScheme = darkColorScheme(
    primary = accent, onPrimary = Color.Black,
    primaryContainer = accent.copy(alpha = 0.28f), onPrimaryContainer = Color.White,
    secondary = accent, surface = Color(0xFF12161B),
    surfaceVariant = Color(0xFF1D242C), background = Color(0xFF0E1216),
)

private fun ColorScheme.toOled(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF050505),
    surfaceContainer = Color(0xFF0A0A0A),
    surfaceContainerHigh = Color(0xFF121212),
    surfaceContainerHighest = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFF121212),
    outlineVariant = Color(0xFF262626),
)

@Composable
fun ReduxTheme(
    themeMode: String = "system",
    useDynamicColors: Boolean = true,
    accentPreset: String = "teal",
    content: @Composable () -> Unit,
) {
    val isOled = themeMode == "oled"
    val darkTheme = when (themeMode) {
        "dark", "oled" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val base = if (useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        val accent = presetColor(accentPreset)
        if (darkTheme) buildDarkScheme(accent) else buildLightScheme(accent)
    }
    MaterialTheme(colorScheme = if (isOled) base.toOled() else base, content = content)
}
