package com.mtgreader.ui.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.mtgreader.decks.DrawOdds
import kotlin.math.roundToInt

fun pct(p: Double): String = when {
    p >= 0.995 && p < 1.0 -> ">99%"
    p > 0.0 && p < 0.005 -> "<1%"
    else -> "${(p * 100).roundToInt()}%"
}

/** "40% in hand · 47% T2 · 52% T3 …" */
fun formatCardOdds(deckSize: Int, copies: Int, onPlay: Boolean): String =
    DrawOdds.cardOdds(deckSize, copies, onPlay).joinToString(" · ") { (label, p) ->
        if (label == "Hand") "${pct(p)} in hand" else "${pct(p)} $label"
    }

@Composable
fun PlayDrawToggle(onPlay: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier) {
        listOf(true to "Play", false to "Draw").forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = onPlay == value,
                onClick = { onChange(value) },
                shape = SegmentedButtonDefaults.itemShape(i, 2),
                icon = {},
            ) { Text(label, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

/**
 * Opening-hand land distribution and land-drop odds, from exact hypergeometric math.
 * [maxSpellValue] is the highest mana value among the deck's spells (land-drop warnings only
 * matter up to the turn you need them).
 */
@Composable
fun DrawOddsCard(deckSize: Int, lands: Int, maxSpellValue: Int, onPlay: Boolean, onTogglePlay: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    ElevatedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Draw odds", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                PlayDrawToggle(onPlay, onTogglePlay)
            }
            if (deckSize < DrawOdds.HAND || lands == 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    if (lands == 0) "Add lands to see opening-hand and land-drop odds." else "Add at least 7 cards to see draw odds.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            val hand = remember(deckSize, lands) { DrawOdds.openingHand(deckSize, lands) }
            val drops = remember(deckSize, lands, onPlay) { DrawOdds.landDrops(deckSize, lands, onPlay) }

            Spacer(Modifier.height(12.dp))
            Text("Lands in opening hand", style = MaterialTheme.typography.labelLarge)
            Text(
                "Keepable ${pct(hand.keepable)} · Too few ${pct(hand.tooFew)} · Flood ${pct(hand.flood)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            LandHandChart(hand, Modifier.fillMaxWidth().height(96.dp))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(4.dp))
                Text("Keepable (${hand.keepRange.first}–${hand.keepRange.last} lands)", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(4.dp))
                Text("Mulligan range", style = MaterialTheme.typography.labelSmall)
            }

            Spacer(Modifier.height(16.dp))
            Text("Hitting every land drop", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                drops.forEach { (turn, p) ->
                    val low = p < 0.8 && turn <= maxSpellValue
                    LandDropTile(turn, p, low, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "$lands lands in $deckSize cards, ${if (onPlay) "on the play" else "on the draw"}. Chance of having at least N lands by turn N.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LandDropTile(turn: Int, p: Double, low: Boolean, modifier: Modifier) {
    Surface(
        modifier = modifier.semantics { contentDescription = "Turn $turn: ${pct(p)} to have $turn lands" + if (low) ", low" else "" },
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("T$turn", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(pct(p), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            if (low) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.WarningAmber, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.error)
                    Text("low", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** Bars for 0..7 lands; keepable range in primary, the rest muted. Rounded data ends, recessive baseline. */
@Composable
private fun LandHandChart(hand: DrawOdds.OpeningHand, modifier: Modifier) {
    val keep = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.outlineVariant
    val axis = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val valueColor = MaterialTheme.colorScheme.onSurface
    val labelSize = MaterialTheme.typography.labelSmall.fontSize
    val measurer = rememberTextMeasurer()
    val max = (hand.distribution.maxOrNull() ?: 0.0).coerceAtLeast(0.01)
    val description = hand.distribution.mapIndexed { i, p -> "$i lands ${pct(p)}" }.joinToString(", ")

    Canvas(modifier.semantics { contentDescription = "Opening hand lands. $description" }) {
        val labelH = 16.dp.toPx()
        val valueH = 14.dp.toPx()
        val plotBottom = size.height - labelH
        val plotTop = valueH
        val slot = size.width / hand.distribution.size
        val barW = (slot * 0.6f).coerceAtMost(24.dp.toPx())
        val r = 4.dp.toPx()
        drawLine(axis, Offset(0f, plotBottom), Offset(size.width, plotBottom), strokeWidth = 1.dp.toPx())
        hand.distribution.forEachIndexed { i, p ->
            val cx = slot * i + slot / 2
            val lm = measurer.measure("$i", TextStyle(color = labelColor, fontSize = labelSize))
            drawText(lm, topLeft = Offset(cx - lm.size.width / 2f, plotBottom + 2.dp.toPx()))
            if (p < 0.005) return@forEachIndexed
            val h = ((plotBottom - plotTop) * (p / max)).toFloat()
            val top = plotBottom - h
            drawPath(
                Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = cx - barW / 2, top = top, right = cx + barW / 2, bottom = plotBottom,
                            topLeftCornerRadius = CornerRadius(r), topRightCornerRadius = CornerRadius(r),
                            bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
                        ),
                    )
                },
                if (i in hand.keepRange) keep else muted,
            )
            val vm = measurer.measure(pct(p), TextStyle(color = valueColor, fontSize = labelSize))
            drawText(vm, topLeft = Offset(cx - vm.size.width / 2f, top - vm.size.height))
        }
    }
}
