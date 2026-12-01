package com.mtgreader.scan

enum class Sensitivity(val label: String, val framesRequired: Int, val gapMs: Long) {
    FAST("Fast", 2, 180),
    BALANCED("Balanced", 3, 300),
    CAREFUL("Careful", 4, 550),
}

/**
 * Hands-free commit logic. Pure and clock-injected so it can be unit tested.
 *
 *  Voting: the last `framesRequired + 2` frames are kept (a name, or a miss when OCR found no
 *  title). A name is committed once it has [Sensitivity.framesRequired] votes in that window and
 *  leads any other name by at least 2. Missed frames don't wipe the votes, because real OCR
 *  flickers.
 *
 *  Lock: after a commit the same name is ignored until the card has left the view for at least
 *  [Sensitivity.gapMs] (a "flip"). So identical copies in a row each count once, while a card held
 *  still never double-counts. A *different* name winning the vote also counts as a flip.
 */
class ScanSession(var sensitivity: Sensitivity = Sensitivity.BALANCED) {

    /** Name of the card that was just committed and is still considered "in view". */
    var lockedName: String? = null
        private set
    private var absentSince: Long? = null
    private val window = ArrayDeque<Detection?>()

    fun reset() {
        lockedName = null
        absentSince = null
        window.clear()
    }

    /** Leading candidate name in the vote window and its vote count, for UI feedback. */
    fun progress(): Pair<String, Int>? = tally().maxByOrNull { it.value }?.let { it.key to it.value }

    /** Best detection to commit right now on user request (tap), or null if nothing is in view. */
    fun leading(): Detection? {
        val name = progress()?.first ?: return null
        return merged(name)
    }

    /** Marks [name] as committed (used after a manual commit). */
    fun lock(name: String) {
        lockedName = name
        absentSince = null
        window.clear()
    }

    /** Feeds one analysed frame. Returns a detection to commit, or null. */
    fun onFrame(detection: Detection?, nowMs: Long): Detection? {
        val locked = lockedName
        if (locked != null) {
            if (detection?.name == locked) {
                // Same card still (or again, without a long enough gap) in view.
                absentSince = null
                return null
            }
            val since = absentSince ?: nowMs.also { absentSince = it }
            if (nowMs - since >= sensitivity.gapMs) {
                lockedName = null
                absentSince = null
            }
        }

        window.addLast(detection)
        while (window.size > sensitivity.framesRequired + 2) window.removeFirst()
        if (detection == null) return null

        val votes = tally()
        val mine = votes[detection.name] ?: 0
        val runnerUp = votes.filterKeys { it != detection.name }.values.maxOrNull() ?: 0
        if (mine >= sensitivity.framesRequired && mine - runnerUp >= 2) {
            val committed = merged(detection.name)
            lock(detection.name)
            return committed
        }
        return null
    }

    /** Votes per name in the window, ignoring the locked card. */
    private fun tally(): Map<String, Int> {
        val counts = HashMap<String, Int>()
        for (d in window) {
            if (d != null && d.name != lockedName) counts[d.name] = (counts[d.name] ?: 0) + 1
        }
        return counts
    }

    /** Latest detection for [name], with set/collector number filled from any frame that had them. */
    private fun merged(name: String): Detection? {
        val frames = window.filterNotNull().filter { it.name == name }
        val latest = frames.lastOrNull() ?: return null
        return latest.copy(
            setCode = frames.lastOrNull { it.setCode != null }?.setCode,
            collectorNumber = frames.lastOrNull { it.collectorNumber != null }?.collectorNumber,
            score = frames.maxOf { it.score },
        )
    }
}
