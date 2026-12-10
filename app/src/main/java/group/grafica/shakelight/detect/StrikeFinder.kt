package group.grafica.shakelight.detect

/** One strike: when the total crossed the threshold, its highest total in g, and how long it stayed high. */
data class Strike(val startNanos: Long, val peakG: Double, val widthNanos: Long)

/**
 * Finds strikes in a stream of total accelerations, in g. Pure Kotlin; mirrored line for line by
 * `StrikeFinder` in tools/strike_detector.py, which derives the tests' expected counts.
 *
 * A strike is the total rising through [thresholdG] and falling back under [REARM_FRACTION] of it. It
 * counts only if the total stayed at or above that re-arm level for at least [MIN_WIDTH_NANOS], counted
 * from the sample period before the first high sample, so a single sample is one period wide: a rigid tap
 * on a table is one sample at 50 Hz, a hand's strike is several. And it counts only if it starts at least
 * [RING_GAP_NANOS] after the previous strike, so a jolt that rings is one strike.
 */
class StrikeFinder(val thresholdG: Double, private val widthGuard: Boolean = true) {
    private val rearmG = thresholdG * REARM_FRACTION
    private var lastStart: Long? = null

    var inStrike = false
        private set
    private var rising = false
    private var start = 0L
    private var riseStart = 0L
    private var riseDt = 0L
    private var lastHigh = 0L
    private var peak = 0.0
    private var prevT: Long? = null

    /** Feeds one total in g at [t] ns; returns the strike this sample completes, if any. */
    fun feed(t: Long, g: Double): Strike? {
        var done: Strike? = null
        val dt = prevT?.let { t - it } ?: NOMINAL_PERIOD_NANOS
        if (!inStrike) {
            if (g >= rearmG) {
                if (!rising) {
                    rising = true
                    riseStart = t
                    riseDt = dt
                }
                lastHigh = t
            } else {
                rising = false
            }
            if (g >= thresholdG) {
                inStrike = true
                start = t
                peak = g
            }
        } else {
            if (g > peak) peak = g
            if (g >= rearmG) {
                lastHigh = t
            } else {
                inStrike = false
                rising = false
                val width = lastHigh - riseStart + riseDt
                val wide = width >= MIN_WIDTH_NANOS || !widthGuard
                val apart = lastStart.let { it == null || start - it >= RING_GAP_NANOS }
                if (wide && apart) {
                    lastStart = start
                    done = Strike(start, peak, width)
                }
            }
        }
        prevT = t
        return done
    }

    companion object {
        const val REARM_FRACTION = 0.7
        const val MIN_WIDTH_NANOS = 30_000_000L
        const val RING_GAP_NANOS = 100_000_000L
        const val NOMINAL_PERIOD_NANOS = 20_000_000L
    }
}
