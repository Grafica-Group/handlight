package group.grafica.shakelight.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG 2.2: 4.5:1 for text, 3:1 for non-text such as outlines and dividers. */
class PaletteContrastTest {

    private fun assertAtLeast(name: String, fg: Long, bg: Long, min: Double) {
        val r = Contrast.ratio(fg, bg)
        assertTrue("$name is ${"%.2f".format(r)}:1, needs $min:1", r >= min)
    }

    @Test
    fun theRatioFunctionMatchesKnownValues() {
        assertEquals(21.0, Contrast.ratio(0xFF000000, 0xFFFFFFFF), 0.01)
        assertEquals(1.0, Contrast.ratio(0xFF777777, 0xFF777777), 0.01)
        // #767676 on white is the classic 4.54:1 boundary.
        assertEquals(4.54, Contrast.ratio(0xFF767676, 0xFFFFFFFF), 0.01)
    }

    @Test
    fun aKnownFailingPairIsRejected() {
        // Negative control: if the ratio function were broken high, this would pass the bar.
        assertTrue(Contrast.ratio(0xFF777777, 0xFF888888) < 4.5)
    }

    @Test
    fun darkThemePairsPass() = with(Palette.Dark) {
        assertAtLeast("text on background", ON_BACKGROUND, BACKGROUND, 4.5)
        assertAtLeast("text on surface", ON_BACKGROUND, SURFACE, 4.5)
        assertAtLeast("muted on background", MUTED, BACKGROUND, 4.5)
        assertAtLeast("muted on surface", MUTED, SURFACE, 4.5)
        assertAtLeast("button label on primary", ON_PRIMARY, PRIMARY, 4.5)
        assertAtLeast("primary on background", PRIMARY, BACKGROUND, 4.5)
        assertAtLeast("outline on background", OUTLINE, BACKGROUND, 3.0)
        assertAtLeast("outline on surface", OUTLINE, SURFACE, 3.0)
    }

    @Test
    fun lightThemePairsPass() = with(Palette.Light) {
        assertAtLeast("text on background", ON_BACKGROUND, BACKGROUND, 4.5)
        assertAtLeast("text on surface", ON_BACKGROUND, SURFACE, 4.5)
        assertAtLeast("muted on background", MUTED, BACKGROUND, 4.5)
        assertAtLeast("muted on surface", MUTED, SURFACE, 4.5)
        assertAtLeast("button label on primary", ON_PRIMARY, PRIMARY, 4.5)
        assertAtLeast("primary on background", PRIMARY, BACKGROUND, 4.5)
        assertAtLeast("outline on background", OUTLINE, BACKGROUND, 3.0)
        assertAtLeast("outline on surface", OUTLINE, SURFACE, 3.0)
    }
}
