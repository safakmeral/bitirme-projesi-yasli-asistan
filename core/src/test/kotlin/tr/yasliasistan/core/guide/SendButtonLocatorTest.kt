package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.guide.GuideFixtures.WA
import tr.yasliasistan.core.guide.GuideFixtures.el
import tr.yasliasistan.core.guide.GuideFixtures.screen
import tr.yasliasistan.core.guide.SendButtonLocator.Match
import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ElementRole

class SendButtonLocatorTest {
    private val box = el("Açıklama ekle", Bounds(150, 2050, 860, 2180), role = ElementRole.TEXT_FIELD, editable = true)
    private val corner = Bounds(922, 2047, 1057, 2182)

    @Test
    fun `resource id wins over label and icon`() {
        val byLabel = el("Gönder", Bounds(500, 1000, 600, 1100))
        val byId = el(null, corner, "send_media_btn", role = ElementRole.ICON_BUTTON)
        val found = SendButtonLocator.find(screen(box, byLabel, byId), WA)!!
        assertEquals(Match.VIEW_ID, found.match)
        assertEquals(corner, found.element.bounds)
    }

    @Test
    fun `any known id works, not a single hard coded one`() {
        for (id in listOf("send", "send_media_btn", "send_button")) {
            val found = SendButtonLocator.find(screen(el(null, corner, id)), WA)
            assertEquals(id, Match.VIEW_ID, found?.match)
        }
    }

    @Test
    fun `label is used when no id is known, including the media count label`() {
        val found = SendButtonLocator.find(screen(box, el("‎1 medya gönder", corner, "unknown_new_id")), WA)!!
        assertEquals(Match.LABEL, found.match)
        assertEquals(Match.LABEL, SendButtonLocator.find(screen(el("Send", corner)), WA)!!.match)
    }

    @Test
    fun `unlabeled bottom right icon is the last resort, only next to a text box`() {
        val icon = el(null, corner, role = ElementRole.ICON_BUTTON)
        val found = SendButtonLocator.find(screen(box, icon), WA)!!
        assertEquals(Match.ICON, found.match)
        assertNull("no message or caption box: no guessing", SendButtonLocator.find(screen(icon), WA))
    }

    @Test
    fun `icon fallback ignores icons outside the bottom right corner`() {
        val topRight = el(null, Bounds(922, 100, 1057, 235))
        val bottomLeft = el(null, Bounds(20, 2047, 155, 2182))
        val edge = el(null, Bounds(1070, 2190, 1080, 2205)) // stretch the screen size
        assertNull(SendButtonLocator.find(screen(box, topRight, bottomLeft, edge), WA))
    }

    @Test
    fun `disabled, secret, editable and other app elements are never Send`() {
        val s = screen(
            el("Gönder", corner, "send", enabled = false),
            el("Gönder", corner, "send", secret = true),
            el("Gönder", corner, "send", editable = true),
            el("Gönder", corner, "send", pkg = "com.other"),
        )
        assertNull(SendButtonLocator.find(s, WA))
    }

    @Test
    fun `long sentences that mention sending are not the Send button`() {
        assertFalse(SendButtonLocator.isSendLabel("Sesli mesaj, Düğme. Göndermek için serbest bırakın."))
        assertFalse(SendButtonLocator.isSendLabel(null))
        assertTrue(SendButtonLocator.isSendLabel("Gönder"))
    }

    @Test
    fun `screens read from the phone`() {
        assertEquals(Match.VIEW_ID, SendButtonLocator.find(GuideFixtures.gallerySelected, WA)!!.match)
        assertEquals(Match.VIEW_ID, SendButtonLocator.find(GuideFixtures.composer, WA)!!.match)
        assertNull(SendButtonLocator.find(GuideFixtures.gallery, WA))
    }
}
