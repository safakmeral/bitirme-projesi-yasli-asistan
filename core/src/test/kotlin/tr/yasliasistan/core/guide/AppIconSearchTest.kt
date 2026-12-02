package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.guide.AppIconSearch.Move
import tr.yasliasistan.core.guide.GuideFixtures.el
import tr.yasliasistan.core.guide.GuideFixtures.screen
import tr.yasliasistan.core.guide.PhotoGuideProgress.Say
import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.screen.ScreenSnapshot

/**
 * U-1b with made-up launcher screens shaped like the One UI dumps of the Galaxy A15 (labels, view
 * ids, page dots); the app names are generic. Search order and folder handling.
 */
class AppIconSearchTest {
    private val launcher = "com.sec.android.app.launcher"

    private fun icon(name: String, col: Int, row: Int) =
        el(name, cell(col, row), "icon_container", pkg = launcher)

    private fun folder(col: Int, row: Int, label: String = "Klasör") =
        el(label, cell(col, row), "folder_icon_container", pkg = launcher)

    private fun cell(col: Int, row: Int) = Bounds(41 + col * 250, 694 + row * 284, 291 + col * 250, 978 + row * 284)

    private fun dots(page: Int, count: Int, home: Boolean): List<ScreenElement> =
        (1..count).map { i ->
            el("Sayfa $i / $count. ", Bounds(440 + i * 50, 1862, 490 + i * 50, 1912), pkg = launcher)
                .copy(selected = i == page, role = ElementRole.OTHER)
        } + if (home) listOf(el("Google Keşfet", Bounds(440, 1862, 490, 1912), pkg = launcher)) else emptyList()

    private fun home(page: Int, count: Int, vararg items: ScreenElement): ScreenSnapshot = screen(
        el("Ana ekran Sayfa $page / $count.", Bounds(41, 0, 1039, 1990), clickable = false, pkg = launcher),
        *items,
        *dots(page, count, home = true).toTypedArray(),
        icon("Telefon", 0, 5), icon("Kamera", 3, 5), // hotseat
        pkg = launcher,
    )

    private fun openFolder(title: String, vararg apps: ScreenElement): ScreenSnapshot = screen(
        el(title, Bounds(68, 359, 1013, 486), "folder_title", role = ElementRole.TEXT_FIELD, editable = true, pkg = launcher),
        el("Uygulamaları klasöre ekle", Bounds(797, 716, 881, 800), "add_apps", pkg = launcher),
        *apps,
        pkg = launcher,
    )

    private fun drawer(page: Int, count: Int, vararg items: ScreenElement): ScreenSnapshot = screen(
        *items,
        *dots(page, count, home = false).toTypedArray(),
        el("Ara", Bounds(197, 2031, 754, 2177), "app_search_edit_text_wrapper", pkg = launcher),
        pkg = launcher,
    )

    private fun AppIconSearch.at(s: ScreenSnapshot) = next(LauncherView.read(s))

    private val wa = icon("WhatsApp", 0, 0)

    @Test
    fun `reads home page, open folder and drawer like One UI shows them`() {
        val h = LauncherView.read(home(1, 3, folder(0, 0, "., Klasör"), icon("Galeri", 1, 0)))
        assertEquals(LauncherSurface.HOME, h.surface)
        assertEquals(1, h.page)
        assertEquals(3, h.pageCount)
        assertEquals(1, h.folders.size)
        assertEquals(".", LauncherView.folderName(h.folders[0]))
        assertTrue(h.icons.any { it.label == "Galeri" })

        val f = LauncherView.read(openFolder(".", wa))
        assertEquals(LauncherSurface.FOLDER, f.surface)
        assertEquals(".", f.folderTitle)

        val d = LauncherView.read(drawer(2, 5, icon("Saat", 0, 0)))
        assertEquals(LauncherSurface.DRAWER, d.surface)
        assertEquals(2, d.page)
        assertEquals("Ara", d.searchField?.label)

        assertEquals(LauncherSurface.OTHER, LauncherView.read(GuideFixtures.chat()).surface)
    }

    @Test
    fun `badges and folder names are read without confusing them with app names`() {
        assertEquals("whatsapp", LauncherView.appName(icon("WhatsApp, 2 bildirim", 0, 0)))
        val badged = folder(0, 0, "Klasör, 1 bildirim")
        assertTrue(LauncherView.isFolder(badged))
        assertNull(LauncherView.folderName(badged))
        assertEquals("Sosyal", LauncherView.folderName(folder(0, 0, "Sosyal, Klasör")))
        assertTrue(LauncherView.isFolder(el("Folder: Social", cell(0, 0), pkg = launcher)))
    }

    @Test
    fun `app on the visible page is found at once`() {
        val move = AppIconSearch("WhatsApp", doIt = false).at(home(1, 3, folder(0, 0), wa.copy(bounds = cell(2, 1))))
        assertTrue(move is Move.Found && !move.inFolder && move.icon.bounds == cell(2, 1))
    }

