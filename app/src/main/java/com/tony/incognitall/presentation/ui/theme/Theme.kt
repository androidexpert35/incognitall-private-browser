package com.tony.incognitall.presentation.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ColorScheme = darkColorScheme(
    primary = Protection,
    onPrimary = OnProtection,
    primaryContainer = OnProtection,
    onPrimaryContainer = Protection,
    inversePrimary = OnProtection,
    secondary = Protection,
    onSecondary = OnProtection,
    secondaryContainer = OnProtection,
    onSecondaryContainer = Protection,
    tertiary = Warning,
    onTertiary = Ground,
    tertiaryContainer = Raised,
    onTertiaryContainer = Warning,
    background = Ground,
    onBackground = TextPrimary,
    surface = Ground,
    onSurface = TextPrimary,
    surfaceVariant = Raised,
    onSurfaceVariant = TextMuted,
    surfaceTint = Protection,
    inverseSurface = TextPrimary,
    inverseOnSurface = Ground,
    outline = DisabledIcon,
    outlineVariant = Line,
    surfaceBright = Raised,
    surfaceDim = Ground,
    surfaceContainerLowest = Ground,
    surfaceContainerLow = Chrome,
    surfaceContainer = Chrome,
    surfaceContainerHigh = Chrome,
    surfaceContainerHighest = Raised,
)

/**
 * App theme: the redesign palette and typeface.
 *
 * There is one dark scheme. Wallpaper-based dynamic color is deliberately not used, so the app
 * looks the same on every device.
 *
 * @param content The composable content to theme.
 */
@Composable
fun IncognitAllPrivateBrowserTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ColorScheme,
        typography = Typography,
        content = content,
    )
}
