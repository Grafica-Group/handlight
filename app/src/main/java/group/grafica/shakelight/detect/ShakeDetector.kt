package group.grafica.shakelight.detect

import kotlin.math.max
import kotlin.math.sqrt

/**
 * Turns accelerometer samples into the gesture: two sharp strikes, as a drumstick hitting a snare twice
 * (Commission 2403). Pure Kotlin, no Android types, tested on the JVM; mirrored line for line by
 * `ShakeDetector` in tools/strike_detector.py, which derives every expected count in the tests.
 *
 * - Strikes come from [StrikeFinder] at [thresholdG].
 * - Two strikes fire when they start [PAIR_MIN_NANOS] to [PAIR_MAX_NANOS] apart and the moments around
 *   them are quiet: no strike in the [ISOLATION_BEFORE_NANOS] before the first, and no sample at or above
 *   [quietLevel] from 500 to 150 ms before the first nor from 150 to 600 ms after the second. Walking and
 *   running are a rhythm, so the next step breaks the quiet. The decision waits [ISOLATION_AFTER_NANOS],
 *   so the torch answers 0.6 s after the second strike.
 * - Free fall (under [FREE_FALL_G] for [FREE_FALL_MIN_NANOS]) blocks strikes for [FREE_FALL_HOLD_NANOS]:
 *   a dropped phone's impact and bounce look like two strikes.
 * - After a fire, [COOLDOWN_NANOS].
 *
 * The total includes gravity, so the phone's orientation does not matter. The four guard flags exist so
 * that the tests can plant each guard's red; the app uses the defaults.
 *
 * Every number is a model's or a public dataset's, not a measured hand's (report of C2403). On UCI HAPT's
 * real walking and stairs, 115 minutes from a waist-worn phone, 2.0 g fired twice; 1.8 g fired 24 times,
 * which is why [FLOOR_G] is 2.0.
 */
