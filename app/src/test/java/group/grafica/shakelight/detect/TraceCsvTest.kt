package group.grafica.shakelight.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The recorder writes with TraceCsv.format; the tests and tools/strike_detector.py read the same text. */
class TraceCsvTest {

    @Test
    fun whatTheRecorderWritesReadsBackAndStillFires() {
        val original = Traces.load("two-strikes")
        val text = TraceCsv.format(original, listOf("recorded by a test", "a second\nline"))
        val lines = text.lines()
        assertEquals("# recorded by a test", lines[0])
        assertEquals("# a second line", lines[1])
        assertEquals(TraceCsv.HEADER, lines[2])
        val back = TraceCsv.parse(text)
        assertEquals(original, back)
        val d = ShakeDetector()
        assertEquals(1, back.count { d.onSample(it.tNanos, it.x, it.y, it.z) })
    }

    @Test
    fun theAppsOwnRecordingFromTheEmulatorReplaysAsOneDoubleStrike() {
        // Written by the app's recorder in CI run 48624490854 (two injected 3.0 g strikes), kept byte for byte.
        val t = Traces.load("emulator-recorder")
        assertEquals(498, t.size)
        val d = ShakeDetector()
        assertEquals(1, t.count { d.onSample(it.tNanos, it.x, it.y, it.z) })
    }

    @Test
    fun aMalformedLineIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { TraceCsv.parse("${TraceCsv.HEADER}\n1,2,3\n") }
    }
}
