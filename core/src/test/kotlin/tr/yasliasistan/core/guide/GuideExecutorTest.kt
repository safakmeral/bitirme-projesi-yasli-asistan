package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.action.ElementRef
import tr.yasliasistan.core.action.HandOverReason
import tr.yasliasistan.core.action.ScreenAction
import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.action.StepPlanner
import tr.yasliasistan.core.action.TaskStep
import tr.yasliasistan.core.clarify.ClarificationEngine
import tr.yasliasistan.core.decision.SystemScreen
import tr.yasliasistan.core.guide.GuideFixtures.el
import tr.yasliasistan.core.guide.GuideFixtures.screen
import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.LabelSource
import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.screen.ScreenSnapshot

/**
 * G-41 "Ben yapayım" executor with fake screen and click-event sequences (made-up One UI-like
 * Settings / launcher / message screens; no real data). The assistant only rings and speaks.
 */
class GuideExecutorTest {
    private val set = GuideRecipes.SETTINGS_PACKAGE
    private val launcher = "com.sec.android.app.launcher"

    private object Texts : GuideTexts {
        override fun tapNamed(name: String) = "TAP:$name"
        override fun tapIcon(description: String) = "ICON:$description"
        override fun tapHere() = "TAP_HERE"
        override fun longPress(words: String?) = "LONG:$words"
        override fun type(text: String?) = "TYPE:$text"
        override fun secretField() = "SECRET"
        override fun scroll(direction: ScrollDirection) = "SCROLL:$direction"
        override fun pressBack() = "BACK"
        override fun pressHome() = "HOME"
        override fun launcher(move: AppIconSearch.Move, app: String, firstFolder: Boolean) = "LAUNCHER:${move::class.simpleName}:$app"
        override fun wrongTap() = "WRONG"
        override fun wrongPage() = "WRONG_PAGE"
        override fun codeScreen(ringed: Boolean) = "CODE:$ringed"
        override fun scamScreen() = "SCAM"
        override fun notHere() = "NOT_HERE"
        override fun stuck() = "STUCK"
        override fun done(finalLine: String?) = "DONE:$finalLine"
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

    // --- Made-up screens ---------------------------------------------------------------------

    private fun row(label: String, top: Int, clickable: Boolean = true, pkg: String = set) =
        el(label, Bounds(0, top, 1080, top + 150), role = if (clickable) ElementRole.LIST_ITEM else ElementRole.TEXT, clickable = clickable, pkg = pkg)
            .copy(labelSource = LabelSource.TEXT, heading = !clickable && top < 400)

    private val more = el("Diğer seçenekler", Bounds(950, 100, 1050, 200), role = ElementRole.ICON_BUTTON, pkg = set)
    private val lockRow = row("Ekran kilidi ve güvenlik", 500)
    private val displayRow = row("Ekran, Parlaklık, Göz konforu kalkanı", 700)
    private val connectionsRow = row("Bağlantılar, Wi-Fi, Bluetooth", 900)
    private val fontRow = row("Yazı tipi boyutu ve stili", 1300)

    private fun page(vararg e: ScreenElement, pkg: String = set) = screen(*e, pkg = pkg)

    private val settingsMain = page(row("Ayarlar", 150, clickable = false), more, lockRow, displayRow, connectionsRow)
    private val displayPage = page(row("Ekran", 150, clickable = false), row("Göz konforu kalkanı", 700), fontRow)
    private val displayNoFont = page(row("Ekran", 150, clickable = false), row("Göz konforu kalkanı", 700))
    private fun fontBar(value: String) =
        el(value, Bounds(163, 2016, 917, 2106), "font_size_seek_bar", role = ElementRole.SLIDER, clickable = false, pkg = set)
    private fun fontPageAt(value: String) = page(row("Yazı tipi boyutu ve stili", 150, clickable = false), fontBar(value))
    private val fontPage = fontPageAt("2")
    private val connectionsPage = page(row("Bağlantılar", 150, clickable = false), row("Wi-Fi", 500), row("Bluetooth", 700))

    private val settingsIcon = el("Ayarlar", Bounds(291, 694, 541, 978), "icon_container", pkg = launcher)
    private val home = screen(
        el("Ana ekran Sayfa 1 / 1.", Bounds(41, 0, 1039, 1990), clickable = false, pkg = launcher),
        settingsIcon,
        el("Google Keşfet", Bounds(440, 1862, 490, 1912), pkg = launcher),
        pkg = launcher,
    )

    private fun tapOn(e: ScreenElement) = UserTap(e.packageName, e.bounds, e.label, e.viewId)

    // These tests follow the launcher route to Settings (U-4 shade route: GuideU4Test).
    private fun textSize() =
        GuideExecutor(GuideRecipes.settings(SystemScreen.TEXT_SIZE), Texts, finalLine = "FINAL", screenSize = { 1080 to 2340 }, settingsViaShade = false)

