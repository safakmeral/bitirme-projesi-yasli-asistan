package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.action.HandOverReason
import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.guide.AppIconSearch.Move
import tr.yasliasistan.core.guide.GuideFixtures.el
import tr.yasliasistan.core.guide.GuideFixtures.screen
import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.decision.SystemScreen

/**
 * U-3 with made-up One UI-like launcher screens (generic app names): page reading from the page
 * dots (the container label stays "Sayfa 1 / 3" after a swipe on One UI), swipe direction to the
 * remembered folder, re-derived moves after a wrong-way swipe (bounded), and waiting for a still
 * launcher before ringing / speaking, with one sentence per target.
 */
class LauncherSettleTest {
    private val launcher = "com.sec.android.app.launcher"

    private fun cell(col: Int, row: Int, dx: Int = 0) = Bounds(41 + col * 250 + dx, 694 + row * 284, 291 + col * 250 + dx, 978 + row * 284)

    private fun icon(name: String, b: Bounds) = el(name, b, "icon_container", pkg = launcher)

    private fun folder(col: Int, row: Int, label: String = "., Klasör", dx: Int = 0) =
        el(label, cell(col, row, dx), "folder_icon_container", pkg = launcher)

    /** [selected] = the dot shown as current (null = none); the container always says page 1 (One UI). */
    private fun home(selected: Int?, count: Int, vararg items: ScreenElement): ScreenSnapshot = screen(
        el("Ana ekran Sayfa 1 / $count., Varsayılan sayfa", Bounds(41, 0, 1039, 1990), clickable = false, pkg = launcher),
        *items,
        *(1..count).map { i ->
            el("Sayfa $i / $count. ", Bounds(440 + i * 50, 1862, 490 + i * 50, 1912), clickable = false, pkg = launcher)
                .copy(selected = i == selected, role = ElementRole.OTHER)
        }.toTypedArray(),
        icon("Telefon", cell(0, 5)),
        pkg = launcher,
    )

    private fun openFolder(vararg apps: ScreenElement) = screen(
        el(".", Bounds(68, 359, 1013, 486), "folder_title", role = ElementRole.TEXT_FIELD, editable = true, pkg = launcher),
        el("Uygulamaları klasöre ekle", Bounds(797, 716, 881, 800), "add_apps", pkg = launcher),
        *apps,
        pkg = launcher,
    )

    private fun view(s: ScreenSnapshot) = LauncherView.read(s)

    private val remembered = FolderPlace(LauncherSurface.HOME, 1, 166 / 40, 836 / 40, ".")

    // --- Page reading ----------------------------------------------------------------------------

    @Test
    fun `the selected page dot wins over the container label that One UI leaves at page 1`() {
        assertEquals(2, view(home(2, 3)).page)
        assertEquals(3, view(home(3, 3)).page)
        assertEquals(3, view(home(3, 3)).pageCount)
    }

    @Test
    fun `no selected dot means the page is unknown, not page 1`() {
        assertEquals(0, view(home(null, 3)).page)
        assertEquals(3, view(home(null, 3)).pageCount)
    }

    @Test
    fun `without dots the container label is used`() {
        val s = screen(el("Ana ekran Sayfa 2 / 2.", Bounds(41, 0, 1039, 1990), clickable = false, pkg = launcher), pkg = launcher)
        assertEquals(2, view(s).page)
    }

    // --- Swipe direction to the remembered folder -------------------------------------------------

    @Test
    fun `from a page on the right the guide asks for the page on the left, and the other way round`() {
        assertEquals(Move.SwipePage(false, LauncherSurface.HOME), AppIconSearch("WhatsApp", false, remembered = remembered).next(view(home(3, 3))))
        assertEquals(Move.SwipePage(false, LauncherSurface.HOME), AppIconSearch("WhatsApp", false, remembered = remembered).next(view(home(2, 3))))
        val onThree = remembered.copy(page = 3)
        assertEquals(Move.SwipePage(true, LauncherSurface.HOME), AppIconSearch("WhatsApp", false, remembered = onThree).next(view(home(1, 3))))
    }

    @Test
    fun `a folder read a few pixels into the page animation still matches the remembered place`() {
        val s = AppIconSearch("WhatsApp", false, remembered = remembered)
        val move = s.next(view(home(1, 3, folder(0, 0, dx = -20))))
        assertTrue(move is Move.OpenFolder && move.remembered)
        assertFalse(s.placeChanged)
    }

    @Test
    fun `a wrong-way swipe gets the move re-derived from the new page`() {
        val s = AppIconSearch("WhatsApp", false, remembered = remembered)
        assertEquals(Move.SwipePage(false, LauncherSurface.HOME), s.next(view(home(2, 3))))
        // The user swiped the other way: still to the left, now from page 3.
        assertEquals(Move.SwipePage(false, LauncherSurface.HOME), s.next(view(home(3, 3))))
        val back = s.next(view(home(1, 3, folder(0, 0))))
        assertTrue(back is Move.OpenFolder && back.remembered)
    }

    @Test
    fun `an unreadable page keeps the last move instead of guessing page 1`() {
        val s = AppIconSearch("WhatsApp", false, remembered = remembered)
        val first = s.next(view(home(3, 3)))
        assertEquals(first, s.next(view(home(null, 3))))
        assertFalse(s.placeChanged)
    }

