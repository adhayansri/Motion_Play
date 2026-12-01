package com.motionplay.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MotionPlayDarkColorScheme = darkColorScheme(
    primary = PrimaryNeon,
    onPrimary = Color(0xFF00363D),
    primaryContainer = Color(0xFF004F58),
    onPrimaryContainer = Color(0xFF98F8FF),
    secondary = SecondaryPurple,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF3F1DDB),
    onSecondaryContainer = Color(0xFFEADDFF),
    tertiary = AccentPink,
    background = DarkBackground,
    surface = DarkSurface,
    surfaceVariant = DarkSurfaceVariant,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary
)

@Composable
fun MotionPlayTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MotionPlayDarkColorScheme,
        typography = Typography,
        content = content
    )
}