    @Test
    fun `folders on the visible page come before other pages, in reading order, then the app inside`() {
        // U-1c: the student had WhatsApp in a folder on page 1 and was first made to swipe 4 times.
        val s = AppIconSearch("WhatsApp", doIt = false)
        val f1 = folder(0, 0, "., Klasör")
        val f2 = folder(1, 0)
        val page1 = home(1, 5, f1, f2, icon("Galeri", 2, 0))

        val open1 = s.at(page1)
        assertTrue(open1 is Move.OpenFolder && open1.folder.bounds == f1.bounds && !open1.known)
        assertEquals("same screen read again gives the same move", open1, s.at(page1))
        // First folder does not hold the app: close it, then the second folder.
        assertEquals(Move.CloseFolder, s.at(openFolder(".", icon("YouTube", 0, 0))))
        val open2 = s.at(page1)
        assertTrue(open2 is Move.OpenFolder && open2.folder.bounds == f2.bounds)
        val found = s.at(openFolder("", icon("Instagram", 1, 0), wa))
        assertTrue(found is Move.Found && found.inFolder)
        // Closed again by the user: the same folder is shown as the known place.
        val again = s.at(page1)
        assertTrue(again is Move.OpenFolder && again.folder.bounds == f2.bounds && again.known)
    }

    @Test
    fun `after the visible page's folders the next page is visited and its folder opened there`() {
        val s = AppIconSearch("WhatsApp", doIt = false)
        val page1 = home(1, 3, folder(0, 0))
        assertTrue(s.at(page1) is Move.OpenFolder)
        assertEquals(Move.CloseFolder, s.at(openFolder("", icon("Saat", 0, 0))))
        assertEquals(Move.SwipePage(toRight = true, surface = LauncherSurface.HOME), s.at(page1))
        val page2 = home(2, 3, folder(2, 1, "Sosyal, Klasör"))
        val open2 = s.at(page2)
        assertTrue(open2 is Move.OpenFolder && open2.folder.bounds == cell(2, 1))
        assertEquals(Move.CloseFolder, s.at(openFolder("Sosyal", icon("YouTube", 0, 0))))
        assertEquals(Move.SwipePage(toRight = true, surface = LauncherSurface.HOME), s.at(page2))
        assertEquals(Move.OpenDrawer, s.at(home(3, 3)))
    }

    @Test
    fun `a folder the user opened on their own is matched by its name`() {
        val s = AppIconSearch("WhatsApp", doIt = false)
        val aile = folder(0, 0, "Aile, Klasör")
        val sosyal = folder(1, 0, "Sosyal, Klasör")
        val page = home(1, 1, aile, sosyal)
        val asked = s.at(page)
        assertTrue(asked is Move.OpenFolder && asked.folder.bounds == aile.bounds)
        // The user opened "Sosyal" instead; it has no WhatsApp, so "Aile" stays to be checked.
        assertEquals(Move.CloseFolder, s.at(openFolder("Sosyal", icon("YouTube", 0, 0))))
        val next = s.at(page)
        assertTrue(next is Move.OpenFolder && next.folder.bounds == aile.bounds)
        assertEquals(Move.CloseFolder, s.at(openFolder("Aile", icon("Saat", 0, 0))))
        assertEquals(Move.OpenDrawer, s.at(page))
    }

    @Test
    fun `after home pages and folders the drawer is searched, then search field or launch intent`() {
        for (doIt in listOf(false, true)) {
            val s = AppIconSearch("WhatsApp", doIt = doIt)
            assertEquals(Move.OpenDrawer, s.at(home(1, 1, icon("Saat", 0, 0))))
            assertTrue(s.at(drawer(1, 2, folder(0, 0))) is Move.OpenFolder)
            assertEquals(Move.CloseFolder, s.at(openFolder("", icon("Saat", 0, 0))))
            assertEquals(Move.SwipePage(true, LauncherSurface.DRAWER), s.at(drawer(1, 2, folder(0, 0))))
            val last = s.at(drawer(2, 2, icon("Not", 0, 0)))
            if (doIt) assertEquals(Move.LaunchIntent, last) else assertTrue(last is Move.Search)
        }
    }

    @Test
    fun `app found in the drawer`() {
        val s = AppIconSearch("WhatsApp", doIt = true)
        assertEquals(Move.OpenDrawer, s.at(home(1, 1)))
        assertTrue(s.at(drawer(1, 3, wa)) is Move.Found)
    }

    @Test
    fun `not a launcher screen means go home`() {
        assertEquals(Move.GoHome, AppIconSearch("WhatsApp", doIt = false).at(GuideFixtures.chat()))
    }

    @Test
    fun `page visits are bounded`() {
        val s = AppIconSearch("WhatsApp", doIt = true, maxPages = 3)
        var page = 1
        var swipes = 0
        while (swipes < 50) {
            val move = s.at(home(page, 20))
            if (move !is Move.SwipePage) break
            page += if (move.toRight) 1 else -1
            swipes++
        }
        assertEquals(2, swipes)
        assertEquals(Move.OpenDrawer, s.at(home(page, 20)))
    }

