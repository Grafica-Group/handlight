package group.grafica.shakelight.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Expected thresholds and counts from tools/simulate_detector.py, which runs the Python mirror. */
class CalibratorTest {

    private class Outcome(val thresholdG: Double?, val refused: Int, val calibrator: Calibrator)

    private fun calibrate(samples: List<TraceSample>): Outcome {
        val c = Calibrator()
        for (s in samples) {
            val th = c.onSample(s.tNanos, s.x, s.y, s.z)
            if (th != null) return Outcome(th, c.refused, c)
        }
        return Outcome(null, c.refused, c)
    }

    private fun count(samples: List<TraceSample>, thresholdG: Double): Int {
        val d = ShakeDetector(thresholdG)
        return samples.count { d.onSample(it.tNanos, it.x, it.y, it.z) }
    }

    @Test
    fun twoStrikesCalibrateToTheFloor() {
        val o = calibrate(Traces.load("two-strikes"))
        assertEquals(2.0, o.thresholdG!!, 1e-4)
        assertEquals(0, o.refused)
    }

    @Test
    fun theSameStrikesAt100HzCalibrateAlike() {
        assertEquals(2.0, calibrate(Traces.load("two-strikes-100hz")).thresholdG!!, 1e-4)
    }

    @Test
    fun aStrongWindUpRaisesTheThresholdUntilItsOwnGestureFires() {
        val t = Traces.load("two-strikes-windup")
        val o = calibrate(t)
        assertEquals("the default refuses this gesture", 0, count(t, ShakeDetector.DEFAULT_THRESHOLD_G))
        assertEquals(2.5917, o.thresholdG!!, 1e-4)
        assertEquals(1, count(t, o.thresholdG))
    }

    @Test
    fun oneStrikeIsRefused() {
        val o = calibrate(Traces.load("one-strike"))
        assertNull(o.thresholdG)
        assertEquals(1, o.refused)
        assertEquals(Calibrator.Refusal.ONE_STRIKE, o.calibrator.lastRefusal)
    }

    @Test
    fun strikesUnderTheFloorNeverCountAndTheScreenCanSayHowHard() {
        val o = calibrate(Traces.load("two-strikes-gentle"))
        assertNull(o.thresholdG)
        assertEquals(0, o.refused)
        assertEquals(true, o.calibrator.highestG in 1.7..2.0)
    }
}
