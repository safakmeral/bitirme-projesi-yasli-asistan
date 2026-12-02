package tr.yasliasistan.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.screen.Bounds

class CaptionGeometryTest {

    private val area = SafeArea(0, 100, 1000, 2000)
    private val bubble = 200
    private val gap = 10

    private fun place(x: Int, y: Int, w: Int = 600, h: Int = 300) =
        CaptionGeometry.place(BubblePosition(x, y), bubble, w, h, area, gap)

    @Test
    fun belowTheBubbleWhenThereIsRoom() {
        assertEquals(BubblePosition(400, 710), place(x = 800, y = 500))
    }

    @Test
    fun aboveTheBubbleNearTheBottom() {
        assertEquals(1800 - 10 - 300, place(x = 800, y = 1800).y)
    }

    @Test
    fun keptInsideHorizontally() {
        assertEquals(0, place(x = 0, y = 500).x)
        assertEquals(400, place(x = 800, y = 500).x)
    }

    @Test
    fun tallCaptionThatFitsNowhereStaysInsideTheArea() {
        val pos = place(x = 0, y = 900, h = 1500)
        assertEquals(true, pos.y >= area.top && pos.y + 1500 <= area.bottom)
    }

    private fun avoid(normalY: Int, ring: Bounds, h: Int = 300, margin: Int = 10) =
        CaptionGeometry.avoidRing(BubblePosition(400, normalY), h, area, ring, margin)

    private fun overlaps(slot: CaptionSlot, ring: Bounds, margin: Int = 10) =
        slot.y < ring.bottom + margin && ring.top - margin < slot.y + slot.height

    @Test
    fun ringNearTheBottomPutsCaptionAboveIt() {
        val send = Bounds(850, 1850, 950, 1950) // send/attach button at the bottom
        val slot = avoid(normalY = 1700, ring = send)
        assertEquals(1850 - 10 - 300, slot.y)
        assertEquals(300, slot.height)
        assertFalse(overlaps(slot, send))
    }

    @Test
    fun ringInTheUpperHalfPutsCaptionBelowIt() {
        val icon = Bounds(100, 300, 300, 500)
        val slot = avoid(normalY = 350, ring = icon)
        assertEquals(510, slot.y)
        assertFalse(overlaps(slot, icon))
    }

    @Test
    fun captionAlreadyClearOnTheRightSideStaysPut() {
        val send = Bounds(850, 1850, 950, 1950)
        assertEquals(800, avoid(normalY = 800, ring = send).y)
    }

    @Test
    fun noRoomAnywhereShrinksIntoTheRoomierSide() {
        val middle = Bounds(0, 900, 100, 1300)
        val slot = avoid(normalY = 900, ring = middle, h = 1000)
        assertTrue(slot.height < 1000)
        assertFalse(overlaps(slot, middle))
        assertTrue(slot.y >= area.top && slot.y + slot.height <= area.bottom)
    }

    @Test
    fun captionWiderThanAreaPinsToLeft() {
        assertEquals(0, place(x = 400, y = 500, w = 1200).x)
    }
}
