package com.mtgreader.scan

/** Brightness summary of one camera frame's central region. */
data class LightingSample(val mean: Double, val blownOut: Double)

enum class LightingHint { NONE, DARK, GLARE }

/** Pure helpers to detect frames that are too dark or have glare. */
object Lighting {
    const val DARK_MEAN = 55.0
    const val GLARE_FRACTION = 0.03

    /**
     * Samples every [step]th pixel of the luminance (Y) plane inside the central 70% × 60% of the
     * frame. Cheap enough to run on every analysed frame.
     */
    fun evaluate(y: ByteArray, width: Int, height: Int, rowStride: Int, step: Int = 8): LightingSample =
        evaluate(y.size, width, height, rowStride, step) { y[it].toInt() and 0xFF }

    /** Same as above, reading pixels through [get] (e.g. straight from a camera ByteBuffer, no copy). */
    inline fun evaluate(size: Int, width: Int, height: Int, rowStride: Int, step: Int = 8, get: (Int) -> Int): LightingSample {
        val x0 = (width * 0.15).toInt()
        val x1 = (width * 0.85).toInt()
        val y0 = (height * 0.2).toInt()
        val y1 = (height * 0.8).toInt()
        var sum = 0L
        var n = 0
        var blown = 0
        var row = y0
        while (row < y1) {
            var col = x0
            val base = row * rowStride
            while (col < x1) {
                val idx = base + col
                if (idx < size) {
                    val v = get(idx)
                    sum += v
                    if (v >= 250) blown++
                    n++
                }
                col += step
            }
            row += step
        }
        if (n == 0) return LightingSample(128.0, 0.0)
        return LightingSample(sum.toDouble() / n, blown.toDouble() / n)
    }

    fun classify(s: LightingSample): LightingHint = when {
        s.mean < DARK_MEAN -> LightingHint.DARK
        s.blownOut > GLARE_FRACTION -> LightingHint.GLARE
        else -> LightingHint.NONE
    }
}

/** Shows a hint only once it has persisted for [frames] frames, and hides it the same way. */
class LightingFilter(private val frames: Int = 12) {
    var current = LightingHint.NONE
        private set
    private var candidate = LightingHint.NONE
    private var streak = 0

    fun update(hint: LightingHint): LightingHint {
        if (hint == candidate) streak++ else { candidate = hint; streak = 1 }
        if (candidate != current && streak >= frames) current = candidate
        return current
    }
}
