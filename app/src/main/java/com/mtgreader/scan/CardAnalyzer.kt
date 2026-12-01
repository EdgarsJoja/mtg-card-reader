package com.mtgreader.scan

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executor

/**
 * CameraX analyzer that runs on-device ML Kit text recognition and reports the recognized
 * lines in upright image coordinates. Back-pressure: the frame is only closed once recognition
 * finishes, and with STRATEGY_KEEP_ONLY_LATEST CameraX simply drops frames in between.
 */
class CardAnalyzer(
    /** Executor for result callbacks; use the analysis executor so frames are handled serially off the main thread. */
    private val executor: Executor,
    private val minIntervalMs: Long = 90,
    /** Brightness/glare of each analysed frame, reported on the analysis thread before OCR. */
    private val onLighting: (LightingSample) -> Unit = {},
    private val onResult: (lines: List<OcrLine>, width: Int, height: Int) -> Unit,
) : ImageAnalysis.Analyzer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var lastRun = 0L
    @Volatile var paused = false

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(proxy: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val media = proxy.image
        if (paused || media == null || now - lastRun < minIntervalMs) {
            proxy.close()
            return
        }
        lastRun = now
        runCatching {
            val plane = proxy.planes[0]
            val buf = plane.buffer
            onLighting(Lighting.evaluate(buf.limit(), proxy.width, proxy.height, plane.rowStride) { buf.get(it).toInt() and 0xFF })
        }
        val rotation = proxy.imageInfo.rotationDegrees
        val upright = rotation == 90 || rotation == 270
        val width = if (upright) proxy.height else proxy.width
        val height = if (upright) proxy.width else proxy.height

        recognizer.process(InputImage.fromMediaImage(media, rotation))
            .addOnSuccessListener(executor) { text ->
                val lines = text.textBlocks.flatMap { block ->
                    block.lines.mapNotNull { line ->
                        val box = line.boundingBox ?: return@mapNotNull null
                        OcrLine(line.text, box.left, box.top, box.right, box.bottom)
                    }
                }
                onResult(lines, width, height)
            }
            .addOnFailureListener(executor) { onResult(emptyList(), width, height) }
            .addOnCompleteListener(executor) { proxy.close() }
    }

    fun close() = recognizer.close()
}
