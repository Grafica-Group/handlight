package group.grafica.shakelight.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The fit to the phone's accelerometer (Commission 2440). The trace counts were first computed by
 * tools/simulate_detector.py from the same files; each fitted green has its red, the same trace at the unfitted
 * 2.0 g floor, in the same test.
 */
class SensorFitTest {

    private val g = ShakeDetector.STANDARD_GRAVITY

    /** A ±2 g sensor's range, as phones report it, and the trace clipped where such a sensor saturates. */
    private val narrowRange = 19.6133

    private fun onNarrowSensor(name: String): List<TraceSample> {
        val m = narrowRange * 0.999
        fun c(v: Double) = v.coerceIn(-m, m)
        // The strike on one axis, the other two at about a tenth: the worst case for clipping.
        return Traces.load(name).map { TraceSample(it.tNanos, c(it.x), c(it.y * 0.1), c(it.z * 0.1)) }
    }

    private fun count(samples: List<TraceSample>, thresholdG: Double): Int {
        val d = ShakeDetector(thresholdG)
        return samples.count { d.onSample(it.tNanos, it.x, it.y, it.z) }
    }

    private fun calibrate(samples: List<TraceSample>, c: Calibrator): Double? =
        samples.firstNotNullOfOrNull { c.onSample(it.tNanos, it.x, it.y, it.z) }

    @Test
    fun boundsFollowTheRange() {
        val narrow = SensorFit.bounds(narrowRange)
        assertEquals(1.8, narrow.floorG, 1e-4)
        assertEquals(1.8, narrow.ceilingG, 1e-4)
        // ±4 g (the CI emulator reports 39.30), ±8 g and an unknown range keep today's 2.0 and 3.5 g.
        for (range in doubleArrayOf(39.30, 4 * g, 8 * g, 0.0)) {
            assertEquals("floor at $range", ShakeDetector.FLOOR_G, SensorFit.bounds(range).floorG, 0.0)
            assertEquals("ceiling at $range", ShakeDetector.CEILING_G, SensorFit.bounds(range).ceilingG, 0.0)
        }
    }

    @Test
    fun anImpossibleRangeIsNotBelieved() {
        // The API 26 CI emulator reports 2.80 m/s² and delivers 3 g (run 49031280043). The red: believed, the cap
        // would be 0.9 × 0.29 g = 0.26 g, under gravity, and every sample would be a strike.
        val believed = SensorFit.RANGE_FRACTION * 2.80 / g
        assertTrue("the naive cap $believed is under 1 g", believed < 1.0)
        assertEquals(SensorFit.Bounds(ShakeDetector.FLOOR_G, ShakeDetector.CEILING_G), SensorFit.bounds(2.80))
        // A range of 1.95 g is believed (cap 1.755 g); 1.85 g, under the 1.9 g plausibility floor, is not.
        assertEquals(1.755, SensorFit.bounds(1.95 * g).floorG, 1e-9)
        assertEquals(ShakeDetector.FLOOR_G, SensorFit.bounds(1.85 * g).floorG, 0.0)
    }

    @Test
    fun aStoredThresholdIsHeldInsideThisSensorsBounds() {
        val narrow = SensorFit.bounds(narrowRange)
        assertEquals(1.8, SensorFit.clamp(3.5, narrow), 1e-4)
        val wide = SensorFit.bounds(8 * g)
        assertEquals(2.0, SensorFit.clamp(1.0, wide), 0.0)
        assertEquals(2.6, SensorFit.clamp(2.6, wide), 0.0)
    }

    @Test
    fun onANarrowSensorTheFitFiresWhereTheFloorNeverDoes() {
        val fitted = SensorFit.clamp(ShakeDetector.DEFAULT_THRESHOLD_G, SensorFit.bounds(narrowRange))
        for (name in listOf("two-strikes", "two-strikes-25hz", "two-strikes-100hz")) {
            val s = onNarrowSensor(name)
            assertEquals("RED: $name at the unfitted 2.0 g", 0, count(s, ShakeDetector.DEFAULT_THRESHOLD_G))
            assertEquals("$name at the fitted ${fitted} g", 1, count(s, fitted))
        }
    }

    @Test
    fun onANarrowSensorOnlyTheFittedCalibrationPasses() {
        val s = onNarrowSensor("two-strikes")
        assertNull("RED: calibration at the 2.0 g floor", calibrate(s, Calibrator()))
        val b = SensorFit.bounds(narrowRange)
        assertEquals(1.8, calibrate(s, Calibrator(b.floorG, b.ceilingG))!!, 1e-4)
    }

    @Test
    fun aSlowPhoneIsAskedForTwiceTheRate() {
        // 50 Hz asked (20 000 us); the phone delivers 25 Hz: ask for 100 Hz.
        assertEquals(10_000, SensorFit.fasterPeriodMicros(20_000, 20_000, 25.0, 0))
        // 45 Hz is above 0.8 of 50: keep. The red for the rule: the same call at 39 Hz asks.
        assertNull(SensorFit.fasterPeriodMicros(20_000, 20_000, 45.0, 0))
        assertEquals(10_000, SensorFit.fasterPeriodMicros(20_000, 20_000, 39.0, 0))
        // Never under the sensor's minDelay, nor under 5 000 us (200 Hz).
        assertEquals(12_000, SensorFit.fasterPeriodMicros(20_000, 20_000, 25.0, 12_000))
        assertNull(SensorFit.fasterPeriodMicros(20_000, 12_000, 25.0, 12_000))
        assertEquals(5_000, SensorFit.fasterPeriodMicros(20_000, 8_000, 25.0, 1_000))
        assertNull(SensorFit.fasterPeriodMicros(20_000, 5_000, 25.0, 0))
        // The saver's 25 Hz is its own target: 22 Hz delivered there is enough.
        assertNull(SensorFit.fasterPeriodMicros(40_000, 40_000, 22.0, 0))
    }

    @Test
    fun theRateMeterReadsTheTimestamps() {
        val m = RateMeter(windowNanos = 2_000_000_000L)
        var hz: Double? = null
        var t = 0L
        while (hz == null) {
            hz = m.feed(t)
            t += 40_000_000L // 25 Hz
        }
        assertEquals(25.0, hz, 0.01)
        m.reset()
        assertNull(m.feed(5_000_000_000L))
    }
}
