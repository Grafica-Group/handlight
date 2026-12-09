package group.grafica.shakelight.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PocketGuardTest {
    @Test
    fun binarySensorReadsZeroAsNearAndMaxRangeAsFar() {
        assertTrue(PocketGuard.isNear(0f, 5f))
        assertFalse(PocketGuard.isNear(5f, 5f))
    }

    @Test
    fun centimetreSensorUsesFiveCentimetres() {
        assertTrue(PocketGuard.isNear(3f, 10f))
        assertFalse(PocketGuard.isNear(8f, 10f))
    }

    @Test
    fun smallMaxRangeIsTheLimit() {
        assertTrue(PocketGuard.isNear(0f, 1f))
        assertFalse(PocketGuard.isNear(1f, 1f))
    }

    @Test
    fun badReadingsAreNotNear() {
        assertFalse(PocketGuard.isNear(Float.NaN, 5f))
        assertTrue(PocketGuard.isNear(0f, 0f))
        assertFalse(PocketGuard.isNear(6f, 0f))
    }

    @Test
    fun noReadingBlocksNothing() {
        val guard = PocketGuard()
        assertEquals(PocketGuard.Trust.UNKNOWN, guard.trust)
        assertFalse(guard.blocking)
    }

    /** The Honor VNE-LX3 case of Commission 2379: 0.00 in every event, screen uncovered. */
    @Test
    fun aSensorStuckAtNearIsDistrustedAndBlocksNothing() {
        val guard = PocketGuard()
        assertTrue(guard.onReading(0f, 5f))
        assertEquals(PocketGuard.Trust.DISTRUSTED, guard.trust)
        repeat(20) { guard.onReading(0f, 5f) }
        assertTrue(guard.near)
        assertFalse(guard.blocking)
    }

    @Test
    fun aSensorThatStartsFarBlocksWhileNear() {
        val guard = PocketGuard()
        assertTrue(guard.onReading(5f, 5f))
        assertEquals(PocketGuard.Trust.TRUSTED, guard.trust)
        assertFalse(guard.blocking)
        assertFalse(guard.onReading(0f, 5f))
        assertTrue(guard.blocking)
        guard.onReading(5f, 5f)
        assertFalse(guard.blocking)
    }

    @Test
    fun oneFarGlitchDoesNotRearmADistrustedSensor() {
        val guard = PocketGuard()
        guard.onReading(0f, 5f)
        guard.onReading(5f, 5f)
        guard.onReading(0f, 5f)
        assertEquals(PocketGuard.Trust.DISTRUSTED, guard.trust)
        assertFalse(guard.blocking)
    }

    @Test
    fun restartDecidesTrustAgain() {
        val guard = PocketGuard()
        guard.onReading(0f, 5f)
        guard.restart()
        assertEquals(PocketGuard.Trust.UNKNOWN, guard.trust)
        assertFalse(guard.near)
        guard.onReading(5f, 5f)
        guard.onReading(0f, 5f)
        assertTrue(guard.blocking)
    }
}
