package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.screen.ScreenWindow
import tr.yasliasistan.core.screen.WindowKind

/**
 * U-5 device findings on the Galaxy A15 (One UI, Android 16), with made-up screens shaped like
 * the `uiautomator dump`s: tolerant menu names, Settings search in its own package, never the
 * launcher once inside Settings, window gaps, rows under the search box / navigation bar.
 */
class GuideU5Test {
    private val set = GuideRecipes.SETTINGS_PACKAGE
    private val search = "com.android.settings.intelligence"
    private val launcher = "com.sec.android.app.launcher"
    private val sysui = GuideRecipes.SYSTEM_UI_PACKAGE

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

    private fun row(label: String, top: Int, pkg: String = set) =
        el(label, Bounds(28, top, 1052, top + 158), role = ElementRole.LIST_ITEM, pkg = pkg).copy(labelSource = LabelSource.TEXT)

    private val ekranRow = row("Ekran", 1197)
    private val settingsMain = screen(row("Bağlantılar", 295), ekranRow, row("Pil", 1355), pkg = set)
    private val title = el("Ekran", Bounds(169, 152, 328, 234), role = ElementRole.TEXT, clickable = false, pkg = set)
    private val fontRow = row("Yazı tipi ve boyutu", 900)
    private val displayPage = screen(title, row("Ekran modu", 600), fontRow, pkg = set)
    private val home = screen(
        el("Ana ekran Sayfa 1 / 1.", Bounds(41, 0, 1039, 1990), clickable = false, pkg = launcher),
        el("Ayarlar", Bounds(41, 694, 291, 978), "icon_container", pkg = launcher),
        el("Telefon", Bounds(41, 2114, 291, 2398), "icon_container", pkg = launcher),
        pkg = launcher,
    )

    /** No app window at all: the moment between two Settings windows (device log 03:07:27). */
    private val between = ScreenSnapshot(
        windows = listOf(ScreenWindow(7, WindowKind.SYSTEM, sysui, active = false)),
        elements = listOf(el("Geri", Bounds(723, 2205, 962, 2340), null, pkg = sysui).copy(id = 1, windowId = 7)),
        truncated = false,
    )

    private fun textSize(viaShade: Boolean = true) =
        GuideExecutor(GuideRecipes.settings(SystemScreen.TEXT_SIZE), Texts, screenSize = { 1080 to 2340 }, settingsViaShade = viaShade)

    // --- Tolerant names (2d, 3, 4) -----------------------------------------------------------------

    @Test
    fun `model and recipe names find the A15 menu name, one-word names stay exact`() {
        val a15 = row("Yazı tipi ve boyutu", 900)
        assertTrue(LabelTap(listOf("Yazı boyutu ve stili")).matches(a15))
        assertTrue(LabelTap(listOf("Yazı tipi boyutu ve stili")).matches(a15))
        assertTrue(LabelTap(listOf("yazı tipi boyutu")).matches(a15))
        assertFalse("one word is exact", LabelTap(listOf("Ekran")).matches(row("Ekran modu", 0)))
        assertFalse("one shared word is not enough", LabelTap(listOf("Ekran modu")).matches(row("Ekran zaman aşımı", 0)))
        assertFalse("another first word", LabelTap(listOf("Kalın yazı tipi")).matches(row("Yazı tipi stili", 0)))
    }

    @Test
    fun `a short saved route is completed with the missing offline item, other ways stay as they are`() {
        assertEquals(listOf("Ekran", "Yazı tipi ve boyutu"), SettingsRoutes.completed(RouteGoal.TEXT_SIZE, listOf("Ekran")))
        assertEquals(
            listOf("Ekran", "Yazı boyutu ve stili"),
            SettingsRoutes.completed(RouteGoal.TEXT_SIZE, listOf("Ekran", "Yazı boyutu ve stili")),
        )
        assertEquals(
            listOf("Erişilebilirlik", "Görünürlük"),
            SettingsRoutes.completed(RouteGoal.TEXT_SIZE, listOf("Erişilebilirlik", "Görünürlük")),
        )
        // The route step also knows the phone's own name.
        val steps = SettingsRoutes.stepsOf(RouteGoal.TEXT_SIZE, listOf("Ekran", "Yazı boyutu ve stili"))
        assertTrue((steps[2].planner as LabelTap).matches(row("Yazı tipi ve boyutu", 900)))
    }

