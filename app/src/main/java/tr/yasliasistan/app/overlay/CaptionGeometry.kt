package tr.yasliasistan.app.overlay

import tr.yasliasistan.core.screen.Bounds

/** Caption top-left and the height it may take (smaller than measured only when space is short). */
data class CaptionSlot(val x: Int, val y: Int, val height: Int)

/** Pure placement maths for the caption box shown next to the bubble (NFG-04, unit tested). */
object CaptionGeometry {

    /**
     * Top-left corner for a [width] x [height] caption next to the bubble at [bubble]:
     * horizontally centred on the bubble, below it if there is room there, otherwise above it,
     * otherwise on the roomier side; always kept inside [area].
     */
    fun place(bubble: BubblePosition, bubbleSize: Int, width: Int, height: Int, area: SafeArea, gap: Int): BubblePosition {
        val x = clampAxis(bubble.x + bubbleSize / 2 - width / 2, area.left, area.right - width)
        val below = bubble.y + bubbleSize + gap
        val above = bubble.y - gap - height
        val y = when {
            below + height <= area.bottom -> below
            above >= area.top -> above
            area.bottom - below >= bubble.y - area.top -> below
            else -> above
        }
        return BubblePosition(x, clampAxis(y, area.top, area.bottom - height))
    }

    /**
     * "Ben yapayım" (hafta-3 feedback): moves the caption at [normal] ([height] tall) so it never
     * covers the guide [ring] (+ [margin]). It goes to the other half of the screen from the ring
     * (above when the ring is in the lower half, below otherwise), staying as close to [normal] as
     * that side allows; if it does not fit there, the other side; if neither fits, the roomier side
     * with the height cut to that space. Returns the new top-left and the height to use.
     */
    fun avoidRing(normal: BubblePosition, height: Int, area: SafeArea, ring: Bounds, margin: Int): CaptionSlot {
        val aboveTop = area.top
        val aboveBottom = minOf(area.bottom, ring.top - margin)
        val belowTop = maxOf(area.top, ring.bottom + margin)
        val belowBottom = area.bottom
        val ringInLowerHalf = (ring.top + ring.bottom) / 2 > (area.top + area.bottom) / 2
        val sides = if (ringInLowerHalf) {
            listOf(aboveTop to aboveBottom, belowTop to belowBottom)
        } else {
            listOf(belowTop to belowBottom, aboveTop to aboveBottom)
        }
        for ((top, bottom) in sides) {
            if (bottom - top >= height) return CaptionSlot(normal.x, normal.y.coerceIn(top, bottom - height), height)
        }
        val (top, bottom) = sides.maxBy { it.second - it.first }
        val room = bottom - top
        if (room <= 0) return CaptionSlot(normal.x, normal.y, height) // no free band at all
        return CaptionSlot(normal.x, top, room)
    }

    private fun clampAxis(value: Int, min: Int, max: Int): Int =
        if (max < min) min else value.coerceIn(min, max)
}
