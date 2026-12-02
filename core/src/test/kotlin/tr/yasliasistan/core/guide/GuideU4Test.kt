package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.action.HandOverReason
import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.decision.SystemScreen
import tr.yasliasistan.core.guide.GuideFixtures.el
import tr.yasliasistan.core.guide.GuideFixtures.screen
import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.LabelSource
import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.screen.ScreenSnapshot

/**
 * U-4 with made-up screens shaped like the Galaxy A15 dumps (One UI, Android 16): launcher map
 * (build, merge, lookup, staleness), the consented tour, Settings from the notification panel,
 * the Settings search fallback and the slider as the last step. No real apps' data.
 */
class GuideU4Test {
    private val launcher = "com.sec.android.app.launcher"
    private val set = GuideRecipes.SETTINGS_PACKAGE
    private val sysui = GuideRecipes.SYSTEM_UI_PACKAGE

    // --- Launcher fixtures (as in AppIconSearchTest) ------------------------------------------------

    private fun cell(col: Int, row: Int) = Bounds(41 + col * 250, 694 + row * 284, 291 + col * 250, 978 + row * 284)
    private fun icon(name: String, col: Int, row: Int) = el(name, cell(col, row), "icon_container", pkg = launcher)
    private fun folder(col: Int, row: Int, label: String = "Klasör") = el(label, cell(col, row), "folder_icon_container", pkg = launcher)

    private fun dots(page: Int, count: Int, home: Boolean): List<ScreenElement> =
        (1..count).map { i ->
            el("Sayfa $i / $count. ", Bounds(440 + i * 50, 1862, 490 + i * 50, 1912), pkg = launcher).copy(selected = i == page, role = ElementRole.OTHER)
        } + if (home) listOf(el("Google Keşfet", Bounds(440, 1862, 490, 1912), pkg = launcher)) else emptyList()

