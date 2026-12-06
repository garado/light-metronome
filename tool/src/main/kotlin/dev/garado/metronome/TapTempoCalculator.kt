package dev.garado.metronome

/**
 * Given an array of monotonic tap timestamps (ms), this returns the averaged BPM.
 * Resets automatcially if the time since the last tap exceeds [TAP_RESET_GAP_MS]
 * and ignores taps closer together than [MIN_TAP_INTERVAL_MS].
 */
class TapTempoCalculator {
    private var timestamps: List<Long> = emptyList()

    /** returns the newly computed BPM, or null if there isn't a usable reading yet */
    fun onTap(nowMs: Long): Int? {
        val last = timestamps.lastOrNull()
        if (last != null && nowMs - last < MIN_TAP_INTERVAL_MS) return null

        timestamps = if (last != null && nowMs - last <= TAP_RESET_GAP_MS) {
            (timestamps + nowMs).takeLast(MAX_TAP_HISTORY)
        } else {
            listOf(nowMs)
        }

        if (timestamps.size < 2) return null
        val avgIntervalMs = timestamps.zipWithNext { a, b -> b - a }.average()
        return (60_000.0 / avgIntervalMs).toInt()
    }

    companion object {
        private const val MAX_TAP_HISTORY = 8
        private const val TAP_RESET_GAP_MS = 2000L
        private const val MIN_TAP_INTERVAL_MS = 200L
    }
}
