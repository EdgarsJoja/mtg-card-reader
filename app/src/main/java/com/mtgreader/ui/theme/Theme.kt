package com.mtgreader.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.mtgreader.data.AppTheme
import com.mtgreader.data.DarkMode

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

/** Resolves the dark flag for a [DarkMode] setting. */
@Composable
fun isDark(mode: DarkMode): Boolean = when (mode) {
    DarkMode.SYSTEM -> isSystemInDarkTheme()
    DarkMode.LIGHT -> false
    DarkMode.DARK -> true
}

@Composable
fun MtgReaderTheme(theme: AppTheme = AppTheme.DEFAULT, darkMode: DarkMode = DarkMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = isDark(darkMode)
    val context = LocalContext.current
    val generated = remember(theme, dark) { ManaPalette.scheme(theme, dark)?.toColorScheme() }
    val target = generated ?: when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = target.animated(), typography = Typography(), content = content)
}

/** Every role is supplied, so the light builder's defaults never leak in (also for dark schemes). */
private fun SchemeColors.toColorScheme(): ColorScheme {
    fun c(v: Int) = Color(v)
    return lightColorScheme(
        primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
        inversePrimary = c(inversePrimary),
        secondary = c(secondary), onSecondary = c(onSecondary), secondaryContainer = c(secondaryContainer), onSecondaryContainer = c(onSecondaryContainer),
        tertiary = c(tertiary), onTertiary = c(onTertiary), tertiaryContainer = c(tertiaryContainer), onTertiaryContainer = c(onTertiaryContainer),
        background = c(background), onBackground = c(onBackground), surface = c(surface), onSurface = c(onSurface),
        surfaceVariant = c(surfaceVariant), onSurfaceVariant = c(onSurfaceVariant), surfaceTint = c(surfaceTint),
        inverseSurface = c(inverseSurface), inverseOnSurface = c(inverseOnSurface),
        error = c(error), onError = c(onError), errorContainer = c(errorContainer), onErrorContainer = c(onErrorContainer),
        outline = c(outline), outlineVariant = c(outlineVariant), scrim = c(scrim),
        surfaceBright = c(surfaceBright), surfaceDim = c(surfaceDim),
        surfaceContainer = c(surfaceContainer), surfaceContainerHigh = c(surfaceContainerHigh),
        surfaceContainerHighest = c(surfaceContainerHighest), surfaceContainerLow = c(surfaceContainerLow),
        surfaceContainerLowest = c(surfaceContainerLowest),
    )
}

/** Cross-fades every colour role when the theme or dark mode changes. */
@Composable
private fun ColorScheme.animated(): ColorScheme {
    @Composable
    fun a(c: Color) = animateColorAsState(c, tween(450), label = "scheme").value
    return copy(
        primary = a(primary), onPrimary = a(onPrimary), primaryContainer = a(primaryContainer), onPrimaryContainer = a(onPrimaryContainer),
        inversePrimary = a(inversePrimary),
        secondary = a(secondary), onSecondary = a(onSecondary), secondaryContainer = a(secondaryContainer), onSecondaryContainer = a(onSecondaryContainer),
        tertiary = a(tertiary), onTertiary = a(onTertiary), tertiaryContainer = a(tertiaryContainer), onTertiaryContainer = a(onTertiaryContainer),
        background = a(background), onBackground = a(onBackground), surface = a(surface), onSurface = a(onSurface),
        surfaceVariant = a(surfaceVariant), onSurfaceVariant = a(onSurfaceVariant), surfaceTint = a(surfaceTint),
        inverseSurface = a(inverseSurface), inverseOnSurface = a(inverseOnSurface),
        error = a(error), onError = a(onError), errorContainer = a(errorContainer), onErrorContainer = a(onErrorContainer),
        outline = a(outline), outlineVariant = a(outlineVariant), scrim = a(scrim),
        surfaceBright = a(surfaceBright), surfaceDim = a(surfaceDim),
        surfaceContainer = a(surfaceContainer), surfaceContainerHigh = a(surfaceContainerHigh),
        surfaceContainerHighest = a(surfaceContainerHighest), surfaceContainerLow = a(surfaceContainerLow),
        surfaceContainerLowest = a(surfaceContainerLowest),
    )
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
