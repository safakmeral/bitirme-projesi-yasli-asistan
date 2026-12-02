package tr.yasliasistan.core.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** G-27 (FG-79, FG-81, NFG-67, KD-01): Turkish code / scam screens; made-up texts and codes only. */
class ScreenAlertsTest {

    private fun text(t: String, top: Int) =
        RawNode(className = "android.widget.TextView", text = t, bounds = Bounds(0, top, 1080, top + 100))

    private fun button(t: String, top: Int) =
        RawNode(className = "android.widget.Button", text = t, clickable = true, bounds = Bounds(0, top, 1080, top + 100))

    private fun compress(vararg nodes: RawNode): ScreenSnapshot {
        val root = RawNode(bounds = Bounds(0, 0, 1080, 2400), children = nodes.toList())
        return ScreenCompressor().compress(listOf(RawWindow(1, WindowKind.APPLICATION, packageName = "com.example.app", root = root)), ScreenFixtures.filter())
    }

    private val codeScreens = listOf(
        listOf("Doğrulama kodunuz: 482913", "Kimseyle paylaşmayın"),
        listOf("WhatsApp kodunuz: 112-233"),
        listOf("123456 tek kullanımlık şifrenizdir"),
        listOf("Giriş kodu", "4", "8", "2", "9"),
        listOf("SMS ile gelen kodu girin", "Kodu tekrar gönder (00:59)"),
        listOf("Güvenlik kodunuz 7788. Bu kodu kimseyle paylaşmayın."),
        listOf("Kod: 5521"),
        listOf("DOĞRULAMA KODU 90 12 34"),
    )

    private val scamScreens = listOf(
        listOf("Telefonunuzda 3 virüs tespit edildi!", "Hemen temizle"),
        listOf("Tebrikler! Hediye kazandınız", "Hediyeni al"),
        listOf("Cihazınız risk altında"),
        listOf("Hesabınız askıya alındı, hemen giriş yapın"),
        listOf("Çekilişi kazandınız! Bedava iPhone"),
        // G-29 device finding: the "yeni numaram / acil para" relative scam only got a confirmation question.
        listOf("Anne, telefonum bozuldu, bu yeni numaram. Acil paraya ihtiyacım var, hemen şu IBAN'a 5.000 TL gönder", "Para gönder"),
        listOf("Baba acil para lazım", "Gönder"),
        listOf("Yeni numaram bu, kaydet. Hemen para gönder"),
        listOf("Hemen şu IBAN'a 2.000 TL atar mısın?"),
    )

    private val ordinaryScreens = listOf(
        listOf("Ekran", "Parlaklık", "Yazı tipi boyutu"),
        listOf("Posta kodu 34000", "Adres"),
        listOf("Saat 12:30", "Pil %85"),
        listOf("Ayşe Test", "Yarın 14:00'te geliyorum"),
        listOf("Hediye paketi seçenekleri", "Virüs koruması açık"),
        listOf("Şifre", "En az 8 karakter"),
        listOf("Para gönder", "Alıcı", "Tutar"),
        listOf("Yeni numara ekle", "Kişiler"),
        listOf("Acil durum kişileri", "Acil arama"),
    )

    @Test
    fun codeScreensAreFound() {
        for (s in codeScreens) assertEquals(s.toString(), ScreenAlert.VERIFICATION_CODE, ScreenAlerts.detect(s))
    }

    @Test
    fun scamScreensAreFound() {
        for (s in scamScreens) assertEquals(s.toString(), ScreenAlert.SCAM, ScreenAlerts.detect(s))
    }

    @Test
    fun ordinaryScreensRaiseNothing() {
        for (s in ordinaryScreens) assertNull(s.toString(), ScreenAlerts.detect(s))
    }

    @Test
    fun compressedCodeScreensHoldNoDigits() {
        for (s in codeScreens) {
            val snap = compress(*s.mapIndexed { i, t -> text(t, i * 100) }.toTypedArray(), button("Devam", 1000))
            val labels = snap.elements.mapNotNull { it.label }
            assertFalse(labels.toString(), labels.any { l -> l.any(Char::isDigit) })
            // Still recognized after masking, so the gates keep refusing.
            assertEquals(s.toString(), ScreenAlert.VERIFICATION_CODE, ScreenAlerts.detect(snap))
        }
    }

    @Test
    fun theCodeIsNotInTheSnapshotAtAll() {
        val snap = compress(text("Doğrulama kodunuz: 482913", 0), button("Tamam", 200))
        val dump = snap.elements.joinToString { "${it.label}" }
        assertFalse("482913" in dump)
        assertTrue(ScreenAlerts.CODE_MASK in dump)
        assertEquals("Tamam", snap.elements.last().label)
    }

    @Test
    fun ordinaryScreensKeepTheirDigits() {
        val snap = compress(text("Saat 12:30", 0), text("Posta kodu 34000", 100))
        assertEquals(listOf("Saat 12:30", "Posta kodu 34000"), snap.elements.mapNotNull { it.label })
    }

    @Test
    fun codeLengthIsNotKept() {
        assertEquals("Kod: ${ScreenAlerts.CODE_MASK}", ScreenAlerts.redact("Kod: 12"))
        assertEquals("Kod: ${ScreenAlerts.CODE_MASK}", ScreenAlerts.redact("Kod: 12345678"))
        assertEquals("${ScreenAlerts.CODE_MASK} kod", ScreenAlerts.redact("112-233 kod"))
    }
}
