package tr.yasliasistan.core.guide

import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.screen.WindowKind

/** Pure screen geometry of the "Ben yapayım" guide (U-5). */
object GuideGeometry {

    /**
     * U-5 (device finding, Galaxy A15): the Settings main list has a floating search box at the
     * bottom and pages have a pinned title bar at the top; a row can be listed as visible while its
     * middle lies under one of them. Returns how to scroll so it comes out (DOWN = the content comes
     * from below, the finger goes up), or null when nothing covers the middle of [target].
     * A cover is another clickable element over the target's middle that is neither inside the
     * target nor around it (a row's own switch, the list around the row): of the same window, or of
     * a system window above the apps (the navigation bar: a row at the very bottom lies under it).
     */
    fun hiddenUnder(target: Bounds, windowId: Int, screen: ScreenSnapshot, screenHeight: Int): ScrollDirection? {
        val x = target.centerX
        val y = target.centerY
        val above = screen.windows.filter { it.id != windowId && it.kind != WindowKind.APPLICATION }.mapTo(HashSet()) { it.id }
        val covered = screen.elements.any { o ->
            o.clickable && (o.windowId == windowId || o.windowId in above) && o.bounds != target &&
                inside(o.bounds, x, y) && !contains(o.bounds, target) && !contains(target, o.bounds)
        }
        if (!covered) return null
        return if (y > screenHeight / 2) ScrollDirection.DOWN else ScrollDirection.UP
    }

    private fun inside(b: Bounds, x: Int, y: Int) = x >= b.left && x < b.right && y >= b.top && y < b.bottom

    private fun contains(outer: Bounds, inner: Bounds) =
        inner.left >= outer.left && inner.top >= outer.top && inner.right <= outer.right && inner.bottom <= outer.bottom
}
