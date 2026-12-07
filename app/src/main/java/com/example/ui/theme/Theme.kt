package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val StudioDarkColorScheme = darkColorScheme(
    primary = VioletPrimary,
    onPrimary = TextPrimary,
    primaryContainer = VioletDeep,
    onPrimaryContainer = VioletBright,
    secondary = CyanAccent,
    onSecondary = StudioBgDeep,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = CyanAccent,
    tertiary = MagentaAccent,
    onTertiary = StudioBgDeep,
    background = StudioBgDeep,
    onBackground = TextPrimary,
    surface = StudioBgSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioCardSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = StudioCardSurface,
    surfaceContainerHigh = StudioCardElevated,
    outline = StudioBorder,
    outlineVariant = StudioBorder.copy(alpha = 0.55f),
    error = CoralError,
    onError = StudioBgDeep
)

@Composable
fun Code2VideoTheme(
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        content = content
    )
}
