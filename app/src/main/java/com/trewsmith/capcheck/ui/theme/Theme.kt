package com.trewsmith.capcheck.ui.theme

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

private val DarkColorScheme = darkColorScheme(
    primary = MutedTeal,
    secondary = WarmSurface,
    tertiary = PositiveGreen,
    background = SlateNavy,
    surface = Color(0xFF323B47),
    onPrimary = Color.White,
    onSecondary = OnDarkText,
    onTertiary = Color.White,
    onBackground = OnDarkText,
    onSurface = OnDarkText,
    error = NegativeRed
)

private val LightColorScheme = lightColorScheme(
    primary = MutedTeal,
    secondary = WarmSurface,
    tertiary = PositiveGreen,
    background = WarmCream,
    surface = WarmSurface,
    onPrimary = Color.White,
    onSecondary = CharcoalText,
    onTertiary = Color.White,
    onBackground = CharcoalText,
    onSurface = CharcoalText,
    error = NegativeRed
)

@Composable
fun CapCheckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
