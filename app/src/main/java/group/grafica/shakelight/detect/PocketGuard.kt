package group.grafica.shakelight.detect

import kotlin.math.min

/**
 * Reads the proximity sensor. Many phones report only two values, 0 for near and the sensor's
 * maximum range for far; others report centimetres. Anything under [NEAR_CM], or under the maximum
 * range when that is smaller, is near.
 */
object PocketGuard {
    const val NEAR_CM = 5f

    fun isNear(distanceCm: Float, maxRangeCm: Float): Boolean {
        if (distanceCm.isNaN()) return false
        val limit = if (maxRangeCm > 0f) min(maxRangeCm, NEAR_CM) else NEAR_CM
        return distanceCm < limit
    }
}