    @Test
    fun `the guide rings the A15 font row for a model route name`() {
        val g = GuideExecutor(SettingsRoutes.stepsOf(RouteGoal.TEXT_SIZE, listOf("Ekran", "Yazı boyutu ve stili")), Texts, screenSize = { 1080 to 2340 })
        val out = g.onScreen(displayPage, 0)
        assertEquals("TAP:Yazı tipi ve boyutu", out.say)
        assertEquals(fontRow.bounds, out.ring)
    }

    // --- Never the launcher once inside Settings (2d) ---------------------------------------------

    @Test
    fun `the Settings search package is still Settings`() {
        assertTrue(GuideRecipes.isSettings(search))
        assertTrue(GuideRecipes.samePlace(search, set))
        assertFalse(GuideRecipes.samePlace(launcher, set))
        val g = textSize()
        g.onScreen(displayPage, 0)
        val result = row("Yazı tipi ve boyutu", 449, pkg = search)
        val results = screen(el("Ara", Bounds(150, 120, 900, 240), null, role = ElementRole.TEXT_FIELD, editable = true, pkg = search), result, pkg = search)
        g.onScreen(results, 1_000) // the item moved: one read to see it stand still
        val out = g.onScreen(results, 1_400)
        assertFalse(out.say.orEmpty().startsWith("PULL") || out.say.orEmpty().startsWith("LAUNCHER"))
        assertEquals(result.bounds, out.ring)
    }

    @Test
    fun `after Settings the launcher is never searched, however long it takes`() {
        val g = textSize()
        g.onScreen(settingsMain, 0)
        val says = listOf(1_000L, 50_000L, 100_000L, 200_000L).mapNotNull { g.onScreen(home, it).say }
        assertTrue(says.isNotEmpty())
        assertTrue("only the panel: $says", says.all { it.startsWith("PULL") })
        // Also when the panel route is switched off: never launcher moves (no "go home", no folders).
        val h = textSize(viaShade = false)
        h.onScreen(settingsMain, 0)
        listOf(1_000L, 1_400L, 90_000L, 90_400L).forEach { t -> assertFalse(h.onScreen(home, t).say.orEmpty().startsWith("LAUNCHER")) }
    }

    @Test
    fun `before Settings was reached the launcher may still be used`() {
        val g = textSize(viaShade = false)
        g.onScreen(home, 0) // the launcher must stand still for one read first
        assertEquals("LAUNCHER:Found", g.onScreen(home, 400).say)
    }

    @Test
    fun `a Settings row that opened another app's page asks for one step back`() {
        val g = textSize()
        g.onScreen(settingsMain, 0)
        val launcherSettings = screen(
            el("Ana ekran", Bounds(169, 152, 448, 234), role = ElementRole.TEXT, clickable = false, pkg = launcher),
            row("Uygulama etiketlerini göster", 1162, pkg = launcher),
            pkg = launcher,
        )
        assertEquals("WRONG_PAGE", g.onScreen(launcherSettings, 1_000).say)
    }

    // --- Window gaps (1 and 2) ----------------------------------------------------------------------

    @Test
    fun `no app window - nothing is judged or said, the step stays`() {
        val g = textSize()
        g.onScreen(settingsMain, 0)
        val before = g.index
        val out = g.onScreen(between, 500)
        assertTrue(out.settling)
        assertNull(out.say)
        assertEquals(before, g.index)
        assertEquals("TAP:Yazı tipi ve boyutu", g.onScreen(displayPage, 900).say)
    }

    @Test
    fun `after the gear tap the closing panel is not a reason for other advice`() {
        val g = textSize()
        val chat = screen(el("Mesaj", Bounds(158, 2080, 626, 2170), "entry", role = ElementRole.TEXT_FIELD, editable = true))
        g.onScreen(chat, 0)
        val gear = el("Ayarlar", Bounds(915, 199, 983, 267), null, pkg = sysui).copy(viewId = "$sysui:id/settings_button")
        val shade = ScreenSnapshot(
            windows = chat.windows + ScreenWindow(9, WindowKind.SYSTEM, sysui, active = false),
            elements = (chat.elements + gear.copy(windowId = 9)).mapIndexed { i, e -> e.copy(id = i + 1) },
            truncated = false,
        )
        assertEquals("GEAR", g.onScreen(shade, 1_000).say)
        val closing = g.onTap(UserTap(sysui, gear.bounds, "Ayarlar", gear.viewId), home, 2_000)
        assertTrue(closing.settling)
        assertNull(closing.say)
        assertEquals("TAP:Ekran", g.onScreen(settingsMain, 3_000).say)
    }

