package tr.yasliasistan.core.action

import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.screen.WindowKind

/**
 * G-28 (FG-80; MAKALE-17): a pop-up, dialog or overlay that is not part of the task.
 *
 * A task knows the apps it may meet: the windows on the screen when it started, the apps its steps
 * name, apps it opens and apps a verified step led to. A window of any other app that sits **on top
 * of** the app in front (an overlay or dialog, or a system-kind window) is unexpected: the task
 * stops and says "Bu, görevinizin parçası değil". A change of the app in front itself is handled by
 * the step check (FG-24, FG-25). Keyboards, accessibility overlays and the system UI (status bar,
 * notification shade, volume panel) are ignored. Pure, no screen text is used.
 */
class UnexpectedWindows(start: ScreenSnapshot) {
    private val known = HashSet<String>()

    init {
        start.windows.mapNotNullTo(known) { it.packageName }
    }

    /** [packageName] belongs to the task from now on (a step's app, an opened app, a verified page). */
    fun expect(packageName: String?) {
        if (packageName != null) known += packageName
    }

    /** True when [now] shows a window of an app the task does not know on top of the app in front. */
    fun foundOn(now: ScreenSnapshot): Boolean {
        val front = now.frontPackage()
        return now.windows.any { w ->
            val pkg = w.packageName ?: return@any false
            pkg !in known && pkg !in ALWAYS_ALLOWED && when (w.kind) {
                WindowKind.SYSTEM -> true
                WindowKind.APPLICATION -> pkg != front
                else -> false
            }
        }
    }

    private companion object {
        /** Status bar, notification shade and volume panel: drawn by the system for everyone. */
        val ALWAYS_ALLOWED = setOf("com.android.systemui")
    }
}
