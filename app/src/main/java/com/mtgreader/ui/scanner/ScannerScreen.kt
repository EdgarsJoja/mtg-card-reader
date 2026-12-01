package com.mtgreader.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.util.Size
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mtgreader.data.db.Board
import com.mtgreader.scan.CardAnalyzer
import com.mtgreader.scan.OcrLine
import com.mtgreader.ui.components.CardImage
import com.mtgreader.ui.components.appViewModel
import com.mtgreader.ui.theme.ManaColors
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import androidx.camera.core.FocusMeteringAction
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.input.pointer.pointerInput
import com.mtgreader.scan.LightingHint
import com.mtgreader.scan.LightingSample
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private val SavedGreen = Color(0xFF6EE7A0)
private val Gold = Color(0xFFE0A526)

/** Card-shaped guide frame, shared by the overlay drawing and the fly-in animation. */
private object GuideGeometry {
    fun rect(width: Float, height: Float): Rect {
        val w = width * 0.78f
        val h = w * 88f / 63f
        val left = (width - w) / 2
        val top = (height - h) / 2 - height * 0.08f
        return Rect(left, top, left + w, top + h)
    }
}

/** Glow colour for a saved card: blend of its colours, gold for colourless. */
private fun identityColor(colors: String): Color {
    val list = colors.split(',').filter { it.isNotEmpty() }
    if (list.isEmpty()) return Gold
    if (list.size == 1 && list[0] == "B") return Color(0xFFB07CD8) // black needs to glow on dark camera image
    return list.map { ManaColors.of(it) }.reduce { acc, c -> lerp(acc, c, 0.5f) }
}

