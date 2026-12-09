package group.grafica.shakelight.detect

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Feeds synthetic accelerometer streams to the detector. Every expected count here was first
 * computed by tools/simulate_detector.py, a Python mirror of the same algorithm.
 */
class ShakeDetectorTest {

    private val g = ShakeDetector.STANDARD_GRAVITY

    private data class Sample(val tNanos: Long, val x: Float, val y: Float, val z: Float)

    private fun count(detector: ShakeDetector, samples: List<Sample>): Int =
        samples.count { detector.onSample(it.tNanos, it.x, it.y, it.z) }

    private fun count(sensitivity: Sensitivity, samples: List<Sample>) = count(ShakeDetector(sensitivity), samples)

    /** One sample every 20 ms; at each time in [strokesMs] the magnitude is [peakG], else 1 g. */
    private fun strokes(strokesMs: List<Int>, peakG: Float, endMs: Int = 2500): List<Sample> =
        (0..endMs step 20).map { t ->
            val m = if (t in strokesMs) peakG else 1f
            Sample(t * 1_000_000L, 0f, 0f, g * m)
        }

    /** A back-and-forth shake along x at [hz], amplitude [amplitudeG], on top of gravity on z. */
    private fun shake(hz: Double, amplitudeG: Double, durationMs: Int, periodMs: Int): List<Sample> =
        (0 until durationMs step periodMs).map { t ->
            val x = amplitudeG * g * sin(2 * PI * hz * t / 1000.0)
            Sample(t * 1_000_000L, x.toFloat(), 0f, g)
        }

    @Test
    fun phoneAtRestWithSensorNoiseNeverTriggers() {
        val samples = (0 until 500).map { i ->
            Sample(
                i * 20_000_000L,
                (0.3 * sin(i * 1.7)).toFloat(),
                (0.3 * sin(i * 2.3)).toFloat(),
                (g + 0.3 * sin(i * 3.1)).toFloat(),
            )
        }
        assertEquals(0, count(Sensitivity.HIGH, samples))
    }

    @Test
    fun slowTiltOnlyMovesGravityAndNeverTriggers() {
        val samples = (0 until 500).map { i ->
            Sample(i * 20_000_000L, (g * sin(i * 0.01)).toFloat(), 0f, (g * cos(i * 0.01)).toFloat())
        }
        assertEquals(0, count(Sensitivity.HIGH, samples))
    }

    @Test
    fun aFirmShakeTriggersOnce() {
        assertEquals(1, count(Sensitivity.MEDIUM, shake(hz = 4.0, amplitudeG = 3.5, durationMs = 600, periodMs = 20)))
    }

    @Test
    fun aShakeIsStillCaughtAtTheSaverRate() {
        val periodMs = SamplingMode.SAVER.periodMicros / 1000
        assertEquals(1, count(Sensitivity.MEDIUM, shake(hz = 4.0, amplitudeG = 3.5, durationMs = 600, periodMs = periodMs)))
    }

    @Test
    fun aSingleJoltDoesNotTrigger() {
        assertEquals(0, count(Sensitivity.MEDIUM, strokes(listOf(200), 5f)))
    }

    @Test
    fun aJoltThatRingsCountsAsOneStroke() {
        val samples = (0 until 100).map { i ->
            val m = if (i == 10 || i == 11 || i == 13) 5f else 1f
            Sample(i * 20_000_000L, 0f, 0f, g * m)
        }
        assertEquals(0, count(Sensitivity.MEDIUM, samples))
    }

    @Test
    fun twoStrokesAreNotEnough() {
        assertEquals(0, count(Sensitivity.MEDIUM, strokes(listOf(100, 260), 3.5f)))
    }

    @Test
    fun threeStrokesInsideTheWindowTrigger() {
        assertEquals(1, count(Sensitivity.MEDIUM, strokes(listOf(100, 260, 420), 3.5f)))
    }

    @Test
    fun strokesSpreadBeyondTheWindowDoNotTrigger() {
        assertEquals(0, count(Sensitivity.MEDIUM, strokes(listOf(100, 560, 1020), 3.5f)))
    }

    @Test
    fun aLongShakeTogglesOnlyOnceInsideTheCooldown() {
        assertEquals(1, count(Sensitivity.MEDIUM, strokes(listOf(100, 260, 420, 580, 740, 900), 3.5f)))
    }

    @Test
    fun aSecondShakeAfterTheCooldownTogglesAgain() {
        val times = listOf(100, 260, 420, 580, 740, 900, 1600, 1760, 1920)
        assertEquals(2, count(Sensitivity.MEDIUM, strokes(times, 3.5f)))
    }

    @Test
    fun sensitivityMovesTheThreshold() {
        val light = strokes(listOf(100, 260, 420), 2.3f)
        assertEquals(1, count(Sensitivity.HIGH, light))
        assertEquals(0, count(Sensitivity.MEDIUM, light))
        assertEquals(0, count(Sensitivity.LOW, strokes(listOf(100, 260, 420), 3.0f)))
        assertEquals(1, count(Sensitivity.LOW, strokes(listOf(100, 260, 420), 3.4f)))
    }

    @Test
    fun veryHighCatchesA18gShakeThatHighAndLowIgnore() {
        val gentle = strokes(listOf(100, 260, 420), 1.8f)
        assertEquals(1, count(Sensitivity.VERY_HIGH, gentle))
        assertEquals(0, count(Sensitivity.HIGH, gentle))
        assertEquals(0, count(Sensitivity.LOW, gentle))
        assertEquals(0, count(Sensitivity.VERY_HIGH, strokes(listOf(100, 260, 420), 1.4f)))
    }

    @Test
    fun veryHighStaysQuietAtRestAndOnATilt() {
        val rest = (0 until 500).map { i ->
            Sample(
                i * 20_000_000L,
                (0.3 * sin(i * 1.7)).toFloat(),
                (0.3 * sin(i * 2.3)).toFloat(),
                (g + 0.3 * sin(i * 3.1)).toFloat(),
            )
        }
        val tilt = (0 until 500).map { i ->
            Sample(i * 20_000_000L, (g * sin(i * 0.01)).toFloat(), 0f, (g * cos(i * 0.01)).toFloat())
        }
        assertEquals(0, count(Sensitivity.VERY_HIGH, rest))
        assertEquals(0, count(Sensitivity.VERY_HIGH, tilt))
    }

    @Test
    fun theDefaultIsOneStepMoreSensitiveThanMedium() {
        assertEquals(Sensitivity.HIGH, Sensitivity.DEFAULT)
        assertEquals(Sensitivity.MEDIUM.ordinal + 1, Sensitivity.DEFAULT.ordinal)
    }

    @Test
    fun resetForgetsStrokesInProgress() {
        val detector = ShakeDetector(Sensitivity.MEDIUM)
        val samples = strokes(listOf(100, 260, 420), 3.5f)
        var shakes = 0
        for (s in samples) {
            if (s.tNanos == 300_000_000L) detector.reset()
            if (detector.onSample(s.tNanos, s.x, s.y, s.z)) shakes++
        }
        assertEquals(0, shakes)
    }

    @Test
    fun sensitivityNamesRoundTripAndUnknownFallsBackToDefault() {
        Sensitivity.entries.forEach { assertEquals(it, Sensitivity.fromName(it.name)) }
        assertEquals(Sensitivity.DEFAULT, Sensitivity.fromName("LOUD"))
        assertEquals(Sensitivity.DEFAULT, Sensitivity.fromName(null))
    }
}
