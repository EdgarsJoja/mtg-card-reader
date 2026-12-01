package com.mtgreader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.mtgreader.AppContainer
import com.mtgreader.MtgReaderApp
import com.mtgreader.data.ImageUrls
import com.mtgreader.ui.theme.ManaColors

/** ViewModel factory backed by the app's manual DI container. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val app = LocalContext.current.applicationContext as MtgReaderApp
    return viewModel(key = key, factory = viewModelFactory { initializer { create(app.container) } })
}

private val SYMBOL = Regex("""\{([^}]+)\}""")

/** Renders a mana cost like "{2}{U}{U}" as small coloured symbols. */
@Composable
fun ManaCost(cost: String, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    if (cost.isBlank()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        cost.split(" // ").forEachIndexed { i, face ->
            if (i > 0) Text("//", style = MaterialTheme.typography.labelSmall)
            SYMBOL.findAll(face).forEach { m ->
                val sym = m.groupValues[1].replace("/", "")
                val single = sym.length == 1 && sym[0] in "WUBRG"
                val key = if (single) sym else if (sym.any { it in "WUBRG" }) sym.first { it in "WUBRG" }.toString() else "C"
                Box(
                    Modifier
                        .size(size)
                        .clip(CircleShape)
                        .background(ManaColors.of(key))
                        .border(0.5.dp, Color.Black.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!single) SymbolText(sym.take(2), ManaColors.onColor(key))
                }
            }
        }
    }
}

/**
 * Draws [text] centred on its actual glyph bounds (not the font's line box), sized from the
 * circle in px so it stays centred and fits regardless of the system font size.
 */
@Composable
private fun SymbolText(text: String, color: Color) {
    val paint = remember(color) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb()
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textAlign = android.graphics.Paint.Align.LEFT
        }
    }
    val bounds = remember { android.graphics.Rect() }
    Canvas(Modifier.fillMaxSize()) {
        paint.textSize = size.minDimension * if (text.length == 1) 0.62f else 0.5f
        paint.getTextBounds(text, 0, text.length, bounds)
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawText(
                text,
                center.x - bounds.exactCenterX(),
                center.y - bounds.exactCenterY(),
                paint,
            )
        }
    }
}

/** Small colour-identity dots for a deck. */
@Composable
fun ColorPips(colors: Set<String>, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        val ordered = listOf("W", "U", "B", "R", "G").filter { it in colors }.ifEmpty { listOf("C") }
        ordered.forEach {
            Box(
                Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(ManaColors.of(it))
                    .border(0.5.dp, Color.Black.copy(alpha = 0.3f), CircleShape),
            )
        }
    }
}

/** Rounded corners for every card face, so all views and printings look the same. */
val CardShape = RoundedCornerShape(percent = 5)

/**
 * Card image with rounded card corners. Always loads Scryfall's border-cropped WebP (see
 * [ImageUrls.crop]) whatever URL is stored, so every printing looks the same everywhere.
 */
@Composable
fun CardImage(url: String?, contentDescription: String?, modifier: Modifier = Modifier) {
    AsyncImage(
        model = ImageUrls.crop(url),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}
