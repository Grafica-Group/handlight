package group.grafica.shakelight.detect

import kotlin.math.min

/**
 * Reads the proximity sensor and decides whether shakes are blocked, as in a pocket or a bag.
 *
 * Many phones report only two values, 0 for near and the sensor's maximum range for far; others
 * report centimetres. Anything under [NEAR_CM], or under the maximum range when that is smaller, is
 * near ([isNear]).
 *
 * Trust: some sensors never report far. An Honor VNE-LX3 (MTK proximity) reported 0.00 in every
 * event while the phone lay face up with the screen in use (Commission 2347's sensorservice dump),
 * so v0.1.1 read it as covered and discarded every shake (Commission 2379). The proximity listener
 * is only ever registered while detection is started or a setting is changed, both from the
 * visible screen, so the phone is in a hand and uncovered at that moment. Hence the first reading
 * after each registration decides: far, and the sensor is [Trust.TRUSTED] and blocks shakes while
 * it reads near; near, and it is [Trust.DISTRUSTED] until the next registration and blocks nothing.
 * A later far on a distrusted sensor does not re-arm it, so one glitch cannot bring back a stuck
 * guard.
 */
class PocketGuard {
    enum class Trust { UNKNOWN, TRUSTED, DISTRUSTED }

    var trust: Trust = Trust.UNKNOWN
        private set
    var near: Boolean = false
        private set

    /** True when shakes must be discarded: a trusted sensor reading near. */
    val blocking: Boolean get() = trust == Trust.TRUSTED && near

    /** Call when the listener is (re)registered: the next reading decides trust again. */
    fun restart() {
        trust = Trust.UNKNOWN
        near = false
    }

    /** Feeds one proximity reading. Returns true when it decided trust (the first after [restart]). */
    fun onReading(distanceCm: Float, maxRangeCm: Float): Boolean {
        near = isNear(distanceCm, maxRangeCm)
        if (trust != Trust.UNKNOWN) return false
        trust = if (near) Trust.DISTRUSTED else Trust.TRUSTED
        return true
    }

    companion object {
        const val NEAR_CM = 5f

        fun isNear(distanceCm: Float, maxRangeCm: Float): Boolean {
            if (distanceCm.isNaN()) return false
            val limit = if (maxRangeCm > 0f) min(maxRangeCm, NEAR_CM) else NEAR_CM
            return distanceCm < limit
        }
    }
}
