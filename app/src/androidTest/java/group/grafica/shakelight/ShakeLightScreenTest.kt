package group.grafica.shakelight

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import group.grafica.shakelight.ui.AboutScreen
import group.grafica.shakelight.ui.AboutState
import group.grafica.shakelight.ui.CalibrationScreen
import group.grafica.shakelight.ui.CalibrationState
import group.grafica.shakelight.ui.ExportState
import group.grafica.shakelight.ui.OnboardingScreen
import group.grafica.shakelight.ui.ShakeLogScreen
import group.grafica.shakelight.shakelog.ShakeLogEntry
import group.grafica.shakelight.ui.Licence
import group.grafica.shakelight.ui.ScreenState
import group.grafica.shakelight.ui.ShakeLightScreen
import group.grafica.shakelight.ui.TraceState
import group.grafica.shakelight.ui.theme.ShakeLightTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShakeLightScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private class Calls {
        var calibrate = 0
        var about = 0
    }

    private fun show(initial: ScreenState = ScreenState(), calls: Calls = Calls()): () -> ScreenState {
        var state by mutableStateOf(initial)
        rule.setContent {
            ShakeLightTheme {
                ShakeLightScreen(
                    state = state,
                    onToggleDetection = { state = state.copy(detecting = !state.detecting) },
                    onToggleTorch = { state = state.copy(torchOn = !state.torchOn) },
                    onCalibrate = { calls.calibrate++ },
                    onAbout = { calls.about++ },
                    onPocketGuard = { state = state.copy(pocketGuard = it) },
                )
            }
        }
        return { state }
    }

    private fun showCalibration(state: CalibrationState) = rule.setContent {
        ShakeLightTheme { CalibrationScreen(state, {}, {}, {}) }
    }

    private val licences = listOf(Licence("Android Jetpack (AndroidX)", "Apache License 2.0"))

    private fun showAbout(state: AboutState = AboutState("0.1.4", 5, licences)) = rule.setContent {
        ShakeLightTheme { AboutScreen(state, {}, {}, {}, {}, {}) }
    }

    /** Every clickable node's size in dp, smallest side first. */
    private fun clickableSizes(): List<Pair<String, Dp>> = with(rule.density) {
        rule.onAllNodes(hasClickAction(), useUnmergedTree = false).fetchSemanticsNodes().map { node ->
            val label = node.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: node.toString()
            label to minOf(node.size.width, node.size.height).toDp()
        }
    }

    private fun assertTargetsAtLeast48dp(min: Int) {
        val sizes = clickableSizes()
        assertTrue("found only ${sizes.size} targets", sizes.size >= min)
        sizes.forEach { (label, side) -> assertTrue("$label is $side", side >= 48.dp) }
    }

    @Test
    fun titleIsAHeadingForTalkBack() {
        show()
        rule.onNode(hasText("Handlight") and isHeading).assertExists()
    }

    @Test
    fun everyTargetIsAtLeast48dp() {
        show()
        assertTargetsAtLeast48dp(5)
    }

    @Test
    fun theSizeCheckCatchesASmallTarget() {
        // Negative control for the 48 dp checks: a 30 dp target must be reported.
        rule.setContent { Box(Modifier.size(30.dp).clickable {}) }
        val sizes = clickableSizes()
        assertEquals(1, sizes.size)
        assertTrue(sizes.single().second < 48.dp)
    }

    @Test
    fun detectionIsOneSwitchAndStatusFollows() {
        val state = show()
        rule.onNodeWithText("Shake detection is off").assertExists()
        rule.onNode(hasText("Shake detection") and hasClickAction()).assertIsOff().performClick()
        assertTrue(state().detecting)
        rule.onNode(hasText("Shake detection") and hasClickAction()).assertIsOn()
        rule.onNodeWithText("Shake detection is on").assertExists()
        // The first launch's button is not on the main screen (C2440).
        assertEquals(0, rule.onAllNodesWithText("Start Handlight").fetchSemanticsNodes().size)
    }

    @Test
    fun theBatteryRowShowsOnlyWhenNotExempt() {
        var battery = 0
        rule.setContent {
            ShakeLightTheme {
                ShakeLightScreen(ScreenState(batteryExempt = false), {}, {}, {}, {}, {}, onBattery = { battery++ })
            }
        }
        rule.onNodeWithText("Let Handlight run in the background").performScrollTo().performClick()
        assertEquals(1, battery)
    }

    @Test
    fun theBatteryRowIsHiddenWhenExempt() {
        show(ScreenState(batteryExempt = true))
        assertEquals(0, rule.onAllNodesWithText("Let Handlight run in the background").fetchSemanticsNodes().size)
    }

    @Test
    fun theFirstLaunchIsOneButton() {
        var starts = 0
        rule.setContent { ShakeLightTheme { OnboardingScreen(onStart = { starts++ }) } }
        rule.onNode(hasText("Handlight") and isHeading).assertExists()
        rule.onNodeWithText("Start Handlight").performClick()
        assertEquals(1, starts)
        assertEquals(1, clickableSizes().size)
        assertTargetsAtLeast48dp(1)
    }

    @Test
    fun theShakeLogListsTheNewestFirstAndExports() {
        val entries = listOf(
            ShakeLogEntry(1_000_000L, ShakeLogEntry.FIRE, 3.12, 2.1, true, true, ""),
            ShakeLogEntry(2_000_000L, ShakeLogEntry.FIRE, 2.71, 2.1, true, false, "", notAShake = true),
        )
        var exports = 0
        rule.setContent { ShakeLightTheme { ShakeLogScreen(entries, ExportState.IDLE, { exports++ }, {}) } }
        rule.onNode(hasText("Shake log") and isHeading).assertExists()
        rule.onNodeWithText("Detections: 2. Of these, 2 changed the flashlight and 1 were marked «not a shake». Strike pairs turned down: 0.")
            .assertExists()
        val rows = rule.onAllNodes(hasText(" g · ", substring = true)).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].joinToString() }
        assertEquals(2, rows.size)
        assertTrue(rows[0], rows[0].contains("2.7 g · marked not a shake"))
        assertTrue(rows[1], rows[1].contains("3.1 g · flashlight on"))
        rule.onNodeWithText("Export as CSV").performClick()
        assertEquals(1, exports)
    }

    @Test
    fun theMainScreenSaysTheThresholdAndOpensCalibrationAndAbout() {
        val calls = Calls()
        show(ScreenState(thresholdG = 2.6, calibrated = true), calls)
        rule.onNodeWithText("Tuned to your strikes: reacts at 2.6 g").performScrollTo().assertExists()
        rule.onNodeWithText("Calibrate the shake").performScrollTo().performClick()
        rule.onNodeWithText("About Handlight").performScrollTo().performClick()
        assertEquals(1, calls.calibrate)
        assertEquals(1, calls.about)
        assertEquals(0, rule.onAllNodesWithText("Sensitivity").fetchSemanticsNodes().size)
    }

    @Test
    fun theDefaultThresholdIsNamedAsTheStandardSetting() {
        show()
        rule.onNodeWithText("Standard setting: reacts at 2.0 g").performScrollTo().assertExists()
    }

    @Test
    fun pocketGuardRowIsOneSwitch() {
        val state = show()
        rule.onNodeWithText("Pocket guard").performScrollTo()
        rule.onNode(hasText("Pocket guard") and hasClickAction()).assertIsOn().performClick()
        rule.onNode(hasText("Pocket guard") and hasClickAction()).assertIsOff()
        assertEquals(false, state().pocketGuard)
    }

    @Test
    fun noFlashDisablesTheTorchButtonAndSaysWhy() {
        show(ScreenState(hasFlash = false))
        rule.onNodeWithText("This phone has no flashlight").assertExists()
        rule.onNodeWithText("Turn the flashlight on").assertIsNotEnabled()
    }

    @Test
    fun noProximitySensorDisablesThePocketGuard() {
        show(ScreenState(hasProximity = false))
        rule.onAllNodesWithText("This phone has no proximity sensor, so the pocket guard is not available.")
            .fetchSemanticsNodes().let { assertEquals(1, it.size) }
        rule.onNode(hasText("Pocket guard") and hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun calibrationWaitsThenAsksForHarderStrikes() {
        var state by mutableStateOf(CalibrationState())
        rule.setContent { ShakeLightTheme { CalibrationScreen(state, {}, {}, {}) } }
        rule.onNode(hasText("Calibrate the shake") and isHeading).assertExists()
        rule.onNodeWithText("Waiting for two strikes…").assertExists()
        rule.onNodeWithText("Skip and use the standard setting").assertExists()
        state = CalibrationState(highestG = 1.84)
        rule.onNodeWithText("Strike a little harder: the strongest so far reached 1.8 g, and a strike needs 2.0 g.")
            .assertExists()
        assertTargetsAtLeast48dp(1)
    }

    @Test
    fun calibrationDoneSaysThePeaksAndTheThreshold() {
        showCalibration(CalibrationState(CalibrationState.Phase.DONE, 3.4, 2.04, 3.4 to 3.1))
        rule.onNodeWithText("Done. Your strikes reached 3.4 and 3.1 g, so Handlight now reacts at 2.0 g.").assertExists()
        rule.onNodeWithText("Done").assertExists()
        rule.onNodeWithText("Calibrate again").assertExists()
        assertTargetsAtLeast48dp(2)
    }

    @Test
    fun recalibratingOffersToKeepTheCurrentSetting() {
        showCalibration(CalibrationState(alreadyCalibrated = true))
        rule.onNodeWithText("Keep the current setting").assertExists()
    }

    @Test
    fun aboutShowsVersionPrivacyCreditsAndLicences() {
        showAbout()
        rule.onNode(hasText("About Handlight") and isHeading).assertExists()
        rule.onNodeWithText("Version 0.1.4 (5)").assertExists()
        rule.onNode(hasText("Privacy") and isHeading).performScrollTo().assertExists()
        rule.onNodeWithText("Handlight sends no data anywhere", substring = true).performScrollTo().assertExists()
        rule.onNodeWithText("Made by Grafica Group.").performScrollTo().assertExists()
        rule.onNodeWithText("Android Jetpack (AndroidX): Apache License 2.0").performScrollTo().assertExists()
        rule.onNodeWithText("Read the Apache License 2.0").performScrollTo().assertExists()
        rule.onNodeWithText("Record a test trace").performScrollTo().assertExists()
        assertTargetsAtLeast48dp(4)
    }

    @Test
    fun aboutHidesTheRecorderOutsideTestBuildsAndOffersSaveAfterARecording() {
        showAbout(AboutState("0.1.4", 5, licences, testerTools = false))
        assertEquals(0, rule.onAllNodesWithText("Record a test trace").fetchSemanticsNodes().size)
    }

    @Test
    fun aRecordedTraceCanBeSaved() {
        showAbout(AboutState("0.1.4", 5, licences, trace = TraceState.Recorded(500, 50, 3.2)))
        rule.onNodeWithText("Recorded 500 samples at about 50 per second; the strongest reached 3.2 g.")
            .performScrollTo().assertExists()
        rule.onNodeWithText("Save the trace").performScrollTo().assertExists()
    }
}
