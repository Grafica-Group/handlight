package group.grafica.shakelight.detect

/** Loads a trace from src/test/resources/traces/, written by tools/make_traces.py or the app's recorder. */
object Traces {
    fun load(name: String): List<TraceSample> {
        val stream = Traces::class.java.getResourceAsStream("/traces/$name.csv")
            ?: error("no trace /traces/$name.csv in the test resources")
        return stream.bufferedReader().use { TraceCsv.parse(it.readText()) }
    }
}
