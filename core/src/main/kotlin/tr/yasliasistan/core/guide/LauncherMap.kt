package tr.yasliasistan.core.guide

import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.text.TurkishText

/** Grid step (px) of launcher cells: icons are ~250 px apart, a few pixels of animation stay in one cell. */
internal const val LAUNCHER_GRID = 40

/**
 * Where one app icon sits on the launcher (U-4 launcher map): surface, page and grid cell; for an
 * app inside a folder the cell is the folder's and [folder] its name (null when it has none).
 */
data class MapEntry(
    val surface: LauncherSurface,
    val page: Int,
    val cellX: Int,
    val cellY: Int,
    val inFolder: Boolean,
    val folder: String? = null,
    val packageName: String? = null,
) {
    /** The folder as [AppIconSearch] remembers it (U-2 shape); null for an icon straight on a page. */
    fun folderPlace(): FolderPlace? = if (inFolder) FolderPlace(surface, page, cellX, cellY, folder) else null

    companion object {
        fun cellOf(e: ScreenElement): Pair<Int, Int> = e.bounds.centerX / LAUNCHER_GRID to e.bounds.centerY / LAUNCHER_GRID
    }
}

/**
 * U-4 launcher map (student decision A, 30.11.2026): app name -> launcher place, built once by the
 * consented "tanışma turu" ([LauncherTour]) and kept fresh while the assistant reads the launcher
 * during a guide ([observe]). The list of installed apps is personal data: the map stays in the
 * app's private storage only, is never sent anywhere or logged, and "Tüm verilerimi sil" removes it.
 * Pure: the app stores [encode]d text.
 */
