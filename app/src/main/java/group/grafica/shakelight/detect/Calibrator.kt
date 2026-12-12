package group.grafica.shakelight.detect

import kotlin.math.max
import kotlin.math.min

/**
 * «Shake twice to calibrate»: reads the user's own double strike once and chooses the threshold the
 * detector will use (Commission 2403). Pure Kotlin; mirrored line for line by `Calibrator` in
 * tools/strike_detector.py.
 *
 * Strikes are found at the floor ([ShakeDetector.FLOOR_G], or lower on a narrow sensor: [SensorFit]); a group of strikes ends after [CLUSTER_GAP_NANOS] of quiet.
 * From a group of two or more, b is the second-highest peak and c the highest of the rest (none: 0); q is
 * the highest total in the quiet windows around the two highest strikes, and when q reaches the quiet
 * minimum the threshold must be at least q / 0.75 + 0.05 g, so the user's own wind-up or recoil does not
 * break the quiet. The threshold is the first of 0.6, 0.7, 0.8, 0.5, 0.9 × b, raised to that bound and to
 * the floor, capped at the ceiling, that is above c and at most b, and under which the detector itself,
 * replaying the group with a second of lead-in, fires exactly once. So a calibration never ends on a
 * threshold the user's own gesture would not fire. None passes, or a lone strike: the group is refused
 * ([refused] counts them) and the user tries again.
 */
class Calibrator(
    /** The floor and ceiling of this phone's sensor, from [SensorFit.bounds]; the defaults are a ±4 g sensor's or wider. */
    private val floorG: Double = ShakeDetector.FLOOR_G,
    private val ceilingG: Double = ShakeDetector.CEILING_G,
) {
    private class Sample(val t: Long, val x: Double, val y: Double, val z: Double)

    private val finder = StrikeFinder(floorG)
    private val buffer = ArrayDeque<Sample>()
    private val group = ArrayList<Strike>()

    /** The chosen threshold, once a group passed. */
    var resultG: Double? = null
        private set

    /** The two highest peaks of the group that passed, highest first. */
    var resultPeaksG: Pair<Double, Double>? = null
        private set

    /** Groups refused so far: a lone strike, or no threshold that fires exactly once. */
    var refused: Int = 0
        private set

    /** The last group's reason for refusal, for the screen. */
    var lastRefusal: Refusal? = null
        private set

    /** The highest total seen so far, in g, so the screen can say «strike harder» before any strike counts. */
    var highestG: Double = 0.0
        private set

    enum class Refusal { ONE_STRIKE, NO_THRESHOLD }

    /** Feeds one sample; returns the chosen threshold once, when a group passes, else null. */
    fun onSample(t: Long, x: Double, y: Double, z: Double): Double? {
        if (resultG != null) return null
        buffer.addLast(Sample(t, x, y, z))
        if (t - buffer.first().t > CALIBRATION_BUFFER_NANOS) {
            while (t - buffer.first().t > CALIBRATION_BUFFER_NANOS) buffer.removeFirst()
        }
        val g = ShakeDetector.magnitude(x, y, z)
        if (g > highestG) highestG = g
        finder.feed(t, g)?.let { group.add(it) }
        if (group.isEmpty() || finder.inStrike || t - group.last().startNanos < CLUSTER_GAP_NANOS) return null
        val done = group.toList()
        group.clear()
        if (done.size < 2) {
            refused++
            lastRefusal = Refusal.ONE_STRIKE
            return null
        }
        val peaks = done.map { it.peakG }.sortedDescending()
        val b = peaks[1]
        val c = if (peaks.size > 2) peaks[2] else 0.0
        val hits = done.sortedByDescending { it.peakG }.take(2).sortedBy { it.startNanos }
        val s1 = hits[0].startNanos
        val s2 = hits[1].startNanos
        val q = buffer.filter {
            (it.t >= s1 - ShakeDetector.ISOLATION_BEFORE_NANOS && it.t <= s1 - ShakeDetector.QUIET_SKIP_NANOS) ||
                (it.t >= s2 + ShakeDetector.QUIET_SKIP_NANOS && it.t <= s2 + ShakeDetector.ISOLATION_AFTER_NANOS)
        }.maxOfOrNull { ShakeDetector.magnitude(it.x, it.y, it.z) } ?: 0.0
        val quietFloor = if (q >= ShakeDetector.QUIET_MIN_G) q / ShakeDetector.QUIET_FRACTION + QUIET_MARGIN_G else 0.0
        val start = done.first().startNanos - LEAD_IN_NANOS
        val replay = buffer.filter { it.t >= start }
        for (f in CANDIDATE_FRACTIONS) {
            val th = min(max(max(f * b, quietFloor), floorG), ceilingG)
            if (th <= c || th > b) continue
            val detector = ShakeDetector(th)
            if (replay.count { detector.onSample(it.t, it.x, it.y, it.z) } == 1) {
                resultG = th
                resultPeaksG = peaks[0] to b
                lastRefusal = null
                return th
            }
        }
        refused++
        lastRefusal = Refusal.NO_THRESHOLD
        return null
    }

    companion object {
        const val CLUSTER_GAP_NANOS = 600_000_000L
        const val LEAD_IN_NANOS = 1_000_000_000L
        const val CALIBRATION_BUFFER_NANOS = 10_000_000_000L
        const val QUIET_MARGIN_G = 0.05
        val CANDIDATE_FRACTIONS = doubleArrayOf(0.6, 0.7, 0.8, 0.5, 0.9)
    }
}
