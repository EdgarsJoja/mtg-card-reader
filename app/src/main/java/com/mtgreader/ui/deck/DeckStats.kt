package com.mtgreader.ui.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * Chart colours for the five MTG colours. Hues follow the game's convention but are re-stepped
 * so all five sit in a usable lightness/chroma band on both light and dark surfaces (validated
 * with the dataviz palette checker). Red/green separation for deuteranopes is near the floor, so
 * every segment is also identified by a direct letter + count label (never colour alone).
 */
private val CHART_COLORS = mapOf(
    "W" to Color(0xFFC28F22),
    "U" to Color(0xFF2A78C8),
    "B" to Color(0xFFA44DAE),
    "R" to Color(0xFFE35A3A),
    "G" to Color(0xFF24985A),
)
private val COLOR_NAMES = mapOf("W" to "White", "U" to "Blue", "B" to "Black", "R" to "Red", "G" to "Green")

@Composable
fun DeckStatsCard(stats: DeckStats, modifier: Modifier = Modifier) {
    ElevatedCard(modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1.6f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("Mana curve", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(
                        "avg " + String.format(Locale.US, "%.2f", stats.averageManaValue),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                ManaCurveChart(stats.curve, Modifier.fillMaxWidth().height(110.dp))
                Spacer(Modifier.height(4.dp))
                Text(
                    "${stats.nonLand} spells · ${stats.lands} lands",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (stats.hasColors) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Colors", style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    ColorDonut(stats.colorSymbols, Modifier.size(92.dp))
                    Spacer(Modifier.height(8.dp))
                    ColorLegend(stats.colorSymbols)
                }
            }
        }
    }
}

/** Single-series bar chart: one hue, thin bars rounded only at the data end, recessive baseline. */
@Composable
private fun ManaCurveChart(curve: IntArray, modifier: Modifier) {
    val bar = MaterialTheme.colorScheme.primary
    val axis = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val valueColor = MaterialTheme.colorScheme.onSurface
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val max = (curve.maxOrNull() ?: 0).coerceAtLeast(1)
    val description = curve.mapIndexed { i, n -> "${if (i == 7) "7+" else i}: $n" }.joinToString(", ")

    Canvas(modifier.semantics { contentDescription = "Mana curve. $description" }) {
        val labelH = 16.dp.toPx()
        val valueH = 14.dp.toPx()
        val plotTop = valueH
        val plotBottom = size.height - labelH
        val slot = size.width / curve.size
        val barW = (slot * 0.62f).coerceAtMost(22.dp.toPx())
        val r = 4.dp.toPx()

        drawLine(axis, Offset(0f, plotBottom), Offset(size.width, plotBottom), strokeWidth = 1.dp.toPx())
        curve.forEachIndexed { i, n ->
            val cx = slot * i + slot / 2
            val label = if (i == 7) "7+" else "$i"
            val lm = measurer.measure(label, TextStyle(color = labelColor, fontSize = labelStyle.fontSize))
            drawText(lm, topLeft = Offset(cx - lm.size.width / 2f, plotBottom + 2.dp.toPx()))
            if (n == 0) return@forEachIndexed
            val h = (plotBottom - plotTop) * n / max
            val top = plotBottom - h
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = cx - barW / 2, top = top, right = cx + barW / 2, bottom = plotBottom,
                        topLeftCornerRadius = CornerRadius(r), topRightCornerRadius = CornerRadius(r),
                        bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
                    ),
                )
            }
            drawPath(path, bar)
            val vm = measurer.measure("$n", TextStyle(color = valueColor, fontSize = labelStyle.fontSize, fontWeight = FontWeight.SemiBold))
            drawText(vm, topLeft = Offset(cx - vm.size.width / 2f, top - vm.size.height))
        }
    }
}

/** Donut of coloured mana symbols with 2dp surface gaps between segments. */
@Composable
private fun ColorDonut(symbols: Map<String, Int>, modifier: Modifier) {
    val total = symbols.values.sum().coerceAtLeast(1)
    val track = MaterialTheme.colorScheme.surfaceVariant
    val textColor = MaterialTheme.colorScheme.onSurface
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium
    val description = DeckStats.COLORS.filter { (symbols[it] ?: 0) > 0 }
        .joinToString(", ") { "${COLOR_NAMES[it]} ${symbols[it]}" }

    Canvas(modifier.semantics { contentDescription = "Colored mana symbols: $description" }) {
        val stroke = 14.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val radius = arcSize.width / 2
        val present = DeckStats.COLORS.filter { (symbols[it] ?: 0) > 0 }
        // Convert a 2dp gap at the ring's radius into degrees.
        val gapDeg = if (present.size > 1) Math.toDegrees((2.dp.toPx() / radius).toDouble()).toFloat() + 2f else 0f
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        var start = -90f
        for (c in present) {
            val sweep = 360f * (symbols[c] ?: 0) / total
            drawArc(
                CHART_COLORS.getValue(c),
                start + gapDeg / 2, (sweep - gapDeg).coerceAtLeast(1f), false,
                Offset(inset, inset), arcSize, style = Stroke(stroke),
            )
            start += sweep
        }
        val m = measurer.measure("${symbols.values.sum()}", TextStyle(color = textColor, fontSize = style.fontSize, fontWeight = FontWeight.Bold))
        drawText(m, topLeft = Offset(size.width / 2 - m.size.width / 2f, size.height / 2 - m.size.height / 2f))
    }
}

/** Legend: swatch + letter + count in text ink, so identity never relies on colour alone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorLegend(symbols: Map<String, Int>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        DeckStats.COLORS.filter { (symbols[it] ?: 0) > 0 }.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(CHART_COLORS.getValue(c)))
                Spacer(Modifier.width(3.dp))
                Text("$c ${symbols[c]}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