    @Test
    fun `turning back and forth is bounded`() {
        val middle = remembered.copy(page = 2)
        val s = AppIconSearch("WhatsApp", false, remembered = middle)
        var last: Move? = null
        repeat(20) { i -> last = s.next(view(home(if (i % 2 == 0) 1 else 3, 3))) }
        assertTrue("remembered page dropped after the turnarounds", s.placeChanged)
        assertNull(s.place)
        assertFalse("the page search stopped", last is Move.SwipePage)
    }

    // --- Waiting for a still launcher --------------------------------------------------------------

    private fun folderOpen(b: Bounds) = view(openFolder(icon("WhatsApp", b)))

    @Test
    fun `a view is used only after it stood still between two reads`() {
        val g = LauncherSettle()
        val v = folderOpen(cell(1, 1))
        assertFalse(g.settled(v, 0))
        assertTrue(g.settled(v, 300))
        assertTrue(g.settled(v, 600))
    }

    @Test
    fun `growing and moving icons are waited for, up to a limit`() {
        val g = LauncherSettle()
        val frames = listOf(Bounds(60, 700, 200, 840), Bounds(150, 750, 330, 930), Bounds(260, 800, 490, 1030), Bounds(300, 820, 530, 1050))
        frames.forEachIndexed { i, b -> assertFalse("frame $i", g.settled(folderOpen(b), i * 300L)) }
        assertTrue(g.settled(folderOpen(Bounds(300, 820, 530, 1050)), 1_200))
        // Never still (a live widget): accepted after the max wait.
        val h = LauncherSettle()
        var ok = false
        for (i in 0..5) ok = h.settled(folderOpen(Bounds(i * 30, 700, 200 + i * 30, 900)), i * 300L)
        assertTrue(ok)
    }

    @Test
    fun `a few pixels of jitter count as still, an unknown page does not`() {
        val g = LauncherSettle()
        g.settled(folderOpen(Bounds(300, 820, 530, 1050)), 0)
        assertTrue(g.settled(folderOpen(Bounds(303, 822, 532, 1051)), 300))
        val h = LauncherSettle()
        h.settled(view(home(null, 3)), 0)
        assertFalse(h.settled(view(home(null, 3)), 300))
        assertTrue(LauncherSettle().settled(LauncherView(LauncherSurface.OTHER, 0, 0, emptyList(), emptyList(), null, null), 0))
    }

    @Test
    fun `the signature of a found icon does not change while it moves`() {
        val a = folderOpen(Bounds(150, 750, 330, 930))
        val b = folderOpen(Bounds(300, 820, 530, 1050))
        assertEquals(
            LauncherMoves.signature(a, Move.Found(a.icons[0], true)),
            LauncherMoves.signature(b, Move.Found(b.icons[0], true)),
        )
        val h = view(home(1, 3))
        assertNotEquals(
            LauncherMoves.signature(h, Move.SwipePage(true, LauncherSurface.HOME)),
            LauncherMoves.signature(h, Move.SwipePage(false, LauncherSurface.HOME)),
        )
    }

    // --- The generic guide: one sentence per target ------------------------------------------------

    private object Texts : GuideTexts {
        override fun tapNamed(name: String) = "TAP:$name"
        override fun tapIcon(description: String) = "ICON:$description"
        override fun tapHere() = "TAP_HERE"
        override fun longPress(words: String?) = "LONG"
        override fun type(text: String?) = "TYPE"
        override fun secretField() = "SECRET"
        override fun scroll(direction: ScrollDirection) = "SCROLL"
        override fun pressBack() = "BACK"
        override fun pressHome() = "HOME"
        override fun launcher(move: Move, app: String, firstFolder: Boolean) = "LAUNCHER:${move::class.simpleName}"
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

    @Test
    fun `while the folder opens the icon is ringed and named once, after it stood still`() {
        val g = GuideExecutor(GuideRecipes.settings(SystemScreen.TEXT_SIZE), Texts, screenSize = { 1080 to 2340 }, settingsViaShade = false)
        val homePage = home(1, 1, folder(0, 0))
        assertTrue(g.onScreen(homePage, 0).settling)
        assertEquals("LAUNCHER:OpenFolder", g.onScreen(homePage, 300).say)

        val frames = listOf(
            Bounds(60, 700, 200, 840), Bounds(150, 750, 330, 930), Bounds(260, 800, 490, 1030),
            Bounds(300, 820, 530, 1050), Bounds(300, 820, 530, 1050), Bounds(300, 820, 530, 1050),
            Bounds(304, 818, 534, 1048), Bounds(320, 830, 550, 1060), Bounds(320, 830, 550, 1060), Bounds(320, 830, 550, 1060),
        )
        val outs = frames.mapIndexed { i, b -> g.onScreen(openFolder(icon("Ayarlar", b)), 1_000 + i * 300L) }
        val said = outs.mapNotNull { it.say }
        assertEquals(listOf("LAUNCHER:Found"), said)
        val first = outs.indexOfFirst { it.say != null }
        assertEquals("spoken only once the icon stood still", 4, first)
        assertTrue(outs.take(first).all { it.ring == null && it.settling })
        assertEquals("the ring follows a later small move", Bounds(320, 830, 550, 1060), outs.last().ring)
    }
}
