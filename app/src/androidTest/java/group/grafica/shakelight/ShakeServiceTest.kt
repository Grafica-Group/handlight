package group.grafica.shakelight

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import group.grafica.shakelight.service.ShakeService
import group.grafica.shakelight.settings.SettingsStore
import group.grafica.shakelight.shakelog.ShakeLog
import group.grafica.shakelight.shakelog.ShakeLogEntry
import group.grafica.shakelight.shakelog.ShakeLogStore
import group.grafica.shakelight.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Starts the real foreground service on the emulator, with the app in the foreground as a user
 * would have it, and checks that it runs and that both stop paths end it.
 */
@RunWith(AndroidJUnit4::class)
class ShakeServiceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    // POST_NOTIFICATIONS exists from API 33; below it there is nothing to grant (the matrix runs API 26 and 30).
    @Before
    fun grantNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun waitFor(expected: Boolean, timeoutMs: Long = 5_000): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (ShakeService.running.value == expected) return true
            Thread.sleep(50)
        }
        return ShakeService.running.value == expected
    }

    @Test
    fun startsInTheForegroundAndStopsFromTheApp() {
        ActivityScenario.launch(MainActivity::class.java).use {
            ShakeService.start(context)
            assertTrue("service did not start", waitFor(true))
            assertTrue("start did not record that detection is wanted", SettingsStore.get(context).settings.value.detectionWanted)
            ShakeService.stop(context)
            assertTrue("service did not stop", waitFor(false))
            assertFalse("stop left detection wanted", SettingsStore.get(context).settings.value.detectionWanted)
        }
    }

    @Test
    fun notAShakeMarksTheLastFireInTheLog() {
        val log = ShakeLogStore.get(context)
        val t = System.currentTimeMillis()
        log.add(ShakeLogEntry(t, ShakeLogEntry.FIRE, 3.0, 2.0, false, true, "no flash"))
        ActivityScenario.launch(MainActivity::class.java).use {
            ShakeService.start(context)
            assertTrue(waitFor(true))
            context.startService(Intent(context, ShakeService::class.java).setAction(ShakeService.ACTION_NOT_A_SHAKE))
            val end = System.currentTimeMillis() + 5_000
            while (System.currentTimeMillis() < end && !log.entries.value.last().notAShake) Thread.sleep(50)
            val last = log.entries.value.last()
            assertEquals(t, last.timeMillis)
            assertTrue("«Not a shake» did not mark the fire", last.notAShake)
            // The file on disk says the same, so the mark survives the process.
            assertTrue(ShakeLog.parse(log.file.readText()).last().notAShake)
            ShakeService.stop(context)
            assertTrue(waitFor(false))
        }
    }

    @Test
    fun theNotificationsStopActionEndsIt() {
        ActivityScenario.launch(MainActivity::class.java).use {
            ShakeService.start(context)
            assertTrue(waitFor(true))
            context.startService(Intent(context, ShakeService::class.java).setAction(ShakeService.ACTION_STOP))
            assertTrue("stop action did not stop it", waitFor(false))
            assertFalse(ShakeService.running.value)
        }
    }
}
