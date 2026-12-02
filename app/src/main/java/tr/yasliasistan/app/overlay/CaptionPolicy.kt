package tr.yasliasistan.app.overlay

/**
 * U-1c (student decision 30.11.2026, docs/SAPMALAR.md): the caption next to the bubble is off by
 * default; speech and the ring/trace carry the guidance. "Yazı desteği" turns it on. When on, the
 * caption first shows only the step instruction (the first sentence); a tap shows the whole text.
 */
object CaptionPolicy {

    /** Default of the "Yazı desteği" setting. */
    const val DEFAULT_ON = false

    /**
     * Text the overlay caption shows: null (nothing) while the setting is off or nothing is said.
     * Without a working Turkish voice the app answers in writing only (G-08), so the caption is
     * then shown whatever the setting says.
     */
    fun overlayText(enabled: Boolean, voiceWorks: Boolean, said: String?): String? =
        if ((enabled || !voiceWorks) && !said.isNullOrBlank()) said.trim() else null

    /**
     * U-2: may the caption take taps ("tap for the whole text")? Not while the assistant reads the
     * screen (guide or "Sen yap"). Android marks every node that lies fully under a touchable window
     * as not visible to accessibility, so a touchable caption hid WhatsApp's Send button and the
     * guide never saw the photo preview (loop back to the paperclip). A not-touchable window hides
     * nothing; the caption is never focusable in either case.
     */
    fun touchable(readingScreen: Boolean): Boolean = !readingScreen

    /** Window flags of the caption: [base] plus FLAG_NOT_TOUCHABLE when it must not take taps. */
    fun windowFlags(base: Int, readingScreen: Boolean): Int =
        if (touchable(readingScreen)) base and FLAG_NOT_TOUCHABLE.inv() else base or FLAG_NOT_TOUCHABLE

    /** WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE (literal so the policy stays a plain JVM test). */
    const val FLAG_NOT_TOUCHABLE = 0x00000010

    /** The step instruction only: the first sentence, or the whole text when it has just one. */
    fun compact(text: String): String {
        val t = text.trim()
        val end = SENTENCE_END.find(t) ?: return t
        val first = t.substring(0, end.range.first + 1).trim()
        return first.ifEmpty { t }
    }

    // A sentence end followed by more text; "3." in "3. sayfa" style is rare in spoken steps.
    private val SENTENCE_END = Regex("""[.!?…](?=\s+\S)""")
}
