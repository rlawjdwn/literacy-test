package com.agentedu.nativeapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0EA5E9),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF5F6FB),
    onBackground = Color(0xFF1A1C22),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1C22),
    surfaceVariant = Color(0xFFECEEF5),
    onSurfaceVariant = Color(0xFF4A4E5A),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    outline = Color(0xFFCBD0DC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9BA6FF),
    onPrimary = Color(0xFF1E1B4B),
    primaryContainer = Color(0xFF312E81),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF072235),
    background = Color(0xFF11131A),
    onBackground = Color(0xFFE7E9F0),
    surface = Color(0xFF1A1D26),
    onSurface = Color(0xFFE7E9F0),
    surfaceVariant = Color(0xFF262A36),
    onSurfaceVariant = Color(0xFFB7BCCB),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    outline = Color(0xFF3A3F4D),
)

@Composable
fun EduTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
