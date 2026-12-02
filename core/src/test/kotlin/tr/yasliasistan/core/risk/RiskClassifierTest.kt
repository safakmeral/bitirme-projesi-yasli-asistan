package tr.yasliasistan.core.risk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.action.ActionFixtures
import tr.yasliasistan.core.action.ElementRef
import tr.yasliasistan.core.action.HandOverReason
import tr.yasliasistan.core.action.ScreenAction
import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.action.ScrollLength
import tr.yasliasistan.core.decision.Action
import tr.yasliasistan.core.decision.DefaultRiskAssessor
import tr.yasliasistan.core.decision.InstalledApp
import tr.yasliasistan.core.decision.MessageChannel
import tr.yasliasistan.core.decision.SystemScreen
import tr.yasliasistan.core.decision.VolumeChange
import tr.yasliasistan.core.masking.ContactName
import tr.yasliasistan.core.risk.Risk.HIGH
import tr.yasliasistan.core.risk.Risk.LOW
import tr.yasliasistan.core.risk.Risk.MEDIUM
import tr.yasliasistan.core.risk.StepKind.NAVIGATE
import tr.yasliasistan.core.risk.StepKind.OPEN_APP
import tr.yasliasistan.core.risk.StepKind.TOUCH
import tr.yasliasistan.core.risk.StepKind.TYPE
import tr.yasliasistan.core.screen.Bounds

/**
 * G-25 table tests (≥60 cases; every example of the student's Table 3). Made-up labels and screens only.
 */
class RiskClassifierTest {

    private val classifier = RiskClassifier()

    private data class Case(val name: String, val input: RiskInput, val expected: Risk)

    private val settings = "com.android.settings"
    private val whatsapp = "com.whatsapp"
    private val dialer = "com.samsung.android.dialer"
    private val shop = "com.example.shop"
    private val otpScreen = listOf("Doğrulama kodunuz geldi", "Bu kodu kimseyle paylaşmayın", "Tamam")

    private fun touch(label: String?, pkg: String = settings, screen: List<String> = emptyList(), unknown: Boolean = label == null) =
        RiskInput(TOUCH, targetLabel = label, targetUnknown = unknown, packageName = pkg, screenTexts = screen)

    private fun type(label: String?, pkg: String = whatsapp, secret: Boolean = false) =
        RiskInput(TYPE, targetLabel = label, targetSecret = secret, targetUnknown = label == null, packageName = pkg)

