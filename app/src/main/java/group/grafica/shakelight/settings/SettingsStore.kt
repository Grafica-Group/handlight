package group.grafica.shakelight.settings

import android.content.Context
import android.content.SharedPreferences
import group.grafica.shakelight.detect.Sensitivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Settings(
    val sensitivity: Sensitivity = Sensitivity.DEFAULT,
    val pocketGuard: Boolean = true,
)

/** The two user settings, in SharedPreferences, observed by both the screen and the service. */
class SettingsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<Settings> = state.asStateFlow()

    // Held in a field: SharedPreferences keeps listeners weakly.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> state.value = read() }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    private fun read() = Settings(
        sensitivity = Sensitivity.fromName(prefs.getString(KEY_SENSITIVITY, null)),
        pocketGuard = prefs.getBoolean(KEY_POCKET_GUARD, true),
    )

    fun setSensitivity(value: Sensitivity) = prefs.edit().putString(KEY_SENSITIVITY, value.name).apply()

    fun setPocketGuard(value: Boolean) = prefs.edit().putBoolean(KEY_POCKET_GUARD, value).apply()

    companion object {
        private const val KEY_SENSITIVITY = "sensitivity"
        private const val KEY_POCKET_GUARD = "pocket_guard"

        @Volatile private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore =
            instance ?: synchronized(this) {
                instance ?: SettingsStore(context.applicationContext).also { instance = it }
            }
    }
}
