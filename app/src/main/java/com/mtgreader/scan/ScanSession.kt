package com.mtgreader.scan

enum class Sensitivity(val label: String, val framesRequired: Int, val gapMs: Long) {
    FAST("Fast", 2, 180),
    BALANCED("Balanced", 3, 300),
    CAREFUL("Careful", 4, 550),
}

/**
 * Hands-free commit logic. Pure and clock-injected so it can be unit tested.
 *
 *  SEARCHING: a name must be seen in [Sensitivity.framesRequired] consecutive frames to commit.
 *  LOCKED:    after a commit the same name is ignored until the card has left the view for at
 *             least [Sensitivity.gapMs] (a "flip"), so identical copies in a row each count once
 *             while a card held still never double-counts. A *different* name stabilizing also
 *             counts as a flip.
 */
class ScanSession(var sensitivity: Sensitivity = Sensitivity.BALANCED) {

    /** Name of the card that was just committed and is still considered "in view". */
    var lockedName: String? = null
        private set
    private var absentSince: Long? = null
    private var candidate: String? = null
    private var candidateCount = 0
    private var bestSet: String? = null
    private var bestNumber: String? = null


    fun reset() {
        lockedName = null
        absentSince = null
        clearCandidate()
    }

    /** Feeds one analysed frame. Returns a detection to commit, or null. */
    fun onFrame(detection: Detection?, nowMs: Long): Detection? {
        if (detection == null) {
            clearCandidate()
            if (lockedName == null) return null
            val since = absentSince ?: nowMs.also { absentSince = it }
            if (nowMs - since >= sensitivity.gapMs) {
                lockedName = null
                absentSince = null
            }
            return null
        }

        if (detection.name == lockedName) {
            // Same card still (or again, without a long enough gap) in view.
            absentSince = null
            clearCandidate()
            return null
        }

        if (detection.name == candidate) {
            candidateCount++
        } else {
            candidate = detection.name
            candidateCount = 1
            bestSet = null
            bestNumber = null
        }
        detection.setCode?.let { bestSet = it }
        detection.collectorNumber?.let { bestNumber = it }

        if (candidateCount >= sensitivity.framesRequired) {
            val committed = detection.copy(setCode = bestSet, collectorNumber = bestNumber)
            lockedName = detection.name
            absentSince = null
            clearCandidate()
            return committed
        }
        return null
    }

    private fun clearCandidate() {
        candidate = null
        candidateCount = 0
        bestSet = null
        bestNumber = null
    }
}
