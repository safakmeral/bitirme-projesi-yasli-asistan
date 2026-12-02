package tr.yasliasistan.core.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * U-5 (device log, Galaxy A15): the model planned on a page that was still sliding in (the Wi-Fi
 * switch at x=1584, later at x=863); the next tap was then refused as "the screen changed".
 */
class StableScreenTest {

    private fun page(switchLeft: Int, app: Boolean = true) = ScreenSnapshot(
        windows = if (app) listOf(ScreenWindow(1, WindowKind.APPLICATION, "com.android.settings", active = true)) else emptyList(),
        elements = listOf(
            ScreenElement(
                id = 1, role = ElementRole.SWITCH, label = "Wi-Fi", labelSource = LabelSource.DESCRIPTION, textKind = TextKind.UI_LABEL,
                clickable = true, longClickable = false, scrollable = false, editable = false, checkable = true, checked = true,
                enabled = true, selected = false, focused = false, heading = false, inListItem = true, secret = false,
                unlabeledIcon = false, bounds = Bounds(switchLeft, 283, switchLeft + 127, 479), windowId = 1, packageName = "com.android.settings",
            ),
        ),
        truncated = false,
    )

    private fun reads(vararg s: ScreenSnapshot?): () -> ScreenSnapshot? {
        val q = ArrayDeque(s.toList())
        return { if (q.size > 1) q.removeFirst() else q.firstOrNull() }
    }

    @Test
    fun `waits until the sliding page stands still`() {
        var slept = 0L
        val out = StableScreen.read(reads(page(1584), page(1100), page(863), page(863)), { slept += it })
        assertEquals(863, out!!.elements[0].bounds.left)
        assertEquals(3 * StableScreen.POLL_MS, slept)
    }

    @Test
    fun `a still screen costs one short wait`() {
        var slept = 0L
        val out = StableScreen.read(reads(page(863), page(863)), { slept += it })
        assertEquals(863, out!!.elements[0].bounds.left)
        assertEquals(StableScreen.POLL_MS, slept)
    }

    @Test
    fun `two equal reads without an app window are not stable`() {
        val out = StableScreen.read(reads(page(0, app = false), page(0, app = false), page(863), page(863)), {})
        assertEquals(1, out!!.windows.size)
    }

    @Test
    fun `bounded, and nothing to read gives nothing`() {
        var n = 0
        val out = StableScreen.read({ page(100 + n++ * 10) }, {}, maxReads = 4)
        assertEquals(4, n)
        assertEquals(130, out!!.elements[0].bounds.left)
        assertNull(StableScreen.read({ null }, {}))
    }

    @Test
    fun `a page still off the screen is not stable even when two reads match`() {
        // G-38K device log: the switch at x=1943 on a 1080 px screen in two equal reads.
        val out = StableScreen.read(reads(page(1943), page(1943), page(863), page(863)), {}, screenWidth = 1080)
        assertEquals(863, out!!.elements[0].bounds.left)
    }
}
