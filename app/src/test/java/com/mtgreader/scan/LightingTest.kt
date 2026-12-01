package com.mtgreader.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class LightingTest {
    private fun plane(w: Int, h: Int, fill: (Int, Int) -> Int) = ByteArray(w * h) { i -> fill(i % w, i / w).toByte() }

    @Test fun dark() = assertEquals(LightingHint.DARK, Lighting.classify(Lighting.evaluate(plane(640, 480) { _, _ -> 30 }, 640, 480, 640)))

    @Test fun normal() = assertEquals(LightingHint.NONE, Lighting.classify(Lighting.evaluate(plane(640, 480) { _, _ -> 140 }, 640, 480, 640)))

    @Test fun glareSpot() {
        // A bright blob covering ~10% of the central region.
        val p = plane(640, 480) { x, y -> if (x in 300..380 && y in 200..280) 255 else 120 }
        val s = Lighting.evaluate(p, 640, 480, 640)
        assertEquals(LightingHint.GLARE, Lighting.classify(s))
    }

    @Test fun filterNeedsPersistence() {
        val f = LightingFilter(frames = 3)
        assertEquals(LightingHint.NONE, f.update(LightingHint.DARK))
        assertEquals(LightingHint.NONE, f.update(LightingHint.DARK))
        assertEquals(LightingHint.DARK, f.update(LightingHint.DARK))
        assertEquals(LightingHint.DARK, f.update(LightingHint.NONE)) // a single good frame doesn't hide it
    }
}
