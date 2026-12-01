package com.mtgreader.ui.theme

import com.mtgreader.data.AppTheme
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/** Every Material 3 colour role as ARGB ints (pure, so it can be unit tested without Compose). */
data class SchemeColors(
    val primary: Int, val onPrimary: Int, val primaryContainer: Int, val onPrimaryContainer: Int, val inversePrimary: Int,
    val secondary: Int, val onSecondary: Int, val secondaryContainer: Int, val onSecondaryContainer: Int,
    val tertiary: Int, val onTertiary: Int, val tertiaryContainer: Int, val onTertiaryContainer: Int,
    val error: Int, val onError: Int, val errorContainer: Int, val onErrorContainer: Int,
    val background: Int, val onBackground: Int,
    val surface: Int, val onSurface: Int, val surfaceVariant: Int, val onSurfaceVariant: Int,
    val surfaceTint: Int, val inverseSurface: Int, val inverseOnSurface: Int,
    val outline: Int, val outlineVariant: Int, val scrim: Int,
    val surfaceBright: Int, val surfaceDim: Int,
    val surfaceContainerLowest: Int, val surfaceContainerLow: Int, val surfaceContainer: Int,
    val surfaceContainerHigh: Int, val surfaceContainerHighest: Int,
)

/**
 * Builds full light/dark colour schemes for the mana themes from a few seed colours, using the
 * Material 3 tone mapping. "Tone" is CIELAB L* (so e.g. primary is always L*=40 in light mode,
 * keeping text contrast predictable), but the colours themselves are generated in OKLCH, which
 * keeps the seed's hue stable at every tone. CIELAB would turn light blues purple and reds pink.
 */
object ManaPalette {

    /** Chroma values are OKLCH chroma (0 = grey, ~0.25 = very saturated). */
    private data class Seeds(
        val primary: Int,
        val tertiary: Int,
        /** Overrides the primary seed's own chroma (used for graphite Black). */
        val primaryChroma: Double? = null,
        /** Secondary = primary hue at this chroma, so selected states stay on-theme. */
        val secondaryChroma: Double = 0.045,
        val tertiaryChroma: Double? = null,
        val neutralChroma: Double = 0.010,
        val neutralVariantChroma: Double = 0.022,
    )

    private val SEEDS = mapOf(
        AppTheme.WHITE to Seeds(primary = 0xFFC9A227.toInt(), tertiary = 0xFFC98A2E.toInt(), neutralChroma = 0.008, neutralVariantChroma = 0.018),
        AppTheme.BLUE to Seeds(primary = 0xFF1E6FD0.toInt(), tertiary = 0xFF2F8FA6.toInt()),
        AppTheme.BLACK to Seeds(
            primary = 0xFF4A4A52.toInt(), tertiary = 0xFFB3A07E.toInt(),
            primaryChroma = 0.012, secondaryChroma = 0.008, tertiaryChroma = 0.045,
            neutralChroma = 0.003, neutralVariantChroma = 0.008,
        ),
        AppTheme.RED to Seeds(primary = 0xFFC8372D.toInt(), tertiary = 0xFFD9782B.toInt()),
        AppTheme.GREEN to Seeds(primary = 0xFF2E8B4E.toInt(), tertiary = 0xFF8B6B3D.toInt()),
    )

    private const val ERROR_SEED = 0xFFB3261E.toInt()

    /** Null for [AppTheme.DEFAULT], which uses dynamic / built-in schemes instead. */
    fun scheme(theme: AppTheme, dark: Boolean): SchemeColors? = SEEDS[theme]?.let { build(it, dark) }

    /** Swatch colours for the theme picker: primary and primary container of the light scheme. */
    fun swatch(theme: AppTheme): Pair<Int, Int>? = scheme(theme, dark = false)?.let { it.primary to it.primaryContainer }

