package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.guide.GuideFixtures.el
import tr.yasliasistan.core.guide.GuideFixtures.screen
import tr.yasliasistan.core.guide.PhotoGuideScreens.ChatListCue
import tr.yasliasistan.core.guide.PhotoGuideStep.CHAT
import tr.yasliasistan.core.guide.PhotoGuideStep.CHAT_LIST
import tr.yasliasistan.core.guide.PhotoGuideStep.PREVIEW
import tr.yasliasistan.core.guide.PhotoGuideStep.WRONG_CHAT
import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ElementRole

/**
 * U-3 with made-up WhatsApp trees shaped like WhatsApp 2.26 on the A15 (ids only were read; the
 * names here are invented): the chat-list search mode is a valid step, and an open chat with
 * someone else is caught before any in-chat step (guide and "Sen yap" Send).
 */
class PhotoGuideChatCheckTest {
    private val key = "deneme"

    private val back = el("Geri", Bounds(0, 91, 135, 226), "whatsapp_toolbar_home", role = ElementRole.ICON_BUTTON)
    private fun header(title: String) = el("$title, çevrimiçi", Bounds(270, 80, 967, 238), "conversation_contact")

    private fun chatWith(title: String) = screen(back, header(title), GuideFixtures.entry, GuideFixtures.attach, GuideFixtures.camera)

    // --- Bug 3: search mode of the chat list --------------------------------------------------------

    private val navBack = el("Geri", Bounds(34, 80, 169, 215), "wds_toolbar_nav_button", role = ElementRole.ICON_BUTTON)
    private fun searchInput(text: String) =
        el(text, Bounds(169, 102, 1046, 192), "search_input", role = ElementRole.TEXT_FIELD, editable = true)

    private val searchEmpty = screen(navBack, searchInput("Meta AI'a Sor veya Ara"), el("Okunmamış", Bounds(34, 250, 385, 385), "search_unread_filter"))

    @Test
    fun `the open search box is the chat list, and the guide asks to type the name`() {
        assertEquals(CHAT_LIST, PhotoGuideScreens.classify(searchEmpty, key))
        assertEquals(ChatListCue.TYPE_NAME, PhotoGuideScreens.chatListCue(searchEmpty, key))
        assertEquals("search_input", PhotoGuideScreens.target(CHAT_LIST, searchEmpty, key)?.let(SendButtonLocator::viewEntry))
    }

    @Test
    fun `typed name in the box is not the person, the result row is`() {
        val typed = screen(navBack, searchInput("Deneme"))
        assertEquals(CHAT_LIST, PhotoGuideScreens.classify(typed, key))
        assertEquals(ChatListCue.TYPE_NAME, PhotoGuideScreens.chatListCue(typed, key))

        val row = el("Deneme Kişi, Merhaba", Bounds(0, 500, 1080, 680), "contact_row_container")
        val results = screen(navBack, searchInput("Deneme"), row)
        assertEquals(CHAT_LIST, PhotoGuideScreens.classify(results, key))
        assertEquals(ChatListCue.CONTACT, PhotoGuideScreens.chatListCue(results, key))
        assertEquals(row.bounds, PhotoGuideScreens.target(CHAT_LIST, results, key)?.bounds)
    }

    @Test
    fun `the closed search bar of the chat list is still offered first`() {
        val list = screen(
            el("Meta AI'a Sor veya Ara", Bounds(34, 249, 1046, 384), "search_bar_inner_layout"),
            el("Yeni sohbet", Bounds(860, 1800, 1040, 1960), "fab"),
        )
        assertEquals(CHAT_LIST, PhotoGuideScreens.classify(list, key))
        assertEquals(ChatListCue.OPEN_SEARCH, PhotoGuideScreens.chatListCue(list, key))
        assertEquals("search_bar_inner_layout", PhotoGuideScreens.target(CHAT_LIST, list, key)?.let(SendButtonLocator::viewEntry))
    }

    // --- Bug 4: WhatsApp resumed in another chat --------------------------------------------------

    @Test
    fun `another person's chat is the wrong chat, with the back arrow ringed`() {
        val other = chatWith("Başka Biri")
        assertEquals(WRONG_CHAT, PhotoGuideScreens.classify(other, key))
        assertEquals(back.bounds, PhotoGuideScreens.target(WRONG_CHAT, other, key)?.bounds)
        assertTrue(PhotoGuideScreens.isOtherChat(other, key))
    }

    @Test
    fun `the person's own chat is the chat, Turkish letters and surname do not matter`() {
        assertEquals(CHAT, PhotoGuideScreens.classify(chatWith("Deneme Soyad"), key))
        assertEquals(CHAT, PhotoGuideScreens.classify(chatWith("Şafak Kişi"), "safak"))
        assertFalse(PhotoGuideScreens.isOtherChat(chatWith("DENEME"), key))
    }

    @Test
    fun `a name that only starts like the person's is another chat`() {
        assertEquals(WRONG_CHAT, PhotoGuideScreens.classify(chatWith("Denemeci"), key))
    }

    @Test
    fun `without a chat header nothing is decided (share preview, old screens)`() {
        assertNull(PhotoGuideScreens.chatTitle(GuideFixtures.composer))
        assertFalse(PhotoGuideScreens.isOtherChat(GuideFixtures.composer, key))
        assertEquals(PREVIEW, PhotoGuideScreens.classify(GuideFixtures.composer, key))
        assertEquals(CHAT, PhotoGuideScreens.classify(GuideFixtures.chat(), key))
    }

    @Test
    fun `a photo ready to send in someone else's chat is caught before Send`() {
        val wrongPreview = screen(back, header("Başka Biri"), GuideFixtures.entry, GuideFixtures.attach, GuideFixtures.spinner, GuideFixtures.caption, GuideFixtures.sendMedia)
        assertEquals(WRONG_CHAT, PhotoGuideScreens.classify(wrongPreview, key))
        assertTrue("Sen yap does not press Send here", PhotoGuideScreens.isOtherChat(wrongPreview, key))
    }

    @Test
    fun `without a name the old classification stays`() {
        assertEquals(CHAT, PhotoGuideScreens.classify(chatWith("Başka Biri")))
    }
}
