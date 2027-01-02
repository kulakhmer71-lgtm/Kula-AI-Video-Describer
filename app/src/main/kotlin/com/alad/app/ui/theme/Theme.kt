package com.kula.audiodubbing.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

data class TimePalette(
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val onSecondary: Color,
    val onBackground: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val dark: Boolean
) {
    val backgroundGradient: List<Color>
        get() = listOf(backgroundTop, backgroundBottom)
}

val LocalTimePalette = staticCompositionLocalOf {
    TimePalette(
        Color(0xFFF4F7FA), Color(0xFFEAF0F4), Color.White, Color(0xFFEAF0F4),
        Color(0xFF075B78), Color.White, Color(0xFF00695C), Color.White,
        Color(0xFF172B3A), Color(0xFF172B3A), Color(0xFF405563), Color(0xFF8AB9C6), false
    )
}

private fun paletteForHour(hour: Int): TimePalette = when (hour) {
    in 5..11 -> TimePalette(
        Color(0xFFFFF4D9), Color(0xFFF4E8D5), Color(0xFFFFFCF5), Color(0xFFF1E5D2),
        Color(0xFF79521F), Color.White, Color(0xFF536B55), Color.White,
        Color(0xFF352A1D), Color(0xFF352A1D), Color(0xFF65553F), Color(0xFFB8A17C), false
    )
    12 -> TimePalette(
        Color(0xFFE5F4FF), Color(0xFFD8EAF7), Color(0xFFF8FCFF), Color(0xFFDDECF5),
        Color(0xFF075B78), Color.White, Color(0xFF00695C), Color.White,
        Color(0xFF172B3A), Color(0xFF172B3A), Color(0xFF405563), Color(0xFF8AB9C6), false
    )
    in 13..17 -> TimePalette(
        Color(0xFFFFE8D8), Color(0xFFF5DCE0), Color(0xFFFFF8F5), Color(0xFFF5E3E1),
        Color(0xFF874A2C), Color.White, Color(0xFF7D455A), Color.White,
        Color(0xFF3C2926), Color(0xFF3C2926), Color(0xFF6C514D), Color(0xFFC49A91), false
    )
    in 18..20 -> TimePalette(
        Color(0xFF29264A), Color(0xFF171E3A), Color(0xFF332F55), Color(0xFF403B64),
        Color(0xFFC9B9FF), Color(0xFF20183C), Color(0xFF86D7D1), Color(0xFF103331),
        Color(0xFFF5F1FF), Color(0xFFF5F1FF), Color(0xFFD0C9E8), Color(0xFF77719A), true
    )
    else -> TimePalette(
        Color(0xFF071426), Color(0xFF0A1D32), Color(0xFF10243A), Color(0xFF1A344B),
        Color(0xFFF6C85F), Color(0xFF2A2109), Color(0xFF58D6D0), Color(0xFF073331),
        Color(0xFFEAF2FF), Color(0xFFEAF2FF), Color(0xFFB9C9DA), Color(0xFF536E87), true
    )
}

@Composable
fun ALADTheme(hour: Int, content: @Composable () -> Unit) {
    val palette = paletteForHour(hour)
    val colorScheme = if (palette.dark) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.surfaceVariant,
            onPrimaryContainer = palette.onSurface,
            secondary = palette.secondary,
            onSecondary = palette.onSecondary,
            secondaryContainer = palette.surfaceVariant,
            onSecondaryContainer = palette.onSurface,
            tertiary = palette.secondary,
            onTertiary = palette.onSecondary,
            background = palette.backgroundTop,
            onBackground = palette.onBackground,
            surface = palette.surface,
            onSurface = palette.onSurface,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.onSurfaceVariant,
            outline = palette.outline,
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005)
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.surfaceVariant,
            onPrimaryContainer = palette.onSurface,
            secondary = palette.secondary,
            onSecondary = palette.onSecondary,
            secondaryContainer = palette.surfaceVariant,
            onSecondaryContainer = palette.onSurface,
            tertiary = palette.secondary,
            onTertiary = palette.onSecondary,
            background = palette.backgroundTop,
            onBackground = palette.onBackground,
            surface = palette.surface,
            onSurface = palette.onSurface,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.onSurfaceVariant,
            outline = palette.outline,
            error = Color(0xFFB3261E),
            onError = Color.White
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val context = view.context
            if (context is Activity) {
                val window = context.window
                window.statusBarColor = palette.backgroundTop.toArgb()
                window.navigationBarColor = palette.backgroundBottom.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !palette.dark
                controller.isAppearanceLightNavigationBars = !palette.dark
            }
        }
    }

    CompositionLocalProvider(LocalTimePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography(),
            content = content
        )
    }
}