    private fun build(s: Seeds, dark: Boolean): SchemeColors {
        fun p(t: Int) = tone(s.primary, t.toDouble(), chroma = s.primaryChroma)
        fun sec(t: Int) = tone(s.primary, t.toDouble(), chroma = s.secondaryChroma)
        fun ter(t: Int) = tone(s.tertiary, t.toDouble(), chroma = s.tertiaryChroma)
        fun err(t: Int) = tone(ERROR_SEED, t.toDouble())
        fun n(t: Int) = tone(s.primary, t.toDouble(), chroma = s.neutralChroma)
        fun nv(t: Int) = tone(s.primary, t.toDouble(), chroma = s.neutralVariantChroma)
        fun l(light: Int, darkTone: Int) = if (dark) darkTone else light

        return SchemeColors(
            primary = p(l(40, 80)), onPrimary = p(l(100, 20)), primaryContainer = p(l(90, 30)), onPrimaryContainer = p(l(10, 90)),
            inversePrimary = p(l(80, 40)),
            secondary = sec(l(40, 80)), onSecondary = sec(l(100, 20)), secondaryContainer = sec(l(90, 30)), onSecondaryContainer = sec(l(10, 90)),
            tertiary = ter(l(40, 80)), onTertiary = ter(l(100, 20)), tertiaryContainer = ter(l(90, 30)), onTertiaryContainer = ter(l(10, 90)),
            error = err(l(40, 80)), onError = err(l(100, 20)), errorContainer = err(l(90, 30)), onErrorContainer = err(l(10, 90)),
            background = n(l(98, 6)), onBackground = n(l(10, 90)),
            surface = n(l(98, 6)), onSurface = n(l(10, 90)),
            surfaceVariant = nv(l(90, 30)), onSurfaceVariant = nv(l(30, 80)),
            surfaceTint = p(l(40, 80)),
            inverseSurface = n(l(20, 90)), inverseOnSurface = n(l(95, 20)),
            outline = nv(l(50, 60)), outlineVariant = nv(l(80, 30)),
            scrim = 0xFF000000.toInt(),
            surfaceBright = n(l(98, 24)), surfaceDim = n(l(87, 6)),
            surfaceContainerLowest = n(l(100, 4)), surfaceContainerLow = n(l(96, 10)), surfaceContainer = n(l(94, 12)),
            surfaceContainerHigh = n(l(92, 17)), surfaceContainerHighest = n(l(90, 22)),
        )
    }

    // ---------------------------------------------------------------- tone generation (OKLCH hue, CIELAB L* tone)

    /**
     * Colour with the seed's OKLCH hue whose CIELAB lightness is [lStar]. [chroma] (OKLCH) overrides
     * the seed's chroma; it is capped at [maxChroma] and then reduced as needed to fit sRGB.
     */
    fun tone(seed: Int, lStar: Double, chroma: Double? = null, maxChroma: Double = Double.MAX_VALUE): Int {
        if (lStar >= 100.0) return 0xFFFFFFFF.toInt()
        if (lStar <= 0.0) return 0xFF000000.toInt()
        val (_, c0, h) = argbToOklch(seed)
        val target = (chroma ?: c0).coerceAtMost(maxChroma)
        val y = fInv((lStar + 16) / 116) * YN
        val hr = Math.toRadians(h)
        val cosH = kotlin.math.cos(hr)
        val sinH = kotlin.math.sin(hr)

        /** OKLab lightness giving luminance [y] at chroma [c] (luminance is monotonic in L). */
        fun solveL(c: Double): Double {
            var lo = 0.0
            var hi = 1.0
            repeat(40) {
                val mid = (lo + hi) / 2
                if (luminanceOf(oklabToLinear(mid, c * cosH, c * sinH)) < y) lo = mid else hi = mid
            }
            return (lo + hi) / 2
        }

        fun fits(c: Double) = inGamut(oklabToLinear(solveL(c), c * cosH, c * sinH))

        var c = target
        if (!fits(c)) {
            var lo = 0.0
            var hi = c
            repeat(20) {
                val mid = (lo + hi) / 2
                if (fits(mid)) lo = mid else hi = mid
            }
            c = lo
        }
        val rgb = oklabToLinear(solveL(c), c * cosH, c * sinH)
        return (0xFF shl 24) or (gamma(rgb[0]) shl 16) or (gamma(rgb[1]) shl 8) or gamma(rgb[2])
    }

