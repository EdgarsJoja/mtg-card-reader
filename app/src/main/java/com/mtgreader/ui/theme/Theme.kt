package com.mtgreader.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Amber = Color(0xFFE0A526)
private val DeepPurple = Color(0xFF5B3FA8)

private val LightColors = lightColorScheme(
    primary = DeepPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8DDFF),
    onPrimaryContainer = Color(0xFF1C0062),
    secondary = Color(0xFF7A5900),
    secondaryContainer = Color(0xFFFFDEA6),
    tertiary = Color(0xFF00696E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFCFBCFF),
    onPrimary = Color(0xFF320A8A),
    primaryContainer = Color(0xFF4A2A98),
    onPrimaryContainer = Color(0xFFE8DDFF),
    secondary = Amber,
    secondaryContainer = Color(0xFF5C4200),
    tertiary = Color(0xFF4FD8DE),
    background = Color(0xFF131218),
    surface = Color(0xFF131218),
)

@Composable
fun MtgReaderTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, typography = Typography(), content = content)
}

/** Classic MTG colour identities, used for mana symbols and deck colour pips. */
object ManaColors {
    val W = Color(0xFFF8F1D4)
    val U = Color(0xFF4A90D9)
    val B = Color(0xFF3D3540)
    val R = Color(0xFFE2553A)
    val G = Color(0xFF2E9C5A)
    val C = Color(0xFFB9B4AE)

    fun of(symbol: String): Color = when (symbol.uppercase()) {
        "W" -> W
        "U" -> U
        "B" -> B
        "R" -> R
        "G" -> G
        else -> C
    }

    fun onColor(symbol: String): Color = when (symbol.uppercase()) {
        "W", "C" -> Color(0xFF2B2B2B)
        else -> Color.White
    }
}
