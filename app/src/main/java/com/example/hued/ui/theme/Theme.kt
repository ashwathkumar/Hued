package com.example.hued.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Note there is no dynamic colour here, on purpose.
 *
 * Material You would tint every surface from the user's wallpaper, which is exactly the wrong
 * thing for an app whose output is a colour judgement: the surrounding hue shifts how the swatch
 * beside it is read. The scheme is fixed and neutral in both light and dark.
 */

private val LightScheme = lightColorScheme(
    primary = AccentLight,
    onPrimary = Color.White,
    primaryContainer = AccentContainerLight,
    onPrimaryContainer = InkLight,
    secondary = InkMutedLight,
    onSecondary = Color.White,
    secondaryContainer = SurfaceVariantLight,
    onSecondaryContainer = InkLight,
    tertiary = InkMutedLight,
    onTertiary = Color.White,
    background = BackgroundLight,
    onBackground = InkLight,
    surface = SurfaceLight,
    onSurface = InkLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = InkMutedLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ErrorLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    inverseSurface = Color(0xFF2E2E2E),
    inverseOnSurface = Color(0xFFF2F2F2),
    scrim = Color.Black,
)

private val DarkScheme = darkColorScheme(
    primary = AccentDark,
    onPrimary = Color(0xFF1A1A1A),
    primaryContainer = AccentContainerDark,
    onPrimaryContainer = InkDark,
    secondary = InkMutedDark,
    onSecondary = Color(0xFF1A1A1A),
    secondaryContainer = SurfaceVariantDark,
    onSecondaryContainer = InkDark,
    tertiary = InkMutedDark,
    onTertiary = Color(0xFF1A1A1A),
    background = BackgroundDark,
    onBackground = InkDark,
    surface = SurfaceDark,
    onSurface = InkDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = InkMutedDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ErrorDark,
    onError = Color(0xFF601410),
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    inverseSurface = Color(0xFFE6E6E6),
    inverseOnSurface = Color(0xFF1F1F1F),
    scrim = Color.Black,
)

@Composable
fun HuedTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = Typography,
        content = content,
    )
}
