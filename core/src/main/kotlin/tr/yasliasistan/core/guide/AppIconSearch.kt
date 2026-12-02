package tr.yasliasistan.core.guide

import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.text.TurkishText

/** Which launcher surface a screen shows (U-1b). */
enum class LauncherSurface { HOME, DRAWER, FOLDER, OTHER }

/**
 * One launcher screen, read from element labels and view ids only (U-1b). Node shapes were read with
 * `uiautomator dump` on the student's Galaxy A15 (One UI, Android 16):
 * - home page: "Ana ekran Sayfa 1 / 3." container, page dots "Sayfa i / n." (the current one selected),
 *   app icons `icon_container` labeled with the app name, folders `folder_icon_container` labeled
 *   "Klasör" or "<name>, Klasör" (", 1 bildirim" when a badge shows); folder contents are not exposed;
 * - open folder: `folder_title` (an editable name field: never touched) and `add_apps`;
 * - app drawer: the same dots and icons/folders plus the `app_search_edit_text` search field "Ara".
 * Labels of other launchers (English "Folder", "Page 1 of 3") are accepted as a best effort.
 */
data class LauncherView(
    val surface: LauncherSurface,
    /** Current page (1-based) and page count; 0 when unknown (open folder, other launchers). */
    val page: Int,
    val pageCount: Int,
    /** Clickable app icons and folders in reading order. */
    val icons: List<ScreenElement>,
    val folders: List<ScreenElement>,
    /** Name of the open folder (FOLDER only), null when empty. */
    val folderTitle: String?,
    /** Drawer search field (DRAWER only). */
    val searchField: ScreenElement?,
) {
    companion object {
        fun read(s: ScreenSnapshot, launcherPackage: (String?) -> Boolean = ::isLauncher): LauncherView {
            val launcherElements = s.elements.filter { launcherPackage(it.packageName) }
            if (launcherElements.isEmpty()) return LauncherView(LauncherSurface.OTHER, 0, 0, emptyList(), emptyList(), null, null)
            val folders = launcherElements.filter { it.clickable && isFolder(it) }
            val icons = launcherElements.filter { it.clickable && !isFolder(it) && isIcon(it) }
            val title = launcherElements.firstOrNull { entry(it) == "folder_title" }
            val openFolder = title != null || launcherElements.any { e ->
                entry(e) == "add_apps" || e.label?.let { TurkishText.normalize(it) } in ADD_APPS_LABELS
            }
            if (openFolder) {
                val name = title?.label?.trim()?.takeIf { it.isNotEmpty() }
                return LauncherView(LauncherSurface.FOLDER, 0, 0, icons, emptyList(), name, null)
            }
            val home = launcherElements.any { e ->
                val n = e.label?.let { TurkishText.normalize(it) } ?: return@any false
                n.startsWith("ana ekran sayfa") || n.startsWith("home screen") || n == "google kesfet" || n == "google discover"
            }
            val search = launcherElements.firstOrNull { e ->
                entry(e)?.startsWith("app_search_edit_text") == true ||
                    (e.editable && e.label?.let { TurkishText.normalize(it) } in SEARCH_LABELS)
            }
            val (page, count) = pageOf(launcherElements)
            val surface = when {
                home -> LauncherSurface.HOME
                search != null || page > 0 -> LauncherSurface.DRAWER
                else -> LauncherSurface.HOME
            }
            return LauncherView(surface, page, count, icons, folders, null, if (surface == LauncherSurface.DRAWER) search else null)
        }

        fun isLauncher(pkg: String?): Boolean = pkg != null && (pkg.contains("launcher") || pkg.endsWith(".home"))

        fun isFolder(e: ScreenElement): Boolean =
            entry(e) == "folder_icon_container" ||
                e.label?.let { l -> TurkishText.tokens(l).any { it == "klasor" || it == "folder" } } == true

        /** The folder's own name from "<name>, Klasör" / "Folder: <name>"; null when it has none. */
        fun folderName(e: ScreenElement): String? =
            e.label?.split(',', ':')?.map { it.trim() }?.firstOrNull { part ->
                val n = TurkishText.normalize(part)
                part.isNotEmpty() && n != "klasor" && n != "folder" && !n.endsWith("bildirim") && !n.endsWith("notification") &&
                    !n.endsWith("notifications")
            }

        /** The app name of an icon label: "WhatsApp, 3 bildirim" -> "whatsapp". */
        fun appName(e: ScreenElement): String? = e.label?.substringBefore(',')?.let { TurkishText.normalize(it) }?.takeIf { it.isNotEmpty() }

        private fun isIcon(e: ScreenElement): Boolean {
            val id = entry(e)
            if (id != null) return id == "icon_container" || id == "icon" || id.endsWith("_icon")
            return e.label != null && !e.editable && !e.scrollable
        }

        /**
         * U-3: the page comes from the selected page dot. One UI keeps the page container's own
         * label at "Ana ekran Sayfa 1 / 3" after a swipe (seen with uiautomator on the A15), so the
         * container is used only when there are no dots at all; dots with none selected (or two:
         * mid-swipe) give page 0 = unknown, and the read waits ([LauncherSettle]).
         */
        private fun pageOf(elements: List<ScreenElement>): Pair<Int, Int> {
            val all = elements.mapNotNull { e -> parsePage(e.label)?.let { e to it } }
            val (containers, dots) = all.partition { (e, _) ->
                e.label?.let { TurkishText.normalize(it) }?.let { it.startsWith("ana ekran") || it.startsWith("home screen") } == true
            }
            val count = all.maxOfOrNull { it.second.second } ?: 0
            if (dots.isNotEmpty()) {
                val selected = dots.filter { it.first.selected }.map { it.second.first }.distinct()
                return if (selected.size == 1) selected[0] to count else 0 to count
            }
            return containers.firstOrNull()?.second ?: (0 to count)
        }

        private fun parsePage(label: String?): Pair<Int, Int>? {
            val m = PAGE.find(label ?: return null) ?: return null
            val page = m.groupValues[1].toInt()
            val count = m.groupValues[2].toInt()
            return if (page in 1..count) page to count else null
        }

        private fun entry(e: ScreenElement) = SendButtonLocator.viewEntry(e)

        private val PAGE = Regex("""(?i)(?:sayfa|page)\s*(\d+)\s*(?:/|of)\s*(\d+)""")
        private val ADD_APPS_LABELS = setOf("uygulamalari klasore ekle", "add apps", "add apps to folder")
        private val SEARCH_LABELS = setOf("ara", "search", "uygulama ara", "search apps")
    }
}