    // --- Rows half hidden (2c) ----------------------------------------------------------------------

    @Test
    fun `a row under the floating search box is scrolled up first, then ringed`() {
        val g = textSize()
        val hidden = row("Ekran", 2084)
        val box = el("Ara", Bounds(197, 2031, 883, 2177), null, pkg = set).copy(viewId = "$set:id/search_plate")
        val out = g.onScreen(screen(row("Bildirimler", 1900), hidden, box, pkg = set), 0)
        assertEquals("SCROLL:DOWN", out.say)
        assertNull(out.ring)
        val shown = g.onScreen(screen(row("Bildirimler", 1100), row("Ekran", 1284), box, pkg = set), 1_000)
        assertEquals("TAP:Ekran", shown.say)
    }

    @Test
    fun `a row under the navigation bar or a pinned title counts as hidden, a row's own switch does not`() {
        val nav = el("Ana sayfa", Bounds(420, 2205, 659, 2340), null, pkg = sysui).copy(windowId = 7)
        val withNav = ScreenSnapshot(
            windows = listOf(ScreenWindow(1, WindowKind.APPLICATION, set, active = true), ScreenWindow(7, WindowKind.SYSTEM, sysui, active = false)),
            elements = listOf(row("Yazı tipi ve boyutu", 2149), nav).mapIndexed { i, e -> e.copy(id = i + 1) },
            truncated = false,
        )
        assertEquals(ScrollDirection.DOWN, GuideGeometry.hiddenUnder(Bounds(28, 2149, 1052, 2307), 1, withNav, 2340))
        val back = el("Yukarı gezinir", Bounds(0, 103, 1080, 283), null, pkg = set)
        val top = screen(back, row("Karanlık mod ayarları", 200), pkg = set)
        assertEquals(ScrollDirection.UP, GuideGeometry.hiddenUnder(Bounds(28, 200, 1052, 358), 1, top, 2340))
        val sw = el(null, Bounds(500, 1220, 590, 1300), null, role = ElementRole.SWITCH, pkg = set)
        assertNull(GuideGeometry.hiddenUnder(ekranRow.bounds, 1, screen(ekranRow, sw, pkg = set), 2340))
    }

    // --- Moving list, saved route -------------------------------------------------------------------

    @Test
    fun `a ring waits while its item still glides`() {
        val g = textSize()
        g.onScreen(settingsMain, 0)
        val moved = screen(row("Bağlantılar", 95), row("Ekran", 997), row("Pil", 1155), pkg = set)
        assertTrue(g.onScreen(moved, 600).settling)
        assertEquals(Bounds(28, 997, 1052, 1155), g.onScreen(moved, 1_200).ring)
    }

    @Test
    fun `the goal reports every route item passed, with the names the phone shows`() {
        val goal = mutableListOf<List<String>?>()
        val g = GuideExecutor(
            SettingsRoutes.stepsOf(RouteGoal.TEXT_SIZE, listOf("Ekran", "Yazı boyutu ve stili")), Texts,
            screenSize = { 1080 to 2340 }, settingsViaShade = false, onGoal = { goal += it },
        )
        g.onScreen(settingsMain, 0)
        g.onTap(UserTap(set, ekranRow.bounds, "Ekran", null), displayPage, 1_000)
        val bar = el("2", Bounds(163, 2016, 917, 2106), null, role = ElementRole.SLIDER, clickable = false, pkg = set)
            .copy(viewId = "$set:id/font_size_seek_bar")
        // The user reached the font page another way (no tap on the ringed row was seen).
        g.onScreen(screen(el("Yazı tipi ve boyutu", Bounds(169, 152, 676, 234), role = ElementRole.TEXT, clickable = false, pkg = set), bar, pkg = set), 2_000)
        assertEquals(1, goal.size)
        assertEquals(2, goal[0]!!.size)
        assertEquals("Ekran", goal[0]!![0])
        assertTrue(LabelTap(listOf(goal[0]!![1])).matches(fontRow))
    }
}
