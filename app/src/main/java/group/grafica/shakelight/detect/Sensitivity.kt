package group.grafica.shakelight.detect

/**
 * How hard a shake must be. [thresholdG] is the acceleration magnitude, in multiples of
 * standard gravity, that counts as one stroke of a shake. A phone at rest reads 1 g.
 */
enum class Sensitivity(val thresholdG: Float) {
    LOW(3.2f),
    MEDIUM(2.6f),
    HIGH(2.0f);

    companion object {
        val DEFAULT = MEDIUM

        fun fromName(name: String?): Sensitivity = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
