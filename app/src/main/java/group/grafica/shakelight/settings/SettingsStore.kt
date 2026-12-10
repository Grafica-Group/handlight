package group.grafica.shakelight.settings

import android.content.Context
import android.content.SharedPreferences
import group.grafica.shakelight.detect.ShakeDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The user's settings. [thresholdG] is the detector's threshold: the default until the user calibrates,
 * then the calibrated one. [calibrationOffered] is true once the first-run calibration was done or
 * skipped, so it is offered once. [calibratedPeaksG] are the two strike peaks the calibration read.
 */
data class Settings(
    val thresholdG: Double = ShakeDetector.DEFAULT_THRESHOLD_G,
    val calibrated: Boolean = false,
    val calibrationOffered: Boolean = false,
    val calibratedPeaksG: Pair<Double, Double>? = null,
    val pocketGuard: Boolean = true,
)

/** The settings in SharedPreferences, observed by both the screens and the service. */
class SettingsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state: MutableStateFlow<Settings>
    val settings: StateFlow<Settings>

    /** True while the calibration screen listens, so the service does not toggle the torch on its strikes. */
    val calibrating = MutableStateFlow(false)

    // Held in a field: SharedPreferences keeps listeners weakly.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> state.value = read() }

    init {
        // v0.1.0 to v0.1.3 kept a sensitivity step; the calibrated threshold replaces it (Commission 2403).
        if (prefs.contains(KEY_OLD_SENSITIVITY)) prefs.edit().remove(KEY_OLD_SENSITIVITY).apply()
        state = MutableStateFlow(read())
        settings = state.asStateFlow()
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    private fun read(): Settings {
        val calibrated = prefs.contains(KEY_THRESHOLD)
        val high = prefs.getFloat(KEY_PEAK_HIGH, 0f)
        val low = prefs.getFloat(KEY_PEAK_LOW, 0f)
        return Settings(
            thresholdG = if (calibrated) prefs.getFloat(KEY_THRESHOLD, 0f).toDouble() else ShakeDetector.DEFAULT_THRESHOLD_G,
            calibrated = calibrated,
            calibrationOffered = prefs.getBoolean(KEY_OFFERED, false),
            calibratedPeaksG = if (calibrated && high > 0f) high.toDouble() to low.toDouble() else null,
            pocketGuard = prefs.getBoolean(KEY_POCKET_GUARD, true),
        )
    }

    fun saveCalibration(thresholdG: Double, peaksG: Pair<Double, Double>) = prefs.edit().putFloat(KEY_THRESHOLD, thresholdG.toFloat()).putFloat(KEY_PEAK_HIGH, peaksG.first.toFloat()).putFloat(KEY_PEAK_LOW, peaksG.second.toFloat()).putBoolean(KEY_OFFERED, true).apply()

    /** «Skip»: keeps the default threshold and does not offer calibration again at start. */
    fun skipCalibration() = prefs.edit().putBoolean(KEY_OFFERED, true).apply()

    fun setPocketGuard(value: Boolean) = prefs.edit().putBoolean(KEY_POCKET_GUARD, value).apply()

    companion object {
        private const val KEY_OLD_SENSITIVITY = "sensitivity"
        private const val KEY_THRESHOLD = "threshold_g"
        private const val KEY_PEAK_HIGH = "calibration_peak_high_g"
        private const val KEY_PEAK_LOW = "calibration_peak_low_g"
        private const val KEY_OFFERED = "calibration_offered"
        private const val KEY_POCKET_GUARD = "pocket_guard"

        @Volatile private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore =
            instance ?: synchronized(this) {
                instance ?: SettingsStore(context.applicationContext).also { instance = it }
            }
    }
}
