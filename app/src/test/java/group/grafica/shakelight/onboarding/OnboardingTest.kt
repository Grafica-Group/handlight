package group.grafica.shakelight.onboarding

import group.grafica.shakelight.onboarding.Onboarding.State
import group.grafica.shakelight.onboarding.Onboarding.Step
import org.junit.Assert.assertEquals
import org.junit.Test

/** The one-button walk (Commission 2440), played as a user answering each system dialog. */
class OnboardingTest {

    /** Plays the walk to its end: each step's dialog answered with [grant]. Returns the steps it asked, in order. */
    private fun walk(sdk: Int, grant: Boolean, notificationsGranted: Boolean = false, batteryExempt: Boolean = false): List<Step> {
        var s = State(sdk, notificationsGranted, false, batteryExempt, false)
        val asked = ArrayList<Step>()
        repeat(5) {
            val step = Onboarding.next(s)
            asked.add(step)
            s = when (step) {
                Step.NOTIFICATIONS -> s.copy(notificationsAsked = true, notificationsGranted = grant)
                Step.BATTERY -> s.copy(batteryAsked = true, batteryExempt = grant)
                Step.START -> return asked
            }
        }
        error("the walk did not end in five steps: $asked")
    }

    @Test
    fun android13AndLaterAsksNotificationsThenBatteryThenStarts() {
        assertEquals(listOf(Step.NOTIFICATIONS, Step.BATTERY, Step.START), walk(35, grant = true))
        assertEquals(listOf(Step.NOTIFICATIONS, Step.BATTERY, Step.START), walk(33, grant = true))
    }

    @Test
    fun beforeAndroid13ThereIsNoNotificationsStep() {
        // The red for the API gate: the same walk at 33 asks for notifications (above); at 32 and 26 it must not.
        assertEquals(listOf(Step.BATTERY, Step.START), walk(32, grant = true))
        assertEquals(listOf(Step.BATTERY, Step.START), walk(26, grant = true))
    }

    @Test
    fun refusingEverythingStillStartsAndAsksEachThingOnce() {
        assertEquals(listOf(Step.NOTIFICATIONS, Step.BATTERY, Step.START), walk(35, grant = false))
    }

    @Test
    fun whatIsAlreadyGrantedIsNotAskedAgain() {
        assertEquals(listOf(Step.START), walk(35, grant = true, notificationsGranted = true, batteryExempt = true))
        assertEquals(listOf(Step.BATTERY, Step.START), walk(35, grant = true, notificationsGranted = true))
    }
}
