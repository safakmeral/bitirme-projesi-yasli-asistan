package tr.yasliasistan.core.risk

import tr.yasliasistan.core.action.PackageGate
import tr.yasliasistan.core.action.RefusalReason
import tr.yasliasistan.core.text.TurkishText

/** What the assistant may do in one app (PLAN G-24; FG-60, FG-78, KD-02). */
enum class AppVerdict {
    /** On the allowed list and not a bank/payment app. */
    ALLOWED,

    /** Not on the allowed list (deny by default). */
    NOT_ALLOWED,

    /** Bank or payment app: blocked from the start, even if someone put it on the allowed list. */
    BANK_BLOCKED,
}

/**
 * Bank / payment block (FG-78, KD-02, V-07 "uygulama (banka engelli)"). An app is blocked when its
 * package is a known Turkish bank / payment app, or its package or launcher name contains a bank /
 * payment word ("Bank", "Banka", "Ödeme", "Cüzdan", "Wallet", "Pay" ...). The package list is a best
 * effort; an unknown bank app that slips through is still refused by the allowlist for every screen
 * action (deny by default), but opening it by voice is limited only by these lists (UD-3), so they
 * also cover banks and payment apps whose names carry no bank word (Hayat Finans, Cepteteb, QNB ...).
 */
object BankBlock {
    /** Known Turkish bank and payment apps (package names as published on Google Play). */
    val PACKAGES: Set<String> = setOf(
        "com.ziraat.ziraatmobil",
        "com.pozitron.iscep",
        "com.garanti.cepsubesi",
        "com.ykb.android",
        "com.akbank.android.apps.akbank_direkt",
        "com.vakifbank.mobile",
        "com.tmobtech.halkbank",
        "com.finansbank.mobile.cepsube",
        "finansbank.enpara",
        "com.denizbank.mobildeniz",
        "com.teb",
        "com.ingbanktr.ingmobil",
        "com.kuveytturk.mobil",
        "com.albarakaapp",
        "com.mobillium.papara",
        "com.akode.tosla",
        "com.bkm.bexandroid",
        "com.ininal.wallet",
        "com.google.android.apps.walletnfcrel",
        "com.samsung.android.spay",
        "com.paypal.android.p2pmobile",
    )

    /** Word parts that mark a bank, anywhere in a word ("Akbank", "VakıfBank", "Bankası", "Fibabanka"). */
    private val BANK_PARTS = listOf("bank")

    /** Whole words (normalized, Turkish letters folded) that mark payment apps. */
    private val PAYMENT_WORDS = setOf(
        "odeme", "odemeler", "cuzdan", "cuzdanim", "wallet", "pay", "paypal", "papara", "param", "tosla",
        "ininal", "enpara", "iscep", "kredi", "kart", "kartim", "bankacilik", "cepsube", "cepsubesi",
        // UD-3: banks and payment / investment apps whose names have no "bank" in them. Voice "aç" may
        // open apps outside the allowed list (launcher), so this name list is what keeps them closed.
        "finans", "katilim", "cepteteb", "fups", "qnb", "bbva", "kuveyt", "albaraka", "hepsipay", "paycell",
        "bkm", "bkmexpress", "iyzico", "sipay", "colendi", "papel", "midas", "kripto", "btcturk", "paribu",
        "binance", "borsa", "yatirim",
    )

    fun isBlocked(packageName: String?, label: String? = null): Boolean {
        if (packageName != null && packageName.lowercase() in PACKAGES) return true
        return words(packageName).any(::isBankWord) || words(label).any(::isBankWord)
    }

    private fun isBankWord(word: String) = word in PAYMENT_WORDS || BANK_PARTS.any { it in word }

    /** Words of a package name or a label: split on dots, underscores, spaces; Turkish letters folded. */
    private fun words(text: String?): List<String> =
        if (text.isNullOrBlank()) emptyList() else TurkishText.tokens(text.replace('.', ' ').replace('_', ' ').replace('-', ' '))
}

/**
 * Apps the assistant may act in (FG-60) with the bank block on top (FG-78, KD-02). The bank block
 * always wins: a bank app on [allowed] is still blocked. Used as the executor's [PackageGate] before
 * every screen action and by the decision layer before opening an app (G-24).
 *
 * [allowed] defaults to V-14 (Telefon, Mesajlar, WhatsApp, Ayarlar, Galeri, Kamera, Saat, Hava durumu)
 * with the package names of the A15 (One UI), Google and AOSP versions; the family settings (G-48)
 * will pass their own list.
 */
class AppPolicy(private val allowed: Set<String> = DEFAULT_ALLOWED) : PackageGate {

    fun verdict(packageName: String?, label: String? = null): AppVerdict = when {
        packageName == null -> AppVerdict.NOT_ALLOWED
        BankBlock.isBlocked(packageName, label) -> AppVerdict.BANK_BLOCKED
        packageName in allowed -> AppVerdict.ALLOWED
        else -> AppVerdict.NOT_ALLOWED
    }

    override fun allows(packageName: String): Boolean = verdict(packageName) == AppVerdict.ALLOWED

    override fun refusalFor(packageName: String?): RefusalReason =
        if (verdict(packageName) == AppVerdict.BANK_BLOCKED) RefusalReason.BANK_APP_BLOCKED else RefusalReason.PACKAGE_NOT_ALLOWED

    companion object {
        /** V-14 default allowed apps. */
        val DEFAULT_ALLOWED: Set<String> = setOf(
            // Ayarlar
            "com.android.settings",
            // WhatsApp
            "com.whatsapp",
            "com.whatsapp.w4b",
            // Galeri
            "com.sec.android.gallery3d",
            "com.google.android.apps.photos",
            // Kamera
            "com.sec.android.app.camera",
            "com.google.android.GoogleCamera",
            "com.android.camera2",
            // Telefon
            "com.samsung.android.dialer",
            "com.google.android.dialer",
            "com.android.dialer",
            // Mesajlar
            "com.samsung.android.messaging",
            "com.google.android.apps.messaging",
            "com.android.messaging",
            // Saat
            "com.sec.android.app.clockpackage",
            "com.google.android.deskclock",
            "com.android.deskclock",
            // Hava durumu
            "com.sec.android.daemonapp",
        )
    }
}