class ShakeDetector(
    val thresholdG: Double = DEFAULT_THRESHOLD_G,
    private val rhythmGuard: Boolean = true,
    private val widthGuard: Boolean = true,
    private val freeFallGuard: Boolean = true,
    private val strikesRequired: Int = 2,
) {
    private class Reading(val t: Long, val g: Double)

    private val quiet = quietLevel(thresholdG)
    private var finder = StrikeFinder(thresholdG, widthGuard)
    private val strikes = ArrayList<Long>()
    private val recent = ArrayDeque<Reading>()
    private var handled: Long? = null
    private var afterMax = 0.0
    private var lowStart: Long? = null
    private var prevT: Long? = null
    private var blockedUntil: Long? = null
    private var lastFire: Long? = null
    private var paused = false

    /** The total of the last sample, in g, for the service's log. */
    var lastMagnitudeG: Double = 0.0
        private set

    /** The last strike found, and how many so far, so the service can log each one once. */
    var lastStrike: Strike? = null
        private set
    var strikeCount: Int = 0
        private set

    /** Why the last completed pair or group did not fire, for the service's log; null after a fire. */
    var lastRefusal: String? = null
        private set

    /** Pairs judged and refused so far, so the service logs each refusal once even when two read the same (C2440). */
    var refusalCount: Int = 0
        private set

    /** True while free fall blocks strikes. */
    val blocked: Boolean get() = blockedUntil.let { it != null && (prevT ?: 0L) < it }

    private fun restart() {
        finder = StrikeFinder(thresholdG, widthGuard)
        strikes.clear()
        recent.clear()
        handled = null
        afterMax = 0.0
    }

    /** Feeds one sample: [t] from the sensor event, in ns; [x], [y], [z] in m/s². True when it fires. */
    fun onSample(t: Long, x: Double, y: Double, z: Double): Boolean {
        val g = magnitude(x, y, z)
        lastMagnitudeG = g
        val prev = prevT
        prevT = t
        if (freeFallGuard) {
            if (g < FREE_FALL_G) {
                val ls = lowStart ?: (t - (if (prev != null) t - prev else StrikeFinder.NOMINAL_PERIOD_NANOS))
                    .also { lowStart = it }
                if (t - ls >= FREE_FALL_MIN_NANOS) blockedUntil = t + FREE_FALL_HOLD_NANOS
            } else {
                lowStart = null
            }
        }
        val bu = blockedUntil
        val lf = lastFire
        if ((bu != null && t < bu) || (lf != null && t - lf < COOLDOWN_NANOS)) {
            paused = true
            return false
        }
        if (paused) {
            paused = false
            restart()
        }

        recent.addLast(Reading(t, g))
        if (t - recent.first().t > HISTORY_NANOS) {
            while (t - recent.first().t > HISTORY_NANOS) recent.removeFirst()
        }
        val s = finder.feed(t, g)
        if (s != null) {
            strikes.add(s.startNanos)
            strikes.removeAll { t - it > HISTORY_NANOS }
            afterMax = 0.0
            lastStrike = s
            strikeCount++
        } else if (strikes.isNotEmpty() && t - strikes.last() >= QUIET_SKIP_NANOS && g > afterMax) {
            afterMax = g
        }

        if (finder.inStrike || strikes.size < strikesRequired) return false
        val last = strikes.last()
        handled?.let { if (last <= it) return false }
        if (rhythmGuard && t - last < ISOLATION_AFTER_NANOS) return false
        handled = last
        val first = strikes[strikes.size - strikesRequired]
        var refusal: String? = null
        if (strikesRequired == 2 && last - first !in PAIR_MIN_NANOS..PAIR_MAX_NANOS) {
            refusal = "strikes ${(last - first) / 1_000_000} ms apart, outside 100 to 500 ms"
        }
        if (rhythmGuard && refusal == null) {
            if (strikes.size > strikesRequired && first - strikes[strikes.size - strikesRequired - 1] < ISOLATION_BEFORE_NANOS) {
                refusal = "a third strike came less than 500 ms before"
            } else if (afterMax >= quiet) {
                refusal = "not quiet after: ${fmt(afterMax)} g, quiet level ${fmt(quiet)} g"
            } else {
                val before = recent.filter { it.t >= first - ISOLATION_BEFORE_NANOS && it.t <= first - QUIET_SKIP_NANOS }
                    .maxOfOrNull { it.g } ?: 0.0
                if (before >= quiet) refusal = "not quiet before: ${fmt(before)} g, quiet level ${fmt(quiet)} g"
            }
        }
        lastRefusal = refusal
        if (refusal != null) {
            refusalCount++
            return false
        }
        lastFire = t
        strikes.clear()
        return true
    }

    companion object {
        const val STANDARD_GRAVITY = 9.80665
        const val DEFAULT_THRESHOLD_G = 2.0
        const val FLOOR_G = 2.0
        const val CEILING_G = 3.5
        const val PAIR_MIN_NANOS = 100_000_000L
        const val PAIR_MAX_NANOS = 500_000_000L
        const val ISOLATION_BEFORE_NANOS = 500_000_000L
        const val ISOLATION_AFTER_NANOS = 600_000_000L
        const val QUIET_SKIP_NANOS = 150_000_000L
        const val QUIET_MIN_G = 1.5
        const val QUIET_FRACTION = 0.75
        const val HISTORY_NANOS = 2_000_000_000L
        const val FREE_FALL_G = 0.4
        const val FREE_FALL_MIN_NANOS = 100_000_000L
        const val FREE_FALL_HOLD_NANOS = 1_500_000_000L
        const val COOLDOWN_NANOS = 1_000_000_000L

        fun magnitude(x: Double, y: Double, z: Double): Double = sqrt(x * x + y * y + z * z) / STANDARD_GRAVITY

        /** No sample may reach this in the quiet windows: 1.5 g, or 0.75 of a calibrated threshold above 2 g. */
        fun quietLevel(thresholdG: Double): Double = max(QUIET_MIN_G, QUIET_FRACTION * thresholdG)

        private fun fmt(v: Double) = String.format(java.util.Locale.ROOT, "%.2f", v)
    }
}