    // --- Correct taps ------------------------------------------------------------------------

    @Test
    fun `correct taps walk from the home screen to the text size page without touching`() {
        val g = textSize()
        var t = 0L
        assertTrue("U-3: the launcher is read twice before it is used", g.onScreen(home, t).settling)
        val start = g.onScreen(home, t + 300)
        assertEquals("LAUNCHER:Found:Ayarlar", start.say)
        assertEquals(settingsIcon.bounds, start.ring)

        val main = g.onTap(tapOn(settingsIcon), settingsMain, t + 1_000)
        assertEquals("TAP:Ekran", main.say)
        assertEquals(displayRow.bounds, main.ring) // not "Ekran kilidi ve güvenlik"
        assertFalse(main.wrong)

        val display = g.onTap(tapOn(displayRow), displayPage, t + 2_000)
        assertEquals("TAP:Yazı tipi boyutu ve stili", display.say)
        assertEquals(fontRow.bounds, display.ring)

        t += 3_000
        // U-4: on the font page the slider is ringed with what to do; the guide waits for the value.
        val slide = g.onTap(tapOn(fontRow), fontPage, t)
        assertEquals("SLIDE:TEXT_SIZE", slide.say)
        assertEquals(fontBar("2").bounds, slide.ring)
        assertFalse(slide.ended)
        val end = g.onScreen(fontPageAt("3"), t + 600)
        assertTrue(end.ended)
        assertEquals("SLIDE_DONE:TEXT_SIZE", end.say)
        assertTrue(g.ended)
    }

    @Test
    fun `a tap on the text inside the ringed row counts as correct`() {
        val g = textSize()
        g.onScreen(settingsMain, 0)
        val inner = UserTap(set, Bounds(40, 720, 300, 780), "Ekran", null)
        val out = g.onTap(inner, displayPage, 1_000)
        assertFalse(out.wrong)
        assertEquals("TAP:Yazı tipi boyutu ve stili", out.say)
    }

    @Test
    fun `without click events the screen alone moves the guide on, with a scroll arrow when needed`() {
        val g = textSize()
        assertEquals("TAP:Ekran", g.onScreen(settingsMain, 0).say)
        val scroll = g.onScreen(displayNoFont, 1_000)
        assertEquals("SCROLL:DOWN", scroll.say)
        assertNotNull(scroll.swipe)
        assertNull(scroll.ring)
        assertEquals("TAP:Yazı tipi boyutu ve stili", g.onScreen(displayPage, 2_000).say)
        assertEquals("SLIDE:TEXT_SIZE", g.onScreen(fontPage, 3_000).say)
        val end = g.onScreen(fontPageAt("4"), 3_600)
        assertTrue(end.ended)
    }

    // --- Wrong taps (FG-34, NFG-12) ----------------------------------------------------------

    @Test
    fun `a wrong tap on the same page gives a soft correction and shows the element again`() {
        val g = textSize()
        g.onScreen(settingsMain, 0)
        val out = g.onTap(tapOn(lockRow), settingsMain, 1_000)
        assertTrue(out.wrong)
        assertEquals("WRONG TAP:Ekran", out.say)
        assertEquals(displayRow.bounds, out.ring)
        assertEquals(1, g.index)
    }

    @Test
    fun `a wrong tap that opened another page asks for back, then the step is shown again`() {
        val g = textSize()
        g.onScreen(settingsMain, 0)
        val out = g.onTap(tapOn(connectionsRow), connectionsPage, 1_000)
        assertTrue(out.wrong)
        assertEquals("WRONG_PAGE", out.say)
        assertNull(out.ring)
        // Still on the wrong page: no scroll arrow, no new sentence.
        val still = g.onScreen(connectionsPage, 1_600)
        assertNull(still.swipe)
        assertNull(still.say)
        // Back on the main page: the right row again, spoken.
        val back = g.onScreen(settingsMain, 2_200)
        assertEquals("TAP:Ekran", back.say)
        assertEquals(displayRow.bounds, back.ring)
    }

    @Test
    fun `taps outside the shown app (the bubble, the system bar) are not judged`() {
        val g = textSize()
        g.onScreen(settingsMain, 0)
        val out = g.onTap(UserTap("com.android.systemui", Bounds(0, 2200, 300, 2340), null, null), settingsMain, 1_000)
        assertFalse(out.wrong)
    }

    @Test
    fun `leaving Settings goes back to the opening step, through the panel, never the launcher`() {
        val g = textSize()
        g.onScreen(displayPage, 0)
        assertEquals(2, g.index)
        g.onScreen(home, 1_000)
        val out = g.onScreen(home, 1_300)
        assertEquals(0, g.index)
        // U-5: once inside Settings the way back is the panel's gear, never the launcher's folders.
        assertEquals("PULL:false", out.say ?: g.onScreen(home, 60_000).say)
        assertFalse(g.onScreen(home, 120_000).say.orEmpty().startsWith("LAUNCHER"))
    }

