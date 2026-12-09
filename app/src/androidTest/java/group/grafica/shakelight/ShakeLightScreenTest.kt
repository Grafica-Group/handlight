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
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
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
import group.grafica.shakelight.detect.Sensitivity
import group.grafica.shakelight.ui.ScreenState
import group.grafica.shakelight.ui.ShakeLightScreen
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

    private fun show(initial: ScreenState = ScreenState()): () -> ScreenState {
        var state by mutableStateOf(initial)
        rule.setContent {
            ShakeLightTheme {
                ShakeLightScreen(
                    state = state,
                    onToggleDetection = { state = state.copy(detecting = !state.detecting) },
                    onToggleTorch = { state = state.copy(torchOn = !state.torchOn) },
                    onSensitivity = { state = state.copy(sensitivity = it) },
                    onPocketGuard = { state = state.copy(pocketGuard = it) },
                )
            }
        }
        return { state }
    }

    /** Every clickable node's size in dp, smallest side first. */
    private fun clickableSizes(): List<Pair<String, Dp>> = with(rule.density) {
        rule.onAllNodes(hasClickAction(), useUnmergedTree = false).fetchSemanticsNodes().map { node ->
            val label = node.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: node.toString()
            label to minOf(node.size.width, node.size.height).toDp()
        }
    }

    @Test
    fun titleAndSectionsAreHeadingsForTalkBack() {
        show()
        rule.onNode(hasText("Handlight") and isHeading).assertExists()
        rule.onNode(hasText("Sensitivity") and isHeading).assertExists()
    }

    @Test
    fun everyTargetIsAtLeast48dp() {
        show()
        val sizes = clickableSizes()
        assertTrue("found only ${sizes.size} targets", sizes.size >= 6)
        sizes.forEach { (label, side) -> assertTrue("$label is $side", side >= 48.dp) }
    }

    @Test
    fun theSizeCheckCatchesASmallTarget() {
        // Negative control for everyTargetIsAtLeast48dp: a 30 dp target must be reported.
        rule.setContent { Box(Modifier.size(30.dp).clickable {}) }
        val sizes = clickableSizes()
        assertEquals(1, sizes.size)
        assertTrue(sizes.single().second < 48.dp)
    }

    @Test
    fun startButtonFlipsToStopAndStatusFollows() {
        val state = show()
        rule.onNodeWithText("Shake detection is off").assertExists()
        rule.onNodeWithText("Start shake detection").performClick()
        assertTrue(state().detecting)
        rule.onNodeWithText("Stop shake detection").assertExists()
        rule.onNodeWithText("Shake detection is on").assertExists()
    }

    @Test
    fun sensitivityIsARadioGroup() {
        val state = show()
        rule.onNodeWithText("High: a light shake (the default)").performScrollTo().assertIsSelected()
        rule.onNodeWithText("Very high: a gentle shake is enough").performScrollTo().performClick()
        rule.onNodeWithText("Very high: a gentle shake is enough").assertIsSelected()
        rule.onNodeWithText("High: a light shake (the default)").assertIsNotSelected()
        assertEquals(Sensitivity.VERY_HIGH, state().sensitivity)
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
}
