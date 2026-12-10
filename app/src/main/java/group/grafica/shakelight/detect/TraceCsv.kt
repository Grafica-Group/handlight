package group.grafica.shakelight.detect

import java.util.Locale

/** One accelerometer sample: the sensor's timestamp in ns and the three axes in m/s². */
data class TraceSample(val tNanos: Long, val x: Double, val y: Double, val z: Double)

/**
 * The trace format written by the app's test-trace recorder and read by the tests and by
 * tools/strike_detector.py: lines starting with '#' are comments, then the [HEADER] line, then one
 * sample per line, «t_ns,x,y,z» with four decimals. Commission 2403.
 */
object TraceCsv {
    const val HEADER = "t_ns,x_ms2,y_ms2,z_ms2"

    fun format(samples: List<TraceSample>, comments: List<String> = emptyList()): String = buildString {
        comments.forEach { append("# ").append(it.replace('\n', ' ')).append('\n') }
        append(HEADER).append('\n')
        samples.forEach {
            append(it.tNanos).append(',')
                .append(String.format(Locale.ROOT, "%.4f,%.4f,%.4f", it.x, it.y, it.z)).append('\n')
        }
    }

    fun parse(text: String): List<TraceSample> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && it != HEADER }
        .map { line ->
            val p = line.split(',')
            require(p.size == 4) { "a trace line needs 4 fields: $line" }
            TraceSample(p[0].toLong(), p[1].toDouble(), p[2].toDouble(), p[3].toDouble())
        }
        .toList()
}
