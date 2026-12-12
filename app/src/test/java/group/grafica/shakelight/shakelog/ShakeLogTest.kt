package group.grafica.shakelight.shakelog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.TimeZone

/** The on-phone shake log (Commission 2440): its CSV, its cap, the «not a shake» mark, and that backups leave it out. */
class ShakeLogTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val honduras = TimeZone.getTimeZone("America/Tegucigalpa")

    private fun fire(t: Long, peak: Double = 3.1, toggled: Boolean = true, on: Boolean = true) =
        ShakeLogEntry(t, ShakeLogEntry.FIRE, peak, 2.1, toggled, on, "")

    private fun refused(t: Long) =
        ShakeLogEntry(t, ShakeLogEntry.REFUSED, 2.6, 2.1, false, null, "not quiet after: 1.70 g")

    @Test
    fun aRowCarriesTimePeakAndWhetherItToggled() {
        // 2026-12-12 21:30:00.250 UTC is 15:30:00.250 in Honduras (UTC-6).
        val t = 1_797_111_000_250L
        assertEquals("2026-12-12T21:30:00.250+0000,$t,fire,3.10,2.10,true,on,,false", ShakeLog.line(fire(t), utc))
        assertEquals("2026-12-12T15:30:00.250-0600,$t,fire,3.10,2.10,true,on,,false", ShakeLog.line(fire(t), honduras))
    }

    @Test
    fun theCsvReadsBackAsWritten() {
        val entries = listOf(fire(1_000), refused(2_000), fire(3_000, toggled = false, on = false).copy(reason = "no flash"))
        val text = ShakeLog.format(entries, utc)
        assertTrue(text.startsWith(ShakeLog.HEADER + "\n"))
        assertEquals(entries, ShakeLog.parse(text))
    }

    @Test
    fun aCommaInAReasonDoesNotBreakTheRow() {
        val e = refused(1).copy(reason = "a, b")
        val back = ShakeLog.parse(ShakeLog.format(listOf(e), utc)).single()
        assertEquals("a; b", back.reason)
        // The red: the raw reason would have split the row into ten fields, and the parser drops such a row.
        val raw = ShakeLog.line(e, utc).replace("a; b", "a, b")
        assertEquals(0, ShakeLog.parse(ShakeLog.HEADER + "\n" + raw).size)
    }

    @Test
    fun notAShakeMarksTheLastFireOnlyOnce() {
        val log = listOf(fire(1), fire(2), refused(3))
        val once = ShakeLog.markNotAShake(log)
        assertEquals(listOf(false, true, false), once.map { it.notAShake })
        val twice = ShakeLog.markNotAShake(once)
        assertEquals(listOf(true, true, false), twice.map { it.notAShake })
        assertEquals(twice, ShakeLog.markNotAShake(twice))
        assertEquals(-1, ShakeLog.lastUnmarkedFire(twice))
        val s = ShakeLog.summary(twice)
        assertEquals(ShakeLog.Summary(fires = 2, toggled = 2, notAShake = 2, refused = 1), s)
    }

    @Test
    fun theLogKeepsTheNewestRowsUpToItsCap() {
        var log = emptyList<ShakeLogEntry>()
        for (t in 1L..7L) log = ShakeLog.append(log, fire(t), max = 5)
        assertEquals(listOf(3L, 4L, 5L, 6L, 7L), log.map { it.timeMillis })
    }

    /** True when a backup rules file would carry anything from the app's files directory, where the log lives. */
    private fun backsUpFiles(xml: String): Boolean =
        Regex("""<include\s+domain="(file|root)"""").containsMatchIn(xml) ||
            !Regex("""<include\s""").containsMatchIn(xml) && Regex("""<(cloud-backup|device-transfer|full-backup-content)""").containsMatchIn(xml)

    @Test
    fun backupsLeaveTheLogOnThePhone() {
        // Unit tests run in the app module's directory.
        for (name in listOf("backup_rules.xml", "data_extraction_rules.xml")) {
            val xml = File("src/main/res/xml/$name").readText()
            assertFalse("$name would carry files/ off the phone", backsUpFiles(xml))
        }
        // The reds: a rule that includes files/, and a section with no include list, which backs up everything.
        assertTrue(backsUpFiles("""<full-backup-content><include domain="file" path="shake-log.csv" /></full-backup-content>"""))
        assertTrue(backsUpFiles("""<data-extraction-rules><cloud-backup /></data-extraction-rules>"""))
        assertNotEquals(0, File("src/main/res/xml/data_extraction_rules.xml").length())
    }
}
