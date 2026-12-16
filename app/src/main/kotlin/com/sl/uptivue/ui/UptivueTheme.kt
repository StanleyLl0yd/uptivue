package com.sl.uptivue.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.sl.uptivue.data.ThemePreference

private const val LIGHT_PRIMARY = 0xFF2856B8
private const val LIGHT_SECONDARY = 0xFF087F76
private const val LIGHT_BACKGROUND = 0xFFF4F7FB
private const val LIGHT_TEXT = 0xFF152337
private const val LIGHT_MUTED = 0xFF52647A
private const val DARK_PRIMARY = 0xFF8CACFF
private const val DARK_ON_PRIMARY = 0xFF102349
private const val DARK_SECONDARY = 0xFF5ED9BC
private const val DARK_BACKGROUND = 0xFF101722
private const val DARK_SURFACE = 0xFF1B2839
private const val DARK_TEXT = 0xFFE5EDF8
private const val DARK_MUTED = 0xFF94A3B8

private val light =
    lightColorScheme(
        primary = Color(LIGHT_PRIMARY),
        onPrimary = Color.White,
        secondary = Color(LIGHT_SECONDARY),
        background = Color(LIGHT_BACKGROUND),
        surface = Color.White,
        onSurface = Color(LIGHT_TEXT),
        onBackground = Color(LIGHT_TEXT),
        onSurfaceVariant = Color(LIGHT_MUTED),
    )

private val dark =
    darkColorScheme(
        primary = Color(DARK_PRIMARY),
        onPrimary = Color(DARK_ON_PRIMARY),
        secondary = Color(DARK_SECONDARY),
        background = Color(DARK_BACKGROUND),
        surface = Color(DARK_SURFACE),
        onSurface = Color(DARK_TEXT),
        onBackground = Color(DARK_TEXT),
        onSurfaceVariant = Color(DARK_MUTED),
    )

@Composable
internal fun currentColorScheme(state: SettingsState): ColorScheme {
    val theme = (state as? SettingsState.Ready)?.theme ?: ThemePreference.SYSTEM
    val darkTheme = theme == ThemePreference.DARK || (theme == ThemePreference.SYSTEM && isSystemInDarkTheme())
    return if (darkTheme) dark else light
}
