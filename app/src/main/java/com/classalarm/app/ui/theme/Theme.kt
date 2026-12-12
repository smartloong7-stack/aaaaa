package com.classalarm.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E63E9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF001C52),
    secondary = Color(0xFF168A59),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2F5E5),
    onSecondaryContainer = Color(0xFF002113),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEDD5),
    onTertiaryContainer = Color(0xFF7C2D12),
    background = Color(0xFFF6F8FC),
    surface = Color.White,
    surfaceVariant = Color(0xFFEAF0F8),
    onSurface = Color(0xFF18202C),
    onSurfaceVariant = Color(0xFF536175)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF74A8FF),
    onPrimary = Color(0xFF002D73),
    primaryContainer = Color(0xFF183A73),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = Color(0xFF5FD3A2),
    onSecondary = Color(0xFF003822),
    secondaryContainer = Color(0xFF124A34),
    onSecondaryContainer = Color(0xFFD2F5E5),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF4A2E0B),
    onTertiaryContainer = Color(0xFFFFE4B5),
    background = Color(0xFF11151C),
    surface = Color(0xFF191F29),
    surfaceVariant = Color(0xFF242D3B),
    onSurface = Color(0xFFECF1F8),
    onSurfaceVariant = Color(0xFF9EADC2)
)

@Composable
fun ClassAlarmTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