    private fun home(page: Int, count: Int, vararg items: ScreenElement): ScreenSnapshot = screen(
        el("Ana ekran Sayfa $page / $count.", Bounds(41, 0, 1039, 1990), clickable = false, pkg = launcher),
        *items,
        *dots(page, count, home = true).toTypedArray(),
        icon("Telefon", 0, 5),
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

    private val chat = screen(el("Mesaj", Bounds(158, 2080, 626, 2170), "entry", role = ElementRole.TEXT_FIELD, editable = true))

    private fun view(s: ScreenSnapshot) = LauncherView.read(s)

    // --- Launcher map --------------------------------------------------------------------------------

    @Test
    fun `map keeps page icons and folder contents, a home place wins over the drawer`() {
        val map = LauncherMap()
        map.observe(view(home(2, 3, icon("Galeri", 1, 0), folder(2, 1, "Araçlar, Klasör"))), null)
        val g = map.lookup("galeri")!!
        assertEquals(LauncherSurface.HOME, g.surface)
        assertEquals(2, g.page)
        assertFalse(g.inFolder)

        val f = view(home(2, 3, folder(2, 1, "Araçlar, Klasör"))).folders[0]
        val (fx, fy) = MapEntry.cellOf(f)
        map.observe(view(openFolder("Araçlar", icon("Ayarlar", 0, 0))), FolderPlace(LauncherSurface.HOME, 2, fx, fy, "Araçlar"))
        val s = map.lookup("Ayarlar")!!
        assertTrue(s.inFolder)
        assertEquals(FolderPlace(LauncherSurface.HOME, 2, fx, fy, "Araçlar"), s.folderPlace())

        map.observe(view(drawer(1, 2, icon("Galeri", 0, 0))), null)
        assertEquals("the home place is kept", LauncherSurface.HOME, map.lookup("Galeri")!!.surface)
    }

    @Test
    fun `passive refresh drops an icon that left its page and a folder that is gone`() {
        val map = LauncherMap()
        map.put("Galeri", MapEntry(LauncherSurface.HOME, 1, 5, 20, false))
        map.put("Ayarlar", MapEntry(LauncherSurface.HOME, 1, 9, 25, true, "Araçlar"))
        map.put("Saat", MapEntry(LauncherSurface.HOME, 2, 5, 20, false))
        map.observe(view(home(1, 2, icon("Notlar", 3, 0))), null)
        assertNull(map.lookup("Galeri"))
        assertNull(map.lookup("Ayarlar"))
        assertNotNull("another page is not touched", map.lookup("Saat"))
        assertNotNull(map.lookup("Notlar"))
        // A page that cannot be read (dots moving) changes nothing.
        val moving = screen(*home(1, 2).elements.map { it.copy(selected = false) }.toTypedArray(), pkg = launcher)
        map.observe(view(moving), null)
        assertNotNull(map.lookup("Saat"))
    }

    @Test
    fun `map text round trip, bad text gives an empty map, labels cannot break lines`() {
        val map = LauncherMap(builtAt = 1234L, homePages = 3)
        map.put("Whats\tApp", MapEntry(LauncherSurface.HOME, 3, 4, 17, true, "Sosyal\nler", "com.whatsapp"))
        map.put("Ayarlar", MapEntry(LauncherSurface.DRAWER, 1, 2, 3, false))
        val back = LauncherMap.decode(map.encode())
        assertEquals(1234L, back.builtAt)
        assertEquals(3, back.homePages)
        assertEquals(2, back.entries.size)
        assertEquals(MapEntry(LauncherSurface.DRAWER, 1, 2, 3, false), back.lookup("ayarlar"))
        assertEquals("com.whatsapp", back.entries.values.first().packageName)
        assertTrue(LauncherMap.decode("garbage").isEmpty)
        assertTrue(LauncherMap.decode(null).isEmpty)
    }

    @Test
    fun `map is stale when never built, after two wrong entries, or when the page count changed`() {
        assertTrue(LauncherMap().isStale())
        val map = LauncherMap(mapOf("galeri" to MapEntry(LauncherSurface.HOME, 1, 1, 1, false), "saat" to MapEntry(LauncherSurface.HOME, 1, 2, 1, false), "x" to MapEntry(LauncherSurface.HOME, 1, 3, 1, false)), builtAt = 5, homePages = 3)
        assertFalse(map.isStale())
        assertFalse(map.isStale(view(home(1, 3))))
        assertTrue(map.isStale(view(home(1, 4))))
        map.drop("galeri")
        assertFalse(map.isStale())
        map.drop("saat")
        assertTrue(map.isStale())
    }

    // --- Search with the map ------------------------------------------------------------------------

    private fun AppIconSearch.at(s: ScreenSnapshot) = next(view(s))

    @Test
    fun `search goes straight to the map's page, then finds the icon there`() {
        val s = AppIconSearch("Galeri", doIt = false, mapped = MapEntry(LauncherSurface.HOME, 3, 0, 0, false))
        assertEquals(AppIconSearch.Move.SwipePage(true, LauncherSurface.HOME), s.at(home(1, 3, folder(0, 0))))
        assertEquals("no folder of page 2 is opened on the way", AppIconSearch.Move.SwipePage(true, LauncherSurface.HOME), s.at(home(2, 3, folder(1, 1))))
        val found = s.at(home(3, 3, icon("Galeri", 2, 2)))
        assertTrue(found is AppIconSearch.Move.Found)
        assertFalse(s.mapMiss)
    }

    @Test
    fun `search opens the map's folder first, and a wrong entry is reported`() {
        val f = folder(1, 1, "Araçlar, Klasör")
        val (x, y) = MapEntry.cellOf(f)
        val s = AppIconSearch("Ayarlar", doIt = false, mapped = MapEntry(LauncherSurface.HOME, 1, x, y, true, "Araçlar"))
        val open = s.at(home(1, 2, folder(0, 0), f))
        assertTrue(open is AppIconSearch.Move.OpenFolder && open.folder.bounds == f.bounds && open.remembered)
        // The folder does not hold it: the entry was wrong; the normal search goes on.
        assertEquals(AppIconSearch.Move.CloseFolder, s.at(openFolder("Araçlar", icon("Saat", 0, 0))))
        assertTrue(s.mapMiss)

        val wrongPage = AppIconSearch("Galeri", doIt = false, mapped = MapEntry(LauncherSurface.HOME, 1, 0, 0, false))
        wrongPage.at(home(1, 2, icon("Saat", 0, 0)))
        assertTrue("on the map's page without the icon", wrongPage.mapMiss)
    }

    @Test
    fun `the guide uses the map, refreshes it and reports a wrong entry once`() {
        val seen = ArrayList<LauncherSurface>()
        val missed = ArrayList<String>()
        val port = object : LauncherMapPort {
            override fun lookup(app: String) = MapEntry(LauncherSurface.HOME, 2, 0, 0, false)
            override fun observe(view: LauncherView, openFolder: FolderPlace?) {
                seen += view.surface
            }
            override fun missed(app: String) {
                missed += app
            }
        }
        val g = GuideExecutor(GuideRecipes.settings(SystemScreen.TEXT_SIZE), Texts, screenSize = { 1080 to 2340 }, map = port, settingsViaShade = false)
        val p1 = home(1, 2)
        g.onScreen(p1, 0)
        assertEquals("LAUNCHER:SwipePage", g.onScreen(p1, 300).say)
        val p2 = home(2, 2, icon("Saat", 0, 0))
        g.onScreen(p2, 1_000)
        g.onScreen(p2, 1_300)
        g.onScreen(p2, 1_900)
        assertEquals(listOf("Ayarlar"), missed)
        assertTrue(g.mapMissed)
        assertTrue(seen.all { it == LauncherSurface.HOME } && seen.size >= 2)
    }

    // --- Tour ----------------------------------------------------------------------------------------

    /** A made-up phone: 2 home pages (a folder on page 1), a 1-page drawer with a folder. */
    private inner class FakeLauncher {
        val f1 = folder(2, 1, "Araçlar, Klasör")
        val df = folder(3, 2)
        var surface = LauncherSurface.HOME
        var page = 2
        var openF: ScreenElement? = null
        val log = ArrayList<String>()

        fun screenNow(): ScreenSnapshot = when {
            openF?.bounds == f1.bounds -> openFolder("Araçlar", icon("Ayarlar", 0, 0), icon("Saat", 1, 0))
            openF?.bounds == df.bounds -> openFolder("", icon("Notlar", 0, 0))
            surface == LauncherSurface.HOME && page == 1 -> home(1, 2, icon("WhatsApp", 0, 0), f1)
            surface == LauncherSurface.HOME -> home(2, 2, icon("Galeri", 1, 0))
            surface == LauncherSurface.DRAWER -> drawer(1, 1, icon("WhatsApp", 0, 0), icon("Galeri", 1, 0), icon("Hesap", 2, 0), df)
            else -> chat
        }

        fun apply(m: LauncherTour.Move) {
            log += m::class.simpleName!!
            when (m) {
                LauncherTour.Move.GoHome -> { surface = LauncherSurface.HOME; page = 2; openF = null }
                is LauncherTour.Move.SwipePage -> page += if (m.toRight) 1 else -1
                is LauncherTour.Move.OpenFolder -> openF = m.folder
                LauncherTour.Move.CloseFolder -> openF = null
                LauncherTour.Move.OpenDrawer -> { surface = LauncherSurface.DRAWER; page = 1 }
                else -> Unit
            }
        }
    }

    @Test
    fun `tour visits every page and folder, maps every app and comes back to the start page`() {
        val phone = FakeLauncher().apply { surface = LauncherSurface.OTHER }
        val tour = LauncherTour(startPage = 2)
        var move: LauncherTour.Move
        var n = 0
        do {
            move = tour.next(view(phone.screenNow()))
            phone.apply(move)
        } while (move !is LauncherTour.Move.Done && move !is LauncherTour.Move.Abort && ++n < 100)
        assertEquals(LauncherTour.Move.Done(true), move)
        assertEquals("back on the start page", LauncherSurface.HOME, phone.surface)
        assertEquals(2, phone.page)
        assertEquals(2, phone.log.count { it == "OpenFolder" })
        assertEquals(phone.log.count { it == "OpenFolder" }, phone.log.count { it == "CloseFolder" })
        val map = tour.result(99L)
        assertEquals(2, map.homePages)
        assertEquals(99L, map.builtAt)
        assertEquals(MapEntry(LauncherSurface.HOME, 1, 0, 0, false).copy(cellX = MapEntry.cellOf(icon("WhatsApp", 0, 0)).first, cellY = MapEntry.cellOf(icon("WhatsApp", 0, 0)).second), map.lookup("WhatsApp"))
        val ayarlar = map.lookup("Ayarlar")!!
        assertTrue(ayarlar.inFolder)
        assertEquals("Araçlar", ayarlar.folder)
        assertEquals(1, ayarlar.page)
        assertEquals(LauncherSurface.HOME, map.lookup("Galeri")!!.surface)
        assertEquals(LauncherSurface.DRAWER, map.lookup("Hesap")!!.surface)
        assertTrue(map.lookup("Notlar")!!.inFolder)
        assertFalse(map.isStale())
    }

    @Test
    fun `tour stops when something else comes to the front and stays there`() {
        val tour = LauncherTour()
        assertEquals(LauncherTour.Move.OpenFolder::class, tour.next(view(home(1, 1, folder(0, 0)))).let { it::class })
        repeat(3) { assertEquals(LauncherTour.Move.GoHome, tour.next(view(chat))) }
        assertEquals(LauncherTour.Move.Abort, tour.next(view(chat)))
    }

    @Test
    fun `tour waits while the page cannot be read and is bounded`() {
        val tour = LauncherTour(maxMoves = 5)
        val moving = screen(*home(1, 2).elements.map { it.copy(selected = false) }.toTypedArray(), pkg = launcher)
        assertEquals(LauncherTour.Move.Hold, tour.next(view(moving)))
        var last: LauncherTour.Move = LauncherTour.Move.Hold
        repeat(30) { last = tour.next(view(moving)) }
        assertEquals(LauncherTour.Move.Done(false), last)
    }

    // --- Settings from the notification panel (B) ---------------------------------------------------

    private object Texts : GuideTexts {
        override fun tapNamed(name: String) = "TAP:$name"
        override fun tapIcon(description: String) = "ICON:$description"
        override fun tapHere() = "TAP_HERE"
        override fun longPress(words: String?) = "LONG"
        override fun type(text: String?) = "TYPE"
        override fun secretField() = "SECRET"
        override fun scroll(direction: ScrollDirection) = "SCROLL:$direction"
        override fun pressBack() = "BACK"
        override fun pressHome() = "HOME"
        override fun launcher(move: AppIconSearch.Move, app: String, firstFolder: Boolean) = "LAUNCHER:${move::class.simpleName}"
        override fun wrongTap() = "WRONG"
        override fun wrongPage() = "WRONG_PAGE"
        override fun codeScreen(ringed: Boolean) = "CODE"
        override fun scamScreen() = "SCAM"
        override fun notHere() = "NOT_HERE"
        override fun stuck() = "STUCK"
        override fun done(finalLine: String?) = "DONE"
        override fun handOver(reason: HandOverReason) = "HANDOVER"
        override fun pullShade(again: Boolean) = "PULL:$again"
        override fun tapSettingsGear() = "GEAR"
        override fun slide(kind: SliderKind) = "SLIDE:$kind"
        override fun slideWrongWay(kind: SliderKind) = "SLIDE_WRONG:$kind"
        override fun slideDone(kind: SliderKind) = "SLIDE_DONE:$kind"
        override fun searchBack() = "SEARCH_BACK"
        override fun searchTap(word: String) = "SEARCH_TAP:$word"
        override fun searchType(word: String) = "SEARCH_TYPE:$word"
    }

    private fun sys(label: String?, b: Bounds, id: String, clickable: Boolean = false) =
        el(label, b, null, clickable = clickable, pkg = sysui).copy(viewId = "$sysui:id/$id")

    private val gear = sys("Ayarlar", Bounds(915, 199, 983, 267), "settings_button", clickable = true)

    /** The panel over a chat, as a SYSTEM window's elements (the chat stays the front app). */
    private fun shade(full: Boolean) = ScreenSnapshot(
        windows = chat.windows + tr.yasliasistan.core.screen.ScreenWindow(9, tr.yasliasistan.core.screen.WindowKind.SYSTEM, sysui, active = false),
        elements = (chat.elements + listOfNotNull(sys("22:57", Bounds(68, 189, 240, 279), "header_clock"), gear.takeIf { full }))
            .mapIndexed { i, e -> e.copy(id = i + 1) },
        truncated = false,
    )

    private fun row(label: String, top: Int, clickable: Boolean = true) =
        el(label, Bounds(28, top, 1052, top + 158), role = if (clickable) ElementRole.LIST_ITEM else ElementRole.TEXT, clickable = clickable, pkg = set)
            .copy(labelSource = LabelSource.TEXT)

    private val ekranRow = row("Ekran", 1197)
    private val searchBox = el("Ara", Bounds(197, 2031, 883, 2177), null, pkg = set).copy(viewId = "$set:id/search_plate")
    private val settingsMain = screen(row("Bağlantılar", 295), ekranRow, row("Pil", 1355), searchBox, pkg = set)
    private val fontRow = row("Yazı tipi ve boyutu", 2149)
    private val title = el("Ekran", Bounds(169, 152, 328, 234), role = ElementRole.TEXT, clickable = false, pkg = set)
    private fun brightness(v: Float) =
        el("106954752", Bounds(169, 1176, 1001, 1266), null, role = ElementRole.SLIDER, clickable = false, pkg = set)
            .copy(viewId = "$set:id/brightness_seekbar", rangeValue = v)
    private fun displayPage(v: Float = 100f) = screen(title, row("Karanlık mod ayarları", 824), brightness(v), fontRow, pkg = set)
    private fun displayPart(n: Int) = screen(title, row("Ayar $n", 400), row("Başka $n", 700), pkg = set)
    private fun fontBar(value: String) =
        el(value, Bounds(163, 2016, 917, 2106), null, role = ElementRole.SLIDER, clickable = false, pkg = set).copy(viewId = "$set:id/font_size_seek_bar")
    private val larger = el("Yazı tpi boytnu artr", Bounds(917, 2016, 1007, 2106), null, role = ElementRole.ICON_BUTTON, pkg = set)
        .copy(viewId = "$set:id/font_size_seek_bar_larger_button")
    private fun fontPage(value: String) = screen(
        el("Yazı tipi ve boyutu", Bounds(169, 152, 676, 234), role = ElementRole.TEXT, clickable = false, pkg = set),
        row("Yazı tipi stili, Varsayılan", 1275),
        fontBar(value),
        larger,
        pkg = set,
    )

    private fun textSize() = GuideExecutor(GuideRecipes.settings(SystemScreen.TEXT_SIZE), Texts, screenSize = { 1080 to 2340 }, searchWords = GuideRecipes::searchWord)

    @Test
    fun `Settings is opened from the panel's gear, from any app, without the launcher`() {
        val g = textSize()
        val pull = g.onScreen(chat, 0)
        assertEquals("PULL:false", pull.say)
        assertNotNull(pull.swipe)
        assertNull(pull.ring)
        assertTrue("the arrow starts at the top edge", pull.swipe!!.start.y < 100 && pull.swipe!!.end.y > pull.swipe!!.start.y)
        assertEquals("PULL:true", g.onScreen(shade(full = false), 1_000).say)
        val ring = g.onScreen(shade(full = true), 2_000)
        assertEquals("GEAR", ring.say)
        assertEquals(gear.bounds, ring.ring)
        val main = g.onTap(UserTap(sysui, gear.bounds, "Ayarlar", gear.viewId), settingsMain, 3_000)
        assertFalse(main.wrong)
        assertEquals("TAP:Ekran", main.say)
    }

    @Test
    fun `the panel route gives way to the launcher search after a while`() {
        val g = textSize()
        g.onScreen(chat, 0)
        val h = home(1, 1, icon("Ayarlar", 0, 0))
        assertNotNull("still the panel arrow", g.onScreen(h, 10_000).swipe)
        g.onScreen(h, 50_000)
        assertEquals("LAUNCHER:Found", g.onScreen(h, 50_400).say)
    }

    // --- Real A15 labels, slider as the last step (C, D) ------------------------------------------

    @Test
    fun `A15 labels lead to the font page, the bar is ringed and a bigger value ends with congratulations`() {
        val g = textSize()
        assertEquals("TAP:Ekran", g.onScreen(settingsMain, 0).say)
        val display = g.onTap(UserTap(set, ekranRow.bounds, "Ekran", null), displayPage(), 1_000)
        assertEquals("TAP:Yazı tipi ve boyutu", display.say)
        assertEquals(fontRow.bounds, display.ring)
        val slide = g.onTap(UserTap(set, fontRow.bounds, "Yazı tipi ve boyutu", null), fontPage("2"), 2_000)
        assertEquals("SLIDE:TEXT_SIZE", slide.say)
        assertEquals(fontBar("2").bounds, slide.ring)
        assertTrue("arrow left to right along the bar", slide.swipe!!.end.x > slide.swipe!!.start.x)
        // Dragging gives no click: the same value keeps the step, silently.
        val same = g.onScreen(fontPage("2"), 2_600)
        assertNull(same.say)
        assertFalse(same.ended)
        // The "+" button also counts: not a wrong tap, the guide ends.
        val end = g.onTap(UserTap(set, larger.bounds, larger.label, larger.viewId), fontPage("3"), 3_200)
        assertTrue(end.ended)
        assertFalse(end.wrong)
        assertEquals("SLIDE_DONE:TEXT_SIZE", end.say)
    }

    @Test
    fun `a smaller value gets a hint, then a bigger one ends`() {
        val g = textSize()
        assertEquals("SLIDE:TEXT_SIZE", g.onScreen(fontPage("3"), 0).say)
        assertEquals("SLIDE_WRONG:TEXT_SIZE", g.onScreen(fontPage("2"), 600).say)
        assertNull(g.onScreen(fontPage("2"), 1_200).say)
        assertEquals("SLIDE_DONE:TEXT_SIZE", g.onScreen(fontPage("3"), 1_800).say)
    }

    @Test
    fun `brightness recipe rings the brightness bar on the Ekran page and watches its range value`() {
        val g = GuideExecutor(GuideRecipes.settings(SystemScreen.BRIGHTNESS), Texts, screenSize = { 1080 to 2340 })
        val out = g.onScreen(displayPage(100f), 0)
        assertEquals("SLIDE:BRIGHTNESS", out.say)
        assertEquals(brightness(100f).bounds, out.ring)
        assertEquals("SLIDE_DONE:BRIGHTNESS", g.onScreen(displayPage(140f), 600).say)
    }

    @Test
    fun `item not found by scrolling leads to the Settings search`() {
        val g = textSize()
        g.onScreen(settingsMain, 0)
        g.onTap(UserTap(set, ekranRow.bounds, "Ekran", null), displayPart(0), 1_000)
        assertEquals(2, g.index)
        assertEquals("SCROLL:DOWN", g.onScreen(displayPart(0), 1_000).say ?: "SCROLL:DOWN")
        g.onScreen(displayPart(1), 2_000)
        g.onScreen(displayPart(2), 3_000)
        val back = g.onScreen(displayPart(3), 4_000)
        assertEquals("SEARCH_BACK", back.say)
        // Back on the main list: the search box is ringed (the "Ekran" row is not shown again).
        val box = g.onScreen(settingsMain, 5_000)
        assertEquals("SEARCH_TAP:yazı", box.say)
        assertEquals(searchBox.bounds, box.ring)
        val field = el("Ara", Bounds(150, 120, 900, 240), null, role = ElementRole.TEXT_FIELD, editable = true, pkg = set)
        val typing = g.onTap(UserTap(set, searchBox.bounds, "Ara", searchBox.viewId), screen(field, pkg = set), 6_000)
        assertFalse(typing.wrong)
        assertEquals("SEARCH_TYPE:yazı", typing.say)
        val result = row("Yazı tipi ve boyutu, Ekran", 400)
        val results = g.onScreen(screen(field, result, pkg = set), 7_000)
        assertEquals("TAP:Yazı tipi ve boyutu", results.say)
        assertEquals(result.bounds, results.ring)
    }

    @Test
    fun `slider value comes from range info, else from a short number label`() {
        val adj = SliderAdjust(SliderKind.TEXT_SIZE, listOf("font_size_seek_bar"))
        assertEquals(3f, adj.value(fontBar("3")))
        assertEquals(7f, adj.value(fontBar("x").copy(rangeValue = 7f)))
        assertNull(adj.value(fontBar("Orta")))
        assertNull("a secret field is never a slider", adj.find(screen(fontBar("2").copy(role = ElementRole.TEXT_FIELD, secret = true), pkg = set)))
    }
}
