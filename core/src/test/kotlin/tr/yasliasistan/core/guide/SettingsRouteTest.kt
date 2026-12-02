package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.action.HandOverReason
import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.guide.GuideFixtures.el
import tr.yasliasistan.core.guide.GuideFixtures.screen
import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.LabelSource
import tr.yasliasistan.core.screen.ScreenSnapshot

/**
 * U-4 text-size route: recipe first (no model call), then one route question, then offline; each
 * label is checked on the live screen; fallback order scroll -> Settings search -> one screen
 * question; a route that reached the goal is saved only with the recipe consent.
 */
class SettingsRouteTest {
    private val set = GuideRecipes.SETTINGS_PACKAGE
    private val device = DeviceInfo("samsung", "SM-A155F", "16", "One UI 8.0")

    private class Store : RouteRecipeStore {
        val saved = HashMap<String, List<String>>()
        override fun load(goal: RouteGoal, deviceKey: String) = saved["${goal.key}/$deviceKey"]
        override fun save(goal: RouteGoal, deviceKey: String, labels: List<String>) {
            saved["${goal.key}/$deviceKey"] = labels
        }
    }

    private class CountingAsker(private val answer: List<String>?) : RouteAsker {
        var calls = 0
        override fun route(goal: RouteGoal, device: DeviceInfo): List<String>? {
            calls++
            return answer
        }
    }

    // --- Route choice and recipes ---------------------------------------------------------------

    @Test
    fun `model route is used when there is no recipe, labels are cleaned`() {
        val asker = CountingAsker(listOf("Ayarlar", "Ekran", "  Yazı tipi ve boyutu ", "Ekran", "[KISI_1]"))
        val route = SettingsRoutes(device, asker, Store()) { true }.route(RouteGoal.TEXT_SIZE)
        assertEquals(RouteSource.MODEL, route.source)
        assertEquals(listOf("Ekran", "Yazı tipi ve boyutu"), route.labels)
        assertEquals(1, asker.calls)
        assertTrue("ends on the slider", route.steps[route.steps.size - 2].planner is SliderAdjust)
    }

    @Test
    fun `no model answer or no asker gives the offline A15 route`() {
        val none = SettingsRoutes(device, CountingAsker(null), Store()) { true }.route(RouteGoal.TEXT_SIZE)
        assertEquals(RouteSource.OFFLINE, none.source)
        assertEquals(RouteSource.OFFLINE, SettingsRoutes(device, null, Store()) { true }.route(RouteGoal.TEXT_SIZE).source)
    }

    @Test
    fun `a successful model route is saved and the next time reused without a model call`() {
        val store = Store()
        val first = SettingsRoutes(device, CountingAsker(listOf("Ekran", "Yazı tipi ve boyutu")), store) { true }
        val route = first.route(RouteGoal.TEXT_SIZE)
        first.saveSuccess(route, listOf("Ekran", "Yazı tipi ve boyutu"))

        val asker = CountingAsker(listOf("Başka"))
        val again = SettingsRoutes(device, asker, store) { true }.route(RouteGoal.TEXT_SIZE)
        assertEquals(RouteSource.RECIPE, again.source)
        assertEquals(listOf("Ekran", "Yazı tipi ve boyutu"), again.labels)
        assertEquals("no model call for a saved route (FG-43)", 0, asker.calls)

        val otherPhone = SettingsRoutes(device.copy(android = "17"), CountingAsker(null), store) { true }.route(RouteGoal.TEXT_SIZE)
        assertEquals("a system update may move the menus", RouteSource.OFFLINE, otherPhone.source)
    }

    @Test
    fun `nothing is saved without the recipe consent, nor for an offline or recipe route`() {
        val store = Store()
        val noConsent = SettingsRoutes(device, CountingAsker(listOf("Ekran")), store) { false }
        noConsent.saveSuccess(noConsent.route(RouteGoal.TEXT_SIZE), listOf("Ekran"))
        assertTrue(store.saved.isEmpty())

        val offline = SettingsRoutes(device, null, store) { true }
        offline.saveSuccess(offline.route(RouteGoal.TEXT_SIZE), listOf("Ekran"))
        assertTrue(store.saved.isEmpty())
    }

