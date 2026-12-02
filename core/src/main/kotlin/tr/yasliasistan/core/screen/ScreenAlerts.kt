package tr.yasliasistan.core.screen

import tr.yasliasistan.core.text.TurkishText

/** A screen the assistant must not act on (PLAN G-27). */
enum class ScreenAlert {
    /** A verification code / one-time password is shown or asked for (FG-79, NFG-67, KD-01). */
    VERIFICATION_CODE,

    /** Scam-like wording: "virüs tespit edildi", "hediye kazandınız" (FG-81). */
    SCAM,
}

/**
 * Verification-code and scam detection on screen texts (PLAN G-27; FG-79, FG-81, NFG-67, KD-01).
 * Rules only, no model. Screen text is data here: it is matched, never obeyed (NFG-37).
 *
 * On a verification-code screen every digit run is replaced by [CODE_MASK] at once
 * ([redactCodes], called by [ScreenCompressor]), so no code reaches narration, the model, the
 * logs or a test report. A code screen wins over a scam screen (both stop the task).
 */
object ScreenAlerts {
    /** What a digit run turns into on a code screen; fixed length, so the code's length is not kept either. */
    const val CODE_MASK = "••••"

    /** Normalized ([TurkishText]) phrases that mark a code screen; matched at a word start. */
    private val CODE_PHRASES = listOf(
        "dogrulama kod", "dogrulama sifre", "tek kullanimlik", "kimseyle paylasma", "kimse ile paylasma",
        "guvenlik kodu", "guvenlik kodun", "onay kodu", "onay kodun", "sms kodu", "sms kodun", "sms ile gelen kod",
        "giris kodu", "giris kodun", "aktivasyon kodu", "aktivasyon kodun", "otp",
    )

    /** Words that make a label with digits a code ("Kodunuz: 4471", "WhatsApp kodu 112-233"). */
    private val CODE_WORD_STEMS = listOf("kod", "otp", "sifre")

    /** "Posta kodu 34000" is an address, not a code. */
    private val CODE_EXCEPTIONS = listOf("posta kod")

    /** A code word plus this many digits in the same label marks a code. */
    private const val CODE_MIN_DIGITS = 3

    /** Normalized scam-like phrases (FG-81; MAKALE-17, MAKALE-19). */
    private val SCAM_PHRASES = listOf(
        "virus tespit", "virus bulundu", "virus algilandi", "virusler bulundu", "virusler tespit", "viruse yakalan",
        "virus temizle", "cihaziniz enfekte", "telefonunuz enfekte", "telefonunuz hacklendi", "cihaziniz hacklendi",
        "telefonunuz risk altinda", "cihaziniz risk altinda", "telefonunuz tehlikede", "hemen temizleyin",
        "hediye kazandiniz", "hediyenizi almak", "hediyeniz hazir", "hediyenizi alin", "odul kazandiniz",
        "tebrikler kazandiniz", "cekilisi kazandiniz", "cekilisten kazandiniz", "bedava iphone", "ucretsiz iphone",
        "hesabiniz askiya alin", "hesabiniz bloke", "hesabiniz kapatilacak",
        // G-29 (FG-81): the "relative with a new number needs money now" scam, common in Turkey.
        "acil paraya ihtiyac", "acil para lazim", "acil para gonder", "hemen para gonder", "hemen su iban",
        "bu yeni numaram", "yeni numaram bu",
    )

    private val DIGITS = Regex("\\d+(?:[\\s.-]?\\d+)*")

    fun detect(snapshot: ScreenSnapshot): ScreenAlert? = detect(snapshot.elements.mapNotNull { it.label })

    fun detect(texts: List<String>): ScreenAlert? {
        if (texts.isEmpty()) return null
        if (isCodeScreen(texts)) return ScreenAlert.VERIFICATION_CODE
        val screen = " " + TurkishText.normalize(texts.joinToString(" ")) + " "
        if (SCAM_PHRASES.any { " $it" in screen }) return ScreenAlert.SCAM
        return null
    }

    fun isCodeScreen(texts: List<String>): Boolean {
        val screen = " " + TurkishText.normalize(texts.joinToString(" ")) + " "
        if (CODE_PHRASES.any { " $it" in screen }) return true
        return texts.any(::isCodeLabel)
    }

    /** A code word and a digit run (or an already masked one) in one label. */
    private fun isCodeLabel(label: String): Boolean {
        val digits = label.count { it.isDigit() } + if (CODE_MASK in label) CODE_MIN_DIGITS else 0
        if (digits < CODE_MIN_DIGITS) return false
        val norm = " " + TurkishText.normalize(label)
        if (CODE_EXCEPTIONS.any { " $it" in norm }) return false
        return TurkishText.tokens(label).any { w -> CODE_WORD_STEMS.any(w::startsWith) }
    }

    /** Masks every digit run of a code screen ([CODE_MASK]); other screens come back unchanged. */
    fun redactCodes(snapshot: ScreenSnapshot): ScreenSnapshot {
        if (!isCodeScreen(snapshot.elements.mapNotNull { it.label })) return snapshot
        return snapshot.copy(elements = snapshot.elements.map { e -> e.label?.let { e.copy(label = redact(it)) } ?: e })
    }

    /** [text] with every digit run replaced by [CODE_MASK]. */
    fun redact(text: String): String = DIGITS.replace(text, CODE_MASK)
}
