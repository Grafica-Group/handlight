package group.grafica.shakelight

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import group.grafica.shakelight.service.ShakeService
import group.grafica.shakelight.ui.MainActivity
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
            ShakeService.stop(context)
            assertTrue("service did not stop", waitFor(false))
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
