package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.action.HandOverReason
import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.action.StepPlanner
import tr.yasliasistan.core.action.ScreenAction
import tr.yasliasistan.core.action.TaskStep

/** G-42: detail levels (FG-35), idle help (FG-36), help words (FG-37), mode switch (FG-39). */
class GuideLevelsTest {

    // --- FG-35: level rule ---

    @Test
    fun levelFallsAsTheSameTaskSucceeds() {
        assertEquals(GuideLevel.FULL, GuideLevelPolicy.levelFor(0))
        assertEquals(GuideLevel.SHORT, GuideLevelPolicy.levelFor(1))
        assertEquals(GuideLevel.SHORT, GuideLevelPolicy.levelFor(2))
        assertEquals(GuideLevel.BRIEF, GuideLevelPolicy.levelFor(3))
    }

    @Test
    fun successRaisesTheCountHelpOrFailureLowersIt() {
        var n = 0
        repeat(3) { n = GuideLevelPolicy.after(n, finished = true, helped = false) }
        assertEquals(GuideLevel.BRIEF, GuideLevelPolicy.levelFor(n))
        n = GuideLevelPolicy.after(n, finished = true, helped = true) // needed help: more detail again
        assertEquals(GuideLevel.SHORT, GuideLevelPolicy.levelFor(n))
        n = GuideLevelPolicy.after(n, finished = false, helped = false)
        n = GuideLevelPolicy.after(n, finished = false, helped = false)
        n = GuideLevelPolicy.after(n, finished = false, helped = false)
        assertEquals(0, n) // never below zero
        repeat(20) { n = GuideLevelPolicy.after(n, finished = true, helped = false) }
        repeat(3) { n = GuideLevelPolicy.after(n, finished = true, helped = true) }
        assertEquals(GuideLevel.SHORT, GuideLevelPolicy.levelFor(n)) // the count is capped, so help soon counts again
    }

    @Test
    fun onlyPlainTapSentencesGetShorter() {
        val texts = LeveledGuideTexts(Base, Short)
        assertEquals(Base.tapNamed("Ekran"), texts.tapNamed("Ekran"))
        texts.level = GuideLevel.SHORT
        assertEquals("KISA:Ekran", texts.tapNamed("Ekran"))
        assertEquals("KISA:üç nokta", texts.tapIcon("üç nokta"))
        texts.level = GuideLevel.BRIEF
        assertEquals("SIRADAKI:Ekran", texts.tapNamed("Ekran"))
        // warnings stay whole at every level
        assertEquals(Base.codeScreen(true), texts.codeScreen(true))
        assertEquals(Base.scamScreen(), texts.scamScreen())
        assertEquals(Base.wrongTap(), texts.wrongTap())
    }

    private object Base : GuideTexts {
        override fun tapNamed(name: String) = "TAP:$name"
        override fun tapIcon(description: String) = "ICON:$description"
        override fun tapHere() = "TAP_HERE"
        override fun longPress(words: String?) = "LONG:$words"
        override fun type(text: String?) = "TYPE:$text"
        override fun secretField() = "SECRET"
        override fun scroll(direction: ScrollDirection) = "SCROLL:$direction"
        override fun pressBack() = "BACK"
        override fun pressHome() = "HOME"
        override fun launcher(move: AppIconSearch.Move, app: String, firstFolder: Boolean) = "LAUNCHER:$app"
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

    private object Short : ShortGuideTexts {
        override fun tapShort(name: String) = "KISA:$name"
        override fun tapBrief(name: String) = "SIRADAKI:$name"
    }

    // --- FG-36: idle timer (V-18) ---

    @Test
    fun helpIsOfferedOnceAfterTwentySecondsWithoutActivity() {
        val idle = InactivityHelp(20_000)
        idle.showing("adim1", 0)
        assertFalse(idle.shouldOffer(19_999))
        assertTrue(idle.shouldOffer(20_000))
        assertFalse(idle.shouldOffer(60_000)) // once per step
    }

    @Test
    fun activityAndANewStepRestartTheWait() {
        val idle = InactivityHelp(20_000)
        idle.showing("adim1", 0)
        idle.activity(15_000) // the user tapped / scrolled
        assertFalse(idle.shouldOffer(30_000))
        assertTrue(idle.shouldOffer(35_000))
        idle.showing("adim2", 40_000)
        assertFalse(idle.shouldOffer(59_000))
        assertTrue(idle.shouldOffer(60_000))
    }

    @Test
    fun nothingIsOfferedBeforeAStepIsShown() {
        val idle = InactivityHelp(20_000)
        assertFalse(idle.shouldOffer(100_000))
        idle.showing(null, 0)
        assertFalse(idle.shouldOffer(100_000))
    }

    @Test
    fun idleTimeIsAdjustable() {
        val idle = InactivityHelp(5_000)
        idle.showing("a", 0)
        assertTrue(idle.shouldOffer(5_000))
    }

    // --- FG-37 / FG-39: words ---

    @Test
    fun guideWordsAreRecognizedOnlyAsWholeUtterances() {
        assertEquals(GuideCommand.HELP, GuideCommands.match("Yardım"))
        assertEquals(GuideCommand.HELP, GuideCommands.match("yardım eder misiniz lütfen"))
        assertEquals(GuideCommand.DO_IT, GuideCommands.match("Sen yap"))
        assertEquals(GuideCommand.DO_IT, GuideCommands.match("Tamam, siz yapın"))
        assertEquals(GuideCommand.SELF, GuideCommands.match("Ben yapayım"))
        assertEquals(GuideCommand.SELF, GuideCommands.match("Kendim yaparım"))
        assertNull(GuideCommands.match("Ayşe'ye yardım et"))
        assertNull(GuideCommands.match("Sen yap ve mesaj gönder"))
        assertNull(GuideCommands.match(""))
    }

    // --- FG-39: no step lost when the mode changes ---

    private fun step(n: Int) = TaskStep(StepPlanner.fixed(ScreenAction.Wait(100L + n)), name = "s$n")

    @Test
    fun switchingModeContinuesFromTheFirstUndoneStep() {
        val steps = (0 until 5).map(::step)
        assertEquals(listOf("s2", "s3", "s4"), ModeSwitch.remaining(steps, done = 2).map { it.name })
        assertEquals(steps.map { it.name }, ModeSwitch.remaining(steps, done = 0).map { it.name })
        assertTrue(ModeSwitch.remaining(steps, done = 5).isEmpty())
        assertEquals(steps.size, ModeSwitch.remaining(steps, done = -1).size)
    }

    @Test
    fun switchingBackAndForthLosesNoStep() {
        val steps = (0 until 6).map(::step)
        val guided = ModeSwitch.remaining(steps, done = 1) // the user did 1, then "sen yap"
        val assisted = ModeSwitch.remaining(guided, done = 2) // the assistant did 2, then "ben yapayım"
        val done = steps.take(1) + guided.take(2) + assisted
        assertEquals(steps.map { it.name }, done.map { it.name })
    }

    @Test
    fun stepsOnlyTheUserCanDoAreLeftOutForTheAssistant() {
        val steps = (0 until 4).map(::step)
        val left = ModeSwitch.remaining(steps, done = 1) { it.name != "s3" }
        assertEquals(listOf("s1", "s2"), left.map { it.name })
    }
}
