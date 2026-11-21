package com.roastbattle.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/** Same in both modes: the brand red reads well on dark and light. */
val Brand = Color(0xFFFF3D57)

// Dark: a comedy-club stage at night.
private val DarkScheme = darkColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    secondary = Color(0xFFFFC93C),
    onSecondary = Color(0xFF241A00),
    background = Color(0xFF16101F),
    onBackground = Color.White,
    surface = Color(0xFF16101F),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF2A1F3D),
    onSurfaceVariant = Color(0xFFB8AFC9),
    surfaceContainer = Color(0xFF221A30),
    outline = Color(0xFF4A3E5E),
    error = Color(0xFFFF6B6B),
)

// Light: the same club with the house lights up.
private val LightScheme = lightColorScheme(
    primary = Color(0xFFE5243F),
    onPrimary = Color.White,
    // Darker gold: bright yellow text is unreadable on a light background.
    secondary = Color(0xFFA86E00),
    onSecondary = Color.White,
    background = Color(0xFFFBF7FF),
    onBackground = Color(0xFF1C1424),
    surface = Color(0xFFFBF7FF),
    onSurface = Color(0xFF1C1424),
    surfaceVariant = Color(0xFFE9DFF5),
    onSurfaceVariant = Color(0xFF5E5470),
    surfaceContainer = Color(0xFFF2ECF8),
    outline = Color(0xFFCBBFDB),
    error = Color(0xFFC62828),
)

/** Card background. */
val Panel: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainer

/** Highlighted card / judge's bench background. */
val PanelHigh: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant

/** Secondary text. */
val Muted: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant

/** Winner / trophy / code accent. */
val Gold: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondary

/** Fouls and errors. */
val Foul: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error

/** Follows the phone's dark/light setting (and switches live when it changes). */
@Composable
fun RoastBattleTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkScheme else LightScheme, content = content)
}
