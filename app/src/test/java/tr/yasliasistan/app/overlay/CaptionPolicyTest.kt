package tr.yasliasistan.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** U-1c: the caption next to the bubble is off by default and compact when on. */
class CaptionPolicyTest {

    @Test
    fun `yazi destegi is off by default`() {
        assertFalse(CaptionPolicy.DEFAULT_ON)
        assertNull(CaptionPolicy.overlayText(CaptionPolicy.DEFAULT_ON, voiceWorks = true, said = "Yeşil düğmeye dokunun."))
    }

    @Test
    fun `turned on, what is said is shown`() {
        assertEquals("Yeşil düğmeye dokunun.", CaptionPolicy.overlayText(true, true, " Yeşil düğmeye dokunun. "))
        assertNull(CaptionPolicy.overlayText(true, true, null))
        assertNull(CaptionPolicy.overlayText(true, true, "  "))
    }

    @Test
    fun `without a working voice the text is shown even when the setting is off`() {
        assertEquals("Merhaba.", CaptionPolicy.overlayText(false, voiceWorks = false, said = "Merhaba."))
        assertNull(CaptionPolicy.overlayText(false, voiceWorks = false, said = null))
    }

    @Test
    fun `while the screen is read the caption takes no taps, so it hides no node below`() {
        val notFocusable = 0x00000008
        val reading = CaptionPolicy.windowFlags(notFocusable, readingScreen = true)
        assertEquals(CaptionPolicy.FLAG_NOT_TOUCHABLE, reading and CaptionPolicy.FLAG_NOT_TOUCHABLE)
        assertEquals(notFocusable, reading and notFocusable)
        val idle = CaptionPolicy.windowFlags(reading, readingScreen = false)
        assertEquals(0, idle and CaptionPolicy.FLAG_NOT_TOUCHABLE)
        assertEquals(notFocusable, idle and notFocusable)
        assertFalse(CaptionPolicy.touchable(readingScreen = true))
    }

    @Test
    fun `flag literal matches the Android constant`() {
        assertEquals(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, CaptionPolicy.FLAG_NOT_TOUCHABLE)
    }

    @Test
    fun `compact text is the step instruction only`() {
        val full = "Yeşil düğmeye dokunun. Bu düğme mesajı gönderir, sonra size haber veririm."
        assertEquals("Yeşil düğmeye dokunun.", CaptionPolicy.compact(full))
        assertEquals("WhatsApp'ı açın", CaptionPolicy.compact("WhatsApp'ı açın"))
        assertEquals("Tamam.", CaptionPolicy.compact("Tamam."))
        assertEquals("Bekleyin...", CaptionPolicy.compact("Bekleyin..."))
    }
}
