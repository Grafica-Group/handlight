package group.grafica.shakelight.shakelog

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * One row of the on-phone shake log (Commission 2440). [kind] is [FIRE], a double strike the detector accepted,
 * or [REFUSED], a pair of strikes it judged and turned down; [peakG] is the higher of the pair's two strike
 * peaks; [toggled] is true only when the system's torch callback reported the new state within a second of the
 * request, so a request the camera service ignored reads false; [torchOn] is the state asked for (fires only);
 * [reason] says why a pair was refused, or why a fire did not toggle; [notAShake] is the user's mark from the
 * notification.
 */
data class ShakeLogEntry(
    val timeMillis: Long,
    val kind: String,
    val peakG: Double,
    val thresholdG: Double,
    val toggled: Boolean,
    val torchOn: Boolean?,
    val reason: String,
    val notAShake: Boolean = false,
) {
    companion object {
        const val FIRE = "fire"
        const val REFUSED = "refused"
    }
}

/**
 * The log's file format and its rules. Pure Kotlin, tested on the JVM. The file stays in the app's private
 * storage, which the backup rules leave out, and leaves the phone only through the user's own «Export as CSV».
 */
object ShakeLog {
    const val HEADER = "time_local,time_ms,kind,peak_g,threshold_g,toggled,torch,reason,not_a_shake"

    /** The log keeps the newest [MAX_ENTRIES]; at about 80 bytes a row that is under half a megabyte. */
    const val MAX_ENTRIES = 5_000

    fun line(e: ShakeLogEntry, zone: TimeZone = TimeZone.getDefault()): String {
        val time = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.ROOT).apply { timeZone = zone }.format(Date(e.timeMillis))
        val torch = when (e.torchOn) {
            true -> "on"
            false -> "off"
            null -> ""
        }
        val reason = e.reason.replace(',', ';').replace('\n', ' ')
        return listOf(
            time, e.timeMillis.toString(), e.kind, fmt(e.peakG), fmt(e.thresholdG),
            e.toggled.toString(), torch, reason, e.notAShake.toString(),
        ).joinToString(",")
    }

    fun format(entries: List<ShakeLogEntry>, zone: TimeZone = TimeZone.getDefault()): String = buildString {
        append(HEADER).append('\n')
        entries.forEach { append(line(it, zone)).append('\n') }
    }

    fun parse(text: String): List<ShakeLogEntry> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != HEADER }
        .mapNotNull { row ->
            val p = row.split(',')
            if (p.size != 9) return@mapNotNull null
            ShakeLogEntry(
                timeMillis = p[1].toLongOrNull() ?: return@mapNotNull null,
                kind = p[2],
                peakG = p[3].toDoubleOrNull() ?: 0.0,
                thresholdG = p[4].toDoubleOrNull() ?: 0.0,
                toggled = p[5] == "true",
                torchOn = when (p[6]) {
                    "on" -> true
                    "off" -> false
                    else -> null
                },
                reason = p[7],
                notAShake = p[8] == "true",
            )
        }
        .toList()

    /** The entries with [entry] added, the oldest dropped beyond [MAX_ENTRIES]. */
    fun append(entries: List<ShakeLogEntry>, entry: ShakeLogEntry, max: Int = MAX_ENTRIES): List<ShakeLogEntry> {
        val all = entries + entry
        return if (all.size > max) all.subList(all.size - max, all.size) else all
    }

    /** The index of the last fire not yet marked, which «Not a shake» marks; -1 when there is none. */
    fun lastUnmarkedFire(entries: List<ShakeLogEntry>): Int =
        entries.indexOfLast { it.kind == ShakeLogEntry.FIRE && !it.notAShake }

    /** The entries with the last unmarked fire marked «not a shake»; unchanged when there is none. */
    fun markNotAShake(entries: List<ShakeLogEntry>): List<ShakeLogEntry> {
        val i = lastUnmarkedFire(entries)
        if (i < 0) return entries
        return entries.toMutableList().also { it[i] = it[i].copy(notAShake = true) }
    }

    data class Summary(val fires: Int, val toggled: Int, val notAShake: Int, val refused: Int)

    fun summary(entries: List<ShakeLogEntry>) = Summary(
        fires = entries.count { it.kind == ShakeLogEntry.FIRE },
        toggled = entries.count { it.kind == ShakeLogEntry.FIRE && it.toggled },
        notAShake = entries.count { it.notAShake },
        refused = entries.count { it.kind == ShakeLogEntry.REFUSED },
    )

    private fun fmt(v: Double) = String.format(Locale.ROOT, "%.2f", v)
}
