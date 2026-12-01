package com.mtgreader.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ScanSessionTest {
    private val bolt = Detection("Lightning Bolt", 1.0)
    private val shock = Detection("Shock", 1.0)

    /** Feeds frames 100 ms apart; returns the names that were committed. */
    private fun run(session: ScanSession, frames: List<Detection?>): List<String> {
        var t = 0L
        return frames.mapNotNull { f -> session.onFrame(f, t).also { t += 100 }?.name }
    }

    @Test fun commitsAfterStableFrames() {
        val s = ScanSession(Sensitivity.BALANCED) // 3 frames
        assertEquals(listOf("Lightning Bolt"), run(s, listOf(bolt, bolt, bolt)))
    }

    @Test fun cardHeldStillCountsOnce() {
        val s = ScanSession(Sensitivity.BALANCED)
        assertEquals(1, run(s, List(30) { bolt }).size)
    }

    @Test fun shortDropoutDoesNotDoubleCount() {
        val s = ScanSession(Sensitivity.BALANCED) // gap 300 ms
        val frames = listOf(bolt, bolt, bolt, null, null, bolt, bolt, bolt, bolt)
        assertEquals(1, run(s, frames).size)
    }

    @Test fun identicalCopiesSeparatedByFlipCountTwice() {
        val s = ScanSession(Sensitivity.BALANCED)
        val frames = listOf(bolt, bolt, bolt, null, null, null, null, bolt, bolt, bolt)
        assertEquals(listOf("Lightning Bolt", "Lightning Bolt"), run(s, frames))
    }

    @Test fun differentCardCountsWithoutGap() {
        val s = ScanSession(Sensitivity.BALANCED)
        assertEquals(listOf("Lightning Bolt", "Shock"), run(s, listOf(bolt, bolt, bolt, shock, shock, shock)))
    }

    @Test fun alternatingMisreadsNeverCommit() {
        val s = ScanSession(Sensitivity.BALANCED)
        assertEquals(emptyList<String>(), run(s, listOf(bolt, shock, bolt, shock, bolt, shock, bolt, shock)))
    }

    @Test fun missesAreTolerated() {
        val s = ScanSession(Sensitivity.BALANCED)
        assertEquals(listOf("Lightning Bolt"), run(s, listOf(bolt, null, bolt, null, bolt, bolt, null, bolt)))
    }

    @Test fun progressReportsVotes() {
        val s = ScanSession(Sensitivity.BALANCED)
        run(s, listOf(bolt, null, bolt))
        assertEquals("Lightning Bolt" to 2, s.progress())
        assertEquals("Lightning Bolt", s.leading()?.name)
    }

    @Test fun manualLockPreventsAutoRecount() {
        val s = ScanSession(Sensitivity.BALANCED)
        run(s, listOf(bolt, bolt))
        s.lock("Lightning Bolt")
        assertEquals(emptyList<String>(), run(s, List(10) { bolt }))
    }

    @Test fun keepsSetInfoSeenInAnyStableFrame() {
        val s = ScanSession(Sensitivity.BALANCED)
        s.onFrame(bolt.copy(setCode = "m10", collectorNumber = "146"), 0)
        s.onFrame(null, 100)
        s.onFrame(bolt, 200)
        val c = s.onFrame(bolt, 300)
        assertNotNull(c)
        assertEquals("m10", c!!.setCode)
        assertEquals("146", c.collectorNumber)
    }

    @Test fun resetAllowsRecount() {
        val s = ScanSession(Sensitivity.FAST)
        assertEquals(1, run(s, listOf(bolt, bolt)).size)
        s.reset()
        assertNull(s.lockedName)
        assertEquals(1, run(s, listOf(bolt, bolt)).size)
    }
}
