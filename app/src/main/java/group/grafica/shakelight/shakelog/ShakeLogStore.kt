package group.grafica.shakelight.shakelog

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * The shake log in the app's private files, `files/shake-log.csv` (Commission 2440). The backup rules include
 * only `settings.xml`, so the file never goes to a cloud backup or a device transfer; the app has no internet
 * permission; it leaves the phone only when the user exports it.
 */
class ShakeLogStore private constructor(context: Context) {
    val file = File(context.filesDir, FILE_NAME)
    private val state = MutableStateFlow(read())
    val entries: StateFlow<List<ShakeLogEntry>> = state.asStateFlow()

    private fun read(): List<ShakeLogEntry> = if (file.exists()) ShakeLog.parse(file.readText()) else emptyList()

    @Synchronized
    fun add(entry: ShakeLogEntry) {
        val next = ShakeLog.append(state.value, entry)
        if (next.size == state.value.size + 1 && file.exists()) {
            file.appendText(ShakeLog.line(entry) + "\n")
        } else {
            file.writeText(ShakeLog.format(next))
        }
        state.value = next
    }

    /** Marks the last fire «not a shake»; returns the fire it marked, or null when there was none. */
    @Synchronized
    fun markNotAShake(): ShakeLogEntry? {
        val i = ShakeLog.lastUnmarkedFire(state.value)
        if (i < 0) return null
        val next = ShakeLog.markNotAShake(state.value)
        file.writeText(ShakeLog.format(next))
        state.value = next
        return next[i]
    }

    fun csv(): String = ShakeLog.format(state.value)

    companion object {
        const val FILE_NAME = "shake-log.csv"

        @Volatile private var instance: ShakeLogStore? = null

        fun get(context: Context): ShakeLogStore =
            instance ?: synchronized(this) {
                instance ?: ShakeLogStore(context.applicationContext).also { instance = it }
            }
    }
}