class LauncherMap(
    entries: Map<String, MapEntry> = emptyMap(),
    /** When the tour built the map (ms, wall clock); 0 = never built (only passive entries). */
    val builtAt: Long = 0,
    /** Home page count the tour saw; a different count later means the layout changed. */
    val homePages: Int = 0,
    misses: Int = 0,
) {
    private val map = LinkedHashMap(entries)

    /** Map entries that turned out wrong since the tour (see [isStale]). */
    var misses: Int = misses
        private set

    val entries: Map<String, MapEntry> get() = map

    val isEmpty: Boolean get() = map.isEmpty()

    fun lookup(app: String): MapEntry? = map[key(app)]

    fun put(app: String, entry: MapEntry) {
        val k = key(app)
        if (k.isEmpty()) return
        // A home screen place is what the user sees first: a drawer place never replaces it.
        val old = map[k]
        if (old != null && old.surface == LauncherSurface.HOME && entry.surface == LauncherSurface.DRAWER) return
        map[k] = entry.copy(packageName = entry.packageName ?: old?.packageName)
    }

    /** The entry led to a wrong place: dropped, counted toward [isStale]. */
    fun drop(app: String) {
        if (map.remove(key(app)) != null) misses++
    }

    /**
     * Passive refresh from a settled launcher screen the assistant read anyway (a guide or the tour):
     * icons on a page are put at their place; entries that claim this page (straight on it, or in a
     * folder cell where no folder stands now) are dropped. [openFolder] = the open folder's place
     * when [view] is a folder (its icons are then put inside it).
     */
    fun observe(view: LauncherView, openFolder: FolderPlace?) {
        when (view.surface) {
            LauncherSurface.OTHER -> return
            LauncherSurface.FOLDER -> {
                val f = openFolder ?: return
                view.icons.forEach { icon ->
                    LauncherView.appName(icon)?.let { put(it, MapEntry(f.surface, f.page, f.cellX, f.cellY, true, f.name)) }
                }
            }
            LauncherSurface.HOME, LauncherSurface.DRAWER -> {
                if (view.page <= 0) return // page unknown: nothing is sure
                val visible = HashSet<String>()
                view.icons.forEach { icon ->
                    val name = LauncherView.appName(icon) ?: return@forEach
                    visible += name
                    val (x, y) = MapEntry.cellOf(icon)
                    // A visible icon on the page wins over an older place in a folder or elsewhere.
                    val old = map[name]
                    if (old == null || old.surface == view.surface || view.surface == LauncherSurface.HOME) {
                        map[name] = MapEntry(view.surface, view.page, x, y, false, null, old?.packageName)
                    }
                }
                val folderCells = view.folders.map(MapEntry::cellOf)
                map.entries.removeAll { (name, e) ->
                    e.surface == view.surface && e.page == view.page && when {
                        !e.inFolder -> name !in visible
                        else -> folderCells.none { (x, y) -> kotlin.math.abs(x - e.cellX) <= 1 && kotlin.math.abs(y - e.cellY) <= 1 }
                    }
                }
            }
        }
    }

    /**
     * Clearly out of date: never built, two wrong entries since the tour, or the home screen now has
     * another number of pages ([homeView] = a settled home page read now, if any).
     */
    fun isStale(homeView: LauncherView? = null): Boolean =
        builtAt == 0L || map.isEmpty() || misses >= MAX_MISSES ||
            (homeView != null && homeView.surface == LauncherSurface.HOME && homePages > 0 && homeView.pageCount > 0 &&
                homeView.pageCount != homePages)

    fun withPackages(packageOf: (String) -> String?): LauncherMap {
        val out = LauncherMap(emptyMap(), builtAt, homePages, misses)
        map.forEach { (k, e) -> out.map[k] = e.copy(packageName = e.packageName ?: packageOf(k)) }
        return out
    }

    /** Local storage text; one line per app. Labels cannot break it (separators are replaced). */
    fun encode(): String = buildString {
        append(listOf(VERSION, builtAt, homePages, misses).joinToString(SEP)).append('\n')
        map.forEach { (k, e) ->
            append(
                listOf(clean(k), e.surface.name, e.page, e.cellX, e.cellY, if (e.inFolder) 1 else 0, clean(e.folder.orEmpty()), clean(e.packageName.orEmpty()))
                    .joinToString(SEP),
            ).append('\n')
        }
    }

    companion object {
        private const val VERSION = "m1"
        private const val SEP = "\t"
        const val MAX_MISSES = 2

        fun key(app: String) = TurkishText.normalize(app).trim()

        private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

        /** Empty map for anything malformed or from another version (the guide then searches as before). */
        fun decode(text: String?): LauncherMap {
            val lines = text?.lines()?.filter { it.isNotEmpty() } ?: return LauncherMap()
            val head = lines.firstOrNull()?.split(SEP) ?: return LauncherMap()
            if (head.size != 4 || head[0] != VERSION) return LauncherMap()
            val built = head[1].toLongOrNull() ?: return LauncherMap()
            val pages = head[2].toIntOrNull() ?: return LauncherMap()
            val misses = head[3].toIntOrNull() ?: return LauncherMap()
            val entries = LinkedHashMap<String, MapEntry>()
            for (line in lines.drop(1)) {
                val p = line.split(SEP)
                if (p.size != 8) continue
                val surface = LauncherSurface.entries.firstOrNull { it.name == p[1] }
                    ?.takeIf { it == LauncherSurface.HOME || it == LauncherSurface.DRAWER } ?: continue
                val page = p[2].toIntOrNull()?.takeIf { it >= 1 } ?: continue
                val x = p[3].toIntOrNull()?.takeIf { it >= 0 } ?: continue
                val y = p[4].toIntOrNull()?.takeIf { it >= 0 } ?: continue
                entries[p[0]] = MapEntry(surface, page, x, y, p[5] == "1", p[6].ifEmpty { null }, p[7].ifEmpty { null })
            }
            return LauncherMap(entries, built, pages, misses)
        }
    }
}

/** The map as the guide uses it (the app keeps it in private storage). */
interface LauncherMapPort {
    fun lookup(app: String): MapEntry?

    /** A settled launcher screen read during a guide (passive refresh). */
    fun observe(view: LauncherView, openFolder: FolderPlace?)

    /** The entry for [app] led to a wrong place: drop it. */
    fun missed(app: String)

    companion object {
        val NONE = object : LauncherMapPort {
            override fun lookup(app: String): MapEntry? = null
            override fun observe(view: LauncherView, openFolder: FolderPlace?) = Unit
            override fun missed(app: String) = Unit
        }
    }
}
