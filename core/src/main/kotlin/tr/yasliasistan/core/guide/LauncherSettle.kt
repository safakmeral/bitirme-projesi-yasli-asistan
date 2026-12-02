package tr.yasliasistan.core.guide

import tr.yasliasistan.core.screen.Bounds
import kotlin.math.abs

/**
 * U-3: a launcher read is used only once the launcher stands still. One UI animates page swipes
 * (icons slide sideways) and folder opening (icons grow and move to the middle); a read taken
 * meanwhile shows the right icon in the wrong place, or a folder one grid cell off, so the guide
 * re-spoke its sentence, moved the ring and even dropped the remembered folder. A view counts as
 * settled when the same icons and folders stand in the same places (within [tolerancePx]) for at
 * least [minStableMs]; a launcher that never stops (a live widget) is accepted after [maxWaitMs].
 * A home page or app list whose current page cannot be read (dots moving) is not settled either.
 * Non-launcher screens are always settled. Pure state; only bounds and label hashes are compared.
 */
class LauncherSettle(
    private val minStableMs: Long = 250,
    private val maxWaitMs: Long = 1500,
    private val tolerancePx: Int = 8,
) {
    private class Shape(
        val surface: LauncherSurface,
        val page: Int,
        val pageCount: Int,
        val title: Int,
        val names: List<Int>,
        val places: List<Bounds>,
    )

    private var last: Shape? = null
    private var stableSince = 0L
    private var waitingSince: Long? = null

    /** True when [view] may be used now; call on every read with the read's time. */
    fun settled(view: LauncherView, now: Long): Boolean {
        if (view.surface == LauncherSurface.OTHER) {
            reset()
            return true
        }
        val shape = shapeOf(view)
        val prev = last
        last = shape
        if (prev == null || !same(prev, shape)) {
            stableSince = now
            if (waitingSince == null) waitingSince = now
        }
        val readable = !(view.surface != LauncherSurface.FOLDER && view.pageCount > 1 && view.page == 0)
        val still = prev != null && same(prev, shape) && now - stableSince >= minStableMs
        val ok = (still && readable) || now - (waitingSince ?: now) >= maxWaitMs
        if (ok) waitingSince = null
        return ok
    }

    fun reset() {
        last = null
        waitingSince = null
    }

    private fun shapeOf(v: LauncherView): Shape {
        val all = v.icons + v.folders
        return Shape(
            v.surface,
            v.page,
            v.pageCount,
            v.folderTitle.hashCode(),
            all.map { it.label.hashCode() },
            all.map { it.bounds },
        )
    }

    private fun same(a: Shape, b: Shape): Boolean =
        a.surface == b.surface && a.page == b.page && a.pageCount == b.pageCount && a.title == b.title &&
            a.names == b.names && a.places.zip(b.places).all { (x, y) -> near(x, y) }

    private fun near(a: Bounds, b: Bounds): Boolean =
        abs(a.left - b.left) <= tolerancePx && abs(a.top - b.top) <= tolerancePx &&
            abs(a.right - b.right) <= tolerancePx && abs(a.bottom - b.bottom) <= tolerancePx
}
