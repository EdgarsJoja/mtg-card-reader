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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GSize
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mtgreader.data.db.Board
import com.mtgreader.scan.CardAnalyzer
import com.mtgreader.scan.OcrLine
import com.mtgreader.ui.components.CardImage
import com.mtgreader.ui.components.appViewModel
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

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
                is ScanEvent.LookupFailed -> snackbar.showSnackbar("Couldn't look up \"${e.name}\" – check connection or offline data")
                is ScanEvent.Saved -> Unit
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CameraPreview(
            torch = state.torch,
            paused = state.status != ScanStatus.READY,
            onFrame = vm::onFrame,
        )
        CardGuide(flash = flash.value, highlight = state.liveSaved)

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
            OverlayIconButton(onClick = vm::toggleTorch) {
                Icon(if (state.torch) Icons.Default.FlashOn else Icons.Default.FlashOff, "Torch")
            }
        }

        // Live status chip
        Box(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 64.dp), contentAlignment = Alignment.TopCenter) {
            StatusChip(state, onRetry = vm::loadIndex, onOpenSettings = onOpenSettings)
        }

        // Bottom panel
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 12.dp),
        ) {
            SnackbarHost(snackbar)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${state.count}",
                    color = Color.White,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                )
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
            RecentStrip(state.recent)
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
    }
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
private fun StatusChip(state: ScannerUiState, onRetry: () -> Unit, onOpenSettings: () -> Unit) {
    Surface(shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.6f), contentColor = Color.White) {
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
                            Icon(Icons.Default.CheckCircle, null, Modifier.size(18.dp), tint = Color(0xFF6EE7A0))
                            Spacer(Modifier.width(6.dp))
                            Text(live, fontWeight = FontWeight.SemiBold)
                        }
                        else -> Text("Reading: $live…")
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentStrip(recent: List<RecentScan>) {
    if (recent.isEmpty()) {
        Text(
            "Scanned cards will appear here",
            color = Color.White.copy(alpha = 0.6f),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp).height(84.dp),
        )
        return
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(recent, key = { it.key }) { scan ->
            Column(Modifier.width(60.dp).animateItem(), horizontalAlignment = Alignment.CenterHorizontally) {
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

/** Dimmed overlay with a card-shaped cut-out that flashes when a card is saved. */
@Composable
private fun CardGuide(flash: Float, highlight: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val border by animateColorAsState(if (highlight) Color(0xFF6EE7A0) else Color.White.copy(alpha = 0.85f), label = "border")
    Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
        val w = size.width * 0.78f
        val h = w * 88f / 63f
        val left = (size.width - w) / 2
        val top = (size.height - h) / 2 - size.height * 0.08f
        val radius = CornerRadius(w * 0.05f)
        drawRect(Color.Black.copy(alpha = 0.35f))
        drawRoundRect(Color.Transparent, Offset(left, top), GSize(w, h), radius, blendMode = BlendMode.Clear)
        if (flash > 0f) drawRoundRect(accent.copy(alpha = 0.35f * flash), Offset(left, top), GSize(w, h), radius)
        drawRoundRect(border, Offset(left, top), GSize(w, h), radius, style = Stroke(width = 3.dp.toPx() + 4.dp.toPx() * flash))
        // Title band hint
        drawLine(
            border.copy(alpha = 0.4f),
            Offset(left + w * 0.06f, top + h * 0.1f),
            Offset(left + w * 0.94f, top + h * 0.1f),
            strokeWidth = 1.dp.toPx(),
        )
    }
}

@Composable
private fun CameraPreview(torch: Boolean, paused: Boolean, onFrame: (List<OcrLine>, Int, Int) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember {
        // Late ML Kit callbacks after shutdown are dropped instead of throwing RejectedExecutionException.
        val safe = java.util.concurrent.Executor { r -> if (!executor.isShutdown) runCatching { executor.execute(r) } }
        CardAnalyzer(executor = safe, onResult = onFrame)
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
            camera = p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            provider?.unbindAll()
            camera = null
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

@Composable
private fun PermissionRationale(asked: Boolean, onRequest: () -> Unit, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.CameraAlt, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Camera access needed", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Card recognition runs entirely on your device. The camera image never leaves your phone.",
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRequest) { Text(if (asked) "Try again" else "Allow camera") }
        OutlinedButton(onClick = onBack) { Text("Back") }
    }
}
