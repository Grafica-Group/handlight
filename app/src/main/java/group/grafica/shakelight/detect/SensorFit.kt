package group.grafica.shakelight.detect

import kotlin.math.max
import kotlin.math.min

/**
 * Fits the detector to the phone's own accelerometer (Commission 2440). Pure Kotlin, tested on the JVM; the range
 * rule is mirrored by `device_fit` in tools/simulate_devices.py, which measured why it exists.
 *
 * Range. A sensor clips each axis at its range and saturates at its last count, which can sit just under
 * `Sensor.maximumRange`. On a ±2 g sensor (19.6 m/s²) a strike along one axis then never reaches the 2.0 g floor:
 * the simulation caught 0 % of 300 double strikes at 2.0 g and 99.7 % at 1.8 g, and the calibration could never
 * pass. So the threshold's floor and ceiling are capped at [RANGE_FRACTION] of the range. From ±4 g up the cap is
 * 3.6 g or more and nothing changes. The cost, on a ±2 g phone only: 1.8 g fired 24 times in 115 minutes of UCI
 * HAPT walking (C2403), against 2 at 2.0 g.
 *
 * Rate. The detector reads timestamps, so it runs at any rate, but it catches fewer strikes when the phone
 * delivers fewer samples than asked: 33 % at 15 Hz, 88 % at 25 Hz, 99.7 % at 50 Hz (simulate_devices.py).
 * [RateMeter] measures what the phone delivers; when it falls under [LOW_FRACTION] of the rate asked for,
 * [fasterPeriodMicros] asks for twice as fast, down to the sensor's own minimum delay and [MIN_PERIOD_MICROS].
 */
object SensorFit {
    const val RANGE_FRACTION = 0.9

    /**
     * Under this a reported range is not believed: no real accelerometer spans less than ±2 g. The API 26 CI emulator
     * reports 2.80 m/s² (0.29 g) and still delivers 3 g (run 49031280043); believed, it set the threshold to 0.26 g,
     * under gravity itself.
     */
    const val MIN_PLAUSIBLE_RANGE_G = 1.9
    const val LOW_FRACTION = 0.8

    /** 200 Hz: Android 12 and later cap a listener there without HIGH_SAMPLING_RATE_SENSORS. */
    const val MIN_PERIOD_MICROS = 5_000

    data class Bounds(val floorG: Double, val ceilingG: Double)

    /** The threshold's bounds on a sensor of this maximum range, in m/s²; an implausible range means unknown, the defaults. */
    fun bounds(maxRangeMs2: Double): Bounds {
        val rangeG = maxRangeMs2 / ShakeDetector.STANDARD_GRAVITY
        if (rangeG < MIN_PLAUSIBLE_RANGE_G) return Bounds(ShakeDetector.FLOOR_G, ShakeDetector.CEILING_G)
        val cap = RANGE_FRACTION * rangeG
        return Bounds(min(ShakeDetector.FLOOR_G, cap), min(ShakeDetector.CEILING_G, cap))
    }

    /** A stored threshold, calibrated on this phone or restored from another, held inside this sensor's bounds. */
    fun clamp(thresholdG: Double, bounds: Bounds): Double = min(max(thresholdG, bounds.floorG), bounds.ceilingG)

    /**
     * The period to ask for next, or null to keep the current one. [targetMicros] is the period the sampling mode
     * wants, [currentMicros] what is asked for now, [deliveredHz] what [RateMeter] measured, [sensorMinDelayMicros]
     * the sensor's `minDelay` (0 when it reports none).
     */
    fun fasterPeriodMicros(targetMicros: Int, currentMicros: Int, deliveredHz: Double, sensorMinDelayMicros: Int): Int? {
        val targetHz = 1_000_000.0 / targetMicros
        if (deliveredHz >= LOW_FRACTION * targetHz) return null
        val limit = max(MIN_PERIOD_MICROS, sensorMinDelayMicros)
        val next = max(currentMicros / 2, limit)
        return if (next < currentMicros) next else null
    }
}

/** Measures the delivered rate from the sensor's own timestamps, one figure per [windowNanos]. */
class RateMeter(private val windowNanos: Long = 2_000_000_000L) {
    private var start: Long? = null
    private var samples = 0

    /** Feeds one timestamp in ns; returns the rate in Hz of the window it completes, else null. */
    fun feed(t: Long): Double? {
        val s = start
        if (s == null || t < s) {
            start = t
            samples = 0
            return null
        }
        samples++
        if (t - s < windowNanos) return null
        val hz = samples * 1_000_000_000.0 / (t - s)
        start = t
        samples = 0
        return hz
    }

    /** Forgets the current window, for when the listener is registered again at another rate. */
    fun reset() {
        start = null
        samples = 0
    }
}