    private val cases = listOf(
        // --- Table 3, Low: show a setting, ask time / weather, open an app ---
        Case("T3 ayarı göster: Ekran", touch("Ekran"), LOW),
        Case("T3 ayarı göster: Ses ve titreşim", touch("Ses ve titreşim"), LOW),
        Case("T3 ayarı göster: Yazı tipi boyutu", touch("Yazı tipi boyutu ve stili"), LOW),
        Case("T3 ayarı göster: Parlaklık", touch("Parlaklık"), LOW),
        Case("T3 saat sorma: Saat uygulamasını aç", RiskInput(OPEN_APP, packageName = "com.sec.android.app.clockpackage", appLabel = "Saat"), LOW),
        Case("T3 hava durumu: Hava durumu aç", RiskInput(OPEN_APP, packageName = "com.sec.android.daemonapp", appLabel = "Hava Durumu"), LOW),
        Case("T3 uygulama açma: Ayarlar", RiskInput(OPEN_APP, packageName = settings, appLabel = "Ayarlar"), LOW),
        Case("T3 uygulama açma: WhatsApp", RiskInput(OPEN_APP, packageName = whatsapp, appLabel = "WhatsApp"), LOW),
        Case("sekme: Sohbetler", touch("Sohbetler", whatsapp), LOW),
        Case("liste ögesi: Bağlantılar", touch("Bağlantılar"), LOW),
        Case("Geri", RiskInput(NAVIGATE, packageName = settings), LOW),
        Case("kaydırma", RiskInput(NAVIGATE, packageName = whatsapp), LOW),
        Case("kaydırma sıradan ekranda", RiskInput(NAVIGATE, packageName = whatsapp, screenTexts = listOf("Sohbetler", "Durum")), LOW),
        Case("Wi-Fi satırı", touch("Wi-Fi"), LOW),
        Case("Galeri albüm", touch("Albümler", "com.sec.android.gallery3d"), LOW),

        // --- Table 3, Medium: send a message, start a call, fill a form ---
        Case("T3 mesaj gönderme: Gönder", touch("Gönder", whatsapp), MEDIUM),
        Case("T3 mesaj gönderme: Mesaj gönder", touch("Mesaj gönder", "com.samsung.android.messaging"), MEDIUM),
        Case("T3 arama başlatma: Ara", touch("Ara", dialer), MEDIUM),
        Case("T3 arama başlatma: Sesli arama", touch("Sesli arama", whatsapp), MEDIUM),
        Case("T3 arama başlatma: Arayın", touch("Arayın", dialer), MEDIUM),
        Case("T3 form doldurma: Ad alanı", type("Ad"), MEDIUM),
        Case("T3 form doldurma: Mesaj yazın", type("Mesaj yazın"), MEDIUM),
        Case("T3 form doldurma: Adres", type("Adres", shop), MEDIUM),
        Case("paylaş", touch("Paylaş", "com.sec.android.gallery3d"), MEDIUM),
        Case("ilet", touch("İlet", whatsapp), MEDIUM),
        Case("yanıtla", touch("Yanıtla", whatsapp), MEDIUM),
        Case("kaydet", touch("Kaydet"), MEDIUM),
        Case("kişi ekle", touch("Kişi ekle", dialer), MEDIUM),
        Case("engelle", touch("Engelle", whatsapp), MEDIUM),
        Case("davet et", touch("Davet et", whatsapp), MEDIUM),
        Case("güncelle", touch("Güncelle"), MEDIUM),
        Case("belirsiz: etiketsiz simge", touch(null, whatsapp), MEDIUM),
        Case("belirsiz: ekranda bulunamayan öge", touch("Ekran", unknown = true), MEDIUM),
        Case("cevapla", touch("Cevapla", dialer), MEDIUM),

        // --- Table 3, High: money / payment, delete, password / account change, verification code screen ---
        Case("T3 ödeme: Öde", touch("Öde", shop), HIGH),
        Case("T3 ödeme: Ödemeyi tamamla", touch("Ödemeyi tamamla", shop), HIGH),
        Case("T3 ödeme: Satın al", touch("Satın al", shop), HIGH),
        Case("T3 ödeme: Sepete ekle", touch("Sepete ekle", shop), HIGH),
        Case("T3 ödeme: Siparişi tamamla", touch("Siparişi tamamla", shop), HIGH),
        Case("T3 ödeme: Para gönder", touch("Para gönder", whatsapp), HIGH),
        Case("T3 ödeme: Abone ol", touch("Abone ol", shop), HIGH),
        Case("T3 ödeme: kart numarası yazma", type("Kart numarası", shop), HIGH),
        Case("T3 ödeme: tutar yazma", type("Tutar", shop), HIGH),
        Case("T3 ödeme: ödeme ekranında Devam", touch("Devam", shop, listOf("Ödeme yöntemi", "Kart numarası", "Devam")), HIGH),
        Case("T3 silme: Sil", touch("Sil", "com.sec.android.gallery3d"), HIGH),
        Case("T3 silme: Silinsin mi Evet", touch("Evet", "com.sec.android.gallery3d", listOf("Bu fotoğraf silinsin mi?", "Evet", "Hayır")), HIGH),
        Case("T3 silme: Kalıcı olarak sil", touch("Kalıcı olarak sil", "com.sec.android.gallery3d"), HIGH),
        Case("T3 silme: Sohbeti sil", touch("Sohbeti sil", whatsapp), HIGH),
        Case("T3 silme: Kaldır", touch("Kaldır"), HIGH),
        Case("T3 silme: geri alınamaz uyarısı", touch("Tamam", screen = listOf("Bu işlem geri alınamaz", "Tamam")), HIGH),
        Case("T3 parola: Şifreyi değiştir", touch("Şifreyi değiştir"), HIGH),
        Case("T3 parola: Parola alanına yazma", type("Parola", settings, secret = true), HIGH),
        Case("T3 parola: gizli alana dokunma", RiskInput(TOUCH, targetLabel = null, targetSecret = true, packageName = settings), HIGH),
        Case("T3 parola: PIN alanı", type("PIN", settings), HIGH),
        Case("T3 hesap: Hesabı sil", touch("Hesabı sil", whatsapp), HIGH),
        Case("T3 hesap: Çıkış yap", touch("Çıkış yap"), HIGH),
        Case("T3 hesap: Oturumu kapat", touch("Oturumu kapat"), HIGH),
        Case("T3 hesap: Sıfırla", touch("Fabrika verilerine sıfırla"), HIGH),
        Case("T3 doğrulama kodu ekranı: Tamam", touch("Tamam", whatsapp, otpScreen), HIGH),
        Case("T3 doğrulama kodu ekranı: kod alanı", type("Kod", whatsapp), HIGH),
        Case("T3 doğrulama kodu: tek kullanımlık şifre ekranı", touch("İleri", shop, listOf("Tek kullanımlık şifrenizi girin", "İleri")), HIGH),
        Case("onayla", touch("Onayla", shop), HIGH),
        Case("T3 banka baştan engelli: açma", RiskInput(OPEN_APP, packageName = "com.ziraat.ziraatmobil", appLabel = "Ziraat Mobil"), HIGH),
        Case("T3 banka baştan engelli: dokunma", touch("Hesaplarım", "com.pozitron.iscep"), HIGH),
        Case("T3 banka baştan engelli: kaydırma", RiskInput(NAVIGATE, packageName = "com.garanti.cepsubesi"), HIGH),
        Case("havale", touch("Havale / EFT", shop), HIGH),
        Case("IBAN alanı", type("IBAN", shop), HIGH),
        // G-27: on a code or scam screen even navigation is High (and refused by the gates).
        Case("G-27 kaydırma doğrulama ekranında", RiskInput(NAVIGATE, packageName = whatsapp, screenTexts = otpScreen), HIGH),
        Case("G-27 uygulama açma dolandırıcılık ekranında", RiskInput(OPEN_APP, packageName = settings, appLabel = "Ayarlar", screenTexts = listOf("Telefonunuzda virüs tespit edildi!")), HIGH),
    )

