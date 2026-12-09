package group.grafica.shakelight.detect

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
}
