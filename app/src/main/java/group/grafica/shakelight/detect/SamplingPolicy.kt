package group.grafica.shakelight.detect

/**
 * Battery-aware sampling. Normal: 50 Hz. Saver, when Battery Saver is on or the battery is at or
 * below [LOW_PERCENT] and not charging: 25 Hz. Stop, at or below [CRITICAL_PERCENT] and not charging: the
 * service stops itself.
 *
 * The double strike (Commission 2403) costs at 25 Hz: tools/simulate_detector.py catches 99 % of random
 * modelled double strikes at 50 Hz and 89 % at 25 Hz, because a 60 ms strike is one or two samples there.
 * The saver applies only under Battery Saver or a low battery, so the loss is accepted, and recorded.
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