/**
 * Where an app's folder sits on the launcher (U-2 folder memory): surface, page, grid cell of the
 * folder icon and the folder's own name (null when it has none). Launcher layout only: no contact,
 * message or screen content. Kept on the device (app-private storage) so the next guide can point
 * straight at the folder; checked against the live screen before it is used.
 */
data class FolderPlace(val surface: LauncherSurface, val page: Int, val cellX: Int, val cellY: Int, val name: String?) {
    fun encode(): String = listOf(VERSION, surface.name, page, cellX, cellY, name.orEmpty()).joinToString(SEP)

    companion object {
        private const val VERSION = "1"
        private const val SEP = "|"

        /** Null for anything malformed or from another version: the search then runs normally. */
        fun decode(s: String?): FolderPlace? {
            val parts = s?.split(SEP, limit = 6) ?: return null
            if (parts.size != 6 || parts[0] != VERSION) return null
            val surface = LauncherSurface.entries.firstOrNull { it.name == parts[1] }
                ?.takeIf { it == LauncherSurface.HOME || it == LauncherSurface.DRAWER } ?: return null
            val page = parts[2].toIntOrNull()?.takeIf { it >= 1 } ?: return null
            val x = parts[3].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            val y = parts[4].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            return FolderPlace(surface, page, x, y, parts[5].ifEmpty { null })
        }
    }
}

