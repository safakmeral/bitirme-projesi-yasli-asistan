package tr.yasliasistan.core.risk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.action.ActionExecutor
import tr.yasliasistan.core.action.ActionFixtures
import tr.yasliasistan.core.action.ElementRef
import tr.yasliasistan.core.action.ExecutionCode
import tr.yasliasistan.core.action.FakeTime
import tr.yasliasistan.core.action.RecordingPerformer
import tr.yasliasistan.core.action.RefusalReason
import tr.yasliasistan.core.action.ScreenAction
import tr.yasliasistan.core.action.ScriptedScreen
import tr.yasliasistan.core.decision.Action
import tr.yasliasistan.core.decision.DecisionCoordinator
import tr.yasliasistan.core.decision.DecisionEngine
import tr.yasliasistan.core.decision.DecisionPhrases
import tr.yasliasistan.core.decision.InstalledApp
import tr.yasliasistan.core.decision.RuleLayer
import tr.yasliasistan.core.decision.rules.OpenAppRule
import tr.yasliasistan.core.dialog.DialogEvent
import tr.yasliasistan.core.screen.Bounds

/** G-24: allowed apps (FG-60, V-14) and the bank / payment block (FG-78, KD-02). */
class AppPolicyTest {

    private val policy = AppPolicy()

    // --- allowlist ---

    @Test
    fun v14DefaultAppsAreAllowed() {
        for (pkg in listOf(
            "com.android.settings", "com.whatsapp", "com.samsung.android.dialer", "com.samsung.android.messaging",
            "com.sec.android.gallery3d", "com.sec.android.app.camera", "com.sec.android.app.clockpackage",
            "com.sec.android.daemonapp",
        )) {
            assertEquals(pkg, AppVerdict.ALLOWED, policy.verdict(pkg))
            assertTrue(pkg, policy.allows(pkg))
        }
    }

    @Test
    fun appsOutsideTheListAndUnknownWindowsAreRefused() {
        assertEquals(AppVerdict.NOT_ALLOWED, policy.verdict("com.google.android.apps.maps"))
        assertEquals(AppVerdict.NOT_ALLOWED, policy.verdict("com.example.game"))
        assertEquals(AppVerdict.NOT_ALLOWED, policy.verdict(null))
        assertFalse(policy.allows("com.example.game"))
        assertEquals(RefusalReason.PACKAGE_NOT_ALLOWED, policy.refusalFor("com.example.game"))
        assertEquals(RefusalReason.PACKAGE_NOT_ALLOWED, policy.refusalFor(null))
    }

    @Test
    fun familyListReplacesTheDefault() {
        val own = AppPolicy(setOf("com.google.android.apps.maps"))
        assertTrue(own.allows("com.google.android.apps.maps"))
        assertFalse(own.allows("com.android.settings"))
    }

    // --- bank / payment block ---

    @Test
    fun everyKnownBankPackageIsBlockedEvenWhenAllowed() {
        val careless = AppPolicy(AppPolicy.DEFAULT_ALLOWED + BankBlock.PACKAGES)
        for (pkg in BankBlock.PACKAGES) {
            assertEquals(pkg, AppVerdict.BANK_BLOCKED, careless.verdict(pkg))
            assertFalse(pkg, careless.allows(pkg))
            assertEquals(pkg, RefusalReason.BANK_APP_BLOCKED, careless.refusalFor(pkg))
        }
    }

    @Test
    fun bankWordsInPackageOrNameBlock() {
        assertEquals(AppVerdict.BANK_BLOCKED, policy.verdict("com.example.bank"))
        assertEquals(AppVerdict.BANK_BLOCKED, policy.verdict("tr.com.sekerbank.mobile"))
        for (label in listOf(
            "Akbank", "VakıfBank", "Ziraat Bankası", "Fibabanka", "Kolay Ödeme", "ÖDEME", "Dijital Cüzdan",
            "Google Wallet", "Samsung Pay", "Papara", "Yapı Kredi", "TEB Bankacılık",
        )) {
            assertEquals(label, AppVerdict.BANK_BLOCKED, policy.verdict("com.example.app", label))
        }
    }

    /** UD-3: voice may open apps outside the allowed list, so banks without "bank" in the name are named too. */
    @Test
    fun banksAndPaymentAppsWithoutABankWordAreBlockedAndNotOpened() {
        for (label in listOf(
            "Hayat Finans", "Türkiye Finans", "Emlak Katılım", "Vakıf Katılım", "CEPTETEB", "Fups", "QNB Mobil",
            "Garanti BBVA", "Kuveyt Türk", "Albaraka Mobil", "Hepsipay", "Paycell", "BKM Express", "iyzico",
            "BtcTurk", "Paribu", "Midas", "Kripto Cüzdan", "Borsa İstanbul", "Yatırım Hesabım",
        )) {
            assertEquals(label, AppVerdict.BANK_BLOCKED, policy.verdict("com.example.app", label))
        }
        val c = coordinator(InstalledApp("Hayat Finans", "com.example.hf", "M"), settings)
        assertEquals(DialogEvent.Replied(4, "ENGEL Hayat Finans", expectsAnswer = false), c.decide(4, "hayat finans aç"))
        assertNull(c.takeAction(4))
    }

