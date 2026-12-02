package com.mtgreader.ui.deck

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mtgreader.data.db.Board
import com.mtgreader.data.db.DeckEntryEntity
import com.mtgreader.data.ImageUrls
import com.mtgreader.ui.components.CardShape
import com.mtgreader.ui.components.ManaCost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val MAX_TILT = 14f

/**
 * Full-screen card viewer: swipe between cards, the card tilts with the phone (or long-press and
 * drag) and a foil sheen slides across it. The opened card animates from its thumbnail via a
 * shared element.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.CardViewer(
    entries: List<DeckEntryEntity>,
    startIndex: Int,
    animatedScope: AnimatedVisibilityScope,
    onClose: (DeckEntryEntity?) -> Unit,
    onPlus: (DeckEntryEntity) -> Unit,
    onMinus: (DeckEntryEntity) -> Unit,
    onMove: (DeckEntryEntity) -> Unit,
    onPrinting: (DeckEntryEntity) -> Unit,
    onRemove: (DeckEntryEntity) -> Unit,
    /** "40% in hand · 47% T2 …" for main-deck cards, or null. */
    odds: (DeckEntryEntity) -> String? = { null },
    /** Real printings behind a grouped entry (basic lands), or null. */
    printingsOf: (DeckEntryEntity) -> List<DeckEntryEntity>? = { null },
    onPlay: Boolean = true,
    onTogglePlay: (Boolean) -> Unit = {},
) {
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))) { entries.size }
    val current = entries.getOrNull(pager.currentPage)
    BackHandler { onClose(current) }
    LaunchedEffect(entries.isEmpty()) { if (entries.isEmpty()) onClose(null) }

    val tilt = rememberTilt()

    Box(Modifier.fillMaxSize().background(Color(0xF20E0B16))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onClose(current) }) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                Text("${pager.currentPage + 1} / ${entries.size}", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(16.dp))
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 36.dp),
                pageSpacing = 16.dp,
                key = { entries[it].id },
            ) { page ->
                val e = entries[page]
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    TiltCard(
                        entry = e,
                        // Read lazily in the draw phase: sensor updates (~50 Hz) only redraw the card.
                        tilt = { if (page == pager.currentPage) Offset(tilt.x, tilt.y) else Offset.Zero },
                        onDrag = tilt::drag,
                        onDragEnd = tilt::release,
                        modifier = Modifier.sharedElement(
                            rememberSharedContentState("card-${e.id}"),
                            animatedVisibilityScope = animatedScope,
                        ),
                    )
                }
            }
            current?.let { e ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(e.name, color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ManaCost(e.manaCost, size = 16.dp)
                        val group = printingsOf(e)
                        Text(
                            if (group != null) {
                                group.sortedBy { it.id }.joinToString(" · ") { "${it.setCode.uppercase()} ×${it.quantity}" }
                            } else {
                                "${e.setName} · #${e.collectorNumber} · ${e.rarity.replaceFirstChar { it.uppercase() }}"
                            },
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    odds(e)?.let { line ->
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Percent, null, Modifier.size(14.dp), tint = Color.White.copy(alpha = 0.7f))
                            Spacer(Modifier.width(4.dp))
                            Text(line, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                        }
                        TextButton(onClick = { onTogglePlay(!onPlay) }) {
                            Text(
                                (if (onPlay) "On the play" else "On the draw") + " · switch",
                                color = Color.White.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalIconButton(onClick = { onMinus(e) }) { Icon(Icons.Default.Remove, "Remove one") }
                        Text("${e.quantity}×", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        FilledTonalIconButton(onClick = { onPlus(e) }) { Icon(Icons.Default.Add, "Add one") }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = { onMove(e) }) {
                            Icon(Icons.Default.SwapVert, null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (e.board == Board.MAIN) "Side" else "Main")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { onPrinting(e) }) {
                            Icon(Icons.Default.SwapHoriz, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Printing")
                        }
                        FilledTonalButton(onClick = { onRemove(e) }) {
                            Icon(Icons.Default.Delete, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Remove")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TiltCard(
    entry: DeckEntryEntity,
    tilt: () -> Offset,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = CardShape
    val foil = when (entry.rarity) {
        "mythic" -> 0.55f
        "rare" -> 0.4f
        else -> 0.25f
    }
    Box(
        modifier
            .aspectRatio(63f / 88f)
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(onDragEnd = onDragEnd, onDragCancel = onDragEnd) { change, amount ->
                    change.consume()
                    onDrag(amount)
                }
            }
            .graphicsLayer {
                val t = tilt()
                rotationX = t.x
                rotationY = t.y
                cameraDistance = 14f * density
                shadowElevation = 24.dp.toPx()
                this.shape = shape
                clip = true
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                // Foil sheen: a diagonal light band whose position follows the tilt.
                val t = tilt()
                val shift = (t.y - t.x) / MAX_TILT // -2..2
                val cx = size.width * (0.5f + shift * 0.45f)
                val band = size.width * 0.55f
                drawRect(
                    Brush.linearGradient(
                        0f to Color.Transparent,
                        0.35f to Color(0xFFFF9AD5).copy(alpha = foil * 0.5f),
                        0.5f to Color.White.copy(alpha = foil),
                        0.65f to Color(0xFF8FE9FF).copy(alpha = foil * 0.5f),
                        1f to Color.Transparent,
                        start = Offset(cx - band, 0f),
                        end = Offset(cx + band, size.height),
                    ),
                    blendMode = BlendMode.Overlay,
                )
            },
    ) {
        AsyncImage(
            model = ImageUrls.crop(entry.imageNormal ?: entry.imageSmall),
            contentDescription = entry.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
        )
    }
}

/** Card tilt driven by the device's gravity sensor, overridable by long-press dragging. */
private class TiltState(private val scope: CoroutineScope) {
    var x by mutableFloatStateOf(0f)
        private set
    var y by mutableFloatStateOf(0f)
        private set
    private var dragging = false
    private var release: Job? = null
    private var baseX: Float? = null
    private var baseY: Float? = null
    private var smoothX = 0f
    private var smoothY = 0f

    fun onGravity(gx: Float, gy: Float) {
        if (dragging || release?.isActive == true) return
        // The first reading is "neutral", so the card starts flat however the phone is held.
        val bx = baseX ?: gx.also { baseX = it }
        val by = baseY ?: gy.also { baseY = it }
        // Low-pass filter, then map ~3 m/s² of tilt onto the full angle range.
        smoothX += ((gy - by) - smoothX) * 0.15f
        smoothY += ((gx - bx) - smoothY) * 0.15f
        x = (smoothX * 4.5f).coerceIn(-MAX_TILT, MAX_TILT)
        y = (-smoothY * 4.5f).coerceIn(-MAX_TILT, MAX_TILT)
    }

    fun drag(delta: Offset) {
        dragging = true
        release?.cancel()
        x = (x - delta.y * 0.12f).coerceIn(-MAX_TILT, MAX_TILT)
        y = (y + delta.x * 0.12f).coerceIn(-MAX_TILT, MAX_TILT)
    }

    fun release() {
        dragging = false
        smoothX = 0f
        smoothY = 0f
        baseX = null
        baseY = null
        val spec = spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
        release = scope.launch {
            launch { animate(x, 0f, animationSpec = spec) { v, _ -> x = v } }
            launch { animate(y, 0f, animationSpec = spec) { v, _ -> y = v } }
        }
    }
}

@Composable
private fun rememberTilt(): TiltState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { TiltState(scope) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) = state.onGravity(event.values[0], event.values[1])
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) sm?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(listener) }
    }
    return state
}
