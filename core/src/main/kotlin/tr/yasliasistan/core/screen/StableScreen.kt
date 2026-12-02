package tr.yasliasistan.core.screen

/**
 * U-5 (device finding, Galaxy A15): a screen read while a page still slides in has its elements at
 * passing places (a switch at x=1584 that ends at x=863). A plan made on such a read names bounds
 * that are gone a moment later, and the next tap is rightly refused as "the screen changed". The
 * language model therefore gets a screen that stayed the same for one [pollMs] and has an app window.
 * Pure; the reads stay in memory.
 */
object StableScreen {

    fun read(
        read: () -> ScreenSnapshot?,
        sleep: (Long) -> Unit,
        pollMs: Long = POLL_MS,
        maxReads: Int = MAX_READS,
        /** Display width in px; 0 = unknown (no on-screen check). */
        screenWidth: Int = 0,
    ): ScreenSnapshot? {
        var last = read() ?: return null
        repeat(maxReads - 1) {
            sleep(pollMs)
            val now = read() ?: return last
            if (hasApp(now) && inPlace(now, screenWidth) && signature(now) == signature(last)) return now
            last = now
        }
        return last
    }

    private fun hasApp(s: ScreenSnapshot) = s.windows.any { it.kind == WindowKind.APPLICATION }

    /**
     * G-38K (device log 01.12.2026): the Bluetooth page's elements stood at x=1943 (off the 1080 px
     * screen) in two equal reads at the start of its slide. Most of the app's elements must lie on the
     * screen before a read counts as standing still.
     */
    private fun inPlace(s: ScreenSnapshot, width: Int): Boolean {
        if (width <= 0) return true
        val apps = s.windows.filter { it.kind == WindowKind.APPLICATION }.mapTo(HashSet()) { it.id }
        val own = s.elements.filter { it.windowId in apps }
        if (own.isEmpty()) return true
        val visible = own.count { it.bounds.left < width && it.bounds.right > 0 }
        return visible * 2 > own.size
    }

    /** Layout fingerprint (memory only): which elements, where. */
    private fun signature(s: ScreenSnapshot): Int =
        s.elements.fold(s.windows.map { it.packageName to it.kind }.hashCode()) { h, e ->
            31 * h + listOf(e.role, e.label, e.bounds, e.windowId).hashCode()
        }

    const val POLL_MS = 150L
    const val MAX_READS = 8
}
