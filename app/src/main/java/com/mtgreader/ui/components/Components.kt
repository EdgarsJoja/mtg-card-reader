package com.mtgreader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

private class ManaToken(val text: String?, val colorKey: String, val separator: Boolean = false)

/** "{2}{U/R}{X} // {G}" → symbols (with text for generic/hybrid/X) and face separators. */
private fun parseMana(cost: String): List<ManaToken> = buildList {
    cost.split(" // ").forEachIndexed { i, face ->
        if (i > 0) add(ManaToken("//", "C", separator = true))
        SYMBOL.findAll(face).forEach { m ->
            val sym = m.groupValues[1].replace("/", "")
            val single = sym.length == 1 && sym[0] in "WUBRG"
            val key = if (single) sym else sym.firstOrNull { it in "WUBRG" }?.toString() ?: "C"
            add(ManaToken(if (single) null else sym.take(2), key))
        }
    }
}

/** Reused drawing objects for [ManaCost] (one set per call site, not per symbol). */
private class ManaPaints {
    val text = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    val bounds = android.graphics.Rect()
}

/**
 * Renders a mana cost like "{2}{U}{U}" as small coloured symbols, all in a single Canvas:
 * parsing happens once per cost and there is one draw node instead of several per symbol,
 * which matters in long deck lists. Symbol text is centred on its glyph bounds.
 */
@Composable
fun ManaCost(cost: String, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    if (cost.isBlank()) return
    val tokens = remember(cost) { parseMana(cost) }
    if (tokens.isEmpty()) return
    val paints = remember { ManaPaints() }
    val separatorColor = LocalContentColor.current
    val gap = 2.dp
    val separatorWidth = size * 0.8f
    val width = tokens.fold(0.dp) { acc, t -> acc + if (t.separator) separatorWidth else size } + gap * (tokens.size - 1)
    val description = remember(cost) { "Mana cost " + cost.replace("{", "").replace("}", " ").trim() }
    val symbolSize = size // inside the Canvas block, `size` is the canvas size

    Canvas(modifier.size(width, symbolSize).semantics { contentDescription = description }) {
        val d = symbolSize.toPx()
        val r = d / 2
        val gapPx = gap.toPx()
        val border = 0.5.dp.toPx()
        val cy = this.size.height / 2
        var x = 0f
        for (t in tokens) {
            val w = if (t.separator) separatorWidth.toPx() else d
            val cx = x + w / 2
            if (!t.separator) {
                drawCircle(ManaColors.of(t.colorKey), radius = r, center = Offset(cx, cy))
                drawCircle(Color.Black.copy(alpha = 0.25f), radius = r - border / 2, center = Offset(cx, cy), style = Stroke(border))
            }
            t.text?.let { text ->
                val paint = paints.text
                paint.color = (if (t.separator) separatorColor else ManaColors.onColor(t.colorKey)).toArgb()
                paint.textSize = d * when {
                    t.separator -> 0.6f
                    text.length == 1 -> 0.62f
                    else -> 0.5f
                }
                paint.getTextBounds(text, 0, text.length, paints.bounds)
                drawIntoCanvas {
                    it.nativeCanvas.drawText(text, cx - paints.bounds.exactCenterX(), cy - paints.bounds.exactCenterY(), paint)
                }
            }
            x += w + gapPx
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