    @Test
    fun `the same step is not repeated on every screen read`() {
        val g = textSize()
        assertNotNull(g.onScreen(settingsMain, 0).say)
        val again = g.onScreen(settingsMain, 600)
        assertNull(again.say)
        assertEquals(displayRow.bounds, again.ring)
    }

    // --- Icon descriptions (FG-38) -----------------------------------------------------------

    @Test
    fun `symbol-only buttons are described in words with their place`() {
        val tapMore = TaskStep(
            StepPlanner { s -> s.elements.firstOrNull { it.label == "Diğer seçenekler" }?.let { ScreenAction.Tap(ElementRef.of(it)) } },
            inPackage = set,
            explore = null,
        )
        val g = GuideExecutor(listOf(tapMore, TaskStep(StepPlanner.fixed(ScreenAction.Done))), Texts, screenSize = { 1080 to 2340 })
        assertEquals("ICON:sağ üstteki üç nokta", g.onScreen(settingsMain, 0).say)

        val w = 1080
        val h = 2340
        fun words(e: ScreenElement) = IconWords.of(e, w, h)
        assertEquals(IconWords.Words.Icon("sol üstteki üç çizgi"), words(el("Menüyü aç", Bounds(0, 80, 140, 220), role = ElementRole.ICON_BUTTON)))
        assertEquals(IconWords.Words.Icon("sol üstteki geri oku"), words(el("Yukarı git", Bounds(0, 80, 140, 220), role = ElementRole.ICON_BUTTON)))
        assertEquals(IconWords.Words.Icon("sağ alttaki ataş"), words(GuideFixtures.attach.copy(bounds = Bounds(900, 2200, 1000, 2300))))
        assertEquals(IconWords.Words.Icon("sol alttaki simge"), words(el(null, Bounds(20, 2200, 120, 2300), role = ElementRole.ICON_BUTTON)))
        assertEquals(IconWords.Words.Named("Ekran"), words(displayRow))
        // A text button keeps its written name, even when it is a known icon word.
        assertEquals(IconWords.Words.Named("Geri"), words(row("Geri", 1000).copy(role = ElementRole.BUTTON)))
    }

    // --- Verification-code and scam screens (FG-79, FG-81, ÇEL-01) ---------------------------

    private val sms = "com.samsung.android.messaging"

    @Test
    fun `on a code screen the place is ringed and nothing of the code is said`() {
        for (label in listOf("Doğrulama kodunuz: ${tr.yasliasistan.core.screen.ScreenAlerts.CODE_MASK}", "Doğrulama kodunuz: 482913. Kimseyle paylaşmayın.")) {
            val code = el(label, Bounds(40, 600, 1040, 760), role = ElementRole.TEXT, clickable = false, pkg = sms)
            val codeScreen = page(row("Mesajlar", 150, clickable = false, pkg = sms), code, pkg = sms)
            val g = textSize()
            g.onScreen(settingsMain, 0)
            val out = g.onScreen(codeScreen, 1_000)
            assertEquals("CODE:true", out.say)
            assertEquals(code.bounds, out.ring)
            assertFalse(out.say!!.any(Char::isDigit))
            assertEquals(1, g.index) // the task waits; nothing advanced
            // A tap on the code screen is not a "wrong tap".
            assertFalse(g.onTap(tapOn(code), codeScreen, 2_000).wrong)
            // Back in Settings: the guide goes on.
            assertEquals("TAP:Ekran", g.onScreen(settingsMain, 3_000).say)
        }
    }

    @Test
    fun `a scam screen gets only the warning`() {
        val g = textSize()
        val scam = page(row("Telefonunuz hacklendi! Virüs tespit edildi", 600, clickable = false, pkg = "com.example.ads"), pkg = "com.example.ads")
        val out = g.onScreen(scam, 0)
        assertEquals("SCAM", out.say)
        assertNull(out.ring)
    }

    // --- Mode choice ("Ben yapayım" words) ---------------------------------------------------

    @Test
    fun `guide words choose the guided settings path, other words open the screen`() {
        val engine = tr.yasliasistan.core.clarify.Harness().engine
        fun action(text: String) = ((engine.clarify(tr.yasliasistan.core.decision.Command(text)) as ClarificationEngine.Result.Resolved)
            .decision as tr.yasliasistan.core.decision.Decision.Act).action as tr.yasliasistan.core.decision.Action.OpenSystemScreen
        assertTrue(action("bana yazıların boyutunu göster").guide)
        assertEquals(SystemScreen.TEXT_SIZE, action("yazıların boyutunu nasıl büyütürüm").screen)
        assertTrue(action("yazıların boyutunu nasıl büyütürüm").guide)
        assertFalse(action("yazıları büyüt").guide)
    }
}
