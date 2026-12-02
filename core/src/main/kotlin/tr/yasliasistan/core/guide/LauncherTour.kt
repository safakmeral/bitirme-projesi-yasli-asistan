package tr.yasliasistan.core.guide

import tr.yasliasistan.core.screen.ScreenElement

/**
 * U-4 "tanışma turu" (student decision A, 30.11.2026): with the user's yes, the assistant itself
 * goes through the home pages, opens and closes every folder, then the app drawer pages (and their
 * folders), and records each app icon's place ([LauncherMap]). One move per settled launcher read,
 * like [AppIconSearch]; the app performs the move with accessibility gestures.
 *
 * Only opens, closes and swipes: an icon is never long-pressed, moved or renamed (a folder's name
 * field is never touched). At the end the launcher is brought back to the page the user started on
 * ([startPage]; the app restores a started app itself). Any surface this tour does not expect (an
 * app opened, the user touched something) ends it with [Move.Abort]. Bounded by [maxMoves],
 * [maxPages] per surface and [maxFolders]. Pure state; only labels and places are kept.
 */
class LauncherTour(
    private val includeDrawer: Boolean = true,
    /** Home page the user was on before the tour (null = the default page Home brings). */
    private val startPage: Int? = null,
    private val maxMoves: Int = 160,
    private val maxPages: Int = 8,
    private val maxFolders: Int = 40,
) {
    sealed interface Move {
        data object GoHome : Move
        data class SwipePage(val toRight: Boolean) : Move
        data class OpenFolder(val folder: ScreenElement) : Move
        data object CloseFolder : Move
        data object OpenDrawer : Move

        /** The launcher is still moving (page dots between two pages): read again. */
        data object Hold : Move

        /** Finished ([complete] = every page and folder was seen). */
        data class Done(val complete: Boolean) : Move

        /** Something unexpected is in front (another app, the user's touch): stop and restore. */
        data object Abort : Move
    }

    private enum class Phase { START, HOME, DRAWER, RESTORE }

    private data class Key(val surface: LauncherSurface, val page: Int, val x: Int, val y: Int)

    private var phase = Phase.START
    private var moves = 0
    private var otherReads = 0
    private val seen = HashMap<LauncherSurface, MutableSet<Int>>()
    private val checked = HashSet<Key>()
    private val folderNames = HashMap<Key, String?>()
    private var pending: Key? = null
    private var openTries = 0
    private var homeCount = 0
    private var restorePage: Int? = startPage
    private var complete = true

    /** What was found so far (label -> place). */
    val map = LauncherMap()

    fun next(view: LauncherView): Move {
        if (++moves > maxMoves) {
            complete = false
            if (phase != Phase.RESTORE) phase = Phase.RESTORE
            if (moves > maxMoves + RESTORE_MOVES) return Move.Done(false)
        }
        if (view.surface == LauncherSurface.OTHER) {
            // Home was pressed and the launcher is not in front yet, or something else opened.
            if (phase == Phase.START || ++otherReads <= MAX_OTHER_READS) return Move.GoHome
            return Move.Abort
        }
        otherReads = 0
        if (view.surface == LauncherSurface.FOLDER) return inFolder(view)
        val page = view.page.takeIf { it > 0 } ?: if (view.pageCount <= 1) 1 else return Move.Hold
        val count = maxOf(view.pageCount, page).coerceAtMost(maxPages)
        return when (phase) {
            Phase.START -> {
                if (view.surface != LauncherSurface.HOME) return Move.GoHome
                phase = Phase.HOME
                if (restorePage == null) restorePage = page
                onPage(view, page, count)
            }
            Phase.HOME -> if (view.surface == LauncherSurface.HOME) onPage(view, page, count) else Move.GoHome
            Phase.DRAWER -> if (view.surface == LauncherSurface.DRAWER) onPage(view, page, count) else finishDrawer()
            Phase.RESTORE -> restore(view, page)
        }
    }

    private fun inFolder(view: LauncherView): Move {
        val key = pending
        if (key != null && phase != Phase.RESTORE) {
            val place = FolderPlace(key.surface, key.page, key.x, key.y, folderNames[key])
            map.observe(view, place)
            checked += key
            pending = null
            openTries = 0
        }
        return Move.CloseFolder
    }

    private fun onPage(view: LauncherView, page: Int, count: Int): Move {
        val surface = view.surface
        if (surface == LauncherSurface.HOME) homeCount = count
        map.observe(view, null)
        seen.getOrPut(surface) { HashSet() } += page
        // The folder asked for did not open: one more try, then it is skipped.
        pending?.let { p ->
            if (++openTries > 1) {
                checked += p
                complete = false
                pending = null
                openTries = 0
            }
        }
        val folder = view.folders.map { f -> keyOf(surface, page, f) to f }
            .firstOrNull { (k, _) -> k !in checked && (k in folderNames || folderNames.size < maxFolders) }
        if (folder != null) {
            val (k, f) = folder
            folderNames[k] = LauncherView.folderName(f)
            pending = k
            return Move.OpenFolder(f)
        }
        val unseen = (1..count).filter { it !in seen[surface].orEmpty() }
        unseen.minWithOrNull(compareBy<Int> { kotlin.math.abs(it - page) }.thenBy { if (it > page) 0 else 1 })
            ?.let { return Move.SwipePage(it > page) }
        return if (surface == LauncherSurface.HOME) {
            if (includeDrawer) {
                phase = Phase.DRAWER
                Move.OpenDrawer
            } else {
                phase = Phase.RESTORE
                restore(view, page)
            }
        } else {
            finishDrawer()
        }
    }

    private fun finishDrawer(): Move {
        phase = Phase.RESTORE
        return Move.GoHome
    }

    private fun restore(view: LauncherView, page: Int): Move {
        if (view.surface != LauncherSurface.HOME) return Move.GoHome
        val target = restorePage?.coerceIn(1, maxOf(1, view.pageCount)) ?: page
        if (page != target) return Move.SwipePage(target > page)
        return Move.Done(complete)
    }

    /** The finished map: [now] = build time, home page count as seen. */
    fun result(now: Long): LauncherMap = LauncherMap(map.entries, builtAt = now, homePages = homeCount, misses = 0)

    private fun keyOf(surface: LauncherSurface, page: Int, f: ScreenElement): Key {
        val (x, y) = MapEntry.cellOf(f)
        // A read a few pixels into an animation is the same folder.
        return (folderNames.keys + checked).firstOrNull { k ->
            k.surface == surface && k.page == page && kotlin.math.abs(k.x - x) <= 1 && kotlin.math.abs(k.y - y) <= 1
        } ?: Key(surface, page, x, y)
    }

    private companion object {
        const val MAX_OTHER_READS = 3
        const val RESTORE_MOVES = 12
    }
}
