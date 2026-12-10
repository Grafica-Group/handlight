package group.grafica.shakelight.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * Replays accelerometer traces through the detector (Commission 2403). Every expected count was first
 * computed by tools/simulate_detector.py, the Python mirror, from the same files.
 *
 * Each guard's test plants its own red in the same run: the same trace through a detector with that one
 * guard switched off must fire, so a green here means the guard did the work, not that the trace was
 * harmless. The traces are synthetic models (tools/make_traces.py); no real hand has been recorded yet.
 */
class ShakeDetectorTest {

    private val g = ShakeDetector.STANDARD_GRAVITY

    private fun count(detector: ShakeDetector, samples: List<TraceSample>): Int =
        samples.count { detector.onSample(it.tNanos, it.x, it.y, it.z) }

    private fun count(samples: List<TraceSample>, thresholdG: Double = ShakeDetector.DEFAULT_THRESHOLD_G) =
        count(ShakeDetector(thresholdG), samples)

    /** v0.1.3's rule at its default: 3 strokes of 2.0 g within 800 ms. The red for «two strikes fire». */
    private fun countV013(samples: List<TraceSample>): Int {
        val peaks = ArrayDeque<Long>()
        var armed = true
        var last: Long? = null
        var n = 0
        for (s in samples) {
            val m = ShakeDetector.magnitude(s.x, s.y, s.z)
            if (last != null && s.tNanos - last < 1_000_000_000L) continue
            while (peaks.isNotEmpty() && s.tNanos - peaks.first() > 800_000_000L) peaks.removeFirst()
            if (!armed) {
                if (m < 2.0 * 0.7) armed = true
                continue
            }
            if (m >= 2.0) {
                armed = false
                if (peaks.isEmpty() || s.tNanos - peaks.last() >= 70_000_000L) peaks.addLast(s.tNanos)
                if (peaks.size >= 3) {
                    peaks.clear()
                    last = s.tNanos
                    n++
                }
            }
        }
        return n
    }

    @Test
    fun twoStrikesFireOnceWhereV013sThreeStrokeRuleDidNot() {
        val t = Traces.load("two-strikes")
        assertEquals("red: v0.1.3's rule on two strikes", 0, countV013(t))
        assertEquals(1, count(t))
    }

    @Test
    fun twoStrikesFireAt25And100Hz() {
        assertEquals(1, count(Traces.load("two-strikes-25hz")))
        assertEquals(1, count(Traces.load("two-strikes-100hz")))
    }

    @Test
    fun oneStrikeDoesNotFire() {
        val t = Traces.load("one-strike")
        assertEquals("red: a detector that needs one strike", 1, count(ShakeDetector(strikesRequired = 1), t))
        assertEquals(0, count(t))
    }

    @Test
    fun walkingDoesNotFire() {
        val t = Traces.load("walking")
        assertEquals("red: the rhythm guard off", 6, count(ShakeDetector(rhythmGuard = false), t))
        assertEquals(0, count(t))
    }

    @Test
    fun runningDoesNotFire() {
        val t = Traces.load("running")
        assertEquals("red: the rhythm guard off", 3, count(ShakeDetector(rhythmGuard = false), t))
        assertEquals(0, count(t))
    }

    @Test
    fun aDroppedPhoneDoesNotFire() {
        val t = Traces.load("dropped")
        assertEquals("red: the free-fall guard off", 1, count(ShakeDetector(freeFallGuard = false), t))
        assertEquals(0, count(t))
    }

    @Test
    fun twoTapsOnATableDoNotFire() {
        val t = Traces.load("table-taps")
        assertEquals("red: the width guard off", 1, count(ShakeDetector(widthGuard = false), t))
        assertEquals(0, count(t))
    }

    @Test
    fun aStrongWindUpBreaksTheQuietAtTheDefault() {
        assertEquals(0, count(Traces.load("two-strikes-windup")))
    }

    @Test
    fun strikesUnderTheDefaultDoNotFire() {
        assertEquals(0, count(Traces.load("two-strikes-gentle")))
    }

    @Test
    fun restNoiseAndASlowTiltDoNotFireAtTheFloor() {
        val rest = (0 until 500).map { i ->
            TraceSample(i * 20_000_000L, 0.3 * sin(i * 1.7), 0.3 * sin(i * 2.3), g + 0.3 * sin(i * 3.1))
        }
        val tilt = (0 until 500).map { i -> TraceSample(i * 20_000_000L, g * sin(i * 0.01), 0.0, g * cos(i * 0.01)) }
        assertEquals(0, count(rest, ShakeDetector.FLOOR_G))
        assertEquals(0, count(tilt, ShakeDetector.FLOOR_G))
    }

    @Test
    fun theQuietLevelIsOneAndAHalfGOrThreeQuartersOfAHighThreshold() {
        assertEquals(1.5, ShakeDetector.quietLevel(2.0), 1e-9)
        assertEquals(2.625, ShakeDetector.quietLevel(3.5), 1e-9)
    }

    @Test
    fun theLogSaysWhyAPairWasRefused() {
        val d = ShakeDetector()
        Traces.load("two-strikes-windup").forEach { d.onSample(it.tNanos, it.x, it.y, it.z) }
        val why = d.lastRefusal
        assertTrue("refusal was $why", why != null && why.startsWith("not quiet before"))
    }
}
