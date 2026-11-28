package dev.local.keyscroll.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LavenderLightColors = lightColorScheme(
    primary = Color(0xFF6E47E6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEAE2FF),
    onPrimaryContainer = Color(0xFF261459),
    secondary = Color(0xFF8C6BB8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1EBFA),
    onSecondaryContainer = Color(0xFF3A245E),
    tertiary = Color(0xFF7D5BA6),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEDE6FA),
    onTertiaryContainer = Color(0xFF301B4D),
    background = Color(0xFFF8F6FC),
    onBackground = Color(0xFF221A33),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF221A33),
    surfaceVariant = Color(0xFFF2EEF9),
    onSurfaceVariant = Color(0xFF63567A),
    outlineVariant = Color(0xFFE3DAF2),
    error = Color(0xFF9E3B63),
    errorContainer = Color(0xFFF9ECF2),
    onErrorContainer = Color(0xFF5A1935)
)

private val VioletDarkColors = darkColorScheme(
    primary = Color(0xFFCBB6FF),
    onPrimary = Color(0xFF2E176B),
    primaryContainer = Color(0xFF432889),
    onPrimaryContainer = Color(0xFFEAE2FF),
    secondary = Color(0xFFBBA3E0),
    onSecondary = Color(0xFF321E54),
    secondaryContainer = Color(0xFF392957),
    onSecondaryContainer = Color(0xFFEDE6FA),
    tertiary = Color(0xFFD3C0F5),
    onTertiary = Color(0xFF362159),
    tertiaryContainer = Color(0xFF47316B),
    onTertiaryContainer = Color(0xFFF1EBFA),
    background = Color(0xFF14101E),
    onBackground = Color(0xFFF0EBFA),
    surface = Color(0xFF1D172B),
    onSurface = Color(0xFFF0EBFA),
    surfaceVariant = Color(0xFF28203B),
    onSurfaceVariant = Color(0xFFC2B5D9),
    outlineVariant = Color(0xFF3E3259),
    error = Color(0xFFF0A1BE),
    errorContainer = Color(0xFF5B253B),
    onErrorContainer = Color(0xFFFFDCE8)
)

/** Lavender light and violet dark Material 3 theme for KeyScroll. */
@Composable
fun KeyScrollTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) VioletDarkColors else LavenderLightColors

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