    @Test
    fun everydayAppsAreNotTakenForBanks() {
        for (label in listOf(
            "Ayarlar", "WhatsApp", "WhatsApp Business", "Google Haritalar", "Telefon", "Mesajlar", "Galeri",
            "Kamera", "Saat", "Hava Durumu", "YouTube", "Spotify", "Takvim", "Kişiler",
            "Ziraat Takvim", "Hepsiburada", "Trendyol", "e-Devlet", "Instagram", "Facebook", "Maps", "Not Defteri",
        )) {
            assertTrue(label, policy.verdict("com.example.app", label) != AppVerdict.BANK_BLOCKED)
        }
        for (pkg in AppPolicy.DEFAULT_ALLOWED) assertFalse(pkg, BankBlock.isBlocked(pkg))
    }

    // --- executor: no screen action in a bank or outside the list (acceptance) ---

    private val performer = RecordingPerformer()
    private val time = FakeTime()

    private fun executor(screen: ScriptedScreen) =
        ActionExecutor(screen = screen, performer = performer, gate = policy, pause = time, clock = { time.now })

    @Test
    fun noActionIsProducedInABankApp() {
        val bank = "com.akbank.android.apps.akbank_direkt"
        val pay = ActionFixtures.el(1, "Gönder", Bounds(0, 300, 1080, 420), pkg = bank)
        val field = ActionFixtures.el(2, "Tutar", Bounds(0, 500, 1080, 620), pkg = bank, editable = true)
        val screen = ActionFixtures.screen(pay, field, pkg = bank)
        val results = listOf(
            executor(ScriptedScreen(screen)).execute(ScreenAction.Tap(ElementRef.of(pay))),
            executor(ScriptedScreen(screen)).execute(ScreenAction.LongPress(ElementRef.of(pay))),
            executor(ScriptedScreen(screen)).execute(ScreenAction.TypeText(ElementRef.of(field), "100")),
            executor(ScriptedScreen(screen)).execute(ScreenAction.Back),
            executor(ScriptedScreen(ActionFixtures.home)).execute(
                ScreenAction.OpenApp(InstalledApp("Akbank", bank, "$bank.Main")),
            ),
        )
        for (r in results) {
            assertEquals(ExecutionCode.REFUSED, r.code)
            assertEquals(RefusalReason.BANK_APP_BLOCKED, r.refusal)
        }
        assertTrue(performer.calls.isEmpty())
    }

    @Test
    fun noActionIsProducedInAnAppOutsideTheList() {
        val other = "com.example.game"
        val button = ActionFixtures.el(1, "Başla", Bounds(0, 300, 1080, 420), pkg = other)
        val screen = ActionFixtures.screen(button, pkg = other)
        val tap = executor(ScriptedScreen(screen)).execute(ScreenAction.Tap(ElementRef.of(button)))
        assertEquals(RefusalReason.PACKAGE_NOT_ALLOWED, tap.refusal)
        val open = executor(ScriptedScreen(ActionFixtures.home)).execute(ScreenAction.OpenApp(InstalledApp("Oyun", other, "M")))
        assertEquals(RefusalReason.PACKAGE_NOT_ALLOWED, open.refusal)
        assertTrue(performer.calls.isEmpty())
    }

    @Test
    fun allowedAppStillWorks() {
        val r = executor(ScriptedScreen(ActionFixtures.home, ActionFixtures.displayPage))
            .execute(ScreenAction.Tap(ElementRef.of(ActionFixtures.display)))
        assertEquals(ExecutionCode.SUCCESS, r.code)
    }

    // --- decision layer: a bank app is never opened, the reason is said ---

    private object Phrases : DecisionPhrases {
        override fun openingApp(label: String) = "$label açılıyor."
        override fun confirmOpenApp(label: String) = "$label açayım mı?"
        override fun chooseApp(labels: List<String>) = "Hangisi? " + labels.joinToString(", ")
        override fun tooManyMatches() = "Çok."
        override fun cannotDoYet() = "Yapamıyorum."
        override fun cancelled() = "Tamam."
        override fun bankBlocked(label: String) = "ENGEL $label"
    }

    private val akbank = InstalledApp("Akbank", "com.akbank.android.apps.akbank_direkt", "M")
    private val ziraat = InstalledApp("Ziraat Mobil", "com.ziraat.ziraatmobil", "M")
    private val ziraatTakvim = InstalledApp("Ziraat Takvim", "com.example.calendar", "M")
    private val settings = InstalledApp("Ayarlar", "com.android.settings", "M")

    private fun coordinator(vararg apps: InstalledApp) =
        DecisionCoordinator(DecisionEngine(RuleLayer(listOf(OpenAppRule { apps.toList() }))), Phrases)

    @Test
    fun openingABankAppIsRefusedWithTheReason() {
        val c = coordinator(akbank, settings)
        assertEquals(DialogEvent.Replied(1, "ENGEL Akbank", expectsAnswer = false), c.decide(1, "akbank aç"))
        assertNull(c.takeAction(1))
    }

    @Test
    fun bankAppIsDroppedFromAChoice() {
        val c = coordinator(ziraat, ziraatTakvim)
        val event = c.decide(2, "ziraat aç")
        // Only the calendar is left: asked first, the bank app is never offered.
        assertEquals(DialogEvent.Understood(2, "Ziraat Takvim açayım mı?", lowRisk = true), event)
        assertEquals(Action.OpenApp(ziraatTakvim), c.takeAction(2))
    }

    @Test
    fun ordinaryAppStillOpens() {
        val c = coordinator(akbank, settings)
        assertEquals(DialogEvent.Proceeding(3, "Ayarlar açılıyor."), c.decide(3, "ayarları aç"))
    }
}
