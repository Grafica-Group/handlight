package group.grafica.shakelight.detect

import kotlin.math.sqrt

/**
 * Turns a stream of accelerometer samples into shake events. Pure Kotlin, no Android types, so it
 * is unit-tested on the JVM.
 *
 * A shake is [peaksRequired] strokes inside [windowNanos]. A stroke is the magnitude rising through
 * the sensitivity's threshold; the next stroke counts only after the magnitude has fallen back below
 * [rearmFraction] of the threshold and at least [minPeakGapNanos] has passed, so one jolt that rings does not count twice.
 * After a shake, samples are ignored for [cooldownNanos], so one long shake toggles the torch once.
 *
 * The magnitude includes gravity, so the phone's orientation does not matter: at rest it reads 1 g
 * whichever way it faces.
 *
 * The parameters were chosen with tools/simulate_detector.py, which feeds sinusoidal shakes of 3 to
 * 6 Hz at random phases to a Python mirror of this class: at 50 Hz sampling every sensitivity caught
 * 100 %, at 25 Hz 92 % to 100 %, and at 15 Hz only 46 % to 75 %, which is why the saver mode samples
 * at 25 Hz and not lower.
 */
class ShakeDetector(
    var sensitivity: Sensitivity = Sensitivity.DEFAULT,
    private val peaksRequired: Int = 3,
    private val windowNanos: Long = 800_000_000L,
    private val minPeakGapNanos: Long = 70_000_000L,
    private val cooldownNanos: Long = 1_000_000_000L,
    private val rearmFraction: Float = 0.7f,
) {
    private val peaks = ArrayDeque<Long>()
    private var armed = true
    private var lastShakeNanos: Long? = null

    /** The magnitude of the last sample, in g, for the service's log. */
    var lastMagnitudeG: Float = 0f
        private set

    /** Strokes counted so far inside the window, for the service's log. */
    val strokesInWindow: Int get() = peaks.size

    /**
     * Feeds one sample: [timestampNanos] from the sensor event, [x], [y], [z] in m/s².
     * Returns true when this sample completes a shake.
     */
    fun onSample(timestampNanos: Long, x: Float, y: Float, z: Float): Boolean {
        val g = sqrt(x * x + y * y + z * z) / STANDARD_GRAVITY
        lastMagnitudeG = g

        val last = lastShakeNanos
        if (last != null && timestampNanos - last < cooldownNanos) {
            return false
        }

        while (peaks.isNotEmpty() && timestampNanos - peaks.first() > windowNanos) {
            peaks.removeFirst()
        }

        if (!armed) {
            if (g < sensitivity.thresholdG * rearmFraction) armed = true
            return false
        }

        if (g >= sensitivity.thresholdG) {
            armed = false
            val previous = peaks.lastOrNull()
            if (previous == null || timestampNanos - previous >= minPeakGapNanos) {
                peaks.addLast(timestampNanos)
            }
            if (peaks.size >= peaksRequired) {
                peaks.clear()
                lastShakeNanos = timestampNanos
                return true
            }
        }
        return false
    }

    /** Forgets strokes in progress, for example while the pocket guard is covering the sensor. */
    fun reset() {
        peaks.clear()
        armed = true
    }

    companion object {
        const val STANDARD_GRAVITY = 9.80665f
    }
}
