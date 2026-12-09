package group.grafica.shakelight.detect

/**
 * Battery-aware sampling. Normal: 50 Hz. Saver, when Battery Saver is on or the battery is at or
 * below [LOW_PERCENT] and not charging: 25 Hz, the lowest rate that still caught a shake's strokes in simulation. Stop,
 * at or below [CRITICAL_PERCENT] and not charging: the service stops itself.
 */
enum class SamplingMode(val periodMicros: Int) {
    NORMAL(20_000),
    SAVER(40_000),
    STOP(0),
}

object SamplingPolicy {
    const val LOW_PERCENT = 15
    const val CRITICAL_PERCENT = 5

    fun choose(powerSaveMode: Boolean, batteryPercent: Int, charging: Boolean): SamplingMode = when {
        !charging && batteryPercent in 0..CRITICAL_PERCENT -> SamplingMode.STOP
        powerSaveMode -> SamplingMode.SAVER
        !charging && batteryPercent in 0..LOW_PERCENT -> SamplingMode.SAVER
        else -> SamplingMode.NORMAL
    }
}