    // U-2 folder memory

    /** Finds WhatsApp in the second folder of page 2 and returns the place to remember. */
    private fun learnPlace(): FolderPlace {
        val s = AppIconSearch("WhatsApp", doIt = false)
        assertEquals(Move.SwipePage(true, LauncherSurface.HOME), s.at(home(1, 3)))
        val page2 = home(2, 3, folder(0, 0, "Aile, Klasör"), folder(2, 1, "Sosyal, Klasör"))
        assertTrue(s.at(page2) is Move.OpenFolder)
        assertEquals(Move.CloseFolder, s.at(openFolder("Aile", icon("Saat", 0, 0))))
        assertTrue(s.at(page2) is Move.OpenFolder)
        assertTrue(s.at(openFolder("Sosyal", wa)) is Move.Found)
        assertTrue(s.placeChanged)
        return s.place!!
    }

    @Test
    fun `the folder the app was found in is remembered without any content`() {
        val place = learnPlace()
        assertEquals(LauncherSurface.HOME, place.surface)
        assertEquals(2, place.page)
        assertEquals("Sosyal", place.name)
        assertEquals(place, FolderPlace.decode(place.encode()))
    }

    @Test
    fun `next time the remembered folder is shown at once, after swiping to its page`() {
        val s = AppIconSearch("WhatsApp", doIt = false, remembered = learnPlace())
        assertEquals("go to the remembered page first", Move.SwipePage(true, LauncherSurface.HOME), s.at(home(1, 3, folder(0, 0))))
        val open = s.at(home(2, 3, folder(0, 0, "Aile, Klasör"), folder(2, 1, "Sosyal, Klasör")))
        assertTrue(open is Move.OpenFolder && open.remembered && open.known && open.folder.bounds == cell(2, 1))
        assertTrue(s.at(openFolder("Sosyal", wa)) is Move.Found)
        assertTrue("still right: nothing to save", !s.placeChanged)
    }

    @Test
    fun `a moved or renamed folder is not trusted and the normal search runs`() {
        val place = learnPlace()
        // Another folder now stands in that cell.
        val s1 = AppIconSearch("WhatsApp", doIt = false, remembered = place)
        val page2 = home(2, 3, folder(0, 0, "Aile, Klasör"), folder(2, 1, "Oyun, Klasör"))
        val first = s1.at(page2)
        assertTrue(first is Move.OpenFolder && !first.remembered && first.folder.bounds == cell(0, 0))
        assertNull("wrong place is dropped", s1.place)
        assertTrue(s1.placeChanged)
        // The cell is empty now.
        val s2 = AppIconSearch("WhatsApp", doIt = false, remembered = place)
        assertTrue(s2.at(home(2, 3)) is Move.SwipePage)
        assertNull(s2.place)
        // The page no longer exists.
        val s3 = AppIconSearch("WhatsApp", doIt = false, remembered = place)
        assertEquals(Move.OpenDrawer, s3.at(home(1, 1)))
        assertNull(s3.place)
    }

    @Test
    fun `remembered folder without the app is dropped, and an app now on a page clears the memory`() {
        val s = AppIconSearch("WhatsApp", doIt = false, remembered = learnPlace())
        val page2 = home(2, 3, folder(2, 1, "Sosyal, Klasör"))
        assertTrue((s.at(page2) as Move.OpenFolder).remembered)
        assertEquals(Move.CloseFolder, s.at(openFolder("Sosyal", icon("YouTube", 0, 0))))
        assertNull(s.place)
        assertTrue("checked folder is not offered again", s.at(page2) is Move.SwipePage)

        val t = AppIconSearch("WhatsApp", doIt = false, remembered = learnPlace())
        assertTrue(t.at(home(1, 3, wa)) is Move.Found)
        assertNull(t.place)
        assertTrue(t.placeChanged)
    }

    @Test
    fun `broken stored values are ignored`() {
        for (bad in listOf(null, "", "x", "2|HOME|1|1|1|", "1|FOLDER|1|1|1|", "1|HOME|0|1|1|", "1|HOME|1|-1|1|", "1|HOME|a|1|1|")) {
            assertNull(bad, FolderPlace.decode(bad))
        }
        assertEquals(FolderPlace(LauncherSurface.DRAWER, 3, 5, 20, null), FolderPlace.decode("1|DRAWER|3|5|20|"))
    }

    @Test
    fun `each new launcher move is spoken even with a low loop limit`() {
        val p = PhotoGuideProgress(maxShows = 1)
        var t = 0L
        for (sig in listOf(11, 12, 13, 14)) {
            assertEquals(Say.STEP, p.observe(PhotoGuideStep.HOME, t, page = sig).say)
            t += 1_000
            assertEquals(Say.STEP, p.observe(PhotoGuideStep.APP_LIST, t, page = sig + 100).say)
            t += 1_000
        }
    }
}