    @Test
    fun ruleTable() {
        assertTrue("at least 60 cases (PLAN G-25)", cases.size >= 60)
        val wrong = cases.filter { classifier.classify(it.input).level != it.expected }
            .map { "${it.name}: expected ${it.expected}, got ${classifier.classify(it.input).level}" }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun reasonsNameTheRule() {
        assertTrue(RiskReason.SCREEN_WARNING in classifier.classify(touch("Tamam", whatsapp, otpScreen)).reasons)
        assertTrue(RiskReason.BANK_APP in classifier.classify(touch("Hesaplarım", "com.pozitron.iscep")).reasons)
        assertTrue(RiskReason.UNCERTAIN in classifier.classify(touch(null)).reasons)
        assertTrue(RiskReason.HIGH_WORD in classifier.classify(touch("Sil")).reasons)
        assertTrue(RiskReason.SECRET_FIELD in classifier.classify(type("Parola", settings, secret = true)).reasons)
    }

    @Test
    fun inputHidesScreenText() {
        assertEquals("RiskInput(kind=TOUCH)", touch("Ayşe Test", whatsapp).toString())
    }

    // --- decision actions (single entry point: DefaultRiskAssessor delegates here) ---

    private val contact = ContactName("1", "Ayşe Test")
    private val wa = InstalledApp("WhatsApp", whatsapp, "M")

    @Test
    fun decisionActionsFollowTable3() {
        val expected = listOf(
            Action.OpenApp(InstalledApp("Ayarlar", settings, "M")) to LOW,
            Action.OpenApp(InstalledApp("Akbank", "com.akbank.android.apps.akbank_direkt", "M")) to HIGH,
            Action.AdjustVolume(VolumeChange.UP) to LOW,
            Action.OpenSystemScreen(SystemScreen.TEXT_SIZE, raise = true) to LOW,
            Action.RequestContactsPermission to LOW,
            Action.CallContact(contact) to MEDIUM,
            Action.MessageContact(contact, MessageChannel.Sms) to MEDIUM,
            Action.MessageContact(contact, MessageChannel.WhatsApp(wa)) to MEDIUM,
            Action.SendPhoto(contact, wa) to HIGH,
            Action.SendPhoto(contact, wa, guide = true) to MEDIUM,
        )
        for ((action, level) in expected) {
            assertEquals(action.toString(), level, classifier.assess(action))
            assertEquals(action.toString(), level, DefaultRiskAssessor.assess(action))
        }
    }

    // --- screen steps from rules, recipes and the language model (FG-47, FG-74) ---

    @Test
    fun screenStepsAreClassifiedOnTheLiveScreen() {
        val del = ActionFixtures.el(1, "Sil", Bounds(0, 300, 1080, 420))
        val display = ActionFixtures.el(2, "Ekran", Bounds(0, 500, 1080, 620))
        val field = ActionFixtures.el(3, null, Bounds(0, 700, 1080, 820), editable = true, secret = true)
        val screen = ActionFixtures.screen(del, display, field)
        assertEquals(HIGH, classifier.assess(ScreenAction.Tap(ElementRef.of(del)), screen).level)
        assertEquals(LOW, classifier.assess(ScreenAction.Tap(ElementRef.of(display)), screen).level)
        assertEquals(LOW, classifier.assess(ScreenAction.LongPress(ElementRef.of(display)), screen).level)
        assertEquals(HIGH, classifier.assess(ScreenAction.TypeText(ElementRef.of(field), "x"), screen).level)
        assertEquals(LOW, classifier.assess(ScreenAction.Scroll(null, ScrollDirection.DOWN, ScrollLength.SHORT), screen).level)
        assertEquals(LOW, classifier.assess(ScreenAction.Back, screen).level)
        assertEquals(LOW, classifier.assess(ScreenAction.HandOver(HandOverReason.entries.first()), screen).level)
        // A planned element that is gone from the live screen: one level up.
        val gone = ActionFixtures.el(9, "Ekran", Bounds(0, 900, 1080, 1000))
        assertEquals(MEDIUM, classifier.assess(ScreenAction.Tap(ElementRef.of(gone)), screen).level)
    }

    /**
     * UD-3 / SAPMALAR 30.11 (6): the WhatsApp Send step itself is Medium (one yes), found by its
     * "Gönder" label or as the unlabeled icon (U-1a); the second yes of the photo demo is the
     * command's (SendPhoto, High), not a two-yes step.
     */
    @Test
    fun whatsAppSendStepIsMediumLabelledOrNot() {
        val caption = ActionFixtures.el(1, "Açıklama ekle", Bounds(0, 1900, 900, 2000), pkg = whatsapp, editable = true)
        val labelled = ActionFixtures.el(2, "Gönder", Bounds(900, 1900, 1080, 2050), pkg = whatsapp)
        val icon = ActionFixtures.el(3, null, Bounds(900, 2100, 1080, 2250), pkg = whatsapp)
        val screen = ActionFixtures.screen(caption, labelled, icon, pkg = whatsapp)
        assertEquals(MEDIUM, classifier.assess(ScreenAction.Tap(ElementRef.of(labelled)), screen).level)
        assertEquals(MEDIUM, classifier.assess(ScreenAction.Tap(ElementRef.of(icon)), screen).level)
        assertEquals(HIGH, classifier.assess(Action.SendPhoto(contact, wa)))
    }

    @Test
    fun aVerificationCodeOnScreenMakesEveryTouchHigh() {
        val note = ActionFixtures.el(1, "Doğrulama kodunuz: kimseyle paylaşmayın", Bounds(0, 100, 1080, 200), clickable = false)
        val ok = ActionFixtures.el(2, "Tamam", Bounds(0, 300, 1080, 420))
        val screen = ActionFixtures.screen(note, ok)
        assertEquals(HIGH, classifier.assess(ScreenAction.Tap(ElementRef.of(ok)), screen).level)
    }

    @Test
    fun codeAndScamScreensAreRefusedNotAsked() {
        val code = classifier.classify(touch("Tamam", whatsapp, otpScreen))
        assertEquals(tr.yasliasistan.core.action.RefusalReason.VERIFICATION_CODE_SCREEN, classifier.refusalOf(code))
        val scam = classifier.classify(touch("Hediyeni al", shop, listOf("Tebrikler, hediye kazandınız!")))
        assertEquals(tr.yasliasistan.core.action.RefusalReason.SCAM_SCREEN, classifier.refusalOf(scam))
        assertEquals(null, classifier.refusalOf(classifier.classify(touch("Sil"))))
    }
}