    /** OKLCH as (L 0..1, chroma, hue degrees 0..360). */
    fun argbToOklch(argb: Int): Triple<Double, Double, Double> {
        val r = linear((argb shr 16) and 0xFF)
        val g = linear((argb shr 8) and 0xFF)
        val b = linear(argb and 0xFF)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        val lOk = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
        val a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        val h = (Math.toDegrees(kotlin.math.atan2(bb, a)) + 360) % 360
        return Triple(lOk, sqrt(a * a + bb * bb), h)
    }

    private fun oklabToLinear(lOk: Double, a: Double, b: Double): DoubleArray {
        val l = (lOk + 0.3963377774 * a + 0.2158037573 * b).let { it * it * it }
        val m = (lOk - 0.1055613458 * a - 0.0638541728 * b).let { it * it * it }
        val s = (lOk - 0.0894841775 * a - 1.2914855480 * b).let { it * it * it }
        return doubleArrayOf(
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s,
        )
    }

    private fun luminanceOf(rgb: DoubleArray) = 0.2126729 * rgb[0] + 0.7151522 * rgb[1] + 0.0721750 * rgb[2]

    private fun inGamut(rgb: DoubleArray): Boolean {
        val e = 1e-4
        return rgb.all { it in -e..1 + e }
    }

    // ---------------------------------------------------------------- CIELAB (tone measurement) + contrast

    fun argbToLab(argb: Int): Triple<Double, Double, Double> {
        val r = linear((argb shr 16) and 0xFF)
        val g = linear((argb shr 8) and 0xFF)
        val b = linear(argb and 0xFF)
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / XN
        val y = (0.2126729 * r + 0.7151522 * g + 0.0721750 * b) / YN
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / ZN
        val fx = f(x)
        val fy = f(y)
        val fz = f(z)
        return Triple(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
    }

    fun labToArgb(l: Double, a: Double, b: Double): Int {
        val fy = (l + 16) / 116
        val x = fInv(fy + a / 500) * XN
        val y = fInv(fy) * YN
        val z = fInv(fy - b / 200) * ZN
        val r = 3.2404542 * x - 1.5371385 * y - 0.4985314 * z
        val g = -0.9692660 * x + 1.8760108 * y + 0.0415560 * z
        val bl = 0.0556434 * x - 0.2040259 * y + 1.0572252 * z
        return (0xFF shl 24) or (gamma(r) shl 16) or (gamma(g) shl 8) or gamma(bl)
    }

    /** WCAG 2.x contrast ratio between two colours. */
    fun contrast(c1: Int, c2: Int): Double {
        val l1 = luminance(c1)
        val l2 = luminance(c2)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun luminance(c: Int) =
        0.2126 * linear((c shr 16) and 0xFF) + 0.7152 * linear((c shr 8) and 0xFF) + 0.0722 * linear(c and 0xFF)

    private const val XN = 0.95047
    private const val YN = 1.0
    private const val ZN = 1.08883
    private const val EPS = 216.0 / 24389.0
    private const val KAPPA = 24389.0 / 27.0

    private fun f(t: Double) = if (t > EPS) cbrt(t) else (KAPPA * t + 16) / 116
    private fun fInv(t: Double) = if (t * t * t > EPS) t * t * t else (116 * t - 16) / KAPPA

    private fun linear(c: Int): Double {
        val v = c / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun gamma(v: Double): Int {
        val c = v.coerceIn(0.0, 1.0)
        val s = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055
        return (s * 255 + 0.5).toInt().coerceIn(0, 255)
    }
}