@Composable
fun ScannerScreen(
    deckId: Long,
    onBack: () -> Unit,
    onDone: (deckId: Long, hasCards: Boolean) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    if (!granted) {
        PermissionRationale(asked, onRequest = { launcher.launch(Manifest.permission.CAMERA) }, onBack = onBack)
        return
    }

    val vm = appViewModel(key = "scan-$deckId") { ScannerViewModel(it, deckId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    val snackbar = remember { SnackbarHostState() }
    val flash = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }
    var glowColor by remember { mutableStateOf(Gold) }
    val fly = remember { Animatable(1f) }
    var flying by remember { mutableStateOf<RecentScan?>(null) }
    var stripOrigin by remember { mutableStateOf<Offset?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull() }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            tone?.release()
        }
    }

    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                is ScanEvent.Detected -> {
                    val s = vm.state.value
                    if (s.haptics) {
                        view.performHapticFeedback(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY,
                        )
                    }
                    if (s.sound) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
                    scope.launch {
                        flash.snapTo(1f)
                        flash.animateTo(0f, tween(450))
                    }
                }
                is ScanEvent.Saved -> {
                    glowColor = identityColor(e.scan.colors)
                    scope.launch {
                        glow.snapTo(1f)
                        glow.animateTo(0f, tween(900, easing = FastOutSlowInEasing))
                    }
                    if (e.scan.image != null) {
                        flying = e.scan
                        scope.launch {
                            fly.snapTo(0f)
                            fly.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
                            flying = null
                        }
                    }
                }
                is ScanEvent.LookupFailed -> snackbar.showSnackbar("Couldn't look up \"${e.name}\" – check connection or offline data")
            }
        }
    }

    val scanning = state.status == ScanStatus.READY && !searchOpen
    val camera = remember { CameraHandle() }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    val focusAnim = remember { Animatable(1f) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val density = LocalDensity.current
        val screenW = with(density) { maxWidth.toPx() }
        val screenH = with(density) { maxHeight.toPx() }

        CameraPreview(torch = state.torch, paused = !scanning, handle = camera, onFrame = vm::onFrame, onLighting = vm::onLighting)
        // Gesture layer over the preview: tap to focus, pinch to zoom.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { p ->
                        camera.focusAt(p.x, p.y)
                        focusPoint = p
                        scope.launch {
                            focusAnim.snapTo(0f)
                            focusAnim.animateTo(1f, tween(700))
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ -> if (zoom != 1f) camera.zoomBy(zoom) }
                },
        )
        FocusRing(focusPoint, focusAnim.value)
        CardGuide(
            flash = flash.value,
            glow = glow.value,
            glowColor = glowColor,
            highlight = state.liveSaved,
            beamActive = scanning,
        )

        // Top bar
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OverlayIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(state.deckName, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${state.count} cards", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
            }
            OverlayIconButton(onClick = { searchOpen = true }) { Icon(Icons.Default.Search, "Add card by name") }
            Spacer(Modifier.width(4.dp))
            OverlayIconButton(onClick = { camera.applyZoom(if (camera.zoom < 1.5f) 2f else 1f) }) {
                Text(
                    if (camera.zoom < 1.05f) "1×" else String.format(java.util.Locale.US, "%.1f×", camera.zoom).replace(".0×", "×"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(4.dp))
            OverlayIconButton(onClick = vm::toggleTorch) {
                Icon(if (state.torch) Icons.Default.FlashOn else Icons.Default.FlashOff, "Torch")
            }
        }

        // Live status chip
        Box(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 64.dp), contentAlignment = Alignment.TopCenter) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                StatusChip(state, onRetry = vm::loadIndex, onOpenSettings = onOpenSettings, onTapReading = vm::commitNow)
                Spacer(Modifier.height(6.dp))
                LightingHintChip(state.lighting, onTorch = { if (!state.torch) vm.toggleTorch() })
            }
        }

        // Bottom panel
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f), Color.Black.copy(alpha = 0.85f))))
                .navigationBarsPadding()
                .padding(top = 20.dp, bottom = 12.dp),
        ) {
            SnackbarHost(snackbar)
            AnimatedVisibility(
                visible = state.suggestion != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                state.suggestion?.let { SuggestionRow(it, onPick = vm::acceptSuggestion, onDismiss = vm::dismissSuggestion) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                RollingCounter(state.count)
                Spacer(Modifier.width(8.dp))
                if (state.resolving > 0) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(Modifier.weight(1f))
                SingleChoiceSegmentedButtonRow {
                    Board.entries.forEachIndexed { i, b ->
                        SegmentedButton(
                            selected = state.board == b,
                            onClick = { vm.setBoard(b) },
                            shape = SegmentedButtonDefaults.itemShape(i, Board.entries.size),
                            colors = SegmentedButtonDefaults.colors(inactiveContainerColor = Color.Transparent, inactiveContentColor = Color.White),
                        ) { Text(if (b == Board.MAIN) "Main" else "Side") }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.onGloballyPositioned { stripOrigin = it.boundsInRoot().topLeft }) {
                RecentStrip(state.recent, hiddenKey = flying?.key)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(onClick = vm::undo, enabled = state.recent.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.Undo, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Undo")
                }
                FilledTonalIconButton(onClick = vm::togglePause, enabled = state.status == ScanStatus.READY || state.status == ScanStatus.PAUSED) {
                    Icon(if (state.status == ScanStatus.PAUSED) Icons.Default.PlayArrow else Icons.Default.Pause, "Pause")
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = { onDone(state.deckId, state.count > 0) }, enabled = state.resolving == 0 && state.deckId > 0) {
                    Icon(Icons.Default.Check, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Done")
                }
            }
        }

        // Saved card flying from the guide frame into the recent strip.
        val card = flying
        val target = stripOrigin
        if (card != null && target != null) {
            val start = GuideGeometry.rect(screenW, screenH)
            val endW = with(density) { 60.dp.toPx() }
            val endH = with(density) { 84.dp.toPx() }
            val endX = target.x + with(density) { 16.dp.toPx() }
            val t = fly.value
            val w = lerp(start.width, endW, t)
            val h = lerp(start.height, endH, t)
            val x = lerp(start.left, endX, t)
            val y = lerp(start.top, target.y, t)
            CardImage(
                card.image,
                null,
                Modifier
                    .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                    .graphicsLayer { alpha = if (t < 0.1f) t * 10f else 1f },
            )
        }
    }

    if (searchOpen) {
        SearchSheet(vm, onDismiss = { searchOpen = false; vm.query.value = "" })
    }
}

@Composable
private fun RollingCounter(count: Int) {
    AnimatedContent(
        targetState = count,
        transitionSpec = {
            val up = targetState > initialState
            (slideInVertically { if (up) it else -it } + fadeIn()) togetherWith
                (slideOutVertically { if (up) -it else it } + fadeOut()) using SizeTransform(clip = false)
        },
        label = "count",
    ) { n ->
        Text("$n", color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SuggestionRow(s: Suggestion, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Saved \"${s.scan.name}\". Did you mean:",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Close, "Dismiss", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(s.alternatives) { name ->
                SuggestionChip(
                    onClick = { onPick(name) },
                    label = { Text(name, maxLines = 1) },
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = Color.White.copy(alpha = 0.15f),
                        labelColor = Color.White,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchSheet(vm: ScannerViewModel, onDismiss: () -> Unit) {
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.searchResults.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).imePadding()) {
            Text("Add card by name", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { vm.query.value = it },
                singleLine = true,
                placeholder = { Text("e.g. Lightning Bolt") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            LazyColumn(Modifier.heightIn(max = 380.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(results, key = { it }) { name ->
                    ListItem(
                        headlineContent = { Text(name) },
                        modifier = Modifier.clickable {
                            vm.addManual(name)
                            onDismiss()
                        },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@Composable
private fun OverlayIconButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.4f), contentColor = Color.White),
        content = content,
    )
}

@Composable
private fun StatusChip(state: ScannerUiState, onRetry: () -> Unit, onOpenSettings: () -> Unit, onTapReading: () -> Unit) {
    val reading = state.status == ScanStatus.READY && state.liveName != null && !state.liveSaved
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.6f),
        contentColor = Color.White,
        onClick = { if (reading) onTapReading() },
        enabled = reading,
    ) {
        AnimatedContent(
            targetState = Triple(state.status, state.liveName, state.liveSaved),
            transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(120)) },
            label = "status",
        ) { (status, live, saved) ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                when (status) {
                    ScanStatus.LOADING -> {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text("Loading card names…")
                    }
                    ScanStatus.NO_DATA -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No card data. Connect to the internet or download offline data.", textAlign = TextAlign.Center)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onRetry) { Text("Retry", color = Color.White) }
                            OutlinedButton(onClick = onOpenSettings) { Text("Offline data", color = Color.White) }
                        }
                    }
                    ScanStatus.PAUSED -> Text("Paused")
                    ScanStatus.READY -> when {
                        live == null -> Text("Point at a card and flip through the deck")
                        saved -> {
                            Icon(Icons.Default.CheckCircle, null, Modifier.size(18.dp), tint = SavedGreen)
                            Spacer(Modifier.width(6.dp))
                            Text(live, fontWeight = FontWeight.SemiBold)
                        }
                        else -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(live, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.width(8.dp))
                                    VoteDots(state.liveVotes, state.votesNeeded)
                                }
                                Text("Hold steady · tap to add", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Filled dots = frames that agreed on the card so far; it is saved when all are filled. */
@Composable
private fun VoteDots(votes: Int, needed: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(needed) { i ->
            val filled = i < votes
            Box(
                Modifier
                    .size(7.dp)
                    .background(if (filled) SavedGreen else Color.White.copy(alpha = 0.3f), RoundedCornerShape(50)),
            )
        }
    }
}

@Composable
private fun RecentStrip(recent: List<RecentScan>, hiddenKey: Long?) {
    if (recent.isEmpty()) {
        Text(
            "Scanned cards will appear here",
            color = Color.White.copy(alpha = 0.6f),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp).height(100.dp),
        )
        return
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(recent, key = { it.key }) { scan ->
            // The newest card is hidden while its fly-in copy is still travelling.
            val alpha by animateFloatAsState(if (scan.key == hiddenKey) 0f else 1f, tween(120), label = "reveal")
            Column(Modifier.width(60.dp).animateItem().graphicsLayer { this.alpha = alpha }, horizontalAlignment = Alignment.CenterHorizontally) {
                CardImage(scan.image, scan.name, Modifier.width(60.dp).height(84.dp))
                Text(
                    scan.name,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Dimmed overlay with a card-shaped window, glowing corner brackets and a sweeping scan beam.
 * [flash] pulses on detection; [glow] pulses in the saved card's colour identity.
 */
@Composable
private fun CardGuide(flash: Float, glow: Float, glowColor: Color, highlight: Boolean, beamActive: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val bracket by animateColorAsState(if (highlight) SavedGreen else Color.White, label = "bracket")
    val beamAlpha by animateFloatAsState(if (beamActive) 1f else 0f, tween(300), label = "beamAlpha")
    val beam by rememberInfiniteTransition(label = "beam").animateFloat(
        initialValue = 0.04f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing), RepeatMode.Reverse),
        label = "beamPos",
    )
    Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
        val r = GuideGeometry.rect(size.width, size.height)
        val radius = CornerRadius(r.width * 0.05f)
        drawRect(Color.Black.copy(alpha = 0.4f))
        drawRoundRect(Color.Transparent, r.topLeft, r.size, radius, blendMode = BlendMode.Clear)

        if (flash > 0f) drawRoundRect(accent.copy(alpha = 0.3f * flash), r.topLeft, r.size, radius)
        if (glow > 0f) {
            // Soft outer glow: a few widening, fading strokes.
            for (i in 1..4) {
                drawRoundRect(
                    glowColor.copy(alpha = 0.22f * glow / i),
                    r.topLeft, r.size, radius,
                    style = Stroke(width = (6 * i).dp.toPx() * (0.6f + 0.4f * glow)),
                )
            }
        }

        if (beamAlpha > 0f) {
            val y = r.top + r.height * beam
            val band = r.height * 0.07f
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, accent.copy(alpha = 0.28f * beamAlpha), Color.Transparent),
                    startY = y - band, endY = y + band,
                ),
                topLeft = Offset(r.left, y - band),
                size = androidx.compose.ui.geometry.Size(r.width, band * 2),
            )
            drawLine(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.9f * beamAlpha), Color.Transparent),
                    startX = r.left, endX = r.right,
                ),
                Offset(r.left + r.width * 0.04f, y), Offset(r.right - r.width * 0.04f, y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        drawBrackets(r, bracket, 3.dp.toPx() + 3.dp.toPx() * flash)
    }
}

private fun DrawScope.drawBrackets(r: Rect, color: Color, stroke: Float) {
    val len = r.width * 0.16f
    val c = r.width * 0.05f
    val path = Path().apply {
        // top-left
        moveTo(r.left, r.top + len); lineTo(r.left, r.top + c)
        quadraticTo(r.left, r.top, r.left + c, r.top); lineTo(r.left + len, r.top)
        // top-right
        moveTo(r.right - len, r.top); lineTo(r.right - c, r.top)
        quadraticTo(r.right, r.top, r.right, r.top + c); lineTo(r.right, r.top + len)
        // bottom-right
        moveTo(r.right, r.bottom - len); lineTo(r.right, r.bottom - c)
        quadraticTo(r.right, r.bottom, r.right - c, r.bottom); lineTo(r.right - len, r.bottom)
        // bottom-left
        moveTo(r.left + len, r.bottom); lineTo(r.left + c, r.bottom)
        quadraticTo(r.left, r.bottom, r.left, r.bottom - c); lineTo(r.left, r.bottom - len)
    }
    drawPath(path, color.copy(alpha = 0.35f), style = Stroke(width = stroke * 3, cap = StrokeCap.Round))
    drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
    // faint full outline so the card shape stays readable
    drawRoundRect(color.copy(alpha = 0.18f), r.topLeft, r.size, CornerRadius(c), style = Stroke(width = 1.dp.toPx()))
}

/** Lets the screen drive focus and zoom on the bound camera. */
private class CameraHandle {
    var camera: Camera? = null
    var previewView: PreviewView? = null
    var zoom by mutableFloatStateOf(1f)
        private set

    fun focusAt(x: Float, y: Float) {
        val cam = camera ?: return
        val view = previewView ?: return
        val point = view.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        runCatching { cam.cameraControl.startFocusAndMetering(action) }
    }

    fun applyZoom(ratio: Float) {
        val cam = camera ?: return
        val state = cam.cameraInfo.zoomState.value
        val clamped = ratio.coerceIn(state?.minZoomRatio ?: 1f, state?.maxZoomRatio ?: 1f)
        zoom = clamped
        cam.cameraControl.setZoomRatio(clamped)
    }

    fun zoomBy(factor: Float) = applyZoom(zoom * factor)
    val canZoom2x: Boolean get() = (camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f) >= 2f
}

@Composable
private fun CameraPreview(
    torch: Boolean,
    paused: Boolean,
    handle: CameraHandle,
    onFrame: (List<OcrLine>, Int, Int) -> Unit,
    onLighting: (LightingSample) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember {
        // Late ML Kit callbacks after shutdown are dropped instead of throwing RejectedExecutionException.
        val safe = java.util.concurrent.Executor { r -> if (!executor.isShutdown) runCatching { executor.execute(r) } }
        CardAnalyzer(executor = safe, onLighting = onLighting, onResult = onFrame)
    }
    var camera by remember { mutableStateOf<Camera?>(null) }

    analyzer.paused = paused

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        providerFuture.addListener({
            val p = providerFuture.get()
            provider = p
            val selector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build()
            val preview = Preview.Builder().setResolutionSelector(selector).build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(selector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(executor, analyzer) }
            p.unbindAll()
            val cam = p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            camera = cam
            handle.camera = cam
            handle.previewView = previewView
            // Start focused on the card's title band rather than whatever the camera picks.
            previewView.post {
                val r = GuideGeometry.rect(previewView.width.toFloat(), previewView.height.toFloat())
                handle.focusAt(r.center.x, r.top + r.height * 0.1f)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            provider?.unbindAll()
            camera = null
            handle.camera = null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            analyzer.close()
            executor.shutdown()
        }
    }
    LaunchedEffect(camera, torch) {
        camera?.let { if (it.cameraInfo.hasFlashUnit()) it.cameraControl.enableTorch(torch) }
    }

    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}

/** Expanding/fading ring where the user tapped to focus. */
@Composable
private fun FocusRing(point: Offset?, progress: Float) {
    if (point == null || progress >= 1f) return
    Canvas(Modifier.fillMaxSize()) {
        val r = 28.dp.toPx() * (1.3f - 0.3f * progress)
        drawCircle(Color.White.copy(alpha = 1f - progress), radius = r, center = point, style = Stroke(2.dp.toPx()))
    }
}

/** Lighting advice under the status chip; never blocks scanning. */
@Composable
private fun LightingHintChip(hint: LightingHint, onTorch: () -> Unit) {
    AnimatedVisibility(visible = hint != LightingHint.NONE, enter = fadeIn(), exit = fadeOut()) {
        Surface(shape = RoundedCornerShape(50), color = Color(0xCC3A2A00), contentColor = Color(0xFFFFE08A)) {
            Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (hint == LightingHint.DARK) Icons.Default.DarkMode else Icons.Default.WbSunny, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (hint == LightingHint.DARK) "Too dark" else "Glare — tilt the card slightly",
                    style = MaterialTheme.typography.labelMedium,
                )
                if (hint == LightingHint.DARK) {
                    TextButton(onClick = onTorch) { Text("Turn on torch", color = Color.White) }
                } else {
                    Spacer(Modifier.width(8.dp).height(36.dp))
                }
            }
        }
    }
}

@Composable
private fun PermissionRationale(asked: Boolean, onRequest: () -> Unit, onBack: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Default.CameraAlt, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text("Camera access needed", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Text(
                if (asked) {
                    "Scanning needs the camera. If you chose \"Don't allow\" before, enable it in the app's settings."
                } else {
                    "Card recognition runs entirely on your device. The camera image never leaves your phone."
                },
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onRequest) { Text(if (asked) "Try again" else "Allow camera") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onBack) { Text("Back") }
        }
    }
}
