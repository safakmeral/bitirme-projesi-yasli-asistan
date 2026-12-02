package tr.yasliasistan.core.guide

import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.text.TurkishText

/**
 * Finds a messaging app's Send button (U-1a). WhatsApp shows it in different shapes: a labeled
 * "Gönder" button on the media composer, a round green arrow described as "1 medya gönder" in the
 * in-chat gallery sheet, and newer versions may drop the label. Lookup order, first hit wins:
 * 1. [Match.VIEW_ID]: a known resource name (`send`, `send_media_btn`, ...), never a single id only;
 * 2. [Match.LABEL]: a short label containing "gönder" / "send";
 * 3. [Match.ICON]: an unlabeled clickable icon at the bottom right, only while a message or caption
 *    box is on screen (otherwise a random corner icon could be ringed).
 * Only enabled, clickable, non-secret, non-editable elements of [pkg] are candidates.
 */
object SendButtonLocator {
    enum class Match { VIEW_ID, LABEL, ICON }

    data class Found(val element: ScreenElement, val match: Match)

    /** Resource entry names (after ":id/") of Send buttons seen in WhatsApp versions. */
    val SEND_IDS = setOf("send", "send_media_btn", "send_button", "send_btn", "fab_send", "send_media", "sendbutton")

    private val SEND_WORDS = setOf("gonder", "send")

    fun find(screen: ScreenSnapshot, pkg: String): Found? {
        val candidates = screen.elements.filter {
            it.packageName == pkg && it.clickable && it.enabled && !it.secret && !it.editable
        }
        candidates.filter { viewEntry(it) in SEND_IDS }.lowest()?.let { return Found(it, Match.VIEW_ID) }
        candidates.filter { isSendLabel(it.label) }.lowest()?.let { return Found(it, Match.LABEL) }
        return iconFallback(screen, candidates)?.let { Found(it, Match.ICON) }
    }

    /** "Gönder", "Send", "‎1 medya gönder"; not long sentences such as a voice-note hint. */
    fun isSendLabel(label: String?): Boolean {
        val words = TurkishText.tokens(label ?: return false)
        return words.size in 1..MAX_LABEL_WORDS && words.any { it in SEND_WORDS }
    }

    /** The part after ":id/" of an element's resource name, or null. */
    fun viewEntry(e: ScreenElement): String? = e.viewId?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }

    private fun iconFallback(screen: ScreenSnapshot, candidates: List<ScreenElement>): ScreenElement? {
        val width = screen.elements.maxOfOrNull { it.bounds.right } ?: return null
        val height = screen.elements.maxOfOrNull { it.bounds.bottom } ?: return null
        // A text box in the lower half (message or caption): we are where something can be sent.
        val box = screen.elements.any { it.editable && !it.secret && it.bounds.centerY > height / 2 }
        if (!box) return null
        return candidates.filter { e ->
            val b = e.bounds
            val ratio = if (b.height > 0) b.width.toFloat() / b.height else 0f
            e.label == null && !e.inListItem && b.width >= MIN_ICON_PX && ratio in 0.6f..1.6f &&
                b.centerX > width * 3 / 4 && b.centerY > height * 7 / 10
        }.lowest()
    }

    /** The bottom-most (then right-most) element: Send sits in the bar at the bottom. */
    private fun List<ScreenElement>.lowest(): ScreenElement? =
        maxWithOrNull(compareBy<ScreenElement> { it.bounds.bottom }.thenBy { it.bounds.right })

    private const val MAX_LABEL_WORDS = 4
    private const val MIN_ICON_PX = 60
}
