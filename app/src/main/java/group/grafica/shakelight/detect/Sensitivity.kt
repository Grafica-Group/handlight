package group.grafica.shakelight.detect

/**
 * How hard a shake must be. [thresholdG] is the acceleration magnitude, in multiples of
 * standard gravity, that counts as one stroke of a shake. A phone at rest reads 1 g.
 *
 * The names are what SharedPreferences stores, so they keep their meaning across versions.
 * VERY_HIGH (Commission 2383) is the floor: its re-arm level, 0.7 x 1.6 = 1.12 g, stays above the
 * rest band the Honor VNE-LX3 measured in C2379 (0.993 to 1.009 g). A lower threshold would re-arm
 * at or under 1 g, so strokes would stop counting. The default moved from MEDIUM to HIGH in 0.1.3.
 */
enum class Sensitivity(val thresholdG: Float) {
    LOW(3.2f),
    MEDIUM(2.6f),
    HIGH(2.0f),
    VERY_HIGH(1.6f);

    companion object {
        val DEFAULT = HIGH

        fun fromName(name: String?): Sensitivity = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
