package com.geekrainy.glhub.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightScheme = lightColorScheme(
    primary = Color(0xFF12628F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFE5F6),
    onPrimaryContainer = Color(0xFF00263C),
    secondary = Color(0xFFA87718),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFBEBC7),
    onSecondaryContainer = Color(0xFF33240A),
    tertiary = Color(0xFF2F6D55),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF14202B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14202B),
    surfaceVariant = Color(0xFFEDF2F7),
    onSurfaceVariant = Color(0xFF4A5B6B),
    outline = Color(0xFFB4C1CC),
    outlineVariant = Color(0xFFDCE4EB),
    error = Color(0xFFB3261E),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF8DCBF2),
    onPrimary = Color(0xFF00344F),
    primaryContainer = Color(0xFF0B4A6E),
    onPrimaryContainer = Color(0xFFCFE5F6),
    secondary = Color(0xFFE7C578),
    onSecondary = Color(0xFF3E2E05),
    secondaryContainer = Color(0xFF574314),
    onSecondaryContainer = Color(0xFFFBEBC7),
    tertiary = Color(0xFF9AD3B6),
    background = Color(0xFF0E151B),
    onBackground = Color(0xFFE3E9EF),
    surface = Color(0xFF151E25),
    onSurface = Color(0xFFE3E9EF),
    surfaceVariant = Color(0xFF212D36),
    onSurfaceVariant = Color(0xFFB6C4D0),
    outline = Color(0xFF44535F),
    outlineVariant = Color(0xFF2A3742),
    error = Color(0xFFF2B8B5),
)

@Composable
fun GlhubTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
}
