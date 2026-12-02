package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.guide.GuideFixtures.chat
import tr.yasliasistan.core.guide.GuideFixtures.el
import tr.yasliasistan.core.guide.GuideFixtures.screen
import tr.yasliasistan.core.guide.PhotoGuideProgress.Say
import tr.yasliasistan.core.guide.PhotoGuideStep.ATTACH_SHEET
import tr.yasliasistan.core.guide.PhotoGuideStep.APP_LIST
import tr.yasliasistan.core.guide.PhotoGuideStep.CHAT
import tr.yasliasistan.core.guide.PhotoGuideStep.CHAT_LIST
import tr.yasliasistan.core.guide.PhotoGuideStep.GALLERY
import tr.yasliasistan.core.guide.PhotoGuideStep.PREVIEW
import tr.yasliasistan.core.screen.Bounds

class PhotoGuideTest {

    // --- Screen classification -------------------------------------------------------------

    @Test
    fun `chosen photo in the gallery sheet is the preview and the green arrow is ringed`() {
        assertEquals(PREVIEW, PhotoGuideScreens.classify(GuideFixtures.gallerySelected))
        assertEquals(GuideFixtures.sendMedia.bounds, PhotoGuideScreens.target(PREVIEW, GuideFixtures.gallerySelected, "x")!!.bounds)
        assertEquals(GALLERY, PhotoGuideScreens.classify(GuideFixtures.gallery))
        assertEquals(PREVIEW, PhotoGuideScreens.classify(GuideFixtures.composer))
    }

    @Test
    fun `a typed chat message with its Send button is still the chat`() {
        val typed = screen(GuideFixtures.entry, GuideFixtures.attach, el("Gönder", Bounds(919, 2058, 1054, 2193), "send"))
        assertEquals(CHAT, PhotoGuideScreens.classify(typed))
    }

    @Test
    fun `media count only counts photo messages`() {
        assertEquals(0, PhotoGuideScreens.mediaCount(chat(0)))
        assertEquals(2, PhotoGuideScreens.mediaCount(chat(2)))
    }

    // --- Completion and no-loop state ------------------------------------------------------

    private fun walkToPreview(p: PhotoGuideProgress, photosInChat: Int = 1): Long {
        var t = 0L
        for (s in listOf(CHAT_LIST, CHAT, ATTACH_SHEET, GALLERY, PREVIEW)) {
            t += 1_000
            assertEquals(Say.STEP, p.observe(s, t, mediaCount = if (s == CHAT) photosInChat else 0).say)
        }
        return t
    }

    @Test
    fun `back in the chat with a new photo message after the preview is done`() {
        val p = PhotoGuideProgress()
        val t = walkToPreview(p, photosInChat = 1)
        val d = p.observe(CHAT, t + 600, mediaCount = 2)
        assertEquals(Say.DONE, d.say)
        assertTrue(d.ends)
    }

    @Test
    fun `user pressed Send without the ring still counts as done`() {
        val p = PhotoGuideProgress()
        var t = walkToPreview(p, photosInChat = 0)
        t += 300
        assertEquals(Say.NONE, p.observe(PREVIEW, t).say) // ring stays on Send, nothing repeated
        assertEquals(Say.DONE, p.observe(CHAT, t + 600, mediaCount = 1).say)
    }

    @Test
    fun `leaving the preview without proof asks once and never points at the paperclip again`() {
        val p = PhotoGuideProgress(askGraceMs = 20_000)
        var t = walkToPreview(p, photosInChat = 3)
        t += 600
        assertEquals(Say.ASK_SENT, p.observe(CHAT, t, mediaCount = 3).say)
        repeat(20) {
            t += 600
            val d = p.observe(CHAT, t, mediaCount = 3)
            assertEquals(Say.NONE, d.say)
            assertFalse(d.ends)
        }
        t += 20_000
        val end = p.observe(CHAT, t, mediaCount = 3)
        assertEquals(Say.FINISH, end.say)
        assertTrue(end.ends)
    }

    @Test
    fun `proof arriving after the question still ends as done`() {
        val p = PhotoGuideProgress()
        var t = walkToPreview(p, photosInChat = 1)
        assertEquals(Say.ASK_SENT, p.observe(CHAT, t + 600, mediaCount = 1).say)
        assertEquals(Say.DONE, p.observe(CHAT, t + 1_200, mediaCount = 2).say)
    }

    @Test
    fun `leaving WhatsApp after the preview asks once, does not restart the task`() {
        val p = PhotoGuideProgress()
        val t = walkToPreview(p)
        assertEquals(Say.ASK_SENT, p.observe(APP_LIST, t + 600).say)
        assertEquals(Say.NONE, p.observe(CHAT_LIST, t + 1_200).say)
    }

    @Test
    fun `backing out of the preview to the gallery is a normal retry`() {
        val p = PhotoGuideProgress()
        val t = walkToPreview(p)
        assertEquals(Say.STEP, p.observe(GALLERY, t + 600).say)
        assertFalse(p.photoChosen)
        assertEquals(Say.STEP, p.observe(PREVIEW, t + 1_200).say)
        assertTrue(p.photoChosen)
    }

    @Test
    fun `starting to attach again after the question guides normally`() {
        val p = PhotoGuideProgress()
        val t = walkToPreview(p)
        assertEquals(Say.ASK_SENT, p.observe(CHAT, t + 600, mediaCount = 1).say)
        assertEquals(Say.STEP, p.observe(ATTACH_SHEET, t + 1_200).say)
    }

    @Test
    fun `loop guard asks once after the same step was shown too often`() {
        val p = PhotoGuideProgress(maxShows = 3)
        var t = 0L
        val says = ArrayList<Say>()
        repeat(6) {
            t += 1_000
            says += p.observe(CHAT, t).say
            t += 1_000
            says += p.observe(ATTACH_SHEET, t).say
        }
        val chatSays = says.filterIndexed { i, _ -> i % 2 == 0 }
        assertEquals(listOf(Say.STEP, Say.STEP, Say.STEP, Say.ASK_STUCK, Say.NONE, Say.NONE), chatSays)
    }

    @Test
    fun `timed repeats count toward the loop guard, polls in between stay silent`() {
        val p = PhotoGuideProgress(maxShows = 2, repeatMs = 25_000)
        assertEquals(Say.STEP, p.observe(CHAT, 0).say)
        assertEquals(Say.NONE, p.observe(CHAT, 600).say)
        assertEquals(Say.STEP, p.observe(CHAT, 26_000).say)
        assertEquals(Say.ASK_STUCK, p.observe(CHAT, 52_000).say)
        assertEquals(Say.NONE, p.observe(CHAT, 78_000).say)
    }

    @Test
    fun `new launcher pages are described without counting as a loop`() {
        val p = PhotoGuideProgress(maxShows = 1)
        assertEquals(Say.STEP, p.observe(APP_LIST, 0, page = 1).say)
        for (page in 2..6) assertEquals(Say.STEP, p.observe(APP_LIST, page * 1_000L, page = page).say)
    }
}