/**
 * Finds an app icon on the launcher, also inside folders (U-1b), one move at a time. Order:
 * visible page icons -> folders on the visible page (U-1c) -> other pages (each page's folders when
 * it is in front) -> app drawer pages and their folders -> drawer search ("Ben yapayım") or the
 * launch intent ("Sen yap").
 *
 * The same object serves both modes: "Ben yapayım" shows each move (ring/arrow + sentence) and the
 * user does it; "Sen yap" performs it. [next] only records facts (pages seen, folders checked) and
 * derives the move from them, so it can be called on every screen read without advancing twice.
 * Folder contents are not exposed on One UI, so a folder counts as checked only after it was opened;
 * the folder is the one [next] last asked to open (or the one with the open folder's name).
 * Bounded: at most [maxPages] pages per surface and [maxFolders] folders are visited.
 * Only labels are compared. Beyond this search only [place] (the folder's launcher position, U-2)
 * is offered to the caller for the next guide.
 */
class AppIconSearch(
    appLabel: String,
    private val doIt: Boolean,
    private val maxPages: Int = 8,
    private val maxFolders: Int = 16,
    /** U-2: where the app's folder was last time; tried first, after a check on the live screen. */
    private val remembered: FolderPlace? = null,
    /**
     * U-4: the launcher map's place of the app (tour or passive refresh); used before [remembered]:
     * straight to that page (and folder). When the screen disproves it, [mapMiss] turns true.
     */
    private val mapped: MapEntry? = null,
) {
    sealed interface Move {
        /** The app icon; [inFolder] when it sits inside the open folder. */
        data class Found(val icon: ScreenElement, val inFolder: Boolean) : Move

        /**
         * Open this folder; [known] = the app was seen inside it earlier in this search or, with
         * [remembered], in an earlier guide (U-2 folder memory, checked on this screen).
         */
        data class OpenFolder(val folder: ScreenElement, val known: Boolean, val remembered: Boolean = false) : Move

        /** The open folder does not hold the app: close it (Back). */
        data object CloseFolder : Move

        /** Go to the next page on the right ([toRight]) or on the left. */
        data class SwipePage(val toRight: Boolean, val surface: LauncherSurface) : Move

        /** Swipe up on a home page to open the app drawer. */
        data object OpenDrawer : Move

        /** Press Home (not on a launcher surface this search understands). */
        data object GoHome : Move

        /** "Ben yapayım" last step: type the app name into the drawer search field. */
        data class Search(val field: ScreenElement) : Move

        /** "Sen yap" last resort: open the app with its launch intent and say so. */
        data object LaunchIntent : Move

        /** Nothing left to try. */
        data object GiveUp : Move
    }

    private data class FolderKey(val surface: LauncherSurface, val page: Int, val x: Int, val y: Int)

    private val target = TurkishText.normalize(appLabel)
    private val seenPages = HashMap<LauncherSurface, MutableSet<Int>>()
    private val pageCounts = HashMap<LauncherSurface, Int>()
    /** Folders seen on pages, with their names (for matching an open folder's title). */
    private val folders = LinkedHashMap<FolderKey, String?>()
    private val checked = HashSet<FolderKey>()
    private var pending: FolderKey? = null
    private val lastPage = HashMap<LauncherSurface, Int>()
    private var lastSurface: LauncherSurface = LauncherSurface.HOME
    private var drawerDone = false
    private var lastSwipe: Pair<LauncherSurface, Boolean>? = null
    private var flips = 0

    /** Folder the app was found in during this search, if any. */
    var foundIn: Pair<LauncherSurface, Int>? = null
        private set
    private var foundKey: FolderKey? = null

    /** The folder to try first: the map's (U-4) or else the remembered one (U-2). */
    private val hint: FolderPlace? = if (mapped != null) mapped.folderPlace() else remembered

    /** U-2: the remembered folder while it still looks valid; null once the screen disproved it. */
    private var memory: FolderKey? = hint?.let { FolderKey(it.surface, it.page, it.cellX, it.cellY) }

    /** U-4: the map's page of an icon that sits straight on a page; null once used or disproved. */
    private var mapPage: Pair<LauncherSurface, Int>? = mapped?.takeIf { !it.inFolder }?.let { it.surface to it.page }

    /** U-4: the map entry led to a wrong place (the caller drops it and may offer the tour again). */
    var mapMiss: Boolean = false
        private set

    /** The folder open now as this search knows it (for the map's passive refresh), else null. */
    fun openFolder(): FolderPlace? = pending?.let { FolderPlace(it.surface, it.page, it.x, it.y, folders[it]) }

    /**
     * What the folder memory should hold after this search: the remembered place until the screen
     * disproves it, the folder the app was found in, or null (found on a page, or the place was wrong).
     */
    var place: FolderPlace? = remembered
        private set

    /** True when [place] differs from what was remembered (the caller saves or clears it). */
    val placeChanged: Boolean get() = place != remembered

    private fun forgetMemory() {
        if (memory != null && mapped != null) mapMiss = true
        if (memory != null && place == remembered) place = null
        memory = null
    }

    fun next(view: LauncherView): Move {
        val icon = view.icons.firstOrNull { e -> e.enabled && LauncherView.appName(e) == target }
        // U-3: the current page cannot be read (page dots moving): keep the last move, record nothing.
        val pageUnknown = view.surface != LauncherSurface.FOLDER && view.surface != LauncherSurface.OTHER &&
            view.page == 0 && view.pageCount > 1
        lastMove?.takeIf { pageUnknown && icon == null }?.let { return it }
        return when (view.surface) {
            LauncherSurface.OTHER -> Move.GoHome
            LauncherSurface.FOLDER -> inFolder(view, icon)
            LauncherSurface.HOME, LauncherSurface.DRAWER -> onPage(view, icon)
        }.also { lastMove = it }
    }

    private var lastMove: Move? = null

    private fun inFolder(view: LauncherView, icon: ScreenElement?): Move {
        val key = openFolderKey(view)
        if (icon != null) {
            if (key != null) {
                foundKey = key
                foundIn = key.surface to key.page
                // The name as the folder icon shows it (what the check compares next time).
                place = FolderPlace(key.surface, key.page, key.x, key.y, folders[key])
            }
            return Move.Found(icon, inFolder = true)
        }
        if (key != null) {
            checked += key
            if (memory?.let { near(key, it) } == true) forgetMemory() // the remembered folder no longer holds the app
        }
        return Move.CloseFolder
    }

    /** Which folder is open: the only folder of the last page with the same name, else the one asked for. */
    private fun openFolderKey(view: LauncherView): FolderKey? {
        val title = view.folderTitle
        if (title != null) {
            val page = lastPage[lastSurface] ?: 0
            val named = folders.filter { (k, name) -> k.surface == lastSurface && k.page == page && name == title }.keys
            if (named.size == 1) return named.first()
        }
        return pending
    }

    private fun onPage(view: LauncherView, icon: ScreenElement?): Move {
        val surface = view.surface
        val page = if (view.page > 0) view.page else 1
        val count = maxOf(view.pageCount, page).coerceAtMost(maxPages)
        lastSurface = surface
        lastPage[surface] = page
        pageCounts[surface] = count
        if (icon != null) {
            // On a page itself now: a remembered folder is out of date.
            memory = null
            place = null
            return Move.Found(icon, inFolder = false)
        }
        pending = null
        seenPages.getOrPut(surface) { HashSet() } += page
        val here = view.folders.map { f -> key(surface, page, f) to f }
        here.forEach { (k, f) -> if (k !in folders && folders.size < maxFolders) folders[k] = LauncherView.folderName(f) }

        // U-3: the user keeps ending up on the wrong side (swiped the other way, or the page did not
        // change as asked): the move is re-derived on every read; after MAX_FLIPS turnarounds the
        // remembered place is dropped, after twice that the page search stops (bounded).
        if (flips >= MAX_FLIPS) forgetMemory()
        if (flips >= 2 * MAX_FLIPS) {
            if (surface == LauncherSurface.HOME && !drawerDone) {
                flips = 0
                drawerDone = true
                return Move.OpenDrawer
            }
            if (doIt) return Move.LaunchIntent
            return view.searchField?.let { Move.Search(it) } ?: Move.GiveUp
        }

        // 0. U-4: the map's page of the icon; U-2: the folder remembered from an earlier guide.
        mapPage?.let { m -> mapPageMove(m, surface, page, count)?.let { return it } }
        memory?.let { m -> rememberedMove(m, surface, page, count, here)?.let { return it } }

        // 1. A folder that held the app earlier in this search.
        foundKey?.takeIf { it.surface == surface }?.let { known ->
            if (known.page == page) here.firstOrNull { it.first == known }?.let { return open(it.first, it.second, true) }
            else return swipe(known.page > page, surface)
        }
        // 2. Folders on the page in front of the user (U-1c: no swiping away from a folder right here).
        here.firstOrNull { (k, _) -> k in folders && k !in checked }?.let { return open(it.first, it.second, false) }
        // 3. Pages of this surface not seen yet, then the nearest page that has unchecked folders.
        nearest(page, (1..count).filter { it !in seenPages[surface].orEmpty() })?.let { return swipe(it > page, surface) }
        val other = folders.keys.filter { it.surface == surface && it !in checked }.map { it.page }.distinct()
        nearest(page, other)?.let { return swipe(it > page, surface) }
        // 4. The app drawer, then its search field or the launch intent.
        if (surface == LauncherSurface.HOME && !drawerDone) return Move.OpenDrawer
        if (surface == LauncherSurface.DRAWER) drawerDone = true
        if (doIt) return Move.LaunchIntent
        return view.searchField?.let { Move.Search(it) } ?: Move.GiveUp
    }

    /** U-4: swipe (or open the drawer) to the map's page; on that page without the icon the entry is wrong. */
    private fun mapPageMove(m: Pair<LauncherSurface, Int>, surface: LauncherSurface, page: Int, count: Int): Move? {
        val (s, p) = m
        if (s != surface) {
            if (s == LauncherSurface.DRAWER && surface == LauncherSurface.HOME && !drawerDone) return Move.OpenDrawer
        } else if (p != page && p <= count) {
            return swipe(p > page, surface)
        }
        mapPage = null
        mapMiss = true
        return null
    }

    /**
     * U-2: go to the remembered folder. Valid only when a folder with the same name stands in the
     * same cell of the same page; otherwise the memory is dropped and the normal search runs.
     */
    private fun rememberedMove(
        m: FolderKey,
        surface: LauncherSurface,
        page: Int,
        count: Int,
        here: List<Pair<FolderKey, ScreenElement>>,
    ): Move? {
        if (m.surface != surface) {
            return if (m.surface == LauncherSurface.DRAWER && surface == LauncherSurface.HOME && !drawerDone) Move.OpenDrawer else null
        }
        if (m.page != page) {
            if (m.page <= count) return swipe(m.page > page, surface)
            forgetMemory() // that page is gone
            return null
        }
        val name = hint?.name
        val match = here.firstOrNull { (k, f) -> near(k, m) && k !in checked && (name == null || LauncherView.folderName(f) == name) }
        if (match == null) {
            forgetMemory()
            return null
        }
        pending = match.first
        return Move.OpenFolder(match.second, known = true, remembered = true)
    }

    /**
     * A page move. Swiping LEFT (finger right -> left) brings the page on the RIGHT ([toRight] = page
     * number up); Turkish is left-to-right, so this holds on every page. A change of direction is a
     * turnaround (counted for the bound above).
     */
    private fun swipe(toRight: Boolean, surface: LauncherSurface): Move {
        val prev = lastSwipe
        if (prev != null && prev.first == surface && prev.second != toRight) flips++
        lastSwipe = surface to toRight
        return Move.SwipePage(toRight, surface)
    }

    private fun open(key: FolderKey, folder: ScreenElement, known: Boolean): Move {
        pending = key
        return Move.OpenFolder(folder, known)
    }

    /** U-3: same folder place give or take one grid step (a read a few pixels into an animation). */
    private fun near(a: FolderKey, b: FolderKey) =
        a.surface == b.surface && a.page == b.page && kotlin.math.abs(a.x - b.x) <= 1 && kotlin.math.abs(a.y - b.y) <= 1

    private fun key(surface: LauncherSurface, page: Int, f: ScreenElement) =
        FolderKey(surface, page, f.bounds.centerX / LAUNCHER_GRID, f.bounds.centerY / LAUNCHER_GRID)

    private fun nearest(page: Int, pages: List<Int>): Int? =
        pages.filter { it != page }.minWithOrNull(compareBy<Int> { kotlin.math.abs(it - page) }.thenBy { if (it > page) 0 else 1 })

    private companion object {
        /** U-3: turnarounds between left and right swipes before the remembered page is dropped. */
        const val MAX_FLIPS = 3
    }
}
