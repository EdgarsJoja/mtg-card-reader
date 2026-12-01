package com.mtgreader.ui.theme

import com.mtgreader.data.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManaPaletteTest {
    private val manaThemes = AppTheme.entries - AppTheme.DEFAULT

    @Test fun labRoundTrip() {
        for (c in listOf(0xFFC8372D, 0xFF1E6FD0, 0xFF2E8B4E, 0xFFFFFFFF, 0xFF000000, 0xFF7B4FA0).map { it.toInt() }) {
            val (l, a, b) = ManaPalette.argbToLab(c)
            assertEquals(Integer.toHexString(c), Integer.toHexString(ManaPalette.labToArgb(l, a, b)))
        }
    }

    @Test fun toneHitsTargetLightness() {
        for (seed in listOf(0xFFC9A227, 0xFF1E6FD0, 0xFFC8372D).map { it.toInt() }) {
            for (t in listOf(10.0, 30.0, 40.0, 80.0, 90.0, 98.0)) {
                val l = ManaPalette.argbToLab(ManaPalette.tone(seed, t)).first
                assertEquals("seed ${Integer.toHexString(seed)} tone $t", t, l, 1.0)
            }
        }
    }

    @Test fun defaultHasNoGeneratedScheme() = assertNull(ManaPalette.scheme(AppTheme.DEFAULT, false))

    @Test fun textContrastHoldsForEveryThemeAndMode() {
        for (theme in manaThemes) for (dark in listOf(false, true)) {
            val s = ManaPalette.scheme(theme, dark)!!
            fun check(name: String, fg: Int, bg: Int, min: Double) {
                val ratio = ManaPalette.contrast(fg, bg)
                assertTrue("$theme dark=$dark $name contrast $ratio < $min", ratio >= min)
            }
            check("onPrimary/primary", s.onPrimary, s.primary, 4.5)
            check("onPrimaryContainer/primaryContainer", s.onPrimaryContainer, s.primaryContainer, 4.5)
            check("onSecondaryContainer/secondaryContainer", s.onSecondaryContainer, s.secondaryContainer, 4.5)
            check("onSurface/surface", s.onSurface, s.surface, 7.0)
            check("onSurfaceVariant/surfaceVariant", s.onSurfaceVariant, s.surfaceVariant, 4.5)
            check("onSurface/surfaceContainerHighest", s.onSurface, s.surfaceContainerHighest, 4.5)
            check("primary/surface", s.primary, s.surface, 3.0)
            check("outline/surface", s.outline, s.surface, 3.0)
        }
    }

    private val colourSeeds = mapOf(
        AppTheme.WHITE to 0xFFC9A227.toInt(), AppTheme.BLUE to 0xFF1E6FD0.toInt(),
        AppTheme.RED to 0xFFC8372D.toInt(), AppTheme.GREEN to 0xFF2E8B4E.toInt(),
    )

    private fun hueDiff(a: Double, b: Double): Double {
        val d = kotlin.math.abs(a - b) % 360
        return if (d > 180) 360 - d else d
    }

    @Test fun primaryRolesKeepSeedHueAtEveryTone() {
        for ((theme, seed) in colourSeeds) {
            val seedHue = ManaPalette.argbToOklch(seed).third
            for (dark in listOf(false, true)) {
                val s = ManaPalette.scheme(theme, dark)!!
                for ((role, c) in listOf("primary" to s.primary, "primaryContainer" to s.primaryContainer, "onPrimaryContainer" to s.onPrimaryContainer)) {
                    val h = ManaPalette.argbToOklch(c).third
                    assertTrue("$theme dark=$dark $role hue $h vs seed $seedHue", hueDiff(h, seedHue) <= 12)
                }
            }
        }
    }

    @Test fun secondaryFollowsPrimaryHue() {
        // Selected segmented buttons / chips use secondaryContainer: it must not drift to another hue.
        for (theme in colourSeeds.keys) for (dark in listOf(false, true)) {
            val s = ManaPalette.scheme(theme, dark)!!
            val hp = ManaPalette.argbToOklch(s.primary).third
            val hs = ManaPalette.argbToOklch(s.secondaryContainer).third
            assertTrue("$theme dark=$dark secondaryContainer hue $hs vs primary $hp", hueDiff(hp, hs) <= 15)
        }
    }

    @Test fun colouredThemesAreSaturated() {
        for (theme in colourSeeds.keys) {
            val c = ManaPalette.argbToOklch(ManaPalette.scheme(theme, false)!!.primary).second
            assertTrue("$theme primary chroma $c too low", c > 0.06)
        }
    }

    @Test fun blackIsGraphiteNotPurple() {
        for (dark in listOf(false, true)) {
            val s = ManaPalette.scheme(AppTheme.BLACK, dark)!!
            for (c in listOf(s.primary, s.primaryContainer, s.secondaryContainer, s.surface, s.surfaceContainer)) {
                val chroma = ManaPalette.argbToOklch(c).second
                assertTrue("BLACK dark=$dark ${Integer.toHexString(c)} chroma $chroma", chroma < 0.02)
            }
        }
    }
}
