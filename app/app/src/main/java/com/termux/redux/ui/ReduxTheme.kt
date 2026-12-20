package com.termux.redux.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.termux.redux.ReduxPrefs

val AccentPresets: List<Pair<String, Color>> = listOf(
    "mono" to Color(0xFF757575),
    "teal" to Color(0xFF0E637B), "indigo" to Color(0xFF3F51B5),
    "emerald" to Color(0xFF0F766E), "amber" to Color(0xFFB45309),
    "rose" to Color(0xFFBE123C), "slate" to Color(0xFF475569),
)

private fun presetColor(key: String) = AccentPresets.firstOrNull { it.first == key }?.second ?: Color(0xFF0E637B)

private fun buildLight(a: Color) = lightColorScheme(
    primary = a, onPrimary = Color.White, primaryContainer = a.copy(alpha = 0.16f), onPrimaryContainer = a,
    secondary = a, surface = Color(0xFFF6F9FC), surfaceVariant = Color(0xFFE8EEF3), background = Color(0xFFF8FAFC),
)


private fun buildMonoLight() = lightColorScheme(
    primary = Color(0xFF202124), onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E2E6), onPrimaryContainer = Color(0xFF1F1F1F),
    secondary = Color(0xFF4A4A4A), secondaryContainer = Color(0xFFE6E6E6), onSecondaryContainer = Color(0xFF1F1F1F),
    background = Color(0xFFF2F2F2), surface = Color(0xFFF2F2F2),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F5F5),
    surfaceContainer = Color(0xFFEEEEEE), surfaceContainerHigh = Color(0xFFE4E4E4),
    surfaceContainerHighest = Color(0xFFDADADA), surfaceVariant = Color(0xFFE8E8E8),
    outlineVariant = Color(0xFFD0D0D0),
)

private fun buildMonoDark() = darkColorScheme(
    primary = Color(0xFFE8EAED), onPrimary = Color(0xFF121212),
    primaryContainer = Color(0xFF333333), onPrimaryContainer = Color.White,
    secondary = Color(0xFFBDBDBD), secondaryContainer = Color(0xFF2C2C2C), onSecondaryContainer = Color.White,
    background = Color(0xFF121212), surface = Color(0xFF121212),
    surfaceContainerLowest = Color(0xFF1C1C1C), surfaceContainerLow = Color(0xFF161616),
    surfaceContainer = Color(0xFF1E1E1E), surfaceContainerHigh = Color(0xFF262626),
    surfaceContainerHighest = Color(0xFF2F2F2F), surfaceVariant = Color(0xFF242424),
    outlineVariant = Color(0xFF383838),
)

private fun buildDark(a: Color) = darkColorScheme(
    primary = a, onPrimary = Color.Black, primaryContainer = a.copy(alpha = 0.28f), onPrimaryContainer = Color.White,
    secondary = a, surface = Color(0xFF12161B), surfaceVariant = Color(0xFF1D242C), background = Color(0xFF0E1216),
)

private fun ColorScheme.toOledDark() = copy(
    background = Color.Black, surface = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF050505),
    surfaceContainer = Color(0xFF0A0A0A), surfaceContainerHigh = Color(0xFF121212),
    surfaceContainerHighest = Color(0xFF1A1A1A), surfaceVariant = Color(0xFF121212), outlineVariant = Color(0xFF262626),
)

private fun ColorScheme.toOledLight() = copy(
    background = Color.White, surface = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainer = Color(0xFFF5F5F5), surfaceContainerHigh = Color(0xFFEEEEEE),
    surfaceContainerHighest = Color(0xFFE6E6E6), surfaceVariant = Color(0xFFF2F2F2), outlineVariant = Color(0xFFE0E0E0),
)

@Composable
fun ReduxTheme(
    themeMode: String = "system",
    useDynamicColors: Boolean = true,
    accentPreset: String = "teal",
    useOled: Boolean = ReduxPrefs.useOled,
    content: @Composable () -> Unit,
) {
    val effectiveMode = if (themeMode == "oled") "dark" else themeMode
    val oled = useOled || themeMode == "oled"
    val darkTheme = when (effectiveMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val base = if (useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        val a = presetColor(accentPreset)
        if (accentPreset == "mono") { if (darkTheme) buildMonoDark() else buildMonoLight() } else if (darkTheme) buildDark(a) else buildLight(a)
    }
    val finalScheme = when {
        oled && darkTheme -> base.toOledDark()
        oled && !darkTheme -> base.toOledLight()
        else -> base
    }
    MaterialTheme(colorScheme = finalScheme, content = content)
}