    // --- Route, then verify on the live screen, with the fallback order ---------------------------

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
        override fun launcher(move: AppIconSearch.Move, app: String, firstFolder: Boolean) = "LAUNCHER"
        override fun wrongTap() = "WRONG"
        override fun wrongPage() = "WRONG_PAGE"
        override fun codeScreen(ringed: Boolean) = "CODE"
        override fun scamScreen() = "SCAM"
        override fun notHere() = "NOT_HERE"
        override fun stuck() = "STUCK"
        override fun done(finalLine: String?) = "DONE"
        override fun handOver(reason: HandOverReason) = "HANDOVER"
        override fun pullShade(again: Boolean) = "PULL"
        override fun tapSettingsGear() = "GEAR"
        override fun slide(kind: SliderKind) = "SLIDE:$kind"
        override fun slideWrongWay(kind: SliderKind) = "SLIDE_WRONG"
        override fun slideDone(kind: SliderKind) = "SLIDE_DONE"
        override fun searchBack() = "SEARCH_BACK"
        override fun searchTap(word: String) = "SEARCH_TAP:$word"
        override fun searchType(word: String) = "SEARCH_TYPE:$word"
    }

    private fun row(label: String, top: Int) =
        el(label, Bounds(28, top, 1052, top + 158), role = ElementRole.LIST_ITEM, pkg = set).copy(labelSource = LabelSource.TEXT)

    private val ekranRow = row("Ekran", 1197)
    private val searchBox = el("Ara", Bounds(197, 2031, 883, 2177), null, pkg = set).copy(viewId = "$set:id/search_plate")
    private val settingsMain = screen(row("Bağlantılar", 295), ekranRow, row("Pil", 1355), searchBox, pkg = set)
    private val title = el("Ekran", Bounds(169, 152, 328, 234), role = ElementRole.TEXT, clickable = false, pkg = set)
    private fun displayPart(n: Int) = screen(title, row("Ayar $n", 400), row("Başka $n", 700), pkg = set)
    /** A name no route item stands for (U-5: "Yazı boyutu ve stili" now matches the route by itself). */
    private val fontRowOther = row("Metin görünümü", 900)
    private val fontBar = el("2", Bounds(163, 2016, 917, 2106), null, role = ElementRole.SLIDER, clickable = false, pkg = set)
        .copy(viewId = "$set:id/font_size_seek_bar")
    private val fontPage = screen(el("Yazı boyutu ve stili", Bounds(169, 152, 676, 234), role = ElementRole.TEXT, clickable = false, pkg = set), fontBar, pkg = set)

    private fun guide(asked: MutableList<ScreenSnapshot>, answer: String?, goal: MutableList<List<String>?>): GuideExecutor {
        val route = SettingsRoutes.stepsOf(RouteGoal.TEXT_SIZE, listOf("Ekran", "Yazı tipi ve boyutu"))
        return GuideExecutor(
            route, Texts, screenSize = { 1080 to 2340 },
            searchWords = { if (it.inPackage == set) RouteGoal.TEXT_SIZE.searchWord else null },
            settingsViaShade = false,
            stepAsker = { s -> asked += s; answer },
            onGoal = { goal += it },
        )
    }

    @Test
    fun `route labels are shown only when on the screen, and the goal reports the labels tapped`() {
        val asked = mutableListOf<ScreenSnapshot>()
        val goal = mutableListOf<List<String>?>()
        val g = guide(asked, null, goal)
        assertEquals("TAP:Ekran", g.onScreen(settingsMain, 0).say)
        val display = screen(title, row("Yazı tipi ve boyutu", 900), pkg = set)
        val next = g.onTap(UserTap(set, ekranRow.bounds, "Ekran", null), display, 1_000)
        assertEquals("TAP:Yazı tipi ve boyutu", next.say)
        val font = row("Yazı tipi ve boyutu", 900)
        assertEquals("SLIDE:TEXT_SIZE", g.onTap(UserTap(set, font.bounds, font.label, null), fontPage, 2_000).say)
        assertEquals(listOf(listOf("Ekran", "Yazı tipi ve boyutu")), goal)
        assertTrue("no model question on the way", asked.isEmpty())
    }

    @Test
    fun `missing label - scroll first, then the Settings search, then one model question`() {
        val asked = mutableListOf<ScreenSnapshot>()
        val goal = mutableListOf<List<String>?>()
        val g = guide(asked, "Metin görünümü", goal)
        g.onScreen(settingsMain, 0)
        g.onTap(UserTap(set, ekranRow.bounds, "Ekran", null), displayPart(0), 1_000)
        // 1) scroll
        assertEquals("SCROLL:DOWN", g.onScreen(displayPart(0), 1_000).say ?: "SCROLL:DOWN")
        g.onScreen(displayPart(1), 2_000)
        g.onScreen(displayPart(2), 3_000)
        // 2) the Settings search
        assertEquals("SEARCH_BACK", g.onScreen(displayPart(3), 4_000).say)
        assertTrue("no model question before the search", asked.isEmpty())
        // 3) the search did not lead there: one masked question about this screen
        val withOther = screen(title, row("Ayar 4", 400), fontRowOther, pkg = set)
        val shown = g.onScreen(withOther, 60_000)
        assertEquals(1, asked.size)
        assertEquals("TAP:Metin görünümü", shown.say)
        assertEquals(fontRowOther.bounds, shown.ring)
        // The same page is not asked again.
        g.onScreen(withOther, 60_600)
        assertEquals(1, asked.size)
    }

    @Test
    fun `a model answer that is not on the screen is not shown`() {
        val asked = mutableListOf<ScreenSnapshot>()
        val g = guide(asked, "Uydurma ayar", mutableListOf())
        g.onScreen(settingsMain, 0)
        g.onTap(UserTap(set, ekranRow.bounds, "Ekran", null), displayPart(0), 1_000)
        (0..3).forEach { g.onScreen(displayPart(it), 1_000L + it * 1_000) }
        val out = g.onScreen(displayPart(5), 60_000)
        assertEquals(1, asked.size)
        assertFalse(out.say?.contains("Uydurma") == true)
        assertNull(out.ring)
    }

    @Test
    fun `without the cloud the guide never asks and keeps scrolling`() {
        val g = GuideExecutor(
            SettingsRoutes.offline(RouteGoal.TEXT_SIZE), Texts, screenSize = { 1080 to 2340 },
            searchWords = GuideRecipes::searchWord, settingsViaShade = false,
        )
        assertEquals("TAP:Ekran", g.onScreen(settingsMain, 0).say)
    }

    @Test
    fun `device line and key carry only build values`() {
        assertEquals("samsung SM-A155F, Android 16, One UI 8.0", device.describe())
        assertEquals("Pixel 8, Android 15", DeviceInfo("Pixel", "8", "15", null).describe())
        assertFalse(device.key == device.copy(skin = "One UI 8.5").key)
    }
}
