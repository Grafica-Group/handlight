package group.grafica.shakelight.detect

import org.junit.Assert.assertEquals
import org.junit.Test

class SamplingPolicyTest {
    @Test
    fun healthyBatteryIsNormal() = assertEquals(SamplingMode.NORMAL, SamplingPolicy.choose(false, 80, false))

    @Test
    fun batterySaverSlowsSampling() = assertEquals(SamplingMode.SAVER, SamplingPolicy.choose(true, 80, false))

    @Test
    fun lowBatterySlowsSampling() = assertEquals(SamplingMode.SAVER, SamplingPolicy.choose(false, 15, false))

    @Test
    fun criticalBatteryStops() = assertEquals(SamplingMode.STOP, SamplingPolicy.choose(false, 5, false))

    @Test
    fun chargingIgnoresTheBatteryLevel() = assertEquals(SamplingMode.NORMAL, SamplingPolicy.choose(false, 3, true))

    @Test
    fun unknownLevelIsNormal() = assertEquals(SamplingMode.NORMAL, SamplingPolicy.choose(false, -1, false))

    @Test
    fun saverIsSlowerThanNormal() {
        assertEquals(50, 1_000_000 / SamplingMode.NORMAL.periodMicros)
        assertEquals(25, 1_000_000 / SamplingMode.SAVER.periodMicros)
    }
}
